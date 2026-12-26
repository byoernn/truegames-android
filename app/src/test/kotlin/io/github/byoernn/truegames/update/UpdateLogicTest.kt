package io.github.byoernn.truegames.update

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class) // org.json is an Android class
class UpdateLogicTest {
    private fun release(tag: String, vararg assets: Pair<String, String>, prerelease: Boolean = false) = """
        {"tag_name":"$tag","prerelease":$prerelease,"draft":false,
         "html_url":"https://github.com/byoernn/truegames-android/releases/tag/$tag","body":"Neu",
         "assets":[${assets.joinToString(",") { (n, u) -> """{"name":"$n","browser_download_url":"$u"}""" }}]}
    """.trimIndent()

    @Test fun compares_versions_numerically() {
        assertThat(UpdateLogic.isNewer("v0.10.0", "0.9.9")).isTrue()
        assertThat(UpdateLogic.isNewer("v1.0.0", "0.99.99")).isTrue()
        assertThat(UpdateLogic.isNewer("v0.2.0", "0.2.0")).isFalse()
        assertThat(UpdateLogic.isNewer("v0.1.9", "0.2.0")).isFalse()
    }

    @Test fun ignores_build_suffixes_and_garbage() {
        assertThat(UpdateLogic.isNewer("v0.2.1", "0.2.0-beta")).isTrue()
        assertThat(UpdateLogic.isNewer("v0.2.0", "0.2.0-debug")).isFalse()
        assertThat(UpdateLogic.isNewer("latest", "0.2.0")).isFalse()
        assertThat(UpdateLogic.isNewer("v0.3", "0.2.0")).isFalse()
    }

    @Test fun picks_the_apk_asset() {
        val apk = "https://github.com/byoernn/truegames-android/releases/download/v0.3.0/TrueGames-0.3.0.apk"
        val u = UpdateLogic.parse(release("v0.3.0", "SHA256SUMS" to "https://github.com/x/sums", "TrueGames-0.3.0.apk" to apk), "0.2.0")!!
        assertThat(u.version).isEqualTo("0.3.0")
        assertThat(u.download).isEqualTo(apk)
    }

    @Test fun falls_back_to_release_page_without_apk() {
        val u = UpdateLogic.parse(release("v0.3.0"), "0.2.0")!!
        assertThat(u.download).isEqualTo(u.page)
    }

    @Test fun no_update_when_current_prerelease_or_foreign_link() {
        assertThat(UpdateLogic.parse(release("v0.2.0"), "0.2.0")).isNull()
        assertThat(UpdateLogic.parse(release("v0.3.0", prerelease = true), "0.2.0")).isNull()
        val foreign = UpdateLogic.parse(release("v0.3.0", "TrueGames.apk" to "https://evil.example/TrueGames.apk"), "0.2.0")!!
        assertThat(foreign.download).isEqualTo(foreign.page)
    }

    @Test fun reads_checksum_and_size_for_the_download_in_the_app() {
        val sha = "a".repeat(64)
        fun json(digest: String) = release("v0.3.0", "TrueGames-0.3.0.apk" to "https://github.com/x/TrueGames-0.3.0.apk")
            .replace("\"browser_download_url\"", "\"size\":5,\"digest\":\"$digest\",\"browser_download_url\"")
        val u = UpdateLogic.parse(json("sha256:$sha"), "0.2.0")!!
        assertThat(u.sha256).isEqualTo(sha)
        assertThat(u.size).isEqualTo(5)
        assertThat(u.installable).isTrue()
        assertThat(UpdateLogic.parse(json("md5:1"), "0.2.0")!!.installable).isFalse()
    }
}
