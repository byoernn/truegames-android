package io.github.byoernn.truegames.player

import java.net.URI

/** Where a navigation request goes (spec FR-4.5). Pure for unit tests. */
enum class UrlDecision { LOAD_IN_PLAYER, CUSTOM_TAB, CONFIRM_EXTERNAL, BLOCK }

object UrlPolicy {
    fun decide(url: String, allowedHosts: Collection<String>): UrlDecision {
        val uri = runCatching { URI(url.trim()) }.getOrNull() ?: return UrlDecision.BLOCK
        return when (uri.scheme?.lowercase()) {
            "https" -> {
                val host = uri.host?.lowercase() ?: return UrlDecision.BLOCK
                if (allowedHosts.any { it.equals(host, ignoreCase = true) }) UrlDecision.LOAD_IN_PLAYER else UrlDecision.CUSTOM_TAB
            }
            "http" -> UrlDecision.CUSTOM_TAB // http only in a Custom Tab
            "intent", "market" -> UrlDecision.CONFIRM_EXTERNAL
            "mailto", "tel", "sms" -> UrlDecision.CONFIRM_EXTERNAL
            else -> UrlDecision.BLOCK // file:, content:, javascript:, data:, chrome:, unknown
        }
    }

    /** Parental mode: everything that would leave the player is blocked, except the sign-in if the parents allow it. */
    fun decideLocked(url: String, allowedHosts: Collection<String>, loginAllowed: Boolean): UrlDecision =
        when (val d = decide(url, allowedHosts)) {
            UrlDecision.LOAD_IN_PLAYER -> d
            UrlDecision.CUSTOM_TAB -> if (loginAllowed && AuthLink.isLoginStart(url)) d else UrlDecision.BLOCK
            UrlDecision.CONFIRM_EXTERNAL, UrlDecision.BLOCK -> UrlDecision.BLOCK
        }

    fun hostOf(url: String): String? = runCatching { URI(url).host?.lowercase() }.getOrNull()
}

enum class EndReason(val wire: String) { USER("user"), CRASH("crash"), LOAD_ERROR("load_error"), KILLED("killed") }

/** Back behaviour and visible state of the player (FR-4.3). */
class PlayerStateMachine {
    enum class Phase { LOADING, PLAYING, MENU, LOAD_ERROR, CRASHED, ENDED }

    var phase: Phase = Phase.LOADING
        private set
    var endReason: EndReason? = null
        private set

    fun loaded() { if (phase == Phase.LOADING) phase = Phase.PLAYING }
    fun loadFailed() { if (phase == Phase.LOADING || phase == Phase.PLAYING) phase = Phase.LOAD_ERROR }
    fun crashed() { if (phase != Phase.ENDED) phase = Phase.CRASHED }
    fun openMenu() { if (phase == Phase.PLAYING || phase == Phase.LOADING) phase = Phase.MENU }
    fun resume() { if (phase == Phase.MENU) phase = Phase.PLAYING }
    fun reload() { if (phase != Phase.ENDED) phase = Phase.LOADING } // does not end the session

    /**
     * Back gesture while the game runs and its page has history (e.g. from "Info" to the start page):
     * the WebView goes back inside the game instead of opening the menu.
     */
    fun backStaysInGame(gameCanGoBack: Boolean): Boolean = phase == Phase.PLAYING && gameCanGoBack

    /** @return true if the session has ended. */
    fun back(): Boolean {
        when (phase) {
            Phase.PLAYING, Phase.LOADING -> phase = Phase.MENU
            Phase.MENU -> end(EndReason.USER)
            Phase.LOAD_ERROR -> end(EndReason.LOAD_ERROR)
            Phase.CRASHED -> end(EndReason.CRASH)
            Phase.ENDED -> Unit
        }
        return phase == Phase.ENDED
    }

    fun quit() = end(
        when (phase) {
            Phase.LOAD_ERROR -> EndReason.LOAD_ERROR
            Phase.CRASHED -> EndReason.CRASH
            else -> EndReason.USER
        },
    )

    private fun end(reason: EndReason) {
        if (phase == Phase.ENDED) return
        endReason = reason
        phase = Phase.ENDED
    }
}

/** Counts active play time: only while the activity is resumed and the game is actually playing. */
class ActiveTimer(private val clock: () -> Long) {
    private var startedAt: Long? = null
    var totalMs: Long = 0
        private set

    fun update(active: Boolean) {
        val now = clock()
        val s = startedAt
        if (active && s == null) startedAt = now
        if (!active && s != null) { totalMs += now - s; startedAt = null }
    }

    fun current(): Long = totalMs + (startedAt?.let { clock() - it } ?: 0)
}
