package io.github.byoernn.truegames.data.session

import io.github.byoernn.truegames.model.GameProgress
import io.github.byoernn.truegames.model.ProgressFile
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.time.Clock

enum class LaunchOrigin { CATALOG, LIBRARY, SEARCH, SHORTCUT }

@Serializable
data class PlaySessionRecord(
    val entryId: String,
    val startedAt: Long,
    val activeMs: Long,
    val endReason: String,
    val origin: String,
)

data class SessionOutcome(val newAchievements: Int, val progress: GameProgress?)

/**
 * Stores finished sessions and the last valid progress file per entry.
 * File-based until the Room library (M3) takes over; the format is append-only JSON lines.
 */
class SessionRecorder(private val dir: File, private val clock: Clock = Clock.systemUTC()) {
    private val json = Json { ignoreUnknownKeys = true }
    private val sessions get() = File(dir, "sessions.jsonl")
    private fun progressFile(id: String) = File(File(dir, "progress"), "$id.json")

    @Synchronized
    fun record(entryId: String, activeMs: Long, endReason: String, origin: LaunchOrigin, progressJson: String?): SessionOutcome {
        dir.mkdirs()
        val now = clock.instant()
        // "killed" sessions count no time (spec 7.5).
        val ms = if (endReason == "killed") 0 else activeMs.coerceAtLeast(0)
        sessions.appendText(json.encodeToString(PlaySessionRecord.serializer(),
            PlaySessionRecord(entryId, now.toEpochMilli() - ms, ms, endReason, origin.name)) + "\n")

        val parsed = ProgressFile.parse(progressJson, now) ?: return SessionOutcome(0, lastProgress(entryId))
        val before = lastProgress(entryId)
        progressFile(entryId).apply { parentFile?.mkdirs(); writeText(parsed.rawJson) }
        return SessionOutcome(ProgressFile.newlyUnlocked(before, parsed).size, parsed)
    }

    fun lastProgress(entryId: String): GameProgress? =
        progressFile(entryId).takeIf { it.exists() }?.let { ProgressFile.parse(it.readText(), clock.instant()) }

    fun all(): List<PlaySessionRecord> = if (!sessions.exists()) emptyList() else
        sessions.readLines().mapNotNull { runCatching { json.decodeFromString(PlaySessionRecord.serializer(), it) }.getOrNull() }
}
