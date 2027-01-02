package com.tejasnair.apollo

import com.tejasnair.apollo.ui.components.barGrowth
import com.tejasnair.apollo.ui.components.opening
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayingMarkTest {

    private val steps = (0..100).map { it / 100f }

    @Test
    fun theBars_startFlatAndEndFullyGrown() {
        repeat(3) { index ->
            assertEquals(0f, barGrowth(0f, index), 0.001f)
            assertEquals(1f, barGrowth(1f, index), 0.001f)
        }
    }

    @Test
    fun theBars_comeUpOneAfterAnother() {
        steps.forEach { assertTrue(barGrowth(it, 0) >= barGrowth(it, 1) && barGrowth(it, 1) >= barGrowth(it, 2)) }
    }

    @Test
    fun theBars_waitForTheirSpace() {
        // Each is 4 wide with 4 between them, and there is at least 12 after the last
        repeat(3) { index ->
            steps.filter { barGrowth(it, index) > 0f }.forEach { assertTrue(opening(it) * 32f >= index * 8f + 4f) }
        }
    }
}
