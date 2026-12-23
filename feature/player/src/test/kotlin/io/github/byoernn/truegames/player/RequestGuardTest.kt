package io.github.byoernn.truegames.player

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RequestGuardTest {
    private val hosts = listOf("spiel.example.org")
    private val game = RequestGuard(hosts, strict = true)
    private val link = RequestGuard(hosts, strict = false)

    @Test fun ownHostIsAllowed() {
        for (main in listOf(true, false)) {
            assertThat(game.allows("https://spiel.example.org/api?x=1", main)).isTrue()
            assertThat(game.allows("https://Spiel.Example.org/", main)).isTrue()
        }
    }

    @Test fun gameReachesNoForeignHost() {
        for (main in listOf(true, false)) for (url in listOf(
            "https://www.google.com/", "https://evil.spiel.example.org/", "https://spiel.example.org.evil.com/",
            "https://spiel.example.org@evil.com/", "http://spiel.example.org/", "file:///sdcard/x", "content://x/y", "", "%%%",
        )) assertThat(game.allows(url, main)).isFalse()
    }

    @Test fun contentCreatedByThePageIsAllowed() {
        for (url in listOf("data:image/png;base64,AAAA", "blob:https://spiel.example.org/1", "about:srcdoc"))
            assertThat(game.allows(url, mainFrame = false)).isTrue()
    }

    @Test fun ownLinkMayLoadForeignResourcesButNotForeignPages() {
        assertThat(link.allows("https://cdn.example.net/lib.js", mainFrame = false)).isTrue()
        assertThat(link.allows("https://cdn.example.net/", mainFrame = true)).isFalse()
        assertThat(link.allows("http://spiel.example.org/", mainFrame = true)).isFalse()
        assertThat(link.allows("file:///sdcard/x", mainFrame = false)).isFalse()
    }

    @Test fun foreignPageMustBeLeft() {
        for (g in listOf(game, link)) {
            assertThat(g.pageAllowed("https://spiel.example.org/#/info")).isTrue()
            assertThat(g.pageAllowed("about:blank")).isTrue()
            assertThat(g.pageAllowed("chrome-error://chromewebdata/")).isTrue()
            assertThat(g.pageAllowed("https://www.google.com/")).isFalse()
            assertThat(g.pageAllowed("http://spiel.example.org/")).isFalse()
        }
    }

    @Test fun blockedAnswerIsEmpty() {
        val r = RequestGuard.blocked()
        assertThat(r.statusCode).isEqualTo(403)
        assertThat(r.data.read()).isEqualTo(-1)
    }
}
