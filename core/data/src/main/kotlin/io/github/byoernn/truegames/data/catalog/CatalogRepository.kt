package io.github.byoernn.truegames.data.catalog

import io.github.byoernn.truegames.data.config.EffectiveConfig
import io.github.byoernn.truegames.data.config.RemoteConfig
import io.github.byoernn.truegames.model.Catalog
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.time.Clock
import java.time.Duration
import java.time.Instant

/** Where the catalog lives and which keys the app trusts. Empty keys or URL: bundled catalog only. */
data class CatalogSettings(
    val baseUrl: String?,
    val catalogKeys: List<String>,
    val configKeys: List<String>,
    val bundledImageBase: String = "file:///android_asset/catalog/",
    val refreshAfter: Duration = Duration.ofHours(6),
)

enum class CatalogSource { BUNDLED, CACHE, NETWORK }

data class CatalogState(
    val catalog: Catalog,
    val source: CatalogSource,
    /** Prefix for relative image paths (spec: images only from the catalog host). */
    val imageBase: String,
    val expired: Boolean,
    val fetchedAt: Instant?,
    val config: EffectiveConfig,
) {
    fun imageUrl(path: String) = imageBase.trimEnd('/') + "/" + path.trimStart('/')
}

sealed interface RefreshResult {
    data object Skipped : RefreshResult
    data object NotModified : RefreshResult
    data class Updated(val version: Long) : RefreshResult
    data class Rejected(val reason: String) : RefreshResult
    data class Failed(val error: String) : RefreshResult
}

/**
 * Loads the bundled fallback, the verified cache and the network copy (spec FR-2, 7.4).
 * A downloaded catalog replaces the current one only if CatalogAcceptance accepts it.
 */
class CatalogRepository(
    private val dir: File,
    private val bundled: () -> ByteArray,
    private val http: OkHttpClient,
    private val settings: CatalogSettings,
    private val clock: Clock = Clock.systemUTC(),
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    @Serializable
    private data class Meta(
        val catalogVersion: Long = 0,
        val etag: String? = null,
        val fetchedAt: Long? = null,
        val baseUrl: String? = null,
        val configVersion: Long = 0,
        val configEtag: String? = null,
    )

    private val catalogVerifier = SignatureVerifier(settings.catalogKeys)
    private val configVerifier = SignatureVerifier(settings.configKeys)
    private val mutex = Mutex()
    private val catalogFile get() = File(dir, "catalog.v1.json")
    private val sigFile get() = File(dir, "catalog.v1.json.sig")
    private val configFile get() = File(dir, "config.v1.json")
    private val configSigFile get() = File(dir, "config.v1.json.sig")
    private val metaFile get() = File(dir, "meta.json")

    private val _state = MutableStateFlow(loadInitial())
    val state: StateFlow<CatalogState> = _state.asStateFlow()

    private var meta: Meta = readMeta()

    private fun readMeta(): Meta =
        runCatching { CatalogJson.decodeFromString(Meta.serializer(), metaFile.readText()) }.getOrDefault(Meta())

    private fun writeMeta(m: Meta) {
        meta = m
        atomicWrite(metaFile, CatalogJson.encodeToString(Meta.serializer(), m).toByteArray())
    }

    private fun loadInitial(): CatalogState {
        val m = readMeta()
        val now = clock.instant()
        val config = loadCachedConfig()
        // Cache is re-verified on every start: a tampered file on disk is never trusted.
        if (catalogFile.exists() && sigFile.exists() && m.baseUrl != null) {
            val r = CatalogAcceptance.evaluate(catalogFile.readBytes(), sigFile.readText(), catalogVerifier, storedVersion = 0, now = now)
            if (r is CatalogAcceptance.Result.Accepted) {
                return CatalogState(r.catalog, CatalogSource.CACHE, m.baseUrl, r.expired, m.fetchedAt?.let(Instant::ofEpochMilli), config)
            }
        }
        val catalog = CatalogAcceptance.parseBundled(bundled())
        val expired = runCatching { now.isAfter(Instant.parse(catalog.expiresAt)) }.getOrDefault(true)
        return CatalogState(catalog, CatalogSource.BUNDLED, settings.bundledImageBase, expired, null, config)
    }

    private fun loadCachedConfig(): EffectiveConfig {
        if (!configFile.exists()) return RemoteConfig.defaults()
        val r = RemoteConfig.evaluate(configFile.readBytes(), configSigFile.takeIf { it.exists() }?.readText(), configVerifier, storedVersion = 0)
        return (r as? RemoteConfig.Result.Accepted)?.config ?: RemoteConfig.defaults()
    }

    fun needsRefresh(): Boolean {
        val fetched = meta.fetchedAt ?: return true
        return Duration.between(Instant.ofEpochMilli(fetched), clock.instant()) > settings.refreshAfter
    }

    /** Refreshes catalog and config. Never throws; failures keep the current state. */
    suspend fun refresh(force: Boolean = false): RefreshResult = mutex.withLock {
        val base = settings.baseUrl?.takeIf { it.startsWith("https://") || it.startsWith("http://127.0.0.1") || it.startsWith("http://localhost") }
            ?: return RefreshResult.Skipped
        if (!force && !needsRefresh()) return RefreshResult.Skipped
        withContext(io) {
            dir.mkdirs()
            val result = runCatching { refreshCatalog(base.trimEnd('/') + "/") }.getOrElse { RefreshResult.Failed(it.message ?: it.javaClass.simpleName) }
            runCatching { refreshConfig(base.trimEnd('/') + "/") }
            result
        }
    }

    private fun refreshCatalog(base: String): RefreshResult {
        val req = Request.Builder().url(base + "catalog.v1.json").apply {
            if (meta.baseUrl == base) meta.etag?.let { header("If-None-Match", it) }
        }.build()
        http.newCall(req).execute().use { resp ->
            val now = clock.instant()
            if (resp.code == 304) {
                writeMeta(meta.copy(fetchedAt = now.toEpochMilli()))
                _state.value = _state.value.copy(fetchedAt = now)
                return RefreshResult.NotModified
            }
            if (!resp.isSuccessful) return RefreshResult.Failed("HTTP ${resp.code}")
            val bytes = resp.body.bytes()
            val etag = resp.header("ETag")
            val sig = http.newCall(Request.Builder().url(base + "catalog.v1.json.sig").build()).execute().use { s ->
                if (s.isSuccessful) s.body.string() else null
            }
            val stored = if (_state.value.source == CatalogSource.BUNDLED) 0 else _state.value.catalog.catalogVersion
            return when (val r = CatalogAcceptance.evaluate(bytes, sig, catalogVerifier, stored, now)) {
                is CatalogAcceptance.Result.Accepted -> {
                    atomicWrite(catalogFile, bytes)
                    atomicWrite(sigFile, sig!!.toByteArray())
                    writeMeta(meta.copy(catalogVersion = r.catalog.catalogVersion, etag = etag, fetchedAt = now.toEpochMilli(), baseUrl = base))
                    _state.value = _state.value.copy(catalog = r.catalog, source = CatalogSource.NETWORK, imageBase = base, expired = r.expired, fetchedAt = now)
                    RefreshResult.Updated(r.catalog.catalogVersion)
                }
                is CatalogAcceptance.Result.Rejected -> {
                    if (r.reason == CatalogAcceptance.Reason.SAME_VERSION) {
                        writeMeta(meta.copy(etag = etag, fetchedAt = now.toEpochMilli(), baseUrl = base))
                        _state.value = _state.value.copy(fetchedAt = now)
                        RefreshResult.NotModified
                    } else {
                        RefreshResult.Rejected(r.reason.name)
                    }
                }
            }
        }
    }

    private fun refreshConfig(base: String) {
        val req = Request.Builder().url(base + "config.v1.json").apply { meta.configEtag?.let { header("If-None-Match", it) } }.build()
        http.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return
            val bytes = resp.body.bytes()
            val etag = resp.header("ETag")
            val sig = http.newCall(Request.Builder().url(base + "config.v1.json.sig").build()).execute().use { s -> if (s.isSuccessful) s.body.string() else null }
            val r = RemoteConfig.evaluate(bytes, sig, configVerifier, meta.configVersion)
            if (r is RemoteConfig.Result.Accepted) {
                atomicWrite(configFile, bytes)
                atomicWrite(configSigFile, sig!!.toByteArray())
                writeMeta(meta.copy(configVersion = r.config.configVersion, configEtag = etag))
                _state.value = _state.value.copy(config = r.config)
            }
        }
    }

    private fun atomicWrite(target: File, bytes: ByteArray) {
        target.parentFile?.mkdirs()
        val tmp = File(target.parentFile, target.name + ".tmp")
        tmp.writeBytes(bytes)
        if (!tmp.renameTo(target)) {
            target.delete()
            tmp.renameTo(target)
        }
    }
}
