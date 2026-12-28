package com.tejasnair.apollo

import com.tejasnair.apollo.ui.components.TabPlace
import com.tejasnair.apollo.ui.components.leaving
import com.tejasnair.apollo.ui.components.presence
import com.tejasnair.apollo.ui.components.tabPlace
import org.junit.Assert.assertEquals
import org.junit.Test

class TabSwipeTest {

    @Test
    fun aSwipe_isBetweenTheTwoTabsOnEitherSide() {
        assertEquals(TabPlace(0, 1, 0.25f), tabPlace(0.25f, lastPage = 3))
        assertEquals(TabPlace(2, 3, 0.5f), tabPlace(2.5f, lastPage = 3))
        assertEquals(TabPlace(1, 2, 0f), tabPlace(1f, lastPage = 3))
    }

    @Test
    fun swipingPastTheEnds_staysOnTheLastTab() {
        assertEquals(TabPlace(0, 1, 0f), tabPlace(-0.2f, lastPage = 3))
        assertEquals(TabPlace(3, 3, 0f), tabPlace(3.2f, lastPage = 3))
    }

    @Test
    fun aButton_leavesOnTheWayToATabWithoutOne() {
        val hasButton = listOf(true, false, true, true)
        assertEquals(0.75f, tabPlace(0.25f, 3).presence { hasButton[it] }, 0.001f)
        assertEquals(0f, tabPlace(1f, 3).presence { hasButton[it] }, 0.001f)
        assertEquals(1f, tabPlace(2.4f, 3).presence { hasButton[it] }, 0.001f)
    }

    @Test
    fun twoWords_areNeverBothStrongAtOnce() {
        for (step in 0..100) {
            val progress = step / 100f
            assertEquals(true, minOf(leaving(progress), leaving(1f - progress)) < 0.3f)
        }
        assertEquals(1f, leaving(0f), 0.001f)
        assertEquals(0f, leaving(1f), 0.001f)
    }
}
