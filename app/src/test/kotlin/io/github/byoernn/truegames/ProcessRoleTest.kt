package io.github.byoernn.truegames

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class ProcessRoleTest {
    private val pkg = "io.github.byoernn.truegames"

    @Test fun mainProcess() = assertThat(ProcessRole.of(pkg, pkg)).isEqualTo(ProcessRole.MAIN)
    @Test fun playerProcess() = assertThat(ProcessRole.of("$pkg:player", pkg)).isEqualTo(ProcessRole.PLAYER)
    @Test fun unknownNameMeansMain() = assertThat(ProcessRole.of(null, pkg)).isEqualTo(ProcessRole.MAIN)
    @Test fun otherProcess() = assertThat(ProcessRole.of("$pkg:remote", pkg)).isEqualTo(ProcessRole.OTHER)
    @Test fun debugSuffixPackage() =
        assertThat(ProcessRole.of("$pkg.debug:player", "$pkg.debug")).isEqualTo(ProcessRole.PLAYER)
    @Test fun webViewSuffixIsFrozen() = assertThat(ProcessRole.WEBVIEW_SUFFIX).isEqualTo("player")
}
