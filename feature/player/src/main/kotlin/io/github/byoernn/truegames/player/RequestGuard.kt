package io.github.byoernn.truegames.player

import android.webkit.ServiceWorkerClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import java.io.ByteArrayInputStream

/**
 * Second lock behind [UrlPolicy]. The WebView does not ask shouldOverrideUrlLoading for POST forms and
 * for http(s) pages in iframes, so every request is checked again before it leaves the WebView.
 *
 * [strict] (catalog games): only [allowedHosts], for every request. The catalog promises that a game
 * reaches only its own hosts.
 * Not strict (links the user added): foreign images, scripts etc. stay possible, because ordinary websites
 * need them. Only the page itself must stay on [allowedHosts].
 *
 * Not covered, because the WebView reports neither: redirects of a request that was allowed, and WebSockets.
 * Redirects of the main page go through shouldOverrideUrlLoading and [pageAllowed].
 *
 * Pure for unit tests; holds no Activity, so a service worker client may keep it.
 */
class RequestGuard(private val allowedHosts: List<String>, private val strict: Boolean) {

    fun allows(url: String, mainFrame: Boolean): Boolean = when (scheme(url)) {
        "https" -> (!strict && !mainFrame) || hostAllowed(url)
        "http" -> !strict && !mainFrame // mixed content is blocked by the WebView settings anyway
        "data", "blob", "about" -> true // created by the page itself, no network
        else -> false
    }

    /** Page shown in the main frame. Anything but http(s) is an internal page (about:blank, error page). */
    fun pageAllowed(url: String): Boolean = when (scheme(url)) {
        "https" -> hostAllowed(url)
        "http" -> false
        else -> true
    }

    private fun hostAllowed(url: String) = UrlPolicy.decide(url, allowedHosts) == UrlDecision.LOAD_IN_PLAYER

    // No URI parser here: data: URLs can be large, and browsers accept characters java.net.URI rejects.
    private fun scheme(url: String) = url.trimStart().take(MAX_SCHEME).substringBefore(':', "").lowercase()

    companion object {
        private const val MAX_SCHEME = 16

        fun blocked() = WebResourceResponse("text/plain", "utf-8", 403, "Blocked", emptyMap(), ByteArrayInputStream(ByteArray(0)))
    }
}

/** Requests of a game's service worker do not reach the WebViewClient. */
internal class GuardedServiceWorkerClient(private val guard: RequestGuard) : ServiceWorkerClient() {
    override fun shouldInterceptRequest(request: WebResourceRequest): WebResourceResponse? =
        if (guard.allows(request.url.toString(), mainFrame = false)) null else RequestGuard.blocked()
}
