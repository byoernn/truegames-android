package io.github.byoernn.truegames.ui.library

import java.time.Instant
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

/**
 * Calendar days from [epochMs] to [now], counted in the time zone of [now].
 * Ensures: 0 on the same date and for any future [epochMs], 1 for the date before, never negative.
 * A date counts as one day even if a clock change makes it 23 or 25 hours long.
 */
fun daysAgo(epochMs: Long, now: ZonedDateTime): Int {
    val date = Instant.ofEpochMilli(epochMs).atZone(now.zone).toLocalDate()
    return ChronoUnit.DAYS.between(date, now.toLocalDate()).coerceIn(0, Int.MAX_VALUE.toLong()).toInt()
}
