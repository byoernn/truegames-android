package io.github.byoernn.truegames.ui.library

import android.content.Intent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.byoernn.truegames.ui.common.GamesLayout
import io.github.byoernn.truegames.ui.common.LayoutSwitch
import coil3.compose.AsyncImage
import io.github.byoernn.truegames.R
import io.github.byoernn.truegames.data.library.EntrySource
import io.github.byoernn.truegames.data.library.GameProgressRow
import io.github.byoernn.truegames.data.library.LibraryEntry
import io.github.byoernn.truegames.data.library.LibraryState
import io.github.byoernn.truegames.data.library.LibraryType
import io.github.byoernn.truegames.library.Shortcuts
import io.github.byoernn.truegames.parental.ExternalOpener
import io.github.byoernn.truegames.ui.common.SmallBadge
import io.github.byoernn.truegames.ui.parental.LocalRestricted
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.ZonedDateTime

data class LibraryActions(
    val play: (LibraryEntry) -> Unit,
    val edit: (LibraryEntry) -> Unit,
    val addLink: () -> Unit,
    val addApp: () -> Unit,
    val discover: () -> Unit,
    val openCatalogDetail: (String) -> Unit,
    val shortcutCreated: () -> Unit = {},
)

@Composable
fun LibraryRoute(vm: LibraryViewModel, ui: LibraryUi, actions: LibraryActions) {
    val layout by vm.layout.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.onResume() }
    LibraryScreen(
        ui = ui, actions = actions,
        onFilter = vm::setFilter, onSort = vm::setSort,
        onFavorite = { e, v -> vm.setFavorite(e, v) },
        onRemove = { vm.remove(it) }, onUndo = { vm.undoRemove(it) }, onPurge = { vm.purge() },
        layout = layout, onLayout = vm::setLayout,
    )
}

@Composable
fun LibraryScreen(
    ui: LibraryUi,
    actions: LibraryActions,
    onFilter: (LibraryFilter) -> Unit,
    onSort: (LibrarySort) -> Unit,
    onFavorite: (LibraryEntry, Boolean) -> Unit,
    onRemove: (LibraryEntry) -> Unit,
    onUndo: (LibraryEntry) -> Unit,
    onPurge: () -> Unit,
    layout: GamesLayout = GamesLayout.TILES,
    onLayout: (GamesLayout) -> Unit = {},
) {
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val restricted = LocalRestricted.current
    var addMenu by remember { mutableStateOf(false) }
    val removedText = stringResource(R.string.library_removed)
    val undoText = stringResource(R.string.undo)
    val notInstalledText = stringResource(R.string.launch_not_installed)
    val pinFailed = stringResource(R.string.shortcut_unsupported)

    val cardActions = CardActions(
        onFavorite = onFavorite,
        onPin = { e -> scope.launch { if (Shortcuts.pin(context, e, ui.iconUrl(e))) actions.shortcutCreated() else snackbar.showSnackbar(pinFailed) } },
        onEdit = actions.edit,
        onPlayStore = { e ->
            runCatching { ExternalOpener.start(context, Intent(Intent.ACTION_VIEW, "https://play.google.com/store/apps/details?id=${e.packageName}".toUri())) }
        },
        onRemove = { e ->
            onRemove(e)
            scope.launch {
                // Undo window of 5 s (FR-5.3).
                val result = withTimeoutOrNull(5_000) {
                    snackbar.showSnackbar(removedText.format(e.title), undoText, withDismissAction = false, duration = SnackbarDuration.Indefinite)
                }
                if (result == SnackbarResult.ActionPerformed) onUndo(e) else { snackbar.currentSnackbarData?.dismiss(); onPurge() }
            }
        },
        onTap = { e ->
            when {
                e.state == LibraryState.NOT_INSTALLED -> scope.launch { snackbar.showSnackbar(notInstalledText) }
                e.state == LibraryState.BLOCKED -> e.catalogId?.let(actions.openCatalogDetail)
                else -> actions.play(e)
            }
        },
        onDetail = { e -> if (e.source == EntrySource.CATALOG) e.catalogId?.let(actions.openCatalogDetail) else actions.edit(e) },
    )

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = {
            if (!restricted) Box {
                FloatingActionButton(onClick = { addMenu = true }, containerColor = MaterialTheme.colorScheme.primary) { Icon(Icons.Filled.Add, stringResource(R.string.library_add)) }
                DropdownMenu(expanded = addMenu, onDismissRequest = { addMenu = false }) {
                    DropdownMenuItem(text = { Text(stringResource(R.string.add_link)) }, onClick = { addMenu = false; actions.addLink() })
                    DropdownMenuItem(text = { Text(stringResource(R.string.add_app)) }, onClick = { addMenu = false; actions.addApp() })
                }
            }
        },
    ) { padding ->
        if (ui.loaded && ui.total == 0) {
            EmptyLibrary(actions, Modifier.padding(padding))
            return@Scaffold
        }
        val list = layout == GamesLayout.LIST
        LazyVerticalGrid(
            // Wider cells with large fonts, so nothing gets cut off at 200 % (NFR a11y).
            columns = if (list) GridCells.Fixed(1) else GridCells.Adaptive((160 * LocalDensity.current.fontScale.coerceIn(1f, 2f)).dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(padding).fillMaxSize(),
        ) {
            if (ui.continuePlaying.isNotEmpty() && ui.filter == LibraryFilter.ALL) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.library_continue), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(ui.continuePlaying, key = { "c-" + it.id }) { e -> ContinueTile(e, ui.iconUrl(e), onClick = { cardActions.onTap(e) }) }
                        }
                    }
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }) { FilterBar(ui.filter, ui.sort, onFilter, onSort, layout, onLayout) }
            if (ui.items.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Text(stringResource(R.string.library_filter_empty), modifier = Modifier.padding(vertical = 24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            items(ui.items, key = { it.id }) { e ->
                if (list) LibraryRow(e, ui.iconUrl(e), ui.progress[e.id], cardActions)
                else LibraryCard(e, ui.iconUrl(e), ui.progress[e.id], cardActions)
            }
        }
    }
}

@Composable
private fun EmptyLibrary(actions: LibraryActions, modifier: Modifier) {
    Column(
        modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(R.string.library_empty_title), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Text(stringResource(R.string.library_empty), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FilledTonalButton(onClick = actions.discover) { Text(stringResource(R.string.library_go_discover)) }
        if (!LocalRestricted.current) {
            OutlinedButton(onClick = actions.addLink) { Text(stringResource(R.string.add_link)) }
            OutlinedButton(onClick = actions.addApp) { Text(stringResource(R.string.add_app)) }
        }
    }
}

@Composable
private fun FilterBar(
    filter: LibraryFilter,
    sort: LibrarySort,
    onFilter: (LibraryFilter) -> Unit,
    onSort: (LibrarySort) -> Unit,
    layout: GamesLayout,
    onLayout: (GamesLayout) -> Unit,
) {
    var sortMenu by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LibraryFilter.entries.forEach { f ->
                FilterChip(selected = f == filter, onClick = { onFilter(f) }, label = { Text(stringResource(filterLabel(f))) })
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                TextButton(onClick = { sortMenu = true }) { Text(stringResource(R.string.library_sorted_by, stringResource(sortLabel(sort)))) }
                DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                    LibrarySort.entries.forEach { s ->
                        DropdownMenuItem(text = { Text(stringResource(sortLabel(s))) }, onClick = { sortMenu = false; onSort(s) })
                    }
                }
            }
            LayoutSwitch(layout, onLayout)
        }
    }
}

private fun filterLabel(f: LibraryFilter) = when (f) {
    LibraryFilter.ALL -> R.string.filter_all
    LibraryFilter.WEB -> R.string.filter_web
    LibraryFilter.ANDROID -> R.string.filter_android
    LibraryFilter.FAVORITES -> R.string.filter_favorites
    LibraryFilter.OWN -> R.string.filter_own
    LibraryFilter.WATCHLIST -> R.string.filter_watchlist
}

private fun sortLabel(s: LibrarySort) = when (s) {
    LibrarySort.LAST_PLAYED -> R.string.sort_last_played
    LibrarySort.ALPHA -> R.string.sort_alpha
    LibrarySort.ADDED -> R.string.sort_added
}

class CardActions(
    val onFavorite: (LibraryEntry, Boolean) -> Unit,
    val onPin: (LibraryEntry) -> Unit,
    val onEdit: (LibraryEntry) -> Unit,
    val onPlayStore: (LibraryEntry) -> Unit,
    val onRemove: (LibraryEntry) -> Unit,
    val onTap: (LibraryEntry) -> Unit,
    val onDetail: (LibraryEntry) -> Unit,
)

@Composable
fun EntryIcon(entry: LibraryEntry, iconUrl: String?, size: Int) {
    val shape = RoundedCornerShape((size / 5).dp)
    val context = LocalContext.current
    val model: Any? = if (entry.source == EntrySource.USER_APP && entry.packageName != null) {
        remember(entry.packageName) { runCatching { context.packageManager.getApplicationIcon(entry.packageName!!) }.getOrNull() }
    } else iconUrl
    Box(Modifier.size(size.dp).clip(shape).background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
        Text(entry.title.take(1).uppercase(), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (model != null) AsyncImage(model, contentDescription = null, modifier = Modifier.size(size.dp))
    }
}

@Composable
private fun ContinueTile(e: LibraryEntry, iconUrl: String?, onClick: () -> Unit) {
    Column(
        Modifier.width(76.dp).clip(RoundedCornerShape(12.dp)).combinedClickable(onClick = onClick).padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        EntryIcon(e, iconUrl, 60)
        Text(e.title, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun LibraryCard(e: LibraryEntry, iconUrl: String?, progress: GameProgressRow?, actions: CardActions) {
    var menu by remember { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth().testTag("library_card").entryClicks(e, actions) { menu = true }) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Box(Modifier.alpha(if (e.launchable) 1f else 0.5f)) { EntryIcon(e, iconUrl, 48) }
                Box(Modifier.weight(1f))
                if (e.isFavorite) FavoriteStar(Modifier.padding(top = 12.dp))
                MenuButton(e, menu, onMenu = { menu = it }, actions)
            }
            EntryFacts(e, progress)
        }
    }
}

/** The same facts and actions as [LibraryCard] in one compact row for the list view. */
@Composable
fun LibraryRow(e: LibraryEntry, iconUrl: String?, progress: GameProgressRow?, actions: CardActions) {
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().testTag("library_row").clip(RoundedCornerShape(12.dp)).entryClicks(e, actions) { menu = true }.padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.alpha(if (e.launchable) 1f else 0.5f)) { EntryIcon(e, iconUrl, 56) }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) { EntryFacts(e, progress) }
        if (e.isFavorite) FavoriteStar()
        MenuButton(e, menu, onMenu = { menu = it }, actions)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Modifier.entryClicks(e: LibraryEntry, actions: CardActions, onMenu: () -> Unit) =
    combinedClickable(onClick = { actions.onTap(e) }, onLongClick = onMenu, onLongClickLabel = stringResource(R.string.card_options, e.title))

@Composable
private fun FavoriteStar(modifier: Modifier = Modifier) =
    Icon(Icons.Filled.Star, stringResource(R.string.favorite), tint = MaterialTheme.colorScheme.primary, modifier = modifier.size(18.dp))

@Composable
private fun MenuButton(e: LibraryEntry, open: Boolean, onMenu: (Boolean) -> Unit, actions: CardActions) {
    Box {
        val desc = stringResource(R.string.card_options, e.title)
        IconButton(onClick = { onMenu(true) }, modifier = Modifier.semantics { contentDescription = desc }) { Icon(Icons.Filled.MoreVert, null) }
        CardMenu(e, open, onDismiss = { onMenu(false) }, actions)
    }
}

/** Title, play time, achievements and state below each other. */
@Composable
private fun EntryFacts(e: LibraryEntry, progress: GameProgressRow?) {
    Text(e.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.alpha(if (e.launchable) 1f else 0.6f))
    Text(playLine(e), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    if (progress != null && progress.total > 0) {
        Text(stringResource(R.string.achievements_count, progress.unlocked, progress.total), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
    }
    stateBadge(e)?.let { SmallBadge(stringResource(it)) }
}

private fun stateBadge(e: LibraryEntry): Int? = when (e.state) {
    LibraryState.NOT_INSTALLED -> R.string.state_not_installed
    LibraryState.REMOVED -> R.string.state_removed
    LibraryState.UNREACHABLE -> R.string.state_unreachable
    LibraryState.BLOCKED -> R.string.state_blocked
    LibraryState.OK -> if (e.source != EntrySource.CATALOG) R.string.badge_own else null
}

@Composable
private fun playLine(e: LibraryEntry): String {
    val type = stringResource(if (e.type == LibraryType.ANDROID) R.string.type_android else R.string.type_web)
    val time = when {
        e.lastPlayedAt == null -> stringResource(R.string.never_played)
        e.type == LibraryType.ANDROID || e.totalActiveMs == 0L -> stringResource(R.string.last_started, relativeDay(e.lastPlayedAt ?: 0))
        else -> playTime(e.totalActiveMs)
    }
    return "$type · $time"
}

@Composable
fun playTime(ms: Long): String {
    val min = ms / 60_000
    return when {
        min < 1 -> stringResource(R.string.playtime_lt_min)
        min < 60 -> stringResource(R.string.playtime_min, min.toInt())
        else -> stringResource(R.string.playtime_h_min, (min / 60).toInt(), (min % 60).toInt())
    }
}

/** [daysAgo] as text. */
@Composable
fun relativeDay(epochMs: Long, now: ZonedDateTime = ZonedDateTime.now()): String = when (val days = daysAgo(epochMs, now)) {
    0 -> stringResource(R.string.day_today)
    1 -> stringResource(R.string.day_yesterday)
    else -> stringResource(R.string.days_ago, days)
}

@Composable
private fun CardMenu(e: LibraryEntry, expanded: Boolean, onDismiss: () -> Unit, a: CardActions) {
    val context = LocalContext.current
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        DropdownMenuItem(
            text = { Text(stringResource(if (e.isFavorite) R.string.unfavorite else R.string.make_favorite)) },
            onClick = { onDismiss(); a.onFavorite(e, !e.isFavorite) },
        )
        if (Shortcuts.supported(context) && e.launchable) {
            DropdownMenuItem(text = { Text(stringResource(R.string.pin_shortcut)) }, onClick = { onDismiss(); a.onPin(e) })
        }
        val restricted = LocalRestricted.current
        if (e.source == EntrySource.CATALOG || !restricted) DropdownMenuItem(
            text = { Text(stringResource(if (e.source == EntrySource.CATALOG) R.string.show_details else R.string.edit_entry)) },
            onClick = { onDismiss(); a.onDetail(e) },
        )
        if (e.state == LibraryState.NOT_INSTALLED && e.packageName != null && !restricted) {
            DropdownMenuItem(text = { Text(stringResource(R.string.search_play_store)) }, onClick = { onDismiss(); a.onPlayStore(e) })
        }
        DropdownMenuItem(text = { Text(stringResource(R.string.remove_entry)) }, onClick = { onDismiss(); a.onRemove(e) })
    }
}
