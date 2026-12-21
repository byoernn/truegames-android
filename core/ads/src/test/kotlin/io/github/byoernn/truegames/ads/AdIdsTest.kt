package io.github.byoernn.truegames.ads

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class AdIdsTest {
    private val prod = "ca-app-pub-1234567890123456~1234567890"

    @Test fun releaseModeA_withoutId_ok() = assertThat(AdIds.violation("release", AdMode.A_NO_ADS, "")).isNull()
    @Test fun releaseModeA_withAnyId_fails() = assertThat(AdIds.violation("release", AdMode.A_NO_ADS, AdIds.TEST_APP_ID)).isNotNull()
    @Test fun releaseModeB_testId_fails() = assertThat(AdIds.violation("release", AdMode.B_FAIR_ADS, AdIds.TEST_APP_ID)).isNotNull()
    @Test fun releaseModeB_prodId_ok() = assertThat(AdIds.violation("release", AdMode.B_FAIR_ADS, prod)).isNull()
    @Test fun beta_prodId_fails() = assertThat(AdIds.violation("beta", AdMode.B_FAIR_ADS, prod)).isNotNull()
    @Test fun debug_testId_ok() = assertThat(AdIds.violation("debug", AdMode.B_FAIR_ADS, AdIds.TEST_APP_ID)).isNull()
}
