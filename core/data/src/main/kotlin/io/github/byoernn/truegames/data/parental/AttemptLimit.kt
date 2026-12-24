package io.github.byoernn.truegames.data.parental

import kotlinx.serialization.Serializable

/** Time since boot. The wall clock is useless here: the child can change it. */
interface BootClock {
    /** Milliseconds since boot, including sleep. */
    fun elapsed(): Long
    /** Changes with every boot. */
    fun bootCount(): Int
}

/** Failed attempts and the running waiting time. After a reboot the waiting time starts again. */
@Serializable
internal data class AttemptLimit(
    val failures: Int = 0,
    val waitMs: Long = 0,
    val waitStart: Long = 0,
    val boot: Int = 0,
) {
    fun failed(clock: BootClock): AttemptLimit {
        val n = failures + 1
        return AttemptLimit(n, waitAfter(n), clock.elapsed(), clock.bootCount())
    }

    /** Restarts the waiting time if the device was rebooted, otherwise unchanged. */
    fun onThisBoot(clock: BootClock): AttemptLimit =
        if (waitMs == 0L || (boot == clock.bootCount() && clock.elapsed() >= waitStart)) this
        else copy(waitStart = clock.elapsed(), boot = clock.bootCount())

    /** Call on the result of [onThisBoot]. */
    fun remaining(clock: BootClock): Long = (waitMs - (clock.elapsed() - waitStart)).coerceIn(0, waitMs)

    companion object {
        const val FREE_ATTEMPTS = 5
        private val WAITS = listOf(30_000L, 60_000L, 5 * 60_000L, 15 * 60_000L, 60 * 60_000L)

        fun waitAfter(failures: Int): Long =
            if (failures < FREE_ATTEMPTS) 0 else WAITS[(failures - FREE_ATTEMPTS).coerceAtMost(WAITS.lastIndex)]
    }
}
