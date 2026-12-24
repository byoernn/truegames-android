package io.github.byoernn.truegames

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import io.github.byoernn.truegames.ui.onboarding.OnboardingScreen
import io.github.byoernn.truegames.ui.onboarding.OnboardingState
import dagger.hilt.android.AndroidEntryPoint
import io.github.byoernn.truegames.launch.LaunchActivity
import io.github.byoernn.truegames.library.LibrarySync
import io.github.byoernn.truegames.library.PlayGames
import javax.inject.Inject
import io.github.byoernn.truegames.ui.TrueGamesRoot
import io.github.byoernn.truegames.ui.theme.TrueGamesTheme

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    /** Text from "Teilen" in a browser (FR-6.1); consumed once by the UI. */
    private val shared = mutableStateOf<String?>(null)

    @Inject lateinit var librarySync: LibrarySync
    @Inject lateinit var parental: io.github.byoernn.truegames.data.parental.ParentalStore

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) shared.value = sharedText(intent)
        setContent {
            TrueGamesTheme {
                var onboarded by rememberSaveable { mutableStateOf(OnboardingState.done(this)) }
                if (!onboarded) {
                    OnboardingScreen(onDone = { OnboardingState.markDone(this); onboarded = true })
                } else {
                    TrueGamesRoot(
                        onLaunch = { id, origin -> startActivity(LaunchActivity.intent(this, id, origin)) },
                        sharedText = shared.value,
                        onSharedConsumed = { shared.value = null },
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        PlayGames.attach(this)
        librarySync.flushAsync()
    }

    /** Leaving the app locks the parents' area again. */
    override fun onStop() {
        if (!isChangingConfigurations) parental.lock()
        super.onStop()
    }

    override fun onPause() {
        PlayGames.attach(null)
        super.onPause()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        sharedText(intent)?.let { shared.value = it }
    }

    private fun sharedText(intent: Intent?): String? =
        intent?.takeIf { it.action == Intent.ACTION_SEND && it.type?.startsWith("text/") == true }?.getStringExtra(Intent.EXTRA_TEXT)
}
