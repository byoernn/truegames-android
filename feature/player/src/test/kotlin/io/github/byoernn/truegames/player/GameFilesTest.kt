package io.github.byoernn.truegames.player

import com.google.common.truth.Truth.assertThat
import org.json.JSONObject
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class) // android.util.Base64
class GameFilesTest {
    private fun msg(vararg pairs: Pair<String, Any>) = JSONObject(mapOf("type" to "saveFile", *pairs)).toString()

    @Test fun parsesUtf8Save() {
        val r = GameFiles.parseSave(msg("id" to "a1", "name" to "seelenriss-sicherung.json", "mime" to "application/json", "encoding" to "utf8", "data" to "{\"x\":\"ä\"}"))
        r as GameFiles.Parsed.Ok
        assertThat(r.request.name).isEqualTo("seelenriss-sicherung.json")
        assertThat(String(r.request.bytes, Charsets.UTF_8)).isEqualTo("{\"x\":\"ä\"}")
    }

    @Test fun decodesBase64() {
        val r = GameFiles.parseSave(msg("id" to "b", "name" to "s.bin", "mime" to "application/octet-stream", "encoding" to "base64", "data" to "AAEC/w=="))
        assertThat((r as GameFiles.Parsed.Ok).request.bytes.toList()).containsExactly(0.toByte(), 1.toByte(), 2.toByte(), 255.toByte()).inOrder()
    }

    @Test fun rejectsDangerousTypesAndNames() {
        fun err(vararg p: Pair<String, Any>) = (GameFiles.parseSave(msg(*p)) as GameFiles.Parsed.Rejected).error
        assertThat(err("id" to "1", "name" to "x.apk", "mime" to "application/vnd.android.package-archive", "data" to "x")).isEqualTo(GameFiles.BAD_REQUEST)
        assertThat(err("id" to "1", "name" to "../x.json", "mime" to "application/json", "data" to "x")).isEqualTo(GameFiles.BAD_REQUEST)
        assertThat(err("id" to "1", "name" to ".hidden", "mime" to "text/plain", "data" to "x")).isEqualTo(GameFiles.BAD_REQUEST)
        assertThat(err("id" to "1", "name" to "a".repeat(101), "mime" to "text/plain", "data" to "x")).isEqualTo(GameFiles.BAD_REQUEST)
        assertThat(err("id" to "1", "name" to "a.txt", "mime" to "text/plain", "encoding" to "hex", "data" to "x")).isEqualTo(GameFiles.BAD_REQUEST)
    }

    @Test fun rejectsTooLarge() {
        val r = GameFiles.parseSave(msg("id" to "big", "name" to "a.txt", "mime" to "text/plain", "data" to "x".repeat(GameFiles.MAX_BYTES + 1)))
        assertThat(r).isEqualTo(GameFiles.Parsed.Rejected("big", GameFiles.TOO_LARGE))
        assertThat(GameFiles.parseSave(msg("id" to "ok", "name" to "a.txt", "mime" to "text/plain", "data" to "x".repeat(GameFiles.MAX_BYTES)))).isInstanceOf(GameFiles.Parsed.Ok::class.java)
    }

    @Test fun missingIdCannotBeAnswered() {
        assertThat(GameFiles.parseSave(msg("name" to "a.txt", "mime" to "text/plain", "data" to "x"))).isEqualTo(GameFiles.Parsed.Rejected(null, GameFiles.BAD_REQUEST))
        assertThat(GameFiles.parseSave("kein json")).isEqualTo(GameFiles.Parsed.Rejected(null, GameFiles.BAD_REQUEST))
    }

    @Test fun resultFormat() {
        val ok = JSONObject(GameFiles.result("a1"))
        assertThat(listOf(ok.getString("type"), ok.getString("id"), ok.getBoolean("ok"), ok.has("error"))).containsExactly("saveFileResult", "a1", true, false).inOrder()
        val no = JSONObject(GameFiles.result("a1", GameFiles.CANCELLED))
        assertThat(listOf(no.getBoolean("ok"), no.getString("error"))).containsExactly(false, "cancelled").inOrder()
    }

    @Test fun typeOf() {
        assertThat(GameFiles.typeOf("""{"type":"diag","records":[]}""")).isEqualTo("diag")
        assertThat(GameFiles.typeOf("[1]")).isNull()
        assertThat(GameFiles.typeOf(null)).isNull()
    }

    @Test fun pickerTypes() {
        val map = mapOf("json" to "application/json", "txt" to "text/plain")
        assertThat(GameFiles.pickerTypes(null) { map[it] }).asList().containsExactly("*/*")
        assertThat(GameFiles.pickerTypes(arrayOf(".json,application/json", ".txt")) { map[it] }).asList().containsExactly("application/json", "text/plain")
        assertThat(GameFiles.pickerTypes(arrayOf(".sav")) { map[it] }).asList().containsExactly("*/*")
        assertThat(GameFiles.pickerTypes(arrayOf("")) { map[it] }).asList().containsExactly("*/*")
    }
}
