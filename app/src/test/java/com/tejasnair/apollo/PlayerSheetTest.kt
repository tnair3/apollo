package com.tejasnair.apollo

import com.tejasnair.apollo.ui.components.PlayerPosition
import com.tejasnair.apollo.ui.components.borderFade
import com.tejasnair.apollo.ui.components.coverPlace
import com.tejasnair.apollo.ui.components.detailsFade
import com.tejasnair.apollo.ui.components.dragPlayer
import com.tejasnair.apollo.ui.components.fullPlayerFade
import com.tejasnair.apollo.ui.components.isEnoughSeen
import com.tejasnair.apollo.ui.components.miniCard
import com.tejasnair.apollo.ui.components.miniPlayerFade
import com.tejasnair.apollo.ui.components.pageFade
import com.tejasnair.apollo.ui.components.playerFrame
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import com.tejasnair.apollo.ui.components.partedFade
import com.tejasnair.apollo.ui.components.pinchCorner
import com.tejasnair.apollo.ui.components.pinchTravel
import com.tejasnair.apollo.ui.components.risingFrame
import com.tejasnair.apollo.ui.components.stillJoined
import com.tejasnair.apollo.ui.components.settlePlayer
import com.tejasnair.apollo.ui.components.shouldHideSheet
import com.tejasnair.apollo.ui.components.shouldSwipeAway
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerSheetTest {

    private fun drag(from: Float, px: Float, startedOpen: Boolean = false) =
        dragPlayer(from, px, travelPx = 1000f, miniHeightPx = 100f, startedOpen = startedOpen)

    @Test
    fun draggingUp_opens() {
        assertEquals(-0.3f, drag(from = 0f, px = -300f), 0.001f)
    }

    @Test
    fun draggingDown_noLongerClearsTheQueue() {
        assertEquals(0f, drag(from = 0f, px = 200f), 0f)
        assertEquals(PlayerPosition.MINI, settlePlayer(0f, velocityDpPerSecond = 9000f))
    }

    @Test
    fun drag_stopsAtTheTop() {
        assertEquals(-1f, drag(from = -0.9f, px = -500f), 0f)
    }

    @Test
    fun closingAnOpenPlayer_stopsAtTheMiniPlayer() {
        val value = drag(from = -0.9f, px = 5000f, startedOpen = true)
        assertTrue(value < 0f)
        assertEquals(PlayerPosition.MINI, settlePlayer(value, velocityDpPerSecond = 9000f))
    }

    @Test
    fun slowRelease_goesToTheNearestPlace() {
        assertEquals(PlayerPosition.MINI, settlePlayer(-0.3f, 0f))
        assertEquals(PlayerPosition.OPEN, settlePlayer(-0.7f, 0f))
    }

    @Test
    fun fling_decides() {
        assertEquals(PlayerPosition.OPEN, settlePlayer(-0.1f, -900f))
        assertEquals(PlayerPosition.MINI, settlePlayer(-0.9f, 900f))
    }

    @Test
    fun swipeAway_needsDistanceOrSpeed() {
        assertFalse(shouldSwipeAway(offsetPx = 100f, widthPx = 400f, velocityDpPerSecond = 0f))
        assertTrue(shouldSwipeAway(offsetPx = 170f, widthPx = 400f, velocityDpPerSecond = 0f))
        assertTrue(shouldSwipeAway(offsetPx = 40f, widthPx = 400f, velocityDpPerSecond = 1200f))
        assertFalse(shouldSwipeAway(offsetPx = 40f, widthPx = 400f, velocityDpPerSecond = -1200f))
    }

    @Test
    fun pinch_startsSquare() {
        assertEquals(0f to 0f, pinchCorner(0f, finalPx = 80f))
    }

    @Test
    fun pinch_curvesInHeightFirst() {
        val (wide, tall) = pinchCorner(0.04f, finalPx = 80f)
        assertTrue(tall > wide)
    }

    @Test
    fun pinch_becomesOrdinaryPillCornersAsTheCardsPart() {
        assertEquals(80f to 80f, pinchCorner(0.1f, finalPx = 80f))
        assertEquals(80f to 80f, pinchCorner(0.7f, finalPx = 80f))
    }

    @Test
    fun pinch_neverShrinks() {
        val steps = (0..100).map { pinchCorner(it / 100f, finalPx = 80f) }
        assertTrue(steps.zipWithNext().all { (a, b) -> b.first >= a.first && b.second >= a.second })
    }

    @Test
    fun playerHalf_onlyFadesOnceParted() {
        assertEquals(0f, partedFade(0.08f), 0f)
        assertEquals(1f, partedFade(1f), 0f)
    }

    @Test
    fun playerHalf_holdsBackWhilePinching_thenCatchesUp() {
        assertEquals(0f, pinchTravel(0f), 0f)
        assertEquals(0.035f, pinchTravel(0.1f), 0.0001f)
        assertEquals(1f, pinchTravel(1f), 0.0001f)
        val steps = (0..100).map { pinchTravel(it / 100f) }
        assertTrue(steps.zipWithNext().all { (a, b) -> b > a })
    }

    @Test
    fun cards_partAtTenPercent() {
        assertTrue(stillJoined(0.09f))
        assertFalse(stillJoined(0.1f))
    }

    private val card = Rect(left = 12f, top = 1600f, right = 1068f, bottom = 1840f)
    private val screen = Size(1080f, 2400f)

    @Test
    fun player_startsExactlyOnTheMiniPlayer() {
        val frame = playerFrame(0f, card, screen, cornerPx = 84f)
        assertEquals(12f, frame.left, 0f)
        assertEquals(1600f, frame.top, 0f)
        assertEquals(1056f, frame.width, 0f)
        assertEquals(240f, frame.height, 0f)
        assertEquals(84f, frame.corner, 0f)
        assertEquals(0f, frame.seamCorner, 0f)
    }

    @Test
    fun player_partsFromTheTabsWithCurvedCorners() {
        val parted = playerFrame(0.08f, card, screen, cornerPx = 84f)
        assertEquals(84f * 0.92f, parted.seamCorner, 0.01f)
        assertEquals(0f, playerFrame(1f, card, screen, cornerPx = 84f).seamCorner, 0f)
    }

    @Test
    fun player_endsFillingTheScreen() {
        val frame = playerFrame(1f, card, screen, cornerPx = 84f)
        assertEquals(0f, frame.left, 0f)
        assertEquals(0f, frame.top, 0f)
        assertEquals(2400f, frame.height, 0f)
        assertEquals(1f, frame.scale, 0f)
        assertEquals(0f, frame.corner, 0f)
    }

    @Test
    fun songSheet_closesWhenPulledFarOrFlickedDown() {
        assertTrue(shouldHideSheet(0.5f, 0f))
        assertTrue(shouldHideSheet(0.1f, 900f))
        assertFalse(shouldHideSheet(0.1f, 100f))
        assertFalse(shouldHideSheet(0.5f, -900f))
    }

    @Test
    fun player_isHalfwayAtHalfOpen() {
        val frame = playerFrame(0.5f, card, screen, cornerPx = 84f)
        assertEquals(800f, frame.top, 0.01f)
        assertEquals(1320f, frame.height, 0.01f)
        assertEquals(42f, frame.corner, 0.01f)
    }

    @Test
    fun miniAndFullPlayer_crossOver() {
        assertEquals(1f, miniPlayerFade(0f), 0f)
        assertEquals(0f, fullPlayerFade(0f), 0f)
        assertEquals(0f, miniPlayerFade(0.3f), 0f)
        assertEquals(1f, fullPlayerFade(0.7f), 0.0001f)
    }

    @Test
    fun cover_liftsBeforeItOpensOut() {
        val small = Rect(20f, 2000f, 120f, 2100f)
        val large = Rect(60f, 200f, 1020f, 1160f)
        assertEquals(small, coverPlace(0f, 0f, small, large))
        assertEquals(large, coverPlace(1f, 1f, small, large))
        val onTheWay = coverPlace(lift = 0.6f, bloom = 0.3f, small, large)
        assertEquals(358f, onTheWay.width, 0.01f)
        assertEquals(1228f, onTheWay.center.y, 0.01f)
        assertTrue(onTheWay.left > 0f)
    }

    @Test
    fun cover_neverGetsSmallerThanTheMiniPlayers() {
        val small = Rect(20f, 2000f, 120f, 2100f)
        val large = Rect(60f, 200f, 1020f, 1160f)
        val flungShut = coverPlace(lift = -0.1f, bloom = -0.3f, small, large)
        assertEquals(100f, flungShut.width, 0.01f)
        assertEquals(100f, flungShut.height, 0.01f)
    }

    @Test
    fun songSheet_bringsInTheBackgroundThenTheDetails() {
        assertEquals(0f, pageFade(0f), 0f)
        assertEquals(1f, pageFade(0.6f), 0.0001f)
        assertEquals(0f, detailsFade(0.4f), 0f)
        assertEquals(1f, detailsFade(1f), 0f)
    }

    @Test
    fun outline_fadesOverTheFirstThird() {
        assertEquals(1f, borderFade(0f), 0f)
        assertEquals(0.5f, borderFade(0.15f), 0.0001f)
        assertEquals(0f, borderFade(0.3f), 0f)
    }

    @Test
    fun theCard_isNeverEmpty_evenOnceTheQueueIsDismissed() {
        val full = Size(1000f, 2000f)
        val seen = Rect(20f, 1700f, 980f, 1900f)
        assertEquals(seen, miniCard(seen, full))
        assertEquals(miniCard(null, full), miniCard(Rect(20f, 1900f, 980f, 1900f), full))
        assertTrue(miniCard(null, full).height > 0f)
    }

    @Test
    fun aRisingPlayer_comesUpFromTheBottom() {
        val full = Size(350f, 700f)
        assertEquals(700f, risingFrame(0f, full, cornerPx = 32f).top, 0.01f)
        assertEquals(0f, risingFrame(1f, full, cornerPx = 32f).top, 0.01f)
        assertEquals(0f, risingFrame(1f, full, cornerPx = 32f).corner, 0.01f)
        assertEquals(1f, risingFrame(0.5f, full, cornerPx = 32f).scale, 0.01f)
    }

    @Test
    fun aCover_hasToBeMostlyOnTheScreen_toOpenFrom() {
        val whole = Rect(0f, -100f, 200f, 100f)
        assertTrue(isEnoughSeen(seen = Rect(0f, 0f, 200f, 100f), whole = whole))
        assertFalse(isEnoughSeen(seen = Rect(0f, 0f, 200f, 50f), whole = whole))
        assertFalse(isEnoughSeen(seen = Rect.Zero, whole = whole))
        assertFalse(isEnoughSeen(seen = Rect.Zero, whole = Rect.Zero))
    }
}
