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
) {
    /** The rail with this [RailKind.key]; null when it is unknown or has disappeared, for example through the parental mode. */
    fun rail(key: String?): Rail? = rails.firstOrNull { it.kind.key == key }
}

sealed interface RailKind {
    /** Stable id for the selection on the discover screen. */
    val key: String

    data object New : RailKind { override val key = "new" }
    data object ShortOffline : RailKind { override val key = "short" }
    data class InCategory(val category: Category) : RailKind { override val key = "cat:${category.id}" }
}

data class Rail(val kind: RailKind, val entries: List<CatalogEntry>)

object DiscoverBuilder {
    const val NEW_DAYS = 30L
    const val SHORT_MINUTES = 6

    /**
     * @param offline device has no network: offline-capable titles come first in every rail.
     * @param blocked ids from config.blockedEntryIds, hidden everywhere.
     */
    fun build(
        catalog: Catalog,
        now: Instant,
        lang: String,
        offline: Boolean = false,
        blocked: Set<String> = emptySet(),
    ): DiscoverContent {
        val visible = catalog.entries.filter {
            (it.status == EntryStatus.ACTIVE || it.status == EntryStatus.COMING_SOON) && it.id !in blocked
        }
        val active = visible.filter { it.status == EntryStatus.ACTIVE }
        val hero = active.firstOrNull { it.featured } ?: active.maxByOrNull { it.addedAt }

        fun order(list: List<CatalogEntry>) = if (offline) list.sortedByDescending { it.offline } else list

        val categories = catalog.categories.sortedBy { it.title.get(lang).lowercase() }

        val rails = buildList {
            val newOnes = visible
                .filter { daysSince(it.addedAt, now)?.let { d -> d in 0..NEW_DAYS } == true }
                .sortedByDescending { it.addedAt }
            add(Rail(RailKind.New, order(newOnes)))
            val short = visible.filter { it.status == EntryStatus.ACTIVE && it.durationMin <= SHORT_MINUTES && it.offline }
            add(Rail(RailKind.ShortOffline, order(short)))
            categories.forEach { c ->
                add(Rail(RailKind.InCategory(c), order(visible.filter { c.id in it.categories }.sortedBy { it.title.get(lang).lowercase() })))
            }
        }
        return DiscoverContent(hero, rails, categories)
    }

    private fun daysSince(date: String, now: Instant): Long? = runCatching {
        ChronoUnit.DAYS.between(LocalDate.parse(date).atStartOfDay().toInstant(ZoneOffset.UTC), now)
    }.getOrNull()
}
