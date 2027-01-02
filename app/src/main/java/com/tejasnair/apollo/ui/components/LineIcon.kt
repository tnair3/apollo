package com.tejasnair.apollo.ui.components

import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.tan

// Icons made of lines that can change into each other. Each point of one icon moves to the same point of the
// next, so icons that swap have to be made of the same lines with the same number of points.
// Everything is on a 24 by 24 grid, and matches the drawables with the same names.

/** One line, as x and y pairs. [weight] is how thick it is, and 0 hides it. */
internal class IconLine(val points: FloatArray, val weight: Float = 1f)

internal class LineIcon(val lines: List<IconLine>, val thickness: Float = 2f)

/** The icon part of the way from [from] to [to]. A bouncy [progress] can go a little past 1. */
internal fun blend(from: LineIcon, to: LineIcon, progress: Float): LineIcon = LineIcon(
    lines = from.lines.zip(to.lines) { old, new ->
        IconLine(
            points = FloatArray(new.points.size) { between(old.points[it], new.points[it], progress) },
            weight = between(old.weight, new.weight, progress).coerceIn(0f, 1f)
        )
    },
    thickness = between(from.thickness, to.thickness, progress)
)

/** A point on a line, which turns the line with a rounded corner if it has a [radius]. */
private class Corner(val x: Float, val y: Float, val radius: Float = 0f)

private const val CORNER_POINTS = 7

private fun line(vararg corners: Corner, weight: Float = 1f): IconLine {
    val points = corners.indices.flatMap { index ->
        val corner = corners[index]
        val before = corners.getOrNull(index - 1)
        val after = corners.getOrNull(index + 1)
        if (corner.radius == 0f || before == null || after == null) {
            List(CORNER_POINTS) { corner.x to corner.y }
        } else round(corner, before, after)
    }
    return IconLine(points.flatMap { listOf(it.first, it.second) }.toFloatArray(), weight)
}

/** Points along the circle that touches both sides of a corner. */
private fun round(corner: Corner, before: Corner, after: Corner): List<Pair<Float, Float>> {
    val lengthIn = hypot(before.x - corner.x, before.y - corner.y)
    val lengthOut = hypot(after.x - corner.x, after.y - corner.y)
    val inX = (before.x - corner.x) / lengthIn
    val inY = (before.y - corner.y) / lengthIn
    val outX = (after.x - corner.x) / lengthOut
    val outY = (after.y - corner.y) / lengthOut
    val half = acos((inX * outX + inY * outY).coerceIn(-1f, 1f)) / 2
    val reach = corner.radius / tan(half)
    val pull = sin(half)
    return List(CORNER_POINTS) {
        val t = it / (CORNER_POINTS - 1f)
        val a = (1 - t) * (1 - t)
        val b = 2 * t * (1 - t) * pull
        val c = t * t
        val total = a + b + c
        val x = (a * (corner.x + inX * reach) + b * corner.x + c * (corner.x + outX * reach)) / total
        val y = (a * (corner.y + inY * reach) + b * corner.y + c * (corner.y + outY * reach)) / total
        x to y
    }
}

private fun straight(x1: Float, y1: Float, x2: Float, y2: Float) = line(Corner(x1, y1), Corner(x2, y2))

private fun arrowHead(x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float) =
    line(Corner(x1, y1), Corner(x2, y2), Corner(x3, y3))

/** A line shrunk to nothing at one place, for another icon's line to grow out of. */
private fun dot(x: Float, y: Float, corners: Int, weight: Float = 1f) =
    line(*Array(corners) { Corner(x, y) }, weight = weight)

// Play and pause. The triangle is cut down the middle, and each half closes up into one of the bars

internal val PlayIcon = LineIcon(
    listOf(
        line(
            Corner(13f, 6.18f), Corner(13f, 6.18f), Corner(5f, 1.52f, 2f),
            Corner(5f, 22.48f, 2f), Corner(13f, 17.82f), Corner(13f, 17.82f)
        ),
        line(
            Corner(13f, 6.18f), Corner(13f, 6.18f), Corner(21f, 10.85f, 2f),
            Corner(21f, 13.15f, 2f), Corner(13f, 17.82f), Corner(13f, 17.82f)
        )
    )
)

internal val PauseIcon = LineIcon(
    listOf(
        line(
            Corner(10f, 12f), Corner(10f, 3f, 1f), Corner(5f, 3f, 1f),
            Corner(5f, 21f, 1f), Corner(10f, 21f, 1f), Corner(10f, 12f)
        ),
        line(
            Corner(14f, 12f), Corner(14f, 3f, 1f), Corner(19f, 3f, 1f),
            Corner(19f, 21f, 1f), Corner(14f, 21f, 1f), Corner(14f, 12f)
        )
    )
)

// Loop. The one arrow splits into two that face each other, which make room for the 1

private const val LOOP_THICKNESS = 1.9f

internal val LoopOffIcon = LineIcon(
    listOf(
        straight(4f, 12f, 19f, 12f),
        arrowHead(14f, 7f, 19f, 12f, 14f, 17f),
        straight(19f, 12f, 4f, 12f),
        dot(4f, 12f, corners = 3),
        dot(12f, 12f, corners = 3, weight = 0f)
    ),
    LOOP_THICKNESS
)

internal val LoopAllIcon = LineIcon(
    listOf(
        straight(4f, 8f, 19f, 8f),
        arrowHead(15.5f, 4.5f, 19f, 8f, 15.5f, 11.5f),
        straight(20f, 16f, 5f, 16f),
        arrowHead(8.5f, 12.5f, 5f, 16f, 8.5f, 19.5f),
        dot(12f, 12f, corners = 3, weight = 0f)
    ),
    LOOP_THICKNESS
)

internal val LoopOneIcon = LineIcon(
    listOf(
        straight(4f, 6f, 19f, 6f),
        arrowHead(16f, 3f, 19f, 6f, 16f, 9f),
        straight(20f, 18f, 5f, 18f),
        arrowHead(8f, 15f, 5f, 18f, 8f, 21f),
        arrowHead(11f, 10.8f, 12.6f, 9.7f, 12.6f, 14.6f)
    ),
    LOOP_THICKNESS
)

// Search and close. The handle stretches into one side of the cross, and the glass squashes flat into the other

private const val GLASS_POINTS = 48

/** Points around the search icon's circle, starting from the top right. [flatten] gives each one's place. */
private fun glass(flatten: (angle: Float) -> Pair<Float, Float>): IconLine =
    IconLine((0..GLASS_POINTS).flatMap { flatten(2 * PI.toFloat() * it / GLASS_POINTS).toList() }.toFloatArray())

internal val SearchIcon = LineIcon(
    listOf(
        straight(21f, 21f, 16.66f, 16.66f),
        glass { angle -> 11f + 8f * cos(angle - PI.toFloat() / 4) to 11f + 8f * sin(angle - PI.toFloat() / 4) }
    )
)

internal val CloseIcon = LineIcon(
    listOf(
        straight(18f, 18f, 6f, 6f),
        glass { angle -> 12f + 6f * cos(angle) to 12f - 6f * cos(angle) }
    )
)

// Sort direction. The arrow's head slides to the other end, and the bars move out of its way

internal val AscendingIcon = LineIcon(
    listOf(
        arrowHead(3f, 8f, 7f, 4f, 11f, 8f),
        straight(7f, 4f, 7f, 20f),
        straight(11f, 12f, 21f, 12f),
        straight(11f, 16f, 18f, 16f),
        straight(11f, 20f, 15f, 20f)
    )
)

internal val DescendingIcon = LineIcon(
    listOf(
        arrowHead(3f, 16f, 7f, 20f, 11f, 16f),
        straight(7f, 4f, 7f, 20f),
        straight(11f, 4f, 21f, 4f),
        straight(11f, 8f, 18f, 8f),
        straight(11f, 12f, 15f, 12f)
    )
)

// Skip and wind. Their arrows run along: each moves up to the next one's place as a new one comes in behind

/** [count] arrows, each [gap] after the last. The last one leaves behind the [bar], if there is one. */
internal class ArrowRun(val arrow: IconLine, val count: Int, val gap: Float, val thickness: Float, val bar: IconLine? = null)

internal val SkipRun = ArrowRun(
    arrow = line(
        Corner(3f, 12f), Corner(3f, 2.47f, 2f), Corner(18.89f, 12f, 2f), Corner(3f, 21.53f, 2f), Corner(3f, 12f)
    ),
    count = 1,
    gap = 19f,
    thickness = 2f,
    bar = straight(21f, 4f, 21f, 20f)
)

internal val WindRun = ArrowRun(
    arrow = line(Corner(4f, 12f), Corner(4f, 7f), Corner(11f, 12f), Corner(4f, 17f), Corner(4f, 12f)),
    count = 2,
    gap = 9f,
    thickness = 1.9f
)

/** How far along to draw an arrow, and how much of it to show. */
internal data class RunningArrow(val shift: Float, val alpha: Float)

/** The arrows after running [place] places. Every whole number looks the same, so they can stop at any of them. */
internal fun runningArrows(run: ArrowRun, place: Float): List<RunningArrow> {
    val along = place - floor(place)
    return (-1 until run.count).map { index ->
        val alpha = when (index) {
            -1 -> along
            run.count - 1 -> 1f - along
            else -> 1f
        }
        RunningArrow(shift = (index + along) * run.gap, alpha = alpha)
    }
}
