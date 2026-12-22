package io.github.byoernn.truegames.player

import android.content.Context
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * Diagnose mode (off by default): a plain text log in the app's files folder, written by the main
 * and the player process. It never leaves the device unless the user saves or shares it.
 */
class DiagLog(private val file: File, val enabled: Boolean) {

    fun line(tag: String, message: String) {
        if (!enabled) return
        runCatching {
            file.parentFile?.mkdirs()
            val text = message.replace("\r", "").replace("\n", " ⏎ ").take(MAX_LINE)
            file.appendText("${LocalDateTime.now().format(TIME)} [$tag] $text\n")
            trim()
        }
    }

    fun section(title: String) = line("----", title)

    private fun trim() {
        if (file.length() <= MAX_BYTES) return
        val keep = file.readText().takeLast(MAX_BYTES / 2)
        file.writeText("… (älterer Teil gekürzt)\n" + keep.substringAfter('\n'))
    }

    companion object {
        private const val MAX_BYTES = 400_000
        private const val MAX_LINE = 1_000
        private val TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS")

        fun file(context: Context) = File(context.filesDir, "diagnose/protokoll.txt")
        fun of(context: Context, enabled: Boolean) = DiagLog(file(context), enabled)

        /** URL without query and fragment values: those can hold one-time codes or player data. */
        fun safeUrl(url: String?): String {
            if (url == null) return "-"
            val noFragment = url.substringBefore('#')
            val base = noFragment.substringBefore('?')
            return base + (if (noFragment.length != base.length) "?…" else "") + (if (url.length != noFragment.length) "#…" else "")
        }
    }
}
