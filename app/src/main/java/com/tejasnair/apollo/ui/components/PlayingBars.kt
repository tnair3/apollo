package com.tejasnair.apollo.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

private const val BAR_COUNT = 3
private const val REST_HEIGHT = 0.3f

private val BarsSize = 20.dp

/** How long a row takes to become the current song's, or to stop being it. */
private const val CURRENT_MILLIS = 480

/** How much a row is highlighted, from 0 for any other song to 1 for the current one. */
@Composable
internal fun currentHighlight(isCurrent: Boolean): Float {
    val highlight by animateFloatAsState(
        targetValue = if (isCurrent) 1f else 0f,
        animationSpec = tween(CURRENT_MILLIS),
        label = "currentSong"
    )
    return highlight
}

/** How tall the bar at [index] has grown. They come up one after another, once there is space for them. */
internal fun barGrowth(progress: Float, index: Int): Float {
    val start = 0.2f + index * 0.1f
    return easedPart(progress, from = start, to = start + 0.6f)
}

/**
 * The bars on the current song's row. Their space opens as they grow up from the bottom, and closes after
 * they sink back down. [gap] is the space after them, which comes and goes with them.
 */
@Composable
internal fun PlayingMark(isCurrent: Boolean, isPlaying: Boolean, colour: Color, gap: Dp) {
    val progress = remember { Animatable(if (isCurrent) 1f else 0f) }
    LaunchedEffect(isCurrent) {
        progress.animateTo(if (isCurrent) 1f else 0f, tween(CURRENT_MILLIS, easing = LinearEasing))
    }
    val isShown by remember { derivedStateOf { progress.value > 0f } }
    if (!isShown) return

    PlayingBars(
        isPlaying = isPlaying,
        colour = colour,
        growth = { index -> barGrowth(progress.value, index) },
        modifier = Modifier
            .layout { measurable, _ ->
                val bars = measurable.measure(Constraints.fixed(BarsSize.roundToPx(), BarsSize.roundToPx()))
                layout(((BarsSize + gap).toPx() * opening(progress.value)).roundToInt(), bars.height) { bars.place(0, 0) }
            }
            .then(if (isCurrent) Modifier else Modifier.clearAndSetSemantics { })
    )
}

/**
 * Three bars that bounce while the song plays, and settle down to rest when it is paused. [growth] is how
 * much of each bar's height it has, from the bottom up.
 */
@Composable
fun PlayingBars(
    isPlaying: Boolean,
    colour: Color,
    modifier: Modifier = Modifier,
    growth: (index: Int) -> Float = { 1f }
) {
    // How much the bars move: 1 while playing, easing to 0 when paused
    val movement = animateFloatAsState(
        targetValue = if (isPlaying) 1f else 0f,
        animationSpec = tween(durationMillis = 450),
        label = "barMovement"
    )
    val isMoving by remember { derivedStateOf { movement.value > 0f } }
    // Nothing is animated once the bars are at rest
    val heights = if (isMoving) bouncingHeights() else null

    Canvas(
        modifier = modifier
            .size(BarsSize)
            .semantics { contentDescription = if (isPlaying) "Playing" else "Paused" }
    ) {
        val barWidth = size.width / 5
        repeat(BAR_COUNT) { index ->
            val bounce = heights?.get(index)?.value ?: REST_HEIGHT
            val barHeight = size.height * (REST_HEIGHT + (bounce - REST_HEIGHT) * movement.value)
            val grown = growth(index)
            if (grown <= 0f) return@repeat
            // They all come up from the same floor, and only reach their own place as they finish growing
            val bottom = between(size.height, (size.height + barHeight) / 2, grown)
            drawRoundRect(
                color = colour,
                topLeft = Offset(barWidth * index * 2, bottom - barHeight * grown),
                size = Size(barWidth, barHeight * grown),
                cornerRadius = CornerRadius(barWidth / 2, barWidth / 2)
            )
        }
    }
}

/** The height of each bar as it bounces, as a fraction of the full height. */
@Composable
private fun bouncingHeights(): List<State<Float>> {
    val transition = rememberInfiniteTransition(label = "playingBars")
    return List(BAR_COUNT) { index ->
        transition.animateFloat(
            initialValue = REST_HEIGHT,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 420 + index * 130, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "bar$index"
        )
    }
}
