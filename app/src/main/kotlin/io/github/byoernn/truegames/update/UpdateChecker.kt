package io.github.byoernn.truegames.update

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.byoernn.truegames.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

/**
 * A newer stable release on GitHub. [download] is the APK, or the release page if it has none.
 * [sha256] and [size] come from GitHub's answer; without them the app cannot check the file itself.
 */
data class AvailableUpdate(
    val version: String,
    val download: String,
    val page: String,
    val notes: String,
    val sha256: String? = null,
    val size: Long = 0,
) {
    /** The app can download and check the APK itself; otherwise the browser takes over. */
    val installable: Boolean get() = sha256 != null && size > 0 && download != page
}

/** Pure parts of the update check, unit-tested. */
object UpdateLogic {
    private val sha256 = Regex("""^sha256:([0-9a-f]{64})$""")
    private val semver = Regex("""^v?(\d+)\.(\d+)\.(\d+)$""")

    /** x.y.z of a version name, ignoring suffixes such as "-beta" or "-debug"; null if it has none. */
    fun parts(version: String): List<Int>? =
        semver.find(version.trim().substringBefore('-'))?.groupValues?.drop(1)?.map(String::toInt)

    fun isNewer(remote: String, current: String): Boolean {
        val r = parts(remote) ?: return false
        val c = parts(current) ?: return false
        for (i in 0..2) if (r[i] != c[i]) return r[i] > c[i]
        return false
    }

    /** Reads GitHub's releases/latest answer (which never returns drafts or pre-releases). */
    fun parse(json: String, current: String): AvailableUpdate? {
        val o = JSONObject(json)
        if (o.optBoolean("draft") || o.optBoolean("prerelease")) return null
        val tag = o.optString("tag_name")
        if (!isNewer(tag, current)) return null
        val page = o.optString("html_url").takeIf { it.startsWith("https://github.com/") } ?: return null
        val assets = o.optJSONArray("assets")
        var apk: String? = null
        var digest: String? = null
        var size = 0L
        if (assets != null) for (i in 0 until assets.length()) {
            val a = assets.getJSONObject(i)
            val url = a.optString("browser_download_url")
            if (a.optString("name").endsWith(".apk") && url.startsWith("https://github.com/")) {
                apk = url
                digest = sha256.find(a.optString("digest"))?.groupValues?.get(1)
                size = a.optLong("size")
                break
            }
        }
        return AvailableUpdate(tag.trimStart('v'), apk ?: page, page, o.optString("body").take(2000), digest, size)
    }
}

/**
 * GitHub build only (BuildConfig.UPDATE_REPO set): asks api.github.com at every app start whether a newer
 * release exists, at most once per [MIN_INTERVAL_MS] (GitHub allows 60 requests per hour without login).
 * It only looks; [UpdateInstaller] downloads the APK when the user asks for it.
 */
@Singleton
class UpdateChecker @Inject constructor(
    @ApplicationContext context: Context,
    private val http: OkHttpClient,
) {
    private val prefs = context.getSharedPreferences("update", Context.MODE_PRIVATE)
    private val _available = MutableStateFlow<AvailableUpdate?>(null)
    /** For the banner: newer release, unless the user postponed this version. */
    val available: StateFlow<AvailableUpdate?> = _available
    private val _latest = MutableStateFlow<AvailableUpdate?>(null)
    /** For the red dot on the settings tab and the settings card: newer release, postponed or not. */
    val latest: StateFlow<AvailableUpdate?> = _latest

    val enabled: Boolean get() = BuildConfig.UPDATE_REPO.isNotBlank()

    /** Version the user postponed with "Later"; the banner returns with the next version. */
    fun dismiss() {
        _available.value?.let { prefs.edit().putString(KEY_DISMISSED, it.version).apply() }
        _available.value = null
    }

    fun isDismissed(u: AvailableUpdate) = prefs.getString(KEY_DISMISSED, null) == u.version

    /** @param force from the settings button: ignores the time limit and a postponed version. Returns null when up to date. */
    suspend fun check(force: Boolean = false): Result<AvailableUpdate?> {
        if (!enabled) return Result.success(null)
        val now = System.currentTimeMillis()
        if (!force && now - prefs.getLong(KEY_LAST, 0) in 0 until MIN_INTERVAL_MS) {
            val cached = prefs.getString(KEY_CACHE, null)?.let { runCatching { UpdateLogic.parse(it, BuildConfig.VERSION_NAME) }.getOrNull() }
            _latest.value = cached
            _available.value = cached?.takeUnless(::isDismissed)
            return Result.success(cached)
        }
        return withContext(Dispatchers.IO) {
            runCatching {
                val req = Request.Builder()
                    .url("https://api.github.com/repos/${BuildConfig.UPDATE_REPO}/releases/latest")
                    .header("Accept", "application/vnd.github+json")
                    .build()
                http.newCall(req).execute().use { resp ->
                    val body = when {
                        resp.code == 404 -> null // no release yet
                        resp.isSuccessful -> resp.body.string()
                        else -> error("HTTP ${resp.code}")
                    }
                    prefs.edit().putLong(KEY_LAST, now).putString(KEY_CACHE, body).apply()
                    val u = body?.let { UpdateLogic.parse(it, BuildConfig.VERSION_NAME) }
                    _latest.value = u
                    _available.value = u?.takeUnless { !force && isDismissed(it) }
                    u
                }
            }
        }
    }

    private companion object {
        const val MIN_INTERVAL_MS = 15 * 60 * 1000L
        const val KEY_LAST = "lastCheck"
        const val KEY_CACHE = "lastAnswer"
        const val KEY_DISMISSED = "dismissed"
    }
}
