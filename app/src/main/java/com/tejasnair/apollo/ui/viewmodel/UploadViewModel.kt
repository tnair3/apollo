package com.tejasnair.apollo.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.ExistingWorkPolicy
import com.tejasnair.apollo.data.local.files.UploadStore
import com.tejasnair.apollo.data.local.files.UploadWorker
import com.tejasnair.apollo.data.local.files.describeFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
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

    val uploadProgress: StateFlow<UploadProgress> = store.batch
        .map { UploadProgress(it.isUploading, completed = it.done, total = it.files.size) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, UploadProgress())

    init {
        viewModelScope.launch {
            store.load()
            // Android restarts an upload that was cut short by itself. This is in case it didn't
            if (store.batch.value.isUploading) UploadWorker.start(getApplication(), ExistingWorkPolicy.KEEP)
        }
    }

    fun startUpload(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val files = withContext(Dispatchers.IO) { uris.map { describeFile(getApplication(), it) } }
            store.add(files)
            store.start()
            UploadWorker.start(getApplication())
        }
    }
}
