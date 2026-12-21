package io.github.byoernn.truegames.data.library

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import io.github.byoernn.truegames.data.Vectors
import io.github.byoernn.truegames.model.CatalogEntry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LibraryRepositoryTest {
    private val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val lib = Room.inMemoryDatabaseBuilder(ctx, LibraryDatabase::class.java).allowMainThreadQueries().build()
    private val dev = Room.inMemoryDatabaseBuilder(ctx, DeviceDatabase::class.java).allowMainThreadQueries().build()
    private val clock = Clock.fixed(Instant.parse("2026-12-21T12:00:00Z"), ZoneOffset.UTC)
    private val repo = LibraryRepository(lib, dev, clock)
    private val catalog: List<CatalogEntry> = Vectors.validCatalog().entries

    @After fun close() { lib.close(); dev.close() }

    private fun progress(unlockedB: Boolean) = """{"v":1,"achievements":[{"id":"a","title":{"de":"A"},"unlockedAt":"2026-12-20T10:00:00Z"},
        {"id":"b","title":{"de":"B"},"unlockedAt":${if (unlockedB) "\"2026-12-21T11:00:00Z\"" else "null"}}]}"""

    @Test fun catalogStartAddsOnceAndRecordsTime() = runTest {
        val c = catalog.first()
        val e = repo.ensureCatalog(c, "de")
        repo.ensureCatalog(c, "de")
        repo.recordSession(e.id, 90_000, "user", LaunchOrigin.CATALOG, SessionPrecision.EXACT)
        repo.recordSession(e.id, 60_000, "killed", LaunchOrigin.CATALOG, SessionPrecision.EXACT)
        val stored = repo.all().single()
        assertThat(stored.totalActiveMs).isEqualTo(90_000)
        assertThat(stored.launchCount).isEqualTo(2)
        assertThat(stored.lastPlayedAt).isEqualTo(clock.millis())
    }

    @Test fun newAchievementsAreCountedAgainstLastValidFile() = runTest {
        val id = repo.ensureCatalog(catalog.first(), "de").id
        assertThat(repo.recordSession(id, 1, "user", LaunchOrigin.CATALOG, SessionPrecision.EXACT, progress(false))).isEqualTo(1)
        assertThat(repo.recordSession(id, 1, "user", LaunchOrigin.CATALOG, SessionPrecision.EXACT, "{\"v\":7}")).isEqualTo(0)
        assertThat(repo.recordSession(id, 1, "user", LaunchOrigin.CATALOG, SessionPrecision.EXACT, progress(true))).isEqualTo(1)
        assertThat(repo.progress.first()[id]!!.unlocked).isEqualTo(2)
    }

    @Test fun linkDuplicateAndHttpRule() = runTest {
        val r = repo.addLink("Mein Spiel", "http://example.org/spiel/", OpenMode.PLAYER, "any", null)
        assertThat(r).isInstanceOf(SaveResult.Saved::class.java)
        assertThat(repo.byId((r as SaveResult.Saved).id)!!.openMode).isEqualTo(OpenMode.CUSTOM_TAB)
        assertThat(repo.addLink("Nochmal", "HTTP://EXAMPLE.org/spiel#x", OpenMode.PLAYER, "any", null)).isEqualTo(SaveResult.Duplicate(r.id))
        assertThat(repo.addLink(" ", "https://a.org", OpenMode.PLAYER, "any", null)).isEqualTo(SaveResult.InvalidName)
        assertThat(repo.addLink("x".repeat(41), "https://a.org", OpenMode.PLAYER, "any", null)).isEqualTo(SaveResult.InvalidName)
        assertThat(repo.addLink("Kaputt", "kein link", OpenMode.PLAYER, "any", null)).isEqualTo(SaveResult.InvalidUrl)
    }

    @Test fun editKeepsProfileAndBlocksDuplicates() = runTest {
        val a = (repo.addLink("A", "https://a.org", OpenMode.PLAYER, "any", null) as SaveResult.Saved).id
        repo.addLink("B", "https://b.org", OpenMode.PLAYER, "any", null)
        assertThat(repo.profileFor(repo.byId(a)!!, null)).isEqualTo("user")
        assertThat(repo.updateLink(a, "A", "https://b.org/", OpenMode.PLAYER, "any", null)).isInstanceOf(SaveResult.Duplicate::class.java)
        assertThat(repo.updateLink(a, "A2", "https://c.org", OpenMode.CUSTOM_TAB, "portrait", null)).isEqualTo(SaveResult.Saved(a))
        val e = repo.byId(a)!!
        assertThat(e.webProfile).isEqualTo("user")
        assertThat(e.openMode).isEqualTo(OpenMode.CUSTOM_TAB)
    }

    @Test fun appsLiveInDeviceDatabaseAndAreNotDuplicated() = runTest {
        assertThat(repo.addApps(listOf("com.example.a" to "A", "com.example.b" to "B"))).isEqualTo(2)
        assertThat(repo.addApps(listOf("com.example.a" to "A"))).isEqualTo(0)
        assertThat(lib.entries().entries()).isEmpty()
        assertThat(dev.entries().entries()).hasSize(2)
        repo.refreshInstalled { it == "com.example.a" }
        assertThat(repo.all().first { it.packageName == "com.example.b" }.state).isEqualTo(LibraryState.NOT_INSTALLED)
        repo.refreshInstalled { true }
        assertThat(repo.all().all { it.state == LibraryState.OK }).isTrue()
    }

    @Test fun androidStartsCountNoTime() = runTest {
        repo.addApps(listOf("com.example.a" to "A"))
        val id = repo.all().single().id
        repo.recordSession(id, 50_000, "user", LaunchOrigin.LIBRARY, SessionPrecision.NONE)
        assertThat(repo.all().single().totalActiveMs).isEqualTo(0)
        assertThat(repo.all().single().lastPlayedAt).isNotNull()
    }

    @Test fun removeUndoAndPurge() = runTest {
        val id = repo.ensureCatalog(catalog.first(), "de").id
        repo.recordSession(id, 1000, "user", LaunchOrigin.CATALOG, SessionPrecision.EXACT, progress(true))
        repo.remove(id)
        assertThat(repo.entries.first()).isEmpty()
        repo.undoRemove(id)
        assertThat(repo.entries.first()).hasSize(1)
        repo.remove(id)
        repo.purgeRemoved()
        assertThat(repo.byId(id)).isNull()
        assertThat(repo.sessionsOf(id)).isEmpty()
        assertThat(repo.progress.first()).isEmpty()
    }

    @Test fun catalogSyncMarksRemovedAndBlocked() = runTest {
        val c = catalog.first()
        val id = repo.ensureCatalog(c, "de").id
        repo.syncWithCatalog(catalog, setOf(c.id), "de")
        assertThat(repo.byId(id)!!.state).isEqualTo(LibraryState.BLOCKED)
        assertThat(repo.byId(id)!!.launchable).isFalse()
        repo.syncWithCatalog(catalog.drop(1), emptySet(), "de")
        assertThat(repo.byId(id)!!.state).isEqualTo(LibraryState.REMOVED)
        assertThat(repo.byId(id)!!.launchable).isTrue()
        repo.syncWithCatalog(catalog, emptySet(), "de")
        assertThat(repo.byId(id)!!.state).isEqualTo(LibraryState.OK)
    }

    @Test fun exportImportRoundtrip() = runTest {
        val c = catalog.first()
        val cid = repo.ensureCatalog(c, "de").id
        repo.setFavorite(cid, true)
        repo.addLink("Link", "https://example.org/g", OpenMode.CUSTOM_TAB, "landscape", null)
        repo.addApps(listOf("com.example.secret" to "Geheim"))
        repo.recordSession(cid, 5000, "user", LaunchOrigin.CATALOG, SessionPrecision.EXACT, progress(true))
        repo.profileFor(repo.byId(cid)!!, "entry-x")

        val withoutApps = repo.export(includeApps = false)
        assertThat(withoutApps).doesNotContain("com.example.secret")
        assertThat(withoutApps).doesNotContain("webProfile")
        assertThat(withoutApps).doesNotContain("achievements")
        assertThat(withoutApps).contains("\"formatVersion\": 1")

        val full = repo.export(includeApps = true)
        val other = LibraryRepository(
            Room.inMemoryDatabaseBuilder(ctx, LibraryDatabase::class.java).allowMainThreadQueries().build(),
            Room.inMemoryDatabaseBuilder(ctx, DeviceDatabase::class.java).allowMainThreadQueries().build(), clock)
        assertThat(other.import(full)).isEqualTo(ImportResult(added = 3, merged = 0, skipped = 0))
        val imported = other.all()
        assertThat(imported.first { it.catalogId == c.id }.isFavorite).isTrue()
        assertThat(imported.first { it.catalogId == c.id }.totalActiveMs).isEqualTo(5000)
        assertThat(imported.first { it.source == EntrySource.USER_URL }.openMode).isEqualTo(OpenMode.CUSTOM_TAB)
        assertThat(imported.first { it.source == EntrySource.USER_URL }.webProfile).isNull()
        // Importing again merges instead of duplicating.
        assertThat(other.import(full)).isEqualTo(ImportResult(added = 0, merged = 3, skipped = 0))
    }

    @Test(expected = IllegalArgumentException::class)
    fun importRejectsForeignFiles() = runTest { repo.import("""{"hello":"world"}""") }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AchievementRepositoryTest {
    private val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val lib = Room.inMemoryDatabaseBuilder(ctx, LibraryDatabase::class.java).allowMainThreadQueries().build()
    private val dev = Room.inMemoryDatabaseBuilder(ctx, DeviceDatabase::class.java).allowMainThreadQueries().build()
    private val clock = Clock.fixed(Instant.parse("2026-12-21T12:00:00Z"), ZoneOffset.UTC)
    private val repo = LibraryRepository(lib, dev, clock)
    private val ach = AchievementRepository(lib, dev, clock) { ZoneOffset.UTC }
    private val catalog = Vectors.validCatalog().entries

    @After fun close() { lib.close(); dev.close() }

    @Test fun unlocksFromTablesOnceAndQueues() = runTest {
        assertThat(ach.evaluate(catalog)).isEmpty()
        val id = repo.ensureCatalog(catalog.first { it.web != null }, "de").id
        repo.recordSession(id, 120_000, "user", LaunchOrigin.CATALOG, SessionPrecision.EXACT, offline = true)
        repo.addLink("Eigenes", "https://example.org", OpenMode.PLAYER, "any", null)
        ach.markShortcutCreated()
        val fresh = ach.evaluate(catalog).map { it.id }
        assertThat(fresh).containsExactly("tg_first_play", "tg_offline", "tg_own_entry", "tg_shortcut")
        assertThat(ach.evaluate(catalog)).isEmpty()

        // Not signed in: nothing is lost.
        assertThat(ach.flush(object : AchievementSink { override suspend fun unlock(id: String) = false })).isEqualTo(0)
        val sent = mutableListOf<String>()
        assertThat(ach.flush(object : AchievementSink { override suspend fun unlock(id: String) = sent.add(id) })).isEqualTo(4)
        assertThat(ach.flush(object : AchievementSink { override suspend fun unlock(id: String) = sent.add(id) })).isEqualTo(0)
    }

    @Test fun androidStartCountsForFirstPlay() = runTest {
        repo.addApps(listOf("com.example.a" to "A"))
        repo.recordSession(repo.all().single().id, 0, "user", LaunchOrigin.LIBRARY, SessionPrecision.NONE)
        assertThat(ach.evaluate(catalog).map { it.id }).contains("tg_first_play")
    }

    @Test fun browserWindowDoesNotCount() = runTest {
        val r = repo.addLink("L", "https://example.org", OpenMode.CUSTOM_TAB, "any", null) as SaveResult.Saved
        repo.recordSession(r.id, 0, "user", LaunchOrigin.LIBRARY, SessionPrecision.NONE)
        assertThat(ach.evaluate(catalog).map { it.id }).containsExactly("tg_own_entry")
    }
}
