package com.tejasnair.apollo

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds
import com.tejasnair.apollo.data.local.database.MusicDatabase
import com.tejasnair.apollo.data.local.files.UploadService
import com.tejasnair.apollo.data.model.Song
import com.tejasnair.apollo.data.repository.PinRepository
import com.tejasnair.apollo.data.repository.PlaylistRepository
import com.tejasnair.apollo.data.repository.SongRepository
import com.tejasnair.apollo.data.repository.VinylRepository
import com.tejasnair.apollo.ui.components.AlbumPeek
import com.tejasnair.apollo.ui.components.AlbumPeekState
import com.tejasnair.apollo.ui.components.BottomDock
import com.tejasnair.apollo.ui.components.CoverFlightPage
import com.tejasnair.apollo.ui.components.CoverFlights
import com.tejasnair.apollo.ui.components.ExpandingPlayerBound
import com.tejasnair.apollo.ui.components.GrowingPage
import com.tejasnair.apollo.ui.components.LocalAlbumPeek
import com.tejasnair.apollo.ui.components.LocalDockPadding
import com.tejasnair.apollo.ui.components.LocalPageGrowth
import com.tejasnair.apollo.ui.components.LocalPlayerSheet
import com.tejasnair.apollo.ui.components.LocalQueueLanding
import com.tejasnair.apollo.ui.components.LocalSheetHost
import com.tejasnair.apollo.ui.components.NowPlaying
import com.tejasnair.apollo.ui.components.PageGrowth
import com.tejasnair.apollo.ui.components.PlayerPosition
import com.tejasnair.apollo.ui.components.QueueLanding
import com.tejasnair.apollo.ui.components.SheetHost
import com.tejasnair.apollo.ui.components.dockPadding
import com.tejasnair.apollo.ui.components.holdWhileClosing
import com.tejasnair.apollo.ui.components.nowPlaying
import com.tejasnair.apollo.ui.components.rememberPlayerSheetState
import com.tejasnair.apollo.ui.navigation.BottomTab
import com.tejasnair.apollo.ui.navigation.ALBUM_ROUTE
import com.tejasnair.apollo.ui.navigation.NEW_VINYL_ROUTE
import com.tejasnair.apollo.ui.navigation.PLAYLIST_PICKER_ROUTE
import com.tejasnair.apollo.ui.navigation.PLAYLIST_ROUTE
import com.tejasnair.apollo.ui.navigation.SETTINGS_ROUTE
import com.tejasnair.apollo.ui.navigation.UPLOAD_ROUTE
import com.tejasnair.apollo.ui.navigation.VINYL_EDITOR_ROUTE
import com.tejasnair.apollo.ui.navigation.VINYL_ROUTE
import com.tejasnair.apollo.ui.navigation.backEnter
import com.tejasnair.apollo.ui.navigation.backExit
import com.tejasnair.apollo.ui.navigation.openEnter
import com.tejasnair.apollo.ui.navigation.openExit
import com.tejasnair.apollo.ui.navigation.openTab
import com.tejasnair.apollo.ui.navigation.previousRoute
import com.tejasnair.apollo.ui.navigation.showsDock
import com.tejasnair.apollo.ui.screens.*
import com.tejasnair.apollo.ui.theme.ApolloTheme
import com.tejasnair.apollo.ui.theme.rememberArtworkSeed
import com.tejasnair.apollo.ui.viewmodel.*

private const val UNDO_MILLIS = 5_000L

class MainActivity : ComponentActivity() {

    private val requestNotificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    // Set when an upload's notification is tapped, until the upload page has opened
    private var opensUploads by mutableStateOf(false)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == UploadService.ACTION_OPEN_UPLOADS) opensUploads = true
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Not when Android is bringing the app back, as it returns to the page it was on
        if (savedInstanceState == null) opensUploads = intent.action == UploadService.ACTION_OPEN_UPLOADS
        // The app is always dark, so keep the system bar icons light in both phone themes
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(
                    this, Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                requestNotificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        val database = MusicDatabase.getDatabase(applicationContext)
        val songRepository = SongRepository(database.songDao(), applicationContext)
        val playlistRepository = PlaylistRepository(database.playlistDao(), applicationContext)
        val vinylRepository = VinylRepository(database.vinylDao(), applicationContext)
        val pinRepository = PinRepository(database.pinDao())

        setContent {
            val settingsViewModel: SettingsViewModel = viewModel()
            val libraryViewModel: LibraryViewModel = viewModel(
                factory = LibraryViewModelFactory(
                    songRepository = songRepository,
                    playlistRepository = playlistRepository,
                    vinylRepository = vinylRepository,
                    pinRepository = pinRepository,
                    application = application
                )
            )
            val playbackViewModel: PlaybackViewModel = viewModel()
            val uploadViewModel: UploadViewModel = viewModel()

            val currentSongId = playbackViewModel.currentSongId
            val currentSong by remember(currentSongId) {
                currentSongId?.let { id -> libraryViewModel.getSong(id) } ?: flowOf(null)
            }.collectAsState(initial = null)

            val scope = rememberCoroutineScope()
            val sheetState = rememberPlayerSheetState()
            val hasSong = currentSongId != null
            val openPlayer: () -> Unit = { scope.launch { sheetState.moveTo(PlayerPosition.OPEN) } }
            val closePlayer: () -> Unit = {
                // With nothing left to play it slides all the way out, which the effect below does
                if (playbackViewModel.currentSongId != null) {
                    scope.launch { sheetState.moveTo(PlayerPosition.MINI) }
                }
            }

            LaunchedEffect(hasSong) {
                if (!hasSong) sheetState.moveTo(PlayerPosition.DISMISSED)
                else if (sheetState.target == PlayerPosition.DISMISSED) sheetState.moveTo(PlayerPosition.MINI)
            }

            // However the player is opened, a search underneath should not keep the keyboard over it
            val focusManager = LocalFocusManager.current
            val keyboard = LocalSoftwareKeyboardController.current
            LaunchedEffect(sheetState, focusManager, keyboard) {
                snapshotFlow { sheetState.target == PlayerPosition.OPEN || sheetState.expansion > 0f }
                    .filter { isOpening -> isOpening }
                    .collect {
                        focusManager.clearFocus()
                        keyboard?.hide()
                    }
            }

            // Kept after the queue is cleared, so the song stays visible while it slides away
            var lastSong by remember { mutableStateOf<Song?>(null) }
            LaunchedEffect(currentSong) { currentSong?.let { lastSong = it } }

            val canUndo = playbackViewModel.canUndoDismiss
            val accessibilityManager = LocalAccessibilityManager.current
            LaunchedEffect(canUndo) {
                if (!canUndo) return@LaunchedEffect
                // Longer for people who have asked Android for more time to respond
                val timeout = accessibilityManager?.calculateRecommendedTimeoutMillis(
                    originalTimeoutMillis = UNDO_MILLIS,
                    containsText = true,
                    containsControls = true
                ) ?: UNDO_MILLIS
                delay(timeout.milliseconds)
                playbackViewModel.forgetDismissedQueue()
            }

            val savedAppearance by settingsViewModel.appearance.collectAsState()
            val appearance = savedAppearance ?: return@setContent
            // A vinyl keeps its own title, cover and colours all the way through
            val vinyls by libraryViewModel.vinylSummaries.collectAsState()
            val playingSide = playbackViewModel.playingSide
            val playingVinyl = vinyls.find { it.vinyl.vinylId == playingSide?.vinylId }
            val currentPlaying = nowPlaying(currentSong ?: lastSong, playingVinyl, playingSide?.sideId)
            // Kept after the queue is cleared, like the song
            var lastPlaying by remember { mutableStateOf<NowPlaying?>(null) }
            LaunchedEffect(currentPlaying, hasSong) { if (hasSong) lastPlaying = currentPlaying }
            val shownPlaying = if (hasSong) currentPlaying else lastPlaying
            val artworkSeed = rememberArtworkSeed(shownPlaying?.cover)

            ApolloTheme(
                appearance = appearance,
                // Fading the whole app to a new colour is a lot of work, so not while a sheet grows into the player
                songSeed = holdWhileClosing(
                    isCurrent = sheetState.opening == null,
                    value = if (currentSongId == null) null else artworkSeed
                )
            ) {
                val navController = rememberNavController()
                val albumPeek = remember { AlbumPeekState() }
                val pageGrowth = remember { PageGrowth() }
                val queueLanding = remember { QueueLanding() }
                val sheetHost = remember { SheetHost() }
                // Sent when a tab is tapped while its first page is already open, to scroll it to the top
                val tabRetaps = remember { MutableSharedFlow<BottomTab>(extraBufferCapacity = 1) }
                val currentEntry by navController.currentBackStackEntryAsState()
                val currentRoute = currentEntry?.destination?.route

                // A vinyl is edited on its own page, so the route can't say when to hide the dock
                var isEditingVinyl by remember { mutableStateOf(false) }

                // Album and playlist pages belong to the tab they were opened from
                var selectedTab by rememberSaveable { mutableStateOf(BottomTab.HOME) }
                LaunchedEffect(currentRoute) {
                    BottomTab.fromRoute(currentRoute)?.let { selectedTab = it }
                }

                LaunchedEffect(opensUploads) {
                    if (!opensUploads) return@LaunchedEffect
                    opensUploads = false
                    closePlayer()
                    pageGrowth.forgetButtons() // There is no button to grow out of
                    navController.navigate(UPLOAD_ROUTE) { launchSingleTop = true }
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        .then(if (sheetHost.isOpen) Modifier.clearAndSetSemantics { } else Modifier)
                ) {
                    CoverFlights(
                        LocalDockPadding provides dockPadding(sheetState, hasSong),
                        LocalAlbumPeek provides albumPeek,
                        LocalPageGrowth provides pageGrowth,
                        LocalQueueLanding provides queueLanding,
                        LocalPlayerSheet provides sheetState,
                        LocalSheetHost provides sheetHost
                    ) {
                        NavHost(
                            navController = navController,
                            startDestination = BottomTab.HOME.route,
                            modifier = Modifier.fillMaxSize(),
                            enterTransition = { openEnter(pageGrowth::isFromButton) },
                            exitTransition = { openExit(pageGrowth::isFromButton) },
                            popEnterTransition = { backEnter(pageGrowth::isFromButton) },
                            popExitTransition = { backExit(pageGrowth::isFromButton) },
                            predictivePopEnterTransition = { backEnter(pageGrowth::isFromButton) },
                            predictivePopExitTransition = { backExit(pageGrowth::isFromButton) }
                        ) {
                            composable("home") {
                                CoverFlightPage(start = BottomTab.HOME.route) {
                                    HomeScreen(
                                        libraryViewModel, playbackViewModel, uploadViewModel, navController, tabRetaps, openPlayer
                                    )
                                }
                            }
                            composable("library") {
                                CoverFlightPage {
                                    LibraryScreen(libraryViewModel, playbackViewModel, navController, tabRetaps, openPlayer)
                                }
                            }
                            composable(SETTINGS_ROUTE) {
                                GrowingPage(SETTINGS_ROUTE, pageGrowth) {
                                    SettingsScreen(settingsViewModel, libraryViewModel, playbackViewModel, navController)
                                }
                            }
                            composable(UPLOAD_ROUTE) {
                                GrowingPage(UPLOAD_ROUTE, pageGrowth) { UploadScreen(navController, uploadViewModel) }
                            }
                            composable("favourites") { FavouritesScreen(libraryViewModel, playbackViewModel, navController, tabRetaps, openPlayer) }
                            composable(
                                route = VINYL_ROUTE,
                                arguments = listOf(navArgument("vinylId") { type = NavType.StringType })
                            ) { backStackEntry ->
                                val vinylId = backStackEntry.arguments?.getString("vinylId") ?: ""
                                CoverFlightPage(start = remember { navController.previousRoute }) {
                                    VinylScreen(
                                        vinylId, libraryViewModel, playbackViewModel, navController, openPlayer,
                                        onEditingChange = { isEditingVinyl = it }
                                    )
                                }
                            }
                            composable(
                                route = VINYL_EDITOR_ROUTE,
                                arguments = listOf(navArgument("vinylId") { type = NavType.StringType })
                            ) { backStackEntry ->
                                val vinylId = backStackEntry.arguments?.getString("vinylId") ?: ""
                                CoverFlightPage {
                                    VinylScreen(
                                        vinylId, libraryViewModel, playbackViewModel, navController, openPlayer,
                                        opensInEditor = true
                                    )
                                }
                            }
                            composable(NEW_VINYL_ROUTE) {
                                CoverFlightPage {
                                    VinylScreen(null, libraryViewModel, playbackViewModel, navController, openPlayer)
                                }
                            }
                            composable(
                                route = ALBUM_ROUTE,
                                arguments = listOf(
                                    navArgument("albumName") { type = NavType.StringType },
                                    navArgument("albumArtist") { type = NavType.StringType }
                                )
                            ) { backStackEntry ->
                                val name = backStackEntry.arguments?.getString("albumName") ?: ""
                                val artist = backStackEntry.arguments?.getString("albumArtist") ?: ""
                                CoverFlightPage(start = remember { navController.previousRoute }) {
                                    AlbumScreen(name, artist, libraryViewModel, playbackViewModel, navController, openPlayer)
                                }
                            }
                            composable(
                                route = PLAYLIST_ROUTE,
                                arguments = listOf(navArgument("playlistId") { type = NavType.StringType })
                            ) { backStackEntry ->
                                val playlistId = backStackEntry.arguments?.getString("playlistId") ?: ""
                                CoverFlightPage(start = remember { navController.previousRoute }) {
                                    PlaylistScreen(playlistId, libraryViewModel, playbackViewModel, navController, openPlayer)
                                }
                            }
                            composable(
                                route = PLAYLIST_PICKER_ROUTE,
                                arguments = listOf(navArgument("playlistId") { type = NavType.StringType })
                            ) { backStackEntry ->
                                val playlistId = backStackEntry.arguments?.getString("playlistId") ?: ""
                                PlaylistSongPicker(playlistId, libraryViewModel, navController)
                            }
                        }
                    }

                    AnimatedVisibility(
                        visible = showsDock(currentRoute) && !isEditingVinyl,
                        enter = slideInVertically { it } + fadeIn(),
                        exit = slideOutVertically { it } + fadeOut(),
                        modifier = Modifier.align(Alignment.BottomCenter)
                    ) {
                        BottomDock(
                            playing = shownPlaying,
                            hasSong = hasSong,
                            sheetState = sheetState,
                            selectedTab = selectedTab,
                            onTabSelected = { tab ->
                                if (tab.route == currentRoute) tabRetaps.tryEmit(tab)
                                else navController.openTab(tab, current = selectedTab)
                                selectedTab = tab
                            },
                            onOpenPlayer = openPlayer,
                            onDismissQueue = playbackViewModel::dismissQueue,
                            showUndo = canUndo,
                            onUndo = playbackViewModel::undoDismiss,
                            onCloseUndo = playbackViewModel::forgetDismissedQueue,
                            playbackViewModel = playbackViewModel,
                            queueLanding = queueLanding
                        )
                    }

                    ExpandingPlayerBound(
                        state = sheetState,
                        playing = shownPlaying,
                        onClose = closePlayer,
                        playbackViewModel = playbackViewModel,
                        libraryViewModel = libraryViewModel
                    )

                    AlbumPeek(albumPeek)
                }

                sheetHost.Sheets()
            }
        }
    }
}
