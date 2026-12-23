package io.github.byoernn.truegames.player

import android.util.Base64
import org.json.JSONObject

/**
 * Files for games via window.TrueGames (truegames-core docs/architektur.md 8.9, E23). Pure logic, unit-tested.
 * Saving: the game sends `saveFile`, the player opens the Android "save as" dialog. Opening: `<input type=file>`
 * opens the Android file picker. Nothing is written or read without the player's choice in a system dialog.
 */
object GameFiles {
    const val API_VERSION = 2
    const val MAX_BYTES = 5_000_000
    /** Longest message the player reads: base64 of [MAX_BYTES] plus the JSON around it. */
    const val MAX_MESSAGE_CHARS = 8 * 1024 * 1024
    val MIME_TYPES = setOf("application/json", "text/plain", "application/octet-stream")
    private val NAME = Regex("""^[A-Za-z0-9._ -]{1,100}$""")
    private val ID = Regex("""^[A-Za-z0-9._:-]{1,64}$""")

    data class SaveRequest(val id: String, val name: String, val mime: String, val bytes: ByteArray)

    sealed interface Parsed {
        data class Ok(val request: SaveRequest) : Parsed
        /** [id] is null when the message carries no usable id; the player then cannot answer. */
        data class Rejected(val id: String?, val error: String) : Parsed
    }

    /** Type of a window.TrueGames message, or null if it is no JSON object with a string "type". */
    fun typeOf(message: String?): String? {
        if (message == null || message.length > MAX_MESSAGE_CHARS) return null
        return runCatching { JSONObject(message).optString("type").ifEmpty { null } }.getOrNull()
    }

    fun parseSave(message: String): Parsed {
        val o = runCatching { JSONObject(message) }.getOrNull() ?: return Parsed.Rejected(null, BAD_REQUEST)
        val id = o.optString("id").takeIf { ID.matches(it) }
        if (o.optString("type") != "saveFile" || id == null) return Parsed.Rejected(id, BAD_REQUEST)
        val name = o.optString("name")
        val mime = o.optString("mime")
        val encoding = o.optString("encoding", "utf8")
        if (!NAME.matches(name) || name.startsWith(".") || mime !in MIME_TYPES || !o.has("data")) return Parsed.Rejected(id, BAD_REQUEST)
        val data = o.optString("data")
        val bytes = when (encoding) {
            "utf8" -> data.toByteArray(Charsets.UTF_8)
            "base64" -> runCatching { Base64.decode(data, Base64.DEFAULT) }.getOrNull() ?: return Parsed.Rejected(id, BAD_REQUEST)
            else -> return Parsed.Rejected(id, BAD_REQUEST)
        }
        if (bytes.size > MAX_BYTES) return Parsed.Rejected(id, TOO_LARGE)
        return Parsed.Ok(SaveRequest(id, name, mime, bytes))
    }

    /** Answer to the game: `{type:'saveFileResult', id, ok:true}` or `{…, ok:false, error}`. */
    fun result(id: String, error: String? = null): String = JSONObject().apply {
        put("type", "saveFileResult"); put("id", id); put("ok", error == null)
        if (error != null) put("error", error)
    }.toString()

    /**
     * MIME types for the file picker from `<input accept>`: types such as "application/json" or "image/ *" stay,
     * extensions such as ".json" are mapped with [mimeOf]. An unknown extension or no accept at all gives "* / *".
     */
    fun pickerTypes(accept: Array<String>?, mimeOf: (String) -> String?): Array<String> {
        val items = accept.orEmpty().flatMap { it.split(',') }.map { it.trim().lowercase() }.filter { it.isNotEmpty() }
        if (items.isEmpty()) return arrayOf("*/*")
        val types = items.map { item ->
            when {
                item.startsWith(".") -> mimeOf(item.drop(1)) ?: return arrayOf("*/*")
                item.contains('/') -> item
                else -> return arrayOf("*/*")
            }
        }.distinct()
        return types.toTypedArray()
    }

    const val CANCELLED = "cancelled"
    const val BUSY = "busy"
    const val TOO_LARGE = "too_large"
    const val BAD_REQUEST = "bad_request"
    const val WRITE_FAILED = "write_failed"
}
