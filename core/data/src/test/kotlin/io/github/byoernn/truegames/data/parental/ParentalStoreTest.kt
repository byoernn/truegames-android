package io.github.byoernn.truegames.data.parental

import com.google.common.truth.Truth.assertThat
import io.github.byoernn.truegames.model.ParentalSettings
import io.github.byoernn.truegames.model.ParentalState
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ParentalStoreTest {
    @get:Rule val tmp = TemporaryFolder()

    private class FakeClock(var now: Long = 1_000_000, var boot: Int = 7) : BootClock {
        override fun elapsed() = now
        override fun bootCount() = boot
        fun reboot() { now = 5_000; boot++ }
    }

    private val clock = FakeClock()
    private val file by lazy { File(tmp.root, "parental/parental.json") }
    private fun store(available: Boolean = true) = ParentalStore(file, clock, available, iterations = 10)
    private val settings = ParentalSettings(maxAge = 6)
    private val pin = "482913"

    @Test fun activeSurvivesRestartWithoutClearText() = runBlocking {
        val code = store().enable(pin, settings)
        assertThat(store().state.value).isEqualTo(ParentalState.Active(settings))
        assertThat(file.readText()).doesNotContain(pin)
        assertThat(file.readText()).doesNotContain(code)
        assertThat(file.readText()).doesNotContain(RecoveryCode.normalize(code))
    }

    @Test fun changesNeedTheUnlock() = runBlocking {
        val s = store(); s.enable(pin, settings)
        assertThat(s.isUnlocked).isFalse()
        assertThat(s.update(ParentalSettings(16))).isFalse()
        assertThat(s.changePin("730518")).isFalse()
        assertThat(s.disable()).isFalse()
        assertThat(s.state.value).isEqualTo(ParentalState.Active(settings))

        assertThat(s.unlock(pin)).isEqualTo(UnlockResult.Unlocked)
        assertThat(s.update(ParentalSettings(16))).isTrue()
        assertThat(store().state.value).isEqualTo(ParentalState.Active(ParentalSettings(16)))
        assertThat(s.disable()).isTrue()
        assertThat(store().state.value).isEqualTo(ParentalState.Off)
    }

    @Test fun unlockEndsAfterFiveMinutesAndOnLock() = runBlocking {
        val s = store(); s.enable(pin, settings); s.unlock(pin)
        clock.now += ParentalStore.UNLOCK_MS - 1
        assertThat(s.isUnlocked).isTrue()
        clock.now += 1
        assertThat(s.isUnlocked).isFalse()
        s.unlock(pin); s.lock()
        assertThat(s.isUnlocked).isFalse()
    }

    private suspend fun failFiveTimes(s: ParentalStore) {
        repeat(4) { assertThat(s.unlock("000000")).isEqualTo(UnlockResult.Wrong(0)) }
        assertThat(s.unlock("000000")).isEqualTo(UnlockResult.Wrong(30_000))
    }

    @Test fun waitingTimeBlocksEvenTheRightPinAndGrows() = runBlocking {
        val s = store(); s.enable(pin, settings); failFiveTimes(s)
        assertThat(s.unlock(pin)).isEqualTo(UnlockResult.Waiting(30_000))
        clock.now += 30_000
        assertThat(s.unlock("000000")).isEqualTo(UnlockResult.Wrong(60_000))
        clock.now += 60_000
        assertThat(s.unlock(pin)).isEqualTo(UnlockResult.Unlocked)
        assertThat(s.unlock("000000")).isEqualTo(UnlockResult.Wrong(0)) // counter starts again
    }

    @Test fun restartAndRebootDoNotShortenTheWait() = runBlocking {
        store().also { it.enable(pin, settings); failFiveTimes(it) }
        clock.now += 20_000
        assertThat(store().unlock(pin)).isEqualTo(UnlockResult.Waiting(10_000))
        clock.reboot()
        assertThat(store().unlock(pin)).isEqualTo(UnlockResult.Waiting(30_000))
        clock.now += 30_000
        assertThat(store().unlock(pin)).isEqualTo(UnlockResult.Unlocked)
    }

    @Test fun waitGrowsToOneHourAtMost() {
        assertThat((4..11).map { AttemptLimit.waitAfter(it) / 1000 }).containsExactly(0L, 30L, 60L, 300L, 900L, 3600L, 3600L, 3600L).inOrder()
    }

    @Test fun recoveryCodeSetsNewPinOnce() = runBlocking {
        val s = store(); val code = s.enable(pin, settings)
        assertThat(s.recover("AAAA-AAAA-AAAA", "730518")).isEqualTo(UnlockResult.Wrong(0) to null)
        val (result, next) = s.recover(" " + code.lowercase().replace("-", " "), "730518")
        assertThat(result).isEqualTo(UnlockResult.Unlocked)
        assertThat(next).isNotEqualTo(code)
        assertThat(s.unlock(pin)).isEqualTo(UnlockResult.Wrong(0))
        assertThat(s.unlock("730518")).isEqualTo(UnlockResult.Unlocked)
        assertThat(s.recover(code, "915306").first).isEqualTo(UnlockResult.Wrong(0))
        assertThat(s.recover(next!!, "915306").first).isEqualTo(UnlockResult.Unlocked)
    }

    @Test fun brokenFileStaysLocked() = runBlocking {
        file.parentFile!!.mkdirs()
        for (text in listOf("", "{", "{}", "[]")) {
            file.writeText(text)
            val s = store()
            assertThat(s.state.value).isEqualTo(ParentalState.Damaged)
            assertThat(s.unlock(pin)).isEqualTo(UnlockResult.NotActive)
            assertThat(runCatching { s.enable(pin, settings) }.isFailure).isTrue()
        }
    }

    @Test fun playBuildIsAlwaysOff() = runBlocking {
        store().enable(pin, settings)
        val play = store(available = false)
        assertThat(play.state.value).isEqualTo(ParentalState.Off)
        assertThat(runCatching { play.enable(pin, settings) }.isFailure).isTrue()
    }

    @Test fun enableTwiceDoesNotReplaceThePin() = runBlocking {
        val s = store(); s.enable(pin, settings)
        assertThat(runCatching { s.enable("730518", ParentalSettings(16)) }.isFailure).isTrue()
        assertThat(s.unlock(pin)).isEqualTo(UnlockResult.Unlocked)
    }

    @Test fun pinRules() {
        for (p in listOf("", "12345", "1234567", "12a456", "١٢٣٤٥٧")) assertThat(ParentalPin.check(p)).isEqualTo(ParentalPin.Problem.FORMAT)
        for (p in listOf("111111", "123456", "987654")) assertThat(ParentalPin.check(p)).isEqualTo(ParentalPin.Problem.TOO_SIMPLE)
        assertThat(ParentalPin.check(pin)).isNull()
    }
}
