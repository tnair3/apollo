package com.tejasnair.apollo

import com.tejasnair.apollo.ui.components.ribbon
import com.tejasnair.apollo.ui.components.ribbonWidth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FavouriteMarkTest {

    @Test
    fun theRibbon_startsWithNoLength() {
        val points = ribbon(0f).points
        assertEquals(points.first().x, points.last().x, 0.01f)
        assertEquals(0, ribbon(0f).onHeart)
    }

    @Test
    fun theRibbon_endsWrappedOnceRoundTheHeart() {
        val ribbon = ribbon(1f)
        val points = ribbon.points
        assertEquals(points.size, ribbon.onHeart)
        assertEquals(points.first().x, points.last().x, 0.05f)
        assertEquals(points.first().y, points.last().y, 0.05f)
        assertEquals(2f, points.minOf { it.x }, 0.2f)
        assertEquals(22f, points.maxOf { it.x }, 0.2f)
        assertTrue(points.maxOf { it.y } > 20f)
    }

    @Test
    fun theRibbon_isAsThickAsTheHeartsOutlineWhenItLands() {
        listOf(0f, 0.5f, 1f).forEach { assertEquals(2f, ribbonWidth(it, 1f), 0.001f) }
    }
}
