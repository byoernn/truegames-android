package io.github.byoernn.truegames.model

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit

/** Discover screen content (FR-2). Pure so the rules are unit-tested without Android. */
data class DiscoverContent(
    val hero: CatalogEntry?,
    val rails: List<Rail>,
    val categories: List<Category>,
)

sealed interface RailKind {
    data object New : RailKind
    data object ShortOffline : RailKind
    data class InCategory(val category: Category) : RailKind
}

data class Rail(val kind: RailKind, val entries: List<CatalogEntry>)

object DiscoverBuilder {
    const val NEW_DAYS = 30L
    const val SHORT_MINUTES = 6

    /**
     * @param offline device has no network: offline-capable titles come first in every rail.
     * @param blocked ids from config.blockedEntryIds, hidden everywhere.
     * @param category selected category chip, or null for all.
     */
    fun build(
        catalog: Catalog,
        now: Instant,
        lang: String,
        offline: Boolean = false,
        blocked: Set<String> = emptySet(),
        category: String? = null,
    ): DiscoverContent {
        val visible = catalog.entries.filter {
            (it.status == EntryStatus.ACTIVE || it.status == EntryStatus.COMING_SOON) && it.id !in blocked
        }
        val active = visible.filter { it.status == EntryStatus.ACTIVE }
        val hero = active.firstOrNull { it.featured } ?: active.maxByOrNull { it.addedAt }

        fun order(list: List<CatalogEntry>) = if (offline) list.sortedByDescending { it.offline } else list

        val categories = catalog.categories.sortedBy { it.title.get(lang).lowercase() }
        val inScope = if (category == null) visible else visible.filter { category in it.categories }

        val rails = buildList {
            val newOnes = inScope
                .filter { daysSince(it.addedAt, now)?.let { d -> d in 0..NEW_DAYS } == true }
                .sortedByDescending { it.addedAt }
            add(Rail(RailKind.New, order(newOnes)))
            val short = inScope.filter { it.status == EntryStatus.ACTIVE && it.durationMin <= SHORT_MINUTES && it.offline }
            add(Rail(RailKind.ShortOffline, order(short)))
            categories.filter { category == null || it.id == category }.forEach { c ->
                add(Rail(RailKind.InCategory(c), order(visible.filter { c.id in it.categories }.sortedBy { it.title.get(lang).lowercase() })))
            }
        }
        return DiscoverContent(hero, rails, categories)
    }

    private fun daysSince(date: String, now: Instant): Long? = runCatching {
        ChronoUnit.DAYS.between(LocalDate.parse(date).atStartOfDay().toInstant(ZoneOffset.UTC), now)
    }.getOrNull()
}
