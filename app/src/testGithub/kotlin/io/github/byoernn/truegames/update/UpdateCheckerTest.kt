package io.github.byoernn.truegames.update

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Start check of the GitHub build: banner ([UpdateChecker.available]) and red dot ([UpdateChecker.latest]). */
@RunWith(RobolectricTestRunner::class)
class UpdateCheckerTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private var calls = 0

    private val release = """{"tag_name":"v99.0.0","draft":false,"prerelease":false,
        "html_url":"https://github.com/byoernn/truegames-android/releases/tag/v99.0.0",
        "assets":[{"name":"TrueGames-99.0.0.apk","browser_download_url":"https://github.com/byoernn/truegames-android/releases/download/v99.0.0/TrueGames-99.0.0.apk"}],
        "body":"Neu"}"""

    private val http = OkHttpClient.Builder().addInterceptor { chain ->
        calls++
        assertThat(chain.request().url.host).isEqualTo("api.github.com")
        Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK")
            .body(release.toResponseBody("application/json".toMediaType())).build()
    }.build()

    @Test fun startCheckShowsBannerAndDot() = runBlocking {
        val checker = UpdateChecker(context, http)
        assertThat(checker.enabled).isTrue()
        checker.check()
        assertThat(checker.available.value?.version).isEqualTo("99.0.0")
        assertThat(checker.latest.value?.version).isEqualTo("99.0.0")
        assertThat(calls).isEqualTo(1)
    }

    @Test fun laterHidesBannerButKeepsDot() = runBlocking {
        val checker = UpdateChecker(context, http)
        checker.check()
        checker.dismiss()
        assertThat(checker.available.value).isNull()
        assertThat(checker.latest.value?.version).isEqualTo("99.0.0")

        // Next app start shortly after: answer from the cache, no second request, dot still there.
        val restarted = UpdateChecker(context, http)
        restarted.check()
        assertThat(calls).isEqualTo(1)
        assertThat(restarted.available.value).isNull()
        assertThat(restarted.latest.value?.version).isEqualTo("99.0.0")
    }

    @Test fun manualCheckIgnoresInterval() = runBlocking {
        val checker = UpdateChecker(context, http)
        checker.check()
        checker.check(force = true)
        assertThat(calls).isEqualTo(2)
    }
}
