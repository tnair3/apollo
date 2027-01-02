package com.tejasnair.apollo.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.tejasnair.apollo.R
import com.tejasnair.apollo.data.model.Song
import com.tejasnair.apollo.ui.components.EmptyLibrary
import com.tejasnair.apollo.ui.components.LocalDockPadding
import com.tejasnair.apollo.ui.components.PageHeader
import com.tejasnair.apollo.ui.components.SongCard
import com.tejasnair.apollo.ui.components.SongSheet
import com.tejasnair.apollo.ui.components.StatusBarFade
import com.tejasnair.apollo.ui.components.countOf
import com.tejasnair.apollo.ui.components.formatLongTime
import com.tejasnair.apollo.ui.components.headerScroll
import com.tejasnair.apollo.ui.components.rememberPlayerLauncher
import com.tejasnair.apollo.ui.navigation.BottomTab
import com.tejasnair.apollo.ui.navigation.openAlbum
import com.tejasnair.apollo.ui.theme.FavouritesTheme
import com.tejasnair.apollo.ui.theme.ThemedScreen
import com.tejasnair.apollo.ui.viewmodel.LibraryViewModel
import com.tejasnair.apollo.ui.viewmodel.PlaybackViewModel
import com.tejasnair.apollo.ui.viewmodel.QueueSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filter

@Composable
fun FavouritesScreen(
    libraryViewModel: LibraryViewModel,
    playbackViewModel: PlaybackViewModel,
    navController: NavController,
    tabRetaps: Flow<BottomTab>,
    onOpenPlayer: () -> Unit
) {
    val songs by libraryViewModel.favouriteSongs.collectAsState()
    val listState = rememberLazyListState()
    var selectedSongId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(tabRetaps) {
        tabRetaps.filter { it == BottomTab.FAVOURITES }.collectLatest { listState.animateScrollToItem(0) }
    }

    val launcher = rememberPlayerLauncher(onOpenPlayer)

    fun play(queue: List<Song>) = launcher.open(cover = null, picture = queue.first().songArtUri) {
        playbackViewModel.playSong(queue.first(), queue, source = QueueSource.Favourites, fillsLater = true)
    }

    FavouritesTheme {
        ThemedScreen {
            if (songs.isEmpty()) {
                Column(modifier = Modifier.fillMaxSize()) {
                    FavouritesHeader(songs)
                    EmptyLibrary(
                        imageId = R.drawable.song_favourite_none,
                        primaryText = "No Favourites",
                        secondaryText = "Tap the heart on any song"
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = LocalDockPadding.current)
                ) {
                    item(key = "header") {
                        Column {
                            FavouritesHeader(songs)
                            Box(modifier = Modifier.padding(horizontal = 14.dp)) {
                                PlayAndShuffle(
                                    enabled = true,
                                    onPlay = { play(songs) },
                                    onShuffle = { play(songs.shuffled()) }
                                )
                            }
                        }
                    }
                    items(songs, key = { it.songId }) { song ->
                        SongCard(
                            song = song,
                            isCurrent = song.songId == playbackViewModel.currentSongId,
                            isPlaying = playbackViewModel.isPlaying,
                            onClick = { selectedSongId = song.songId },
                            showFavourite = false,
                            modifier = Modifier
                                .animateItem()
                                .padding(start = 14.dp, end = 14.dp, bottom = 6.dp)
                        )
                    }
                }
                StatusBarFade(amount = { listState.headerScroll(FADE_DISTANCE_PX) / FADE_DISTANCE_PX.toFloat() })
            }
        }
    }

    // Closes by itself if the song stops being a favourite, which takes it out of the list
    val selectedSong = songs.find { it.songId == selectedSongId }
    var lastSelected by remember { mutableStateOf<Song?>(null) }
    LaunchedEffect(selectedSong) { if (selectedSong != null) lastSelected = selectedSong.copy(isFavourite = false) }
    (selectedSong ?: lastSelected?.takeIf { it.songId == selectedSongId })?.let { song ->
        SongSheet(
            song = song,
            playlist = songs,
            source = QueueSource.Favourites,
            libraryViewModel = libraryViewModel,
            playbackViewModel = playbackViewModel,
            onDelete = { libraryViewModel.deleteSong(it) },
            onDismiss = { selectedSongId = null },
            onOpenPlayer = onOpenPlayer,
            onGoToAlbum = { navController.openAlbum(song.album, song.albumArtists) },
            isOpen = selectedSong != null
        )
    }
}

@Composable
private fun FavouritesHeader(songs: List<Song>) {
    Column(modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))) {
        PageHeader(
            path = "~/library",
            command = "filter --favourites",
            title = "songs you love",
            modifier = Modifier.padding(top = 8.dp)
        )
        if (songs.isNotEmpty()) {
            Text(
                text = "${countOf(songs.size, "song")} · ${formatLongTime(songs.sumOf { it.duration })}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 10.dp)
            )
        }
    }
}
