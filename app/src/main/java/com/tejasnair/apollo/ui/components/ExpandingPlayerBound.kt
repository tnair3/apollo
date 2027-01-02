package com.tejasnair.apollo.ui.components

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.tejasnair.apollo.R
import com.tejasnair.apollo.ui.screens.LabelFront
import com.tejasnair.apollo.ui.screens.NowPlayingScreen
import com.tejasnair.apollo.ui.theme.PlayerTheme
import com.tejasnair.apollo.ui.viewmodel.LibraryViewModel
import com.tejasnair.apollo.ui.viewmodel.PlaybackViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * The full player. The mini player's card in [BottomDock] grows into it: the card keeps its colour
 * and shape as it moves and fills the screen, and the cover flies into the large cover. Only the
 * details that differ, such as text and buttons, fade. Closing shrinks it back into the card.
 *
 * From a song sheet it comes in at full size instead, around the sheet's cover. The sheet draws that
 * cover until it lands, over everything here. See [SheetCover].
 */
@Composable
fun ExpandingPlayerBound(
    state: PlayerSheetState,
    playing: NowPlaying?,
    onClose: () -> Unit,
    playbackViewModel: PlaybackViewModel,
    libraryViewModel: LibraryViewModel
) {
    val scope = rememberCoroutineScope()
    val isVisible by remember(state) { derivedStateOf { state.isShown || state.next != null } }
    var origin by remember { mutableStateOf(Offset.Zero) }
    var screen by remember { mutableStateOf(IntSize.Zero) }

    // Only added while open, so it comes before any back handling on the page underneath
    if (state.target == PlayerPosition.OPEN) {
        PredictiveBackHandler { gesture ->
            try {
                gesture.collect { event -> state.previewBack(event.progress) }
                onClose()
            } catch (e: CancellationException) {
                scope.launch { state.moveTo(PlayerPosition.OPEN) }
                throw e
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned {
                state.travelPx = it.size.height.toFloat().coerceAtLeast(1f)
                origin = it.positionInRoot()
                screen = it.size
            }
    ) {
        if (isVisible && screen != IntSize.Zero) {
            PlayerTheme(seed = state.next?.seed) {
                val playerColour = MaterialTheme.colorScheme.background
                val density = LocalDensity.current
                val cornerPx = with(density) { 32.dp.toPx() }
                val full = Size(screen.width.toFloat(), screen.height.toFloat())
                val card = miniCard(state.miniBounds?.translate(-origin), full)
                val sheet = state.opening
                val next = state.next

                // The large cover, at full size inside the player, and the player laid out at full size
                var artInPlayer by remember { mutableStateOf<Rect?>(null) }
                // How far round a record is, so its label straightens up on the way back to the mini player
                val spin = remember { mutableFloatStateOf(0f) }
                var playerLayout by remember { mutableStateOf<LayoutCoordinates?>(null) }

                fun frame(): PlayerFrame {
                    val frame = playerFrame(state.expansion, card, full, cornerPx)
                    if (sheet == null) return frame
                    val open = if (sheet.rises) risingFrame(state.expansion, full, cornerPx) else playerFrame(1f, card, full, cornerPx)
                    return lerp(frame, open, state.openingAmount)
                }

                fun frameShape(frame: PlayerFrame) = RoundedCornerShape(
                    topStart = frame.corner,
                    topEnd = frame.corner,
                    bottomEnd = frame.seamCorner,
                    bottomStart = frame.seamCorner
                )

                val isOnRecord = holdWhileClosing(
                    isCurrent = playbackViewModel.currentSongId != null,
                    playbackViewModel.playingSide != null
                )

                // Where the mini player's cover is, and where it goes
                val miniArt = state.miniArtBounds?.translate(-origin)

                if (sheet != null) {
                    val hasPlace = artInPlayer != null
                    SideEffect {
                        if (hasPlace) state.openingArt = {
                            val large = artInPlayer ?: sheet.bounds
                            // To the mini player instead if it is closed part way
                            val start = lerp(miniArt?.translate(origin) ?: sheet.bounds, sheet.bounds, state.openingAmount)
                            val startCorner = between((miniArt ?: sheet.bounds).width / 2, sheet.corner, state.openingAmount)
                            ArtPlace(
                                bounds = coverPlace(state.lift, state.bloom, start, large.translate(origin)),
                                corner = between(startCorner, if (isOnRecord) large.width / 2 else cornerPx, state.bloom.coerceIn(0f, 1f)),
                                elevation = with(density) { 18.dp.toPx() } * state.bloom.coerceIn(0f, 1f),
                                // A song's cover isn't the one on the record's label
                                alpha = if (isOnRecord && !sheet.isLabel) 1f - pageFade(state.expansion) else 1f
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .layout { measurable, constraints ->
                            val frame = frame()
                            val placeable = measurable.measure(
                                Constraints.fixed(
                                    frame.width.roundToInt().coerceAtLeast(1),
                                    frame.height.roundToInt().coerceAtLeast(1)
                                )
                            )
                            layout(constraints.maxWidth, constraints.maxHeight) {
                                placeable.place(frame.left.roundToInt(), frame.top.roundToInt())
                            }
                        }
                        .graphicsLayer {
                            alpha = if (state.isShown) between(1f, if (sheet?.rises == true) 1f else pageFade(state.expansion), state.openingAmount)
                            else 0f // Only getting ready
                            shape = frameShape(frame())
                            clip = true
                        }
                        .drawWithContent {
                            drawContent()
                            // The card's outline, fading as it grows. Drawn twice as wide, as half is clipped away
                            val outline = state.borderColour
                            val fade = borderFade(state.expansion) * (1f - state.openingAmount)
                            if (outline.isSpecified && fade > 0f) {
                                drawOutline(
                                    outline = frameShape(frame()).createOutline(size, layoutDirection, this),
                                    color = outline.copy(alpha = outline.alpha * fade),
                                    style = Stroke(width = 2.dp.toPx())
                                )
                            }
                        }
                        .playerDrag(state)
                        .drawBehind {
                            // Solid throughout: it is the card, changing colour into the player's background
                            val cardColour = state.cardColour.takeOrElse { playerColour }
                            val change = ((state.expansion - 0.1f) / 0.5f).coerceIn(0f, 1f)
                            drawRect(lerp(cardColour, playerColour, maxOf(change, state.openingAmount)))
                        }
                ) {
                    // The full player, laid out at full size and scaled to the frame's width so nothing reflows
                    Box(
                        modifier = Modifier
                            .layout { measurable, constraints ->
                                val placeable = measurable.measure(Constraints.fixed(screen.width, screen.height))
                                layout(constraints.maxWidth, constraints.maxHeight) {
                                    placeable.placeWithLayer(0, 0) {
                                        val frame = frame()
                                        transformOrigin = TransformOrigin(0f, 0f)
                                        scaleX = frame.scale
                                        scaleY = frame.scale
                                        alpha = maxOf(fullPlayerFade(state.expansion), state.openingAmount)
                                    }
                                }
                            }
                            .onGloballyPositioned { playerLayout = it }
                    ) {
                        CompositionLocalProvider(LocalPlayerSheet provides state) {
                            NowPlayingScreen(
                                libraryViewModel = libraryViewModel,
                                playbackViewModel = playbackViewModel,
                                cover = if (next != null) next.cover else playing?.cover,
                                nextSongId = next?.songId,
                                hidesStatusBar = state.isShown,
                                onBackClick = onClose,
                                spin = spin,
                                // The flying cover stands in for it until that has landed
                                artworkAlpha = {
                                    val hasOwnCover = sheet != null && (sheet.rises || isOnRecord && !sheet.isLabel)
                                    if (state.isCoverHome || artInPlayer == null || hasOwnCover) 1f else 0f
                                },
                                onArtworkPositioned = { artwork ->
                                    artInPlayer = artwork?.let { playerLayout?.localBoundingBoxOf(it) }
                                }
                            )
                        }
                    }

                    // The mini player's details, fading as it opens. Its cover is the flying one below. Once it has
                    // faded it isn't placed at all, or its buttons could still be tapped over the player's own
                    fun miniFade() = miniPlayerFade(state.expansion) * (1f - state.openingAmount)
                    MiniPlayer(
                        playing = playing,
                        playbackViewModel = playbackViewModel,
                        onOpenPlayer = {},
                        onDismissQueue = {},
                        showArt = false,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(with(density) { card.height.toDp() })
                            .layout { measurable, constraints ->
                                val mini = measurable.measure(constraints)
                                layout(mini.width, mini.height) { if (miniFade() > 0f) mini.place(0, 0) }
                            }
                            .graphicsLayer { alpha = miniFade() }
                    )
                }

                val lifted = state.lifted
                if (sheet != null && lifted != null) {
                    LiftedCoverCopy(state, lifted, from = sheet, origin = origin, spin = { spin.floatValue })
                }

                val large = artInPlayer
                val hasMiniArt = miniArt != null && miniArt.width > 0f && miniArt.height > 0f
                if (state.isShown && sheet == null && playing != null && hasMiniArt && large != null) {
                    FlyingCover(
                        state = state,
                        cover = playing.cover,
                        from = miniArt,
                        to = large,
                        corner = if (isOnRecord) large.width / 2 else cornerPx,
                        isOnRecord = isOnRecord,
                        spin = { spin.floatValue }
                    )
                }
            }
        }
    }
}

/**
 * The cover on its way between the mini player and the full player. It stays at its full size and is only
 * scaled as it is drawn. Laying it out again each time would put it on whole pixels, which shows as a shake.
 */
@Composable
private fun FlyingCover(
    state: PlayerSheetState,
    cover: String?,
    from: Rect,
    to: Rect,
    corner: Float,
    isOnRecord: Boolean,
    spin: () -> Float
) {
    val density = LocalDensity.current
    val turn = remember { CoverTurn() }
    val placeholder = if (isOnRecord) R.drawable.vinyl_placeholder else R.drawable.cover_missing

    Box(
        modifier = Modifier
            .graphicsLayer {
                if (state.isCoverHome) {
                    alpha = 0f
                    return@graphicsLayer
                }
                val place = coverPlace(state.lift, state.bloom, from, to)
                val scale = place.width / to.width
                val grown = state.bloom.coerceIn(0f, 1f)
                transformOrigin = TransformOrigin(0f, 0f)
                translationX = place.left
                translationY = place.top
                scaleX = scale
                scaleY = scale
                // From a circle to the large cover's rounded square, or a record's round label
                shape = RoundedCornerShape(between(from.width / 2, corner, grown) / scale)
                shadowElevation = if (isOnRecord) 0f else 18.dp.toPx() * grown
                clip = true
            }
            .size(with(density) { to.width.toDp() }, with(density) { to.height.toDp() })
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    if (isOnRecord) rotationZ = turn.follow(spin(), state.isCoverHome) * state.bloom.coerceIn(0f, 1f)
                }
        ) {
            // The mini player's own picture, which is there straight away, until the large one has loaded
            if (cover != null) CoverImage(
                path = cover,
                placeholder = placeholder,
                modifier = Modifier
                    .graphicsLayer {
                        transformOrigin = TransformOrigin(0f, 0f)
                        scaleX = to.width / from.width
                        scaleY = to.height / from.height
                    }
                    .size(with(density) { from.width.toDp() }, with(density) { from.height.toDp() })
            )
            CoverImage(path = cover, placeholder = placeholder, modifier = Modifier.fillMaxSize())
        }
        // Comes in with the rest of the record. The light stays still, so it is outside of the spin
        if (isOnRecord) LabelFront(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = fullPlayerFade(state.expansion) }
        )
    }
}

/**
 * How far a cover has to turn to match a spinning record. It picks the shorter way as it sets off, then
 * keeps to it. Otherwise it would jump to the other side when the record passes half a turn on the way.
 */
internal class CoverTurn {
    private var angle: Float? = null

    fun follow(spin: Float, isAtRest: Boolean): Float {
        val last = angle.takeUnless { isAtRest }
        val next = if (last == null) nearestTurn(spin) else last + nearestTurn((spin - last).mod(360f))
        angle = next
        return next
    }
}

/** The same angle, turning whichever way is shorter. */
internal fun nearestTurn(degrees: Float): Float = if (degrees > 180f) degrees - 360f else degrees
