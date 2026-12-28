package com.tejasnair.apollo.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.milliseconds

// Adding a song to the queue sends its cover from the song sheet down to the mini player. The sheet is in
// a window of its own above the app, so the cover flies in a third window above both, and places are
// measured on the screen because that is all the windows share.

private const val FLIGHT_MILLIS = 480
private const val MESSAGE_MILLIS = 1800

private fun LayoutCoordinates.boundsOnScreen() = Rect(positionOnScreen(), size.toSize())

/** The mini player's side of a cover landing on it. */
@Stable
class QueueLanding {
    /** Where the mini player's cover is, while there is one. */
    internal var art: LayoutCoordinates? = null

    /** Whether the mini player should leave its cover out, because it is still on its way. */
    internal var isAwaitingCover by mutableStateOf(false)

    /** Shown in place of the artist for a moment, such as "Added to queue". */
    internal var message by mutableStateOf<String?>(null)
        private set

    private var landings by mutableIntStateOf(0)
    private var hasLanded = false
    private val bump = Animatable(0f)

    /** Goes up to 1 as a cover lands, then springs back to 0. */
    internal val push: Float get() = bump.value

    internal fun artOnScreen(): Rect? = art?.takeIf { it.isAttached }?.boundsOnScreen()

    internal fun land(message: String?) {
        this.message = message
        hasLanded = true
        landings++
    }

    /** Plays the bump for each landing. Goes in the mini player's dock. */
    @Composable
    internal fun Bumps() {
        LaunchedEffect(landings) {
            // Not again when the dock comes back to a page
            if (!hasLanded) return@LaunchedEffect
            hasLanded = false
            launch {
                bump.animateTo(1f, tween(90))
                bump.animateTo(0f, spring(dampingRatio = 0.42f, stiffness = Spring.StiffnessMediumLow))
            }
            delay(MESSAGE_MILLIS.milliseconds)
            message = null
        }
    }
}

val LocalQueueLanding = staticCompositionLocalOf<QueueLanding?> { null }

/** The song sheet's side: its cover flying to the mini player. */
@Stable
internal class QueueFlight(private val landing: QueueLanding?) {
    /** The sheet's own cover. */
    var cover: LayoutCoordinates? = null

    /** Whether the flying cover has taken over from the one in the sheet. */
    var hasLeft by mutableStateOf(false)
        private set
    var isShown by mutableStateOf(false)
        private set
    var isLoaded by mutableStateOf(false)
    var from = Rect.Zero
        private set
    private var staysInPlace = false
    private val progress = Animatable(0f)

    /** Where the cover is on the screen now, or null to stay where it was in the sheet. */
    fun place(): Rect? = landing?.artOnScreen()?.let { flightPlace(progress.value, from, it) }

    val alpha: Float
        get() = when {
            landing?.artOnScreen() == null -> 1f - progress.value // Nowhere to go
            staysInPlace -> 1f
            else -> landingFade(progress.value)
        }

    val rounding: Float get() = progress.value

    /**
     * Closes the sheet and flies its cover to the mini player. In a [isNewQueue] the mini player rises
     * first, and the cover becomes its own. Otherwise it drops into the queue with a [message].
     */
    suspend fun fly(isNewQueue: Boolean, message: String, closeSheet: suspend () -> Unit) {
        val start = cover?.takeIf { it.isAttached }
        if (landing == null || start == null) {
            closeSheet()
            return
        }

        from = start.boundsOnScreen()
        staysInPlace = isNewQueue
        landing.isAwaitingCover = isNewQueue
        try {
            isShown = true
            // Its window takes a moment to open. The two covers look the same until it has
            withTimeoutOrNull(200.milliseconds) { snapshotFlow { isLoaded }.first { it } }
            repeat(2) { withFrameNanos { } }
            hasLeft = true

            coroutineScope {
                launch { closeSheet() }
                if (isNewQueue) {
                    withTimeoutOrNull(700.milliseconds) { while (landing.artOnScreen() == null) withFrameNanos { } }
                    delay(120.milliseconds)
                }
                progress.animateTo(1f, tween(FLIGHT_MILLIS, easing = FastOutSlowInEasing))
                landing.isAwaitingCover = false
                landing.land(message.takeUnless { isNewQueue })
                // Until the mini player has drawn its own cover underneath
                repeat(2) { withFrameNanos { } }
                isShown = false
            }
        } finally {
            landing.isAwaitingCover = false
        }
    }
}

@Composable
internal fun rememberQueueFlight(): QueueFlight {
    val landing = LocalQueueLanding.current
    return remember(landing) { QueueFlight(landing) }
}

/** The flying cover. Goes inside the sheet, so that its window opens above the sheet's. */
@Composable
internal fun FlyingCover(flight: QueueFlight, path: String?, coverSize: Dp, corner: Dp) {
    if (!flight.isShown) return

    Popup(popupPositionProvider = WholeWindow, properties = PopupProperties(focusable = false, clippingEnabled = false)) {
        var window by remember { mutableStateOf<LayoutCoordinates?>(null) }
        Box(
            Modifier
                .fillMaxSize()
                .onGloballyPositioned { window = it }
                .clearAndSetSemantics { }
        ) {
            CoverImage(
                path = path,
                onShown = { flight.isLoaded = true },
                modifier = Modifier
                    .graphicsLayer {
                        val origin = window?.takeIf { it.isAttached }?.positionOnScreen() ?: Offset.Zero
                        val place = (flight.place() ?: flight.from).translate(-origin)
                        val scale = place.width / flight.from.width
                        transformOrigin = TransformOrigin(0f, 0f)
                        translationX = place.left
                        translationY = place.top
                        scaleX = scale
                        scaleY = scale
                        alpha = flight.alpha
                        // Half of its size is a circle, like the mini player's cover
                        shape = RoundedCornerShape(between(corner.toPx(), coverSize.toPx() / 2, flight.rounding))
                        clip = true
                    }
                    .size(coverSize)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            )
        }
    }
}

private object WholeWindow : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize
    ): IntOffset = IntOffset.Zero
}

/** The cover's place on its way between two others. It lifts slightly before it falls, as if it was picked up. */
internal fun flightPlace(progress: Float, from: Rect, to: Rect): Rect {
    val lift = (to.top - from.top).coerceAtLeast(0f) * 1.6f * progress * (1f - progress) * (1f - progress)
    val left = between(from.left, to.left, progress)
    val top = between(from.top, to.top, progress) - lift
    return Rect(
        left = left,
        top = top,
        right = left + between(from.width, to.width, progress),
        bottom = top + between(from.height, to.height, progress)
    )
}

/** A cover joining the queue goes into the mini player's, just as it reaches it. */
internal fun landingFade(progress: Float): Float = ((1f - progress) / 0.12f).coerceIn(0f, 1f)
