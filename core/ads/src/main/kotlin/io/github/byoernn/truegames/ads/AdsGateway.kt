package io.github.byoernn.truegames.ads

enum class AdFormat { BANNER, CLIP, REWARDED }

/** Boundary to an ads SDK. Release builds in mode A only ever get [NoAdsGateway]. */
interface AdsGateway {
    val mode: AdMode
    fun canRequestAds(): Boolean
}

object NoAdsGateway : AdsGateway {
    override val mode = AdMode.A_NO_ADS
    override fun canRequestAds() = false
}
