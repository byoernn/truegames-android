package io.github.byoernn.truegames.data.parental

import io.github.byoernn.truegames.model.ParentalSettings
import io.github.byoernn.truegames.model.ParentalState
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.SecureRandom

sealed interface UnlockResult {
    data object Unlocked : UnlockResult
    /** [waitMs] > 0: the next attempt is possible only after this time. */
    data class Wrong(val waitMs: Long) : UnlockResult
    /** Not checked, because the waiting time is still running. */
    data class Waiting(val waitMs: Long) : UnlockResult
    /** The mode is off or its data is damaged. */
    data object NotActive : UnlockResult
}

/**
 * Parental mode on this device: settings, PIN and recovery code in one file. Main process only.
 *
 * The file is not part of the auto backup (only library.db and shared preferences are).
 * No file = mode off. An unreadable file = [ParentalState.Damaged], everything stays locked.
 * Clearing the app's data removes the mode; an app cannot prevent that.
 *
 * Changes need [unlock] first. The unlock lives in memory only, for [UNLOCK_MS] or until [lock].
 * Writing methods throw IOException if the file cannot be written; then nothing has changed.
 *
 * @param epochFile changes with every change of the settings. The player process compares it, see PlayerRequest.epoch:
 *   a game started under other rules must not continue.
 * @param available false in the Play build: the mode is always off and cannot be switched on.
 */
class ParentalStore(
    private val file: File,
    private val clock: BootClock,
    val available: Boolean,
    private val epochFile: File = File(file.path + ".epoch"),
    private val iterations: Int = ITERATIONS,
    private val random: SecureRandom = SecureRandom(),
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    @Serializable
    private data class Data(
        val version: Int,
        val settings: ParentalSettings,
        val pin: SecretHash,
        val recovery: SecretHash,
        val attempts: AttemptLimit = AttemptLimit(),
    )

    private val mutex = Mutex()
    private var data: Data? = null
    private val _state = MutableStateFlow(load())
    val state: StateFlow<ParentalState> = _state.asStateFlow()

    @Volatile private var unlockedAt: Long? = null
    private val _unlocked = MutableStateFlow(false)
    /** For the UI. It does not notice that the time is over; [isUnlocked] does. */
    val unlocked: StateFlow<Boolean> = _unlocked.asStateFlow()

    /** The mode is on and not unlocked: no adding, importing or leaving the app. */
    val isRestricted: Boolean get() = _state.value != ParentalState.Off && !isUnlocked

    fun epoch(): String = runCatching { epochFile.readText() }.getOrDefault("")

    val isUnlocked: Boolean get() = unlockedAt?.let { clock.elapsed() - it in 0 until UNLOCK_MS } == true

    /** Ends the unlock, e.g. when the app goes to the background. */
    fun lock() { unlockedAt = null; _unlocked.value = false }

    private fun openLock() { unlockedAt = clock.elapsed(); _unlocked.value = true }

    /** Switches the mode on; it is unlocked at first. @return the recovery code, shown once and never stored in clear text. */
    suspend fun enable(pin: String, settings: ParentalSettings): String = exclusive {
        check(available && _state.value == ParentalState.Off) { "parental mode cannot be switched on" }
        require(ParentalPin.check(pin) == null) { "PIN" }
        val code = RecoveryCode.create(random)
        newEpoch()
        save(Data(VERSION, settings, hash(pin), hash(RecoveryCode.normalize(code))))
        openLock()
        code
    }

    suspend fun unlock(pin: String): UnlockResult = exclusive {
        attempt({ it.pin.matches(pin) }) { openLock() }
    }

    /**
     * Forgotten PIN: sets [newPin] with the recovery code, which is then used up. Attempts count like PIN attempts.
     * @return the result and, if it is [UnlockResult.Unlocked], the new recovery code.
     */
    suspend fun recover(code: String, newPin: String): Pair<UnlockResult, String?> = exclusive {
        require(ParentalPin.check(newPin) == null) { "PIN" }
        var next: String? = null
        val result = attempt({ it.recovery.matches(RecoveryCode.normalize(code)) }) { d ->
            val created = RecoveryCode.create(random)
            save(d.copy(pin = hash(newPin), recovery = hash(RecoveryCode.normalize(created))))
            next = created
            openLock()
        }
        result to next
    }

    /** @return false if the mode is not unlocked. */
    suspend fun update(settings: ParentalSettings): Boolean = exclusive { applySettings(settings) }

    /** @return false if the mode is not unlocked. */
    suspend fun changePin(newPin: String): Boolean {
        require(ParentalPin.check(newPin) == null) { "PIN" }
        return exclusive { ifUnlocked { save(it.copy(pin = hash(newPin))) } }
    }

    /** Allows an entry the parents have just added. No effect if the mode is off or locked. */
    suspend fun allowNew(libraryIds: Collection<String>) {
        exclusive { data?.settings?.let { s -> applySettings(libraryIds.fold(s) { acc, id -> acc.withChoice(id, null, allow = true) }) } }
    }

    private fun applySettings(settings: ParentalSettings): Boolean = ifUnlocked {
        if (settings != it.settings) { newEpoch(); save(it.copy(settings = settings)) }
    }

    /** Switches the mode off. @return false if the mode is not unlocked. */
    suspend fun disable(): Boolean = exclusive { ifUnlocked {
        Files.deleteIfExists(file.toPath())
        data = null
        lock()
        _state.value = ParentalState.Off
    } }

    private suspend fun <T> exclusive(block: () -> T): T = withContext(io) { mutex.withLock { block() } }

    private fun ifUnlocked(block: (Data) -> Unit): Boolean {
        val d = data
        if (d == null || !isUnlocked) return false
        block(d)
        return true
    }

    private fun attempt(matches: (Data) -> Boolean, onSuccess: (Data) -> Unit): UnlockResult {
        val stored = data ?: return UnlockResult.NotActive
        val limit = stored.attempts.onThisBoot(clock)
        if (limit != stored.attempts) save(stored.copy(attempts = limit))
        val waiting = limit.remaining(clock)
        if (waiting > 0) return UnlockResult.Waiting(waiting)
        // Counted before the check: killing the app in between does not give a free attempt.
        val counted = stored.copy(attempts = limit.failed(clock))
        save(counted)
        if (!matches(counted)) return UnlockResult.Wrong(counted.attempts.waitMs)
        val clean = counted.copy(attempts = AttemptLimit())
        save(clean)
        onSuccess(clean)
        return UnlockResult.Unlocked
    }

    private fun hash(secret: String) = SecretHash.of(secret, iterations, random)

    private fun load(): ParentalState {
        if (!available || !file.exists()) return ParentalState.Off
        val d = runCatching { JSON.decodeFromString(Data.serializer(), file.readText()) }.getOrNull()?.takeIf { it.version == VERSION }
            ?: return ParentalState.Damaged
        data = d
        return ParentalState.Active(d.settings)
    }

    /** Written before the settings: if saving fails afterwards, a running game only ends needlessly. */
    private fun newEpoch() {
        epochFile.parentFile?.mkdirs()
        epochFile.writeText(random.nextLong().toString())
    }

    /** Atomic: after a crash there is either the old or the new file, never half of one. */
    private fun save(d: Data) {
        file.parentFile?.mkdirs()
        val tmp = File(file.path + ".tmp")
        FileOutputStream(tmp).use { it.write(JSON.encodeToString(Data.serializer(), d).toByteArray()); it.fd.sync() }
        Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        data = d
        _state.value = ParentalState.Active(d.settings)
    }

    companion object {
        const val UNLOCK_MS = 5 * 60_000L
        private const val VERSION = 1
        private const val ITERATIONS = 120_000
        private val JSON = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    }
}
