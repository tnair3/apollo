package com.tejasnair.apollo.data.local.files

/** A file chosen for upload. [result] is null until it has been dealt with. */
data class UploadFile(
    val uri: String,
    val name: String,
    val size: Long = 0,
    val result: ImportResult? = null
)

/**
 * The files of one upload. They wait in a backlog until it is started, and stay with their results once
 * it has finished, until those are cleared.
 */
data class UploadBatch(val files: List<UploadFile> = emptyList(), val isStarted: Boolean = false) {
    val done: Int = files.count { it.result != null }
    val size: Long get() = files.sumOf { it.size }

    /** The files that weren't added, either because they failed or because they are duplicates. */
    val notAdded: List<UploadFile> get() = files.filter { it.result != null && it.result != ImportResult.Added }

    /** Whether files have been chosen but the upload hasn't been started. */
    val isWaiting: Boolean get() = !isStarted && files.isNotEmpty()
    val isUploading: Boolean get() = isStarted && done < files.size
    val isFinished: Boolean get() = isStarted && files.isNotEmpty() && done == files.size

    /** How far through the upload is, with [fileProgress] of the current file. Only 100 once it has all finished. */
    fun percent(fileProgress: Float): Int = when {
        files.isEmpty() -> 0
        done == files.size -> 100
        else -> ((done + fileProgress.coerceIn(0f, 1f)) * 100 / files.size).toInt().coerceAtMost(99)
    }

    fun counts(): ImportCounts =
        files.mapNotNull { it.result }.fold(ImportCounts()) { counts, result -> counts + result }

    /** Adds files that aren't already in the batch. */
    fun withFiles(added: List<UploadFile>): UploadBatch {
        val known = files.mapTo(HashSet()) { it.uri }
        return copy(files = files + added.filter { known.add(it.uri) })
    }

    fun withResult(index: Int, result: ImportResult): UploadBatch =
        copy(files = files.mapIndexed { at, file -> if (at == index) file.copy(result = result) else file })
}

// A batch is saved as lines of text, in the order things happened. A finished file only adds a line, so
// a long upload doesn't write the whole list out again after every song

private const val FILE = "file"
private const val START = "start"
private const val DONE = "done"
private const val ADDED = "added"
private const val DUPLICATE = "duplicate"

internal const val START_LINE = "$START\n"

internal fun UploadFile.toLine(): String {
    // Names can have anything in them, even the characters that split up a line
    val plainName = name.replace(Regex("""[\t\r\n]"""), " ")
    return "$FILE\t$uri\t$size\t$plainName\n"
}

internal fun resultLine(index: Int, result: ImportResult): String {
    val outcome = when (result) {
        ImportResult.Added -> ADDED
        ImportResult.Duplicate -> DUPLICATE
        is ImportResult.Failed -> result.reason.name
    }
    return "$DONE\t$index\t$outcome\n"
}

internal fun UploadBatch.toLines(): String = buildString {
    files.forEach { append(it.toLine()) }
    if (isStarted) append(START_LINE)
    files.forEachIndexed { index, file -> file.result?.let { append(resultLine(index, it)) } }
}

/** Reads a saved batch. A last line that was cut off, by the app being closed as it was written, is left out. */
internal fun readBatch(text: String): UploadBatch {
    val files = mutableListOf<UploadFile>()
    var isStarted = false
    text.substringBeforeLast('\n', "").lineSequence().forEach { line ->
        val parts = line.split('\t')
        when (parts[0]) {
            FILE -> if (parts.size == 4) files += UploadFile(parts[1], parts[3], parts[2].toLongOrNull() ?: 0)
            START -> isStarted = true
            DONE -> {
                val index = parts.getOrNull(1)?.toIntOrNull() ?: return@forEach
                val file = files.getOrNull(index) ?: return@forEach
                files[index] = file.copy(result = readResult(parts.getOrNull(2)))
            }
        }
    }
    return UploadBatch(files, isStarted)
}

private fun readResult(outcome: String?): ImportResult = when (outcome) {
    ADDED -> ImportResult.Added
    DUPLICATE -> ImportResult.Duplicate
    else -> ImportResult.Failed(ImportFailure.entries.find { it.name == outcome } ?: ImportFailure.UNKNOWN)
}
