package com.music.bitchord.personal

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime

class WakeTimesTest {
    // A Saturday.
    private val saturday = LocalDateTime.of(2026, 12, 26, 8, 0)

    @Test
    fun ringsOnTheNextOfItsDays() {
        val alarm = WakeAlarm(on = true, hour = 7, minute = 30)
        assertEquals(LocalDateTime.of(2026, 12, 28, 7, 30), alarm.next(saturday))
        assertEquals(LocalDateTime.of(2026, 12, 29, 7, 30), alarm.next(LocalDateTime.of(2026, 12, 28, 7, 30)))
    }

    @Test
    fun withoutDaysItRingsOnceAtTheNextTime() {
        val alarm = WakeAlarm(on = true, hour = 7, minute = 30, days = emptySet())
        assertEquals(LocalDateTime.of(2026, 12, 27, 7, 30), alarm.next(saturday))
        assertEquals(LocalDateTime.of(2026, 12, 26, 7, 30), alarm.next(saturday.withHour(6)))
    }

    @Test
    fun oneDayAWeekComesRoundAgain() {
        val alarm = WakeAlarm(on = true, hour = 7, days = setOf(6))
        assertEquals(LocalDateTime.of(2027, 1, 2, 7, 0), alarm.next(saturday))
        assertEquals(null, alarm.copy(on = false).next(saturday))
    }
}
