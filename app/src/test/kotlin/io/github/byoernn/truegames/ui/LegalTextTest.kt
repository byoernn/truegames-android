package io.github.byoernn.truegames.ui

import com.google.common.truth.Truth.assertThat
import io.github.byoernn.truegames.ui.legal.LegalDoc
import io.github.byoernn.truegames.ui.legal.LegalText
import org.junit.Test
import java.io.File

class LegalTextTest {
    private fun raw(doc: LegalDoc, lang: String) = File("src/main/assets/legal/${doc.file}.$lang.md")

    @Test fun everyDocumentExistsInGermanAndEnglish() {
        for (doc in LegalDoc.entries) for (lang in listOf("de", "en")) {
            assertWithMessage(doc, lang, raw(doc, lang).exists())
        }
    }

    @Test fun noPlaceholderSurvives() {
        for (doc in LegalDoc.entries) for (lang in listOf("de", "en")) {
            assertThat(LegalText.fill(raw(doc, lang).readText(), lang)).doesNotContain("{{")
        }
    }

    @Test fun privacyNamesWhatSpecRequires() {
        val de = raw(LegalDoc.PRIVACY, "de").readText()
        listOf("Safe Browsing", "Katalog", "Link hinzufügen", "Google Play Spiele", "6 Monaten", "Datensicherung", "App-Liste").forEach {
            assertThat(de).contains(it)
        }
    }

    private fun assertWithMessage(doc: LegalDoc, lang: String, ok: Boolean) =
        com.google.common.truth.Truth.assertWithMessage("${doc.file}.$lang.md").that(ok).isTrue()
}
