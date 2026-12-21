package io.github.byoernn.truegames.library

import android.app.Activity
import android.content.Context
import io.github.byoernn.truegames.data.library.AchievementSink

/**
 * GitHub build: no Google Play Games SDK at all (keeps this GPL build free of proprietary code).
 * Same surface as the Play flavour's PlayGames; TrueGames achievements stay local.
 */
object PlayGames {
    @Suppress("UNUSED_PARAMETER") fun available(context: Context): Boolean = false
    @Suppress("UNUSED_PARAMETER") fun init(context: Context) {}
    @Suppress("UNUSED_PARAMETER") fun attach(a: Activity?) {}
    val sink = object : AchievementSink {
        override suspend fun unlock(id: String): Boolean = false
    }
}
