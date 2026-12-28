package com.tejasnair.apollo

import com.tejasnair.apollo.data.model.ClockFormat
import com.tejasnair.apollo.ui.components.batteryPercent
import com.tejasnair.apollo.ui.components.clockText
import org.junit.Assert.assertEquals
import org.junit.Test

class PlayerStatusTest {

    @Test
    fun a24HourClock_alwaysHasFourDigits() {
        assertEquals("14:05", clockText(14, 5, ClockFormat.HOURS_24))
        assertEquals("00:00", clockText(0, 0, ClockFormat.HOURS_24))
        assertEquals("09:30", clockText(9, 30, ClockFormat.HOURS_24))
    }

    @Test
    fun a12HourClock_saysAmOrPm() {
        assertEquals("2:05 pm", clockText(14, 5, ClockFormat.HOURS_12))
        assertEquals("12:00 am", clockText(0, 0, ClockFormat.HOURS_12))
        assertEquals("12:15 pm", clockText(12, 15, ClockFormat.HOURS_12))
        assertEquals("11:59 pm", clockText(23, 59, ClockFormat.HOURS_12))
    }

    @Test
    fun theBattery_isAPercentageOfItsScale() {
        assertEquals(82, batteryPercent(82, 100))
        assertEquals(50, batteryPercent(100, 200))
        assertEquals(null, batteryPercent(-1, -1))
    }
}
