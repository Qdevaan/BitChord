package com.music.bitchord.data.stats

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class ListeningWeekTest {

    private val today = LocalDate.of(2026, 3, 2)

    private fun week(vararg minutes: Pair<Long, Long>) = minutes.toMap().let { byAge ->
        listeningWeek(today) { date -> (byAge[today.toEpochDay() - date.toEpochDay()] ?: 0L) * 60_000 }
    }

    @Test
    fun `seven days, oldest first, across the end of a month`() {
        val week = week(0L to 5, 6L to 30, 7L to 99)
        assertEquals(LocalDate.of(2026, 2, 24), week.days.first().date)
        assertEquals(today, week.days.last().date)
        assertEquals(7, week.days.size)
        assertEquals(35 * 60_000L, week.totalMs)
    }

    @Test
    fun `counts the days in a row`() {
        assertEquals(3, week(0L to 5, 1L to 5, 2L to 5, 4L to 5).streak)
    }

    @Test
    fun `yesterday's run stands until today is over`() {
        assertEquals(2, week(1L to 5, 2L to 5).streak)
        assertEquals(0, week(2L to 5, 3L to 5).streak)
    }

    @Test
    fun `goes back further than the week`() {
        assertEquals(40, listeningWeek(today) { if (it > today.minusDays(40)) 60_000 else 0 }.streak)
    }

    @Test
    fun `a few seconds are not a day of listening`() {
        assertEquals(0, listeningWeek(today) { 20_000 }.streak)
    }

    @Test
    fun `nothing played`() {
        assertEquals(0, week().streak)
        assertEquals(0L, week().totalMs)
    }
}
