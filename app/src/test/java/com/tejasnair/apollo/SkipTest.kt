package com.tejasnair.apollo

import com.tejasnair.apollo.ui.components.SkipTaps
import com.tejasnair.apollo.ui.components.glides
import com.tejasnair.apollo.ui.viewmodel.skipTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SkipTest {

    @Test
    fun fiveQuickTaps_skipFourTimes() {
        val taps = SkipTaps()
        assertEquals(4, (0 until 5).count { taps.tap(isForward = true, time = it * 200L) })
        assertEquals(4, taps.count)
    }

    @Test
    fun slowTaps_doNotSkip() {
        val taps = SkipTaps()
        assertEquals(0, (0 until 5).count { taps.tap(isForward = true, time = it * 1000L) })
    }

    @Test
    fun theOtherSide_needsADoubleTapOfItsOwn() {
        val taps = SkipTaps()
        taps.tap(isForward = true, time = 0L)
        assertTrue(taps.tap(isForward = true, time = 200L))
        assertFalse(taps.tap(isForward = false, time = 400L))
        assertTrue(taps.tap(isForward = false, time = 600L))
        assertEquals(1, taps.count)
    }

    @Test
    fun skipping_staysInTheSong() {
        assertEquals(40_000L, skipTarget(30_000L, 10_000L, 180_000L))
        assertEquals(0L, skipTarget(4_000L, -10_000L, 180_000L))
        assertEquals(178_000L, skipTarget(175_000L, 10_000L, 180_000L))
        assertEquals(179_500L, skipTarget(179_500L, 10_000L, 180_000L))
        // Before the length is known
        assertEquals(500L, skipTarget(500L, 10_000L, Long.MIN_VALUE + 1))
    }

    @Test
    fun theBar_onlyGlidesWhenItIsMoved() {
        val minutes = 180_000L
        assertFalse(glides(from = 0.5f, to = 0.5f + 1_050f / minutes, durationMs = minutes))
        assertTrue(glides(from = 0.5f, to = 0.5f + 10_000f / minutes, durationMs = minutes))
    }
}
