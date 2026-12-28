package com.tejasnair.apollo

import com.tejasnair.apollo.ui.components.AscendingIcon
import com.tejasnair.apollo.ui.components.CloseIcon
import com.tejasnair.apollo.ui.components.DescendingIcon
import com.tejasnair.apollo.ui.components.LineIcon
import com.tejasnair.apollo.ui.components.LoopAllIcon
import com.tejasnair.apollo.ui.components.LoopOffIcon
import com.tejasnair.apollo.ui.components.LoopOneIcon
import com.tejasnair.apollo.ui.components.PauseIcon
import com.tejasnair.apollo.ui.components.PlayIcon
import com.tejasnair.apollo.ui.components.RunningArrow
import com.tejasnair.apollo.ui.components.SearchIcon
import com.tejasnair.apollo.ui.components.SkipRun
import com.tejasnair.apollo.ui.components.WindRun
import com.tejasnair.apollo.ui.components.blend
import com.tejasnair.apollo.ui.components.runningArrows
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LineIconTest {

    private fun assertSame(expected: LineIcon, shown: LineIcon) =
        expected.lines.zip(shown.lines).forEach { (a, b) -> assertArrayEquals(a.points, b.points, 0.01f) }

    @Test
    fun iconsThatSwap_areMadeOfTheSameLines() {
        listOf(
            PlayIcon to PauseIcon, LoopOffIcon to LoopAllIcon, LoopAllIcon to LoopOneIcon,
            LoopOneIcon to LoopOffIcon, SearchIcon to CloseIcon, AscendingIcon to DescendingIcon
        ).forEach { (from, to) ->
            assertEquals(from.lines.map { it.points.size }, to.lines.map { it.points.size })
            assertSame(from, blend(from, to, 0f))
            assertSame(to, blend(from, to, 1f))
        }
    }

    @Test
    fun everyIcon_staysOnItsGrid() {
        listOf(
            PlayIcon, PauseIcon, LoopOffIcon, LoopAllIcon, LoopOneIcon, SearchIcon, CloseIcon,
            AscendingIcon, DescendingIcon
        ).forEach { icon ->
            icon.lines.forEach { line -> assertTrue(line.points.all { it in 0f..24f }) }
        }
    }

    @Test
    fun runningArrows_lookTheSameAtEveryPlace() {
        listOf(SkipRun, WindRun).forEach { run ->
            fun shown(place: Float) = runningArrows(run, place).filter { it.alpha > 0f }
            assertEquals(List(run.count) { RunningArrow(it * run.gap, 1f) }, shown(0f))
            assertEquals(shown(0f), shown(3f))
        }
    }

    @Test
    fun runningArrows_fadeInBehindAsTheLastOneLeaves() {
        val arrows = runningArrows(WindRun, 0.25f)
        assertEquals(listOf(0.25f, 1f, 0.75f), arrows.map { it.alpha })
        assertEquals(listOf(-6.75f, 2.25f, 11.25f), arrows.map { it.shift })
    }
}
