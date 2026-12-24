package io.github.byoernn.truegames.parental

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.io.File

/** Parental mode: only [ExternalOpener] may lead out of the app. A new direct start must fail here. */
class ExternalLinksTest {
    private val source = File("src/main/kotlin")
    private val start = Regex("""\b(startActivity|startActivities|launchUrl|openUri)\(|CustomTabsIntent""")
    /** Own screens, and own apps after the check in LaunchActivity.mayStart. */
    private val inside = listOf("LaunchActivity.intent(", "Intent(this, MainActivity::class.java)", "startActivity(launch.addFlags(")

    @Test fun nothingElseStartsActivities() {
        val files = source.walkTopDown().filter { it.extension == "kt" }.toList()
        assertThat(files.size).isGreaterThan(20)
        val hits = files.filter { it.name != "ExternalOpener.kt" }.flatMap { f ->
            f.readLines().filter { l -> start.containsMatchIn(l) && inside.none { it in l } }.map { "${f.name}: ${it.trim()}" }
        }
        assertThat(hits).isEmpty()
    }
}
