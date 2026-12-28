package com.tejasnair.apollo

import com.tejasnair.apollo.ui.components.backgroundAlpha
import com.tejasnair.apollo.ui.components.contentAlpha
import com.tejasnair.apollo.ui.components.growingCorner
import com.tejasnair.apollo.ui.components.outlineAlpha
import com.tejasnair.apollo.ui.components.widthProgress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PageGrowthTest {

    @Test
    fun aGrowingPage_startsAsTheButtonAndEndsAsThePage() {
        assertEquals(listOf(0f, 0f, 1f), listOf(backgroundAlpha(0f), contentAlpha(0f), outlineAlpha(0f)))
        assertEquals(listOf(1f, 1f, 0f), listOf(backgroundAlpha(1f), contentAlpha(1f), outlineAlpha(1f)))
    }

    @Test
    fun thePage_onlyShowsOnceTheButtonIsCovered() {
        for (step in 0..100) {
            val progress = step / 100f
            if (contentAlpha(progress) > 0f) assertEquals(1f, backgroundAlpha(progress), 0.001f)
        }
    }

    @Test
    fun theOutline_keepsUpInWidthAndHeight() {
        for (step in 0..100) assertTrue(widthProgress(step / 100f) >= step / 100f - 0.001f)
        assertEquals(1f, widthProgress(1f), 0.001f)
    }

    @Test
    fun theCorners_startLikeTheButtonAndEndSquare() {
        assertEquals(24f, growingCorner(0f, button = 24f, moving = 36f), 0.001f)
        assertEquals(36f, growingCorner(0.5f, button = 24f, moving = 36f), 0.001f)
        assertEquals(0f, growingCorner(1f, button = 24f, moving = 36f), 0.001f)
    }
}
