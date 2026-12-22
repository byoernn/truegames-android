package io.github.byoernn.truegames.model

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import java.security.SecureRandom
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Random

/**
 * Shared TrueGames diagnose format (truegames-core docs/diagnose.md, accepted 22.12.2026):
 * OTLP/HTTP JSON LogRecords for the collector truegames-diag, with the common redaction rules.
 * Pure Kotlin for unit tests.
 */
object DiagOtlp {
    const val ENDPOINT = "https://truegames-diag.byoernn.workers.dev/v1/logs"
    const val SERVICE = "truegames-app"
    const val MAX_RECORDS = 200
    const val MAX_BYTES = 64 * 1024
    const val MAX_BODY = 2048
    private const val MAX_STRING = 256
    private const val MAX_STACK = 4096

    /** Attribute keys the collector accepts (docs/diagnose.md 3.4). Everything else is dropped. */
    val ALLOWED_ATTRIBUTES = setOf(
        "event.name", "code.filepath", "code.lineno", "code.column", "exception.type", "exception.stacktrace",
        "url.path", "http.request.method", "http.response.status_code",
        "truegames.metric.name", "truegames.metric.value", "truegames.metric.unit",
        "truegames.tag", "truegames.entry_id", "truegames.room.mode", "user_agent.original",
    )

    data class Severity(val number: Int, val text: String)
    private val DEBUG = Severity(5, "DEBUG")
    private val INFO = Severity(9, "INFO")
    private val WARN = Severity(13, "WARN")
    private val ERROR = Severity(17, "ERROR")
    private val FATAL = Severity(21, "FATAL")

    /** One line of the local diagnose log. */
    data class Line(val timeNanos: Long, val tag: String, val text: String, val entryId: String?)

    // ---- Run id ----

    private const val RUN_ALPHABET = "23456789ABCDEFGHJKMNPQRSTUVWXYZ" // no 0/O, 1/I/L
    fun newRunId(random: Random = SecureRandom()): String = String(CharArray(10) { RUN_ALPHABET[random.nextInt(RUN_ALPHABET.length)] })
    fun isRunId(s: String?) = s != null && s.length == 10 && s.all { it in RUN_ALPHABET }

    // ---- Local log → lines ----

    private val LINE = Regex("""^(\d{4}-\d{2}-\d{2} \d{2}:\d{2}:\d{2}\.\d{3}) \[([^\]]{1,24})] (.*)$""")
    private val TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS")
    private val SESSION = Regex("""^Spielstart .* \(([A-Za-z0-9._-]{1,80})\)$""")

    /** Parses the text log. A line belongs to the game started by the last "Spielstart … (id)" section. */
    fun parse(log: String, zone: ZoneId): List<Line> {
        var entry: String? = null
        return log.lineSequence().mapNotNull { raw ->
            val m = LINE.matchEntire(raw) ?: return@mapNotNull null
            val (time, tag, text) = m.destructured
            val nanos = runCatching {
                val i = LocalDateTime.parse(time, TIME).atZone(zone).toInstant()
                i.epochSecond * 1_000_000_000L + i.nano
            }.getOrNull() ?: return@mapNotNull null
            if (tag == "----") entry = SESSION.matchEntire(text)?.groupValues?.get(1)
            val line = Line(nanos, tag, text, entry)
            if (tag == "app" && text.endsWith("(wird beendet)")) entry = null
            line
        }.toList()
    }

    fun severity(tag: String): Severity = when {
        tag == "absturz" || tag == "spiel.fatal" -> FATAL
        tag == "js-error" || tag == "spiel.error" -> ERROR
        tag in setOf("js-warning", "netz", "http", "ssl", "spiel.warn") -> WARN
        tag == "js-debug" || tag == "spiel.debug" -> DEBUG
        else -> INFO
    }

    // ---- Redaction (docs/diagnose.md 4) ----

    private val URL = Regex("""https?://[^\s"'<>)\]]+""")
    private val PROBE_TEXT = Regex(""" text=(\d+) "[^"]*"""")
    private val BEARER = Regex("""(?i)\bBearer\s+\S+""")
    private val SIGNED = Regex("""[A-Za-z0-9_-]{8,}\.[A-Za-z0-9_-]{8,}\.[A-Za-z0-9_-]{8,}""")
    private val LONG_TOKEN = Regex("""[A-Za-z0-9_-]{33,}""")
    private val PARTY_PATH = Regex("""#/spiel/[A-Za-z0-9]{6}""")
    private val CODE_PARAM = Regex("""\bcode=[^\s&#"']+""")

    /** Removes query and fragment of URLs, the page text sample, tokens and party codes; caps the length. */
    fun redact(s: String, max: Int = MAX_BODY): String {
        var t = URL.replace(s) { it.value.substringBefore('#').substringBefore('?') }
        t = PROBE_TEXT.replace(t) { " text=${it.groupValues[1]}" }
        t = BEARER.replace(t, "Bearer [redacted]")
        t = SIGNED.replace(t, "[redacted]")
        t = LONG_TOKEN.replace(t, "[redacted]")
        t = PARTY_PATH.replace(t, "#/spiel/[code]")
        t = CODE_PARAM.replace(t, "code=[code]")
        return if (t.length > max) t.take(max - 1) + "…" else t
    }

    // ---- Lines → OTLP requests ----

    private fun str(k: String, v: String) = buildJsonObject { put("key", k); put("value", buildJsonObject { put("stringValue", v) }) }

    private fun record(line: Line): JsonObject {
        val sev = severity(line.tag)
        val attrs = mutableListOf<Pair<String, String>>("truegames.tag" to line.tag)
        line.entryId?.let { attrs += "truegames.entry_id" to it }
        var body = line.text
        if (line.tag.startsWith("spiel.")) {
            // Game entries are stored as "event | body | k=v; k=v" (see gameLines).
            val parts = line.text.split(" | ", limit = 3)
            attrs += "event.name" to parts[0]
            body = parts.getOrElse(1) { "" }
            parts.getOrNull(2)?.split("; ")?.forEach { kv ->
                val k = kv.substringBefore('=')
                if (k in ALLOWED_ATTRIBUTES && k !in setOf("truegames.tag", "truegames.entry_id", "event.name")) attrs += k to kv.substringAfter('=')
            }
        } else attrs += "event.name" to (if (line.tag == "----") "app.section" else "app.${line.tag}")
        return buildJsonObject {
            put("timeUnixNano", line.timeNanos.toString())
            put("severityNumber", sev.number)
            put("severityText", sev.text)
            put("body", buildJsonObject { put("stringValue", redact(body)) })
            put("attributes", buildJsonArray {
                attrs.forEach { (k, v) -> add(str(k, redact(v, if (k == "exception.stacktrace") MAX_STACK else MAX_STRING))) }
            })
        }
    }

    private fun request(resource: Map<String, String>, records: List<JsonObject>): String = Json.encodeToString(JsonObject.serializer(), buildJsonObject {
        put("resourceLogs", buildJsonArray {
            add(buildJsonObject {
                put("resource", buildJsonObject { put("attributes", buildJsonArray { resource.forEach { (k, v) -> add(str(k, v)) } }) })
                put("scopeLogs", buildJsonArray {
                    add(buildJsonObject {
                        put("scope", buildJsonObject { put("name", "truegames.diag"); put("version", "1") })
                        put("logRecords", JsonArray(records))
                    })
                })
            })
        })
    })

    /**
     * Builds the requests for [lines]: each at most [MAX_RECORDS] records and [MAX_BYTES] bytes.
     * [resource] must contain service.name, service.version and truegames.run.
     */
    fun requests(lines: List<Line>, resource: Map<String, String>): List<String> {
        require(listOf("service.name", "service.version", "truegames.run").all { it in resource })
        val overhead = request(resource, emptyList()).toByteArray().size + 16
        val out = mutableListOf<String>()
        var batch = mutableListOf<JsonObject>()
        var bytes = overhead
        for (line in lines) {
            val rec = record(line)
            val size = rec.toString().toByteArray().size + 1
            if (batch.isNotEmpty() && (batch.size >= MAX_RECORDS || bytes + size > MAX_BYTES)) {
                out += request(resource, batch); batch = mutableListOf(); bytes = overhead
            }
            batch += rec; bytes += size
        }
        if (batch.isNotEmpty()) out += request(resource, batch)
        return out
    }

    /** Redacted one-line preview of a log line, as the user sees it before sending. */
    fun preview(line: Line) = "${severity(line.tag).text} [${line.tag}] ${redact(line.text, 200)}"

    // ---- Messages from games via window.TrueGames (docs/diagnose.md 7) ----

    /**
     * Parses `{"type":"diag","records":[…OTLP LogRecords…]}` from a game. Returns tag/text pairs for the local
     * log (tag `spiel.<severity>`, text `event | body | k=v; …`), or null if the message is not a valid diag message.
     */
    fun gameLines(message: String?): List<Pair<String, String>>? {
        if (message == null || message.toByteArray().size > MAX_BYTES) return null
        val root = runCatching { Json.parseToJsonElement(message) }.getOrNull() as? JsonObject ?: return null
        if ((root["type"] as? JsonPrimitive)?.contentOrNull != "diag") return null
        val records = root["records"] as? JsonArray ?: return null
        if (records.size > MAX_RECORDS) return null
        return records.mapNotNull { el ->
            val r = el as? JsonObject ?: return@mapNotNull null
            val sevText = (r["severityText"] as? JsonPrimitive)?.contentOrNull?.uppercase()
            val sevNum = (r["severityNumber"] as? JsonPrimitive)?.intOrNull
            val sev = when {
                sevText == "FATAL" || (sevNum ?: 0) >= 21 -> "fatal"
                sevText == "ERROR" || (sevNum ?: 0) >= 17 -> "error"
                sevText == "WARN" || sevText == "WARNING" || (sevNum ?: 0) >= 13 -> "warn"
                sevText == "DEBUG" || (sevNum != null && sevNum in 1..8) -> "debug"
                else -> "info"
            }
            val body = ((r["body"] as? JsonObject)?.get("stringValue") as? JsonPrimitive)?.contentOrNull.orEmpty()
            val attrs = (r["attributes"] as? JsonArray).orEmpty().mapNotNull { a ->
                val o = a as? JsonObject ?: return@mapNotNull null
                val key = (o["key"] as? JsonPrimitive)?.contentOrNull ?: return@mapNotNull null
                if (key !in ALLOWED_ATTRIBUTES || key == "truegames.tag" || key == "truegames.entry_id") return@mapNotNull null
                val value = anyValue(o["value"]) ?: return@mapNotNull null
                key to redact(value, if (key == "exception.stacktrace") MAX_STACK else MAX_STRING).replace(" | ", " / ").replace("; ", ", ")
            }
            val event = attrs.firstOrNull { it.first == "event.name" }?.second ?: "spiel"
            val rest = attrs.filter { it.first != "event.name" }.joinToString("; ") { "${it.first}=${it.second}" }
            "spiel.$sev" to "$event | ${redact(body).replace(" | ", " / ")} | $rest"
        }
    }

    private fun anyValue(v: JsonElement?): String? {
        val o = v as? JsonObject ?: return null
        (o["stringValue"] as? JsonPrimitive)?.contentOrNull?.let { return it }
        (o["intValue"] as? JsonPrimitive)?.contentOrNull?.let { return it }
        (o["doubleValue"] as? JsonPrimitive)?.contentOrNull?.let { return it }
        (o["boolValue"] as? JsonPrimitive)?.booleanOrNull?.let { return it.toString() }
        return null
    }
}
