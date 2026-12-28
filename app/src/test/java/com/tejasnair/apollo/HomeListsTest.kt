package com.tejasnair.apollo

import com.tejasnair.apollo.data.model.AlbumSummary
import com.tejasnair.apollo.data.model.Pin
import com.tejasnair.apollo.data.model.PinType
import com.tejasnair.apollo.data.model.Playlist
import com.tejasnair.apollo.data.model.PlaylistSummary
import com.tejasnair.apollo.data.model.Song
import com.tejasnair.apollo.data.model.Vinyl
import com.tejasnair.apollo.data.model.VinylSummary
import com.tejasnair.apollo.ui.viewmodel.addedThisWeek
import com.tejasnair.apollo.ui.viewmodel.movedPins
import com.tejasnair.apollo.ui.viewmodel.pinnedItems
import com.tejasnair.apollo.ui.viewmodel.recentlyAdded
import org.junit.Assert.assertEquals
import org.junit.Test

class HomeListsTest {

    private fun song(id: String, added: Long = 0) = Song(
        songId = id, filePath = "/$id", title = "Song $id", duration = 1000,
        artists = "", album = "", albumArtists = "", dateAdded = added
    )

    private fun pin(type: PinType, id: String, artist: String = "") = Pin(type, id, artist, position = 0)

    @Test
    fun pins_keepTheirOrderAndFindTheRightItem() {
        val items = pinnedItems(
            pins = listOf(
                pin(PinType.VINYL, "v"), pin(PinType.ALBUM, "Same name", "Second"), pin(PinType.SONG, "deleted"),
                pin(PinType.SONG, "s"), pin(PinType.PLAYLIST, "p")
            ),
            songs = listOf(song("s")),
            albums = listOf("First", "Second").map { AlbumSummary("Same name", it, null, null, null, 1) },
            playlists = listOf(PlaylistSummary(Playlist("p", "Focus", null))),
            vinyls = listOf(VinylSummary(Vinyl("v", "Late Drives", null, null)))
        )
        assertEquals(listOf("Late Drives", "Same name", "Song s", "Focus"), items.map { it.title })
        assertEquals("Second", items[1].pin.albumArtist)
    }

    @Test
    fun pins_canBeMovedOnePlace() {
        val pins = listOf("a", "b", "c").map { pin(PinType.SONG, it) }
        assertEquals(listOf("b", "a", "c"), movedPins(pins, from = 1, to = 0)?.map { it.itemId })
        assertEquals(listOf("a", "c", "b"), movedPins(pins, from = 1, to = 2)?.map { it.itemId })
        assertEquals(null, movedPins(pins, from = 2, to = 3))
    }

    @Test
    fun recentSongs_areNewestFirst() {
        val songs = listOf(song("old", added = 1), song("new", added = 3), song("middle", added = 2))
        assertEquals(listOf("new", "middle"), recentlyAdded(songs, limit = 2).map { it.songId })
    }

    @Test
    fun songsAddedThisWeek_areCounted() {
        val day = 24 * 60 * 60 * 1000L
        val songs = listOf(song("today", added = 10 * day), song("sixDays", added = 4 * day), song("older", added = 2 * day))
        assertEquals(2, addedThisWeek(songs, now = 10 * day))
    }
}
