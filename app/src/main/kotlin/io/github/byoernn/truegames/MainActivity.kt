package io.github.byoernn.truegames

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import dagger.hilt.android.AndroidEntryPoint
import io.github.byoernn.truegames.ui.TrueGamesRoot
import io.github.byoernn.truegames.ui.detail.openUrl
import io.github.byoernn.truegames.ui.theme.TrueGamesTheme

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            TrueGamesTheme {
                TrueGamesRoot(onPlay = { entry -> entry.web?.let { openUrl(this, it.url) } })
            }
        }
    }
}
