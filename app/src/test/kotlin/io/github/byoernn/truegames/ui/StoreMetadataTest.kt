package io.github.byoernn.truegames.ui

import com.google.common.truth.Truth.assertWithMessage
import org.junit.Test
import java.io.File
import javax.imageio.ImageIO

/** Play Console limits for the fastlane metadata (docs/store/README.md). */
class StoreMetadataTest {
    private val root = File("../fastlane/metadata/android")
    private val locales = listOf("de-DE", "en-US")
    private val limits = mapOf("title.txt" to 30, "short_description.txt" to 80, "full_description.txt" to 4000, "changelogs/1.txt" to 500)

    @Test fun textsExistAndFitPlayLimits() {
        for (loc in locales) for ((file, max) in limits) {
            val f = File(root, "$loc/$file")
            assertWithMessage("$loc/$file fehlt").that(f.exists()).isTrue()
            val len = f.readText().trimEnd('\n').length
            assertWithMessage("$loc/$file: $len Zeichen").that(len).isAtMost(max)
            assertWithMessage("$loc/$file leer").that(len).isGreaterThan(0)
        }
    }

    @Test fun noPromotionalWordsInTitle() {
        // Play metadata policy: no "free", "best", "#1", rankings or prices in the app name.
        val banned = Regex("(?i)\\b(free|kostenlos|gratis|best|beste|top|#1|nr\\. ?1|sale)\\b")
        for (loc in locales) {
            val title = File(root, "$loc/title.txt").readText()
            assertWithMessage("$loc title: $title").that(banned.containsMatchIn(title)).isFalse()
        }
    }

    @Test fun imagesHavePlaySizes() {
        for (loc in locales) {
            fun size(path: String) = ImageIO.read(File(root, "$loc/images/$path")).let { it.width to it.height }
            assertWithMessage("$loc icon").that(size("icon.png")).isEqualTo(512 to 512)
            assertWithMessage("$loc feature").that(size("featureGraphic.png")).isEqualTo(1024 to 500)
            val shots = File(root, "$loc/images/phoneScreenshots").listFiles { f -> f.extension == "png" }.orEmpty()
            assertWithMessage("$loc screenshots").that(shots.size).isIn(2..8)
            shots.forEach { s ->
                val img = ImageIO.read(s)
                val ratio = maxOf(img.width, img.height).toDouble() / minOf(img.width, img.height)
                assertWithMessage("${s.name} ratio").that(ratio).isAtMost(2.0)
                assertWithMessage("${s.name} min side").that(minOf(img.width, img.height)).isAtLeast(320)
            }
        }
    }
}
