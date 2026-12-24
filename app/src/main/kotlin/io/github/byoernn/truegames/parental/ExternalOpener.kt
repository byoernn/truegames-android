package io.github.byoernn.truegames.parental

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.browser.customtabs.CustomTabsIntent
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import io.github.byoernn.truegames.R
import io.github.byoernn.truegames.data.library.EntrySource
import io.github.byoernn.truegames.data.library.LibraryEntry
import io.github.byoernn.truegames.data.library.OpenMode
import io.github.byoernn.truegames.data.parental.ParentalStore
import io.github.byoernn.truegames.model.CatalogEntry
import io.github.byoernn.truegames.model.ParentalPolicy
import io.github.byoernn.truegames.model.ParentalState
import io.github.byoernn.truegames.data.library.LibraryRepository

@EntryPoint
@InstallIn(SingletonComponent::class)
interface ParentalEntryPoint { fun parentalStore(): ParentalStore }

/**
 * The only way from the app's screens to a browser or another app. While the parental mode is locked it opens
 * nothing. ExternalLinksTest makes sure that no other file starts activities.
 */
object ExternalOpener {
    fun isRestricted(context: Context): Boolean =
        EntryPointAccessors.fromApplication(context.applicationContext, ParentalEntryPoint::class.java).parentalStore().isRestricted

    /** @throws android.content.ActivityNotFoundException like startActivity */
    fun start(context: Context, intent: Intent) {
        if (!refuse(context)) context.startActivity(intent)
    }

    /** @throws android.content.ActivityNotFoundException if there is no browser */
    fun customTab(context: Context, url: Uri) {
        if (!refuse(context)) CustomTabsIntent.Builder().setShowTitle(true).build().launchUrl(context, url)
    }

    private fun refuse(context: Context): Boolean {
        if (!isRestricted(context)) return false
        Toast.makeText(context, R.string.parental_needs_pin, Toast.LENGTH_SHORT).show()
        return true
    }
}

fun ParentalState.allows(entry: CatalogEntry): Boolean = ParentalPolicy.allows(this, LibraryRepository.catalogKey(entry.id), entry.ageRating.usk)

/** @param usk rating of the catalog entry, null if there is none. */
fun ParentalState.allows(entry: LibraryEntry, usk: Int?): Boolean =
    (this == ParentalState.Off || !entry.opensBrowser) && ParentalPolicy.allows(this, entry.id, usk)

/** Such a link is a full browser, so the parental mode never allows it. */
val LibraryEntry.opensBrowser: Boolean
    get() = source == EntrySource.USER_URL && (openMode == OpenMode.CUSTOM_TAB || url?.startsWith("https://") != true)
