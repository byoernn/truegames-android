package io.github.byoernn.truegames.launch

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import dagger.hilt.android.AndroidEntryPoint
import io.github.byoernn.truegames.BuildConfig
import io.github.byoernn.truegames.MainActivity
import io.github.byoernn.truegames.R
import io.github.byoernn.truegames.data.catalog.CatalogRepository
import io.github.byoernn.truegames.data.session.LaunchOrigin
import io.github.byoernn.truegames.data.session.SessionRecorder
import io.github.byoernn.truegames.model.CatalogEntry
import io.github.byoernn.truegames.model.EntryStatus
import io.github.byoernn.truegames.player.PlayerContract
import io.github.byoernn.truegames.player.PlayerRequest
import io.github.byoernn.truegames.player.PlayerResult
import java.util.Locale
import javax.inject.Inject

/**
 * Invisible activity in the main process (spec 7.5). Every player start goes through here:
 * it resolves the entry, starts PlayerActivity for a result, records the session and finishes.
 * (In mode B it would also decide about the clip; mode A shows no ads.)
 */
@AndroidEntryPoint
class LaunchActivity : ComponentActivity() {

    @Inject lateinit var catalog: CatalogRepository
    @Inject lateinit var sessions: SessionRecorder

    private var origin = LaunchOrigin.CATALOG

    private val player = registerForActivityResult(PlayerContract()) { result -> onResult(result) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        origin = intent.getStringExtra(EXTRA_ORIGIN)?.let { runCatching { LaunchOrigin.valueOf(it) }.getOrNull() }
            ?: if (intent.data != null) LaunchOrigin.SHORTCUT else LaunchOrigin.CATALOG
        if (savedInstanceState != null) return // waiting for the player result after recreation

        val entryId = intent.getStringExtra(EXTRA_ENTRY_ID) ?: intent.data?.takeIf { it.scheme == "truegames" && it.host == "play" }?.lastPathSegment
        val entry = entryId?.let(::resolve)
        if (entry == null) {
            // Unknown or blocked: open the library with a hint (spec 7.5).
            Toast.makeText(this, R.string.launch_unavailable, Toast.LENGTH_SHORT).show()
            startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
            finish()
            return
        }
        val web = entry.web!!
        val lang = if (Locale.getDefault().language == "en") "en" else "de"
        player.launch(
            PlayerRequest(
                entryId = entry.id,
                title = entry.title.get(lang),
                url = web.url,
                allowedHosts = web.allowedHosts,
                orientation = entry.orientation.name.lowercase(),
                profile = web.storageProfile,
                readProgress = entry.truegamesProgress,
                reportEmail = BuildConfig.REPORT_EMAIL,
            ),
        )
    }

    private fun resolve(id: String): CatalogEntry? {
        val state = catalog.state.value
        if (id in state.config.blockedEntryIds) return null
        return state.catalog.entries.firstOrNull { it.id == id && it.web != null && it.status != EntryStatus.COMING_SOON }
    }

    private fun onResult(result: PlayerResult) {
        val id = result.entryId ?: intent.getStringExtra(EXTRA_ENTRY_ID) ?: intent.data?.lastPathSegment
        if (id != null) {
            val outcome = sessions.record(id, result.activeMs, result.endReason.wire, origin, result.progressJson)
            if (outcome.newAchievements > 0) {
                val title = resolve(id)?.title?.get(if (Locale.getDefault().language == "en") "en" else "de") ?: id
                Toast.makeText(this, resources.getQuantityString(R.plurals.new_achievements, outcome.newAchievements, outcome.newAchievements, title), Toast.LENGTH_LONG).show()
            }
        }
        finish()
    }

    companion object {
        private const val EXTRA_ENTRY_ID = "entryId"
        private const val EXTRA_ORIGIN = "origin"

        fun intent(context: Context, entryId: String, origin: LaunchOrigin): Intent =
            Intent(context, LaunchActivity::class.java).putExtra(EXTRA_ENTRY_ID, entryId).putExtra(EXTRA_ORIGIN, origin.name)

        fun shortcutUri(entryId: String): Uri = Uri.parse("truegames://play/$entryId")
    }
}
