package io.github.byoernn.truegames.player

import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ResolveInfo
import android.content.pm.ServiceInfo
import androidx.browser.customtabs.CustomTabsService
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class PasskeyBrowserTest {
    private val context = ApplicationProvider.getApplicationContext<android.app.Application>()

    private fun install(vararg packages: String) {
        val pm = shadowOf(context.packageManager)
        packages.forEach { pkg ->
            val component = ComponentName(pkg, "$pkg.TabService")
            pm.addOrUpdateService(ServiceInfo().apply { packageName = pkg; name = component.className })
            pm.addIntentFilterForService(component, IntentFilter(CustomTabsService.ACTION_CUSTOM_TABS_CONNECTION))
            pm.addResolveInfoForIntent(Intent(CustomTabsService.ACTION_CUSTOM_TABS_CONNECTION).setPackage(pkg),
                ResolveInfo().apply { serviceInfo = ServiceInfo().apply { packageName = pkg; name = component.className } })
        }
    }

    @Test fun prefersChromeOverDefaultBrowser() {
        install("org.ecosia.android", "com.android.chrome")
        assertThat(AuthLink.passkeyBrowser(context)).isEqualTo("com.android.chrome")
    }

    @Test fun chromeBetaWhenStableMissing() {
        install("org.ecosia.android", "com.chrome.beta")
        assertThat(AuthLink.passkeyBrowser(context)).isEqualTo("com.chrome.beta")
    }

    @Test fun nullWithoutChromeSoDefaultBrowserIsUsed() {
        install("org.ecosia.android")
        assertThat(AuthLink.passkeyBrowser(context)).isNull()
    }
}
