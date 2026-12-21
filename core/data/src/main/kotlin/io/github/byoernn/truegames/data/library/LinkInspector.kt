package io.github.byoernn.truegames.data.library

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URI
import java.util.concurrent.TimeUnit

/**
 * Reads name and icon of a page directly from the device (FR-6.3):
 * web manifest → OpenGraph → <title>. At most 5 redirects, 2 MB, 8 s.
 */
class LinkInspector(base: OkHttpClient) {
    private val client = base.newBuilder()
        .followRedirects(false).followSslRedirects(false)
        .callTimeout(8, TimeUnit.SECONDS)
        .cache(null)
        .build()
    private val json = Json { ignoreUnknownKeys = true }

    enum class Kind { MANIFEST, META, UNREACHABLE, NOT_HTML }

    data class Result(
        val kind: Kind,
        val finalUrl: String,
        /** Set when a redirect ended on another host (FR-6.5). */
        val redirectedTo: String? = null,
        val title: String? = null,
        val iconUrl: String? = null,
        val orientation: String? = null,
    )

    suspend fun inspect(url: String): Result = withContext(Dispatchers.IO) {
        val startHost = URI(url).host?.lowercase()
        var current = url
        var page: Fetched? = null
        for (hop in 0..MAX_REDIRECTS) {
            val f = fetch(current) ?: return@withContext Result(Kind.UNREACHABLE, url)
            if (f.code in 300..399) {
                val loc = f.location ?: return@withContext Result(Kind.UNREACHABLE, url)
                if (hop == MAX_REDIRECTS) return@withContext Result(Kind.UNREACHABLE, url)
                current = URI(current).resolve(loc).toString()
                continue
            }
            page = f
            break
        }
        val p = page ?: return@withContext Result(Kind.UNREACHABLE, url)
        val host = URI(current).host?.lowercase()
        val redirected = current.takeIf { host != startHost }
        if (p.code !in 200..299) return@withContext Result(Kind.UNREACHABLE, current, redirected)
        if (p.contentType?.contains("html", ignoreCase = true) != true) return@withContext Result(Kind.NOT_HTML, current, redirected)

        val meta = HtmlMeta.parse(p.body)
        val manifest = meta.manifestHref?.let { href ->
            val murl = URI(current).resolve(href).toString()
            fetch(murl)?.takeIf { it.code in 200..299 }?.let { parseManifest(it.body, murl) }
        }
        if (manifest?.name != null) {
            Result(Kind.MANIFEST, current, redirected, manifest.name.take(40), manifest.icon ?: meta.icon?.let { URI(current).resolve(it).toString() }, manifest.orientation)
        } else {
            val title = (meta.ogTitle ?: meta.title)?.take(40)
            val icon = (meta.icon ?: meta.ogImage)?.let { runCatching { URI(current).resolve(it).toString() }.getOrNull() }
            Result(Kind.META, current, redirected, title, icon)
        }
    }

    private class Fetched(val code: Int, val location: String?, val contentType: String?, val body: String)

    private fun fetch(url: String): Fetched? = runCatching {
        client.newCall(Request.Builder().url(url).header("Accept", "text/html,application/manifest+json,*/*;q=0.5").build()).execute().use { r ->
            val src = r.body.source()
            src.request(MAX_BYTES)
            val bytes = src.buffer.readByteArray(minOf(src.buffer.size, MAX_BYTES))
            Fetched(r.code, r.header("Location"), r.header("Content-Type"), String(bytes, Charsets.UTF_8))
        }
    }.getOrNull()

    private class Manifest(val name: String?, val icon: String?, val orientation: String?)

    private fun parseManifest(text: String, base: String): Manifest? {
        val o = runCatching { json.parseToJsonElement(text) }.getOrNull() as? JsonObject ?: return null
        fun str(k: String) = (o[k] as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim()?.takeIf { it.isNotEmpty() }
        val icons = (o["icons"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
        val best = icons.maxByOrNull { ic ->
            ((ic["sizes"] as? JsonPrimitive)?.content ?: "").split(' ').maxOfOrNull { it.substringBefore('x').toIntOrNull() ?: 0 } ?: 0
        }
        val icon = (best?.get("src") as? JsonPrimitive)?.content?.let { runCatching { URI(base).resolve(it).toString() }.getOrNull() }
        val orientation = when (str("orientation")?.substringBefore('-')) {
            "portrait" -> "portrait"; "landscape" -> "landscape"; else -> null
        }
        return Manifest(str("short_name") ?: str("name"), icon, orientation)
    }

    companion object {
        const val MAX_REDIRECTS = 5
        const val MAX_BYTES = 2L * 1024 * 1024
    }
}

/** Minimal, tolerant extraction of the few tags FR-6 needs. */
internal object HtmlMeta {
    data class Meta(val manifestHref: String?, val ogTitle: String?, val ogImage: String?, val title: String?, val icon: String?)

    private val TAG = Regex("""<(link|meta)\b([^>]*)>""", RegexOption.IGNORE_CASE)
    private val ATTR = Regex("""([a-zA-Z:-]+)\s*=\s*("([^"]*)"|'([^']*)'|([^\s>]+))""")
    private val TITLE = Regex("""<title[^>]*>(.*?)</title>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))

    fun parse(html: String): Meta {
        var manifest: String? = null; var ogTitle: String? = null; var ogImage: String? = null; var icon: String? = null
        TAG.findAll(html).forEach { m ->
            val attrs = ATTR.findAll(m.groupValues[2]).associate { a ->
                a.groupValues[1].lowercase() to unescape(a.groupValues[3].ifEmpty { a.groupValues[4].ifEmpty { a.groupValues[5] } })
            }
            when (m.groupValues[1].lowercase()) {
                "link" -> {
                    val rel = attrs["rel"]?.lowercase()?.split(' ').orEmpty()
                    val href = attrs["href"]
                    if ("manifest" in rel && manifest == null) manifest = href
                    if (("apple-touch-icon" in rel) || ("icon" in rel && icon == null)) icon = href
                }
                "meta" -> when (attrs["property"] ?: attrs["name"]) {
                    "og:title" -> ogTitle = attrs["content"]
                    "og:image" -> ogImage = attrs["content"]
                }
            }
        }
        val title = TITLE.find(html)?.groupValues?.get(1)?.let(::unescape)?.trim()?.replace(Regex("\\s+"), " ")
        return Meta(manifest, ogTitle?.trim()?.ifEmpty { null }, ogImage, title?.ifEmpty { null }, icon)
    }

    private fun unescape(s: String) = s.replace("&amp;", "&").replace("&quot;", "\"").replace("&#39;", "'").replace("&lt;", "<").replace("&gt;", ">")
}
