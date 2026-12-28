package io.github.byoernn.truegames.ui

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import io.github.byoernn.truegames.ui.library.daysAgo
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.random.Random

class DaysAgoTest {
    private val berlin = ZoneId.of("Europe/Berlin")
    private fun at(local: String): ZonedDateTime = LocalDateTime.parse(local).atZone(berlin)
    private fun days(played: String, now: String) = daysAgo(at(played).toInstant().toEpochMilli(), at(now))

    @Test fun lateYesterdayIsYesterdayNotToday() {
        assertThat(days("2026-12-27T23:00", "2026-12-28T08:00")).isEqualTo(1)
        assertThat(days("2026-12-27T23:59:59", "2026-12-28T00:00")).isEqualTo(1)
        assertThat(days("2026-12-26T20:00", "2026-12-28T08:00")).isEqualTo(2)
    }

    @Test fun sameDateIsToday() {
        assertThat(days("2026-12-28T00:00", "2026-12-28T23:59:59")).isEqualTo(0)
    }

    @Test fun clockChangeDoesNotShiftTheDay() {
        assertThat(days("2026-03-28T12:00", "2026-03-29T12:00")).isEqualTo(1)
        assertThat(days("2026-10-25T00:00", "2026-10-25T23:30")).isEqualTo(0)
    }

    @Test fun futureIsToday() {
        assertThat(days("2026-12-29T07:00", "2026-12-28T08:00")).isEqualTo(0)
        assertThat(daysAgo(at("2100-01-01T00:00").toInstant().toEpochMilli(), at("2026-12-28T08:00"))).isEqualTo(0)
    }

    @Test fun zoneOfNowDecides() {
        val played = ZonedDateTime.parse("2026-12-27T23:30:00Z").toInstant().toEpochMilli()
        val now = ZonedDateTime.parse("2026-12-28T08:00:00Z")
        assertThat(daysAgo(played, now)).isEqualTo(1)
        assertThat(daysAgo(played, now.withZoneSameInstant(berlin))).isEqualTo(0)
    }

    @Test fun anyTimeOfDayGivesTheSameCount() {
        val random = Random(1)
        repeat(2000) {
            val today = at("2026-01-01T00:00").plusDays(random.nextLong(365))
            val back = random.nextLong(400)
            val now = today.plusSeconds(random.nextLong(82_000))
            val played = today.minusDays(back).plusSeconds(random.nextLong(82_000))
            // Seconds past midnight of 82,000 stay on the date even on a 23 hour day (82,800 s).
            assertWithMessage("$played -> $now").that(daysAgo(played.toInstant().toEpochMilli(), now)).isEqualTo(if (played > now) 0 else back.toInt())
        }
    }
}
