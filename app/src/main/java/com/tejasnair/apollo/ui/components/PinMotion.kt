package com.tejasnair.apollo.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

private const val PUSH_MILLIS = 120
private const val PULL_MILLIS = 80

/**
 * A pin's animation: it is pushed in, fills as it hits the bottom, then springs back up. Unpinning gives it
 * a small tug instead. It only plays after [onTap], so a page that opens with something pinned stays still.
 */
@Stable
internal class PinMotion(isPinned: Boolean) {

    /** Whether to show the pin as pinned, which waits for it to be pushed in. */
    var isFilled by mutableStateOf(isPinned)
        private set

    /** 1 when pushed all the way in, and below 0 when pulled up. */
    private val push = Animatable(0f)
    private var wasTapped = false

    /** Call before pinning or unpinning. */
    fun onTap() {
        wasTapped = true
    }

    suspend fun follow(isPinned: Boolean) {
        val animates = wasTapped
        wasTapped = false
        if (!animates) {
            isFilled = isPinned
            push.snapTo(0f)
        } else if (isPinned) {
            push.animateTo(1f, tween(PUSH_MILLIS, easing = FastOutLinearInEasing))
            isFilled = true
            push.animateTo(0f, spring(dampingRatio = 0.35f, stiffness = 600f))
        } else {
            isFilled = false
            push.animateTo(-0.4f, tween(PULL_MILLIS))
            push.animateTo(0f, spring(dampingRatio = 0.6f, stiffness = 900f))
        }
    }

    /** Moves the pin's icon. */
    val icon: Modifier = Modifier.graphicsLayer {
        translationY = push.value * 5.dp.toPx()
        // Squashes a little against the bottom
        scaleY = 1f - 0.12f * push.value.coerceAtLeast(0f)
    }
}

@Composable
internal fun rememberPinMotion(isPinned: Boolean): PinMotion {
    val motion = remember { PinMotion(isPinned) }
    LaunchedEffect(motion, isPinned) { motion.follow(isPinned) }
    return motion
}
