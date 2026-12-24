package io.github.byoernn.truegames.ui.search

import io.github.byoernn.truegames.ui.parental.LocalRestricted
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import io.github.byoernn.truegames.R
import io.github.byoernn.truegames.data.library.LibraryEntry
import io.github.byoernn.truegames.data.library.UrlInput
import io.github.byoernn.truegames.ui.CatalogUi
import io.github.byoernn.truegames.ui.common.durationLabel
import io.github.byoernn.truegames.ui.common.typeLabel
import io.github.byoernn.truegames.ui.library.EntryIcon

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
    ui: CatalogUi,
    library: List<LibraryEntry>,
    libraryIcon: (LibraryEntry) -> String?,
    onOpen: (String) -> Unit,
    onPlay: (LibraryEntry) -> Unit,
    onAddLink: (String) -> Unit,
    initialQuery: String = "",
) {
    var query by rememberSaveable { mutableStateOf(initialQuery) }
    val blocked = ui.state.config.blockedEntryIds
    val result = remember(query, library, ui.state.catalog, blocked, ui.lang) {
        SearchLogic.search(query, library, ui.state.catalog.entries, blocked, ui.lang)
    }
    val tags = remember(ui.state.catalog, ui.lang) { SearchLogic.suggestedTags(ui.state.catalog.entries, ui.lang) }
    Column {
        OutlinedTextField(
            value = query, onValueChange = { query = it }, singleLine = true,
            leadingIcon = { Icon(Icons.Filled.Search, null) },
            placeholder = { Text(stringResource(R.string.search_hint)) },
            modifier = Modifier.fillMaxWidth().padding(16.dp),
        )
        if (query.isBlank()) {
            if (tags.isNotEmpty()) {
                Text(stringResource(R.string.search_tags), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(horizontal = 16.dp))
                FlowRow(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    tags.forEach { t -> AssistChip(onClick = { query = t }, label = { Text(t) }) }
                }
            }
            return@Column
        }
        if (result.library.isEmpty() && result.catalog.isEmpty()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.search_empty))
                if (!LocalRestricted.current) FilledTonalButton(onClick = { onAddLink(UrlInput.extract(query) ?: "") }) { Text(stringResource(R.string.search_add_link)) }
            }
            return@Column
        }
        // Always ad-free (FR-8.1).
        LazyColumn(contentPadding = PaddingValues(bottom = 16.dp)) {
            if (result.library.isNotEmpty()) {
                item { GroupHeader(stringResource(R.string.search_group_library)) }
                items(result.library, key = { "l-" + it.id }) { e ->
                    ResultRow(onClick = { onPlay(e) }, icon = { EntryIcon(e, libraryIcon(e), 48) }, title = e.title,
                        subtitle = stringResource(if (e.catalogId == null) R.string.badge_own else R.string.search_in_library))
                }
            }
            if (result.catalog.isNotEmpty()) {
                item { GroupHeader(stringResource(R.string.search_group_catalog)) }
                items(result.catalog, key = { "c-" + it.id }) { e ->
                    ResultRow(onClick = { onOpen(e.id) },
                        icon = { AsyncImage(ui.state.imageUrl(e.icon), null, modifier = Modifier.size(48.dp).clip(RoundedCornerShape(10.dp))) },
                        title = e.title.get(ui.lang), subtitle = "${typeLabel(e.type)} · ${durationLabel(e)}")
                }
            }
        }
    }
}

@Composable
private fun GroupHeader(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 4.dp).semantics { heading() })
}

@Composable
private fun ResultRow(onClick: () -> Unit, icon: @Composable () -> Unit, title: String, subtitle: String) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        icon()
        Column {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
