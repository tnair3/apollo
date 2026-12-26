package com.tejasnair.apollo

import com.tejasnair.apollo.ui.screens.DayPart
import com.tejasnair.apollo.ui.screens.dayPartFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GreetingTest {

    @Test
    fun dayPart_changesThroughTheDay() {
        assertEquals(DayPart.NIGHT, dayPartFor(4))
        assertEquals(DayPart.MORNING, dayPartFor(5))
        assertEquals(DayPart.MORNING, dayPartFor(11))
        assertEquals(DayPart.AFTERNOON, dayPartFor(12))
        assertEquals(DayPart.EVENING, dayPartFor(18))
        assertEquals(DayPart.EVENING, dayPartFor(21))
        assertEquals(DayPart.NIGHT, dayPartFor(22))
        assertEquals(DayPart.NIGHT, dayPartFor(0))
    }

    @Test
    fun greetings_fitOnOneLine() {
        DayPart.entries.flatMap { it.greetings }.forEach { assertTrue(it, it.length <= 14) }
    }
}
