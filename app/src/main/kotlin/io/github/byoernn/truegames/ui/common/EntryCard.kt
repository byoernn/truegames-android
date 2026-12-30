package io.github.byoernn.truegames.ui.common

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import io.github.byoernn.truegames.R
import io.github.byoernn.truegames.model.CatalogEntry
import io.github.byoernn.truegames.model.Curation
import io.github.byoernn.truegames.model.EntryStatus
import java.time.Instant

@Composable
fun SmallBadge(text: String, modifier: Modifier = Modifier) {
    Surface(color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f), shape = RoundedCornerShape(6.dp), modifier = modifier) {
        Text(text, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
    }
}

private fun needsInternet(entry: CatalogEntry, deviceOffline: Boolean) = deviceOffline && !entry.offline && entry.web != null

/** Card per FR-2.3: cover, title, type, seal badge, duration, offline symbol. The caller sets the width. */
@Composable
fun EntryCard(
    entry: CatalogEntry,
    imageUrl: (String) -> String,
    lang: String,
    now: Instant,
    deviceOffline: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val unavailable = needsInternet(entry, deviceOffline)
    val title = entry.title.get(lang)
    Card(modifier = modifier.alpha(if (unavailable) 0.5f else 1f).clickable(onClick = onClick)) {
        AsyncImage(
            model = imageUrl(entry.cover),
            contentDescription = stringResource(R.string.cover_desc, title),
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp)),
        )
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            MetaLine(entry)
            StatusBadge(entry, now)
            if (unavailable) {
                Text(stringResource(R.string.needs_internet), style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

/** The same facts as [EntryCard] in one compact row for the list view. */
@Composable
fun EntryRow(
    entry: CatalogEntry,
    imageUrl: (String) -> String,
    lang: String,
    now: Instant,
    deviceOffline: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val unavailable = needsInternet(entry, deviceOffline)
    Row(
        modifier.fillMaxWidth().alpha(if (unavailable) 0.5f else 1f).clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        // Decorative: the title stands right next to it.
        AsyncImage(imageUrl(entry.cover), contentDescription = null, contentScale = ContentScale.Crop,
            modifier = Modifier.width(104.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(8.dp)))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(entry.title.get(lang), style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                MetaLine(entry)
                StatusBadge(entry, now)
            }
            if (unavailable) Text(stringResource(R.string.needs_internet), style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun MetaLine(entry: CatalogEntry) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("${typeLabel(entry.type)} · ${durationLabel(entry)}", style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (entry.offline) {
            Icon(painterResource(R.drawable.ic_offline), contentDescription = stringResource(R.string.badge_offline),
                modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun StatusBadge(entry: CatalogEntry, now: Instant) {
    when {
        entry.status == EntryStatus.COMING_SOON -> SmallBadge(stringResource(R.string.coming_soon))
        Curation.sealVisible(entry, now) -> SmallBadge(stringResource(R.string.badge_no_purchases))
    }
}
