package io.github.byoernn.truegames.di

import android.content.Context
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import io.github.byoernn.truegames.BuildConfig
import io.github.byoernn.truegames.data.catalog.CatalogRepository
import io.github.byoernn.truegames.data.catalog.CatalogSettings
import io.github.byoernn.truegames.data.session.SessionRecorder
import okhttp3.Cache
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    private fun keys(raw: String) = raw.split(',').map { it.trim() }.filter { it.isNotEmpty() }

    @Provides @Singleton
    fun okHttp(@ApplicationContext context: Context): OkHttpClient = OkHttpClient.Builder()
        .cache(Cache(File(context.cacheDir, "http"), 20L * 1024 * 1024))
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    @Provides @Singleton
    fun catalogSettings() = CatalogSettings(
        baseUrl = BuildConfig.CATALOG_BASE_URL.ifBlank { null },
        catalogKeys = keys(BuildConfig.CATALOG_PUBLIC_KEYS),
        configKeys = keys(BuildConfig.CONFIG_PUBLIC_KEYS),
    )

    @Provides @Singleton
    fun sessionRecorder(@ApplicationContext context: Context) = SessionRecorder(File(context.filesDir, "sessions"))

    @Provides @Singleton
    fun catalogRepository(@ApplicationContext context: Context, http: OkHttpClient, settings: CatalogSettings) =
        CatalogRepository(
            dir = File(context.filesDir, "catalog"),
            bundled = { context.assets.open("catalog/catalog.v1.json").use { it.readBytes() } },
            http = http,
            settings = settings,
        )
}
