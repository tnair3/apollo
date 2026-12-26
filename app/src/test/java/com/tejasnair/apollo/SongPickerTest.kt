package com.tejasnair.apollo

import com.tejasnair.apollo.data.model.Song
import com.tejasnair.apollo.ui.navigation.PLAYLIST_PICKER_ROUTE
import com.tejasnair.apollo.ui.navigation.showsDock
import com.tejasnair.apollo.ui.screens.songsMatching
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SongPickerTest {

    private fun song(title: String, artist: String, album: String) = Song(
        songId = title, filePath = "", title = title, duration = 0, artists = artist, album = album, albumArtists = artist
    )

    private val songs = listOf(
        song("Snowline", "Slow Atlas", "First Snow"),
        song("afterimage", "Halden", "Parallax"),
        song("Cartography", "Slow Atlas", "Maps")
    )

    private fun titles(query: String) = songsMatching(songs, query).map { it.title }

    @Test
    fun search_looksInTitleArtistAndAlbum() {
        assertEquals(listOf("Cartography"), titles("carto"))
        assertEquals(listOf("Cartography", "Snowline"), titles("SLOW atlas"))
        assertEquals(listOf("afterimage"), titles(" parallax "))
        assertEquals(emptyList<String>(), titles("nothing"))
    }

    @Test
    fun emptySearch_showsEverythingByTitle() {
        assertEquals(listOf("afterimage", "Cartography", "Snowline"), titles(""))
    }

    @Test
    fun picker_hidesTheDock() {
        assertFalse(showsDock(PLAYLIST_PICKER_ROUTE))
        assertTrue(showsDock("playlist/{playlistId}"))
    }
}
