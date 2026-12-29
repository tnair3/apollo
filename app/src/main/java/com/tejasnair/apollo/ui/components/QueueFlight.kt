package com.tejasnair.apollo.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.toSize
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.milliseconds

// Adding a song to the queue sends its cover from the song sheet down to the mini player, over the sheet
// as it slides away.

private const val FLIGHT_MILLIS = 480
private const val MESSAGE_MILLIS = 1800

/** Unlike boundsInRoot, this isn't cut off at the edges of anything around it. */
internal fun LayoutCoordinates.placeInRoot() = Rect(positionInRoot(), size.toSize())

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

    internal fun artPlace(): Rect? = art?.takeIf { it.isAttached }?.placeInRoot()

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

    /** Whether the cover has left the sheet. */
    var hasLeft by mutableStateOf(false)
        private set
    var from = Rect.Zero
        private set
    private var staysInPlace = false
    private val progress = Animatable(0f)

    /** Where the cover is now, or null to stay where it was in the sheet. */
    fun place(): Rect? = landing?.artPlace()?.let { flightPlace(progress.value, from, it) }

    val alpha: Float
        get() = when {
            landing?.artPlace() == null -> 1f - progress.value // Nowhere to go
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

        from = start.placeInRoot()
        staysInPlace = isNewQueue
        landing.isAwaitingCover = isNewQueue
        try {
            hasLeft = true
            coroutineScope {
                launch { closeSheet() }
                if (isNewQueue) {
                    withTimeoutOrNull(700.milliseconds) { while (landing.artPlace() == null) withFrameNanos { } }
                    delay(120.milliseconds)
                }
                progress.animateTo(1f, tween(FLIGHT_MILLIS, easing = FastOutSlowInEasing))
                landing.isAwaitingCover = false
                landing.land(message.takeUnless { isNewQueue })
                // Until the mini player has drawn its own cover underneath
                repeat(2) { withFrameNanos { } }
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
