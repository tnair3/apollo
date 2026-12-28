package com.tejasnair.apollo

import com.tejasnair.apollo.ui.components.HEART_BOTTOM
import com.tejasnair.apollo.ui.components.HEART_TOP
import com.tejasnair.apollo.ui.components.Speck
import com.tejasnair.apollo.ui.components.liquidSurface
import com.tejasnair.apollo.ui.components.speckPlace
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FavouriteButtonTest {

    private val across = (0..10).map { it / 10f }

    @Test
    fun theLiquid_startsBelowTheHeartAndEndsAboveIt() {
        across.forEach {
            assertEquals(HEART_BOTTOM, liquidSurface(0f, it), 0.001f)
            assertEquals(HEART_TOP, liquidSurface(1f, it), 0.001f)
        }
    }

    @Test
    fun theLiquid_hasAWaveOnTheWayUp() {
        val surface = across.map { liquidSurface(0.5f, it) }
        assertTrue(surface.max() - surface.min() > 0.1f)
    }

    @Test
    fun aSpeck_jumpsUpThenFalls() {
        val speck = Speck(speedX = 10f, speedY = -50f, radius = 2f, isLight = false)
        assertEquals(0f, speckPlace(speck, 0f).y, 0.001f)
        assertTrue(speckPlace(speck, 0.2f).y < 0f)
        assertTrue(speckPlace(speck, 1f).y > 30f)
    }
}
