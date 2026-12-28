package com.tejasnair.apollo.ui.viewmodel

import com.tejasnair.apollo.data.model.AlbumSummary
import com.tejasnair.apollo.data.model.Pin
import com.tejasnair.apollo.data.model.PinType
import com.tejasnair.apollo.data.model.PlaylistSummary
import com.tejasnair.apollo.data.model.Song
import com.tejasnair.apollo.data.model.VinylSummary

private const val WEEK_MS = 7 * 24 * 60 * 60 * 1000L

/** Something pinned to Home, together with what it is. */
sealed interface PinnedItem {
    val pin: Pin
    val title: String

    data class OfSong(override val pin: Pin, val song: Song) : PinnedItem {
        override val title get() = song.title
    }

    data class OfAlbum(override val pin: Pin, val album: AlbumSummary) : PinnedItem {
        override val title get() = album.album
    }

    data class OfPlaylist(override val pin: Pin, val playlist: PlaylistSummary) : PinnedItem {
        override val title get() = playlist.playlist.playlistName
    }

    data class OfVinyl(override val pin: Pin, val vinyl: VinylSummary) : PinnedItem {
        override val title get() = vinyl.vinyl.title
    }
}

/** Finds what each of the [pins] is, in the same order. Any that aren't there are left out. */
internal fun pinnedItems(
    pins: List<Pin>,
    songs: List<Song>,
    albums: List<AlbumSummary>,
    playlists: List<PlaylistSummary>,
    vinyls: List<VinylSummary>
): List<PinnedItem> = pins.mapNotNull { pin ->
    when (pin.type) {
        PinType.SONG -> songs.find { it.songId == pin.itemId }?.let { PinnedItem.OfSong(pin, it) }
        PinType.ALBUM -> albums.find { it.album == pin.itemId && it.albumArtists == pin.albumArtist }
            ?.let { PinnedItem.OfAlbum(pin, it) }
        PinType.PLAYLIST -> playlists.find { it.playlist.playlistId == pin.itemId }
            ?.let { PinnedItem.OfPlaylist(pin, it) }
        PinType.VINYL -> vinyls.find { it.vinyl.vinylId == pin.itemId }?.let { PinnedItem.OfVinyl(pin, it) }
    }
}

/** Moves the pin at [from] to [to], or returns null if there is no such place. */
internal fun movedPins(pins: List<Pin>, from: Int, to: Int): List<Pin>? =
    if (from !in pins.indices || to !in pins.indices) null
    else pins.toMutableList().apply { add(to, removeAt(from)) }

/** The songs added last, newest first. */
internal fun recentlyAdded(songs: List<Song>, limit: Int = 8): List<Song> =
    songs.sortedByDescending { it.dateAdded }.take(limit)

internal fun addedThisWeek(songs: List<Song>, now: Long): Int = songs.count { now - it.dateAdded < WEEK_MS }
