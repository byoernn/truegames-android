package io.github.byoernn.truegames.data.library

import io.github.byoernn.truegames.model.AchievementFacts
import io.github.byoernn.truegames.model.AchievementRules
import io.github.byoernn.truegames.model.AppAchievement
import io.github.byoernn.truegames.model.CatalogEntry
import io.github.byoernn.truegames.model.EntryFact
import io.github.byoernn.truegames.model.EntryStatus
import io.github.byoernn.truegames.model.SessionFact
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Clock
import java.time.ZoneId

/** Where unlocks go; the Play Games implementation lives in the app (feature flag). */
interface AchievementSink {
    /** False when Play Games is not available or the player is not signed in: keep it queued. */
    suspend fun unlock(id: String): Boolean
}

/**
 * Evaluates the local triggers (spec 19.2) after every session and relevant action, stores new
 * unlocks and sends the queue whenever a sink accepts them. No dialog, no error for the user.
 */
class AchievementRepository(
    private val library: LibraryDatabase,
    private val device: DeviceDatabase,
    private val clock: Clock = Clock.systemUTC(),
    private val zone: () -> ZoneId = { ZoneId.systemDefault() },
) {
    private val dao get() = library.achievements()
    private val mutex = Mutex()

    val unlocked: Flow<List<AppAchievementRow>> = dao.observeUnlocked()

    suspend fun markShortcutCreated() {
        dao.setFlag(AppFlag(FLAG_SHORTCUT, clock.millis()))
    }

    /** Returns the achievements unlocked by this call. */
    suspend fun evaluate(catalog: List<CatalogEntry>): List<AppAchievement> = mutex.withLock {
        val entries = library.entries().entries() + device.entries().entries()
        val androidIds = entries.filter { it.type == LibraryType.ANDROID }.map { it.id }.toSet()
        val active = catalog.filter { it.status == EntryStatus.ACTIVE }
        val facts = AchievementFacts(
            sessions = dao.allSessions().map {
                SessionFact(it.entryId, it.startedAt, it.activeMs, it.endReason, it.precision == SessionPrecision.EXACT,
                    androidStart = it.precision == SessionPrecision.NONE && it.entryId in androidIds, offline = it.offline)
            },
            entries = entries.map { EntryFact(it.id, it.catalogId, it.isOwn) },
            catalogCategories = catalog.associate { it.id to it.categories },
            activeCategories = active.flatMap { it.categories }.toSet(),
            gameAchievementsUnlocked = dao.gameAchievementsUnlocked(),
            shortcutCreated = dao.flag(FLAG_SHORTCUT) != null,
        )
        val have = dao.unlocked().map { it.id }.toSet()
        val fresh = AchievementRules.evaluate(facts, zone()).filter { it.id !in have }
        if (fresh.isNotEmpty()) dao.insertUnlocked(fresh.map { AppAchievementRow(it.id, clock.millis()) })
        fresh
    }

    /** Sends queued unlocks; stops at the first refusal (not signed in, offline). */
    suspend fun flush(sink: AchievementSink): Int {
        var sent = 0
        for (row in dao.pending()) {
            if (!sink.unlock(row.id)) break
            dao.markSent(row.id, clock.millis())
            sent++
        }
        return sent
    }

    companion object { const val FLAG_SHORTCUT = "shortcut_created" }
}
