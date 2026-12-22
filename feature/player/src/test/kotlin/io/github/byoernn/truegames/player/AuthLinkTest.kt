package io.github.byoernn.truegames.player

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class AuthLinkTest {
    private val base = "https://truegames-id.byoernn.workers.dev/app/callback"

    @Test fun parsesValidCallback() {
        assertThat(AuthLink.parseCallback("$base?client=kaesekaestchen&code=Ab-9_x.~&state=s1"))
            .isEqualTo(AuthLink.Callback("kaesekaestchen", "Ab-9_x.~", "s1"))
    }

    @Test fun parameterOrderDoesNotMatter() {
        assertThat(AuthLink.parseCallback("$base?state=s&code=c&client=a-b")).isNotNull()
    }

    @Test fun rejectsEverythingElse() {
        listOf(
            null,
            "",
            "http://truegames-id.byoernn.workers.dev/app/callback?client=a&code=c&state=s",
            "https://evil.example/app/callback?client=a&code=c&state=s",
            "https://truegames-id.byoernn.workers.dev.evil.example/app/callback?client=a&code=c&state=s",
            "https://user@truegames-id.byoernn.workers.dev/app/callback?client=a&code=c&state=s",
            "https://truegames-id.byoernn.workers.dev:8443/app/callback?client=a&code=c&state=s",
            "$base/x?client=a&code=c&state=s",
            "$base?client=a&code=c",
            "$base?client=a&code=c&state=s&code=d",
            "$base?client=A&code=c&state=s",
            "$base?client=a&code=c%26x%3D1&state=s",
            "$base?client=a&code=c&state=" + "s".repeat(513),
            "$base?client=a&code=c'%3Balert(1)&state=s",
        ).forEach { assertThat(AuthLink.parseCallback(it)).isNull() }
    }

    @Test fun returnUrlReplacesFragmentOnEntryUrl() {
        assertThat(AuthLink.returnUrl("https://byoernn.github.io/kaesekaestchen/#/menu", "c1", "s1"))
            .isEqualTo("https://byoernn.github.io/kaesekaestchen/#/anmeldung?code=c1&state=s1")
    }

    @Test fun loginStartIsOnlyTheIdHost() {
        assertThat(AuthLink.isLoginStart("https://truegames-id.byoernn.workers.dev/login?app=1")).isTrue()
        assertThat(AuthLink.isLoginStart("http://truegames-id.byoernn.workers.dev/login")).isFalse()
        assertThat(AuthLink.isLoginStart("https://accounts.google.com/")).isFalse()
    }

    @Test fun gateAcceptsOnceForOwnEntryWithinWindow() {
        val gate = AuthGate(AuthLink.catalogIdOf("cat-kaesekaestchen"), windowMs = 1000)
        assertThat(gate.accept("kaesekaestchen", 0)).isEqualTo(AuthGate.Rejection.NOT_STARTED)
        gate.started(100)
        assertThat(gate.accept("querschlaeger", 200)).isEqualTo(AuthGate.Rejection.OTHER_GAME)
        assertThat(gate.accept("kaesekaestchen", 300)).isNull()
        assertThat(gate.accept("kaesekaestchen", 400)).isEqualTo(AuthGate.Rejection.NOT_STARTED)
        gate.started(1000)
        assertThat(gate.accept("kaesekaestchen", 2001)).isEqualTo(AuthGate.Rejection.EXPIRED)
    }

    @Test fun userAgentGetsTrueGamesMarkOnce() {
        val base = "Mozilla/5.0 (Linux; Android 15; wv) AppleWebKit/537.36 Chrome/159.0 Mobile Safari/537.36"
        val marked = AuthLink.markUserAgent(base, "0.4.1")
        assertThat(marked).isEqualTo("$base TrueGames/0.4.1")
        assertThat(AuthLink.markUserAgent(marked, "0.4.1")).isEqualTo(marked)
        assertThat(AuthLink.markUserAgent(base, "bad version!")).endsWith(" TrueGames/0")
    }

    @Test fun catalogIdComesFromLibraryEntry() {
        // Regression 0.4.1: the player runs with the library id, truegames-id sends the catalog id.
        assertThat(AuthLink.catalogIdOf("cat-kaesekaestchen")).isEqualTo("kaesekaestchen")
        assertThat(AuthLink.catalogIdOf("cat-stack-td")).isEqualTo("stack-td")
        assertThat(AuthLink.catalogIdOf("kaesekaestchen")).isNull()
        assertThat(AuthLink.catalogIdOf("url-1234")).isNull()
        assertThat(AuthLink.catalogIdOf("cat-")).isNull()
    }

    @Test fun gateRejectsNonCatalogEntries() {
        val gate = AuthGate(AuthLink.catalogIdOf("url-1234"))
        gate.started(0)
        assertThat(gate.accept("url-1234", 1)).isEqualTo(AuthGate.Rejection.NOT_CATALOG)
    }
}
