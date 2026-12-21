package io.github.byoernn.truegames.data.library

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class UrlInputTest {
    @Test fun extractsFirstUrlFromChromeShareText() {
        assertThat(UrlInput.extract("Schau mal: Querschläger https://byoernn.github.io/Querschlaeger/?ref=x, cool!"))
            .isEqualTo("https://byoernn.github.io/Querschlaeger/?ref=x")
    }

    @Test fun prependsHttps() {
        assertThat(UrlInput.extract("example.org/game")).isEqualTo("https://example.org/game")
        assertThat(UrlInput.extract("localhost:8080")).isEqualTo("https://localhost:8080")
        assertThat(UrlInput.extract("nur text")).isNull()
    }

    @Test fun checkFlagsHttpAndPrivateHosts() {
        val http = UrlInput.check("http://192.168.0.5:8000/") as UrlInput.Check.Ok
        assertThat(http.insecure).isTrue()
        assertThat(http.privateHost).isTrue()
        val ok = UrlInput.check("https://Example.org") as UrlInput.Check.Ok
        assertThat(ok.privateHost).isFalse()
        assertThat(UrlInput.check("javascript:alert(1)")).isEqualTo(UrlInput.Check.Invalid)
        assertThat(UrlInput.check("https://user:pw@example.org")).isEqualTo(UrlInput.Check.Invalid)
    }

    @Test fun keyIgnoresCaseSlashFragmentAndDefaultPort() {
        assertThat(UrlInput.key("HTTPS://Example.org:443/Game/#start")).isEqualTo(UrlInput.key("https://example.org/Game"))
        assertThat(UrlInput.key("https://example.org/a?x=1")).isNotEqualTo(UrlInput.key("https://example.org/a"))
    }

    @Test fun privateRanges() {
        assertThat(UrlInput.isPrivate("10.1.2.3")).isTrue()
        assertThat(UrlInput.isPrivate("172.20.0.1")).isTrue()
        assertThat(UrlInput.isPrivate("172.32.0.1")).isFalse()
        assertThat(UrlInput.isPrivate("printer.local")).isTrue()
        assertThat(UrlInput.isPrivate("8.8.8.8")).isFalse()
    }
}
