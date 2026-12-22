package io.github.byoernn.truegames.player

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Toast

/**
 * Receives the verified App Link from truegames-id (see [AuthLink]) and hands it to the running player.
 * Runs in process ":player" so it sees [PlayerActivity.activeEntryId]. Has no UI.
 */
class AuthCallbackActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val callback = AuthLink.parseCallback(intent?.dataString)
        val active = PlayerActivity.activeEntryId?.let { AuthLink.catalogIdOf(it) }
        val diag = PlayerActivity.activeDiag
        when {
            callback == null -> diag?.line("anmeldung", "Rücksprung ungültig, ignoriert")
            active == null || active != callback.client -> {
                diag?.line("anmeldung", "Rücksprung für ${callback.client}, aber offen ist ${active ?: "kein Katalogspiel"}")
                Toast.makeText(this, R.string.player_auth_no_game, Toast.LENGTH_LONG).show()
            }
            else -> {
                diag?.line("anmeldung", "Rücksprung empfangen für ${callback.client}")
                // Back to the player's task: closes the Custom Tab above it and delivers onNewIntent.
                startActivity(Intent(this, PlayerActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    .putExtra(PlayerActivity.EXTRA_AUTH_CLIENT, callback.client)
                    .putExtra(PlayerActivity.EXTRA_AUTH_CODE, callback.code)
                    .putExtra(PlayerActivity.EXTRA_AUTH_STATE, callback.state))
            }
        }
        finish()
    }
}
