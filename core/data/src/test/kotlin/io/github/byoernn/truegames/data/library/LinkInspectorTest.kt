package io.github.byoernn.truegames.data.library

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Before
import org.junit.Test

class LinkInspectorTest {
    private val server = MockWebServer()
    private val inspector = LinkInspector(OkHttpClient())

    @Before fun start() = server.start()
    @After fun stop() = server.close()

    private fun html(body: String) = MockResponse.Builder().addHeader("Content-Type", "text/html; charset=utf-8").body(body).build()

    @Test fun manifestWins() = runTest {
        server.enqueue(html("""<html><head><title>Fallback</title><link rel="manifest" href="/app.webmanifest"><link rel=icon href=/fav.png></head></html>"""))
        server.enqueue(MockResponse.Builder().addHeader("Content-Type", "application/manifest+json")
            .body("""{"name":"Langer Name","short_name":"Kurz","orientation":"landscape-primary","icons":[{"src":"i48.png","sizes":"48x48"},{"src":"i512.png","sizes":"512x512"}]}""").build())
        val r = inspector.inspect(server.url("/game/").toString())
        assertThat(r.kind).isEqualTo(LinkInspector.Kind.MANIFEST)
        assertThat(r.title).isEqualTo("Kurz")
        assertThat(r.iconUrl).endsWith("/i512.png")
        assertThat(r.orientation).isEqualTo("landscape")
    }

    @Test fun openGraphThenTitle() = runTest {
        server.enqueue(html("""<head><meta property="og:title" content="Tom &amp; Jerry"><title>x</title></head>"""))
        assertThat(inspector.inspect(server.url("/").toString()).title).isEqualTo("Tom & Jerry")
        server.enqueue(html("<title>\n  Nur   Titel </title>"))
        val r = inspector.inspect(server.url("/").toString())
        assertThat(r.kind).isEqualTo(LinkInspector.Kind.META)
        assertThat(r.title).isEqualTo("Nur Titel")
    }

    @Test fun followsRedirectsOnSameHost() = runTest {
        server.enqueue(MockResponse.Builder().code(301).addHeader("Location", "/neu/").build())
        server.enqueue(html("<title>Ziel</title>"))
        val r = inspector.inspect(server.url("/alt").toString())
        assertThat(r.finalUrl).endsWith("/neu/")
        assertThat(r.redirectedTo).isNull()
    }

    @Test fun tooManyRedirectsIsUnreachable() = runTest {
        repeat(7) { server.enqueue(MockResponse.Builder().code(302).addHeader("Location", "/r$it").build()) }
        assertThat(inspector.inspect(server.url("/").toString()).kind).isEqualTo(LinkInspector.Kind.UNREACHABLE)
    }

    @Test fun notHtmlAndErrors() = runTest {
        server.enqueue(MockResponse.Builder().addHeader("Content-Type", "application/pdf").body("%PDF").build())
        assertThat(inspector.inspect(server.url("/a.pdf").toString()).kind).isEqualTo(LinkInspector.Kind.NOT_HTML)
        server.enqueue(MockResponse.Builder().code(404).build())
        assertThat(inspector.inspect(server.url("/x").toString()).kind).isEqualTo(LinkInspector.Kind.UNREACHABLE)
    }
}
