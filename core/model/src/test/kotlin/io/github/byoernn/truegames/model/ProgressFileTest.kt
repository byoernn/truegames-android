package io.github.byoernn.truegames.model

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.Instant

class ProgressFileTest {
    private val now = Instant.parse("2026-12-21T12:00:00Z")
    private val sample = """
        {"v":1,"updatedAt":"2026-12-21T10:00:00Z","xp":1840,"level":7,"levelTitle":{"de":"Leutnant","en":"Lieutenant"},
         "achievements":[{"id":"w10","title":{"de":"Erreiche Welle 10","en":"Reach wave 10"},"unlockedAt":"2026-12-20T18:12:00Z"},
                         {"id":"w20","title":{"de":"Erreiche Welle 20"},"unlockedAt":null}],
         "stats":{"bestWave":{"label":{"de":"Beste Welle","en":"Best wave"},"value":23}}}
    """.trimIndent()

    @Test fun parsesSpecExample() {
        val p = ProgressFile.parse(sample.replace("bestWave", "best_wave"), now)!!
        assertThat(p.unlocked).isEqualTo(1)
        assertThat(p.total).isEqualTo(2)
        assertThat(p.level).isEqualTo(7)
        assertThat(p.stats.single().value).isEqualTo(23)
    }

    // Stat keys may be camelCase (spec example and Querschläger use "bestWave"); achievement ids stay [a-z0-9_].
    @Test fun camelCaseStatIdIsValid() = assertThat(ProgressFile.parse(sample, now)!!.stats.single().id).isEqualTo("bestWave")

    @Test fun rejects() {
        val base = sample.replace("bestWave", "best_wave")
        val bad = listOf(
            base.replace("\"v\":1", "\"v\":2"),
            base.replace("\"w20\"", "\"W 20\""),
            base.replace("\"w20\"", "\"w10\""), // duplicate id
            base.replace("2026-12-20T18:12:00Z", "2027-01-01T00:00:00Z"), // future unlock
            base.replace("Erreiche Welle 10", "x".repeat(61)),
            base.replace("\"value\":23", "\"value\":\"viel\""),
            "kein json", "", "[]",
            "{\"v\":1,\"achievements\":[" + (1..201).joinToString(",") { "{\"id\":\"a$it\",\"title\":{\"de\":\"t\"},\"unlockedAt\":null}" } + "]}",
            "{\"v\":1,\"pad\":\"" + "x".repeat(70_000) + "\"}",
        )
        bad.forEach { assertThat(ProgressFile.parse(it, now)).isNull() }
    }

    @Test fun minimalFileIsValid() {
        val p = ProgressFile.parse("{\"v\":1}", now)!!
        assertThat(p.total).isEqualTo(0)
    }

    @Test fun newlyUnlocked() {
        val before = ProgressFile.parse(sample.replace("bestWave", "best_wave"), now)
        val after = ProgressFile.parse(sample.replace("bestWave", "best_wave").replace("\"unlockedAt\":null", "\"unlockedAt\":\"2026-12-21T11:00:00Z\""), now)!!
        assertThat(ProgressFile.newlyUnlocked(before, after).map { it.id }).containsExactly("w20")
        assertThat(ProgressFile.newlyUnlocked(null, after).map { it.id }).containsExactly("w10", "w20")
    }

    @Test fun specExampleParses() {
        val spec = """{"v":1,"updatedAt":"2026-12-21T10:00:00Z","xp":1840,"level":7,"levelTitle":{"de":"Leutnant","en":"Lieutenant"},
          "achievements":[{"id":"w10","title":{"de":"Erreiche Welle 10","en":"Reach wave 10"},"unlockedAt":"2026-12-20T18:12:00Z"},
          {"id":"w20","title":{"de":"Erreiche Welle 20","en":"Reach wave 20"},"unlockedAt":null}],
          "stats":{"bestWave":{"label":{"de":"Beste Welle","en":"Best wave"},"value":23}}}"""
        val p = ProgressFile.parse(spec, java.time.Instant.parse("2026-12-21T12:00:00Z"))!!
        com.google.common.truth.Truth.assertThat(p.stats.single().id).isEqualTo("bestWave")
        com.google.common.truth.Truth.assertThat(p.unlocked).isEqualTo(1)
        com.google.common.truth.Truth.assertThat(ProgressFile.parse(spec.replace("bestWave", "best-wave"), java.time.Instant.parse("2026-12-21T12:00:00Z"))).isNull()
    }
}
