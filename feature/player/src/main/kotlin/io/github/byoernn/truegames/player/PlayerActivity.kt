package io.github.byoernn.truegames.player

import android.os.Bundle
import androidx.activity.ComponentActivity

/**
 * Runs in its own process ":player" (see app manifest). Filled in M2:
 * hardened WebView, back handling, session result for LaunchActivity.
 */
class PlayerActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        finish()
    }
}
