package io.github.byoernn.truegames.baselineprofile

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Cold start + tab switches (NFR: cold start < 2 s on Galaxy A25). */
@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {
    @get:Rule val rule = BaselineProfileRule()

    @Test
    fun startupAndTabs() = rule.collect(packageName = "io.github.byoernn.truegames") {
        pressHome()
        startActivityAndWait()
        device.waitForIdle()
    }
}
