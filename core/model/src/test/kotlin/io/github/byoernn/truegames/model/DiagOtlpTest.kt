package io.github.byoernn.truegames.model

import com.google.common.truth.Truth.assertThat
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Test
import java.time.ZoneId
import java.util.Random

class DiagOtlpTest {
    private val zone = ZoneId.of("Europe/Berlin")
    private val log = """
        TrueGames Diagnoseprotokoll
        2026-12-21 23:02:30.567 [----] Diagnosemodus eingeschaltet
        2026-12-21 23:02:56.157 [----] Spielstart Querschläger (cat-querschlaeger)
        2026-12-21 23:02:56.158 [webview] com.google.android.webview 159.0.8154.107
        2026-12-21 23:02:57.000 [js-error] TypeError: x is undefined (main.js:12)
        2026-12-21 23:02:58.000 [seite] 3 s: readyState=complete text=42 "Spieler Anna gegen Bob" canvas=[1080x2400]
        2026-12-21 23:02:59.000 [page] start https://kaesekaestchen.byoernn.workers.dev/#/anmeldung?code=Abc123&state=xyz
        2026-12-21 23:03:00.000 [absturz] Render-Prozess beendet
        2026-12-21 23:03:11.181 [app] pausiert (wird beendet)
        2026-12-21 23:03:12.000 [ui] danach
        kaputte Zeile
    """.trimIndent()
    private val resource = mapOf("service.name" to "truegames-app", "service.version" to "0.5.0", "truegames.run" to "DG7K3MQ9XF")

    @Test fun parsesLinesAndAssignsGame() {
        val lines = DiagOtlp.parse(log, zone)
        assertThat(lines).hasSize(9)
        assertThat(lines[0].entryId).isNull()
        assertThat(lines[2].entryId).isEqualTo("cat-querschlaeger")
        assertThat(lines[7].entryId).isEqualTo("cat-querschlaeger")
        assertThat(lines[8].entryId).isNull()
        // 23:02:30.567 in Berlin (UTC+1) = 22:02:30.567 UTC
        assertThat(lines[0].timeNanos).isEqualTo(1797890550567000000L)
    }

    @Test fun severityFromTag() {
        assertThat(DiagOtlp.severity("absturz").text).isEqualTo("FATAL")
        assertThat(DiagOtlp.severity("js-error").number).isEqualTo(17)
        assertThat(DiagOtlp.severity("netz").text).isEqualTo("WARN")
        assertThat(DiagOtlp.severity("page").text).isEqualTo("INFO")
    }

    @Test fun redactsUrlsProbeTokensAndCodes() {
        assertThat(DiagOtlp.redact("start https://a.example/p/#/anmeldung?code=Abc&state=x ok")).isEqualTo("start https://a.example/p/ ok")
        assertThat(DiagOtlp.redact("""x text=42 "Spieler Anna" y""")).isEqualTo("x text=42 y")
        assertThat(DiagOtlp.redact("Authorization: Bearer abc.def")).isEqualTo("Authorization: Bearer [redacted]")
        assertThat(DiagOtlp.redact("t=" + "a".repeat(40))).isEqualTo("t=[redacted]")
        assertThat(DiagOtlp.redact("eyJhbGciOi.eyJzdWIiOjE.SflKxwRJSM")).isEqualTo("[redacted]")
        assertThat(DiagOtlp.redact("Partie #/spiel/QXKZPM offen")).isEqualTo("Partie #/spiel/[code] offen")
        assertThat(DiagOtlp.redact("code=K7TQ2M")).isEqualTo("code=[code]")
        assertThat(DiagOtlp.redact("io.github.byoernn.truegames.github 0.5.0")).isEqualTo("io.github.byoernn.truegames.github 0.5.0")
        assertThat(DiagOtlp.redact("ab ".repeat(1000)).length).isEqualTo(DiagOtlp.MAX_BODY)
    }

    @Test fun buildsOtlpRequest() {
        val req = DiagOtlp.requests(DiagOtlp.parse(log, zone), resource)
        assertThat(req).hasSize(1)
        val root = Json.parseToJsonElement(req[0]).jsonObject
        val rl = root["resourceLogs"]!!.jsonArray[0].jsonObject
        val res = rl["resource"]!!.jsonObject["attributes"]!!.jsonArray.associate {
            it.jsonObject["key"]!!.jsonPrimitive.content to it.jsonObject["value"]!!.jsonObject["stringValue"]!!.jsonPrimitive.content
        }
        assertThat(res).containsEntry("truegames.run", "DG7K3MQ9XF")
        val records = rl["scopeLogs"]!!.jsonArray[0].jsonObject["logRecords"]!!.jsonArray
        assertThat(records).hasSize(9)
        val crash = records[6].jsonObject
        assertThat(crash["severityText"]!!.jsonPrimitive.content).isEqualTo("FATAL")
        assertThat(crash["severityNumber"]!!.jsonPrimitive.content).isEqualTo("21")
        // nothing secret or personal in the whole request
        assertThat(req[0]).doesNotContain("Abc123")
        assertThat(req[0]).doesNotContain("Anna")
        assertThat(req[0]).contains("cat-querschlaeger")
        assertThat(req[0]).contains("\"app.section\"")
        assertThat(req[0]).doesNotContain("app.----")
    }

    @Test fun splitsIntoBoundedRequests() {
        val many = (0 until 450).map { DiagOtlp.Line(it.toLong(), "page", "x".repeat(300), null) }
        val req = DiagOtlp.requests(many, resource)
        assertThat(req.size).isAtLeast(3)
        req.forEach { r ->
            assertThat(r.toByteArray().size).isAtMost(DiagOtlp.MAX_BYTES)
            val n = (Json.parseToJsonElement(r).jsonObject["resourceLogs"]!!.jsonArray[0].jsonObject["scopeLogs"]!!.jsonArray[0]
                .jsonObject["logRecords"] as JsonArray).size
            assertThat(n).isAtMost(DiagOtlp.MAX_RECORDS)
        }
        val total = req.sumOf { r ->
            (Json.parseToJsonElement(r).jsonObject["resourceLogs"]!!.jsonArray[0].jsonObject["scopeLogs"]!!.jsonArray[0]
                .jsonObject["logRecords"] as JsonArray).size
        }
        assertThat(total).isEqualTo(450)
    }

    @Test fun runIdHas10UnambiguousCharacters() {
        val id = DiagOtlp.newRunId(Random(1))
        assertThat(DiagOtlp.isRunId(id)).isTrue()
        assertThat(id).doesNotContainMatch("[01ILO]")
    }

    @Test fun gameMessageBecomesLogLinesAndBackToOtlp() {
        val msg = """{"type":"diag","records":[
            {"severityText":"ERROR","body":{"stringValue":"WebSocket zu https://k.example/ws?token=geheim"},
             "attributes":[{"key":"event.name","value":{"stringValue":"net.error"}},
                           {"key":"http.response.status_code","value":{"intValue":"502"}},
                           {"key":"spieler.name","value":{"stringValue":"Anna"}}]},
            {"severityNumber":9,"body":{"stringValue":"ok"}}]}"""
        val lines = DiagOtlp.gameLines(msg)!!
        assertThat(lines[0]).isEqualTo("spiel.error" to "net.error | WebSocket zu https://k.example/ws | http.response.status_code=502")
        assertThat(lines[1].first).isEqualTo("spiel.info")
        val req = DiagOtlp.requests(lines.map { DiagOtlp.Line(1, it.first, it.second, "cat-k") }, resource)[0]
        assertThat(req).contains("\"net.error\"")
        assertThat(req).contains("http.response.status_code")
        assertThat(req).doesNotContain("Anna")
        assertThat(req).doesNotContain("geheim")
    }

    @Test fun rejectsInvalidGameMessages() {
        assertThat(DiagOtlp.gameLines(null)).isNull()
        assertThat(DiagOtlp.gameLines("kein json")).isNull()
        assertThat(DiagOtlp.gameLines("""{"type":"progress"}""")).isNull()
        assertThat(DiagOtlp.gameLines("""{"type":"diag","records":"x"}""")).isNull()
        assertThat(DiagOtlp.gameLines("""{"type":"diag","records":[""" + (1..201).joinToString(",") { "{}" } + "]}")).isNull()
        assertThat(DiagOtlp.gameLines("""{"type":"diag","records":[],"pad":"""" + "x".repeat(70_000) + "\"}")).isNull()
    }
}
