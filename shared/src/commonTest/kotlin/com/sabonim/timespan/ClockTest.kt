package com.sabonim.timespan

import kotlin.test.Test
import kotlin.test.assertEquals

class ClockTest {
    @Test
    fun formatsHoursMinutesSeconds() {
        assertEquals("1:02:05", formatClock(3725))
        assertEquals("0:00:00", formatClock(0))
    }
}
