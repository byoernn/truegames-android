package io.github.byoernn.truegames.update

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.cancellation.CancellationException

/** State of the update file inside the app. */
sealed interface UpdateDownload {
    data object Idle : UpdateDownload
    data class Loading(val percent: Int) : UpdateDownload
    /** Complete and checked; survives a restart of the app. */
    data class Ready(val file: File) : UpdateDownload
    data object Failed : UpdateDownload
}

/**
 * Downloads the APK of a release into the app's cache and checks size and SHA-256 against GitHub's answer.
 * Android's installer asks the user and checks the signature; the app never installs silently.
 */
@Singleton
class UpdateInstaller @Inject constructor(
    @ApplicationContext private val context: Context,
    http: OkHttpClient,
) {
    private val http = http.newBuilder().cache(null).build()
    private val dir = File(context.cacheDir, "updates")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()
    private var job: Job? = null
    private var current: AvailableUpdate? = null

    private val _state = MutableStateFlow<UpdateDownload>(UpdateDownload.Idle)
    val state: StateFlow<UpdateDownload> = _state

    private val finished = Channel<File>(Channel.CONFLATED)
    /** One event per finished download the user started: open the installer right away. */
    val installNow: Flow<File> = finished.receiveAsFlow()

    /** Finds an update that is already downloaded and removes files of other versions. */
    suspend fun prepare(update: AvailableUpdate) = lock.withLock {
        if (update == current) return@withLock
        job?.cancelAndJoin()
        current = update
        _state.value = withContext(Dispatchers.IO) {
            val target = fileFor(update)
            dir.listFiles()?.filter { it != target }?.forEach { it.delete() }
            if (isComplete(target, update)) UpdateDownload.Ready(target) else UpdateDownload.Idle
        }
    }

    /** The app is up to date: the downloaded file is no longer needed. */
    suspend fun clear() = lock.withLock {
        job?.cancelAndJoin()
        current = null
        withContext(Dispatchers.IO) { dir.deleteRecursively() }
        _state.value = UpdateDownload.Idle
    }

    suspend fun download(update: AvailableUpdate) {
        prepare(update)
        lock.withLock {
            if (job?.isActive == true) return
            job = scope.launch {
                _state.value = UpdateDownload.Loading(0)
                try {
                    val file = fetch(update)
                    _state.value = UpdateDownload.Ready(file)
                    finished.trySend(file)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: IOException) {
                    _state.value = UpdateDownload.Failed
                }
            }
        }
    }

    private suspend fun fetch(update: AvailableUpdate): File {
        val target = fileFor(update)
        if (isComplete(target, update)) return target
        dir.mkdirs()
        val part = File(dir, "${target.name}.part")
        val job = kotlin.coroutines.coroutineContext
        http.newCall(Request.Builder().url(update.download).build()).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}")
            val input = resp.body.byteStream()
            part.outputStream().use { out ->
                val buffer = ByteArray(64 * 1024)
                var done = 0L
                // Stops at the known size instead of waiting for the server to close the connection.
                while (done < update.size) {
                    job.ensureActive()
                    val n = input.read(buffer, 0, minOf(buffer.size.toLong(), update.size - done).toInt())
                    if (n < 0) break
                    out.write(buffer, 0, n)
                    done += n
                    _state.value = UpdateDownload.Loading((done * 100 / update.size).toInt())
                }
            }
        }
        if (!isComplete(part, update)) { part.delete(); throw IOException("Checksum mismatch") }
        if (!part.renameTo(target)) throw IOException("Rename failed")
        return target
    }

    private fun fileFor(update: AvailableUpdate) = File(dir, "TrueGames-${update.version}.apk")

    private fun isComplete(file: File, update: AvailableUpdate): Boolean {
        if (update.sha256 == null || file.length() != update.size) return false
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) { val n = input.read(buffer); if (n < 0) break; digest.update(buffer, 0, n) }
        }
        return digest.digest().joinToString("") { "%02x".format(it) } == update.sha256
    }

    /** Opens Android's installer. Android itself asks for "install unknown apps" the first time. */
    fun installIntent(file: File): Intent = Intent(Intent.ACTION_VIEW)
        .setDataAndType(FileProvider.getUriForFile(context, "${context.packageName}.updates", file), "application/vnd.android.package-archive")
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
}
