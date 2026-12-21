package io.github.byoernn.truegames.model

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import java.time.Instant

/** Parsed `truegames.progress` file, format v1 (spec 19.3). */
data class GameProgress(
    val updatedAt: Instant?,
    val xp: Long?,
    val level: Int?,
    val levelTitle: LocText?,
    val achievements: List<Achievement>,
    val stats: List<Stat>,
    val rawJson: String,
) {
    val unlocked: Int get() = achievements.count { it.unlockedAt != null }
    val total: Int get() = achievements.size
}

data class Achievement(val id: String, val title: LocText, val unlockedAt: Instant?)
data class Stat(val id: String, val label: LocText, val value: Long)

object ProgressFile {
    const val KEY = "truegames.progress"
    const val MAX_BYTES = 64 * 1024
    const val MAX_ACHIEVEMENTS = 200
    const val MAX_STATS = 10
    const val MAX_TITLE = 60
    private val ID = Regex("^[a-z0-9_]{1,40}$")
    /** Stat keys may be camelCase: the spec example itself uses "bestWave". */
    private val STAT_ID = Regex("^[A-Za-z0-9_]{1,40}$")
    private val json = Json { ignoreUnknownKeys = true }

    /**
     * Returns null if the file violates any rule; the app then ignores it completely.
     * [now] guards against unlock dates in the future (5 min clock tolerance).
     */
    fun parse(text: String?, now: Instant): GameProgress? {
        if (text.isNullOrBlank() || text.toByteArray().size > MAX_BYTES) return null
        val root = runCatching { json.parseToJsonElement(text) }.getOrNull() as? JsonObject ?: return null
        if ((root["v"] as? JsonPrimitive)?.intOrNull != 1) return null
        val limit = now.plusSeconds(300)

        fun loc(o: Any?): LocText? {
            val obj = o as? JsonObject ?: return null
            val de = (obj["de"] as? JsonPrimitive)?.takeIf { it.isString }?.content ?: return null
            val en = (obj["en"] as? JsonPrimitive)?.takeIf { it.isString }?.content
            if (de.isEmpty() || de.length > MAX_TITLE || (en != null && en.length > MAX_TITLE)) return null
            return LocText(de, en)
        }
        fun instant(p: Any?): Result<Instant?> = when {
            p == null || (p is JsonPrimitive && p.content == "null" && !p.isString) -> Result.success(null)
            p is JsonPrimitive && p.isString -> runCatching { Instant.parse(p.content) }
            else -> Result.failure(IllegalArgumentException())
        }

        val achArray = root["achievements"] as? JsonArray ?: JsonArray(emptyList())
        if (achArray.size > MAX_ACHIEVEMENTS) return null
        val seen = HashSet<String>()
        val achievements = achArray.map { el ->
            val o = el as? JsonObject ?: return null
            val id = (o["id"] as? JsonPrimitive)?.content ?: return null
            if (!ID.matches(id) || !seen.add(id)) return null
            val title = loc(o["title"]) ?: return null
            val at = instant(o["unlockedAt"]).getOrElse { return null }
            if (at != null && at.isAfter(limit)) return null
            Achievement(id, title, at)
        }

        val statsObj = root["stats"] as? JsonObject ?: JsonObject(emptyMap())
        if (statsObj.size > MAX_STATS) return null
        val stats = statsObj.map { (id, el) ->
            if (!STAT_ID.matches(id)) return null
            val o = el as? JsonObject ?: return null
            val label = loc(o["label"]) ?: return null
            val value = (o["value"] as? JsonPrimitive)?.longOrNull ?: return null
            Stat(id, label, value)
        }

        val updatedAt = instant(root["updatedAt"]).getOrElse { return null }
        val xp = (root["xp"] as? JsonPrimitive)?.longOrNull?.takeIf { it >= 0 }
        val level = (root["level"] as? JsonPrimitive)?.intOrNull?.takeIf { it >= 0 }
        val levelTitle = root["levelTitle"]?.let { loc(it) ?: return null }
        return GameProgress(updatedAt, xp, level, levelTitle, achievements, stats, text)
    }

    /** Achievements unlocked in [now] that were not unlocked in [before] (for "2 neue Erfolge"). */
    fun newlyUnlocked(before: GameProgress?, now: GameProgress): List<Achievement> {
        val old = before?.achievements?.filter { it.unlockedAt != null }?.map { it.id }?.toSet() ?: emptySet()
        return now.achievements.filter { it.unlockedAt != null && it.id !in old }
    }
}
