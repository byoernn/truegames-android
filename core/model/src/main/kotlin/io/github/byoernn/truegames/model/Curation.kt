package io.github.byoernn.truegames.model

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit

object Curation {
    const val SEAL_DAYS = 90L

    /** Seal "Keine Käufe" is shown only if the check is at most 90 whole days old (FR-3). */
    fun sealVisible(entry: CatalogEntry, now: Instant): Boolean {
        val checked = runCatching { LocalDate.parse(entry.iapCheckedAt) }.getOrNull() ?: return false
        val days = ChronoUnit.DAYS.between(checked.atStartOfDay().toInstant(ZoneOffset.UTC), now)
        return days in 0..SEAL_DAYS
    }

    fun isLaunchable(entry: CatalogEntry): Boolean =
        entry.status == EntryStatus.ACTIVE || entry.status == EntryStatus.UNDER_REVIEW || entry.status == EntryStatus.REMOVED
}
