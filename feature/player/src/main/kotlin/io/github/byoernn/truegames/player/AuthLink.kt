package io.github.byoernn.truegames.player

import java.net.URI
import java.net.URLDecoder

/**
 * Sign-in at truegames-id for games in the player (truegames-core, docs/architektur.md 6.2, way A).
 *
 * 1. The game navigates to the truegames-id host. The player opens it in a Custom Tab, because the
 *    host is not in the entry's allowedHosts, and remembers the start ([AuthGate.started]).
 * 2. truegames-id redirects to the verified App Link [CALLBACK_PATH] with client, code and state.
 * 3. [AuthCallbackActivity] hands this to the running player. The player accepts it only for its own
 *    entry and only shortly after it started a sign-in ([AuthGate.accept]).
 * 4. The player loads [returnUrl] on the entry's own URL. The game redeems the code with its PKCE verifier.
 *
 * Pure for unit tests. The one-time code is never written to the diagnose log.
 */
object AuthLink {
    const val ID_HOST = "truegames-id.byoernn.workers.dev"
    const val CALLBACK_PATH = "/app/callback"

    /** Browser für die Anmeldung, in dieser Reihenfolge: Chrome bietet im Custom Tab Passkeys an. */
    val PASSKEY_BROWSERS = listOf("com.android.chrome", "com.chrome.beta", "com.chrome.dev", "com.chrome.canary")

    /** Erster installierter Browser aus [PASSKEY_BROWSERS] mit Custom-Tab-Dienst, sonst null (Standardbrowser). */
    fun passkeyBrowser(context: android.content.Context): String? = runCatching {
        androidx.browser.customtabs.CustomTabsClient.getPackageName(context, PASSKEY_BROWSERS, true)
            ?.takeIf { it in PASSKEY_BROWSERS }
    }.getOrNull()

    /** Catalog entry id, same pattern as the catalog schema. */
    private val CLIENT = Regex("^[a-z0-9](?:[a-z0-9-]{0,38}[a-z0-9])?$")
    /** URL-safe token: base64url, hex or similar. Nothing that needs escaping in a URL. */
    private val TOKEN = Regex("^[A-Za-z0-9._~-]{1,512}$")

    data class Callback(val client: String, val code: String, val state: String)

    /** Library entries of catalog games are "cat-<catalog id>"; truegames-id sends the catalog id as client. */
    private const val CATALOG_PREFIX = "cat-"

    /** Catalog id of a library entry, or null for links and apps the user added (no sign-in for those). */
    fun catalogIdOf(entryId: String): String? =
        entryId.takeIf { it.startsWith(CATALOG_PREFIX) }?.removePrefix(CATALOG_PREFIX)?.takeIf { CLIENT.matches(it) }

    private val VERSION = Regex("^[0-9A-Za-z.+-]{1,32}$")

    /** Appends ` TrueGames/<version>` to the WebView's user agent, once. */
    fun markUserAgent(base: String?, version: String?): String {
        val clean = (base ?: "").replace(Regex(" TrueGames/\\S+"), "").trimEnd()
        val v = version?.takeIf { VERSION.matches(it) } ?: "0"
        return "$clean TrueGames/$v".trimStart()
    }

    /** True if a navigation goes to truegames-id, i.e. a sign-in starts. */
    fun isLoginStart(url: String): Boolean {
        val uri = runCatching { URI(url.trim()) }.getOrNull() ?: return false
        return uri.scheme.equals("https", ignoreCase = true) && uri.host.equals(ID_HOST, ignoreCase = true)
    }

    /** Parses the App Link. Returns null for anything that is not exactly the expected callback. */
    fun parseCallback(url: String?): Callback? {
        val uri = runCatching { URI(url ?: return null) }.getOrNull() ?: return null
        if (uri.scheme != "https" || !uri.host.equals(ID_HOST, ignoreCase = true)) return null
        if (uri.rawUserInfo != null || (uri.port != -1 && uri.port != 443) || uri.path != CALLBACK_PATH) return null
        val params = HashMap<String, String>()
        for (pair in (uri.rawQuery ?: return null).split('&')) {
            val name = pair.substringBefore('=')
            val value = runCatching { URLDecoder.decode(pair.substringAfter('=', ""), "UTF-8") }.getOrNull() ?: return null
            if (name in params) return null // every parameter exactly once
            params[name] = value
        }
        val client = params["client"]?.takeIf { CLIENT.matches(it) } ?: return null
        val code = params["code"]?.takeIf { TOKEN.matches(it) } ?: return null
        val state = params["state"]?.takeIf { TOKEN.matches(it) } ?: return null
        return Callback(client, code, state)
    }

    /** The entry's own URL without fragment, plus `#/anmeldung?code=…&state=…`. Code and state are URL-safe. */
    fun returnUrl(entryUrl: String, code: String, state: String): String {
        require(TOKEN.matches(code) && TOKEN.matches(state))
        return entryUrl.substringBefore('#') + "#/anmeldung?code=$code&state=$state"
    }
}

/**
 * Accepts a callback only if this player started a sign-in for [catalogId] within [windowMs], and only once.
 * This stops a crafted link from pushing a foreign code into a game (login CSRF).
 */
class AuthGate(private val catalogId: String?, private val windowMs: Long = 10 * 60_000L) {
    private var startedAt: Long? = null

    fun started(now: Long) { startedAt = now }

    fun accept(client: String, now: Long): Rejection? {
        if (catalogId == null) return Rejection.NOT_CATALOG
        val at = startedAt ?: return Rejection.NOT_STARTED
        if (client != catalogId) return Rejection.OTHER_GAME
        if (now - at > windowMs || now < at) { startedAt = null; return Rejection.EXPIRED }
        startedAt = null
        return null
    }

    enum class Rejection(val text: String) {
        NOT_CATALOG("kein Katalogspiel"),
        NOT_STARTED("keine Anmeldung gestartet"),
        OTHER_GAME("anderes Spiel"),
        EXPIRED("Anmeldung zu alt"),
    }
}
