package io.github.byoernn.truegames.model

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.Instant

class DiscoverBuilderTest {
    private val now = Instant.parse("2026-12-21T10:00:00Z")

    private fun e(id: String, vararg cats: String, status: EntryStatus = EntryStatus.ACTIVE, featured: Boolean = false,
                  added: String = "2026-10-01", duration: Int = 5, offline: Boolean = true, title: String = id) = CatalogEntry(
        id = id, status = status, type = EntryType.PWA, title = LocText(title), description = LocText("d"),
        categories = cats.toList(), developer = Developer("x"), isOwnTitle = true, icon = "i", cover = "c",
        ageRating = AgeRating(0), durationMin = duration, offline = offline, iapCheckedAt = "2026-12-01",
        iapCheckedVersion = "1", featured = featured, addedAt = added, saveInfo = LocText("s"),
    )

    private val cats = listOf(Category("zz", LocText("Arcade")), Category("aa", LocText("Strategie")), Category("leer", LocText("Leer")))
    private fun catalog(vararg entries: CatalogEntry) = Catalog(1, 1, "", "", 1, cats, entries.toList())

    @Test fun featuredIsHero() {
        val d = DiscoverBuilder.build(catalog(e("a", "zz"), e("b", "zz", featured = true)), now, "de")
        assertThat(d.hero?.id).isEqualTo("b")
    }

    @Test fun withoutFeatured_newestIsHero() {
        val d = DiscoverBuilder.build(catalog(e("a", "zz", added = "2026-11-01"), e("b", "zz", added = "2026-12-01")), now, "de")
        assertThat(d.hero?.id).isEqualTo("b")
    }

    @Test fun comingSoonNeverHero_butListed() {
        val d = DiscoverBuilder.build(catalog(e("a", "zz", status = EntryStatus.COMING_SOON, featured = true, added = "2026-12-20")), now, "de")
        assertThat(d.hero).isNull()
        assertThat(d.rails.first { it.kind == RailKind.New }.entries.map { it.id }).containsExactly("a")
    }

    @Test fun removedUnderReviewAndBlockedAreHidden() {
        val d = DiscoverBuilder.build(catalog(
            e("r", "zz", status = EntryStatus.REMOVED), e("u", "zz", status = EntryStatus.UNDER_REVIEW), e("b", "zz"), e("ok", "zz"),
        ), now, "de", blocked = setOf("b"))
        assertThat(d.rails.flatMap { it.entries }.map { it.id }.toSet()).containsExactly("ok")
    }

    @Test fun newRail_last30Days_newestFirst() {
        val d = DiscoverBuilder.build(catalog(e("old", "zz", added = "2026-11-20"), e("new1", "zz", added = "2026-12-01"), e("new2", "zz", added = "2026-12-10")), now, "de")
        assertThat(d.rails.first { it.kind == RailKind.New }.entries.map { it.id }).containsExactly("new2", "new1").inOrder()
    }

    @Test fun shortOfflineRail() {
        val d = DiscoverBuilder.build(catalog(e("short", "zz", duration = 6), e("long", "zz", duration = 7), e("online", "zz", offline = false)), now, "de")
        assertThat(d.rails.first { it.kind == RailKind.ShortOffline }.entries.map { it.id }).containsExactly("short")
    }

    @Test fun categoriesAlphabeticalByTitle_emptyCategoryKept() {
        val d = DiscoverBuilder.build(catalog(e("a", "zz")), now, "de")
        assertThat(d.categories.map { it.id }).containsExactly("zz", "leer", "aa").inOrder()
        val empty = d.rails.first { (it.kind as? RailKind.InCategory)?.category?.id == "leer" }
        assertThat(empty.entries).isEmpty()
    }

    @Test fun offline_offlineTitlesFirst() {
        val d = DiscoverBuilder.build(catalog(e("a-online", "zz", offline = false), e("b-offline", "zz")), now, "de", offline = true)
        assertThat(d.rails.first { (it.kind as? RailKind.InCategory)?.category?.id == "zz" }.entries.map { it.id })
            .containsExactly("b-offline", "a-online").inOrder()
    }

    @Test fun railByKey() {
        val d = DiscoverBuilder.build(catalog(e("a", "zz"), e("b", "aa")), now, "de")
        assertThat(d.rails.map { it.kind.key }).containsNoDuplicates()
        assertThat(d.rails.map { d.rail(it.kind.key) }).isEqualTo(d.rails)
        assertThat(d.rail("cat:aa")?.entries?.map { it.id }).containsExactly("b")
        assertThat(d.rail("cat:weg")).isNull()
        assertThat(d.rail(null)).isNull()
    }

    @Test fun sealExpiresAfter90Days() {
        assertThat(Curation.sealVisible(e("a").copy(iapCheckedAt = "2026-09-22"), now)).isTrue()
        assertThat(Curation.sealVisible(e("a").copy(iapCheckedAt = "2026-09-21"), now)).isFalse()
        assertThat(Curation.sealVisible(e("a").copy(iapCheckedAt = "kaputt"), now)).isFalse()
    }

    @Test fun englishFallsBackToGerman() {
        assertThat(LocText("Nur Deutsch").get("en")).isEqualTo("Nur Deutsch")
        assertThat(LocText("Hallo", "Hello").get("en")).isEqualTo("Hello")
    }
}
