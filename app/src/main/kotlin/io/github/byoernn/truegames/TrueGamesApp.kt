package io.github.byoernn.truegames

import android.app.Application
import android.os.Build
import android.webkit.WebView
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class TrueGamesApp : Application() {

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
        if (role == ProcessRole.PLAYER) return
        // Main process only: catalog refresh, Room, DataStore, (mode B) ads init after first frame.
    }
}
