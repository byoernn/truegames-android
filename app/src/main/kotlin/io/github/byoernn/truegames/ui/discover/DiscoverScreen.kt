package io.github.byoernn.truegames.ui.discover

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import io.github.byoernn.truegames.R
import io.github.byoernn.truegames.data.catalog.CatalogSource
import io.github.byoernn.truegames.model.CatalogEntry
import io.github.byoernn.truegames.model.Curation
import io.github.byoernn.truegames.model.Rail
import io.github.byoernn.truegames.model.RailKind
import io.github.byoernn.truegames.ui.CatalogUi
import io.github.byoernn.truegames.ui.common.EntryCard
import io.github.byoernn.truegames.ui.common.SmallBadge
import io.github.byoernn.truegames.ui.common.dayDate
import io.github.byoernn.truegames.ui.common.durationLabel
import io.github.byoernn.truegames.ui.common.typeLabel

@Composable
fun DiscoverScreen(ui: CatalogUi, onCategory: (String?) -> Unit, onOpen: (String) -> Unit) {
    val d = ui.discover
    val rails = d.rails.map { it to railTitle(it, ui.lang) }
    LazyColumn(contentPadding = PaddingValues(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        item {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() })
                Text(stringResource(R.string.claim), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (!ui.online || ui.state.source != CatalogSource.NETWORK) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (!ui.online) AssistChip(onClick = {}, label = { Text(stringResource(R.string.offline_chip)) })
                        Text(stringResource(R.string.stand, dayDate(ui.state.catalog.generatedAt)), style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        item {
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item { FilterChip(selected = ui.category == null, onClick = { onCategory(null) }, label = { Text(stringResource(R.string.all_categories)) }) }
                items(d.categories, key = { it.id }) { c ->
                    FilterChip(selected = ui.category == c.id, onClick = { onCategory(c.id) }, label = { Text(c.title.get(ui.lang)) })
                }
            }
        }
        d.hero?.takeIf { ui.category == null }?.let { hero ->
            item { Hero(hero, ui, onOpen) }
        }
        rails.forEach { (rail, title) ->
            val isCategory = rail.kind is RailKind.InCategory
            if (rail.entries.isEmpty() && !isCategory) return@forEach
            item(key = title) { RailSection(title, rail, ui, onOpen) }
        }
    }
}

@Composable
private fun railTitle(rail: Rail, lang: String) = when (val k = rail.kind) {
    RailKind.New -> stringResource(R.string.rail_new)
    RailKind.ShortOffline -> stringResource(R.string.rail_short_offline)
    is RailKind.InCategory -> k.category.title.get(lang)
}

@Composable
private fun Hero(entry: CatalogEntry, ui: CatalogUi, onOpen: (String) -> Unit) {
    val title = entry.title.get(ui.lang)
    Box(
        Modifier.padding(horizontal = 16.dp).fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(16.dp))
            .clickable { onOpen(entry.id) },
    ) {
        AsyncImage(ui.state.imageUrl(entry.cover), stringResource(R.string.cover_desc, title), contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.8f)))))
        Column(Modifier.align(Alignment.BottomStart).padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.hero_label), style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.85f))
            Text(title, style = MaterialTheme.typography.headlineSmall, color = Color.White)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${typeLabel(entry.type)} · ${durationLabel(entry)}", style = MaterialTheme.typography.labelMedium, color = Color.White)
                if (Curation.sealVisible(entry, ui.now)) SmallBadge(stringResource(R.string.badge_no_purchases))
            }
        }
    }
}

@Composable
private fun RailSection(title: String, rail: Rail, ui: CatalogUi, onOpen: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 16.dp).semantics { heading() })
        if (rail.entries.isEmpty()) {
            Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth()) {
                Text(stringResource(R.string.empty_category), modifier = Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium)
            }
        } else {
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(rail.entries, key = { it.id }) { e ->
                    EntryCard(e, ui.state::imageUrl, ui.lang, ui.now, deviceOffline = !ui.online, onClick = { onOpen(e.id) })
                }
            }
        }
    }
}
