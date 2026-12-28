package com.tejasnair.apollo.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.tejasnair.apollo.R
import com.tejasnair.apollo.ui.theme.FavouritePink
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin

private const val FILL_MILLIS = 380
private const val DRAIN_MILLIS = 160
private const val SPECKS_MILLIS = 700

/** How far down the heart's picture its top and bottom are, with a little to spare. */
internal const val HEART_TOP = 0.08f
internal const val HEART_BOTTOM = 0.95f

private const val WAVE_POINTS = 24

/** How far down the surface of the liquid is, [across] the heart from 0 to 1. It is still when empty or full. */
internal fun liquidSurface(fill: Float, across: Float): Float {
    val level = HEART_BOTTOM + (HEART_TOP - HEART_BOTTOM) * fill
    val swell = 0.09f * sin(PI.toFloat() * fill.coerceIn(0f, 1f))
    return level + swell * sin(2f * PI.toFloat() * (1.1f * across + 1.6f * fill))
}

/** One drop thrown out of the heart. Speeds are in dp over the whole fall, from the heart's centre. */
internal data class Speck(val speedX: Float, val speedY: Float, val radius: Float, val isLight: Boolean)

private const val GRAVITY = 105f

private val specks = listOf(
    Speck(-34f, -44f, 2.4f, false),
    Speck(-21f, -62f, 1.7f, true),
    Speck(-9f, -38f, 2.0f, false),
    Speck(4f, -66f, 1.5f, true),
    Speck(13f, -46f, 2.5f, false),
    Speck(24f, -58f, 1.8f, false),
    Speck(37f, -40f, 1.6f, true)
)

/** Where a speck is, in dp from the heart's centre, at [time] from 0 to 1. It jumps up a little, then falls. */
internal fun speckPlace(speck: Speck, time: Float): Offset =
    Offset(speck.speedX * time, speck.speedY * time + GRAVITY * time * time)

/** The heart's animations. They only play after a tap, not when a page opens or the song changes. */
@Stable
private class HeartMotion(isFavourite: Boolean) {
    val fill = Animatable(if (isFavourite) 1f else 0f)
    val squeeze = Animatable(0f)
    val fall = Animatable(0f)
    var wasTapped = false

    suspend fun follow(isFavourite: Boolean) = coroutineScope {
        val animates = wasTapped
        wasTapped = false
        // Whatever was still falling belongs to the last tap
        fall.snapTo(0f)
        if (!animates) {
            fill.snapTo(if (isFavourite) 1f else 0f)
            squeeze.snapTo(0f)
        } else if (isFavourite) {
            launch { squeeze.animateTo(1f, tween(FILL_MILLIS)) }
            fill.animateTo(1f, tween(FILL_MILLIS, easing = LinearEasing))
            launch { squeeze.animateTo(0f, spring(dampingRatio = 0.35f, stiffness = 500f)) }
            fall.animateTo(1f, tween(SPECKS_MILLIS, easing = LinearEasing))
        } else {
            launch { squeeze.animateTo(0f) }
            fill.animateTo(0f, tween(DRAIN_MILLIS))
        }
    }
}

/**
 * A heart that fills up like liquid when tapped, then throws out a few specks. They fall outside of the
 * button, so whatever is around it needs a `zIndex` for them to fall in front of what comes next.
 */
@Composable
internal fun FavouriteButton(
    isFavourite: Boolean,
    onToggle: () -> Unit,
    corner: Dp,
    iconSize: Dp,
    modifier: Modifier = Modifier
) {
    val motion = remember { HeartMotion(isFavourite) }
    LaunchedEffect(motion, isFavourite) { motion.follow(isFavourite) }

    val outline = painterResource(R.drawable.song_favourite)
    val filled = painterResource(R.drawable.song_favourite_true)
    val outlineColour = MaterialTheme.colorScheme.onSurface
    val liquid = remember { Path() }

    Box(
        modifier = modifier.drawWithContent {
            drawContent()
            drawSpecks(motion.fall.value)
        }
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(corner))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .clickable(role = Role.Button) {
                    motion.wasTapped = true
                    onToggle()
                }
                .semantics { contentDescription = if (isFavourite) "Remove from favourites" else "Add to favourites" }
        ) {
            Spacer(
                modifier = Modifier
                    .size(iconSize)
                    .graphicsLayer {
                        val scale = 1f - 0.14f * motion.squeeze.value
                        scaleX = scale
                        scaleY = scale
                    }
                    .drawBehind {
                        val fill = motion.fill.value
                        if (fill < 1f) with(outline) { draw(size, colorFilter = ColorFilter.tint(outlineColour)) }
                        if (fill <= 0f) return@drawBehind
                        liquid.fillTo(fill, this)
                        clipPath(liquid) {
                            with(filled) { draw(size, colorFilter = ColorFilter.tint(FavouritePink)) }
                        }
                    }
            )
        }
    }
}

/** Makes this the part of the heart's picture that is under the liquid's surface. */
private fun Path.fillTo(fill: Float, scope: DrawScope) {
    val (width, height) = scope.size
    rewind()
    moveTo(0f, height)
    for (point in 0..WAVE_POINTS) {
        val across = point / WAVE_POINTS.toFloat()
        lineTo(width * across, height * liquidSurface(fill, across))
    }
    lineTo(width, height)
    close()
}

private fun DrawScope.drawSpecks(time: Float) {
    if (time <= 0f || time >= 1f) return
    val light = lerp(FavouritePink, Color.White, 0.45f)
    val alpha = ((1f - time) / 0.45f).coerceAtMost(1f)
    specks.forEach { speck ->
        val place = speckPlace(speck, time)
        drawCircle(
            color = if (speck.isLight) light else FavouritePink,
            radius = speck.radius.dp.toPx() * (1f - 0.3f * time),
            center = center + Offset(place.x.dp.toPx(), place.y.dp.toPx()),
            alpha = alpha
        )
    }
}
