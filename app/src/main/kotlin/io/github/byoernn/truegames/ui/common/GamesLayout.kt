package io.github.byoernn.truegames.ui.common

import android.content.Context
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import io.github.byoernn.truegames.R

/** How a screen shows games. Each screen keeps its own choice on the device. */
enum class GamesLayout {
    TILES, LIST;

    fun save(context: Context, screen: Screen) = prefs(context, screen).edit().putString(KEY, name).apply()

    /** @property prefs name of the preferences file; changing it loses the saved choice. */
    enum class Screen(val prefs: String) { DISCOVER("discover"), LIBRARY("library") }

    companion object {
        private const val KEY = "layout"
        private fun prefs(context: Context, screen: Screen) = context.getSharedPreferences(screen.prefs, Context.MODE_PRIVATE)

        fun load(context: Context, screen: Screen): GamesLayout =
            prefs(context, screen).getString(KEY, null).let { saved -> entries.firstOrNull { it.name == saved } } ?: TILES
    }
}

/** Button that switches to the other view and shows its symbol. */
@Composable
fun LayoutSwitch(layout: GamesLayout, onLayout: (GamesLayout) -> Unit, modifier: Modifier = Modifier) {
    val other = if (layout == GamesLayout.TILES) GamesLayout.LIST else GamesLayout.TILES
    IconButton(onClick = { onLayout(other) }, modifier = modifier) {
        if (other == GamesLayout.LIST) Icon(Icons.AutoMirrored.Filled.List, stringResource(R.string.show_as_list))
        else Icon(painterResource(R.drawable.ic_tiles), stringResource(R.string.show_as_tiles))
    }
}
