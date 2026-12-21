package io.github.byoernn.truegames.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Accent = Color(0xFF3DDC97)

private val Dark = darkColorScheme(
    primary = Accent,
    onPrimary = Color(0xFF00210F),
    background = Color(0xFF0E1116),
    surface = Color(0xFF151A21),
    surfaceVariant = Color(0xFF1E252E),
)

private val Light = lightColorScheme(
    primary = Color(0xFF006C46),
    onPrimary = Color.White,
)

@Composable
fun TrueGamesTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (dark) Dark else Light, content = content)
}
