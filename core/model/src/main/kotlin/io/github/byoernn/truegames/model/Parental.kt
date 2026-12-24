package io.github.byoernn.truegames.model

import kotlinx.serialization.Serializable

/** What the parents chose. Ids are library ids: `cat-<catalogId>`, `url-<uuid>`, `app-<uuid>`. */
@Serializable
data class ParentalSettings(
    /** Highest age level the child may play, see [ParentalPolicy.LEVELS]. */
    val maxAge: Int,
    /** Allowed one by one: a game above [maxAge], or an own link or app. */
    val allowedIds: Set<String> = emptySet(),
    /** Blocked one by one, although the age level would fit. Wins over [allowedIds]. */
    val blockedIds: Set<String> = emptySet(),
    /** Games may open the sign-in at truegames-id in a browser tab. Off: no way from a game to the browser. */
    val allowLogin: Boolean = false,
) {
    /** Allows or blocks one entry. Stores an exception only if the age level alone decides differently. */
    fun withChoice(libraryId: String, usk: Int?, allow: Boolean): ParentalSettings {
        val base = copy(allowedIds = allowedIds - libraryId, blockedIds = blockedIds - libraryId)
        return when {
            ParentalPolicy.allows(ParentalState.Active(base), libraryId, usk) == allow -> base
            allow -> base.copy(allowedIds = base.allowedIds + libraryId)
            else -> base.copy(blockedIds = base.blockedIds + libraryId)
        }
    }
}

sealed interface ParentalState {
    data object Off : ParentalState
    data class Active(val settings: ParentalSettings) : ParentalState
    /** The stored data exists but cannot be read. Nothing may be started: a broken file must not open the lock. */
    data object Damaged : ParentalState
}

/** Rules of the parental mode. Pure, and the only place that decides. In doubt the answer is no. */
object ParentalPolicy {
    val LEVELS = listOf(0, 6, 12, 16)

    private const val CATALOG_PREFIX = "cat-"

    /**
     * May this entry be shown and started?
     * @param libraryId library id; for a catalog game that is not in the library yet, `cat-<catalogId>`.
     * @param usk age rating from the signed catalog; null for own entries and for games no longer in the catalog.
     */
    fun allows(state: ParentalState, libraryId: String, usk: Int?): Boolean = when (state) {
        ParentalState.Off -> true
        ParentalState.Damaged -> false
        is ParentalState.Active -> with(state.settings) {
            when {
                libraryId in blockedIds -> false
                libraryId in allowedIds -> true
                // Own links and apps have no rating: only one by one.
                !libraryId.startsWith(CATALOG_PREFIX) -> false
                else -> usk != null && usk in 0..maxAge
            }
        }
    }
}
