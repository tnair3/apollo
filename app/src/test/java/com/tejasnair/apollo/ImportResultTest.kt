package com.tejasnair.apollo

import com.tejasnair.apollo.data.local.files.ImportCounts
import com.tejasnair.apollo.data.local.files.ImportFailure
import com.tejasnair.apollo.data.local.files.ImportResult
import com.tejasnair.apollo.data.local.files.ScannedSong
import com.tejasnair.apollo.data.local.files.audioExtension
import com.tejasnair.apollo.data.local.files.findDuplicate
import com.tejasnair.apollo.data.local.files.isSong
import com.tejasnair.apollo.data.local.files.titleFromFileName
import com.tejasnair.apollo.data.model.Song
import org.junit.Assert.assertEquals
import org.junit.Test

class ImportResultTest {

    private fun song(title: String, duration: Long) = Song(
        songId = "$title $duration",
        filePath = "",
        title = title,
        duration = duration,
        artists = "Unknown Artist",
        album = "Unknown Album",
        albumArtists = "Unknown Artist"
    )

    @Test
    fun filesKeepTheirOwnType() {
        assertEquals("ogg", audioExtension("Song.ogg", "application/ogg"))
        assertEquals("aac", audioExtension("Song.AAC", "audio/mpeg"))
        assertEquals("m4a", audioExtension("Song.mp4", null))
        assertEquals("mp3", audioExtension("Vol. 1.mp3", null))
    }

    @Test
    fun aFileWithoutAnEnding_goesByWhatThePhoneSaysItIs() {
        assertEquals("ogg", audioExtension("Song", "audio/ogg"))
        assertEquals("aac", audioExtension(null, "audio/aac-adts"))
        assertEquals("m4a", audioExtension(null, "audio/alac"))
        assertEquals("mp3", audioExtension("Vol. 1", "audio/mpeg"))
    }

    @Test
    fun otherTypes_areNotSupported() {
        assertEquals(null, audioExtension("Song.wma", "audio/x-ms-wma"))
        assertEquals(null, audioExtension("Cover.jpg", "image/jpeg"))
        assertEquals(null, audioExtension(null, null))
        assertEquals(null, audioExtension("Mix.m3u", "audio/x-mpegurl"))
    }

    @Test
    fun onlySongs_areTakenFromAFolder() {
        assertEquals(true, isSong("Undertow.flac", "audio/flac"))
        assertEquals(false, isSong("cover.jpg", "image/jpeg"))
        assertEquals(false, isSong("._Undertow.flac", "audio/flac"))
    }

    @Test
    fun songsWithoutATitle_useTheirFileName() {
        assertEquals("01 - Undertow", titleFromFileName("01 - Undertow.flac"))
        assertEquals("Mr. Blue", titleFromFileName("Mr. Blue"))
        assertEquals("Unknown Song", titleFromFileName(".mp3"))
        assertEquals("Unknown Song", titleFromFileName(null))
    }

    @Test
    fun songsWithTheSameTags_areDuplicates() {
        val inLibrary = song("Undertow", 200_000)
        assertEquals(inLibrary, findDuplicate(ScannedSong(song("Undertow", 201_000), hasTitle = true), listOf(inLibrary)))
    }

    @Test
    fun untaggedFilesWithTheSameName_areOnlyDuplicatesIfTheyAreAsLong() {
        val matches = listOf(song("Track 1", 180_000), song("Track 1", 240_000))
        assertEquals(matches[1], findDuplicate(ScannedSong(song("Track 1", 240_000), hasTitle = false), matches))
        assertEquals(null, findDuplicate(ScannedSong(song("Track 1", 90_000), hasTitle = false), matches))
    }

    @Test
    fun theSummary_onlyMentionsWhatHappened() {
        val failed = ImportResult.Failed(ImportFailure.UNREADABLE)
        assertEquals("1 added", (ImportCounts() + ImportResult.Added).summary())
        assertEquals("1 duplicate", (ImportCounts() + ImportResult.Duplicate).summary())
        assertEquals(
            "5 added · 2 duplicates · 1 failed",
            (ImportCounts(added = 5, duplicates = 1) + ImportResult.Duplicate + failed).summary()
        )
    }
}
