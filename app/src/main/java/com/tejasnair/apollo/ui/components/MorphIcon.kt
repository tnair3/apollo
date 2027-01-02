package com.tejasnair.apollo.ui.components

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.tejasnair.apollo.R

/** The change from one icon to another. A change part of the way through carries on from what is showing. */
@Stable
private class IconMorph(icon: LineIcon) {
    private var from by mutableStateOf(icon)
    private var to by mutableStateOf(icon)
    private val progress = Animatable(1f)

    val shown: LineIcon get() = if (progress.value == 1f) to else blend(from, to, progress.value)

    suspend fun moveTo(icon: LineIcon) {
        if (icon === to) return
        from = shown
        to = icon
        progress.snapTo(0f)
        progress.animateTo(1f, spring(dampingRatio = 0.72f, stiffness = 420f))
    }
}

/** An icon that changes shape when it is given a different [icon], which needs to be made of the same lines. */
@Composable
internal fun MorphIcon(icon: LineIcon, contentDescription: String?, tint: Color, modifier: Modifier = Modifier) {
    val morph = remember { IconMorph(icon) }
    LaunchedEffect(morph, icon) { morph.moveTo(icon) }
    val path = remember { Path() }

    Spacer(modifier.describedAs(contentDescription).drawBehind { drawIcon(morph.shown, tint, path) })
}

/** Play and pause, which change into each other. A finished queue fades to the restart icon instead. */
@Composable
internal fun PlayPauseIcon(
    isPlaying: Boolean,
    contentDescription: String?,
    tint: Color,
    modifier: Modifier = Modifier,
    hasFinished: Boolean = false
) {
    Crossfade(
        targetState = hasFinished && !isPlaying,
        label = "restartIcon",
        modifier = modifier.describedAs(contentDescription)
    ) { showsRestart ->
        if (showsRestart) {
            Icon(painterResource(R.drawable.song_restart), null, Modifier.fillMaxSize(), tint)
        } else {
            MorphIcon(if (isPlaying) PauseIcon else PlayIcon, null, tint, Modifier.fillMaxSize())
        }
    }
}

internal fun Modifier.describedAs(description: String?): Modifier =
    if (description == null) this else semantics { contentDescription = description }

private fun DrawScope.drawIcon(icon: LineIcon, colour: Color, path: Path) {
    val scale = size.minDimension / 24f

    fun draw(lines: List<IconLine>, weight: Float) {
        path.rewind()
        lines.forEach { line ->
            path.moveTo(line.points[0] * scale, line.points[1] * scale)
            for (index in 2 until line.points.size step 2) {
                path.lineTo(line.points[index] * scale, line.points[index + 1] * scale)
            }
        }
        drawPath(
            path = path,
            color = colour,
            style = Stroke(icon.thickness * weight * scale, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }

    // Together, so a see-through colour isn't darker where lines cross
    draw(icon.lines.filter { it.weight == 1f }, weight = 1f)
    icon.lines.filter { it.weight > 0.02f && it.weight < 1f }.forEach { draw(listOf(it), it.weight) }
}
