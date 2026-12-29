package com.tejasnair.apollo

import androidx.compose.ui.geometry.Rect
import com.tejasnair.apollo.ui.components.MessageScrollEasing
import com.tejasnair.apollo.ui.components.flightPlace
import com.tejasnair.apollo.ui.components.landingFade
import com.tejasnair.apollo.ui.components.messageScrollMillis
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QueueFlightTest {

    private val sheet = Rect(16f, 500f, 120f, 604f)
    private val miniPlayer = Rect(24f, 760f, 70f, 806f)

    @Test
    fun theCover_leavesTheSheetAndLandsOnTheMiniPlayer() {
        assertEquals(sheet, flightPlace(0f, sheet, miniPlayer))
        assertEquals(miniPlayer, flightPlace(1f, sheet, miniPlayer))
    }

    @Test
    fun theCover_isPickedUpBeforeItFalls() {
        val justLeft = flightPlace(0.08f, sheet, miniPlayer)
        assertTrue(justLeft.top < sheet.top)
        assertTrue(flightPlace(0.6f, sheet, miniPlayer).top > sheet.top)
    }

    @Test
    fun theCover_onlyFadesAsItLands() {
        assertEquals(1f, landingFade(0.8f), 0.001f)
        assertEquals(0f, landingFade(1f), 0.001f)
    }

    @Test
    fun aMessage_onlyScrollsWhenItDoesNotFit() {
        assertEquals(0, messageScrollMillis(0f))
        assertEquals(700, messageScrollMillis(5f))
        assertEquals(2000, messageScrollMillis(120f))
        assertEquals(5000, messageScrollMillis(2000f))
    }

    @Test
    fun aMessage_startsAndStopsGently() {
        val places = (0..20).map { MessageScrollEasing.transform(it / 20f) }
        val steps = places.zipWithNext { a, b -> b - a }

        assertEquals(0f, places.first(), 0.001f)
        assertEquals(1f, places.last(), 0.001f)
        assertTrue(steps.first() < steps[10] / 3f && steps.last() < steps[10] / 3f)
        assertEquals(steps[8], steps[11], 0.001f)
        assertTrue(steps.all { it > 0f })
    }
}
