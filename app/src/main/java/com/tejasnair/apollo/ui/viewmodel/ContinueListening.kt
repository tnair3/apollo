package com.tejasnair.apollo.ui.viewmodel

import com.tejasnair.apollo.data.model.PlaybackSession
import com.tejasnair.apollo.data.model.PlaybackSource
import com.tejasnair.apollo.data.model.PlaylistSummary
import com.tejasnair.apollo.data.model.Song
import com.tejasnair.apollo.data.model.VinylSummary
import com.tejasnair.apollo.data.model.splitSongIds

/** This close to the end, the last song counts as finished. */
private const val NEARLY_OVER_MS = 2_000L

/**
 * What was played last, and where it got to. [name] and [detail] are for the album, playlist or vinyl it
 * came from, and are null for songs played from the library or favourites.
 */
data class ContinueListening(
    val source: QueueSource,
    val songs: List<Song>,
    val index: Int,
    val positionMs: Long,
    val name: String? = null,
    val detail: String? = null,
    val cover: String? = null,
    val playlist: PlaylistSummary? = null,
    val sideName: String? = null
) {
    private val durationMs: Long = songs.sumOf { it.duration }

    /** The cover to show for the song at [index]: the vinyl's or playlist's own, or else the song's. */
    fun coverAt(index: Int): String? = when {
        playlist != null -> playlist.playlist.playlistArtUri ?: playlist.covers.firstOrNull()
        sideName != null -> cover
        else -> songs[index].songArtUri
    }

    /** How long is left after [positionMs] of the song at [index]. */
    fun timeLeft(index: Int, positionMs: Long): Long =
        (durationMs - songs.take(index).sumOf { it.duration } - positionMs).coerceIn(0L, durationMs)

    /** How much of it has been played by then, from 0 to 1. */
    fun progress(index: Int, positionMs: Long): Float =
        if (durationMs > 0) 1f - timeLeft(index, positionMs) / durationMs.toFloat() else 0f
}

/** Works out what to continue from the saved [session], leaving out anything deleted since. */
internal fun continueListening(
    session: PlaybackSession?,
    library: List<Song>,
    playlists: List<PlaylistSummary>,
    vinyls: List<VinylSummary>
): ContinueListening? {
    if (session == null) return null
    val songsById = library.associateBy { it.songId }

    if (session.source == PlaybackSource.VINYL) {
        vinyls.find { it.vinyl.vinylId == session.sourceId }?.let { return continueVinyl(it, songsById) }
    }

    val ids = splitSongIds(session.queueSongIds)
    val savedIndex =
        if (ids.getOrNull(session.queueIndex) == session.songId) session.queueIndex else ids.indexOf(session.songId)
    val songs = ids.mapNotNull { songsById[it] }
    if (songs.isEmpty()) return null

    // The song after it, if the one that was playing has been deleted
    val index = ids.take(savedIndex.coerceAtLeast(0)).count { it in songsById }.coerceAtMost(songs.lastIndex)
    val positionMs = if (songs[index].songId == session.songId) session.positionMs else 0L
    val isOver = index == songs.lastIndex && positionMs >= songs[index].duration - NEARLY_OVER_MS

    val playlist = if (session.source == PlaybackSource.PLAYLIST) {
        playlists.find { it.playlist.playlistId == session.sourceId }
    } else null
    val isAlbum = session.source == PlaybackSource.ALBUM

    return ContinueListening(
        source = when {
            // What it came from has been deleted, but its songs are still there
            session.source == PlaybackSource.VINYL -> QueueSource.Library
            session.source == PlaybackSource.PLAYLIST && playlist == null -> QueueSource.Library
            else -> QueueSource(session.source, session.sourceId, session.sourceArtist)
        },
        songs = songs,
        index = if (isOver) 0 else index,
        positionMs = if (isOver) 0L else positionMs,
        name = if (isAlbum) session.sourceId else playlist?.playlist?.playlistName,
        detail = if (isAlbum) session.sourceArtist else null,
        playlist = playlist
    )
}

// A vinyl keeps its own place, which moves on to the next side when one finishes
private fun continueVinyl(summary: VinylSummary, songsById: Map<String, Song>): ContinueListening? {
    val start = summary.start ?: return null
    val songs = summary.sides.first { it.sideId == start.sideId }.songIds.mapNotNull { songsById[it] }
    val index = songs.indexOfFirst { it.songId == start.songId }
    if (index < 0) return null
    return ContinueListening(
        source = QueueSource.vinyl(summary.vinyl.vinylId, start.sideId),
        songs = songs,
        index = index,
        positionMs = start.positionMs,
        name = summary.vinyl.title,
        detail = summary.vinyl.artist,
        cover = summary.vinyl.coverArtUri,
        sideName = start.sideName
    )
}
