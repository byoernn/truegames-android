package io.github.byoernn.truegames.ui.discover

import android.content.Context
import kotlin.math.floor

/** How the discover screen shows games. The choice stays on the device. */
enum class DiscoverLayout {
    TILES, LIST;

    fun save(context: Context) = prefs(context).edit().putString(KEY, name).apply()

    companion object {
        private const val KEY = "layout"
        private fun prefs(context: Context) = context.getSharedPreferences("discover", Context.MODE_PRIVATE)

        fun load(context: Context): DiscoverLayout = prefs(context).getString(KEY, null).let { saved -> entries.firstOrNull { it.name == saved } } ?: TILES
    }
}

/** Card sizes in dp, computed from the screen width. */
object DiscoverSizes {
    const val MARGIN = 16f
    const val GAP = 12f
    /** Visible part of the card at the right edge: it shows that the row goes on. */
    const val PEEK = 0.35f
    private const val MIN_CARD = 132f

    /**
     * Card width for a horizontal row: whole cards plus [PEEK] of the next one fill the screen.
     * A fixed width can end exactly at the edge and then hides that more follows.
     */
    fun railCardWidth(screen: Float, fontScale: Float): Float {
        val usable = screen - MARGIN
        val min = MIN_CARD * fontScale
        val whole = floor((usable - PEEK * min) / (min + GAP)).coerceAtLeast(1f)
        return (usable - whole * GAP) / (whole + PEEK)
    }

    /** Columns for a section shown in full; wider cards with large fonts. */
    fun gridColumns(screen: Float, fontScale: Float): Int =
        floor((screen - 2 * MARGIN + GAP) / (MIN_CARD * fontScale + GAP)).toInt().coerceAtLeast(1)
}
