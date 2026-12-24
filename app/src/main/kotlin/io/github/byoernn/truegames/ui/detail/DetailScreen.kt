package io.github.byoernn.truegames.ui.detail

import io.github.byoernn.truegames.parental.ExternalOpener
import io.github.byoernn.truegames.ui.parental.LocalRestricted
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import coil3.compose.AsyncImage
import io.github.byoernn.truegames.R
import io.github.byoernn.truegames.model.CatalogEntry
import io.github.byoernn.truegames.model.Curation
import io.github.byoernn.truegames.model.EntryStatus
import io.github.byoernn.truegames.model.EntryType
import io.github.byoernn.truegames.ui.CatalogUi
import io.github.byoernn.truegames.ui.common.durationLabel
import io.github.byoernn.truegames.ui.common.monthYear
import io.github.byoernn.truegames.ui.common.orientationLabel
import io.github.byoernn.truegames.ui.common.typeLabel
import io.github.byoernn.truegames.ui.common.GameProgressCard
import io.github.byoernn.truegames.model.GameProgress

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetailScreen(ui: CatalogUi, entryId: String, onBack: () -> Unit, onPlay: (CatalogEntry) -> Unit, watchlisted: Boolean = false, onWatchlist: (CatalogEntry) -> Unit = {}, progress: GameProgress? = null) {
    val entry = ui.entry(entryId)
    val context = LocalContext.current
    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(entry?.title?.get(ui.lang) ?: "") },
            navigationIcon = {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) }
            },
            actions = {
                if (entry != null && !LocalRestricted.current) IconButton(onClick = { share(context, entry, ui.lang) }) {
                    Icon(Icons.Filled.Share, stringResource(R.string.share))
                }
            },
        )
        if (entry == null) {
            Text(stringResource(R.string.not_found), modifier = Modifier.padding(16.dp))
            return
        }
        DetailContent(entry, ui, onPlay, watchlisted, onWatchlist, progress)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DetailContent(entry: CatalogEntry, ui: CatalogUi, onPlay: (CatalogEntry) -> Unit, watchlisted: Boolean, onWatchlist: (CatalogEntry) -> Unit, progress: GameProgress?) {
    val context = LocalContext.current
    val lang = ui.lang
    val title = entry.title.get(lang)
    var showSealInfo by remember { mutableStateOf(false) }
    var galleryIndex by remember { mutableStateOf<Int?>(null) }
    galleryIndex?.let { start ->
        ScreenshotGallery(entry.screenshots.map { ui.state.imageUrl(it) }, title, start) { galleryIndex = null }
    }
    var installed by remember { mutableStateOf(false) }
    LifecycleResumeEffect(entry.android?.packageName) {
        installed = entry.android?.packageName?.let { isInstalled(context, it) } == true
        onPauseOrDispose { }
    }
    val sealVisible = Curation.sealVisible(entry, ui.now)

    LazyColumn(contentPadding = PaddingValues(bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item {
            AsyncImage(ui.state.imageUrl(entry.cover), stringResource(R.string.cover_desc, title), contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f))
        }
        item {
            Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                AsyncImage(ui.state.imageUrl(entry.icon), null, modifier = Modifier.size(64.dp).clip(RoundedCornerShape(14.dp)))
                Column {
                    Text(title, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
                    Text(
                        if (entry.isOwnTitle) stringResource(R.string.by_truegames) else stringResource(R.string.developer_by, entry.developer.name),
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        item {
            // Badges are read by TalkBack as a list (FR-3).
            FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (sealVisible) Badge("✓ " + stringResource(R.string.seal_checked, monthYear(entry.iapCheckedAt)), onClick = { showSealInfo = true })
                if (!entry.inGameAds) Badge(stringResource(R.string.badge_no_ads))
                if (entry.offline) Badge(stringResource(R.string.badge_offline))
                Badge(stringResource(R.string.badge_usk, entry.ageRating.usk))
                Badge(orientationLabel(entry.orientation))
                Badge(durationLabel(entry))
                Badge(typeLabel(entry.type))
            }
        }
        if (entry.status == EntryStatus.UNDER_REVIEW || entry.status == EntryStatus.REMOVED) {
            item {
                Text(stringResource(if (entry.status == EntryStatus.REMOVED) R.string.removed_hint else R.string.under_review),
                    modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.error)
            }
        }
        item {
            Column(Modifier.padding(horizontal = 16.dp)) {
                when {
                    entry.status == EntryStatus.COMING_SOON ->
                        OutlinedButton(onClick = { onWatchlist(entry) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                            Text(stringResource(if (watchlisted) R.string.watchlisted else R.string.watchlist_add))
                        }
                    entry.type == EntryType.ANDROID && installed ->
                        Button(onClick = { onPlay(entry) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(R.string.cta_open)) }
                    entry.type == EntryType.ANDROID && LocalRestricted.current -> Text(stringResource(R.string.launch_not_installed))
                    entry.type == EntryType.ANDROID ->
                        Button(onClick = { openPlayStore(context, entry.android!!.packageName, entry.android!!.playUrl) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(R.string.cta_play_store)) }
                    else ->
                        Button(onClick = { onPlay(entry) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(R.string.cta_play)) }
                }
            }
        }
        if (progress != null) {
            item { androidx.compose.foundation.layout.Box(Modifier.padding(horizontal = 16.dp)) { GameProgressCard(progress, ui.lang) } }
        }
        if (entry.screenshots.isNotEmpty()) {
            item {
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    itemsIndexed(entry.screenshots) { i, s ->
                        AsyncImage(ui.state.imageUrl(s), stringResource(R.string.screenshot_desc, i + 1, title), contentScale = ContentScale.Fit,
                            modifier = Modifier.height(260.dp).clip(RoundedCornerShape(10.dp))
                                .clickable(role = Role.Image, onClickLabel = stringResource(R.string.gallery_open)) { galleryIndex = i })
                    }
                }
            }
        }
        item {
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(entry.description.get(lang), style = MaterialTheme.typography.bodyLarge)
                HorizontalDivider()
                Text(stringResource(R.string.save_info_title), style = MaterialTheme.typography.titleSmall)
                Text(entry.saveInfo.get(lang), style = MaterialTheme.typography.bodyMedium)
                HorizontalDivider()
                Text(
                    when {
                        entry.isOwnTitle -> stringResource(R.string.by_truegames)
                        entry.license != null -> stringResource(R.string.license, entry.license!!)
                        else -> stringResource(R.string.license_permission)
                    },
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                entry.sourceUrl?.takeIf { !LocalRestricted.current }?.let { url ->
                    TextButton(onClick = { openUrl(context, url) }) { Text(stringResource(R.string.source)) }
                }
            }
        }
    }

    if (showSealInfo) {
        AlertDialog(
            onDismissRequest = { showSealInfo = false },
            title = { Text(stringResource(R.string.seal_explain_title)) },
            text = { Text(stringResource(R.string.seal_explain)) },
            confirmButton = { TextButton(onClick = { showSealInfo = false }) { Text(stringResource(R.string.ok)) } },
        )
    }
}

@Composable
private fun Badge(text: String, onClick: (() -> Unit)? = null) {
    val mod = if (onClick != null) Modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button, onClick = onClick) else Modifier
    Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = mod) {
        Text(text, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
    }
}

private fun isInstalled(context: Context, pkg: String): Boolean =
    runCatching { context.packageManager.getPackageInfo(pkg, 0); true }.getOrDefault(false)


private fun openPlayStore(context: Context, pkg: String, playUrl: String) {
    try {
        ExternalOpener.start(context, Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$pkg")).setPackage("com.android.vending"))
    } catch (_: ActivityNotFoundException) {
        openUrl(context, playUrl)
    }
}

internal fun openUrl(context: Context, url: String) {
    runCatching {
        ExternalOpener.customTab(context, Uri.parse(url))
    }.onFailure { runCatching { ExternalOpener.start(context, Intent(Intent.ACTION_VIEW, Uri.parse(url))) } }
}

private fun share(context: Context, entry: CatalogEntry, lang: String) {
    val link = entry.web?.url ?: entry.android?.playUrl ?: return
    val text = context.getString(R.string.share_text, entry.title.get(lang), link)
    ExternalOpener.start(context, Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null))
}
