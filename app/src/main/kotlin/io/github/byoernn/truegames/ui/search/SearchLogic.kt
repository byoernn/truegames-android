package io.github.byoernn.truegames.ui.search

import io.github.byoernn.truegames.data.library.LibraryEntry
import io.github.byoernn.truegames.model.CatalogEntry
import io.github.byoernn.truegames.model.EntryStatus
import java.text.Normalizer

/** FR-8: library + catalog, case and diacritics ignored, titles and (derived) tags, max 20 per group. */
object SearchLogic {
    const val GROUP_MAX = 20
    private val MARKS = Regex("\\p{Mn}+")

    fun fold(s: String): String = Normalizer.normalize(s.lowercase().replace("ß", "ss"), Normalizer.Form.NFD).replace(MARKS, "")

    fun derivedTags(e: CatalogEntry, lang: String): List<String> = buildList {
        addAll(e.tags.get(lang))
        if (e.offline) { add("offline"); add(if (lang == "en") "offline" else "Offline") }
        add(e.type.name.lowercase())
    }

    data class Result(val library: List<LibraryEntry>, val catalog: List<CatalogEntry>)

    fun search(query: String, library: List<LibraryEntry>, catalog: List<CatalogEntry>, blocked: Collection<String>, lang: String): Result {
        val q = fold(query.trim())
        if (q.isEmpty()) return Result(emptyList(), emptyList())
        val lib = library.filter { fold(it.title).contains(q) }.sortedBy { fold(it.title) }.take(GROUP_MAX)
        val inLibrary = lib.mapNotNull { it.catalogId }.toSet()
        val cat = catalog
            .filter { (it.status == EntryStatus.ACTIVE || it.status == EntryStatus.COMING_SOON) && it.id !in blocked && it.id !in inLibrary }
            .filter { e -> fold(e.title.get(lang)).contains(q) || fold(e.developer.name).contains(q) || derivedTags(e, lang).any { fold(it).contains(q) } }
            .sortedBy { fold(it.title.get(lang)) }
            .take(GROUP_MAX)
        return Result(lib, cat)
    }

    /** Empty state: the most frequent tags of the current data (FR-8.3). */
    fun suggestedTags(catalog: List<CatalogEntry>, lang: String, max: Int = 8): List<String> =
        catalog.filter { it.status == EntryStatus.ACTIVE }.flatMap { e -> derivedTags(e, lang).filter { it != e.type.name.lowercase() }.distinctBy(::fold) }
            .groupingBy { it }.eachCount().entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .map { it.key }.distinctBy(::fold).take(max)
}
