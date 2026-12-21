package io.github.byoernn.truegames.data

import com.google.common.truth.Truth.assertThat
import io.github.byoernn.truegames.data.catalog.CatalogRepository
import io.github.byoernn.truegames.data.catalog.CatalogSettings
import io.github.byoernn.truegames.data.catalog.CatalogSource
import io.github.byoernn.truegames.data.catalog.RefreshResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

class CatalogRepositoryTest {
    @get:Rule val tmp = TemporaryFolder()
    private val server = MockWebServer()
    private val files = mutableMapOf<String, String>() // path -> vector file
    private val m = Vectors.manifest
    private var clock = Clock.fixed(Instant.parse(m.now), ZoneOffset.UTC)

    @Before fun setUp() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val name = files[request.path!!.removePrefix("/")] ?: return MockResponse().setResponseCode(404)
                if (request.getHeader("If-None-Match") == "\"$name\"") return MockResponse().setResponseCode(304)
                return MockResponse().setBody(okio.Buffer().write(Vectors.bytes(name))).setHeader("ETag", "\"$name\"")
            }
        }
        server.start()
    }

    @After fun tearDown() = server.shutdown()

    private fun serve(catalog: String, sig: String? = "$catalog.sig") {
        files["catalog.v1.json"] = catalog
        if (sig != null) files["catalog.v1.json.sig"] = sig else files.remove("catalog.v1.json.sig")
    }

    private fun repo(dir: File = tmp.root, keys: List<String> = m.publicKeys.catalog) = CatalogRepository(
        dir = dir,
        bundled = { Vectors.bytes("catalog-fallback.json") },
        http = OkHttpClient(),
        settings = CatalogSettings(server.url("/").toString().replace("http://localhost", "http://127.0.0.1"), keys, m.publicKeys.config),
        clock = clock,
        io = Dispatchers.Unconfined,
    )

    @Test fun startsWithBundledCatalog() {
        val r = repo()
        assertThat(r.state.value.source).isEqualTo(CatalogSource.BUNDLED)
        assertThat(r.state.value.catalog.catalogVersion).isEqualTo(0)
        assertThat(r.state.value.imageUrl("assets/x/icon.webp")).isEqualTo("file:///android_asset/catalog/assets/x/icon.webp")
    }

    @Test fun acceptsSignedCatalog_andPersistsIt() = runTest {
        serve("catalog-valid.json")
        val r = repo()
        assertThat(r.refresh(force = true)).isEqualTo(RefreshResult.Updated(100))
        assertThat(r.state.value.source).isEqualTo(CatalogSource.NETWORK)
        assertThat(r.state.value.imageUrl("assets/a.webp")).startsWith("http://127.0.0.1")
        // A fresh instance loads the verified cache.
        assertThat(repo().state.value.source).isEqualTo(CatalogSource.CACHE)
        assertThat(repo().state.value.catalog.catalogVersion).isEqualTo(100)
    }

    @Test fun tamperedCatalog_keepsCurrent() = runTest {
        serve("catalog-tampered.json")
        val r = repo()
        assertThat(r.refresh(force = true)).isEqualTo(RefreshResult.Rejected("BAD_SIGNATURE"))
        assertThat(r.state.value.source).isEqualTo(CatalogSource.BUNDLED)
    }

    @Test fun missingSignature_rejected() = runTest {
        serve("catalog-valid.json", sig = null)
        assertThat(repo().refresh(force = true)).isEqualTo(RefreshResult.Rejected("BAD_SIGNATURE"))
    }

    @Test fun rollbackToLowerVersion_rejected() = runTest {
        serve("catalog-valid.json")
        val r = repo()
        r.refresh(force = true)
        serve("catalog-lower-version.json")
        assertThat(r.refresh(force = true)).isEqualTo(RefreshResult.Rejected("LOWER_VERSION"))
        assertThat(r.state.value.catalog.catalogVersion).isEqualTo(100)
    }

    @Test fun unknownMajor_rejected() = runTest {
        serve("catalog-unknown-major.json")
        assertThat(repo().refresh(force = true)).isEqualTo(RefreshResult.Rejected("UNKNOWN_MAJOR"))
    }

    @Test fun etagGives304() = runTest {
        serve("catalog-valid.json")
        val r = repo()
        r.refresh(force = true)
        assertThat(r.refresh(force = true)).isEqualTo(RefreshResult.NotModified)
    }

    @Test fun refreshSkippedWithin6Hours() = runTest {
        serve("catalog-valid.json")
        val r = repo()
        r.refresh(force = true)
        assertThat(r.refresh()).isEqualTo(RefreshResult.Skipped)
    }

    @Test fun tamperedCacheOnDisk_fallsBackToBundled() = runTest {
        serve("catalog-valid.json")
        repo().refresh(force = true)
        val f = File(tmp.root, "catalog.v1.json")
        f.writeText(f.readText().replace("\"durationMin\": 5", "\"durationMin\": 9"))
        assertThat(repo().state.value.source).isEqualTo(CatalogSource.BUNDLED)
    }

    @Test fun noKeysEmbedded_neverAcceptsNetwork() = runTest {
        serve("catalog-valid.json")
        val r = repo(keys = emptyList())
        assertThat(r.refresh(force = true)).isEqualTo(RefreshResult.Rejected("BAD_SIGNATURE"))
    }

    @Test fun signedConfigIsApplied_andClamped() = runTest {
        serve("catalog-valid.json")
        files["config.v1.json"] = "config-looser.json"
        files["config.v1.json.sig"] = "config-looser.json.sig"
        val r = repo()
        r.refresh(force = true)
        assertThat(r.state.value.config.blockedEntryIds).containsExactly("fx-blocked")
        assertThat(r.state.value.config.ads.maxPerDay).isEqualTo(4)
    }
}
