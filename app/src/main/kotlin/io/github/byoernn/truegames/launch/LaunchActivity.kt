package io.github.byoernn.truegames.launch

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.core.net.toUri
import androidx.lifecycle.lifecycleScope
import dagger.hilt.android.AndroidEntryPoint
import io.github.byoernn.truegames.BuildConfig
import io.github.byoernn.truegames.MainActivity
import io.github.byoernn.truegames.R
import io.github.byoernn.truegames.data.catalog.CatalogRepository
import io.github.byoernn.truegames.data.library.EntrySource
import io.github.byoernn.truegames.data.library.LaunchOrigin
import io.github.byoernn.truegames.data.library.LibraryEntry
import io.github.byoernn.truegames.data.library.LibraryRepository
import io.github.byoernn.truegames.data.library.LibraryState
import io.github.byoernn.truegames.data.library.LibraryType
import io.github.byoernn.truegames.data.library.OpenMode
import io.github.byoernn.truegames.data.library.SessionPrecision
import io.github.byoernn.truegames.data.parental.ParentalStore
import io.github.byoernn.truegames.library.LibrarySync
import io.github.byoernn.truegames.sync.Connectivity
import io.github.byoernn.truegames.model.CatalogEntry
import io.github.byoernn.truegames.model.EntryStatus
import io.github.byoernn.truegames.model.ParentalState
import io.github.byoernn.truegames.parental.ExternalOpener
import io.github.byoernn.truegames.parental.allows
import io.github.byoernn.truegames.player.PlayerContract
import io.github.byoernn.truegames.player.PlayerRequest
import io.github.byoernn.truegames.player.PlayerResult
import kotlinx.coroutines.launch
import java.net.URI
import javax.inject.Inject

/**
 * Invisible activity in the main process (spec 7.5). Every start goes through here, from the
 * catalog, the library, search or a home-screen shortcut (`truegames://play/{id}`): it resolves
 * the entry, adds catalog games to the library, starts the player / browser window / app and
 * records the session. (In mode B it would also decide about the clip; mode A shows no ads.)
 */
@AndroidEntryPoint
class LaunchActivity : ComponentActivity() {

    @Inject lateinit var catalog: CatalogRepository
    @Inject lateinit var library: LibraryRepository
    @Inject lateinit var parental: ParentalStore
    @Inject lateinit var connectivity: Connectivity

    private var origin = LaunchOrigin.CATALOG
    private var libraryId: String? = null
    private var startedOffline = false

    private val player = registerForActivityResult(PlayerContract()) { result -> onPlayerResult(result) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        origin = intent.getStringExtra(EXTRA_ORIGIN)?.let { runCatching { LaunchOrigin.valueOf(it) }.getOrNull() }
            ?: if (intent.data != null) LaunchOrigin.SHORTCUT else LaunchOrigin.CATALOG
        libraryId = savedInstanceState?.getString(STATE_LIBRARY_ID)
        startedOffline = savedInstanceState?.getBoolean(STATE_OFFLINE) ?: !connectivity.isOnline()
        if (savedInstanceState != null) return // waiting for the player result after recreation

        val raw = intent.getStringExtra(EXTRA_ID) ?: intent.data?.takeIf { it.scheme == "truegames" && it.host == "play" }?.lastPathSegment
        lifecycleScope.launch { start(raw) }
    }

    private fun diagnose(): Boolean = io.github.byoernn.truegames.ui.settings.DiagSettings.enabled(this)

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(STATE_LIBRARY_ID, libraryId)
        outState.putBoolean(STATE_OFFLINE, startedOffline)
    }

    private suspend fun start(raw: String?) {
        val state = catalog.state.value
        val blocked = state.config.blockedEntryIds
        val isLibraryId = raw != null && PREFIXES.any { raw.startsWith(it) }
        val catalogEntry: CatalogEntry?
        val entry: LibraryEntry?
        if (raw == null) {
            catalogEntry = null; entry = null
        } else if (isLibraryId) {
            val stored = library.byId(raw)?.takeIf { !it.pendingRemoval }
            catalogEntry = stored?.catalogId?.let { id -> state.catalog.entries.firstOrNull { it.id == id } }
            entry = stored?.takeIf { mayStart { p -> p.allows(it, catalogEntry?.ageRating?.usk) } }
        } else {
            catalogEntry = state.catalog.entries.firstOrNull { it.id == raw && it.status != EntryStatus.COMING_SOON }
            entry = catalogEntry?.takeIf { it.id !in blocked && mayStart { p -> p.allows(it) } }?.let { library.ensureCatalog(it, LibrarySync.lang()) }
        }

        val blockedNow = entry == null || entry.state == LibraryState.BLOCKED || (entry.catalogId != null && entry.catalogId in blocked)
        if (blockedNow) return unavailable(R.string.launch_unavailable)
        if (entry!!.state == LibraryState.REMOVED) toast(R.string.launch_removed_hint)
        libraryId = entry.id

        when {
            entry.type == LibraryType.ANDROID -> startApp(entry, catalogEntry)
            entry.source == EntrySource.CATALOG -> {
                val web = catalogEntry?.web ?: return unavailable(R.string.launch_unavailable)
                player.launch(PlayerRequest(
                    entryId = entry.id,
                    title = entry.title,
                    url = web.url,
                    allowedHosts = web.allowedHosts,
                    orientation = catalogEntry.orientation.name.lowercase(),
                    profile = library.profileFor(entry, web.storageProfile),
                    readProgress = catalogEntry.truegamesProgress,
                    reportEmail = BuildConfig.REPORT_EMAIL,
                    diagnose = diagnose(),
                ).withParentalRules())
            }
            else -> startLink(entry)
        }
    }

    /**
     * Parental mode: every start passes here, also shortcuts and deep links. The child gets the same message as for
     * any other unavailable game, without a hint at the parental mode.
     */
    private fun mayStart(rule: (ParentalState) -> Boolean): Boolean = rule(parental.state.value)

    /** The player keeps these rules; it ends when the epoch changes. */
    private fun PlayerRequest.withParentalRules(): PlayerRequest {
        val state = parental.state.value
        return copy(locked = state != ParentalState.Off, loginAllowed = (state as? ParentalState.Active)?.settings?.allowLogin == true,
            epoch = parental.epoch())
    }

    private suspend fun startLink(entry: LibraryEntry) {
        val url = entry.url ?: return unavailable(R.string.launch_unavailable)
        if (entry.openMode == OpenMode.CUSTOM_TAB || url.startsWith("http://")) {
            // Browser window: no play time, no clip (FR-6 AK).
            library.recordSession(entry.id, 0, "user", origin, SessionPrecision.NONE)
            try {
                ExternalOpener.customTab(this, url.toUri())
            } catch (_: ActivityNotFoundException) {
                toast(R.string.no_browser)
            }
            finish()
            return
        }
        val host = runCatching { URI(url).host }.getOrNull() ?: return unavailable(R.string.launch_unavailable)
        player.launch(PlayerRequest(
            entryId = entry.id,
            title = entry.title,
            url = url,
            allowedHosts = listOf(host),
            orientation = entry.orientation,
            profile = library.profileFor(entry, null),
            readProgress = false, // own links never deliver data (spec 19.3)
            reportEmail = "",
            diagnose = diagnose(),
        ).withParentalRules())
    }

    private suspend fun startApp(entry: LibraryEntry, catalogEntry: CatalogEntry?) {
        val pkg = entry.packageName ?: return unavailable(R.string.launch_unavailable)
        val launch = packageManager.getLaunchIntentForPackage(pkg)
        if (launch == null) {
            library.refreshInstalled { LibrarySync.isInstalled(this, it) }
            // Catalog titles: offer the Play Store; own apps: badge "Nicht installiert" (FR-5.6).
            val play = catalogEntry?.android?.playUrl
            if (play != null) runCatching { ExternalOpener.start(this, Intent(Intent.ACTION_VIEW, play.toUri())) } else toast(R.string.launch_not_installed)
            finish()
            return
        }
        library.recordSession(entry.id, 0, "user", origin, SessionPrecision.NONE)
        startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        finish()
    }

    private fun onPlayerResult(result: PlayerResult) {
        val id = libraryId ?: result.entryId
        if (id == null) { finish(); return }
        lifecycleScope.launch {
            val fresh = library.recordSession(id, result.activeMs, result.endReason.wire, origin, SessionPrecision.EXACT, result.progressJson, offline = startedOffline)
            if (fresh > 0) {
                val title = library.byId(id)?.title ?: ""
                Toast.makeText(this@LaunchActivity, resources.getQuantityString(R.plurals.new_achievements, fresh, fresh, title), Toast.LENGTH_LONG).show()
            }
            finish()
        }
    }

    private fun unavailable(message: Int) {
        // Unknown or blocked: open the app with a hint (spec 7.5).
        toast(message)
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
        finish()
    }

    private fun toast(message: Int) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()

    companion object {
        private const val EXTRA_ID = "id"
        private const val EXTRA_ORIGIN = "origin"
        private const val STATE_LIBRARY_ID = "libraryId"
        private const val STATE_OFFLINE = "offline"
        private val PREFIXES = listOf("cat-", LibraryRepository.URL_PREFIX, LibraryRepository.APP_PREFIX)

        /** [id] is a catalog id or a library id (cat-…, url-…, app-…). */
        fun intent(context: Context, id: String, origin: LaunchOrigin): Intent =
            Intent(context, LaunchActivity::class.java).putExtra(EXTRA_ID, id).putExtra(EXTRA_ORIGIN, origin.name)

        fun shortcutUri(id: String): Uri = Uri.parse("truegames://play/$id")
    }
}
