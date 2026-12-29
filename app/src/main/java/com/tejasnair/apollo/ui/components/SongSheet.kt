package com.tejasnair.apollo.ui.components

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import com.tejasnair.apollo.R
import com.tejasnair.apollo.data.model.PinType
import com.tejasnair.apollo.data.model.Song
import com.tejasnair.apollo.ui.theme.SongTheme
import com.tejasnair.apollo.ui.theme.glowAndDots
import com.tejasnair.apollo.ui.theme.rememberArtworkSeed
import com.tejasnair.apollo.ui.viewmodel.LibraryViewModel
import com.tejasnair.apollo.ui.viewmodel.PlaybackViewModel
import com.tejasnair.apollo.ui.viewmodel.QueueSource
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.milliseconds

private val SheetCorner = 36.dp
private val CoverSize = 104.dp
private val CoverCorner = 24.dp

/**
 * Actions for one song. Play queues the whole of [playlist] from this song, and [source] says
 * where that list came from. Leave out [onGoToAlbum] on the album's own page. It closes by itself if
 * [isOpen] changes to false, and [onDismiss] is called once it is out of sight.
 */
@Composable
fun SongSheet(
    song: Song,
    playlist: List<Song>? = null,
    source: QueueSource = QueueSource.Library,
    playbackViewModel: PlaybackViewModel,
    libraryViewModel: LibraryViewModel,
    onDelete: (Song) -> Unit,
    onDismiss: () -> Unit,
    onOpenPlayer: () -> Unit,
    onGoToAlbum: (() -> Unit)? = null,
    isOpen: Boolean = true
) = OverApp {
    val playlists by libraryViewModel.playlistSummaries.collectAsState()

    var showDeleteDialog by remember { mutableStateOf(false) }
    var showPlaylistPicker by remember { mutableStateOf(false) }

    val scope = rememberCoroutineScope()
    val sheetState = remember { AppSheetState() }
    val flight = rememberQueueFlight()
    val player = LocalPlayerSheet.current
    var isClosing by remember { mutableStateOf(false) }

    /** Slides the sheet away. [afterwards] is for what would take the sheet with it, such as deleting the song. */
    fun close(afterwards: () -> Unit = {}, closing: suspend () -> Unit = { sheetState.hide() }) {
        if (isClosing) return
        isClosing = true
        scope.launch {
            try {
                closing()
            } finally {
                // Even if the page closes before the sheet has
                afterwards()
                onDismiss()
            }
        }
    }

    /** For buttons that close the sheet, which shouldn't work again on its way out. */
    fun closeAfter(action: () -> Unit) {
        if (isClosing) return
        action()
        close()
    }

    fun queue(message: String, add: () -> Unit) {
        if (isClosing) return
        // A vinyl side that has finished makes way for a new queue
        val isNewQueue = playbackViewModel.currentSongId == null || playbackViewModel.playingSide != null
        add()
        close { flight.fly(isNewQueue, message) { sheetState.hide() } }
    }

    // Whether the cover has left for the player
    var isOpeningPlayer by remember { mutableStateOf(false) }
    val density = LocalDensity.current

    /** Drops the sheet away as its cover flies up and the player comes in around it. */
    fun play() {
        if (isClosing) return
        val cover = flight.cover?.takeIf { it.isAttached }?.placeInRoot()
        if (player == null || cover == null) {
            playbackViewModel.playSong(song, playlist, source)
            onOpenPlayer()
            close()
            return
        }
        close {
            try {
                player.openFrom(SheetCover(cover, with(density) { CoverCorner.toPx() }))
                isOpeningPlayer = true
                playbackViewModel.playSong(song, playlist, source, fillsLater = true)
                // Anything that still holds up a frame would be taken out of the animation
                withTimeoutOrNull(250.milliseconds) { snapshotFlow { player.openingArt }.first { it != null } }
                withFrameNanos { }
            } finally {
                onOpenPlayer()
            }
            sheetState.hide()
            snapshotFlow { player.opening }.first { it == null }
        }
    }

    LaunchedEffect(isOpen) { if (!isOpen) close() }

    if (showDeleteDialog) {
        DeleteConfirmationDialog(
            primaryText = "Delete song?",
            secondaryText = "This deletes \"${song.title}\" from the app, along with its audio, and can't be undone.",
            onConfirm = {
                showDeleteDialog = false
                close(afterwards = { onDelete(song) })
            },
            onDismiss = { showDeleteDialog = false }
        )
    }

    if (showPlaylistPicker) {
        PlaylistPicker(
            playlists = playlists,
            onPick = { playlistId ->
                showPlaylistPicker = false
                closeAfter { libraryViewModel.addSongToPlaylist(song.songId, playlistId) }
            },
            onCreate = { name, cover ->
                showPlaylistPicker = false
                closeAfter { libraryViewModel.createPlaylist(name, cover, songIds = listOf(song.songId)) }
            },
            onDismiss = { showPlaylistPicker = false }
        )
    }

    val isPinned by remember(song.songId) { libraryViewModel.isPinned(PinType.SONG, song.songId) }
        .collectAsState(initial = false)
    val pin = rememberPinMotion(isPinned)

    val seed = rememberArtworkSeed(song.songArtUri)

    // Gets the player ready while the sheet is being read. A vinyl has a page of its own, so not for that
    if (player != null && source.side == null) {
        LaunchedEffect(player, song.songId, seed) {
            snapshotFlow { sheetState.hidden }.first { it == 0f }
            if (!isClosing) player.next = NextSong(song.songId, song.songArtUri, seed)
        }
        DisposableEffect(player) { onDispose { player.next = null } }
    }

    SongTheme(seed = seed) {
        AppSheet(
            state = sheetState,
            title = "Options for ${song.title}",
            colour = MaterialTheme.colorScheme.surface,
            contentColour = MaterialTheme.colorScheme.onSurface,
            corner = SheetCorner,
            isClosing = isClosing,
            isAway = isOpeningPlayer,
            onClose = { close() },
            background = { SheetBackdrop(song.songArtUri, Modifier.matchParentSize()) }
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(top = 12.dp, bottom = 8.dp)
                    .size(width = 40.dp, height = 4.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.outline)
            )

            Column(modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 16.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    CoverImage(
                        path = song.songArtUri,
                        loadSize = COVER_PX,
                        modifier = Modifier
                            .onGloballyPositioned { flight.cover = it }
                            .graphicsLayer { alpha = if (flight.hasLeft || isOpeningPlayer) 0f else 1f }
                            .size(CoverSize)
                            .clip(RoundedCornerShape(CoverCorner))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = song.title,
                            style = MaterialTheme.typography.headlineSmall.copy(fontSize = 23.sp, lineHeight = 28.sp),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = song.artists.ifEmpty { "Unknown artist" },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 5.dp)
                        )
                        Text(
                            text = "${song.album} · ${formatTime(song.duration)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .zIndex(1f) // The heart's specks fall in front of the buttons below
                        .padding(top = 20.dp)
                        .fillMaxWidth()
                        .height(60.dp)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                            .clickable(role = Role.Button) { play() }
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.song_play),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Play",
                            style = MaterialTheme.typography.labelLarge.copy(fontSize = 16.sp),
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    }

                    FavouriteButton(
                        isFavourite = song.isFavourite,
                        onToggle = { libraryViewModel.toggleFavourite(song.songId) },
                        corner = 22.dp,
                        iconSize = 24.dp,
                        modifier = Modifier
                            .width(72.dp)
                            .fillMaxHeight()
                    )
                    IconTile(
                        iconRes = if (pin.isFilled) R.drawable.pin_filled else R.drawable.pin,
                        contentDescription = if (isPinned) "Unpin from home" else "Pin to home",
                        tint = if (pin.isFilled) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                        background = if (pin.isFilled) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                        onClick = {
                            pin.onTap()
                            libraryViewModel.togglePin(PinType.SONG, song.songId)
                        },
                        iconModifier = pin.icon
                    )
                }

                val big = 24.dp
                val small = 8.dp
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(top = 8.dp)
                ) {
                    ActionTile(
                        iconRes = R.drawable.song_options_playnext,
                        label = "Play next",
                        shape = RoundedCornerShape(topStart = big, topEnd = small, bottomEnd = small, bottomStart = small),
                        onClick = { queue("Playing next: ${song.title}") { playbackViewModel.addToNext(song) } },
                        enabled = playbackViewModel.canAddToQueue,
                        modifier = Modifier.weight(1f)
                    )
                    ActionTile(
                        iconRes = R.drawable.song_options_addtoqueue,
                        label = "Add to queue",
                        shape = RoundedCornerShape(topStart = small, topEnd = big, bottomEnd = small, bottomStart = small),
                        onClick = { queue("Added to queue: ${song.title}") { playbackViewModel.addToQueue(song) } },
                        enabled = playbackViewModel.canAddToQueue,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(top = 6.dp)
                ) {
                    ActionTile(
                        iconRes = R.drawable.song_options_playlist,
                        label = "Add to playlist",
                        shape = RoundedCornerShape(
                            topStart = small,
                            topEnd = small,
                            bottomEnd = if (onGoToAlbum == null) big else small,
                            bottomStart = big
                        ),
                        onClick = { showPlaylistPicker = true },
                        modifier = Modifier.weight(1f)
                    )
                    if (onGoToAlbum != null) {
                        ActionTile(
                            iconRes = R.drawable.album,
                            label = "Go to album",
                            shape = RoundedCornerShape(topStart = small, topEnd = small, bottomEnd = big, bottomStart = small),
                            onClick = { closeAfter(onGoToAlbum) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(9.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .padding(top = 8.dp)
                        .fillMaxWidth()
                        .heightIn(min = 54.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .clickable(role = Role.Button) { showDeleteDialog = true }
                ) {
                    Icon(
                        painter = painterResource(R.drawable.options_delete),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(19.dp)
                    )
                    Text(
                        text = "Delete from library",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
        FlyingCover(flight, player, isOpeningPlayer, path = song.songArtUri)
    }
}

/** The sheet's cover once it has left, on its way to the queue or the player. It is kept ready until then. */
@Composable
private fun FlyingCover(flight: QueueFlight, player: PlayerSheetState?, isOpeningPlayer: Boolean, path: String?) {
    CoverImage(
        path = path,
        loadSize = COVER_PX,
        modifier = Modifier
            .clearAndSetSemantics { }
            .graphicsLayer {
                val sheet = player?.opening
                val place = when {
                    isOpeningPlayer && sheet != null ->
                        player.openingArt?.invoke() ?: ArtPlace(sheet.bounds, sheet.corner, elevation = 0f, alpha = 1f)
                    flight.hasLeft -> (flight.place() ?: flight.from).let {
                        // Half of its size is a circle, like the mini player's cover
                        ArtPlace(
                            bounds = it,
                            corner = between(CoverCorner.toPx() * it.width / size.width, it.width / 2, flight.rounding),
                            elevation = 0f,
                            alpha = flight.alpha
                        )
                    }
                    else -> null
                }
                alpha = place?.alpha ?: 0f
                if (place == null) return@graphicsLayer

                val scale = place.bounds.width / size.width
                transformOrigin = TransformOrigin(0f, 0f)
                translationX = place.bounds.left
                translationY = place.bounds.top
                scaleX = scale
                scaleY = scale
                shape = RoundedCornerShape(place.corner / scale)
                shadowElevation = place.elevation
                clip = true
            }
            .size(CoverSize)
            .background(MaterialTheme.colorScheme.surfaceVariant)
    )
}

/** A blurred copy of the cover in the top corner, with the theme's dots. Blur needs Android 12. */
@Composable
private fun SheetBackdrop(artUri: String?, modifier: Modifier = Modifier) {
    Box(modifier = modifier) {
        if (artUri != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            AsyncImage(
                model = artUri,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .offset(x = (-40).dp, y = (-66).dp)
                    .size(width = 300.dp, height = 260.dp)
                    // The fade goes inside the blur: outside, it would cut the blur off at the image's edges
                    .blur(56.dp, BlurredEdgeTreatment.Unbounded)
                    .alpha(0.4f)
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .glowAndDots(colour = MaterialTheme.colorScheme.primary, showGlow = false)
        )
    }
}

@Composable
private fun IconTile(
    iconRes: Int,
    contentDescription: String,
    tint: Color,
    onClick: () -> Unit,
    background: Color,
    iconModifier: Modifier
) {
    val shownBackground by animateColorAsState(background, label = "tileBackground")
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .width(72.dp)
            .fillMaxHeight()
            .clip(RoundedCornerShape(22.dp))
            .background(shownBackground)
            .clickable(role = Role.Button, onClick = onClick)
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = contentDescription,
            tint = tint,
            modifier = iconModifier.size(24.dp)
        )
    }
}

@Composable
private fun ActionTile(
    iconRes: Int,
    label: String,
    shape: Shape,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val colour = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 1f else 0.35f)
    Column(
        verticalArrangement = Arrangement.SpaceBetween,
        modifier = modifier
            .heightIn(min = 84.dp)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = colour,
            modifier = Modifier.size(22.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = colour,
            modifier = Modifier.padding(top = 12.dp)
        )
    }
}
