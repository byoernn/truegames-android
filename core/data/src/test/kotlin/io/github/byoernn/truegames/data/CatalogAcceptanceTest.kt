package io.github.byoernn.truegames.data

import com.google.common.truth.Truth.assertThat
import io.github.byoernn.truegames.data.catalog.CatalogAcceptance
import io.github.byoernn.truegames.data.catalog.CatalogAcceptance.Result
import io.github.byoernn.truegames.data.catalog.SignatureVerifier
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import java.time.Instant

/** DoD M1: same cases as truegames-catalog/test/client.test.mjs. */
@RunWith(Parameterized::class)
class CatalogAcceptanceTest(private val case: VectorCase) {

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun cases() = Vectors.manifest.cases.filter { it.file.startsWith("catalog-") && it.sig != null }
    }

    @Test
    fun vector() {
        val m = Vectors.manifest
        val r = CatalogAcceptance.evaluate(
            bytes = Vectors.bytes(case.file),
            signature = Vectors.text(case.sig),
            verifier = SignatureVerifier(m.publicKeys.catalog),
            storedVersion = case.storedVersion,
            now = Instant.parse(m.now),
        )
        assertThat(r.reason.name).isEqualTo(case.expect)
        if (r is Result.Accepted) assertThat(r.expired).isEqualTo(case.expired)
    }
}

class CatalogAcceptanceExtraTest {
    private val m = Vectors.manifest
    private val now = Instant.parse(m.now)

    @Test fun reserveKeyVerifiesAsSecondKey() {
        val r = CatalogAcceptance.evaluate(Vectors.bytes("catalog-reserve-key.json"), Vectors.text("catalog-reserve-key.json.sig"),
            SignatureVerifier(m.publicKeys.catalog), 0, now)
        assertThat((r as Result.Accepted).keyIndex).isEqualTo(1)
        val onlyActive = CatalogAcceptance.evaluate(Vectors.bytes("catalog-reserve-key.json"), Vectors.text("catalog-reserve-key.json.sig"),
            SignatureVerifier(m.publicKeys.catalog.take(1)), 0, now)
        assertThat(onlyActive.reason).isEqualTo(CatalogAcceptance.Reason.BAD_SIGNATURE)
    }

    @Test fun noKeysEmbedded_rejectsEverything() {
        val r = CatalogAcceptance.evaluate(Vectors.bytes("catalog-valid.json"), Vectors.text("catalog-valid.json.sig"), SignatureVerifier(emptyList()), 0, now)
        assertThat(r.reason).isEqualTo(CatalogAcceptance.Reason.BAD_SIGNATURE)
    }

    @Test fun missingOrGarbageSignature() {
        val v = SignatureVerifier(m.publicKeys.catalog)
        assertThat(CatalogAcceptance.evaluate(Vectors.bytes("catalog-valid.json"), null, v, 0, now).reason).isEqualTo(CatalogAcceptance.Reason.BAD_SIGNATURE)
        assertThat(CatalogAcceptance.evaluate(Vectors.bytes("catalog-valid.json"), "%%%", v, 0, now).reason).isEqualTo(CatalogAcceptance.Reason.BAD_SIGNATURE)
    }

    @Test fun parsedCatalogHasAllFixtureEntries() {
        val r = CatalogAcceptance.evaluate(Vectors.bytes("catalog-valid.json"), Vectors.text("catalog-valid.json.sig"), SignatureVerifier(m.publicKeys.catalog), 0, now) as Result.Accepted
        assertThat(r.catalog.entries.map { it.id }).contains("fx-no-en")
        val noEn = r.catalog.entries.first { it.id == "fx-no-en" }
        assertThat(noEn.title.get("en")).isEqualTo("Nur Deutsch")
        assertThat(r.catalog.entries.first { it.id == "fx-android" }.android?.packageName).isEqualTo("org.example.truegames.fixture")
    }

    @Test fun bundledFallbackParses() {
        val c = CatalogAcceptance.parseBundled(Vectors.bytes("catalog-fallback.json"))
        assertThat(c.catalogVersion).isEqualTo(0)
    }
}
