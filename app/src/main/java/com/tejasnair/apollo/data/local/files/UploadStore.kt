package com.tejasnair.apollo.data.local.files

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/**
 * The current upload, kept in [saved] so that it carries on after the app is closed. The screens and the
 * service share one of these.
 */
class UploadStore internal constructor(private val saved: File) {

    private val _batch = MutableStateFlow(UploadBatch())
    val batch: StateFlow<UploadBatch> = _batch.asStateFlow()

    /** How much of the file being imported has been copied, from 0 to 1. */
    val fileProgress = MutableStateFlow(0f)

    private val changing = Mutex()
    private var isLoaded = false

    /** Held by the service while it works, so that two can never go through the files at once. */
    val working = Mutex()

    suspend fun load() = change { }

    /** Adds files to the backlog, or to the upload if it is still going. Results of a finished one go. */
    suspend fun add(files: List<UploadFile>) = change {
        val current = _batch.value
        val isNew = current.isFinished
        val next = (if (isNew) UploadBatch() else current).withFiles(files)
        if (isNew) rewrite(next) else append(next.files.drop(current.files.size).joinToString("") { it.toLine() })
        _batch.value = next
    }

    /** Takes a file out of the backlog. Once an upload has started, its files stay. */
    suspend fun remove(uri: String) = change {
        val current = _batch.value
        if (current.isStarted) return@change
        val next = current.copy(files = current.files.filter { it.uri != uri })
        rewrite(next)
        _batch.value = next
    }

    /** Empties the backlog, or the results of an upload that has finished. */
    suspend fun clear() = change {
        if (_batch.value.isUploading) return@change
        rewrite(UploadBatch())
        _batch.value = UploadBatch()
    }

    suspend fun start() = change {
        val current = _batch.value
        if (current.isStarted || current.files.isEmpty()) return@change
        append(START_LINE)
        _batch.value = current.copy(isStarted = true)
    }

    /** The next file to import and its place in the batch, or null once there are none left. */
    suspend fun next(): IndexedValue<UploadFile>? {
        load()
        val current = _batch.value
        return if (current.isStarted) current.files.withIndex().firstOrNull { it.value.result == null } else null
    }

    suspend fun finish(index: Int, result: ImportResult) = change {
        append(resultLine(index, result))
        fileProgress.value = 0f
        _batch.value = _batch.value.withResult(index, result)
    }

    private suspend fun change(block: () -> Unit) = withContext(Dispatchers.IO) {
        changing.withLock {
            if (!isLoaded) {
                val text = if (saved.exists()) saved.readText() else ""
                _batch.value = readBatch(text)
                // Tidies up a line that was cut off, or the next one would be added to the end of it
                if (text.isNotEmpty() && !text.endsWith("\n")) rewrite(_batch.value)
                isLoaded = true
            }
            block()
        }
    }

    private fun append(lines: String) = save { saved.appendText(lines) }

    // Written next to the old one and then swapped, so there is always a whole file
    private fun rewrite(batch: UploadBatch) = save {
        val fresh = File(saved.path + ".new")
        fresh.writeText(batch.toLines())
        if (!fresh.renameTo(saved)) {
            saved.writeText(batch.toLines())
            fresh.delete()
        }
    }

    // With no storage left the upload goes on without being saved, so its results can still be shown
    private fun save(write: () -> Unit) = try {
        write()
    } catch (e: IOException) {
        Log.w("UploadStore", "Could not save the upload", e)
        Unit
    }

    companion object {
        @Volatile
        private var instance: UploadStore? = null

        fun get(context: Context): UploadStore = instance ?: synchronized(this) {
            instance ?: UploadStore(File(context.applicationContext.filesDir, "upload.txt")).also { instance = it }
        }
    }
}
