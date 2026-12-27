package com.tejasnair.apollo.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.ExistingWorkPolicy
import com.tejasnair.apollo.data.local.files.ChosenFiles
import com.tejasnair.apollo.data.local.files.UploadBatch
import com.tejasnair.apollo.data.local.files.UploadFile
import com.tejasnair.apollo.data.local.files.UploadStore
import com.tejasnair.apollo.data.local.files.UploadWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class UploadProgress(
    val isUploading: Boolean = false,
    val completed: Int = 0,
    val total: Int = 0
) {
    val percent: Int get() = if (total > 0) ((completed.toFloat() / total) * 100).toInt() else 0
}

class UploadViewModel(application: Application) : AndroidViewModel(application) {

    private val store = UploadStore.get(application)
    private val chosenFiles = ChosenFiles(application)

    val batch: StateFlow<UploadBatch> = store.batch
    val fileProgress: StateFlow<Float> = store.fileProgress.asStateFlow()

    val uploadProgress: StateFlow<UploadProgress> = store.batch
        .map { UploadProgress(it.isUploading, completed = it.done, total = it.files.size) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, UploadProgress())

    /** Whether files are being looked up. That takes a moment for a big folder. */
    val isReading: StateFlow<Boolean> get() = _isReading
    private val _isReading = MutableStateFlow(false)

    /** Whether the last folder that was chosen had no songs in it. */
    val isFolderEmpty: StateFlow<Boolean> get() = _isFolderEmpty
    private val _isFolderEmpty = MutableStateFlow(false)

    init {
        viewModelScope.launch {
            store.load()
            // Android restarts an upload that was cut short by itself. This is in case it didn't
            if (store.batch.value.isUploading) UploadWorker.start(getApplication(), ExistingWorkPolicy.KEEP)
        }
    }

    fun addFiles(uris: List<Uri>) {
        if (uris.isNotEmpty()) read(uris) { chosenFiles.describe(uris) }
    }

    fun addFolder(folder: Uri) = read(listOf(folder)) {
        chosenFiles.songsIn(folder).also { _isFolderEmpty.value = it.isEmpty() }
    }

    private fun read(picked: List<Uri>, find: suspend () -> List<UploadFile>) {
        if (isReading.value) return
        _isReading.value = true
        _isFolderEmpty.value = false
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { picked.forEach(chosenFiles::keepAccess) }
                store.add(find())
            } finally {
                _isReading.value = false
            }
        }
    }

    fun removeFile(uri: String) {
        viewModelScope.launch { store.remove(uri) }
    }

    fun startUpload() {
        viewModelScope.launch {
            store.start()
            UploadWorker.start(getApplication())
        }
    }

    /** Empties the backlog, or puts away the results of a finished upload. */
    fun clear() {
        viewModelScope.launch {
            store.clear()
            if (store.batch.value.files.isEmpty()) withContext(Dispatchers.IO) { chosenFiles.releaseAccess() }
        }
    }
}
