package com.tejasnair.apollo.ui.screens

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.tejasnair.apollo.data.model.Song
import com.tejasnair.apollo.ui.components.LocalDockPadding
import com.tejasnair.apollo.ui.components.SongCard
import com.tejasnair.apollo.ui.components.SongSheet
import com.tejasnair.apollo.ui.navigation.openAlbum
import com.tejasnair.apollo.ui.viewmodel.LibraryViewModel
import com.tejasnair.apollo.ui.viewmodel.PlaybackViewModel
import com.tejasnair.apollo.ui.viewmodel.QueueSource
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds

/** How long the header has to stay the same height before rows glide again. */
private const val HEADER_SETTLE_MILLIS = 80L

private val rowGlide = spring(
    stiffness = Spring.StiffnessMediumLow,
    visibilityThreshold = IntOffset.VisibilityThreshold
)

/** The library's songs tab. Playing from a song's sheet queues all of [songs], in the order shown. */
@Composable
fun SongsTab(
    songs: List<Song>,
    listState: LazyListState,
    headerHeight: Dp,
    libraryViewModel: LibraryViewModel,
    playbackViewModel: PlaybackViewModel,
    navController: NavController,
    onOpenPlayer: () -> Unit
) {
    var selectedSongId by remember { mutableStateOf<String?>(null) }

    // The header grows and shrinks with the search box. Rows have to move with it, not glide after it
    var settledHeight by remember { mutableStateOf(headerHeight) }
    LaunchedEffect(headerHeight) {
        delay(HEADER_SETTLE_MILLIS.milliseconds)
        settledHeight = headerHeight
    }
    val glide = if (headerHeight == settledHeight) rowGlide else null

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = LocalDockPadding.current),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        item(key = "header") { Spacer(Modifier.height(headerHeight)) }
        // Keys let the list tell which song went where, so rows glide to their places when sorted or searched
        items(songs, key = { it.songId }) { song ->
            SongCard(
                song = song,
                isCurrent = song.songId == playbackViewModel.currentSongId,
                isPlaying = playbackViewModel.isPlaying,
                onClick = { selectedSongId = song.songId },
                modifier = Modifier.animateItem(placementSpec = glide)
            )
        }
    }

    // Looked up each time, so the sheet shows changes such as favouriting
    songs.find { it.songId == selectedSongId }?.let { song ->
        SongSheet(
            song = song,
            playlist = songs,
            source = QueueSource.Library,
            playbackViewModel = playbackViewModel,
            libraryViewModel = libraryViewModel,
            onDelete = { libraryViewModel.deleteSong(it) },
            onDismiss = { selectedSongId = null },
            onOpenPlayer = onOpenPlayer,
            onGoToAlbum = { navController.openAlbum(song.album, song.albumArtists) }
        )
    }
}
