package io.github.byoernn.truegames.data.catalog

import io.github.byoernn.truegames.model.Catalog
import java.time.Instant

/**
 * Client acceptance rules (spec FR-2, 7.4). Port of tools/lib/client.mjs in truegames-catalog;
 * the signed test vectors from that repo are the shared test list.
 */
object CatalogAcceptance {
    const val SUPPORTED_SCHEMA_MAJOR = 1

    enum class Reason { OK, BAD_SIGNATURE, NOT_JSON, UNKNOWN_MAJOR, LOWER_VERSION, SAME_VERSION, MALFORMED }

    sealed interface Result {
        val reason: Reason
        data class Accepted(val catalog: Catalog, val expired: Boolean, val keyIndex: Int) : Result {
            override val reason = Reason.OK
        }
        data class Rejected(override val reason: Reason) : Result
    }

    fun evaluate(bytes: ByteArray, signature: String?, verifier: SignatureVerifier, storedVersion: Long, now: Instant): Result {
        // 1. Signature over the exact bytes, before parsing anything.
        val keyIndex = verifier.verify(bytes, signature)
        if (keyIndex < 0) return Result.Rejected(Reason.BAD_SIGNATURE)

        val root = runCatching { CatalogJson.parseToJsonElement(bytes.decodeToString()) }.getOrNull()
            ?: return Result.Rejected(Reason.NOT_JSON)
        val obj = root as? kotlinx.serialization.json.JsonObject ?: return Result.Rejected(Reason.MALFORMED)

        // 2. Unknown major: drop, keep cache.
        val major = (obj["schemaVersion"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.toIntOrNull()
        if (major != SUPPORTED_SCHEMA_MAJOR) return Result.Rejected(Reason.UNKNOWN_MAJOR)

        // 3. Monotonic version.
        val version = (obj["catalogVersion"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.toLongOrNull()
            ?: return Result.Rejected(Reason.MALFORMED)
        if (version < storedVersion) return Result.Rejected(Reason.LOWER_VERSION)
        if (version == storedVersion) return Result.Rejected(Reason.SAME_VERSION)

        val catalog = runCatching { CatalogJson.decodeFromJsonElement(Catalog.serializer(), obj) }.getOrNull()
            ?: return Result.Rejected(Reason.MALFORMED)
        val expiresAt = runCatching { Instant.parse(catalog.expiresAt) }.getOrNull()
            ?: return Result.Rejected(Reason.MALFORMED)

        // 4. Expired is still shown; only ads are off (CATALOG_EXPIRED).
        return Result.Accepted(catalog, expired = now.isAfter(expiresAt), keyIndex = keyIndex)
    }

    /** Bundled fallback (catalogVersion 0) is trusted as part of the APK; only parsed. */
    fun parseBundled(bytes: ByteArray): Catalog = CatalogJson.decodeFromString(Catalog.serializer(), bytes.decodeToString())
}
