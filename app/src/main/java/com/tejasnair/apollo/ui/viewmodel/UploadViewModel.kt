package com.tejasnair.apollo.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.tejasnair.apollo.data.local.files.ChosenFiles
import com.tejasnair.apollo.data.local.files.UploadBatch
import com.tejasnair.apollo.data.local.files.UploadFile
import com.tejasnair.apollo.data.local.files.UploadService
import com.tejasnair.apollo.data.local.files.UploadStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class UploadViewModel(application: Application) : AndroidViewModel(application) {

    private val store = UploadStore.get(application)
    private val chosenFiles = ChosenFiles(application)

    val batch: StateFlow<UploadBatch> = store.batch
    val fileProgress: StateFlow<Float> = store.fileProgress.asStateFlow()

    /** Whether files are being looked up. That takes a moment for a big folder. */
    val isReading: StateFlow<Boolean> get() = _isReading
    private val _isReading = MutableStateFlow(false)

    /** Whether the last folder that was chosen had no songs in it. */
    val isFolderEmpty: StateFlow<Boolean> get() = _isFolderEmpty
    private val _isFolderEmpty = MutableStateFlow(false)

    init {
        viewModelScope.launch {
            store.load()
            // Carries on with an upload that was cut short
            if (store.batch.value.isUploading) UploadService.start(getApplication())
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
            UploadService.start(getApplication())
        }
    }

    /** Empties the backlog, or puts away the results of a finished upload. */
    fun clear() {
        viewModelScope.launch {
            store.clear()
            if (store.batch.value.files.isNotEmpty()) return@launch
            UploadService.hideResults(getApplication())
            withContext(Dispatchers.IO) { chosenFiles.releaseAccess() }
        }
    }
}
