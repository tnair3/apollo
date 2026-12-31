package com.tejasnair.apollo

import com.tejasnair.apollo.ui.components.draggedPlace
import com.tejasnair.apollo.ui.components.slideDirection
import com.tejasnair.apollo.ui.components.swipeStep
import com.tejasnair.apollo.ui.viewmodel.QueueEntry
import com.tejasnair.apollo.ui.viewmodel.songBefore
import org.junit.Assert.assertEquals
import org.junit.Test

class CoverCarouselTest {

    private val queue = listOf("a", "b", "c", "d")

    @Test
    fun covers_followTheQueue() {
        assertEquals(1, slideDirection(queue, "a", "b", loops = false))
        assertEquals(-1, slideDirection(queue, "c", "b", loops = false))
        // However far away it is, it is one slide
        assertEquals(1, slideDirection(queue, "a", "d", loops = false))
        assertEquals(1, slideDirection(queue, "d", "a", loops = true))
        assertEquals(-1, slideDirection(queue, "d", "a", loops = false))
    }

    @Test
    fun aNewQueue_justSwapsTheCover() {
        assertEquals(0, slideDirection(queue, "z", "a", loops = true))
    }

    @Test
    fun aSwipe_goesByItsDistanceOrSpeed() {
        fun step(offset: Float, speed: Float) = swipeStep(offset, dragged = offset, speed, hasPrevious = true, hasNext = true)
        assertEquals(1, step(offset = 0.5f, speed = 0f))
        assertEquals(-1, step(offset = -0.5f, speed = 0f))
        assertEquals(0, step(offset = 0.1f, speed = 0f))
        assertEquals(1, step(offset = 0.1f, speed = 4f))
        // Dragged one way, then flicked back
        assertEquals(0, step(offset = 0.5f, speed = -4f))
    }

    @Test
    fun aSecondSwipe_countsBeforeTheFirstHasLanded() {
        assertEquals(1, swipeStep(offset = -0.3f, dragged = 0.2f, speed = 4f, hasPrevious = true, hasNext = true))
    }

    @Test
    fun theEndsOfTheQueue_holdBack() {
        assertEquals(0, swipeStep(offset = 0.5f, dragged = 0.5f, speed = 4f, hasPrevious = true, hasNext = false))
        assertEquals(0.11f, draggedPlace(0.5f, reach = 0f, hasPrevious = true, hasNext = false), 0.001f)
        assertEquals(-0.5f, draggedPlace(-0.5f, reach = 0f, hasPrevious = true, hasNext = false), 0.001f)
        assertEquals(1f, draggedPlace(1.5f, reach = 0f, hasPrevious = true, hasNext = true), 0.001f)
    }

    @Test
    fun songBefore_onlyGoesRoundWhenTheQueueLoops() {
        val entries = queue.map { QueueEntry(it, "entry-$it") }
        assertEquals("a", songBefore(entries, 1, loops = false))
        assertEquals(null, songBefore(entries, 0, loops = false))
        assertEquals("d", songBefore(entries, 0, loops = true))
        assertEquals(null, songBefore(emptyList(), -1, loops = true))
    }
}
