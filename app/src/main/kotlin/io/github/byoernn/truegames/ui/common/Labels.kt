package io.github.byoernn.truegames.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.byoernn.truegames.R
import io.github.byoernn.truegames.model.CatalogEntry
import io.github.byoernn.truegames.model.EntryType
import io.github.byoernn.truegames.model.Orientation
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@Composable
fun typeLabel(type: EntryType) = stringResource(
    when (type) {
        EntryType.WEB -> R.string.type_web
        EntryType.PWA -> R.string.type_pwa
        EntryType.ANDROID -> R.string.type_android
    },
)

@Composable
fun orientationLabel(o: Orientation) = stringResource(
    when (o) {
        Orientation.PORTRAIT -> R.string.orientation_portrait
        Orientation.LANDSCAPE -> R.string.orientation_landscape
        Orientation.ANY -> R.string.orientation_any
    },
)

@Composable
fun durationLabel(entry: CatalogEntry) = stringResource(R.string.duration_min, entry.durationMin)

/** "MM/JJJJ" as in the spec badge text. */
fun monthYear(date: String): String =
    runCatching { LocalDate.parse(date).format(DateTimeFormatter.ofPattern("MM/yyyy")) }.getOrDefault(date)

fun dayDate(iso: String): String =
    runCatching { LocalDate.parse(iso.take(10)).format(DateTimeFormatter.ofPattern("dd.MM.yyyy")) }.getOrDefault(iso)
