package io.github.byoernn.truegames.data.library

import io.github.byoernn.truegames.model.CatalogEntry
import io.github.byoernn.truegames.model.EntryStatus
import io.github.byoernn.truegames.model.EntryType
import io.github.byoernn.truegames.model.ProgressFile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.Clock
import java.time.Instant
import java.util.UUID

enum class LaunchOrigin { CATALOG, LIBRARY, SEARCH, SHORTCUT }

/** Result of adding or editing an own entry. */
sealed interface SaveResult {
    data class Saved(val id: String) : SaveResult
    data class Duplicate(val existingId: String) : SaveResult
    data object InvalidUrl : SaveResult
    data object InvalidName : SaveResult
}

data class ImportResult(val added: Int, val merged: Int, val skipped: Int)

class LibraryRepository(
    private val library: LibraryDatabase,
    private val device: DeviceDatabase,
    private val clock: Clock = Clock.systemUTC(),
) {
    val libraryDb: LibraryDatabase get() = library
    val deviceDb: DeviceDatabase get() = device
    private val entriesDao get() = library.entries()
    private val appsDao get() = device.entries()
    private val sessions get() = library.sessions()
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; prettyPrint = true }

    private fun daoFor(id: String) = if (id.startsWith(APP_PREFIX)) appsDao else entriesDao
    private fun now() = clock.millis()

    val entries: Flow<List<LibraryEntry>> = combine(entriesDao.observeEntries(), appsDao.observeEntries()) { a, b -> a + b }
    val progress: Flow<Map<String, GameProgressRow>> = combine(sessions.observeProgress(), entries) { p, _ -> p.associateBy { it.entryId } }

    suspend fun all(): List<LibraryEntry> = entriesDao.entries() + appsDao.entries()
    suspend fun byId(id: String): LibraryEntry? = daoFor(id).byId(id)

    // ---- catalog entries (FR-5.4) ----

    /** Starting a catalog game adds it automatically. Returns the library id. */
    suspend fun ensureCatalog(entry: CatalogEntry, lang: String): LibraryEntry {
        entriesDao.byCatalogId(entry.id)?.let { existing ->
            if (existing.pendingRemoval) entriesDao.setPendingRemoval(existing.id, false)
            return existing.copy(pendingRemoval = false)
        }
        val e = LibraryEntry(
            id = catalogKey(entry.id),
            catalogId = entry.id,
            source = EntrySource.CATALOG,
            type = when (entry.type) { EntryType.WEB -> LibraryType.WEB; EntryType.PWA -> LibraryType.PWA; EntryType.ANDROID -> LibraryType.ANDROID },
            title = entry.title.get(lang),
            iconUri = entry.icon,
            url = entry.web?.url,
            packageName = entry.android?.packageName,
            orientation = entry.orientation.name.lowercase(),
            addedAt = now(),
        )
        entriesDao.insert(e)
        return e
    }

    suspend fun toggleWatchlist(entry: CatalogEntry, lang: String) {
        val e = ensureCatalog(entry, lang)
        entriesDao.update(e.copy(isWatchlisted = !e.isWatchlisted))
    }

    /** Applies catalog changes: titles, removed (still startable) and blocked (not startable). */
    suspend fun syncWithCatalog(catalog: List<CatalogEntry>, blocked: Set<String>, lang: String) {
        val byId = catalog.associateBy { it.id }
        entriesDao.entries().filter { it.source == EntrySource.CATALOG }.forEach { e ->
            val c = byId[e.catalogId]
            val state = when {
                e.catalogId in blocked -> LibraryState.BLOCKED
                c == null || c.status == EntryStatus.REMOVED -> LibraryState.REMOVED
                e.state == LibraryState.NOT_INSTALLED || e.state == LibraryState.UNREACHABLE -> e.state
                else -> LibraryState.OK
            }
            val updated = e.copy(
                state = state,
                title = c?.title?.get(lang) ?: e.title,
                iconUri = c?.icon ?: e.iconUri,
                url = c?.web?.url ?: e.url,
                orientation = c?.orientation?.name?.lowercase() ?: e.orientation,
            )
            if (updated != e) entriesDao.update(updated)
        }
    }

    // ---- own entries (FR-6, FR-7, FR-5a) ----

    suspend fun findByUrl(url: String): LibraryEntry? {
        val key = UrlInput.key(url)
        return entriesDao.entries().firstOrNull { it.url != null && UrlInput.key(it.url) == key }
    }

    suspend fun addLink(name: String, url: String, openMode: OpenMode, orientation: String, iconUri: String?, type: LibraryType = LibraryType.WEB): SaveResult {
        val check = UrlInput.check(url) as? UrlInput.Check.Ok ?: return SaveResult.InvalidUrl
        val title = name.trim()
        if (title.isEmpty() || title.length > MAX_NAME) return SaveResult.InvalidName
        findByUrl(check.url)?.let { return SaveResult.Duplicate(it.id) }
        val e = LibraryEntry(
            id = URL_PREFIX + UUID.randomUUID(),
            source = EntrySource.USER_URL,
            type = type,
            title = title,
            iconUri = iconUri,
            url = check.url,
            // http:// only in the browser window (FR-6.6)
            openMode = if (check.insecure) OpenMode.CUSTOM_TAB else openMode,
            orientation = orientation,
            addedAt = now(),
        )
        entriesDao.insert(e)
        return SaveResult.Saved(e.id)
    }

    suspend fun updateLink(id: String, name: String, url: String, openMode: OpenMode, orientation: String, iconUri: String?): SaveResult {
        val e = entriesDao.byId(id) ?: return SaveResult.InvalidUrl
        val title = name.trim()
        if (title.isEmpty() || title.length > MAX_NAME) return SaveResult.InvalidName
        val check = UrlInput.check(url) as? UrlInput.Check.Ok ?: return SaveResult.InvalidUrl
        findByUrl(check.url)?.takeIf { it.id != id }?.let { return SaveResult.Duplicate(it.id) }
        // URL change keeps webProfile (FR-5a.2).
        entriesDao.update(e.copy(title = title, url = check.url, openMode = if (check.insecure) OpenMode.CUSTOM_TAB else openMode,
            orientation = orientation, iconUri = iconUri ?: e.iconUri, state = LibraryState.OK))
        return SaveResult.Saved(id)
    }

    suspend fun rename(id: String, name: String): SaveResult {
        val title = name.trim()
        if (title.isEmpty() || title.length > MAX_NAME) return SaveResult.InvalidName
        val dao = daoFor(id)
        val e = dao.byId(id) ?: return SaveResult.InvalidName
        dao.update(e.copy(title = title))
        return SaveResult.Saved(id)
    }

    suspend fun installedPackages(): Set<String> = (appsDao.entries().mapNotNull { it.packageName }).toSet()

    /** Adds launchable apps (multi-select, FR-7). Already added packages are skipped. */
    suspend fun addApps(apps: List<Pair<String, String>>): Int {
        val existing = installedPackages()
        var added = 0
        apps.filter { it.first !in existing }.distinctBy { it.first }.forEach { (pkg, label) ->
            appsDao.insert(LibraryEntry(id = APP_PREFIX + UUID.randomUUID(), source = EntrySource.USER_APP, type = LibraryType.ANDROID,
                title = label.take(MAX_NAME), packageName = pkg, addedAt = now()))
            added++
        }
        return added
    }

    /** onResume check (FR-5.6/FR-7.3) for own apps and catalog Android titles. */
    suspend fun refreshInstalled(isInstalled: (String) -> Boolean) {
        for (dao in listOf(appsDao, entriesDao)) {
            dao.entries().filter { it.type == LibraryType.ANDROID && it.packageName != null }.forEach { e ->
                val installed = isInstalled(e.packageName!!)
                val state = when {
                    e.state == LibraryState.BLOCKED || e.state == LibraryState.REMOVED -> e.state
                    installed -> LibraryState.OK
                    else -> LibraryState.NOT_INSTALLED
                }
                if (state != e.state) dao.update(e.copy(state = state))
            }
        }
    }

    // ---- card actions (FR-5.3) ----

    suspend fun setFavorite(id: String, favorite: Boolean) {
        val dao = daoFor(id); dao.byId(id)?.let { dao.update(it.copy(isFavorite = favorite)) }
    }

    suspend fun remove(id: String) = daoFor(id).setPendingRemoval(id, true)
    suspend fun undoRemove(id: String) = daoFor(id).setPendingRemoval(id, false)

    /** Final delete after the undo window; also removes sessions and progress of those entries. */
    suspend fun purgeRemoved() {
        val ids = entriesDao.pendingRemovalIds() + appsDao.pendingRemovalIds()
        if (ids.isEmpty()) return
        sessions.deleteSessions(ids); sessions.deleteProgress(ids)
        entriesDao.purgeRemoved(); appsDao.purgeRemoved()
    }

    suspend fun markUnreachable(id: String) {
        entriesDao.byId(id)?.takeIf { it.state == LibraryState.OK }?.let { entriesDao.update(it.copy(state = LibraryState.UNREACHABLE)) }
    }

    /** Fixes the WebView profile on first start and never changes it afterwards (spec 7.6). */
    suspend fun profileFor(e: LibraryEntry, catalogProfile: String?): String {
        e.webProfile?.let { return it }
        val profile = when (e.source) {
            EntrySource.CATALOG -> catalogProfile ?: "default"
            else -> "user"
        }
        entriesDao.update(e.copy(webProfile = profile))
        return profile
    }

    // ---- sessions and progress (spec 7.5, 19.3) ----

    /**
     * Records one start. `killed` counts no time; Android starts and browser-window starts have
     * precision NONE. Returns how many achievements are new compared with the last valid file.
     */
    suspend fun recordSession(id: String, activeMs: Long, endReason: String, origin: LaunchOrigin, precision: SessionPrecision, progressJson: String? = null, offline: Boolean = false): Int {
        val at = now()
        val ms = if (endReason == "killed" || precision == SessionPrecision.NONE) 0 else activeMs.coerceAtLeast(0)
        sessions.insertSession(PlaySession(entryId = id, startedAt = at - ms, activeMs = ms, endReason = endReason, precision = precision, origin = origin.name, offline = offline))
        val dao = daoFor(id)
        dao.byId(id)?.let { dao.update(it.copy(lastPlayedAt = at, totalActiveMs = it.totalActiveMs + ms, launchCount = it.launchCount + 1,
            state = if (endReason == "load_error" && it.source == EntrySource.USER_URL) LibraryState.UNREACHABLE
                    else if (it.state == LibraryState.UNREACHABLE) LibraryState.OK else it.state)) }

        val nowI = Instant.ofEpochMilli(at)
        val parsed = ProgressFile.parse(progressJson, nowI) ?: return 0
        val before = sessions.progress(id)?.let { ProgressFile.parse(it.json, nowI) }
        sessions.upsertProgress(GameProgressRow(id, parsed.rawJson, parsed.unlocked, parsed.total, at))
        return ProgressFile.newlyUnlocked(before, parsed).size
    }

    suspend fun sessionsOf(id: String) = sessions.sessions(id)

    // ---- export / import (FR-11.3) ----

    @Serializable
    data class ExportEntry(
        val catalogId: String? = null,
        val source: EntrySource,
        val type: LibraryType,
        val title: String,
        val url: String? = null,
        val packageName: String? = null,
        val openMode: OpenMode = OpenMode.PLAYER,
        val orientation: String = "any",
        val isFavorite: Boolean = false,
        val isWatchlisted: Boolean = false,
        val addedAt: Long,
        val lastPlayedAt: Long? = null,
        val totalActiveMs: Long = 0,
        val launchCount: Int = 0,
    )

    @Serializable
    data class ExportFile(val formatVersion: Int, val exportedAt: String, val entries: List<ExportEntry>)

    /** No game data, no WebView profile internals; Android entries only if asked for. */
    suspend fun export(includeApps: Boolean): String {
        val list = all().filter { includeApps || it.source != EntrySource.USER_APP }.sortedBy { it.addedAt }.map {
            ExportEntry(it.catalogId, it.source, it.type, it.title, if (it.source == EntrySource.CATALOG) null else it.url,
                if (it.source == EntrySource.USER_APP) it.packageName else null, it.openMode, it.orientation,
                it.isFavorite, it.isWatchlisted, it.addedAt, it.lastPlayedAt, it.totalActiveMs, it.launchCount)
        }
        return json.encodeToString(ExportFile.serializer(), ExportFile(FORMAT_VERSION, Instant.ofEpochMilli(now()).toString(), list))
    }

    /** Merges by catalog id, URL or package name. Throws IllegalArgumentException for foreign files. */
    suspend fun import(text: String): ImportResult {
        val file = runCatching { json.decodeFromString(ExportFile.serializer(), text) }.getOrElse { throw IllegalArgumentException("not an export", it) }
        require(file.formatVersion == FORMAT_VERSION) { "formatVersion ${file.formatVersion}" }
        var added = 0; var merged = 0; var skipped = 0
        val current = all()
        for (x in file.entries) {
            val match = current.firstOrNull { e ->
                (x.catalogId != null && e.catalogId == x.catalogId) ||
                    (x.source == EntrySource.USER_URL && x.url != null && e.url != null && UrlInput.key(e.url) == UrlInput.key(x.url)) ||
                    (x.source == EntrySource.USER_APP && x.packageName != null && e.packageName == x.packageName)
            }
            if (match != null) {
                daoFor(match.id).update(match.copy(
                    isFavorite = match.isFavorite || x.isFavorite,
                    isWatchlisted = match.isWatchlisted || x.isWatchlisted,
                    lastPlayedAt = listOfNotNull(match.lastPlayedAt, x.lastPlayedAt).maxOrNull(),
                    totalActiveMs = maxOf(match.totalActiveMs, x.totalActiveMs),
                    launchCount = maxOf(match.launchCount, x.launchCount),
                ))
                merged++
                continue
            }
            val id = when (x.source) {
                EntrySource.CATALOG -> x.catalogId?.let(::catalogKey)
                EntrySource.USER_URL -> x.url?.takeIf { UrlInput.check(it) is UrlInput.Check.Ok }?.let { URL_PREFIX + UUID.randomUUID() }
                EntrySource.USER_APP -> x.packageName?.let { APP_PREFIX + UUID.randomUUID() }
            }
            val title = x.title.trim().take(MAX_NAME)
            if (id == null || title.isEmpty()) { skipped++; continue }
            val e = LibraryEntry(id = id, catalogId = x.catalogId.takeIf { x.source == EntrySource.CATALOG }, source = x.source, type = x.type,
                title = title, url = x.url.takeIf { x.source == EntrySource.USER_URL }, packageName = x.packageName.takeIf { x.source == EntrySource.USER_APP },
                openMode = if (x.url?.startsWith("http://") == true) OpenMode.CUSTOM_TAB else x.openMode, orientation = x.orientation,
                isFavorite = x.isFavorite, isWatchlisted = x.isWatchlisted, addedAt = x.addedAt, lastPlayedAt = x.lastPlayedAt,
                totalActiveMs = x.totalActiveMs, launchCount = x.launchCount,
                state = if (x.source == EntrySource.USER_APP) LibraryState.NOT_INSTALLED else LibraryState.OK)
            daoFor(id).insert(e)
            added++
        }
        return ImportResult(added, merged, skipped)
    }

    companion object {
        const val FORMAT_VERSION = 1
        const val MAX_NAME = 40
        const val URL_PREFIX = "url-"
        const val APP_PREFIX = "app-"
        fun catalogKey(catalogId: String) = "cat-$catalogId"
    }
}
