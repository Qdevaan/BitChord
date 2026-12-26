package com.music.bitchord.personal

import java.time.LocalDateTime

/** When [this] alarm rings next after [now], or null while it is off. */
fun WakeAlarm.next(now: LocalDateTime): LocalDateTime? {
    if (!on) return null
    val today = now.toLocalDate().atTime(hour.coerceIn(0, 23), minute.coerceIn(0, 59))
    return (0L..7L).map { today.plusDays(it) }
        .firstOrNull { it > now && (days.isEmpty() || it.dayOfWeek.value in days) }
}
