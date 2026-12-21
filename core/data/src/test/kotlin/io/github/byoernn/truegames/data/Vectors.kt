package io.github.byoernn.truegames.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Signed test vectors copied from truegames-catalog/test/vectors (scripts/sync-catalog.sh). */
@Serializable
data class VectorCase(
    val file: String,
    val sig: String? = null,
    val storedVersion: Long = 0,
    val expect: String,
    val expired: Boolean = false,
    val stricterThanCharter: Boolean? = null,
)

@Serializable
data class VectorKeys(val catalog: List<String>, val config: List<String>)

@Serializable
data class VectorManifest(val now: String, val publicKeys: VectorKeys, val cases: List<VectorCase>)

object Vectors {
    private val json = Json { ignoreUnknownKeys = true }
    fun bytes(name: String): ByteArray =
        requireNotNull(javaClass.getResourceAsStream("/vectors/$name")) { "Vektor $name fehlt" }.use { it.readBytes() }
    fun text(name: String?): String? = name?.let { bytes(it).decodeToString() }
    fun validCatalog(): io.github.byoernn.truegames.model.Catalog =
        io.github.byoernn.truegames.data.catalog.CatalogJson.decodeFromString(io.github.byoernn.truegames.model.Catalog.serializer(), text("catalog-valid.json")!!)
    val manifest: VectorManifest by lazy { json.decodeFromString(VectorManifest.serializer(), bytes("manifest.json").decodeToString()) }
}
