package com.tejasnair.apollo.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.tejasnair.apollo.R
import com.tejasnair.apollo.data.model.VinylSummary
import com.tejasnair.apollo.ui.components.EmptyLibrary
import com.tejasnair.apollo.ui.components.ExpandingSearch
import com.tejasnair.apollo.ui.components.FilterRow
import com.tejasnair.apollo.ui.components.LibraryBar
import com.tejasnair.apollo.ui.components.NewPlaylistDialog
import com.tejasnair.apollo.ui.components.PageCover
import com.tejasnair.apollo.ui.components.PageHeader
import com.tejasnair.apollo.ui.components.SortOption
import com.tejasnair.apollo.ui.components.StatusBarFade
import com.tejasnair.apollo.ui.components.TabAction
import com.tejasnair.apollo.ui.components.TabSort
import com.tejasnair.apollo.ui.components.TabTitle
import com.tejasnair.apollo.ui.components.countOf
import com.tejasnair.apollo.ui.components.headerScroll
import com.tejasnair.apollo.ui.components.isPageArriving
import com.tejasnair.apollo.ui.components.rememberPlayerLauncher
import com.tejasnair.apollo.ui.components.rememberSearchGrowth
import com.tejasnair.apollo.ui.components.rememberTabMover
import com.tejasnair.apollo.ui.components.searchCovers
import com.tejasnair.apollo.ui.navigation.BottomTab
import com.tejasnair.apollo.ui.navigation.openNewVinyl
import com.tejasnair.apollo.ui.theme.ThemedScreen
import com.tejasnair.apollo.ui.viewmodel.LibraryViewModel
import com.tejasnair.apollo.ui.viewmodel.PlaybackViewModel
import com.tejasnair.apollo.ui.viewmodel.QueueSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private val songSorts = listOf(SortOption.SongName, SortOption.SongAlbum, SortOption.SongArtist, SortOption.SongYear)
private val albumSorts = listOf(SortOption.AlbumName, SortOption.AlbumArtist, SortOption.AlbumYear)
private val playlistSorts = listOf(SortOption.PlaylistName, SortOption.PlaylistSongCount)

/** The albums tab's place among the pages. */
private const val ALBUMS = 1

@Composable
fun LibraryScreen(
    libraryViewModel: LibraryViewModel,
    playbackViewModel: PlaybackViewModel,
    navController: NavController,
    tabRetaps: Flow<BottomTab>,
    onOpenPlayer: () -> Unit
) {
    val songs by libraryViewModel.allSongs.collectAsState()
    val playlists by libraryViewModel.playlistSummaries.collectAsState()
    val vinyls by libraryViewModel.vinylSummaries.collectAsState()
    val isEmpty = songs.isEmpty() && playlists.isEmpty() && vinyls.isEmpty()

    val options = listOf("Songs", "Albums", "Playlists", "Vinyls")
    val focusManager = LocalFocusManager.current
    val pagerState = rememberPagerState(pageCount = { options.size })
    val tabMover = rememberTabMover(pagerState)
    val coroutineScope = rememberCoroutineScope()

    // The header scrolls away with the tab below it, so each tab's position is kept here
    val songsState = rememberLazyListState()
    val albumsState = rememberLazyGridState()
    val playlistsState = rememberLazyListState()
    val vinylsState = rememberLazyGridState()
    // Saved, so coming back shows the lists straight away without measuring the header first
    var headerHeightPx by rememberSaveable { mutableIntStateOf(0) }
    val headerHeight = with(LocalDensity.current) { headerHeightPx.toDp() }

    var showSearch by rememberSaveable { mutableStateOf(false) }
    val searchQuery = libraryViewModel.librarySearch
    val searchGrowth = rememberSearchGrowth(showSearch)
    val isSearching = showSearch && !isEmpty

    fun closeSearch() {
        focusManager.clearFocus()
        showSearch = false
        libraryViewModel.librarySearch = ""
    }

    BackHandler(enabled = isSearching, onBack = ::closeSearch)

    var showCreatePlaylistDialog by remember { mutableStateOf(false) }

    // The page being moved to. The header is drawn part of the way there, but its buttons already do what this page's do
    val currentPage = pagerState.targetPage

    val filteredSongs by libraryViewModel.shownSongs.collectAsState()
    val filteredAlbums by libraryViewModel.shownAlbums.collectAsState()
    val filteredPlaylists by libraryViewModel.shownPlaylists.collectAsState()
    val filteredVinyls by libraryViewModel.shownVinyls.collectAsState()
    val featuredVinyl by libraryViewModel.featuredVinyl.collectAsState()

    if (showCreatePlaylistDialog) {
        NewPlaylistDialog(
            onCreate = { name, cover ->
                libraryViewModel.createPlaylist(name, cover)
                showCreatePlaylistDialog = false
            },
            onDismiss = { showCreatePlaylistDialog = false }
        )
    }

    val launcher = rememberPlayerLauncher(onOpenPlayer)

    /** Carries on from where the vinyl got to, out of its [cover] on this page. */
    fun playVinyl(summary: VinylSummary, cover: PageCover) {
        val vinylId = summary.vinyl.vinylId
        val start = summary.start ?: return
        fun open(play: () -> Unit) = launcher.open(cover, picture = summary.vinyl.coverArtUri, isVinyl = true, play = play)

        if (playbackViewModel.isOnTurntable(vinylId)) open { playbackViewModel.resume() }
        else coroutineScope.launch {
            val songs = libraryViewModel.getSongsInVinylSide(start.sideId).first()
            val song = songs.find { it.songId == start.songId } ?: return@launch
            open { playbackViewModel.playSong(song, songs, QueueSource.vinyl(vinylId, start.sideId), start.positionMs) }
        }
    }

    fun headerScroll(): Int = pagerState.headerScroll { page ->
        when (page) {
            0 -> if (filteredSongs.isEmpty()) 0 else songsState.headerScroll(headerHeightPx)
            1 -> if (filteredAlbums.isEmpty()) 0 else albumsState.headerScroll(headerHeightPx)
            2 -> if (filteredPlaylists.isEmpty()) 0 else playlistsState.headerScroll(headerHeightPx)
            else -> if (filteredVinyls.isEmpty()) 0 else vinylsState.headerScroll(headerHeightPx)
        }
    }

    // Rows keep their place when a list changes, so without this a search could leave a tab part way down its
    // results. Every tab goes back to its top, as they all share the search
    LaunchedEffect(libraryViewModel) {
        snapshotFlow { libraryViewModel.librarySearch }.drop(1).collect {
            if (songsState.firstVisibleItemIndex > 0) songsState.requestScrollToItem(0)
            if (albumsState.firstVisibleItemIndex > 0) albumsState.requestScrollToItem(0)
            if (playlistsState.firstVisibleItemIndex > 0) playlistsState.requestScrollToItem(0)
            if (vinylsState.firstVisibleItemIndex > 0) vinylsState.requestScrollToItem(0)
        }
    }

    LaunchedEffect(tabRetaps) {
        // Latest, so touching the list to stop it scrolling only ends that one tap
        tabRetaps.filter { it == BottomTab.LIBRARY }.collectLatest {
            when (pagerState.currentPage) {
                0 -> songsState.animateScrollToItem(0)
                1 -> albumsState.animateScrollToItem(0)
                2 -> playlistsState.animateScrollToItem(0)
                else -> vinylsState.animateScrollToItem(0)
            }
        }
    }

    ThemedScreen {
        Box(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) { detectTapGestures(onTap = { focusManager.clearFocus() }) }
            ) {
                if (isEmpty) {
                    EmptyLibrary(R.drawable.disp_empty_library, "Library is Empty", "Upload media to listen")
                } else if (headerHeightPx > 0) {
                    // Like the tabs on either side, the glows can wait if they aren't on screen yet
                    if (filteredAlbums.isNotEmpty() && (currentPage == ALBUMS || !isPageArriving())) {
                        AlbumGlows(filteredAlbums, albumsState, pagesAway = {
                            ALBUMS - (pagerState.currentPage + pagerState.currentPageOffsetFraction)
                        })
                    }
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier.fillMaxSize(),
                        verticalAlignment = Alignment.Top,
                        // The tabs on either side can wait until the page has arrived
                        beyondViewportPageCount = if (isPageArriving()) 0 else 1
                    ) { pageIndex ->
                        when (pageIndex) {
                            // Fades, so the last rows can leave as the message comes in
                            0 -> Crossfade(filteredSongs.isEmpty(), label = "songsOrNone") { hasNone ->
                                if (hasNone) {
                                    // Without a search, they just haven't loaded yet
                                    if (searchQuery.isNotBlank()) EmptyTab("songs", searchQuery, headerHeight)
                                } else {
                                    SongsTab(
                                        songs = filteredSongs,
                                        listState = songsState,
                                        headerHeight = headerHeight,
                                        libraryViewModel = libraryViewModel,
                                        playbackViewModel = playbackViewModel,
                                        navController = navController,
                                        onOpenPlayer = onOpenPlayer
                                    )
                                }
                            }
                            1 -> {
                                if (filteredAlbums.isEmpty()) {
                                    EmptyTab("albums", searchQuery, headerHeight)
                                } else {
                                    AlbumsTab(filteredAlbums, albumsState, headerHeight, navController)
                                }
                            }
                            2 -> {
                                if (filteredPlaylists.isEmpty()) {
                                    EmptyTab("playlists", searchQuery, headerHeight, hint = "Make one with New playlist")
                                } else {
                                    PlaylistsTab(filteredPlaylists, playlistsState, headerHeight, navController)
                                }
                            }
                            3 -> {
                                if (filteredVinyls.isEmpty()) {
                                    EmptyTab("vinyls", searchQuery, headerHeight, hint = "Make one with Press a record")
                                } else {
                                    VinylsTab(
                                        vinyls = filteredVinyls,
                                        // A search shows its results as equals
                                        featured = featuredVinyl.takeIf { searchQuery.isBlank() },
                                        gridState = vinylsState,
                                        headerHeight = headerHeight,
                                        navController = navController,
                                        playbackViewModel = playbackViewModel,
                                        onPlay = ::playVinyl
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .offset { IntOffset(x = 0, y = -headerScroll()) }
                    .onSizeChanged { headerHeightPx = it.height }
                    .windowInsetsPadding(insets = WindowInsets.safeDrawing.only(sides = WindowInsetsSides.Top))
            ) {
                PageHeader(
                    path = "~/library",
                    title = "your ${options[currentPage].lowercase()}",
                    modifier = Modifier.padding(top = 8.dp),
                    titleContent = {
                        TabTitle("your", options.map { it.lowercase() }, place = { tabMover.place }, page = currentPage)
                    },
                    // Clear of the search button, which grows over it
                    pathModifier = Modifier
                        .graphicsLayer { alpha = searchCovers(searchGrowth.value) }
                        .then(if (isSearching) Modifier.clearAndSetSemantics { } else Modifier)
                        .padding(end = 56.dp),
                    overPath = {
                        if (!isEmpty) {
                            ExpandingSearch(
                                isOpen = showSearch,
                                growth = searchGrowth,
                                query = searchQuery,
                                onQueryChange = { libraryViewModel.librarySearch = it },
                                placeholder = "search your ${options[currentPage].lowercase()}",
                                onToggle = { if (showSearch) closeSearch() else showSearch = true }
                            )
                        }
                    }
                )

                if (!isEmpty) {
                    FilterRow(
                        options = options,
                        selectedIndex = currentPage,
                        onOptionSelected = { index ->
                            coroutineScope.launch { tabMover.goTo(index) }
                        }
                    )

                    LibraryBar(
                        counts = listOf(
                            countOf(filteredSongs.size, "song"),
                            countOf(filteredAlbums.size, "album"),
                            countOf(filteredPlaylists.size, "playlist"),
                            countOf(filteredVinyls.size, "record")
                        ),
                        actions = listOf(
                            if (filteredSongs.isEmpty()) null else TabAction(R.drawable.song_shuffle, "Shuffle") {
                                val shuffled = filteredSongs.shuffled()
                                launcher.open(cover = null, picture = shuffled.first().songArtUri) {
                                    playbackViewModel.playSong(
                                        shuffled.first(), shuffled, source = QueueSource.Library, fillsLater = true
                                    )
                                }
                            },
                            null,
                            TabAction(R.drawable.add, "New playlist") { showCreatePlaylistDialog = true },
                            TabAction(R.drawable.add, "Press a record") { navController.openNewVinyl() }
                        ),
                        sorts = listOf(
                            TabSort(libraryViewModel.songSort, songSorts) { libraryViewModel.songSort = it },
                            TabSort(libraryViewModel.albumSort, albumSorts) { libraryViewModel.albumSort = it },
                            TabSort(libraryViewModel.playlistSort, playlistSorts) { libraryViewModel.playlistSort = it },
                            null
                        ),
                        place = { tabMover.place },
                        page = currentPage
                    )
                }
            }

            StatusBarFade(amount = { if (headerHeightPx == 0) 0f else headerScroll().toFloat() / headerHeightPx })
        }
    }
}

@Composable
private fun EmptyTab(
    items: String,
    searchQuery: String,
    headerHeight: Dp,
    hint: String = "Upload media to listen"
) {
    Box(modifier = Modifier.padding(top = headerHeight)) {
        if (searchQuery.isBlank()) {
            EmptyLibrary(R.drawable.disp_empty_library, "No ${items.replaceFirstChar { it.uppercase() }}", hint)
        } else {
            EmptyLibrary(R.drawable.disp_empty_library, "No Results", "No $items match \"$searchQuery\"")
        }
    }
}
