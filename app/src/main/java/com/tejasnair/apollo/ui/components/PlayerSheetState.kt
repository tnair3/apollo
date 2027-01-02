package com.tejasnair.apollo.ui.components

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.MutatorMutex
import androidx.compose.foundation.gestures.DraggableState
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/** The places the player can rest, in order from the top of the screen to below the bottom of it. */
enum class PlayerPosition(internal val value: Float) {
    OPEN(-1f),
    MINI(0f),
    DISMISSED(1f)
}

private const val FLING_DP_PER_SECOND = 450f
private const val OPEN_AT = -0.5f

/** How long the player takes to come in around the cover from a song sheet. */
private const val SHEET_OPEN_MILLIS = 600

/**
 * Moves [value] by a drag, where negative pixels go up and opening covers [travelPx]. Dragging
 * only opens and closes the player: the mini player is cleared by swiping it sideways instead.
 * An open player stops just short of the mini player, so a drag that closes it ends there.
 */
internal fun dragPlayer(
    value: Float,
    deltaPx: Float,
    travelPx: Float,
    miniHeightPx: Float,
    startedOpen: Boolean
): Float {
    val px = (if (value < 0f) value * travelPx else value * miniHeightPx) + deltaPx
    val moved = if (px < 0f) px / travelPx else px / miniHeightPx
    return moved.coerceIn(PlayerPosition.OPEN.value, if (startedOpen) -0.001f else PlayerPosition.MINI.value)
}

/** Where the player goes when it is let go at [value]. */
internal fun settlePlayer(value: Float, velocityDpPerSecond: Float): PlayerPosition = when {
    velocityDpPerSecond < -FLING_DP_PER_SECOND -> PlayerPosition.OPEN
    velocityDpPerSecond > FLING_DP_PER_SECOND -> PlayerPosition.MINI
    value <= OPEN_AT -> PlayerPosition.OPEN
    else -> PlayerPosition.MINI
}

private const val SWIPE_AWAY_AT = 0.4f
private const val SWIPE_FLING_DP_PER_SECOND = 900f

/** Whether a sideways swipe that ends here clears the queue, rather than springing back. */
internal fun shouldSwipeAway(offsetPx: Float, widthPx: Float, velocityDpPerSecond: Float): Boolean =
    offsetPx > widthPx * SWIPE_AWAY_AT || velocityDpPerSecond > SWIPE_FLING_DP_PER_SECOND

// The cards part here, becoming two pills
private const val PINCH_SPLIT = 0.1f
// While they pinch, the player half only follows the finger this much, so the split happens in place
private const val PINCH_LAG = 0.35f

/**
 * The seam-side corners of both cards while the player half is swiped [progress] of the way across,
 * as a horizontal and a vertical radius in pixels. The sides curve in at the seam, quicker in height
 * than in width so it reads as a pinch, and reach ordinary [finalPx] corners just as the cards part.
 */
internal fun pinchCorner(progress: Float, finalPx: Float): Pair<Float, Float> {
    val ease = FastOutSlowInEasing
    val p = (progress / PINCH_SPLIT).coerceIn(0f, 1f)
    return finalPx * ease.transform(p) to finalPx * ease.transform((p * 2f).coerceAtMost(1f))
}

/**
 * How far across the bar the player half has moved, from 0 to 1, when the finger has swiped
 * [progress] of the way. It holds back while the cards pinch, then catches up with the finger.
 */
internal fun pinchTravel(progress: Float): Float {
    val p = progress.coerceAtLeast(0f)
    val atSplit = PINCH_LAG * PINCH_SPLIT
    return if (p <= PINCH_SPLIT) PINCH_LAG * p else atSplit + (p - PINCH_SPLIT) * (1f - atSplit) / (1f - PINCH_SPLIT)
}

/** Whether the two cards are still joined at the seam. */
internal fun stillJoined(progress: Float): Boolean = progress < PINCH_SPLIT

/** How faded the player half is: it only starts to fade once it has parted from the tabs. */
internal fun partedFade(progress: Float): Float =
    ((progress - PINCH_SPLIT) / (1f - PINCH_SPLIT)).coerceIn(0f, 1f)

/** Where the full player is drawn at one moment of opening: its edges, scale and corners, in pixels. */
internal data class PlayerFrame(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
    val scale: Float,
    val corner: Float,
    val seamCorner: Float
)

/**
 * The full player's frame at [expansion], growing from the mini player's card [from] to the whole
 * of [full]. Its contents are drawn at full size and scaled to the frame's width, so nothing reflows.
 *
 * Its top corners start as the card's and square off as it fills the screen. Its bottom corners
 * start square, where the card meets the tabs, curve as it parts from them, then square off too.
 */
internal fun playerFrame(expansion: Float, from: Rect, full: Size, cornerPx: Float): PlayerFrame {
    val e = expansion.coerceIn(0f, 1f)
    fun between(start: Float, end: Float) = start + (end - start) * e
    val width = between(from.width, full.width)
    return PlayerFrame(
        left = between(from.left, 0f),
        top = between(from.top, 0f),
        width = width,
        height = between(from.height, full.height),
        scale = if (full.width > 0f) width / full.width else 1f,
        corner = between(cornerPx, 0f),
        seamCorner = cornerPx * (e / OPEN_SPLIT).coerceAtMost(1f) * (1f - e)
    )
}

// How far the player opens before the song card has fully parted from the tabs
internal const val OPEN_SPLIT = 0.08f

/**
 * The cover's place on its way between two others. [lift] is how far up it is, and [bloom] how far it has
 * grown. They are apart so that it lifts off first and then opens out, instead of being stretched in a
 * straight line. It goes across as it grows, which keeps it off the edge of the screen. A fast swipe can
 * send [bloom] below 0, but the cover never gets smaller than [from].
 */
internal fun coverPlace(lift: Float, bloom: Float, from: Rect, to: Rect): Rect {
    val grown = bloom.coerceAtLeast(0f)
    val width = between(from.width, to.width, grown)
    val height = between(from.height, to.height, grown)
    val left = between(from.center.x, to.center.x, grown) - width / 2
    val top = between(from.center.y, to.center.y, lift) - height / 2
    return Rect(left, top, left + width, top + height)
}

/** The whole player on its way up from the bottom of the screen. */
internal fun risingFrame(expansion: Float, full: Size, cornerPx: Float): PlayerFrame {
    val left = 1f - expansion.coerceIn(0f, 1f)
    return PlayerFrame(
        left = 0f,
        top = full.height * left,
        width = full.width,
        height = full.height,
        scale = 1f,
        corner = cornerPx * (left * 4f).coerceAtMost(1f), // Rounded until it is nearly there
        seamCorner = 0f
    )
}

/** Part of the way from one frame to another. */
internal fun lerp(from: PlayerFrame, to: PlayerFrame, amount: Float) = PlayerFrame(
    left = between(from.left, to.left, amount),
    top = between(from.top, to.top, amount),
    width = between(from.width, to.width, amount),
    height = between(from.height, to.height, amount),
    scale = between(from.scale, to.scale, amount),
    corner = between(from.corner, to.corner, amount),
    seamCorner = between(from.seamCorner, to.seamCorner, amount)
)

/**
 * Where the full player starts: the mini player's card where it was last [seen]. Before there is one, or once
 * the queue is dismissed and it has shrunk to nothing, a strip at the bottom.
 */
internal fun miniCard(seen: Rect?, full: Size): Rect =
    seen?.takeIf { it.width > 0f && it.height > 0f } ?: Rect(0f, full.height * 0.85f, full.width, full.height)

/** How visible the mini player and the full player's contents are while it opens. They cross over. */
/** How visible the card's outline is while it opens: it fades over the first third. */
internal fun borderFade(expansion: Float): Float = (1f - expansion / 0.3f).coerceIn(0f, 1f)

internal fun miniPlayerFade(expansion: Float): Float = (1f - expansion * 4f).coerceIn(0f, 1f)

internal fun fullPlayerFade(expansion: Float): Float = ((expansion - 0.15f) / 0.55f).coerceIn(0f, 1f)

/** The player's background when it opens from a song sheet, coming in behind the cover. */
internal fun pageFade(expansion: Float): Float = stretch(expansion, 0.05f, 0.6f)

/** The rest of the player then, which settles in once the cover is nearly there. */
internal fun detailsFade(expansion: Float): Float = stretch(expansion, 0.45f, 1f)

/** How far [progress] has got from [start] to [end], easing in and out. */
private fun stretch(progress: Float, start: Float, end: Float): Float {
    val part = ((progress - start) / (end - start)).coerceIn(0f, 1f)
    return part * part * (3f - 2f * part)
}

/**
 * The cover on an open song sheet or a page, which the player can open from in place of the mini player's.
 * [isLabel] is for a vinyl's own, which lands on the record. When there isn't one to be seen, the player [rises]
 * from the bottom of the screen instead.
 */
internal class SheetCover(val bounds: Rect, val corner: Float, val isLabel: Boolean = false, val rises: Boolean = false)

/** Where a cover is, how round it is, and how far it is off the page. */
internal class ArtPlace(val bounds: Rect, val corner: Float, val elevation: Float, val alpha: Float)

/**
 * The song on an open sheet. The player gets ready for it out of sight, as doing that later would hold up the
 * animation. [songId] is null when it opens from a page, as the song has already started by then.
 */
internal class NextSong(val songId: String?, val cover: String?, val seed: Int)

val LocalPlayerSheet = staticCompositionLocalOf<PlayerSheetState?> { null }

/** Shared by the mini player and the full player, so one drag can carry on from one to the other. */
@Stable
class PlayerSheetState(initial: PlayerPosition) {

    private var value by mutableFloatStateOf(initial.value)
    private val mutex = MutatorMutex()
    private var startedOpen = false

    var target by mutableStateOf(initial)
        private set

    /** 0 for the mini player, 1 when the player fills the screen. */
    val expansion: Float get() = (-value).coerceIn(0f, 1f)

    /**
     * 0 for the mini player, 1 when it has gone. If it wasn't there when the player started to open from a cover,
     * it stays away until the player is over it, or is closed part way.
     */
    val dismissal: Float get() = maxOf(value, dismissalBefore * openingAmount).coerceIn(0f, 1f)
    private var dismissalBefore = 0f

    var travelPx by mutableFloatStateOf(1f)
    var miniHeightPx by mutableFloatStateOf(1f)

    /** Where the mini player's card is on screen, which the full player grows out of. */
    var miniBounds by mutableStateOf<Rect?>(null)

    /** Where the mini player's cover is on screen, which flies into the full player's cover. */
    var miniArtBounds by mutableStateOf<Rect?>(null)

    /** The mini player card's colour and outline, which the full player starts with. */
    var cardColour by mutableStateOf(Color.Unspecified)
    var borderColour by mutableStateOf(Color.Unspecified)
    internal var density = 1f

    /** How far up the cover is, and how far it has grown. Each has a spring of its own, so they go a little past 1. */
    internal var lift by mutableFloatStateOf(if (initial == PlayerPosition.OPEN) 1f else 0f)
        private set
    internal var bloom by mutableFloatStateOf(lift)
        private set
    private var isSettling by mutableStateOf(false)

    /** Whether the cover is in its place in the open player, and not flying. */
    internal val isCoverHome: Boolean get() = expansion >= 1f && !isSettling

    /** The cover that the player is opening from, until it is open. */
    internal var opening by mutableStateOf<SheetCover?>(null)
        private set

    /** How much the player comes from [opening], from 1 to 0 for the mini player. */
    internal var openingAmount by mutableFloatStateOf(0f)
        private set

    /** The page's cover that is flying into the player, if it is opening from one. */
    internal var lifted by mutableStateOf<LiftedCover?>(null)
        private set

    /** The song to get ready for, or null when there isn't one. */
    internal var next by mutableStateOf<NextSong?>(null)

    /** Where the player wants the sheet's cover, once it has been laid out. */
    internal var openingArt by mutableStateOf<(() -> ArtPlace)?>(null)

    /** Whether any of the full player is drawn. */
    internal val isShown: Boolean get() = expansion > 0f || opening != null

    /** Gets the closed player ready for [moveTo] to open it from [cover]. A song sheet sets [next] for itself. */
    internal suspend fun openFrom(cover: SheetCover, next: NextSong? = this.next, lifted: LiftedCover? = null) {
        target = PlayerPosition.OPEN
        mutex.mutate {
            openingArt = null
            dismissalBefore = dismissal
            openingAmount = 1f
            opening = cover
            this.next = next
            this.lifted = lifted
            value = PlayerPosition.MINI.value
            // Nothing flies when it rises
            lift = if (cover.rises) 1f else 0f
            bloom = lift
        }
    }

    internal val draggableState = DraggableState { delta ->
        value = dragPlayer(value, delta, travelPx, miniHeightPx, startedOpen)
        coverFollows()
    }

    /** Keeps the cover with a finger. If it was caught part way, it closes the gap instead of jumping. */
    private fun coverFollows() {
        lift = expansion + (lift - expansion) * 0.8f
        bloom = expansion + (bloom - expansion) * 0.8f
    }

    suspend fun moveTo(position: PlayerPosition) = moveTo(position, velocityPx = 0f)

    private suspend fun moveTo(position: PlayerPosition, velocityPx: Float) {
        target = position
        coroutineScope {
            // Closed part way through opening, so it heads for the mini player
            if (position != PlayerPosition.OPEN && opening != null) launch {
                animate(openingAmount, 0f, animationSpec = tween(200)) { amount, _ -> openingAmount = amount }
            }
            settle(position, velocityPx / travelPx)
        }
        opening = null
        openingAmount = 0f
        lifted = null
        if (next?.songId == null) next = null
    }

    /** [velocity] is how fast a finger let go, in screens a second, for the springs to carry on from. */
    private suspend fun settle(position: PlayerPosition, velocity: Float) {
        val isOpening = position == PlayerPosition.OPEN
        val end = if (isOpening) 1f else 0f
        mutex.mutate {
            val start = value
            isSettling = true
            try {
                coroutineScope {
                    launch {
                        // From a cover nothing changes shape, so this only times the fades
                        val spec: AnimationSpec<Float> = when {
                            !isOpening -> playerSpring(damping = 1f, stiffness = 400f)
                            opening == null -> playerSpring(damping = 1f, stiffness = 320f)
                            opening?.rises == true -> playerSpring(damping = 1f, stiffness = 230f)
                            else -> tween(SHEET_OPEN_MILLIS, easing = LinearEasing)
                        }
                        animate(start, position.value, velocity, spec) { current, _ ->
                            value = current.coerceIn(minOf(start, position.value), maxOf(start, position.value))
                        }
                    }
                    // Up quickly and out softly, just past its size. On the way back it shrinks first, then drops
                    val liftSpring = if (isOpening) playerSpring(0.88f, 250f) else playerSpring(1f, 420f)
                    val bloomSpring = if (isOpening) playerSpring(0.82f, 145f) else playerSpring(1f, 520f)
                    launch { animate(lift, end, -velocity, liftSpring) { current, _ -> lift = current } }
                    launch { animate(bloom, end, -velocity, bloomSpring) { current, _ -> bloom = current } }
                }
            } finally {
                isSettling = false
            }
        }
    }

    private fun playerSpring(damping: Float, stiffness: Float) =
        spring(dampingRatio = damping, stiffness = stiffness, visibilityThreshold = 0.0005f)

    internal suspend fun startDrag() {
        mutex.mutate { startedOpen = target == PlayerPosition.OPEN }
    }

    internal suspend fun endDrag(velocityPx: Float) {
        moveTo(settlePlayer(value, velocityPx / density), velocityPx)
    }

    /** Pulls an open player down slightly while a back gesture is held. */
    internal suspend fun previewBack(progress: Float) {
        mutex.mutate {
            value = PlayerPosition.OPEN.value + progress * 0.12f
            lift = expansion
            bloom = expansion
        }
    }
}

@Composable
fun rememberPlayerSheetState(): PlayerSheetState {
    val density = LocalDensity.current.density
    val state = rememberSaveable(
        saver = Saver<PlayerSheetState, String>(
            save = { it.target.name },
            restore = { PlayerSheetState(PlayerPosition.valueOf(it)) }
        )
    ) {
        PlayerSheetState(PlayerPosition.DISMISSED)
    }
    SideEffect { state.density = density }
    return state
}

internal fun Modifier.playerDrag(state: PlayerSheetState): Modifier = draggable(
    state = state.draggableState,
    orientation = Orientation.Vertical,
    onDragStarted = { state.startDrag() },
    onDragStopped = { velocity -> state.endDrag(velocity) }
)

/** For the player's text and buttons, which come in last when it opens from a cover. */
@Composable
internal fun Modifier.settlesIn(): Modifier {
    val player = LocalPlayerSheet.current ?: return this
    return graphicsLayer {
        if (player.opening?.rises != false) return@graphicsLayer
        val arrived = between(1f, detailsFade(player.expansion), player.openingAmount)
        alpha = arrived
        translationY = (1f - arrived) * 20.dp.toPx()
    }
}
