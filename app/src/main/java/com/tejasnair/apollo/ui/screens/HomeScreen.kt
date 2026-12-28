package com.tejasnair.apollo.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.tejasnair.apollo.R
import com.tejasnair.apollo.data.model.Song
import com.tejasnair.apollo.ui.components.ContinueCard
import com.tejasnair.apollo.ui.components.EmptyLibrary
import com.tejasnair.apollo.ui.components.GrowButton
import com.tejasnair.apollo.ui.components.HeaderButton
import com.tejasnair.apollo.ui.components.LocalDockPadding
import com.tejasnair.apollo.ui.components.LocalPageGrowth
import com.tejasnair.apollo.ui.components.PageHeader
import com.tejasnair.apollo.ui.components.SongCard
import com.tejasnair.apollo.ui.components.SongSheet
import com.tejasnair.apollo.ui.components.UploadPill
import com.tejasnair.apollo.ui.components.growsIntoPage
import com.tejasnair.apollo.ui.components.travelsToTitle
import com.tejasnair.apollo.ui.navigation.BottomTab
import com.tejasnair.apollo.ui.navigation.openAlbum
import com.tejasnair.apollo.ui.navigation.openPlaylist
import com.tejasnair.apollo.ui.navigation.openVinyl
import com.tejasnair.apollo.ui.theme.ThemedScreen
import com.tejasnair.apollo.ui.viewmodel.LibraryViewModel
import com.tejasnair.apollo.ui.viewmodel.PinnedItem
import com.tejasnair.apollo.ui.viewmodel.PlaybackViewModel
import com.tejasnair.apollo.ui.viewmodel.UploadViewModel
import com.tejasnair.apollo.ui.viewmodel.addedThisWeek
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filter
import java.util.Calendar
import kotlin.time.Duration.Companion.minutes

internal enum class DayPart(val greetings: List<String>) {
    MORNING(listOf("good morning", "morning", "fresh start", "new day")),
    AFTERNOON(listOf("good afternoon", "afternoon", "hey there", "welcome back")),
    EVENING(listOf("good evening", "evening", "winding down", "welcome back")),
    NIGHT(listOf("still up?", "late night", "night owl", "quiet hours"))
}

internal fun dayPartFor(hour: Int): DayPart = when (hour) {
    in 5..11 -> DayPart.MORNING
    in 12..17 -> DayPart.AFTERNOON
    in 18..21 -> DayPart.EVENING
    else -> DayPart.NIGHT
}

private fun currentHour() = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)

@Composable
fun HomeScreen(
    libraryViewModel: LibraryViewModel,
    playbackViewModel: PlaybackViewModel,
    uploadViewModel: UploadViewModel,
    navController: NavController,
    tabRetaps: Flow<BottomTab>,
    onOpenPlayer: () -> Unit
) {
    val songs by libraryViewModel.allSongs.collectAsState()
    val isEmpty by libraryViewModel.isLibraryEmpty.collectAsState()
    val continueListening by libraryViewModel.continueListening.collectAsState()
    val pinned by libraryViewModel.pinnedItems.collectAsState()
    val recent by libraryViewModel.recentSongs.collectAsState()
    val batch by uploadViewModel.batch.collectAsState()
    val fileProgress = uploadViewModel.fileProgress.collectAsState()

    var hour by remember { mutableIntStateOf(currentHour()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1.minutes)
            hour = currentHour()
        }
    }

    // Picked once for each part of the day, so it stays put until morning turns into afternoon
    val dayPart = dayPartFor(hour)
    val greeting = rememberSaveable(dayPart) { dayPart.greetings.random() }

    val scroll = rememberScrollState()
    LaunchedEffect(tabRetaps) {
        tabRetaps.filter { it == BottomTab.HOME }.collectLatest { scroll.animateScrollTo(0) }
    }

    // The song whose sheet is open, with the songs that play after it
    var openSong by remember { mutableStateOf<Pair<String, List<Song>?>?>(null) }

    fun open(item: PinnedItem) = when (item) {
        is PinnedItem.OfSong -> openSong = item.song.songId to null
        is PinnedItem.OfAlbum -> navController.openAlbum(item.album.album, item.album.albumArtists)
        is PinnedItem.OfPlaylist -> navController.openPlaylist(item.playlist.playlist.playlistId)
        is PinnedItem.OfVinyl -> navController.openVinyl(item.vinyl.vinyl.vinylId)
    }

    val growth = LocalPageGrowth.current
    fun openPage(button: GrowButton) {
        growth?.openFrom(button)
        navController.navigate(button.route) { launchSingleTop = true }
    }

    ThemedScreen {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                )
                .verticalScroll(scroll)
                .padding(top = 8.dp, bottom = LocalDockPadding.current)
        ) {
            PageHeader(
                path = "~/home",
                title = greeting,
                actions = {
                    UploadPill(batch, { fileProgress.value }, onClick = { openPage(GrowButton.UPLOAD) })
                    HeaderButton(
                        iconRes = R.drawable.nav_settings,
                        contentDescription = "Settings",
                        onClick = { openPage(GrowButton.SETTINGS) },
                        modifier = Modifier.growsIntoPage(GrowButton.SETTINGS, MaterialTheme.colorScheme.outlineVariant),
                        iconModifier = Modifier.travelsToTitle(GrowButton.SETTINGS, MaterialTheme.colorScheme.onBackground)
                    )
                }
            )

            if (isEmpty) EmptyHome(batch.isUploading, onUpload = { openPage(GrowButton.UPLOAD_WHEN_EMPTY) })

            continueListening?.let { item ->
                ContinueCard(
                    item = item,
                    playbackViewModel = playbackViewModel,
                    onOpenPlayer = onOpenPlayer,
                    modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = 20.dp)
                )
            }

            if (pinned.isNotEmpty()) {
                SectionTitle("pinned", note = if (pinned.size == 1) "1 item" else "${pinned.size} items")
                PinnedRow(
                    items = pinned,
                    onOpen = ::open,
                    onReorder = libraryViewModel::reorderPins,
                    onUnpin = { with(it.pin) { libraryViewModel.togglePin(type, itemId, albumArtist) } }
                )
            }

            if (recent.isNotEmpty()) {
                val thisWeek = remember(songs) { addedThisWeek(songs, System.currentTimeMillis()) }
                SectionTitle("recently added", note = if (thisWeek > 0) "$thisWeek this week" else null)
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(horizontal = 14.dp)
                ) {
                    recent.forEach { song ->
                        SongCard(
                            song = song,
                            isCurrent = song.songId == playbackViewModel.currentSongId,
                            isPlaying = playbackViewModel.isPlaying,
                            onClick = { openSong = song.songId to recent }
                        )
                    }
                }
            }
        }
    }

    // Looked up each time, so the sheet shows changes such as favouriting
    songs.find { it.songId == openSong?.first }?.let { song ->
        SongSheet(
            song = song,
            playlist = openSong?.second,
            playbackViewModel = playbackViewModel,
            libraryViewModel = libraryViewModel,
            onDelete = { libraryViewModel.deleteSong(it) },
            onDismiss = { openSong = null },
            onOpenPlayer = onOpenPlayer,
            onGoToAlbum = { navController.openAlbum(song.album, song.albumArtists) }
        )
    }
}

@Composable
private fun SectionTitle(title: String, note: String?) {
    Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 28.dp, bottom = 12.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.semantics { heading() }
        )
        if (note != null) {
            Text(
                text = note,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** What Home shows before there is any music. */
@Composable
private fun EmptyHome(isUploading: Boolean, onUpload: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(24.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 96.dp, bottom = 32.dp)
    ) {
        EmptyLibrary(
            imageId = R.drawable.disp_empty_library,
            primaryText = if (isUploading) "Almost there" else "No music yet",
            secondaryText = if (isUploading) "Your songs will show up here" else "Upload some to get started"
        )
        Button(
            onClick = onUpload,
            modifier = Modifier.growsIntoPage(GrowButton.UPLOAD_WHEN_EMPTY, MaterialTheme.colorScheme.primary)
        ) {
            Text(if (isUploading) "See progress" else "Upload music")
        }
    }
}
