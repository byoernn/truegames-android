package io.github.byoernn.truegames.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.asResponseBody
import okio.Buffer
import okio.ForwardingSource
import okio.buffer
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.io.IOException
import java.security.MessageDigest

/** The app downloads its own update, checks it, finds it again and hands it to Android's installer. */
@RunWith(RobolectricTestRunner::class)
class UpdateInstallerTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val dir = File(context.cacheDir, "updates")
    private val apk = ByteArray(300_000) { (it % 251).toByte() }
    private val sha = MessageDigest.getInstance("SHA-256").digest(apk).joinToString("") { "%02x".format(it) }
    private val update = AvailableUpdate("99.0.0", "https://github.com/x/TrueGames-99.0.0.apk", "https://github.com/x", "", sha, apk.size.toLong())
    private var calls = 0

    /** Fails if the app reads past the last byte: a server that never closes must not block at 100 %. */
    private fun installer(body: ByteArray = apk, code: Int = 200) = UpdateInstaller(context, OkHttpClient.Builder().addInterceptor { chain ->
        calls++
        val source = object : ForwardingSource(Buffer().write(body)) {
            override fun read(sink: Buffer, byteCount: Long): Long =
                super.read(sink, byteCount).also { if (it < 0 && body.size == apk.size) throw IOException("read past the end") }
        }
        Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(code).message("")
            .body(source.buffer().asResponseBody(null, -1)).build()
    }.build())

    private suspend fun UpdateInstaller.finish() = withTimeout(10_000) { state.first { it is UpdateDownload.Ready || it == UpdateDownload.Failed } }

    @Before fun clean() { dir.deleteRecursively() }

    @Test fun downloadsChecksAndOffersInstall() = runBlocking {
        val installer = installer()
        installer.download(update)
        val ready = installer.finish() as UpdateDownload.Ready
        assertThat(ready.file.readBytes()).isEqualTo(apk)
        assertThat(withTimeout(5_000) { installer.installNow.first() }).isEqualTo(ready.file)

        val intent = installer.installIntent(ready.file)
        assertThat(intent.action).isEqualTo(Intent.ACTION_VIEW)
        assertThat(intent.type).isEqualTo("application/vnd.android.package-archive")
        assertThat(intent.data.toString()).isEqualTo("content://${context.packageName}.updates/updates/TrueGames-99.0.0.apk")
        assertThat(intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION).isNotEqualTo(0)
    }

    @Test fun findsDownloadedUpdateAfterRestartWithoutLoadingAgain() = runBlocking {
        installer().run { download(update); finish() }
        val restarted = installer()
        restarted.prepare(update)
        assertThat(restarted.state.value).isInstanceOf(UpdateDownload.Ready::class.java)
        assertThat(calls).isEqualTo(1)
        // Only a tap opens the installer after a restart.
        assertThat(withTimeoutOrNull(200) { restarted.installNow.first() }).isNull()
    }

    @Test fun rejectsWrongShortOrFailedDownload() = runBlocking {
        for (i in listOf(installer(apk.copyOf().also { it[5] = 99 }), installer(apk.copyOf(1000)), installer(code = 500))) {
            i.download(update)
            assertThat(i.finish()).isEqualTo(UpdateDownload.Failed)
            assertThat(File(dir, "TrueGames-99.0.0.apk").exists()).isFalse()
        }
    }

    @Test fun removesOldFiles() = runBlocking {
        dir.mkdirs()
        val old = File(dir, "TrueGames-98.0.0.apk").apply { writeText("x") }
        val installer = installer()
        installer.prepare(update)
        assertThat(old.exists()).isFalse()
        installer.download(update); installer.finish()
        installer.clear()
        assertThat(dir.exists()).isFalse()
        assertThat(installer.state.value).isEqualTo(UpdateDownload.Idle)
    }

    @Test fun mayAskForInstallation() {
        val p = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS).requestedPermissions!!
        assertThat(p.toList()).contains("android.permission.REQUEST_INSTALL_PACKAGES")
    }
}
