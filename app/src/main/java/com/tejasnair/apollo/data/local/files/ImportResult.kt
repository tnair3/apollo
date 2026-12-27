package com.tejasnair.apollo.data.local.files

import java.util.Locale

/** What happened to one file that was uploaded. */
sealed interface ImportResult {
    data object Added : ImportResult
    data object Duplicate : ImportResult
    data class Failed(val reason: ImportFailure) : ImportResult
}

enum class ImportFailure(val message: String) {
    UNSUPPORTED("This type of file isn't supported"),
    NO_ACCESS("The file could not be opened"),
    UNREADABLE("The file could not be read"),
    NO_SPACE("There isn't enough storage space"),
    UNKNOWN("Something went wrong")
}

/** How many files of an upload ended in each way. */
data class ImportCounts(val added: Int = 0, val duplicates: Int = 0, val failed: Int = 0) {

    operator fun plus(result: ImportResult): ImportCounts = when (result) {
        ImportResult.Added -> copy(added = added + 1)
        ImportResult.Duplicate -> copy(duplicates = duplicates + 1)
        is ImportResult.Failed -> copy(failed = failed + 1)
    }

    /** Such as "5 added · 1 duplicate · 1 failed", leaving out any that didn't happen. */
    fun summary(): String = listOfNotNull(
        "$added added".takeIf { added > 0 || duplicates + failed == 0 },
        (if (duplicates == 1) "1 duplicate" else "$duplicates duplicates").takeIf { duplicates > 0 },
        "$failed failed".takeIf { failed > 0 }
    ).joinToString(" · ")
}

private val fileTypes = mapOf(
    "mp3" to "mp3",
    "flac" to "flac",
    "wav" to "wav",
    "m4a" to "m4a",
    "mp4" to "m4a",
    "ogg" to "ogg",
    "oga" to "ogg",
    "opus" to "opus",
    "aac" to "aac"
)

/**
 * The ending to save an audio file with, or null if the app can't play it. The file's own [name] comes
 * first, as phones don't agree on what to call each type.
 */
internal fun audioExtension(name: String?, mimeType: String?): String? {
    fileTypes[name?.substringAfterLast('.', "")?.lowercase(Locale.ROOT)]?.let { return it }

    val type = mimeType?.lowercase(Locale.ROOT) ?: return null
    return when {
        "flac" in type -> "flac"
        "wav" in type -> "wav"
        "m4a" in type || "mp4" in type || "alac" in type -> "m4a"
        "aac" in type -> "aac"
        "opus" in type -> "opus"
        "ogg" in type || "vorbis" in type -> "ogg"
        // Playlist files are called mpegurl
        "url" in type -> null
        "mpeg" in type || "mp3" in type -> "mp3"
        else -> null
    }
}

/** What to call a song that has no title of its own. */
internal fun titleFromFileName(name: String?): String {
    val file = name.orEmpty().trim()
    // Only an ending that is a file type is taken off, so "Mr. Blue" stays whole
    val hasType = file.substringAfterLast('.', "").lowercase(Locale.ROOT) in fileTypes
    return (if (hasType) file.substringBeforeLast('.') else file).trim().ifEmpty { "Unknown Song" }
}
