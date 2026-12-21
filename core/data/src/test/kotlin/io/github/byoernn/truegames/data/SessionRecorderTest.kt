package io.github.byoernn.truegames.data

import com.google.common.truth.Truth.assertThat
import io.github.byoernn.truegames.data.session.LaunchOrigin
import io.github.byoernn.truegames.data.session.SessionRecorder
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

class SessionRecorderTest {
    @get:Rule val tmp = TemporaryFolder()
    private val clock = Clock.fixed(Instant.parse("2026-12-21T12:00:00Z"), ZoneOffset.UTC)
    private fun p(unlocked: Boolean) = """{"v":1,"achievements":[{"id":"a","title":{"de":"A"},"unlockedAt":"2026-12-20T10:00:00Z"},
        {"id":"b","title":{"de":"B"},"unlockedAt":${if (unlocked) "\"2026-12-21T11:00:00Z\"" else "null"}}]}"""

    @Test fun killedSessionCountsNoTime() {
        val r = SessionRecorder(tmp.root, clock)
        r.record("x", 60_000, "killed", LaunchOrigin.CATALOG, null)
        assertThat(r.all().single().activeMs).isEqualTo(0)
    }

    @Test fun countsNewAchievementsAcrossSessions() {
        val r = SessionRecorder(tmp.root, clock)
        assertThat(r.record("x", 1000, "user", LaunchOrigin.CATALOG, p(false)).newAchievements).isEqualTo(1)
        assertThat(r.record("x", 1000, "user", LaunchOrigin.CATALOG, p(true)).newAchievements).isEqualTo(1)
        assertThat(r.record("x", 1000, "user", LaunchOrigin.CATALOG, p(true)).newAchievements).isEqualTo(0)
        assertThat(r.lastProgress("x")!!.unlocked).isEqualTo(2)
    }

    @Test fun invalidProgressKeepsPrevious() {
        val r = SessionRecorder(tmp.root, clock)
        r.record("x", 1000, "user", LaunchOrigin.CATALOG, p(true))
        r.record("x", 1000, "user", LaunchOrigin.CATALOG, "{\"v\":99}")
        assertThat(r.lastProgress("x")!!.unlocked).isEqualTo(2)
    }
}
