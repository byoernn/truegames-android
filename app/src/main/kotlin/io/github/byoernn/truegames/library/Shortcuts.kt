package io.github.byoernn.truegames.library

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import androidx.core.graphics.drawable.toBitmap
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import io.github.byoernn.truegames.R
import io.github.byoernn.truegames.data.library.EntrySource
import io.github.byoernn.truegames.data.library.LibraryEntry
import io.github.byoernn.truegames.launch.LaunchActivity

/** FR-9: pinned shortcut per library entry; it starts LaunchActivity directly. */
object Shortcuts {
    fun supported(context: Context) = ShortcutManagerCompat.isRequestPinShortcutSupported(context)

    /** [iconModel] is the resolved image URL for catalog/link icons (null → app or launcher icon). */
    suspend fun pin(context: Context, entry: LibraryEntry, iconModel: String?): Boolean {
        if (!supported(context)) return false
        val icon = loadIcon(context, entry, iconModel)
        val intent = Intent(Intent.ACTION_VIEW, LaunchActivity.shortcutUri(entry.id), context, LaunchActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val info = ShortcutInfoCompat.Builder(context, "entry-${entry.id}")
            .setShortLabel(entry.title.take(25))
            .setLongLabel(entry.title)
            .setIcon(icon)
            .setIntent(intent)
            .build()
        return ShortcutManagerCompat.requestPinShortcut(context, info, null)
    }

    private suspend fun loadIcon(context: Context, entry: LibraryEntry, iconModel: String?): IconCompat {
        if (entry.source == EntrySource.USER_APP && entry.packageName != null) {
            runCatching { context.packageManager.getApplicationIcon(entry.packageName!!).toBitmap(192, 192, Bitmap.Config.ARGB_8888) }
                .getOrNull()?.let { return IconCompat.createWithAdaptiveBitmap(pad(it)) }
        }
        if (iconModel != null) {
            val result = context.imageLoader.execute(ImageRequest.Builder(context).data(iconModel).size(192).allowHardware(false).build())
            (result as? SuccessResult)?.image?.toBitmap()?.let { return IconCompat.createWithAdaptiveBitmap(pad(it)) }
        }
        return IconCompat.createWithResource(context, R.mipmap.ic_launcher)
    }

    /** Adaptive icons crop to the inner 66 %: centre the bitmap on a larger dark canvas. */
    private fun pad(src: Bitmap): Bitmap {
        val size = 288
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(out)
        c.drawColor(0xFF12141A.toInt())
        val inner = 176
        val off = (size - inner) / 2f
        c.drawBitmap(src, null, android.graphics.RectF(off, off, off + inner, off + inner), android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG))
        return out
    }
}
