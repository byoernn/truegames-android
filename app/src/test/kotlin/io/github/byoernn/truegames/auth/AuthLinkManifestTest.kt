package io.github.byoernn.truegames.auth

import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import com.google.common.truth.Truth.assertThat
import io.github.byoernn.truegames.player.AuthCallbackActivity
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** The truegames-id callback reaches AuthCallbackActivity, and nothing else of the id host does. */
@RunWith(RobolectricTestRunner::class)
class AuthLinkManifestTest {
    private val pm get() = RuntimeEnvironment.getApplication().packageManager

    private fun targets(url: String) = pm.queryIntentActivities(
        Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE)
            .setPackage(RuntimeEnvironment.getApplication().packageName),
        PackageManager.MATCH_DEFAULT_ONLY,
    ).map { it.activityInfo.name }

    @Test fun callbackOpensAuthCallbackActivity() {
        assertThat(targets("https://truegames-id.byoernn.workers.dev/app/callback?client=a&code=c&state=s"))
            .containsExactly(AuthCallbackActivity::class.java.name)
    }

    @Test fun otherPathsAndHostsStayInTheBrowser() {
        assertThat(targets("https://truegames-id.byoernn.workers.dev/login")).isEmpty()
        assertThat(targets("http://truegames-id.byoernn.workers.dev/app/callback")).isEmpty()
        assertThat(targets("https://example.org/app/callback")).isEmpty()
    }
}
