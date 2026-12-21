package io.github.byoernn.truegames.ui.search

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import io.github.byoernn.truegames.R
import io.github.byoernn.truegames.model.EntryStatus
import io.github.byoernn.truegames.ui.CatalogUi
import io.github.byoernn.truegames.ui.common.durationLabel
import io.github.byoernn.truegames.ui.common.typeLabel

@Composable
fun SearchScreen(ui: CatalogUi, onOpen: (String) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val q = query.trim().lowercase()
    val results = ui.state.catalog.entries
        .filter { (it.status == EntryStatus.ACTIVE || it.status == EntryStatus.COMING_SOON) && it.id !in ui.state.config.blockedEntryIds }
        .filter { e ->
            q.isEmpty() || listOf(e.title.get(ui.lang), e.description.get(ui.lang), e.developer.name).any { it.lowercase().contains(q) } ||
                e.tags.get(ui.lang).any { it.lowercase().contains(q) }
        }
        .sortedBy { it.title.get(ui.lang).lowercase() }
    Column {
        OutlinedTextField(
            value = query, onValueChange = { query = it }, singleLine = true,
            leadingIcon = { Icon(Icons.Filled.Search, null) },
            placeholder = { Text(stringResource(R.string.search_hint)) },
            modifier = Modifier.fillMaxWidth().padding(16.dp),
        )
        if (results.isEmpty()) Text(stringResource(R.string.search_empty), modifier = Modifier.padding(16.dp))
        LazyColumn(contentPadding = PaddingValues(bottom = 16.dp)) {
            items(results, key = { it.id }) { e ->
                Row(
                    Modifier.fillMaxWidth().clickable { onOpen(e.id) }.padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
                ) {
                    AsyncImage(ui.state.imageUrl(e.icon), null, modifier = Modifier.size(48.dp).clip(RoundedCornerShape(10.dp)))
                    Column {
                        Text(e.title.get(ui.lang), style = MaterialTheme.typography.titleMedium)
                        Text("${typeLabel(e.type)} · ${durationLabel(e)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}
