package io.github.byoernn.truegames.ui.discover

import kotlin.math.floor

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
