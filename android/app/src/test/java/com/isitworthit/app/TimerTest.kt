package com.isitworthit.app

import com.isitworthit.app.data.PlayTimer
import com.isitworthit.app.ui.clock
import com.isitworthit.app.ui.timerHours
import org.junit.Assert.assertEquals
import org.junit.Test

class TimerTest {
    @Test
    fun countsWholeMinutes() {
        val timer = PlayTimer(1, "Hades", startedAt = 1_000)
        assertEquals(0, timer.minutes(now = 60_999))
        assertEquals(1, timer.minutes(now = 61_000))
        // a clock set back doesn't count negative time
        assertEquals(0, timer.minutes(now = 0))
    }

    @Test
    fun showsAndRoundsTime() {
        assertEquals("1:05", clock(65))
        assertEquals(1.5, timerHours(90), 0.0)
        assertEquals(0.33, timerHours(20), 0.0)
        assertEquals(0.02, timerHours(0), 0.0)
    }
}
