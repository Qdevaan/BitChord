package com.music.bitchord.data.stats

import java.time.LocalDate

/** The last seven days of listening, oldest first, and how many days in a row there has been some. */
data class ListeningWeek(
    val days: List<Day>,
    val streak: Int,
) {
    data class Day(val date: LocalDate, val ms: Long)

    val totalMs: Long get() = days.sumOf { it.ms }
}

/** A day counts towards the streak from this much listening: more than a song tapped by mistake. */
internal const val STREAK_DAY_MS = 60_000L

/**
 * Builds the week that ends on [today] from [msOn], the listening on a date.
 *
 * Today only ever adds to the streak: until something has been played today,
 * the run that ended yesterday still stands.
 */
internal fun listeningWeek(
    today: LocalDate,
    enoughMs: Long = STREAK_DAY_MS,
    msOn: (LocalDate) -> Long,
): ListeningWeek {
    val days = (6L downTo 0L).map { back -> today.minusDays(back).let { ListeningWeek.Day(it, msOn(it)) } }
    var day = if (msOn(today) >= enoughMs) today else today.minusDays(1)
    var streak = 0
    while (msOn(day) >= enoughMs) {
        streak++
        day = day.minusDays(1)
    }
    return ListeningWeek(days, streak)
}
