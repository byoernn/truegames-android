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
    @Test fun lockedPlayerNeverLeavesTheApp() {
        val login = "https://${AuthLink.ID_HOST}/authorize?x=1"
        for (u in listOf("https://github.com/", "http://querschlaeger.example.org/", "intent://x#Intent;end", "market://details?id=x.y", "mailto:a@b.c", login))
            assertThat(UrlPolicy.decideLocked(u, hosts, loginAllowed = false)).isEqualTo(UrlDecision.BLOCK)
        assertThat(UrlPolicy.decideLocked("https://querschlaeger.example.org/2", hosts, loginAllowed = false)).isEqualTo(UrlDecision.LOAD_IN_PLAYER)
        assertThat(UrlPolicy.decideLocked(login, hosts, loginAllowed = true)).isEqualTo(UrlDecision.CUSTOM_TAB)
        assertThat(UrlPolicy.decideLocked("https://github.com/", hosts, loginAllowed = true)).isEqualTo(UrlDecision.BLOCK)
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

    @Test fun backStaysInGameOnlyWhilePlayingWithHistory() {
        val m = PlayerStateMachine().apply { loaded() }
        assertThat(m.backStaysInGame(gameCanGoBack = true)).isTrue()
        assertThat(m.backStaysInGame(gameCanGoBack = false)).isFalse()
        m.openMenu()
        assertThat(m.backStaysInGame(gameCanGoBack = true)).isFalse() // menu open: back ends as before
        assertThat(PlayerStateMachine().backStaysInGame(gameCanGoBack = true)).isFalse() // still loading
        assertThat(PlayerStateMachine().apply { loadFailed() }.backStaysInGame(gameCanGoBack = true)).isFalse()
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
