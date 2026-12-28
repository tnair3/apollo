package com.tejasnair.apollo

import androidx.compose.ui.geometry.Rect
import com.tejasnair.apollo.ui.components.flightPlace
import com.tejasnair.apollo.ui.components.landingFade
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
}
