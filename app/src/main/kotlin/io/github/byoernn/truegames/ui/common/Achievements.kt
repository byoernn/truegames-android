package io.github.byoernn.truegames.ui.common

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.byoernn.truegames.R
import io.github.byoernn.truegames.data.library.AchievementRepository
import io.github.byoernn.truegames.model.AppAchievement
import io.github.byoernn.truegames.model.GameProgress
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import javax.inject.Inject

/** Game achievements read from the progress file (spec 19.3): summary line + list dialog. */
@Composable
fun GameProgressCard(progress: GameProgress, lang: String) {
    var open by remember { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = stringResource(R.string.achievements_show)) { open = true }) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.game_progress_title), style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
            val parts = buildList {
                if (progress.total > 0) add(stringResource(R.string.achievements_count, progress.unlocked, progress.total))
                progress.level?.let { lvl -> add(stringResource(R.string.level, lvl) + (progress.levelTitle?.let { " · " + it.get(lang) } ?: "")) }
                progress.xp?.let { add(stringResource(R.string.xp, it)) }
            }
            Text(parts.joinToString(" · "), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
            progress.stats.take(3).forEach { st ->
                Text("${st.label.get(lang)}: ${st.value}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(stringResource(R.string.game_progress_hint), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    if (open) {
        val fmt = remember { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withZone(ZoneId.systemDefault()) }
        AlertDialog(
            onDismissRequest = { open = false },
            confirmButton = { TextButton(onClick = { open = false }) { Text(stringResource(R.string.ok)) } },
            title = { Text(stringResource(R.string.achievements_count, progress.unlocked, progress.total)) },
            text = {
                LazyColumn(Modifier.heightIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(progress.achievements.sortedWith(compareBy({ it.unlockedAt == null }, { it.unlockedAt?.let { t -> -t.toEpochMilli() } }))) { a ->
                        Row(Modifier.fillMaxWidth().alpha(if (a.unlockedAt == null) 0.5f else 1f), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text((if (a.unlockedAt != null) "✓ " else "○ ") + a.title.get(lang), modifier = Modifier.weight(1f))
                            a.unlockedAt?.let { Text(fmt.format(it), style = MaterialTheme.typography.labelSmall) }
                        }
                    }
                }
            },
        )
    }
}

data class AppAchievementUi(val achievement: AppAchievement, val unlockedAt: Instant?)

@HiltViewModel
class AppAchievementsViewModel @Inject constructor(repo: AchievementRepository) : ViewModel() {
    val items: StateFlow<List<AppAchievementUi>> = repo.unlocked.map { rows ->
        val byId = rows.associateBy { it.id }
        AppAchievement.entries.map { a -> AppAchievementUi(a, byId[a.id]?.let { Instant.ofEpochMilli(it.unlockedAt) }) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppAchievement.entries.map { AppAchievementUi(it, null) })
}

fun appAchievementTitle(a: AppAchievement) = when (a) {
    AppAchievement.FIRST_PLAY -> R.string.ach_first_play
    AppAchievement.GAMES_5 -> R.string.ach_games_5
    AppAchievement.GAMES_15 -> R.string.ach_games_15
    AppAchievement.CATEGORIES -> R.string.ach_categories
    AppAchievement.TIME_1H -> R.string.ach_time_1h
    AppAchievement.TIME_10H -> R.string.ach_time_10h
    AppAchievement.DAYS_7 -> R.string.ach_days_7
    AppAchievement.OFFLINE -> R.string.ach_offline
    AppAchievement.OWN_ENTRY -> R.string.ach_own_entry
    AppAchievement.SHORTCUT -> R.string.ach_shortcut
    AppAchievement.GAME_ACH_10 -> R.string.ach_game_ach_10
    AppAchievement.GAME_ACH_50 -> R.string.ach_game_ach_50
}

fun appAchievementDesc(a: AppAchievement) = when (a) {
    AppAchievement.FIRST_PLAY -> R.string.ach_first_play_d
    AppAchievement.GAMES_5 -> R.string.ach_games_5_d
    AppAchievement.GAMES_15 -> R.string.ach_games_15_d
    AppAchievement.CATEGORIES -> R.string.ach_categories_d
    AppAchievement.TIME_1H -> R.string.ach_time_1h_d
    AppAchievement.TIME_10H -> R.string.ach_time_10h_d
    AppAchievement.DAYS_7 -> R.string.ach_days_7_d
    AppAchievement.OFFLINE -> R.string.ach_offline_d
    AppAchievement.OWN_ENTRY -> R.string.ach_own_entry_d
    AppAchievement.SHORTCUT -> R.string.ach_shortcut_d
    AppAchievement.GAME_ACH_10 -> R.string.ach_game_ach_10_d
    AppAchievement.GAME_ACH_50 -> R.string.ach_game_ach_50_d
}

/** Settings card: TrueGames' own achievements, also visible without Play Games. */
@Composable
fun AppAchievementsCard(items: List<AppAchievementUi>, playGames: Boolean) {
    var expanded by remember { mutableStateOf(false) }
    val unlocked = items.count { it.unlockedAt != null }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.app_achievements_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
            Text(stringResource(R.string.achievements_count, unlocked, items.size) + " · " +
                stringResource(R.string.points, items.filter { it.unlockedAt != null }.sumOf { it.achievement.points }, AppAchievement.totalPoints),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
            Text(stringResource(if (playGames) R.string.app_achievements_pgs else R.string.app_achievements_local), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            (if (expanded) items else items.filter { it.unlockedAt != null }.take(3)).forEach { item ->
                Column(Modifier.alpha(if (item.unlockedAt == null) 0.55f else 1f)) {
                    Text((if (item.unlockedAt != null) "✓ " else "○ ") + stringResource(appAchievementTitle(item.achievement)), style = MaterialTheme.typography.bodyMedium)
                    Text(stringResource(appAchievementDesc(item.achievement)), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            TextButton(onClick = { expanded = !expanded }) { Text(stringResource(if (expanded) R.string.show_less else R.string.show_all)) }
        }
    }
}
