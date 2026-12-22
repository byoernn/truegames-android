package io.github.byoernn.truegames.player

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class UrlPolicyTest {
    private val hosts = listOf("querschlaeger.example.org")

    @Test fun allowedHttpsHostLoadsInPlayer() =
        assertThat(UrlPolicy.decide("https://querschlaeger.example.org/level/2", hosts)).isEqualTo(UrlDecision.LOAD_IN_PLAYER)
    @Test fun hostMatchIsCaseInsensitive() =
        assertThat(UrlPolicy.decide("https://Querschlaeger.Example.org/", hosts)).isEqualTo(UrlDecision.LOAD_IN_PLAYER)
    @Test fun foreignHostGoesToCustomTab() =
        assertThat(UrlPolicy.decide("https://github.com/byoernn", hosts)).isEqualTo(UrlDecision.CUSTOM_TAB)
    @Test fun subdomainIsForeign() =
        assertThat(UrlPolicy.decide("https://evil.querschlaeger.example.org/", hosts)).isEqualTo(UrlDecision.CUSTOM_TAB)
    @Test fun httpOnlyInCustomTab() =
        assertThat(UrlPolicy.decide("http://querschlaeger.example.org/", hosts)).isEqualTo(UrlDecision.CUSTOM_TAB)
    @Test fun intentAndMarketNeedConfirmation() {
        assertThat(UrlPolicy.decide("intent://scan/#Intent;scheme=zxing;end", hosts)).isEqualTo(UrlDecision.CONFIRM_EXTERNAL)
        assertThat(UrlPolicy.decide("market://details?id=x.y", hosts)).isEqualTo(UrlDecision.CONFIRM_EXTERNAL)
    }
    @Test fun dangerousSchemesBlocked() {
        for (u in listOf("file:///sdcard/x", "content://x/y", "javascript:alert(1)", "data:text/html,hi", "chrome://flags", "%%%"))
            assertThat(UrlPolicy.decide(u, hosts)).isEqualTo(UrlDecision.BLOCK)
    }
}

class PlayerStateMachineTest {
    @Test fun backOnce_opensMenu_twice_endsAsUser() {
        val m = PlayerStateMachine().apply { loaded() }
        assertThat(m.back()).isFalse()
        assertThat(m.phase).isEqualTo(PlayerStateMachine.Phase.MENU)
        assertThat(m.back()).isTrue()
        assertThat(m.endReason).isEqualTo(EndReason.USER)
    }

    @Test fun backOnErrorScreen_endsImmediately() {
        val m = PlayerStateMachine().apply { loadFailed() }
        assertThat(m.back()).isTrue()
        assertThat(m.endReason).isEqualTo(EndReason.LOAD_ERROR)
        val c = PlayerStateMachine().apply { loaded(); crashed() }
        assertThat(c.back()).isTrue()
        assertThat(c.endReason).isEqualTo(EndReason.CRASH)
    }

    @Test fun reloadDoesNotEndSession() {
        val m = PlayerStateMachine().apply { loaded(); openMenu(); reload() }
        assertThat(m.phase).isEqualTo(PlayerStateMachine.Phase.LOADING)
        assertThat(m.endReason).isNull()
    }

    @Test fun resumeFromMenu() {
        val m = PlayerStateMachine().apply { loaded(); back(); resume() }
        assertThat(m.phase).isEqualTo(PlayerStateMachine.Phase.PLAYING)
    }

    @Test fun quitFromCrashReportsCrash() {
        val m = PlayerStateMachine().apply { loaded(); crashed(); quit() }
        assertThat(m.endReason).isEqualTo(EndReason.CRASH)
    }

    @Test fun endIsFinal() {
        val m = PlayerStateMachine().apply { loaded(); quit(); crashed() }
        assertThat(m.endReason).isEqualTo(EndReason.USER)
        assertThat(m.phase).isEqualTo(PlayerStateMachine.Phase.ENDED)
    }
}

class ActiveTimerTest {
    @Test fun countsOnlyActiveIntervals() {
        var t = 0L
        val timer = ActiveTimer { t }
        timer.update(true); t = 1_000
        timer.update(false); t = 5_000 // paused 4 s
        timer.update(true); t = 6_500
        assertThat(timer.current()).isEqualTo(2_500)
        timer.update(false)
        assertThat(timer.totalMs).isEqualTo(2_500)
    }

    @Test fun repeatedUpdatesAreIdempotent() {
        var t = 0L
        val timer = ActiveTimer { t }
        timer.update(true); t = 100; timer.update(true); t = 200
        timer.update(false); timer.update(false)
        assertThat(timer.totalMs).isEqualTo(200)
    }
}

class FilePickPolicyTest {
    @Test fun imageWildcardOpensGallery() =
        assertThat(FilePickPolicy.decide(listOf("image/*"), captureEnabled = false, save = false)).isEqualTo(FilePick.GALLERY)
    @Test fun captureOpensCamera() =
        assertThat(FilePickPolicy.decide(listOf("image/*"), captureEnabled = true, save = false)).isEqualTo(FilePick.CAMERA)
    @Test fun concreteImageTypesAndExtensionsAreImages() {
        assertThat(FilePickPolicy.decide(listOf("image/png", ".JPG"), false, false)).isEqualTo(FilePick.GALLERY)
        assertThat(FilePickPolicy.decide(listOf("image/png,image/webp"), false, false)).isEqualTo(FilePick.GALLERY)
    }
    @Test fun anyFileIsRefused() {
        assertThat(FilePickPolicy.decide(emptyList(), false, false)).isEqualTo(FilePick.NONE)
        assertThat(FilePickPolicy.decide(listOf(""), false, false)).isEqualTo(FilePick.NONE)
    }
    @Test fun mixedOrOtherTypesAreRefused() {
        assertThat(FilePickPolicy.decide(listOf("image/*", "application/pdf"), false, false)).isEqualTo(FilePick.NONE)
        assertThat(FilePickPolicy.decide(listOf("video/*"), true, false)).isEqualTo(FilePick.NONE)
        assertThat(FilePickPolicy.decide(listOf(".txt"), false, false)).isEqualTo(FilePick.NONE)
    }
    @Test fun saveModeIsRefused() =
        assertThat(FilePickPolicy.decide(listOf("image/*"), false, save = true)).isEqualTo(FilePick.NONE)
}
