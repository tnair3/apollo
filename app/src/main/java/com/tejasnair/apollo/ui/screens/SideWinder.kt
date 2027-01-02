package com.tejasnair.apollo.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.tejasnair.apollo.ui.components.RunningIcon
import com.tejasnair.apollo.ui.components.WindRun
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Shorter than this is a tap, which does nothing. */
private const val HOLD_MILLIS = 120L

/** How long each arrow takes to reach the next one's place. */
private const val ARROW_MILLIS = 320

/** How far one step goes for screen readers, which can't hold a button. */
internal const val WIND_STEP_MS = 10_000L

/** Stops short of the end, so the side still finishes by itself. */
private const val END_GAP_MS = 1_000L

/** How many seconds go by each second, building up the longer the button is held. */
internal fun windSpeed(heldMs: Float): Float = (10f + heldMs / 100f).coerceAtMost(40f)

/** The time after winding by [deltaMs], kept within the side. */
internal fun windTime(timeMs: Float, deltaMs: Float, lengthMs: Long): Float =
    (timeMs + deltaMs).coerceIn(0f, (lengthMs - END_GAP_MS).coerceAtLeast(0L).toFloat())

/** The track at a time into a side, and the time into that track. */
internal fun trackAt(lengths: List<Long>, timeMs: Long): Pair<Int, Long> {
    var left = timeMs.coerceAtLeast(0L)
    lengths.forEachIndexed { index, length ->
        if (left < length || index == lengths.lastIndex) return index to left.coerceAtMost(length)
        left -= length
    }
    return 0 to 0L
}

/**
 * Winds a side while a button is held. The music pauses and only the time moves, then it carries on
 * from there on release. That is one jump, where jumping all the way along would stutter.
 */
internal class SideWinder {
    /** 1 forwards, -1 back, or 0 when nothing is held. */
    var direction by mutableIntStateOf(0)
        private set
    var timeMs by mutableLongStateOf(0L)
        private set
    val isWinding: Boolean get() = direction != 0

    /** Whether the side plays again once it is let go. */
    var playsAfter by mutableStateOf(false)

    /** Runs until it is cancelled, which is when the button is let go or the page closes. */
    suspend fun wind(direction: Int, fromMs: Long, lengthMs: Long, onRelease: (timeMs: Long) -> Unit) {
        if (isWinding) return
        this.direction = direction
        timeMs = fromMs
        var time = fromMs.toFloat()
        try {
            val start = withFrameNanos { it }
            var last = start
            while (true) {
                withFrameNanos { now ->
                    val step = (now - last) / 1_000_000f
                    val held = (now - start) / 1_000_000f
                    last = now
                    time = windTime(time, direction * step * windSpeed(held), lengthMs)
                    timeMs = time.toLong()
                }
            }
        } finally {
            onRelease(timeMs)
            this.direction = 0
        }
    }
}

/** Winds for as long as it is held. [onWind] is cancelled on release. */
@Composable
internal fun WindButton(
    isForward: Boolean,
    enabled: Boolean,
    onWind: suspend () -> Unit,
    onStep: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colours = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val wind by rememberUpdatedState(onWind)

    // The arrows run while the side is being wound, then finish the place they are on
    var isRunning by remember { mutableStateOf(false) }
    val place = remember { Animatable(0f) }
    LaunchedEffect(isRunning) {
        do {
            // Between two places when it stops, and on one when it starts
            val next = if (isRunning) floor(place.value) + 1f else ceil(place.value)
            place.animateTo(next, tween(ARROW_MILLIS, easing = LinearEasing))
        } while (isRunning)
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(48.dp)
            .graphicsLayer { alpha = if (enabled) 1f else 0.35f }
            .background(colours.surface.copy(alpha = 0.8f), CircleShape)
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    awaitFirstDown().consume()
                    val job = scope.launch {
                        delay(HOLD_MILLIS.milliseconds)
                        isRunning = true
                        try {
                            wind()
                        } finally {
                            isRunning = false
                        }
                    }
                    try {
                        // Keeps hold of the finger, so moving it a little doesn't drag the player down
                        do {
                            val event = awaitPointerEvent()
                            event.changes.forEach { it.consume() }
                        } while (event.changes.any { it.pressed })
                    } finally {
                        job.cancel()
                    }
                }
            }
            .semantics {
                role = Role.Button
                contentDescription = if (isForward) "Fast forward" else "Rewind"
                onClick(label = if (isForward) "Skip 10 seconds" else "Go back 10 seconds") {
                    if (enabled) onStep()
                    enabled
                }
            }
    ) {
        RunningIcon(
            run = WindRun,
            place = { place.value },
            isBackwards = !isForward,
            contentDescription = null,
            tint = colours.onBackground,
            modifier = Modifier.size(22.dp)
        )
    }
}
