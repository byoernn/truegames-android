package io.github.byoernn.truegames.player

import android.app.Activity
import android.content.Context
import android.content.Intent
import androidx.activity.result.contract.ActivityResultContract
import java.io.File

/** What the main process hands to the player. */
data class PlayerRequest(
    val entryId: String,
    val title: String,
    val url: String,
    val allowedHosts: List<String>,
    /** "portrait" | "landscape" | "any" */
    val orientation: String,
    /** MULTI_PROFILE name, e.g. entry-querschlaeger; fixed per entry (spec 7.6). */
    val profile: String,
    /** Catalog flag truegamesProgress: read localStorage['truegames.progress'] (spec 19.3). */
    val readProgress: Boolean,
    /** Address for "Melden"; empty hides the menu item. */
    val reportEmail: String = "",
    /** Diagnose mode: log WebView events to DiagLog. */
    val diagnose: Boolean = false,
    /** Parental mode: the game cannot open a browser or another app. */
    val locked: Boolean = false,
    /** With [locked]: the sign-in at truegames-id may still open a browser tab. */
    val loginAllowed: Boolean = false,
    /** Content of [PlayerContract.epochFile] at the start. If it changes, the parents changed the rules and the game ends. */
    val epoch: String = "",
)

/** What the player reports back. Missing result (process killed) = KILLED, no time. */
data class PlayerResult(
    val entryId: String?,
    val activeMs: Long,
    val endReason: EndReason,
    val progressJson: String?,
)

class PlayerContract : ActivityResultContract<PlayerRequest, PlayerResult>() {
    override fun createIntent(context: Context, input: PlayerRequest): Intent =
        Intent(context, PlayerActivity::class.java)
            .putExtra(EXTRA_ENTRY_ID, input.entryId)
            .putExtra(EXTRA_TITLE, input.title)
            .putExtra(EXTRA_URL, input.url)
            .putExtra(EXTRA_HOSTS, input.allowedHosts.toTypedArray())
            .putExtra(EXTRA_ORIENTATION, input.orientation)
            .putExtra(EXTRA_PROFILE, input.profile)
            .putExtra(EXTRA_READ_PROGRESS, input.readProgress)
            .putExtra(EXTRA_REPORT_EMAIL, input.reportEmail)
            .putExtra(EXTRA_DIAGNOSE, input.diagnose)
            .putExtra(EXTRA_LOCKED, input.locked)
            .putExtra(EXTRA_LOGIN_ALLOWED, input.loginAllowed)
            .putExtra(EXTRA_EPOCH, input.epoch)

    override fun parseResult(resultCode: Int, intent: Intent?): PlayerResult {
        if (resultCode != Activity.RESULT_OK || intent == null) return PlayerResult(null, 0, EndReason.KILLED, null)
        val reason = EndReason.entries.firstOrNull { it.wire == intent.getStringExtra(RESULT_END_REASON) } ?: EndReason.KILLED
        return PlayerResult(
            entryId = intent.getStringExtra(RESULT_ENTRY_ID),
            activeMs = intent.getLongExtra(RESULT_ACTIVE_MS, 0),
            endReason = reason,
            progressJson = intent.getStringExtra(RESULT_PROGRESS),
        )
    }

    companion object {
        const val EXTRA_ENTRY_ID = "entryId"
        const val EXTRA_TITLE = "title"
        const val EXTRA_URL = "url"
        const val EXTRA_HOSTS = "allowedHosts"
        const val EXTRA_ORIENTATION = "orientation"
        const val EXTRA_PROFILE = "profile"
        const val EXTRA_READ_PROGRESS = "readProgress"
        const val EXTRA_REPORT_EMAIL = "reportEmail"
        const val EXTRA_DIAGNOSE = "diagnose"
        const val EXTRA_LOCKED = "locked"
        const val EXTRA_LOGIN_ALLOWED = "loginAllowed"
        const val EXTRA_EPOCH = "epoch"

        /** Written by the main process, read by the player process. */
        fun epochFile(context: Context) = File(context.filesDir, "parental/epoch")

        const val RESULT_ENTRY_ID = "entryId"
        const val RESULT_ACTIVE_MS = "activeMs"
        const val RESULT_END_REASON = "endReason"
        const val RESULT_PROGRESS = "progress"
    }
}
