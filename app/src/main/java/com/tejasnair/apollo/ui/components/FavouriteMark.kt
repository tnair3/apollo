package com.tejasnair.apollo.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import com.tejasnair.apollo.R
import com.tejasnair.apollo.ui.theme.FavouritePink
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

private const val SWISH_MILLIS = 520
private const val UNRAVEL_MILLIS = 260

// The ribbon's way in and then round the heart, on the same 24 by 24 grid as the heart's drawable

private const val LOBE_RADIUS = 5.5f

/** Where the ribbon joins the heart, in the dip at the top. */
private val Dip = Offset(11.59f, 5.82f)

private fun curve(a: Offset, b: Offset, c: Offset, d: Offset, points: Int = 24): List<Offset> = List(points + 1) {
    val t = it / points.toFloat()
    val u = 1 - t
    fun at(a: Float, b: Float, c: Float, d: Float) = u * u * u * a + 3 * u * u * t * b + 3 * u * t * t * c + t * t * t * d
    Offset(at(a.x, b.x, c.x, d.x), at(a.y, b.y, c.y, d.y))
}

private fun arc(x: Float, y: Float, radius: Float, from: Float, to: Float, points: Int = 24): List<Offset> =
    List(points + 1) {
        val angle = (from + (to - from) * it / points) * PI.toFloat() / 180
        Offset(x + radius * cos(angle), y + radius * sin(angle))
    }

/** Sweeps in from the right, dips under where the heart will be and comes up into its [Dip]. */
private val wayIn = curve(Offset(42f, 3f), Offset(31f, 23f), Offset(17f, 11.9f), Dip)

/** Over the left side, round the point and back over the right. */
private val heart = arc(7.5f, 9.5f, LOBE_RADIUS, from = -41.9f, to = -180f) +
    curve(Offset(2f, 9.5f), Offset(2f, 11.8f), Offset(3.5f, 13.5f), Offset(5f, 15f)) +
    curve(Offset(10.51f, 20.33f), Offset(11.4f, 21.1f), Offset(12.6f, 21.1f), Offset(13.51f, 20.31f)) +
    curve(Offset(19f, 15f), Offset(20.5f, 13.5f), Offset(22f, 11.79f), Offset(22f, 9.5f)) +
    arc(16.5f, 9.5f, LOBE_RADIUS, from = 0f, to = -138.1f) +
    Dip

/** A line of points that can be asked for the place any distance along it. */
private class Track(private val points: List<Offset>) {
    private val distances = points.zipWithNext()
        .runningFold(0f) { total, (from, to) -> total + hypot(to.x - from.x, to.y - from.y) }
    val length: Float = distances.last()

    fun at(distance: Float): Offset {
        val next = distances.indexOfFirst { it >= distance }.let { if (it < 0) distances.lastIndex else it.coerceAtLeast(1) }
        val step = distances[next] - distances[next - 1]
        val part = if (step > 0f) (distance - distances[next - 1]) / step else 0f
        val from = points[next - 1]
        val to = points[next]
        return Offset(between(from.x, to.x, part), between(from.y, to.y, part))
    }
}

private val track = Track(wayIn + heart)
private val wayInLength = Track(wayIn).length

private const val RIBBON_POINTS = 48

/** How far through the part between [from] and [to] the animation is, starting and ending gently. */
internal fun easedPart(progress: Float, from: Float, to: Float): Float =
    ((progress - from) / (to - from)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }

/** The ribbon [progress] of the way in, from its tail to its front, and how many of its points are on the heart. */
internal class Ribbon(val points: List<Offset>, val onHeart: Int)

/** Its front gets round first, then its tail is drawn in after it. At the end it goes round the heart once. */
internal fun ribbon(progress: Float): Ribbon {
    val front = track.length * easedPart(progress, from = 0f, to = 0.72f)
    val tail = wayInLength * easedPart(progress, from = 0.2f, to = 0.9f)
    val distances = List(RIBBON_POINTS + 1) { between(tail, front, it / RIBBON_POINTS.toFloat()) }
    return Ribbon(distances.map(track::at), onHeart = distances.count { it >= wayInLength - 0.01f })
}

/** How thick the ribbon is [along] it, from its tail at 0 to its front at 1. It evens out as it settles. */
internal fun ribbonWidth(along: Float, progress: Float): Float {
    val flying = 0.5f + 2.1f * sin(PI.toFloat() * along.coerceIn(0f, 1f))
    return between(flying, 2f, easedPart(progress, from = 0.5f, to = 0.85f))
}

/** The space beside the title opens in the first half, so the ribbon, or the playing bars, have somewhere to go. */
internal fun opening(progress: Float): Float = easedPart(progress, from = 0f, to = 0.5f)

/** How solid the heart's middle is. It fills in once the ribbon is most of the way round. */
internal fun heartFill(progress: Float): Float = easedPart(progress, from = 0.5f, to = 0.95f)

/**
 * The heart on a favourite's row. When a song becomes a favourite while its row is on screen, a ribbon
 * sweeps in and wraps round into the heart. It unravels again when the song stops being one. [gap] is
 * the space after it, which goes when the heart does.
 */
@Composable
internal fun FavouriteMark(isFavourite: Boolean, size: Dp, gap: Dp) {
    val swish = remember { Animatable(if (isFavourite) 1f else 0f) }
    LaunchedEffect(isFavourite) {
        if (isFavourite) swish.animateTo(1f, tween(SWISH_MILLIS, easing = LinearEasing))
        else swish.animateTo(0f, tween(UNRAVEL_MILLIS, easing = FastOutSlowInEasing))
    }
    val isShown by remember { derivedStateOf { swish.value > 0f } }
    if (!isShown) return

    val painter = painterResource(R.drawable.song_favourite_true)
    val fill = remember { Path() }

    Spacer(
        Modifier
            .layout { measurable, _ ->
                val heart = measurable.measure(Constraints.fixed(size.roundToPx(), size.roundToPx()))
                layout(((size + gap).toPx() * opening(swish.value)).roundToInt(), heart.height) { heart.place(0, 0) }
            }
            .semantics { if (isFavourite) contentDescription = "Favourite" }
            .drawBehind {
                val progress = swish.value
                if (progress >= 1f) {
                    with(painter) { draw(this@drawBehind.size, colorFilter = ColorFilter.tint(FavouritePink)) }
                } else drawRibbon(progress, fill)
            }
    )
}

private fun DrawScope.drawRibbon(progress: Float, fill: Path) {
    val scale = size.minDimension / 24f
    val ribbon = ribbon(progress)
    val points = ribbon.points.map { Offset(it.x * scale, it.y * scale) }

    val middle = heartFill(progress)
    if (ribbon.onHeart > 2 && middle > 0f) {
        fill.rewind()
        points.takeLast(ribbon.onHeart).forEachIndexed { index, point ->
            if (index == 0) fill.moveTo(point.x, point.y) else fill.lineTo(point.x, point.y)
        }
        fill.close()
        drawPath(fill, FavouritePink, alpha = middle)
    }
    points.zipWithNext().forEachIndexed { index, (from, to) ->
        drawLine(
            color = FavouritePink,
            start = from,
            end = to,
            strokeWidth = ribbonWidth(index / RIBBON_POINTS.toFloat(), progress) * scale,
            cap = StrokeCap.Round
        )
    }
}
