package io.github.byoernn.truegames.data

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import io.github.byoernn.truegames.data.catalog.CatalogJson
import io.github.byoernn.truegames.data.catalog.SignatureVerifier
import io.github.byoernn.truegames.data.config.AdSettings
import io.github.byoernn.truegames.data.config.RemoteConfig
import kotlinx.serialization.json.JsonObject
import org.junit.Test

class RemoteConfigTest {
    private val m = Vectors.manifest
    private val verifier = SignatureVerifier(m.publicKeys.config)

    @Test fun allConfigVectors() {
        for (c in m.cases.filter { it.file.startsWith("config-") }) {
            val r = RemoteConfig.evaluate(Vectors.bytes(c.file), Vectors.text(c.sig), verifier, c.storedVersion)
            assertWithMessage(c.file).that(r.reason.name).isEqualTo(c.expect)
            if (r is RemoteConfig.Result.Accepted) assertWithMessage(c.file).that(r.config.stricterThanCharter).isEqualTo(c.stricterThanCharter)
        }
    }

    @Test fun looserIsClampedToCharter() {
        val r = RemoteConfig.evaluate(Vectors.bytes("config-looser.json"), Vectors.text("config-looser.json.sig"), verifier, 5) as RemoteConfig.Result.Accepted
        assertThat(r.config.ads).isEqualTo(AdSettings.CHARTER)
        assertThat(r.config.blockedEntryIds).containsExactly("fx-blocked")
    }

    @Test fun invalidValuesFallBackToCharter() {
        val o = CatalogJson.parseToJsonElement("""{"configVersion":1,"ads":{"enabled":"ja","interstitial":{"maxPerDay":-5,"graceHours":1.5,"cooldownMinutes":"60"}}}""") as JsonObject
        assertThat(RemoteConfig.clamp(o).ads).isEqualTo(AdSettings.CHARTER)
    }

    @Test fun remoteCannotEnableWhatAppDisables() {
        val noAds = AdSettings.CHARTER.copy(enabled = false)
        val o = CatalogJson.parseToJsonElement("""{"configVersion":1,"ads":{"enabled":true}}""") as JsonObject
        assertThat(RemoteConfig.clamp(o, noAds).ads.enabled).isFalse()
    }
}
