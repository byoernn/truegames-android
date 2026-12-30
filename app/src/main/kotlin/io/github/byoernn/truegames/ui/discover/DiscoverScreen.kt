package io.github.byoernn.truegames.ui.discover

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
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
import io.github.byoernn.truegames.ui.common.EntryRow
import io.github.byoernn.truegames.ui.common.SmallBadge
import io.github.byoernn.truegames.ui.common.dayDate
import io.github.byoernn.truegames.ui.common.durationLabel
import io.github.byoernn.truegames.ui.common.typeLabel
import io.github.byoernn.truegames.ui.discover.DiscoverSizes.GAP
import kotlinx.coroutines.launch

/**
 * All sections as rails (tiles) or as one long list, or a single section in full.
 *
 * @param onSection selects a section by its [RailKind.key]; null shows all of them.
 */
@Composable
fun DiscoverScreen(
    ui: CatalogUi,
    onSection: (String?) -> Unit,
    onOpen: (String) -> Unit,
    layout: DiscoverLayout = DiscoverLayout.TILES,
    onLayout: (DiscoverLayout) -> Unit = {},
) {
    val selected = ui.discover.rail(ui.section)
    val overview = rememberLazyListState()
    val chips = rememberLazyListState()
    BackHandler(enabled = selected != null) { onSection(null) }
    BoxWithConstraints {
        val fontScale = LocalDensity.current.fontScale.coerceIn(1f, 2f)
        val railCard = DiscoverSizes.railCardWidth(maxWidth.value, fontScale).dp
        val columns = DiscoverSizes.gridColumns(maxWidth.value, fontScale)
        // Each section starts at its top; going back to "all" returns to the old position.
        key(selected?.kind?.key) {
            // Keeps the chip bar where it is when the overview is already scrolled.
            val state = if (selected == null) overview else rememberLazyListState(if (overview.firstVisibleItemIndex > 0) CHIP_BAR_INDEX else 0)
            val scope = rememberCoroutineScope()
            LazyColumn(state = state, contentPadding = PaddingValues(bottom = 24.dp), modifier = Modifier.fillMaxSize()) {
                item(key = "header") { Header(ui) }
                stickyHeader(key = "chips") {
                    SectionBar(ui, selected, chips, onSection, layout, onLayout = {
                        onLayout(it)
                        // The other view has different rows, so the old position means nothing there.
                        if (state.firstVisibleItemIndex > 0) scope.launch { state.scrollToItem(CHIP_BAR_INDEX) }
                    })
                }
                when {
                    selected != null -> section(selected, ui, layout, columns, onOpen)
                    layout == DiscoverLayout.LIST ->
                        // "New" and "short" only repeat games from the categories; their chips still lead there.
                        ui.discover.rails.filter { it.kind is RailKind.InCategory }.forEach { section(it, ui, layout, columns, onOpen) }
                    else -> {
                        ui.discover.hero?.let { hero -> item(key = "hero") { Hero(hero, ui, onOpen) } }
                        ui.discover.rails.filter { it.shown }.forEach { rail ->
                            item(key = rail.kind.key) { RailSection(rail, ui, railCard, onAll = { onSection(rail.kind.key) }, onOpen) }
                        }
                    }
                }
            }
        }
    }
}

/** Position of the chip bar in the list, right after the header. */
private const val CHIP_BAR_INDEX = 1

/** Empty categories stay visible with a hint, the other rails disappear. */
private val Rail.shown get() = entries.isNotEmpty() || kind is RailKind.InCategory

@Composable
private fun Header(ui: CatalogUi) {
    Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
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

/** Section chips and the switch between tiles and list. Stays at the top while scrolling. */
@Composable
private fun SectionBar(
    ui: CatalogUi,
    selected: Rail?,
    state: LazyListState,
    onSection: (String?) -> Unit,
    layout: DiscoverLayout,
    onLayout: (DiscoverLayout) -> Unit,
) {
    val rails = ui.discover.rails.filter { it.shown }
    val index = if (selected == null) 0 else rails.indexOf(selected) + 1
    val before = with(LocalDensity.current) { 48.dp.roundToPx() }
    // A section can also be opened from its heading; then its chip may be out of sight.
    LaunchedEffect(index) { state.animateScrollToItem(index, if (index == 0) 0 else -before) }
    Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background), verticalAlignment = Alignment.CenterVertically) {
        LazyRow(Modifier.weight(1f), state, contentPadding = PaddingValues(start = 16.dp, end = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item { FilterChip(selected = selected == null, onClick = { onSection(null) }, label = { Text(stringResource(R.string.all_categories)) }) }
            items(rails, key = { it.kind.key }) { r ->
                FilterChip(selected = r == selected, onClick = { onSection(r.kind.key) }, label = { Text(railTitle(r, ui.lang)) })
            }
        }
        val other = if (layout == DiscoverLayout.TILES) DiscoverLayout.LIST else DiscoverLayout.TILES
        IconButton(onClick = { onLayout(other) }, modifier = Modifier.padding(horizontal = 4.dp)) {
            if (other == DiscoverLayout.LIST) Icon(Icons.AutoMirrored.Filled.List, stringResource(R.string.show_as_list))
            else Icon(painterResource(R.drawable.ic_tiles), stringResource(R.string.show_as_tiles))
        }
    }
}

/** One section with all its games below each other. */
private fun LazyListScope.section(rail: Rail, ui: CatalogUi, layout: DiscoverLayout, columns: Int, onOpen: (String) -> Unit) {
    val key = rail.kind.key
    item(key = key) { SectionTitle(rail, ui.lang) }
    when {
        rail.entries.isEmpty() -> item(key = "$key/empty") { EmptySection() }
        layout == DiscoverLayout.LIST -> items(rail.entries, key = { "$key/${it.id}" }) { e ->
            EntryRow(e, ui.state::imageUrl, ui.lang, ui.now, deviceOffline = !ui.online, onClick = { onOpen(e.id) })
        }
        else -> items(rail.entries.chunked(columns), key = { "$key/${it.first().id}" }) { row ->
            Row(Modifier.padding(start = 16.dp, end = 16.dp, bottom = GAP.dp), horizontalArrangement = Arrangement.spacedBy(GAP.dp)) {
                row.forEach { e ->
                    EntryCard(e, ui.state::imageUrl, ui.lang, ui.now, deviceOffline = !ui.online, onClick = { onOpen(e.id) }, modifier = Modifier.weight(1f))
                }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** @param onAll opens the whole section; null when all of it is already on screen. */
@Composable
private fun SectionTitle(rail: Rail, lang: String, onAll: (() -> Unit)? = null) {
    val count = rail.entries.size
    Row(
        Modifier.padding(top = 12.dp).fillMaxWidth()
            .then(if (onAll != null) Modifier.clickable(onClickLabel = stringResource(R.string.section_all_label), role = Role.Button, onClick = onAll) else Modifier)
            .heightIn(min = 48.dp).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(railTitle(rail, lang), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f).semantics { heading() })
        if (onAll != null) {
            Text(stringResource(R.string.section_all, count), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.primary)
        } else if (count > 0) {
            Text(pluralStringResource(R.plurals.games_count, count, count), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun EmptySection() {
    Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth()) {
        Text(stringResource(R.string.empty_category), modifier = Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium)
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
        Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp).fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(16.dp))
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
private fun RailSection(rail: Rail, ui: CatalogUi, cardWidth: Dp, onAll: () -> Unit, onOpen: (String) -> Unit) {
    Column {
        SectionTitle(rail, ui.lang, onAll.takeIf { rail.entries.isNotEmpty() })
        if (rail.entries.isEmpty()) EmptySection()
        else LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(GAP.dp)) {
            items(rail.entries, key = { it.id }) { e ->
                EntryCard(e, ui.state::imageUrl, ui.lang, ui.now, deviceOffline = !ui.online, onClick = { onOpen(e.id) }, modifier = Modifier.width(cardWidth))
            }
        }
    }
}
