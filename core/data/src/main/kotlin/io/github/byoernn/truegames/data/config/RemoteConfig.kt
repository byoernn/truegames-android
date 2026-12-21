package io.github.byoernn.truegames.data.config

import io.github.byoernn.truegames.data.catalog.CatalogJson
import io.github.byoernn.truegames.data.catalog.SignatureVerifier
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.longOrNull

/** Effective ad settings after clamping (spec 5.8). Field names mirror config.v1.json. */
data class AdSettings(
    val enabled: Boolean,
    val bannerDiscover: Boolean,
    val bannerDetail: Boolean,
    val clipEnabled: Boolean,
    val allowVideo: Boolean,
    val minActiveMinutes: Int,
    val cooldownMinutes: Int,
    val graceHours: Int,
    val graceRounds: Int,
    val afterRewardedMinutes: Int,
    val maxPerHour: Int,
    val maxPerDay: Int,
    val rewardedEnabled: Boolean,
    val rewardedMaxPerDay: Int,
    val adFreeHours: Int,
) {
    companion object {
        /** Values promised in the fairness charter, built into the app. */
        val CHARTER = AdSettings(
            enabled = true, bannerDiscover = true, bannerDetail = true, clipEnabled = true, allowVideo = true,
            minActiveMinutes = 8, cooldownMinutes = 15, graceHours = 48, graceRounds = 3, afterRewardedMinutes = 30,
            maxPerHour = 2, maxPerDay = 4, rewardedEnabled = true, rewardedMaxPerDay = 4, adFreeHours = 3,
        )
    }
}

data class EffectiveConfig(
    val configVersion: Long,
    val ads: AdSettings,
    val blockedEntryIds: Set<String>,
    val disableWebAddForHosts: Set<String>,
    val stricterThanCharter: Boolean,
)

/** Port of tools/lib/config.mjs (truegames-catalog). Remote may only tighten. */
object RemoteConfig {
    enum class Reason { OK, BAD_SIGNATURE, NOT_JSON, MALFORMED, LOWER_VERSION, SAME_VERSION }

    sealed interface Result {
        val reason: Reason
        data class Accepted(val config: EffectiveConfig) : Result { override val reason = Reason.OK }
        data class Rejected(override val reason: Reason) : Result
    }

    fun defaults(charter: AdSettings = AdSettings.CHARTER) =
        EffectiveConfig(0, charter, emptySet(), emptySet(), stricterThanCharter = false)

    fun evaluate(bytes: ByteArray, signature: String?, verifier: SignatureVerifier, storedVersion: Long, charter: AdSettings = AdSettings.CHARTER): Result {
        if (verifier.verify(bytes, signature) < 0) return Result.Rejected(Reason.BAD_SIGNATURE)
        val root = runCatching { CatalogJson.parseToJsonElement(bytes.decodeToString()) }.getOrNull() as? JsonObject
            ?: return Result.Rejected(Reason.NOT_JSON)
        val version = root.long("configVersion") ?: return Result.Rejected(Reason.MALFORMED)
        if (version < storedVersion) return Result.Rejected(Reason.LOWER_VERSION)
        if (version == storedVersion) return Result.Rejected(Reason.SAME_VERSION)
        return Result.Accepted(clamp(root, charter))
    }

    fun clamp(root: JsonObject, charter: AdSettings = AdSettings.CHARTER): EffectiveConfig {
        val ads = root.obj("ads")
        val banner = ads?.obj("banner")
        val clip = ads?.obj("interstitial")
        val rew = ads?.obj("rewarded")
        fun and(remote: Boolean?, builtIn: Boolean) = builtIn && remote != false
        fun atLeast(remote: Long?, builtIn: Int) = if (remote != null && remote >= 0) maxOf(remote, builtIn.toLong()).toInt() else builtIn
        fun atMost(remote: Long?, builtIn: Int) = if (remote != null && remote >= 0) minOf(remote, builtIn.toLong()).toInt() else builtIn
        val c = charter
        val effective = AdSettings(
            enabled = and(ads?.bool("enabled"), c.enabled),
            bannerDiscover = and(banner?.bool("discover"), c.bannerDiscover),
            bannerDetail = and(banner?.bool("detail"), c.bannerDetail),
            clipEnabled = and(clip?.bool("enabled"), c.clipEnabled),
            allowVideo = and(clip?.bool("allowVideo"), c.allowVideo),
            minActiveMinutes = atLeast(clip?.long("minActiveMinutes"), c.minActiveMinutes),
            cooldownMinutes = atLeast(clip?.long("cooldownMinutes"), c.cooldownMinutes),
            graceHours = atLeast(clip?.long("graceHours"), c.graceHours),
            graceRounds = atLeast(clip?.long("graceRounds"), c.graceRounds),
            afterRewardedMinutes = atLeast(clip?.long("afterRewardedMinutes"), c.afterRewardedMinutes),
            maxPerHour = atMost(clip?.long("maxPerHour"), c.maxPerHour),
            maxPerDay = atMost(clip?.long("maxPerDay"), c.maxPerDay),
            rewardedEnabled = and(rew?.bool("enabled"), c.rewardedEnabled),
            rewardedMaxPerDay = atMost(rew?.long("maxPerDay"), c.rewardedMaxPerDay),
            adFreeHours = atLeast(rew?.long("adFreeHours"), c.adFreeHours),
        )
        return EffectiveConfig(
            configVersion = root.long("configVersion") ?: 0,
            ads = effective,
            blockedEntryIds = root.strings("blockedEntryIds"),
            disableWebAddForHosts = root.strings("disableWebAddForHosts"),
            stricterThanCharter = effective != charter,
        )
    }

    private fun JsonObject.obj(k: String) = this[k] as? JsonObject
    private fun JsonObject.prim(k: String) = this[k] as? JsonPrimitive
    private fun JsonObject.bool(k: String) = prim(k)?.takeIf { !it.isString }?.booleanOrNull
    /** Integers only: 1.5 or "8" count as invalid and fall back to the charter. */
    private fun JsonObject.long(k: String) = prim(k)?.takeIf { !it.isString && !it.content.contains('.') }?.longOrNull
    private fun JsonObject.strings(k: String): Set<String> =
        (this[k] as? kotlinx.serialization.json.JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content }?.toSet() ?: emptySet()
}
