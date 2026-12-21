package io.github.byoernn.truegames.player

import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class DiagLogTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun writes_nothing_when_off() {
        val f = File(tmp.root, "d/log.txt")
        DiagLog(f, enabled = false).line("x", "hallo")
        assertThat(f.exists()).isFalse()
    }

    @Test fun one_line_per_entry_even_with_newlines() {
        val f = File(tmp.root, "d/log.txt")
        DiagLog(f, enabled = true).line("js-error", "a\nb")
        val lines = f.readLines()
        assertThat(lines).hasSize(1)
        assertThat(lines[0]).contains("[js-error] a ⏎ b")
    }

    @Test fun stays_bounded() {
        val f = File(tmp.root, "log.txt")
        val log = DiagLog(f, enabled = true)
        repeat(2_000) { log.line("t", "x".repeat(500)) }
        assertThat(f.length()).isAtMost(400_000L)
        assertThat(f.readText()).startsWith("… (älterer Teil gekürzt)")
    }
}
