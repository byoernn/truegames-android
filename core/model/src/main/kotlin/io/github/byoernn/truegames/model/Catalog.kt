package io.github.byoernn.truegames.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * catalog.v1.json as published by the truegames-catalog repo.
 * The schema there (schema/catalog.v1.schema.json) is authoritative; unknown fields are ignored.
 */
@Serializable
data class Catalog(
    val schemaVersion: Int,
    val catalogVersion: Long,
    val generatedAt: String,
    val expiresAt: String,
    val minAppVersionCode: Int = 1,
    val categories: List<Category> = emptyList(),
    val entries: List<CatalogEntry> = emptyList(),
)

@Serializable
data class LocText(val de: String, val en: String? = null) {
    /** Missing English falls back to German (spec 6, i18n). */
    fun get(lang: String): String = if (lang == "en") en ?: de else de
}

@Serializable
data class LocTags(val de: List<String> = emptyList(), val en: List<String>? = null) {
    fun get(lang: String): List<String> = if (lang == "en") en ?: de else de
}

@Serializable
data class Category(val id: String, val title: LocText)

@Serializable
enum class EntryStatus {
    @SerialName("active") ACTIVE,
    @SerialName("coming_soon") COMING_SOON,
    @SerialName("under_review") UNDER_REVIEW,
    @SerialName("removed") REMOVED,
}

@Serializable
enum class EntryType {
    @SerialName("web") WEB,
    @SerialName("pwa") PWA,
    @SerialName("android") ANDROID,
}

@Serializable
enum class Orientation {
    @SerialName("portrait") PORTRAIT,
    @SerialName("landscape") LANDSCAPE,
    @SerialName("any") ANY,
}

@Serializable
data class Developer(val name: String, val url: String? = null)

@Serializable
data class AgeRating(val usk: Int)

@Serializable
data class WebTarget(val url: String, val allowedHosts: List<String>, val storageProfile: String)

@Serializable
data class AndroidTarget(val packageName: String, val playUrl: String)

@Serializable
data class CatalogEntry(
    val id: String,
    val status: EntryStatus,
    val type: EntryType,
    val title: LocText,
    val description: LocText,
    val tags: LocTags = LocTags(),
    val categories: List<String> = emptyList(),
    val developer: Developer,
    val isOwnTitle: Boolean,
    val icon: String,
    val cover: String,
    val screenshots: List<String> = emptyList(),
    val ageRating: AgeRating,
    val durationMin: Int,
    val orientation: Orientation = Orientation.ANY,
    val offline: Boolean = false,
    val inGameAds: Boolean = false,
    val iapCheckedAt: String,
    val iapCheckedVersion: String,
    val license: String? = null,
    val permissionRef: String? = null,
    val sourceUrl: String? = null,
    val hostedBy: String = "self",
    val featured: Boolean = false,
    val addedAt: String,
    val web: WebTarget? = null,
    val android: AndroidTarget? = null,
    val saveInfo: LocText,
    val hasDemoOrLite: Boolean = false,
    val truegamesProgress: Boolean = false,
)
