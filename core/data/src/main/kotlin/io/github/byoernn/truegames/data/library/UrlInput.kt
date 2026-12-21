package io.github.byoernn.truegames.data.library

import java.net.URI

/** URL handling for FR-6 (add by link) and FR-5a (edit). Pure, unit-tested. */
object UrlInput {
    private val FIRST_URL = Regex("""https?://[^\s<>"'«»“”]+""", RegexOption.IGNORE_CASE)
    private val HOSTLIKE = Regex("""^[\w.-]+\.[a-z]{2,}(:\d+)?(/\S*)?$""", RegexOption.IGNORE_CASE)
    private val TRAILING = ".,;:!?)]}"

    /** Share intent text or typed input → candidate URL, or null. */
    fun extract(text: String?): String? {
        val t = text?.trim().orEmpty()
        if (t.isEmpty()) return null
        FIRST_URL.find(t)?.let { return it.value.trimEnd { c -> c in TRAILING } }
        val single = t.split(Regex("\\s+")).singleOrNull() ?: return null
        return when {
            single.startsWith("localhost", ignoreCase = true) -> "https://$single"
            HOSTLIKE.matches(single) || isIpLiteral(single.substringBefore('/').substringBefore(':')) -> "https://$single"
            else -> null
        }
    }

    sealed interface Check {
        data class Ok(val url: String, val host: String, val insecure: Boolean, val privateHost: Boolean) : Check
        data object Invalid : Check
    }

    fun check(input: String): Check {
        val candidate = extract(input) ?: return Check.Invalid
        val uri = runCatching { URI(candidate) }.getOrNull() ?: return Check.Invalid
        val scheme = uri.scheme?.lowercase()
        val host = uri.host?.lowercase()?.trimEnd('.')
        if (scheme !in setOf("http", "https") || host.isNullOrEmpty() || uri.userInfo != null) return Check.Invalid
        return Check.Ok(candidate, host, insecure = scheme == "http", privateHost = isPrivate(host))
    }

    /** Key for duplicate detection: lower-case scheme/host, no fragment, no trailing slash, default port dropped. */
    fun key(url: String): String {
        val uri = runCatching { URI(url) }.getOrNull() ?: return url.trim().lowercase()
        val scheme = uri.scheme?.lowercase() ?: "https"
        val port = uri.port.takeIf { it != -1 && !(scheme == "https" && it == 443) && !(scheme == "http" && it == 80) }
        val path = (uri.rawPath ?: "").trimEnd('/')
        val query = uri.rawQuery?.let { "?$it" } ?: ""
        return "$scheme://${uri.host?.lowercase()}${port?.let { ":$it" } ?: ""}$path$query"
    }

    fun isPrivate(host: String): Boolean {
        val h = host.lowercase()
        if (h == "localhost" || h.endsWith(".localhost") || h.endsWith(".local") || h == "::1" || h == "[::1]") return true
        val p = h.split('.').mapNotNull { it.toIntOrNull() }
        if (p.size != 4 || !isIpLiteral(h)) return false
        return p[0] == 10 || p[0] == 127 || (p[0] == 192 && p[1] == 168) || (p[0] == 172 && p[1] in 16..31) || (p[0] == 169 && p[1] == 254)
    }

    private fun isIpLiteral(s: String) = Regex("""^\d{1,3}(\.\d{1,3}){3}$""").matches(s)
}
