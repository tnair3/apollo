package com.tejasnair.apollo

import com.tejasnair.apollo.ui.components.searchCovers
import com.tejasnair.apollo.ui.components.searchLeft
import com.tejasnair.apollo.ui.components.searchWords
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExpandingSearchTest {

    private val steps = (0..100).map { it / 100f }

    @Test
    fun theSearch_growsFromACircleToTheWholeLine() {
        assertEquals(272f, searchLeft(width = 320f, height = 48f, progress = 0f), 0.001f)
        assertEquals(0f, searchLeft(width = 320f, height = 48f, progress = 1f), 0.001f)
        steps.zipWithNext { a, b -> assertTrue(searchLeft(320f, 48f, b) < searchLeft(320f, 48f, a)) }
    }

    @Test
    fun itsWords_onlyShowOnceThePathIsNearlyGone() {
        assertEquals(1f, searchCovers(0f), 0.001f)
        assertEquals(0f, searchWords(0f), 0.001f)
        assertEquals(1f, searchWords(1f), 0.001f)
        steps.filter { searchWords(it) > 0f }.forEach { assertTrue(searchCovers(it) <= 0.1f) }
    }
}
