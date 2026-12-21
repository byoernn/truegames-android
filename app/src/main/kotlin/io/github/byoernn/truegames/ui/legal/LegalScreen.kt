package io.github.byoernn.truegames.ui.legal

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.byoernn.truegames.BuildConfig
import io.github.byoernn.truegames.R
import java.net.URI

/** FR-11.5 documents. Texts live in assets/legal/<doc>.<lang>.md. */
enum class LegalDoc(val file: String, val title: Int) {
    IMPRINT("impressum", R.string.legal_imprint),
    PRIVACY("datenschutz", R.string.legal_privacy),
    TERMS("nutzung", R.string.legal_terms),
    CURATION("kuratierung", R.string.legal_curation),
    LICENSES("lizenzen", R.string.legal_licenses),
}

object LegalText {
    fun load(context: Context, doc: LegalDoc, lang: String): String {
        val name = "legal/${doc.file}.$lang.md"
        val text = runCatching { context.assets.open(name) }.getOrElse { context.assets.open("legal/${doc.file}.de.md") }
            .bufferedReader().use { it.readText() }
        return fill(text, lang)
    }

    /** Owner data comes from Gradle properties, never from the repository (spec 8.0). */
    fun fill(text: String, lang: String): String {
        val missing = if (lang == "en") "(added before publication)" else "(wird vor der Veröffentlichung ergänzt)"
        val contact = BuildConfig.CONTACT_EMAIL.ifBlank { BuildConfig.REPORT_EMAIL }.ifBlank { missing }
        val host = runCatching { URI(BuildConfig.CATALOG_BASE_URL).host }.getOrNull()
            ?: if (lang == "en") "the catalog host" else "dem Katalog-Host"
        return text.replace("{{NAME}}", BuildConfig.LEGAL_NAME.ifBlank { missing })
            .replace("{{CONTACT}}", contact)
            .replace("{{CATALOG_HOST}}", host)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LegalScreen(doc: LegalDoc, lang: String, onBack: () -> Unit, textOverride: String? = null) {
    val context = LocalContext.current
    val text = textOverride ?: remember(doc, lang) { LegalText.load(context, doc, lang) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(doc.title)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) } },
            )
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MarkdownLite(text)
        }
    }
}

/** Enough Markdown for our own texts: #, ##, "- " bullets, paragraphs, **bold** stripped. */
@Composable
fun MarkdownLite(text: String) {
    text.split(Regex("\n\\s*\n")).forEach { block ->
        val lines = block.trim().lines()
        when {
            lines.first().startsWith("# ") -> Unit // title is in the app bar
            lines.first().startsWith("## ") -> Text(lines.first().removePrefix("## "), style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 8.dp).semantics { heading() })
            lines.all { it.startsWith("- ") } -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                lines.forEach { Text("•  " + clean(it.removePrefix("- ")), style = MaterialTheme.typography.bodyMedium) }
            }
            else -> Text(clean(lines.joinToString(" ")), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

private fun clean(s: String) = s.replace("**", "").replace("`", "")
