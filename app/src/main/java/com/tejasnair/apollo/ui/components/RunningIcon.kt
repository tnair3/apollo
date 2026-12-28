package com.tejasnair.apollo.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.sin

/** Moves on by one with every tap. Tapping again part way carries on from there, so nothing jumps back. */
@Stable
internal class StepMotion(private val scope: CoroutineScope) {
    private val place = Animatable(0f)
    private var target = 0f

    val value: Float get() = place.value

    fun step() {
        target += 1f
        val next = target
        scope.launch {
            place.animateTo(next, spring(dampingRatio = 1f, stiffness = 240f, visibilityThreshold = 0.0005f))
        }
    }
}

@Composable
internal fun rememberStepMotion(): StepMotion {
    val scope = rememberCoroutineScope()
    return remember { StepMotion(scope) }
}

/** An icon of arrows that run along to [place]. [isBackwards] turns it round to point and run left. */
@Composable
internal fun RunningIcon(
    run: ArrowRun,
    place: () -> Float,
    isBackwards: Boolean,
    contentDescription: String?,
    tint: Color,
    modifier: Modifier = Modifier
) {
    val path = remember { Path() }
    Spacer(
        modifier
            .describedAs(contentDescription)
            .graphicsLayer { scaleX = if (isBackwards) -1f else 1f }
            .drawBehind { drawRun(run, place(), tint, path) }
    )
}

private fun DrawScope.drawRun(run: ArrowRun, place: Float, colour: Color, path: Path) {
    val scale = size.minDimension / 24f
    val style = Stroke(run.thickness * scale, cap = StrokeCap.Round, join = StrokeJoin.Round)

    fun draw(line: IconLine, shift: Float, alpha: Float) {
        path.rewind()
        path.moveTo((line.points[0] + shift) * scale, line.points[1] * scale)
        for (index in 2 until line.points.size step 2) {
            path.lineTo((line.points[index] + shift) * scale, line.points[index + 1] * scale)
        }
        drawPath(path, colour.copy(alpha = colour.alpha * alpha), style = style)
    }

    fun drawArrows() = runningArrows(run, place).forEach { if (it.alpha > 0f) draw(run.arrow, it.shift, it.alpha) }

    if (run.bar == null) return drawArrows()
    // The arrow gives the bar a small push as it goes behind it
    val push = 1.6f * sin(PI.toFloat() * (place - floor(place)))
    draw(run.bar, push, alpha = 1f)
    clipRect(left = -size.width, right = (run.bar.points[0] + push) * scale) { drawArrows() }
}
