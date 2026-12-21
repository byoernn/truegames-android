package io.github.byoernn.truegames.library

import android.app.Activity
import android.content.Context
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.games.PlayGames
import com.google.android.gms.games.PlayGamesSdk
import io.github.byoernn.truegames.BuildConfig
import io.github.byoernn.truegames.data.library.AchievementSink
import kotlinx.coroutines.suspendCancellableCoroutine
import java.lang.ref.WeakReference
import kotlin.coroutines.resume

/**
 * Google Play Games Services v2 for TrueGames' own achievements (spec 19.2).
 * Feature flag: only active when the owner set `truegames.playGamesAppId` and the console ids
 * (`truegames.playGamesAchievements=tg_first_play=CgkI…,…`). Devices without Google services:
 * invisible. Sign-in is automatic (no dialog); without it unlocks stay queued.
 */
object PlayGames {
    private val consoleIds: Map<String, String> by lazy {
        BuildConfig.PLAY_GAMES_ACHIEVEMENTS.split(',').mapNotNull { pair ->
            val (k, v) = pair.split('=', limit = 2).takeIf { it.size == 2 } ?: return@mapNotNull null
            k.trim() to v.trim()
        }.filter { it.first.isNotEmpty() && it.second.isNotEmpty() }.toMap()
    }
    private var initialised = false
    private var activity = WeakReference<Activity>(null)

    fun available(context: Context): Boolean =
        BuildConfig.PLAY_GAMES && consoleIds.isNotEmpty() &&
            GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context) == ConnectionResult.SUCCESS

    fun init(context: Context) {
        if (initialised || !available(context)) return
        PlayGamesSdk.initialize(context)
        initialised = true
    }

    /** The v2 clients need an activity; MainActivity registers itself while resumed. */
    fun attach(a: Activity?) { activity = WeakReference(a) }

    val sink = object : AchievementSink {
        override suspend fun unlock(id: String): Boolean {
            val a = activity.get() ?: return false
            if (!initialised) return false
            val consoleId = consoleIds[id] ?: return false
            val signedIn = suspendCancellableCoroutine { cont ->
                PlayGames.getGamesSignInClient(a).isAuthenticated
                    .addOnCompleteListener { t -> cont.resume(t.isSuccessful && t.result.isAuthenticated) }
            }
            if (!signedIn) return false
            PlayGames.getAchievementsClient(a).unlock(consoleId)
            return true
        }
    }
}
