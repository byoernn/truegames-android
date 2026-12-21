package io.github.byoernn.truegames

import android.app.Application
import android.os.Build
import android.webkit.WebView
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import dagger.hilt.android.HiltAndroidApp
import io.github.byoernn.truegames.library.LibrarySync
import io.github.byoernn.truegames.sync.CatalogRefreshWorker
import javax.inject.Inject

@HiltAndroidApp
class TrueGamesApp : Application(), Configuration.Provider {

    @Inject lateinit var workerFactory: HiltWorkerFactory
    @Inject lateinit var librarySync: dagger.Lazy<LibrarySync>

    lateinit var role: ProcessRole
        private set

    override fun onCreate() {
        role = ProcessRole.current(this)
        if (role == ProcessRole.PLAYER && Build.VERSION.SDK_INT >= 28) {
            // Must run before any WebView is created in this process. On API 26/27 the data
            // directory cannot be separated; there the main process must never create a WebView
            // (it does not: catalog and library are pure Compose, links open in Custom Tabs).
            WebView.setDataDirectorySuffix(ProcessRole.WEBVIEW_SUFFIX)
        }
        super.onCreate()
        if (role != ProcessRole.MAIN) return
        // Main process only. WorkManager is initialised on demand (startup initializer removed in the manifest).
        CatalogRefreshWorker.schedule(this)
        librarySync.get().start()
    }

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(workerFactory).build()
}
