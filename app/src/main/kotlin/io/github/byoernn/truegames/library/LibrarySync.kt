package io.github.byoernn.truegames.library

import android.content.Context
import android.content.pm.PackageManager
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.byoernn.truegames.data.catalog.CatalogRepository
import io.github.byoernn.truegames.data.library.LibraryRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import io.github.byoernn.truegames.data.library.AchievementRepository
import kotlinx.coroutines.launch
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/** Keeps library states in step with the catalog and installed apps (main process only). */
@OptIn(FlowPreview::class)
@Singleton
class LibrarySync @Inject constructor(
    @ApplicationContext private val context: Context,
    private val catalog: CatalogRepository,
    private val library: LibraryRepository,
    private val achievements: AchievementRepository,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun start() {
        scope.launch {
            library.purgeRemoved() // undo window of the last run is over
            catalog.state.distinctUntilChanged { a, b -> a.catalog === b.catalog && a.config === b.config }.collect { s ->
                library.syncWithCatalog(s.catalog.entries, s.config.blockedEntryIds.toSet(), lang())
                refreshInstalled()
            }
        }
        // Every library change (new entry, finished session) re-evaluates the app achievements.
        scope.launch {
            PlayGames.init(context)
            library.entries.debounce(500).collect { evaluateAchievements() }
        }
    }

    suspend fun evaluateAchievements() {
        achievements.evaluate(catalog.state.value.catalog.entries)
        if (PlayGames.available(context)) achievements.flush(PlayGames.sink)
    }

    fun onShortcutCreated() { scope.launch { achievements.markShortcutCreated(); evaluateAchievements() } }

    /** MainActivity resumed: Play Games may be signed in now, send what is queued. */
    fun flushAsync() { scope.launch { if (PlayGames.available(context)) achievements.flush(PlayGames.sink) } }

    /** Called on start and from onResume (FR-5.6, FR-7.3). */
    fun refreshInstalledAsync() { scope.launch { refreshInstalled() } }

    private suspend fun refreshInstalled() = library.refreshInstalled { isInstalled(context, it) }

    companion object {
        fun lang() = if (Locale.getDefault().language == "en") "en" else "de"
        fun isInstalled(context: Context, pkg: String): Boolean =
            try { context.packageManager.getApplicationInfo(pkg, 0).enabled } catch (_: PackageManager.NameNotFoundException) { false }
    }
}
