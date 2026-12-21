package io.github.byoernn.truegames.model

import java.time.Instant
import java.time.ZoneId

/** TrueGames' own Play Games achievements (spec 19.2). They come only from local TrueGames events. */
enum class AppAchievement(val id: String, val points: Int) {
    FIRST_PLAY("tg_first_play", 5),
    GAMES_5("tg_games_5", 10),
    GAMES_15("tg_games_15", 20),
    CATEGORIES("tg_categories", 20),
    TIME_1H("tg_time_1h", 10),
    TIME_10H("tg_time_10h", 25),
    DAYS_7("tg_days_7", 15),
    OFFLINE("tg_offline", 5),
    OWN_ENTRY("tg_own_entry", 5),
    SHORTCUT("tg_shortcut", 5),
    GAME_ACH_10("tg_game_ach_10", 15),
    GAME_ACH_50("tg_game_ach_50", 30),
    ;

    companion object {
        fun byId(id: String) = entries.firstOrNull { it.id == id }
        val totalPoints get() = entries.sumOf { it.points }
    }
}

/** Snapshot of the local tables the triggers read. */
data class AchievementFacts(
    val sessions: List<SessionFact>,
    /** library entries: id → (catalogId?, isOwn) */
    val entries: List<EntryFact>,
    /** catalog id → its category ids */
    val catalogCategories: Map<String, List<String>>,
    /** All catalog category ids that contain at least one active entry. */
    val activeCategories: Set<String>,
    /** Sum of unlocked game achievements over all curated entries (game_progress). */
    val gameAchievementsUnlocked: Int,
    val shortcutCreated: Boolean,
)

data class SessionFact(
    val entryId: String,
    val startedAt: Long,
    val activeMs: Long,
    val endReason: String,
    /** true = measured web session; false = Android start or browser window */
    val exact: Boolean,
    val androidStart: Boolean,
    val offline: Boolean,
)

data class EntryFact(val id: String, val catalogId: String?, val own: Boolean)

object AchievementRules {
    /** A web round counts from 30 s of active play; killed sessions never count. */
    const val COUNTED_MIN_MS = 30_000L

    fun counted(s: SessionFact) = s.exact && s.activeMs >= COUNTED_MIN_MS && s.endReason != "killed"
    private fun played(s: SessionFact) = counted(s) || s.androidStart

    fun evaluate(f: AchievementFacts, zone: ZoneId = ZoneId.systemDefault()): Set<AppAchievement> {
        val out = mutableSetOf<AppAchievement>()
        val playedSessions = f.sessions.filter(::played)
        val playedEntries = playedSessions.map { it.entryId }.toSet()
        val exactMs = f.sessions.filter { it.exact && it.endReason != "killed" }.sumOf { it.activeMs }

        if (playedSessions.isNotEmpty()) out += AppAchievement.FIRST_PLAY
        if (playedEntries.size >= 5) out += AppAchievement.GAMES_5
        if (playedEntries.size >= 15) out += AppAchievement.GAMES_15

        val catalogOf = f.entries.associate { it.id to it.catalogId }
        val playedCategories = playedEntries.mapNotNull { catalogOf[it] }.flatMap { f.catalogCategories[it].orEmpty() }.toSet()
        if (f.activeCategories.isNotEmpty() && playedCategories.containsAll(f.activeCategories)) out += AppAchievement.CATEGORIES

        if (exactMs >= 3_600_000L) out += AppAchievement.TIME_1H
        if (exactMs >= 36_000_000L) out += AppAchievement.TIME_10H

        val days = playedSessions.map { Instant.ofEpochMilli(it.startedAt).atZone(zone).toLocalDate() }.toSet()
        if (days.size >= 7) out += AppAchievement.DAYS_7

        if (f.sessions.any { counted(it) && it.offline }) out += AppAchievement.OFFLINE
        if (f.entries.any { it.own }) out += AppAchievement.OWN_ENTRY
        if (f.shortcutCreated) out += AppAchievement.SHORTCUT
        if (f.gameAchievementsUnlocked >= 10) out += AppAchievement.GAME_ACH_10
        if (f.gameAchievementsUnlocked >= 50) out += AppAchievement.GAME_ACH_50
        return out
    }
}
