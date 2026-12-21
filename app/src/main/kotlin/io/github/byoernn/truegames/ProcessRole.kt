package io.github.byoernn.truegames

import android.app.Application
import android.os.Build
import java.io.File

/**
 * Which process we are in (spec 7.5). The player process must not start ads, WorkManager,
 * Room or DataStore, and uses its own WebView data directory.
 */
enum class ProcessRole {
    MAIN, PLAYER, OTHER;

    companion object {
        const val PLAYER_SUFFIX = ":player"

        /** WebView data directory suffix of the player process. Never change after release. */
        const val WEBVIEW_SUFFIX = "player"

        fun of(processName: String?, packageName: String): ProcessRole = when (processName) {
            null, "", packageName -> MAIN
            packageName + PLAYER_SUFFIX -> PLAYER
            else -> OTHER
        }

        fun current(app: Application): ProcessRole = of(currentProcessName(), app.packageName)

        private fun currentProcessName(): String? =
            if (Build.VERSION.SDK_INT >= 28) Application.getProcessName()
            else runCatching { File("/proc/self/cmdline").readText().trimEnd('\u0000') }.getOrNull()
    }
}
