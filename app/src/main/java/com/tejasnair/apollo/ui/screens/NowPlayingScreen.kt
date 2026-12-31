package com.tejasnair.apollo.ui.screens

import android.media.MediaExtractor
import android.media.MediaFormat
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.Crossfade
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.surfaceColorAtElevation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.Player
import coil.compose.AsyncImage
import com.tejasnair.apollo.R
import com.tejasnair.apollo.data.model.Song
import com.tejasnair.apollo.ui.components.CarouselSong
import com.tejasnair.apollo.ui.components.CoverCarousel
import com.tejasnair.apollo.ui.components.CoverImage
import com.tejasnair.apollo.ui.components.FavouriteButton
import com.tejasnair.apollo.ui.components.LocalPlayerSheet
import com.tejasnair.apollo.ui.components.LoopAllIcon
import com.tejasnair.apollo.ui.components.LoopOffIcon
import com.tejasnair.apollo.ui.components.LoopOneIcon
import com.tejasnair.apollo.ui.components.MorphIcon
import com.tejasnair.apollo.ui.components.PlayPauseIcon
import com.tejasnair.apollo.ui.components.PlayerStatus
import com.tejasnair.apollo.ui.components.RunningIcon
import com.tejasnair.apollo.ui.components.SKIP_SECONDS
import com.tejasnair.apollo.ui.components.SkipIndicator
import com.tejasnair.apollo.ui.components.SkipRun
import com.tejasnair.apollo.ui.components.StyledDropdownItem
import com.tejasnair.apollo.ui.components.WavySlider
import com.tejasnair.apollo.ui.components.formatTime
import com.tejasnair.apollo.ui.components.holdWhileClosing
import com.tejasnair.apollo.ui.components.rememberCoverCarousel
import com.tejasnair.apollo.ui.components.rememberSkipMotion
import com.tejasnair.apollo.ui.components.rememberStepMotion
import com.tejasnair.apollo.ui.components.settlesIn
import com.tejasnair.apollo.ui.components.slideDirection
import com.tejasnair.apollo.ui.viewmodel.LibraryViewModel
import com.tejasnair.apollo.ui.viewmodel.PlaybackViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.math.BigDecimal
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.hypot

private const val SKIP_MS = SKIP_SECONDS * 1000L

/** The file type shown under the seek bar, such as "flac". */
internal fun audioFormatLabel(filePath: String?): String =
    filePath?.substringAfterLast('.', missingDelimiterValue = "")?.lowercase().orEmpty()

/** A sample rate in kilohertz, such as "44.1 kHz", or null when it is not known. */
internal fun sampleRateLabel(hertz: Int?): String? {
    if (hertz == null || hertz <= 0) return null
    val kilohertz = BigDecimal(hertz).divide(BigDecimal(1000)).stripTrailingZeros().toPlainString()
    return "$kilohertz kHz"
}

/** What sits between the times under the seek bar, such as "flac · 44.1 kHz". */
internal fun audioDetailsLabel(filePath: String?, sampleRate: Int?): String =
    listOfNotNull(audioFormatLabel(filePath).ifEmpty { null }, sampleRateLabel(sampleRate))
        .joinToString(" · ")

private val sampleRates = ConcurrentHashMap<String, Int>()

/** Reads the sample rate from the file once, off the main thread. Null until read or if unknown. */
@Composable
internal fun rememberSampleRate(filePath: String?): Int? {
    val rate by produceState(initialValue = filePath?.let { sampleRates[it] }, filePath) {
        if (filePath == null) {
            value = null
            return@produceState
        }
        value = sampleRates[filePath] ?: withContext(Dispatchers.IO) { readSampleRate(filePath) }
            ?.also { sampleRates[filePath] = it }
    }
    return rate
}

private fun readSampleRate(filePath: String): Int? {
    val extractor = MediaExtractor()
    return try {
        extractor.setDataSource(filePath)
        (0 until extractor.trackCount)
            .map(extractor::getTrackFormat)
            .firstOrNull { it.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true }
            ?.takeIf { it.containsKey(MediaFormat.KEY_SAMPLE_RATE) }
            ?.getInteger(MediaFormat.KEY_SAMPLE_RATE)
    } catch (e: Exception) {
        Log.w("NowPlayingScreen", "Could not read sample rate", e)
        null
    } finally {
        extractor.release()
    }
}

/** Longer than the gap in the sound when a song is skipped or sought, so only a real pause lets the glow go. */
private const val PAUSE_WAIT_MILLIS = 250

private const val PAUSE_FADE_MILLIS = 700
private const val PLAY_FADE_MILLIS = 450

/** The queue covers most of the way up in its first moments, so its glow has to be there early to be seen. */
private const val GLOW_APPEAR_MILLIS = 140

private const val GLOW_FADE_MILLIS = 350

/** Gives the queue time to slide most of the way down before its glow starts to fade. */
private const val GLOW_WAIT_MILLIS = 120

/** The full player, or a turntable for a vinyl. The queue, or the vinyl's tracks, opens over it and comes back with back or its own back button. */
@Composable
fun NowPlayingScreen(
    libraryViewModel: LibraryViewModel,
    playbackViewModel: PlaybackViewModel,
    cover: String?,
    onBackClick: () -> Unit,
    spin: MutableFloatState,
    artworkAlpha: () -> Float = { 1f },
    onArtworkPositioned: (LayoutCoordinates?) -> Unit = {},
    nextSongId: String? = null,
    hidesStatusBar: Boolean = true
) {
    val allSongs by libraryViewModel.allSongs.collectAsState()
    val currentSong = allSongs.find { it.songId == (nextSongId ?: playbackViewModel.currentSongId) }
    var showQueue by rememberSaveable { mutableStateOf(false) }

    val playingSide = holdWhileClosing(isCurrent = playbackViewModel.currentSongId != null, playbackViewModel.playingSide)
    val side = playingSide.takeIf { nextSongId == null }
    val vinyls by libraryViewModel.vinylSummaries.collectAsState()
    val vinyl = side?.let { playing -> vinyls.find { it.vinyl.vinylId == playing.vinylId } }
    val songsById = remember(allSongs) { allSongs.associateBy { it.songId } }
    val hasQueue = playbackViewModel.currentSongId != null

    // The glow is only there while something plays. Turning a record over or winding it along counts too
    val winder = remember { SideWinder() }
    val isActive = holdWhileClosing(
        isCurrent = playbackViewModel.currentSongId != null,
        playbackViewModel.isPlaying || playbackViewModel.flippingTo != null || winder.isWinding && winder.playsAfter
    )
    val playingGlow by animateFloatAsState(
        targetValue = if (isActive) 1f else 0f,
        animationSpec = if (isActive) tween(PLAY_FADE_MILLIS) else tween(PAUSE_FADE_MILLIS, delayMillis = PAUSE_WAIT_MILLIS),
        label = "playingGlow"
    )

    if (hidesStatusBar) HideStatusBar()
    BackHandler(enabled = showQueue) { showQueue = false }

    // The queue slides up over the player, which stays still underneath until it is covered
    AnimatedContent(
        targetState = showQueue,
        transitionSpec = {
            if (targetState) {
                (slideInVertically { it } togetherWith ExitTransition.KeepUntilTransitionsFinished)
                    .apply { targetContentZIndex = 1f }
            } else {
                (EnterTransition.None togetherWith slideOutVertically { it })
                    .apply { targetContentZIndex = -1f }
            }
        },
        label = "playerOrQueue",
        modifier = Modifier.fillMaxSize()
    ) { isQueue ->
        // The queue's glow reaches above it, so it appears as the queue leaves the bottom of the screen, and
        // fades as the queue gets back there. Otherwise it would pop in and out at the bottom
        val queueGlow by transition.animateFloat(
            transitionSpec = {
                if (targetState == EnterExitState.PostExit) tween(GLOW_FADE_MILLIS, delayMillis = GLOW_WAIT_MILLIS)
                else tween(GLOW_APPEAR_MILLIS, easing = LinearOutSlowInEasing)
            },
            label = "queueGlow"
        ) { state -> if (state == EnterExitState.Visible) 1f else 0f }

        // Each page draws its own background, so nothing shows through while one slides over the other
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        ) {
            PlayerBackdrop(artUri = cover, glow = { if (isQueue) playingGlow * queueGlow else playingGlow })

            if (isQueue && vinyl != null) {
                SideTracksScreen(
                    vinyl = vinyl,
                    playingSideId = side.sideId,
                    songsById = songsById,
                    playbackViewModel = playbackViewModel,
                    onBack = { showQueue = false }
                )
            } else if (isQueue) {
                QueueScreen(
                    libraryViewModel = libraryViewModel,
                    playbackViewModel = playbackViewModel,
                    onBack = { showQueue = false }
                )
            } else if (vinyl != null) {
                VinylPlayerPage(
                    summary = vinyl,
                    songsById = songsById,
                    cover = cover,
                    playbackViewModel = playbackViewModel,
                    onClose = onBackClick,
                    onOpenTracks = { showQueue = true },
                    winder = winder,
                    spin = spin,
                    labelAlpha = artworkAlpha,
                    onLabelPositioned = onArtworkPositioned
                )
            } else {
                PlayerPage(
                    song = currentSong,
                    previousSong = holdWhileClosing(hasQueue, playbackViewModel.previousSongId?.let(songsById::get)),
                    nextSong = holdWhileClosing(hasQueue, playbackViewModel.nextSongId?.let(songsById::get)),
                    isGettingReady = nextSongId != null,
                    libraryViewModel = libraryViewModel,
                    playbackViewModel = playbackViewModel,
                    onClose = onBackClick,
                    onOpenQueue = { showQueue = true },
                    artworkAlpha = artworkAlpha,
                    onArtworkPositioned = onArtworkPositioned
                )
            }
        }
    }
}

@Composable
private fun HideStatusBar() {
    val window = LocalActivity.current?.window ?: return
    DisposableEffect(window) {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.statusBars())
        onDispose { controller.show(WindowInsetsCompat.Type.statusBars()) }
    }
}

/**
 * A blurred copy of the cover fading into the background. Blur needs Android 12, so older phones
 * get a glow in the song's colour instead. [glow] is how much of either shows, from 0 to 1.
 */
@Composable
private fun PlayerBackdrop(artUri: String?, glow: () -> Float) {
    val background = MaterialTheme.colorScheme.background
    val glowColour = MaterialTheme.colorScheme.primary

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        if (artUri != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            // Wider than the screen, so the blur's faded edges fall outside it.
            // The fade goes inside the blur: outside, it would cut the blur off at the image's edges
            AsyncImage(
                model = artUri,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .wrapContentSize(Alignment.TopStart, unbounded = true)
                    .offset(x = -maxWidth * 0.18f, y = -maxHeight * 0.07f)
                    .size(width = maxWidth * 1.36f, height = maxHeight * 0.73f)
                    .blur(64.dp, BlurredEdgeTreatment.Unbounded)
                    .graphicsLayer { alpha = 0.62f * glow() }
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawBehind {
                        drawRect(
                            Brush.radialGradient(
                                colors = listOf(glowColour.copy(alpha = 0.32f * glow()), Color.Transparent),
                                center = Offset(size.width / 2, size.height * 0.3f),
                                radius = size.width
                            )
                        )
                    }
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to background.copy(alpha = 0.25f),
                        0.45f to background.copy(alpha = 0.6f),
                        0.72f to background
                    )
                )
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .playerDots(MaterialTheme.colorScheme.primary)
        )
    }
}

/** Dots that fade out from behind the cover, drawn over the backdrop. */
internal fun Modifier.playerDots(colour: Color): Modifier = drawWithCache {
    val spacing = 18.dp.toPx()
    val radius = 1.1.dp.toPx()
    val centre = Offset(size.width / 2, 230.dp.toPx())
    val reachX = size.width * 0.85f
    val reachY = 380.dp.toPx()
    val width = size.width

    // Each dot with its opacity: solid near the cover, gone at the edge of the oval
    val dots = buildList {
        var y = spacing / 2
        while (y < centre.y + reachY) {
            var x = spacing / 2
            while (x < width) {
                val distance = hypot((x - centre.x) / reachX, (y - centre.y) / reachY)
                val fade = ((1f - distance) / 0.7f).coerceIn(0f, 1f)
                if (fade > 0.02f) add(Offset(x, y) to 0.6f * fade)
                x += spacing
            }
            y += spacing
        }
    }

    onDrawBehind {
        dots.forEach { (position, alpha) -> drawCircle(colour, radius, position, alpha) }
    }
}

/** [isGettingReady] is while [song] is only the one on an open song sheet, before it has started. */
@Composable
private fun PlayerPage(
    song: Song?,
    previousSong: Song?,
    nextSong: Song?,
    isGettingReady: Boolean,
    libraryViewModel: LibraryViewModel,
    playbackViewModel: PlaybackViewModel,
    onClose: () -> Unit,
    onOpenQueue: () -> Unit,
    artworkAlpha: () -> Float,
    onArtworkPositioned: (LayoutCoordinates?) -> Unit
) {
    val queue = playbackViewModel.currentQueue
    val entry = queue.getOrNull(playbackViewModel.currentQueueIndex)
    val playing = when {
        song == null -> null
        isGettingReady -> CarouselSong(song.songId, song)
        else -> entry?.takeIf { it.songId == song.songId }?.let { CarouselSong(it.entryId, song) }
    }
    val carousel = rememberCoverCarousel(first = playing)
    SideEffect {
        val shown = carousel.current
        if (playing != null) carousel.update(
            playing = playing,
            previous = previousSong.takeIf { !isGettingReady },
            next = nextSong.takeIf { !isGettingReady },
            direction = if (shown == null || shown.key == playing.key) 0
            else slideDirection(queue.map { it.entryId }, shown.key, playing.key, playbackViewModel.repeatMode == Player.REPEAT_MODE_ALL)
        )
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 16.dp)
    ) {
        var showDetails by remember { mutableStateOf(false) }
        if (showDetails && song != null) {
            SongDetailsDialog(song = song, onDismiss = { showDetails = false })
        }

        TopRow(onClose = onClose, modifier = Modifier.settlesIn()) { choose ->
            StyledDropdownItem(R.drawable.info, "Song details") { choose { showDetails = true } }
            StyledDropdownItem(R.drawable.options_delete, "Clear queue", tint = MaterialTheme.colorScheme.error) {
                choose {
                    playbackViewModel.dismissQueue()
                    onClose()
                }
            }
        }

        // Sits right under the top row, with any spare height left at the bottom
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            Artwork(
                carousel = carousel,
                playbackViewModel = playbackViewModel,
                artworkAlpha = artworkAlpha,
                onPositioned = onArtworkPositioned
            )

            SongInfo(
                song = song,
                carousel = carousel,
                onToggleFavourite = { song?.songId?.let(libraryViewModel::toggleFavourite) },
                modifier = Modifier.padding(top = 24.dp).settlesIn()
            )

            SeekBar(
                song = song,
                playbackViewModel = playbackViewModel,
                modifier = Modifier.padding(top = 8.dp).settlesIn()
            )

            MainButtons(
                playbackViewModel = playbackViewModel,
                carousel = carousel,
                modifier = Modifier.padding(top = 12.dp).settlesIn()
            )

            ToggleButtons(
                playbackViewModel = playbackViewModel,
                onOpenQueue = onOpenQueue,
                modifier = Modifier.padding(top = 12.dp).settlesIn()
            )

            NextInQueue(nextSong?.title, modifier = Modifier.padding(top = 14.dp).settlesIn())
        }
    }
}

// Top

/** The time and battery between the player's buttons. Every item in [menu] closes it through its `choose`. */
@Composable
internal fun TopRow(
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    menu: @Composable (choose: (action: () -> Unit) -> Unit) -> Unit
) {
    var showMenu by remember { mutableStateOf(false) }

    Row(verticalAlignment = Alignment.CenterVertically, modifier = modifier.fillMaxWidth()) {
        PlayerRoundButton(iconRes = R.drawable.chevron_down, contentDescription = "Close player", onClick = onClose)

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 12.dp)
        ) {
            PlayerStatus()
        }

        Box {
            PlayerRoundButton(iconRes = R.drawable.options, contentDescription = "More options", onClick = { showMenu = true })

            DropdownMenu(
                expanded = showMenu,
                onDismissRequest = { showMenu = false },
                offset = DpOffset(x = (-10).dp, y = 0.dp),
                shape = RoundedCornerShape(20.dp),
                containerColor = MaterialTheme.colorScheme.surfaceColorAtElevation(8.dp)
            ) {
                menu { action ->
                    showMenu = false
                    action()
                }
            }
        }
    }
}

@Composable
internal fun PlayerRoundButton(iconRes: Int, contentDescription: String, onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.8f))
            .clickable(role = Role.Button, onClick = onClick)
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = contentDescription,
            tint = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.size(22.dp)
        )
    }
}

// Artwork

/**
 * Double tap either side to skip 10 seconds, then tap to skip 10 more. The previous and next covers are on
 * either side, off the screen, and come along when it is swiped.
 */
@Composable
private fun ColumnScope.Artwork(
    carousel: CoverCarousel,
    playbackViewModel: PlaybackViewModel,
    artworkAlpha: () -> Float,
    onPositioned: (LayoutCoordinates?) -> Unit
) {
    // While the queue is open the cover is gone, so there is nothing for it to fly to
    val reportPosition by rememberUpdatedState(onPositioned)
    DisposableEffect(Unit) { onDispose { reportPosition(null) } }

    val skipMotion = rememberSkipMotion()
    val shape = RoundedCornerShape(32.dp)

    // From one cover to the next, which puts them and their shadows just off the screen however small the cover is
    val screenWidth = LocalWindowInfo.current.containerSize.width
    val shadowWidth = with(LocalDensity.current) { 20.dp.toPx() }
    var coverWidth by remember { mutableIntStateOf(0) }
    fun step() = ((screenWidth + coverWidth) / 2f + shadowWidth).coerceAtLeast(1f)

    // The covers either side can wait until the player has opened
    val player = LocalPlayerSheet.current
    val isOpen by remember(player) { derivedStateOf { player == null || player.isCoverHome } }
    val shown = carousel.shown
    val places = if (isOpen) minOf(shown.first, carousel.position - 1)..maxOf(shown.last, carousel.position + 1) else shown

    Box(
        modifier = Modifier
            .padding(top = 16.dp)
            // Shrinks on short screens so the buttons always fit
            .weight(1f, fill = false)
            .aspectRatio(1f, matchHeightConstraintsFirst = true)
            .onSizeChanged { coverWidth = it.width }
            .onGloballyPositioned { reportPosition(it) }
            .graphicsLayer { alpha = artworkAlpha() }
            .pointerInput(Unit) {
                detectTapGestures(
                    // Counts the taps itself, as each one after a double tap skips again
                    onTap = { offset ->
                        val isForward = offset.x >= size.width / 2
                        skipMotion.tap(offset, isForward, time = SystemClock.uptimeMillis()) {
                            playbackViewModel.skipAlong(if (isForward) SKIP_MS else -SKIP_MS)
                        }
                    }
                )
            }
            .draggable(
                state = rememberDraggableState { delta -> carousel.drag(delta / step()) },
                orientation = Orientation.Horizontal,
                enabled = playbackViewModel.canSkip,
                onDragStarted = {
                    skipMotion.end()
                    carousel.startDrag()
                },
                onDragStopped = { velocity ->
                    carousel.endDrag(velocity / step()) { direction ->
                        if (direction > 0) playbackViewModel.skipToNext() else playbackViewModel.skipToPreviousForce()
                    }
                }
            )
            .semantics {
                contentDescription = carousel.current?.let { "${it.song.album} cover" } ?: "Cover"
                customActions = listOf(
                    CustomAccessibilityAction("Back 10 seconds") { playbackViewModel.skipAlong(-SKIP_MS); true },
                    CustomAccessibilityAction("Forward 10 seconds") { playbackViewModel.skipAlong(SKIP_MS); true }
                )
            }
    ) {
        for (place in places) key(place) {
            val song = carousel.songAt(place)
            if (song != null || place == carousel.position) CoverImage(
                path = song?.songArtUri,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { translationX = (place - carousel.scroll) * step() }
                    .shadow(elevation = 18.dp, shape = shape)
                    .clip(shape)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            )
        }
        Box(modifier = Modifier.fillMaxSize().clip(shape)) { SkipIndicator(skipMotion) }
    }
}

// Song details and seek bar

@Composable
private fun SongInfo(song: Song?, carousel: CoverCarousel, onToggleFavourite: () -> Unit, modifier: Modifier = Modifier) {
    val isFavourite = song?.isFavourite == true

    // In front of the seek bar, for the heart's specks to fall over it
    Row(verticalAlignment = Alignment.CenterVertically, modifier = modifier.zIndex(1f).fillMaxWidth()) {
        Box(modifier = Modifier.weight(1f).clipToBounds()) {
            for (place in carousel.shown) key(place) {
                val shownSong = carousel.songAt(place)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (place == carousel.position) Modifier else Modifier.clearAndSetSemantics { })
                        .graphicsLayer {
                            // Along with the covers, one fading out as the other comes in
                            val away = place - carousel.scroll
                            translationX = away * size.width
                            alpha = (1f - abs(away) * 1.4f).coerceIn(0f, 1f)
                        }
                ) {
                    Text(
                        text = shownSong?.title.orEmpty(),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        modifier = Modifier.basicMarquee()
                    )
                    Text(
                        text = shownSong?.artists.orEmpty(),
                        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }
        }

        // A new heart for each song, so one song's animation never carries on into the next
        key(song?.songId) {
            FavouriteButton(
                isFavourite = isFavourite,
                onToggle = onToggleFavourite,
                corner = 18.dp,
                iconSize = 23.dp,
                modifier = Modifier
                    .padding(start = 12.dp)
                    .size(50.dp)
            )
        }
    }
}

@Composable
private fun SeekBar(song: Song?, playbackViewModel: PlaybackViewModel, modifier: Modifier = Modifier) {
    val position = playbackViewModel.currentPosition
    val duration = playbackViewModel.duration
    val labelStyle = MaterialTheme.typography.labelMedium
    val labelColour = MaterialTheme.colorScheme.onSurfaceVariant
    val sampleRate = rememberSampleRate(song?.filePath)

    Column(modifier = modifier.fillMaxWidth()) {
        WavySlider(
            positionMs = position,
            durationMs = duration,
            isPlaying = playbackViewModel.isPlaying,
            onSeek = playbackViewModel::seekTo,
            colour = MaterialTheme.colorScheme.primary,
            trackColour = MaterialTheme.colorScheme.outlineVariant
        )

        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Text(formatTime(position), style = labelStyle, color = labelColour)
            Text(audioDetailsLabel(song?.filePath, sampleRate), style = labelStyle, color = labelColour)
            Text(formatTime(duration), style = labelStyle, color = labelColour)
        }
    }
}

// Buttons

@Composable
private fun MainButtons(playbackViewModel: PlaybackViewModel, carousel: CoverCarousel, modifier: Modifier = Modifier) {
    val isPlaying = playbackViewModel.isPlaying
    val duration = playbackViewModel.duration
    val hasFinished = !isPlaying && duration in 1..playbackViewModel.currentPosition
    val hasNext = playbackViewModel.nextSongId != null

    // The play button is a rounded square while playing and a circle while paused
    val playCorner by animateDpAsState(if (isPlaying) 26.dp else 41.dp, label = "playCorner")

    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
            .fillMaxWidth()
            .height(82.dp)
    ) {
        SkipButton(
            isBackwards = true,
            onClick = { if (playbackViewModel.skipToPrevious()) carousel.head(-1) else carousel.nudge() },
            enabled = playbackViewModel.canSkip,
            modifier = Modifier.weight(1f)
        )
        PlayerButton(
            onClick = playbackViewModel::togglePlayPause,
            shape = RoundedCornerShape(playCorner),
            colour = MaterialTheme.colorScheme.primary,
            modifier = Modifier.weight(1.35f)
        ) {
            PlayPauseIcon(
                isPlaying = isPlaying,
                hasFinished = hasFinished,
                contentDescription = when {
                    isPlaying -> "Pause"
                    hasFinished -> "Play again"
                    else -> "Play"
                },
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(32.dp)
            )
        }
        SkipButton(
            isBackwards = false,
            onClick = {
                carousel.head(1)
                playbackViewModel.skipToNext()
            },
            enabled = hasNext,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun SkipButton(isBackwards: Boolean, onClick: () -> Unit, enabled: Boolean, modifier: Modifier) {
    val run = rememberStepMotion()
    PlayerButton(
        onClick = {
            run.step()
            onClick()
        },
        shape = CircleShape,
        colour = MaterialTheme.colorScheme.secondaryContainer,
        enabled = enabled,
        modifier = modifier
    ) {
        RunningIcon(
            run = SkipRun,
            place = { run.value },
            isBackwards = isBackwards,
            contentDescription = if (isBackwards) "Previous song" else "Next song",
            tint = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = if (enabled) 1f else 0.35f),
            modifier = Modifier.size(28.dp)
        )
    }
}

@Composable
private fun ToggleButtons(
    playbackViewModel: PlaybackViewModel,
    onOpenQueue: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isShuffleOn = playbackViewModel.isShuffleOn
    val repeatMode = playbackViewModel.repeatMode
    val outer = 29.dp
    val inner = 8.dp

    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier
            .fillMaxWidth()
            .height(58.dp)
    ) {
        ToggleButton(
            state = if (isShuffleOn) "On" else "Off",
            isOn = isShuffleOn,
            onClick = playbackViewModel::toggleShuffle,
            enabled = playbackViewModel.canSkip,
            shape = RoundedCornerShape(topStart = outer, bottomStart = outer, topEnd = inner, bottomEnd = inner),
            modifier = Modifier.weight(1f)
        ) { tint, size -> Icon(painterResource(R.drawable.song_shuffle), "Shuffle", size, tint) }
        ToggleButton(
            state = when (repeatMode) {
                Player.REPEAT_MODE_ALL -> "All songs"
                Player.REPEAT_MODE_ONE -> "This song"
                else -> "Off"
            },
            isOn = repeatMode != Player.REPEAT_MODE_OFF,
            onClick = playbackViewModel::toggleRepeatMode,
            enabled = playbackViewModel.canSkip,
            shape = RoundedCornerShape(inner),
            modifier = Modifier.weight(1f)
        ) { tint, size ->
            MorphIcon(
                icon = when (repeatMode) {
                    Player.REPEAT_MODE_ALL -> LoopAllIcon
                    Player.REPEAT_MODE_ONE -> LoopOneIcon
                    else -> LoopOffIcon
                },
                contentDescription = "Loop",
                tint = tint,
                modifier = size
            )
        }
        ToggleButton(
            state = null,
            isOn = false,
            onClick = onOpenQueue,
            shape = RoundedCornerShape(topStart = inner, bottomStart = inner, topEnd = outer, bottomEnd = outer),
            modifier = Modifier.weight(1f)
        ) { tint, size -> Icon(painterResource(R.drawable.song_queue), "Queue", size, tint) }
    }
}

/** The line under the buttons. It keeps its height when nothing comes next, so the page doesn't move. */
@Composable
private fun NextInQueue(title: String?, modifier: Modifier = Modifier) {
    val style = MaterialTheme.typography.bodySmall
    val height = with(LocalDensity.current) { style.lineHeight.toDp() }

    Crossfade(
        targetState = title,
        label = "nextInQueue",
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = height)
    ) { shown ->
        if (shown != null) Text(
            text = "Next in queue: $shown",
            style = style,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun ToggleButton(
    state: String?,
    isOn: Boolean,
    onClick: () -> Unit,
    shape: Shape,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: @Composable (tint: Color, size: Modifier) -> Unit
) {
    val colour by animateColorAsState(
        if (isOn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
        label = "toggleColour"
    )
    val contentColour by animateColorAsState(
        if (isOn) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
        label = "toggleContent"
    )

    PlayerButton(
        onClick = onClick,
        shape = shape,
        colour = colour,
        enabled = enabled,
        modifier = modifier.semantics { if (state != null) stateDescription = state }
    ) { icon(contentColour.copy(alpha = if (enabled) 1f else 0.35f), Modifier.size(23.dp)) }
}

@Composable
private fun PlayerButton(
    onClick: () -> Unit,
    shape: Shape,
    colour: Color,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: @Composable () -> Unit
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxHeight()
            .clip(shape)
            .background(colour)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
    ) { icon() }
}
