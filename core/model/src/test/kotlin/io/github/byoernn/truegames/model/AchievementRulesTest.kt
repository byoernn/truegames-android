package io.github.byoernn.truegames.model

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.ZoneOffset

class AchievementRulesTest {
    private val day = 86_400_000L
    private fun web(id: String, ms: Long = 60_000, at: Long = 0, reason: String = "user", offline: Boolean = false) =
        SessionFact(id, at, ms, reason, exact = true, androidStart = false, offline = offline)
    private fun facts(
        sessions: List<SessionFact> = emptyList(),
        entries: List<EntryFact> = emptyList(),
        cats: Map<String, List<String>> = emptyMap(),
        active: Set<String> = emptySet(),
        gameAch: Int = 0,
        shortcut: Boolean = false,
    ) = AchievementFacts(sessions, entries, cats, active, gameAch, shortcut)
    private fun eval(f: AchievementFacts) = AchievementRules.evaluate(f, ZoneOffset.UTC)

    @Test fun nothingWithoutEvents() = assertThat(eval(facts())).isEmpty()

    @Test fun firstPlayNeedsCountedRoundOrAndroidStart() {
        assertThat(eval(facts(listOf(web("a", ms = 10_000))))).isEmpty()
        assertThat(eval(facts(listOf(web("a", reason = "killed"))))).isEmpty()
        assertThat(eval(facts(listOf(SessionFact("a", 0, 0, "user", exact = false, androidStart = false, offline = false))))).isEmpty()
        assertThat(eval(facts(listOf(web("a"))))).contains(AppAchievement.FIRST_PLAY)
        assertThat(eval(facts(listOf(SessionFact("x", 0, 0, "user", exact = false, androidStart = true, offline = false))))).contains(AppAchievement.FIRST_PLAY)
    }

    @Test fun distinctGames() {
        val four = (1..4).map { web("g$it") } + web("g1")
        assertThat(eval(facts(four))).doesNotContain(AppAchievement.GAMES_5)
        assertThat(eval(facts((1..5).map { web("g$it") }))).contains(AppAchievement.GAMES_5)
        assertThat(eval(facts((1..15).map { web("g$it") }))).contains(AppAchievement.GAMES_15)
    }

    @Test fun allrounderNeedsEveryActiveCategory() {
        val entries = listOf(EntryFact("cat-a", "a", false), EntryFact("cat-b", "b", false))
        val cats = mapOf("a" to listOf("arcade"), "b" to listOf("strategie"))
        assertThat(eval(facts(listOf(web("cat-a")), entries, cats, setOf("arcade", "strategie")))).doesNotContain(AppAchievement.CATEGORIES)
        assertThat(eval(facts(listOf(web("cat-a"), web("cat-b")), entries, cats, setOf("arcade", "strategie")))).contains(AppAchievement.CATEGORIES)
    }

    @Test fun playTimeOnlyMeasured() {
        assertThat(eval(facts(listOf(web("a", ms = 3_599_999))))).doesNotContain(AppAchievement.TIME_1H)
        assertThat(eval(facts(listOf(web("a", ms = 1_800_000), web("b", ms = 1_800_000))))).contains(AppAchievement.TIME_1H)
        assertThat(eval(facts(listOf(web("a", ms = 36_000_000, reason = "killed"))))).isEmpty()
        assertThat(eval(facts(listOf(web("a", ms = 36_000_000))))).containsAtLeast(AppAchievement.TIME_1H, AppAchievement.TIME_10H)
    }

    @Test fun sevenDistinctDays() {
        assertThat(eval(facts((0 until 6).map { web("a", at = it * day) } + web("a", at = 5 * day + 1000)))).doesNotContain(AppAchievement.DAYS_7)
        assertThat(eval(facts((0 until 7).map { web("a", at = it * day) }))).contains(AppAchievement.DAYS_7)
    }

    @Test fun offlineOwnShortcutAndGameAchievements() {
        assertThat(eval(facts(listOf(web("a", offline = true))))).contains(AppAchievement.OFFLINE)
        assertThat(eval(facts(listOf(web("a", ms = 1000, offline = true))))).doesNotContain(AppAchievement.OFFLINE)
        assertThat(eval(facts(entries = listOf(EntryFact("url-1", null, true))))).containsExactly(AppAchievement.OWN_ENTRY)
        assertThat(eval(facts(shortcut = true))).containsExactly(AppAchievement.SHORTCUT)
        assertThat(eval(facts(gameAch = 9))).isEmpty()
        assertThat(eval(facts(gameAch = 10))).containsExactly(AppAchievement.GAME_ACH_10)
        assertThat(eval(facts(gameAch = 50))).containsExactly(AppAchievement.GAME_ACH_10, AppAchievement.GAME_ACH_50)
    }

    @Test fun pointsMatchSpec() = assertThat(AppAchievement.totalPoints).isEqualTo(165)
}
