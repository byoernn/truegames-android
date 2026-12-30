package io.github.byoernn.truegames.ui

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import io.github.byoernn.truegames.ui.common.GamesLayout
import io.github.byoernn.truegames.ui.common.GamesLayout.Screen
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class GamesLayoutTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test fun eachScreenKeepsItsOwnChoice() {
        assertThat(Screen.entries.map { GamesLayout.load(context, it) }.toSet()).containsExactly(GamesLayout.TILES)
        GamesLayout.LIST.save(context, Screen.LIBRARY)
        assertThat(GamesLayout.load(context, Screen.LIBRARY)).isEqualTo(GamesLayout.LIST)
        assertThat(GamesLayout.load(context, Screen.DISCOVER)).isEqualTo(GamesLayout.TILES)
    }

    /** Version 0.9.0 stored the choice under these names; an update must keep it. */
    @Test fun choiceFrom090Survives() {
        context.getSharedPreferences("discover", Context.MODE_PRIVATE).edit().putString("layout", "LIST").commit()
        assertThat(GamesLayout.load(context, Screen.DISCOVER)).isEqualTo(GamesLayout.LIST)
    }

    @Test fun unknownValueFallsBackToTiles() {
        context.getSharedPreferences("library", Context.MODE_PRIVATE).edit().putString("layout", "KAPUTT").commit()
        assertThat(GamesLayout.load(context, Screen.LIBRARY)).isEqualTo(GamesLayout.TILES)
    }
}
