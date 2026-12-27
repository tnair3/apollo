package com.tejasnair.apollo.data.local.files

import android.content.Context
import android.system.ErrnoException
import android.system.OsConstants
import android.util.Log
import androidx.core.graphics.scale
import androidx.core.net.toUri
import com.shabinder.jaudiotagger.audio.AudioFileIO
import com.shabinder.jaudiotagger.tag.FieldKey
import com.shabinder.jaudiotagger.tag.images.Artwork
import com.tejasnair.apollo.data.model.Song
import com.tejasnair.apollo.data.repository.SongRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileNotFoundException
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream

internal fun parseTrackComponent(raw: String): Int? =
    raw.substringBefore('/').trim().trimStart('0').toIntOrNull()

internal fun sanitizeFileName(
    album: String,
    title: String,
    artists: String,
    discNumber: Int,
    trackNumber: Int,
    extension: String
): String =
    "$album - $title ($artists) $discNumber.$trackNumber.$extension"
        .replace(Regex("""[\\/:*?"<>|#%\u0000]"""), "_")

/** Returns [desired], or the same name with a number added if a file is already there. */
internal fun uniqueDestination(desired: File): File {
    if (!desired.exists()) return desired
    return generateSequence(2) { it + 1 }
        .map { File(desired.parentFile, "${desired.nameWithoutExtension} ($it).${desired.extension}") }
        .first { !it.exists() }
}

/**
 * Moves a newly copied file into the library without ever touching a file that is already there.
 * Returns null, after deleting only [tempFile], when [existingFile] is present on disk.
 */
internal fun placeImportedFile(tempFile: File, desired: File, existingFile: File?): File? {
    if (existingFile?.exists() == true) {
        tempFile.delete()
        return null
    }
    val destination = uniqueDestination(desired)
    return if (tempFile.renameTo(destination)) destination else tempFile
}

/** What was read from a file. [hasTitle] is false if the title had to come from the file's name. */
internal data class ScannedSong(val song: Song, val hasTitle: Boolean)

/**
 * The song in the library that this one is a copy of, out of [matches] with the same title, artist and
 * album. File names like "Track 1" are shared by different songs, so those have to be as long too.
 */
internal fun findDuplicate(scanned: ScannedSong, matches: List<Song>): Song? =
    if (scanned.hasTitle) matches.firstOrNull()
    else matches.firstOrNull { it.duration == scanned.song.duration }

private const val TEMP_PREFIX = "temp_"

private class ImportException(val reason: ImportFailure, cause: Throwable? = null) : Exception(reason.message, cause)

class MediaScanner(
    private val context: Context,
    private val songRepository: SongRepository
) {

    private val musicFolder = File(context.filesDir, "music_library")

    /** Clears up copies that were cut short when the app was closed. Only call this while nothing is importing. */
    suspend fun deleteLeftovers() = withContext(Dispatchers.IO) {
        val leftovers = musicFolder.listFiles { file -> file.name.startsWith(TEMP_PREFIX) }.orEmpty()
        if (leftovers.isEmpty()) return@withContext
        // A song keeps its temporary name if it couldn't be given a proper one
        val inUse = songRepository.getFilePaths()
        leftovers.filter { it.absolutePath !in inUse }.forEach { it.delete() }
    }

    // Public Entry Point

    /**
     * Copies a file into the library. A song that is already there is left as it is. [onProgress] is told
     * how much has been copied, from 0 to 1.
     */
    suspend fun importFile(
        file: UploadFile,
        onProgress: (Float) -> Unit
    ): ImportResult = withContext(Dispatchers.IO) {
        var tempFile: File? = null
        try {
            val copy = copyToInternalStorage(file, onProgress).also { tempFile = it }
            addToLibrary(copy, titleFromFileName(file.name))
        } catch (e: CancellationException) {
            tempFile?.delete()
            throw e
        } catch (e: ImportException) {
            Log.w("MediaScanner", "Could not import a file: ${e.reason}", e)
            tempFile?.delete()
            ImportResult.Failed(e.reason)
        } catch (e: Exception) {
            Log.e("MediaScanner", "Unexpected import error", e)
            tempFile?.delete()
            ImportResult.Failed(ImportFailure.UNKNOWN)
        } catch (e: OutOfMemoryError) {
            // From a huge cover, for example. Crashing here would crash again each time the upload carries on
            Log.e("MediaScanner", "A file was too large to import", e)
            tempFile?.delete()
            ImportResult.Failed(ImportFailure.UNREADABLE)
        }
    }

    private suspend fun addToLibrary(tempFile: File, fallbackTitle: String): ImportResult {
        val scanned = try {
            extractMetadata(tempFile, fallbackTitle)
        } catch (e: Exception) {
            throw ImportException(ImportFailure.UNREADABLE, e)
        }
        val song = scanned.song

        val formattedName = sanitizeFileName(
            album = song.album,
            title = song.title,
            artists = song.artists,
            discNumber = song.discNumber,
            trackNumber = song.trackNumber,
            extension = tempFile.extension
        )

        // Look for a duplicate before moving anything, so the original file is never replaced
        val existingSong = findDuplicate(scanned, songRepository.findSongsLike(song))
        val destinationFile = placeImportedFile(
            tempFile = tempFile,
            desired = File(tempFile.parentFile, formattedName),
            existingFile = existingSong?.let { File(it.filePath) }
        )

        if (destinationFile == null) {
            song.songArtUri?.let { File(it).delete() }
            return ImportResult.Duplicate
        }

        if (existingSong != null) {
            // The song is listed but its audio file is missing, so this upload repairs it
            songRepository.updateSong(
                existingSong.copy(
                    filePath = destinationFile.absolutePath,
                    songArtUri = existingSong.songArtUri ?: song.songArtUri
                )
            )
            if (existingSong.songArtUri != null) song.songArtUri?.let { File(it).delete() }
            return ImportResult.Added
        }

        song.songArtUri?.let(CoverGlow::create)
        songRepository.insert(song.copy(filePath = destinationFile.absolutePath))
        return ImportResult.Added
    }

    // File Copying

    private fun copyToInternalStorage(file: UploadFile, onProgress: (Float) -> Unit): File {
        val fileUri = file.uri.toUri()
        val extension = audioExtension(file.name, context.contentResolver.getType(fileUri))
            ?: throw ImportException(ImportFailure.UNSUPPORTED)
        musicFolder.mkdirs()
        val destination = File(musicFolder, "$TEMP_PREFIX${System.currentTimeMillis()}.$extension")

        try {
            val input = context.contentResolver.openInputStream(fileUri)
                ?: throw ImportException(ImportFailure.NO_ACCESS)
            input.use {
                FileOutputStream(destination).use { output -> it.copyWithProgress(output, file.size, onProgress) }
            }
        } catch (e: ImportException) {
            throw e
        } catch (e: Exception) {
            destination.delete()
            val isFull = ((e.cause as? ErrnoException)?.errno == OsConstants.ENOSPC)
            val isMissing = e is SecurityException || e is FileNotFoundException
            throw ImportException(
                when {
                    isFull -> ImportFailure.NO_SPACE
                    isMissing -> ImportFailure.NO_ACCESS
                    else -> ImportFailure.UNREADABLE
                },
                e
            )
        }
        return destination
    }

    private fun InputStream.copyWithProgress(output: OutputStream, size: Long, onProgress: (Float) -> Unit) {
        val buffer = ByteArray(256 * 1024)
        var copied = 0L
        while (true) {
            val count = read(buffer)
            if (count < 0) break
            output.write(buffer, 0, count)
            copied += count
            // Not every file says how big it is
            if (size > 0) onProgress((copied.toFloat() / size).coerceAtMost(1f))
        }
    }

    // Metadata Extraction

    private fun extractMetadata(file: File, fallbackTitle: String): ScannedSong {
        return try {
            extractWithJAudioTagger(file, fallbackTitle)
        } catch (e: Exception) {
            Log.w("MediaScanner", "JAudioTagger failed for ${file.name}, falling back", e)
            extractWithRetriever(file, fallbackTitle)
        }
    }

    private fun extractWithJAudioTagger(file: File, fallbackTitle: String): ScannedSong {
        val audioFile = AudioFileIO.read(file)
        val tag = audioFile.tag
        val header = audioFile.audioHeader

        fun field(key: FieldKey) = tag?.getFirst(key)?.takeIf { it.isNotBlank() }

        val title       = field(FieldKey.TITLE)
        val artist      = field(FieldKey.ARTIST)      ?: "Unknown Artist"
        val album       = field(FieldKey.ALBUM)       ?: "Unknown Album"
        val albumArtist = field(FieldKey.ALBUM_ARTIST) ?: artist
        val year        = field(FieldKey.YEAR)
        val track       = field(FieldKey.TRACK)?.let(::parseTrackComponent)  ?: 1
        val disc        = field(FieldKey.DISC_NO)?.let(::parseTrackComponent) ?: 1
        val duration    = (header.trackLength * 1000).toLong()

        val savedArtPath = extractArt(tag?.firstArtwork, file.nameWithoutExtension)

        Log.d("MediaScanner", "JAudioTagger — title=$title artist=$artist album=$album")

        val song = Song(
            filePath     = file.absolutePath,
            title        = title ?: fallbackTitle,
            artists      = artist,
            album        = album,
            albumArtists = albumArtist,
            duration     = duration,
            discNumber   = disc,
            trackNumber  = track,
            year         = year,
            songArtUri   = savedArtPath
        )
        return ScannedSong(song, hasTitle = title != null)
    }

    private fun extractWithRetriever(file: File, fallbackTitle: String): ScannedSong {
        val retriever = android.media.MediaMetadataRetriever()
        try {
            retriever.setDataSource(file.absolutePath)

            fun meta(key: Int) = retriever.extractMetadata(key)

            if (meta(android.media.MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == null) {
                throw ImportException(ImportFailure.UNREADABLE)
            }

            val artist = meta(android.media.MediaMetadataRetriever.METADATA_KEY_ARTIST)
                ?: "Unknown Artist"
            val album  = meta(android.media.MediaMetadataRetriever.METADATA_KEY_ALBUM)
                ?: "Unknown Album"

            val artPath = try {
                retriever.embeddedPicture?.let {
                    saveArtToInternalStorage(downscaleArtIfNeeded(it, 600), file.nameWithoutExtension)
                }
            } catch (e: Exception) { null }

            val title = meta(android.media.MediaMetadataRetriever.METADATA_KEY_TITLE)?.takeIf { it.isNotBlank() }
            val song = Song(
                filePath     = file.absolutePath,
                title        = title ?: fallbackTitle,
                artists      = artist,
                album        = album,
                albumArtists = meta(android.media.MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST) ?: artist,
                duration     = meta(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L,
                discNumber   = meta(android.media.MediaMetadataRetriever.METADATA_KEY_DISC_NUMBER)?.let(::parseTrackComponent) ?: 1,
                trackNumber  = meta(android.media.MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER)?.let(::parseTrackComponent) ?: 1,
                year         = meta(android.media.MediaMetadataRetriever.METADATA_KEY_YEAR),
                songArtUri   = artPath
            )
            return ScannedSong(song, hasTitle = title != null)
        } finally {
            retriever.release()
        }
    }

    // Art Handling

    private fun extractArt(artwork: Artwork?, uniqueKey: String): String? {
        artwork ?: return null
        return try {
            val scaled = downscaleArtIfNeeded(artwork.binaryData, maxDimension = 600)
            saveArtToInternalStorage(scaled, uniqueKey)
        } catch (e: Exception) {
            Log.w("MediaScanner", "Art extraction failed: ${e.message}")
            null
        }
    }

    private fun downscaleArtIfNeeded(bytes: ByteArray, maxDimension: Int): ByteArray {
        return try {
            val bitmap = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                ?: return bytes
            val scale = minOf(
                maxDimension.toFloat() / bitmap.width,
                maxDimension.toFloat() / bitmap.height,
                1.0f
            )
            if (scale >= 1.0f) return bytes
            val scaled = bitmap.scale(
                (bitmap.width * scale).toInt(),
                (bitmap.height * scale).toInt()
            )
            val out = java.io.ByteArrayOutputStream()
            scaled.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, out)
            bitmap.recycle()
            scaled.recycle()
            out.toByteArray()
        } catch (e: Exception) {
            Log.w("MediaScanner", "Art downscale failed", e)
            bytes
        }
    }

    private fun saveArtToInternalStorage(bytes: ByteArray, uniqueKey: String): String {
        val dir = File(context.filesDir, "album_art").apply { mkdirs() }
        val file = File(dir, "art_${uniqueKey.hashCode()}.jpg")
        FileOutputStream(file).use { it.write(bytes) }
        return file.absolutePath
    }
}
