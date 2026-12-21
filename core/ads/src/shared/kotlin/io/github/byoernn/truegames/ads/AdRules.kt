package io.github.byoernn.truegames.ads

// Shared with buildSrc: the same rule runs in unit tests and as a build-time check.

/**
 * Operating mode (spec 8.0). The MVP ships in mode A: private, no ads, no ads SDK in release.
 * Mode B (fair ads per charter, chapter 5) is prepared but only built into debug/beta.
 */
enum class AdMode { A_NO_ADS, B_FAIR_ADS }

/** Ad unit / app IDs. Only Google's public test IDs may ever appear in debug or beta builds. */
object AdIds {
    const val TEST_APP_ID = "ca-app-pub-3940256099942544~3347511713"
    private val TEST_PUBLISHER = "ca-app-pub-3940256099942544"

    fun isTestId(id: String): Boolean = id.startsWith(TEST_PUBLISHER)

    /**
     * The rule enforced at build time (see app/build.gradle.kts, task verify<Variant>AdConfig):
     * release in mode A has no app ID at all; debug/beta may only use test IDs.
     */
    fun violation(buildType: String, mode: AdMode, appId: String): String? = when {
        buildType == "release" && mode == AdMode.A_NO_ADS && appId.isNotEmpty() ->
            "Release im Modus A darf keine AdMob-App-ID enthalten (gefunden: $appId)"
        buildType == "release" && mode == AdMode.B_FAIR_ADS && (appId.isEmpty() || isTestId(appId)) ->
            "Release im Modus B braucht eine Produktions-App-ID"
        buildType != "release" && appId.isNotEmpty() && !isTestId(appId) ->
            "Build-Typ $buildType darf nur Test-IDs verwenden (gefunden: $appId)"
        else -> null
    }
}
