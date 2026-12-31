package com.tejasnair.apollo.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

/** How many seconds each tap skips. */
internal const val SKIP_SECONDS = 10

/** The longest gap between the two taps that start skipping. */
private const val DOUBLE_TAP_MILLIS = 400L

/** How long the label stays after a tap. Until then, each further tap skips again. */
private const val STAYS_MILLIS = 800L

private const val RIPPLE_MILLIS = 650

/** Counts taps on the cover. Two on the same side start skipping, and each one after that skips again. */
internal class SkipTaps {
    private var wasForward = false
    private var lastTap: Long? = null

    /** How many skips there have been in a row. */
    var count = 0
        private set

    fun forget() {
        lastTap = null
        count = 0
    }

    /** Whether a tap at [time], in milliseconds, skips. */
    fun tap(isForward: Boolean, time: Long): Boolean {
        val gap = lastTap?.let { time - it }
        val follows = gap != null && wasForward == isForward && gap <= if (count > 0) STAYS_MILLIS else DOUBLE_TAP_MILLIS
        count = if (follows) count + 1 else 0
        wasForward = isForward
        lastTap = time
        return follows
    }
}

private class Ripple(val centre: Offset, val isForward: Boolean) {
    val progress = Animatable(0f)
}

/** What shows over the cover while it is tapped to skip along the song. */
@Stable
internal class SkipMotion(private val scope: CoroutineScope) {
    private val taps = SkipTaps()
    private val shown = Animatable(0f)
    private val ripples = mutableStateListOf<Ripple>()
    private var showing: Job? = null

    val arrows = StepMotion(scope)
    val visibility: Float get() = shown.value

    var isForward by mutableStateOf(true)
        private set

    /** How far the taps have skipped so far. */
    var seconds by mutableIntStateOf(0)
        private set

    /** Takes a tap at [place]. If it skips, [skip] does so and returns whether there was anywhere to go. */
    fun tap(place: Offset, isForward: Boolean, time: Long, skip: () -> Boolean) {
        if (!taps.tap(isForward, time)) return
        val changesSide = this.isForward != isForward
        this.isForward = isForward
        if (taps.count == 1) seconds = 0
        if (skip()) seconds += SKIP_SECONDS

        arrows.step()
        scope.launch {
            val ripple = Ripple(place, isForward)
            ripples += ripple
            ripple.progress.animateTo(1f, tween(RIPPLE_MILLIS, easing = LinearOutSlowInEasing))
            ripples -= ripple
        }
        showing?.cancel()
        showing = scope.launch {
            if (changesSide) shown.snapTo(0f)
            shown.animateTo(1f, tween(120))
            delay(STAYS_MILLIS.milliseconds)
            shown.animateTo(0f, tween(260))
        }
    }

    /** Clears the cover quickly, for when it is about to move. */
    fun end() {
        taps.forget()
        showing?.cancel()
        showing = scope.launch { shown.animateTo(0f, tween(100)) }
    }

    /** Draws the shade and ripples, each inside of its own half, whose inner edge is curved. */
    fun drawOn(scope: DrawScope, half: Path) = with(scope) {
        fun inHalf(isForward: Boolean, draw: DrawScope.() -> Unit) {
            half.rewind()
            half.addOval(
                Rect(
                    offset = Offset(if (isForward) size.width / 2 else -size.width / 2, -size.height / 4),
                    size = Size(size.width, size.height * 1.5f)
                )
            )
            clipPath(half) { draw() }
        }

        if (visibility > 0f) inHalf(isForward) { drawRect(Color.Black.copy(alpha = 0.48f * visibility)) }
        ripples.forEach { ripple ->
            val spread = ripple.progress.value
            inHalf(ripple.isForward) {
                drawCircle(Color.White.copy(alpha = 0.24f * (1f - spread)), radius = size.width * 0.85f * spread, center = ripple.centre)
            }
        }
    }
}

@Composable
internal fun rememberSkipMotion(): SkipMotion {
    val scope = rememberCoroutineScope()
    return remember { SkipMotion(scope) }
}

/** A ripple on the half of the cover that was tapped, with arrows that run on with each tap and the seconds so far. */
@Composable
internal fun SkipIndicator(motion: SkipMotion) {
    val half = remember { Path() }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clearAndSetSemantics { }
    ) {
        Canvas(Modifier.fillMaxSize()) { motion.drawOn(this, half) }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
            modifier = Modifier
                .align(if (motion.isForward) Alignment.CenterEnd else Alignment.CenterStart)
                .fillMaxHeight()
                .fillMaxWidth(0.44f)
                .graphicsLayer { alpha = motion.visibility }
        ) {
            RunningIcon(
                run = WindRun,
                place = { motion.arrows.value },
                isBackwards = !motion.isForward,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(40.dp)
            )
            Text(
                // Empty when there was nowhere to skip to
                text = if (motion.seconds == 0) "" else "${if (motion.isForward) "+" else "-"}${motion.seconds}s",
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                maxLines = 1
            )
        }
    }
}
