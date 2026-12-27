package com.tejasnair.apollo.data.local.files

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.provider.OpenableColumns
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Reads the names and sizes of files that were picked, and finds the songs in folders. */
internal class ChosenFiles(private val context: Context) {

    private val resolver = context.contentResolver

    /** Keeps access to a file or folder after the app is closed. Not every app that provides files allows it. */
    fun keepAccess(uri: Uri) {
        try {
            resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (e: SecurityException) {
            Log.w(TAG, "Could not keep access to $uri", e)
        }
    }

    /** Gives back access to everything that was picked. Android limits how much an app can hold on to. */
    fun releaseAccess() {
        resolver.persistedUriPermissions.forEach { permission ->
            try {
                resolver.releasePersistableUriPermission(permission.uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (e: SecurityException) {
                Log.w(TAG, "Could not release ${permission.uri}", e)
            }
        }
    }

    suspend fun describe(uris: List<Uri>): List<UploadFile> = withContext(Dispatchers.IO) { uris.map(::describe) }

    private fun describe(uri: Uri): UploadFile {
        var name = ""
        var size = 0L
        try {
            val columns = arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
            resolver.query(uri, columns, null, null, null)?.use {
                if (it.moveToFirst()) {
                    name = it.getString(0).orEmpty()
                    size = it.getLong(1)
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Could not read a file's name", e)
        }
        return UploadFile(uri.toString(), name, size)
    }

    /** Every song in a folder and the folders inside it, sorted by name within each one. */
    suspend fun songsIn(folder: Uri): List<UploadFile> = withContext(Dispatchers.IO) {
        val songs = mutableListOf<UploadFile>()
        val waiting = ArrayDeque(listOf(DocumentsContract.getTreeDocumentId(folder)))
        val seen = HashSet(waiting)
        while (waiting.isNotEmpty()) {
            val entries = entriesOf(folder, waiting.removeFirst())
            songs += entries.filter { !it.isFolder && isSong(it.name, it.type) }
                .map { UploadFile(DocumentsContract.buildDocumentUriUsingTree(folder, it.id).toString(), it.name, it.size) }
            // A folder can link back to one it is in
            entries.filter { it.isFolder && seen.add(it.id) }.forEach { waiting += it.id }
        }
        songs
    }

    private class Entry(val id: String, val name: String, val type: String, val size: Long) {
        val isFolder get() = type == Document.MIME_TYPE_DIR
    }

    private fun entriesOf(folder: Uri, id: String): List<Entry> = try {
        val columns = arrayOf(
            Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE, Document.COLUMN_SIZE
        )
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(folder, id)
        resolver.query(children, columns, null, null, null)?.use {
            buildList {
                while (it.moveToNext()) {
                    val entryId = it.getString(0) ?: continue
                    add(Entry(entryId, it.getString(1).orEmpty(), it.getString(2).orEmpty(), it.getLong(3)))
                }
            }
        }.orEmpty().sortedBy { it.name.lowercase() }
    } catch (e: Exception) {
        Log.w(TAG, "Could not look in a folder", e)
        emptyList()
    }

    private companion object {
        const val TAG = "ChosenFiles"
    }
}

/** Whether a file in a folder is a song. Names that start with a dot are for the system, not for people. */
internal fun isSong(name: String, mimeType: String): Boolean =
    !name.startsWith('.') && audioExtension(name, mimeType) != null
