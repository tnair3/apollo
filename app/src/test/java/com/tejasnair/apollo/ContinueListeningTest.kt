package com.tejasnair.apollo

import com.tejasnair.apollo.data.model.PlaybackSession
import com.tejasnair.apollo.data.model.PlaybackSource
import com.tejasnair.apollo.data.model.Playlist
import com.tejasnair.apollo.data.model.PlaylistSummary
import com.tejasnair.apollo.data.model.SideSummary
import com.tejasnair.apollo.data.model.Song
import com.tejasnair.apollo.data.model.Vinyl
import com.tejasnair.apollo.data.model.VinylSummary
import com.tejasnair.apollo.ui.components.currentIndex
import com.tejasnair.apollo.ui.viewmodel.QueueSource
import com.tejasnair.apollo.ui.viewmodel.continueListening
import org.junit.Assert.assertEquals
import org.junit.Test

class ContinueListeningTest {

    private fun song(id: String) = Song(
        songId = id, filePath = "/$id", title = id, duration = 100_000,
        artists = "Artist", album = "Album", albumArtists = "Artist"
    )

    private val library = listOf("a", "b", "c", "d").map(::song)

    private fun session(
        source: PlaybackSource, sourceId: String? = null, queue: String = "a,b,c,d", index: Int = 1, positionMs: Long = 40_000
    ) = PlaybackSession(
        source = source, sourceId = sourceId, sourceArtist = "Artist", queueSongIds = queue,
        queueIndex = index, songId = queue.split(",")[index], positionMs = positionMs
    )

    private fun resume(session: PlaybackSession?, songs: List<Song> = library, vinyls: List<VinylSummary> = emptyList()) =
        continueListening(session, songs, listOf(PlaylistSummary(Playlist("p", "Focus", null))), vinyls)

    @Test
    fun anAlbum_continuesFromTheSameSongAndPlace() {
        val item = resume(session(PlaybackSource.ALBUM, "Album"))!!
        assertEquals("Album", item.name)
        assertEquals(1, item.index)
        assertEquals(40_000L, item.positionMs)
        assertEquals(260_000L, item.timeLeft(item.index, item.positionMs))
        assertEquals(0.35f, item.progress(item.index, item.positionMs), 0.001f)
    }

    @Test
    fun deletedSongs_areLeftOut() {
        val withoutFirst = resume(session(PlaybackSource.LIBRARY), library.drop(1))!!
        assertEquals("b", withoutFirst.songs[withoutFirst.index].songId)
        assertEquals(40_000L, withoutFirst.positionMs)

        // The one that was playing makes way for the song after it, from its start
        val withoutCurrent = resume(session(PlaybackSource.LIBRARY), library.filter { it.songId != "b" })!!
        assertEquals("c", withoutCurrent.songs[withoutCurrent.index].songId)
        assertEquals(0L, withoutCurrent.positionMs)

        assertEquals(null, resume(session(PlaybackSource.LIBRARY), emptyList()))
        assertEquals(null, resume(null))
    }

    @Test
    fun aFinishedQueue_startsAgain() {
        val item = resume(session(PlaybackSource.LIBRARY, index = 3, positionMs = 99_500))!!
        assertEquals(0, item.index)
        assertEquals(0L, item.positionMs)
    }

    @Test
    fun aDeletedPlaylist_stillPlaysItsSongs() {
        assertEquals("Focus", resume(session(PlaybackSource.PLAYLIST, "p"))!!.name)
        val deleted = resume(session(PlaybackSource.PLAYLIST, "gone"))!!
        assertEquals(null, deleted.name)
        assertEquals(QueueSource.Library, deleted.source)
    }

    @Test
    fun aVinyl_continuesFromItsOwnPlace() {
        val sides = listOf(
            SideSummary("A", "Side A", listOf("a", "b"), listOf(100_000, 100_000)),
            SideSummary("B", "Side B", listOf("c", "d"), listOf(100_000, 100_000))
        )
        val vinyl = Vinyl("v", "Late Drives", "Various", null, lastSideId = "B", lastSongId = "d", lastPositionMs = 5_000)
        // Saved on side A, which has finished since
        val item = resume(session(PlaybackSource.VINYL, "v", queue = "a,b"), vinyls = listOf(VinylSummary(vinyl, sides)))!!
        assertEquals("Side B", item.sideName)
        assertEquals("d", item.songs[item.index].songId)
        assertEquals(5_000L, item.positionMs)
        assertEquals(QueueSource.vinyl("v", "B"), item.source)
    }

    @Test
    fun theCard_followsThePlayer() {
        val item = resume(session(PlaybackSource.LIBRARY, queue = "a,b,a,c"))!!
        assertEquals(2, currentIndex(item, "a", queueIndex = 2)) // Not the first of the two
        assertEquals(3, currentIndex(item, "c", queueIndex = 1)) // Moved in the queue since it was saved
        assertEquals(item.index, currentIndex(item, "new", queueIndex = 0))
    }

    @Test
    fun theCard_usesTheCoverItShows() {
        val songs = library.map { it.copy(songArtUri = "/${it.songId}.jpg") }
        val fromLibrary = resume(session(PlaybackSource.LIBRARY), songs)!!
        assertEquals("/c.jpg", fromLibrary.coverAt(2))

        val mixed = PlaylistSummary(Playlist("p", "Focus", null), covers = listOf("/a.jpg", "/b.jpg"))
        val own = mixed.copy(playlist = Playlist("p", "Focus", "/focus.jpg"))
        val fromPlaylist = session(PlaybackSource.PLAYLIST, "p")
        assertEquals("/a.jpg", continueListening(fromPlaylist, songs, listOf(mixed), emptyList())!!.coverAt(2))
        assertEquals("/focus.jpg", continueListening(fromPlaylist, songs, listOf(own), emptyList())!!.coverAt(2))
    }
}
