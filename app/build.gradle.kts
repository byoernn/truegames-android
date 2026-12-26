import io.github.byoernn.truegames.ads.AdIds
import io.github.byoernn.truegames.ads.AdMode

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
    alias(libs.plugins.baselineprofile)
    alias(libs.plugins.roborazzi)
}

// Version from version.txt (x.y.z). A new value there triggers the GitHub release workflow.
val appVersion = rootProject.file("version.txt").readText().trim().also {
    require(Regex("^\\d+\\.\\d+\\.\\d+$").matches(it)) { "version.txt muss die Form 1.2.3 haben, ist: $it" }
}
val appVersionCode = appVersion.split('.').map(String::toInt).let { (a, b, c) -> a * 10_000 + b * 100 + c }

// Release signing only from the environment (CI secrets); never from files in the repo.
val releaseKeystore = System.getenv("TG_KEYSTORE")?.takeIf { it.isNotBlank() }

// Mode A (spec 8.0): private, no ads, no ads SDK in release. Switch only with an app update.
val adModeSetting = AdMode.A_NO_ADS

android {
    namespace = "io.github.byoernn.truegames"
    compileSdk = 37
    compileSdkMinor = 2

    defaultConfig {
        applicationId = "io.github.byoernn.truegames"
        minSdk = 26
        targetSdk = 36
        versionCode = appVersionCode
        versionName = appVersion
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("String", "AD_MODE", "\"${adModeSetting.name}\"")
        manifestPlaceholders["admobAppId"] = ""
        // Catalog host and embedded public keys (spec 7.4/7.8). Empty: bundled catalog only.
        // Set in ~/.gradle/gradle.properties or CI: truegames.catalogBaseUrl, truegames.catalogKeys, truegames.configKeys
        buildConfigField("String", "CATALOG_BASE_URL", "\"${providers.gradleProperty("truegames.catalogBaseUrl").getOrElse("")}\"")
        buildConfigField("String", "CATALOG_PUBLIC_KEYS", "\"${providers.gradleProperty("truegames.catalogKeys").getOrElse("")}\"")
        buildConfigField("String", "REPORT_EMAIL", "\"${providers.gradleProperty("truegames.reportEmail").getOrElse("")}\"")
        // Owner data for the legal texts; set in ~/.gradle/gradle.properties or CI secrets, never committed.
        buildConfigField("String", "LEGAL_NAME", "\"${providers.gradleProperty("truegames.legalName").getOrElse("")}\"")
        buildConfigField("String", "CONTACT_EMAIL", "\"${providers.gradleProperty("truegames.contactEmail").getOrElse("")}\"")
        // Play Games (spec 19.2): off until the owner registers the app and sets these properties.
        val pgsAppId = providers.gradleProperty("truegames.playGamesAppId").getOrElse("")
        resValue("string", "pgs_app_id", pgsAppId)
        buildConfigField("boolean", "PLAY_GAMES", pgsAppId.isNotBlank().toString())
        buildConfigField("String", "PLAY_GAMES_ACHIEVEMENTS", "\"${providers.gradleProperty("truegames.playGamesAchievements").getOrElse("")}\"")
        buildConfigField("String", "CONFIG_PUBLIC_KEYS", "\"${providers.gradleProperty("truegames.configKeys").getOrElse("")}\"")
    }

    flavorDimensions += "dist"
    productFlavors {
        // play: Play-Store build without REQUEST_INSTALL_PACKAGES. A "full" flavor with installer follows later.
        create("play") {
            dimension = "dist"
            buildConfigField("String", "UPDATE_REPO", "\"\"") // Play updates the app; no own check (Play policy)
            buildConfigField("boolean", "PARENTAL_MODE", "false") // owner decision: only in the GitHub build
        }
        // github: APK on GitHub Releases (Obtainium). Own package so it never clashes with the Play build's signature.
        create("github") {
            dimension = "dist"
            applicationIdSuffix = ".github"
            // Daily check of GitHub's latest release; the app downloads the APK and opens Android's installer.
            buildConfigField("String", "UPDATE_REPO", "\"byoernn/truegames-android\"")
            buildConfigField("boolean", "PARENTAL_MODE", "true")
        }
    }

    signingConfigs {
        if (releaseKeystore != null) create("release") {
            storeFile = file(releaseKeystore)
            storePassword = System.getenv("TG_KEYSTORE_PASSWORD")
            keyAlias = System.getenv("TG_KEY_ALIAS")?.takeIf { it.isNotBlank() } ?: "truegames"
            keyPassword = System.getenv("TG_KEYSTORE_PASSWORD")
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
            manifestPlaceholders["admobAppId"] = AdIds.TEST_APP_ID
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            manifestPlaceholders["admobAppId"] = ""
            signingConfigs.findByName("release")?.let { signingConfig = it }
        }
        create("beta") {
            initWith(getByName("release"))
            applicationIdSuffix = ".beta"
            versionNameSuffix = "-beta"
            matchingFallbacks += "release"
            signingConfig = signingConfigs.getByName("debug")
            manifestPlaceholders["admobAppId"] = AdIds.TEST_APP_ID
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
        resValues = true
    }
    testOptions { unitTests.isIncludeAndroidResources = true }
    lint {
        warningsAsErrors = false
        error += listOf("MissingTranslation", "HardcodedText")
        checkDependencies = true
    }
    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }
}

// Build-time guard: test vs. production ad IDs (DoD M0) and no ads SDK in mode-A release builds.
androidComponents {
    onVariants { variant ->
        val name = variant.name.replaceFirstChar { it.uppercase() }
        val runtime = variant.runtimeConfiguration
        val task = tasks.register<VerifyAdConfigTask>("verify${name}AdConfig") {
            group = "verification"
            description = "Prüft Werbe-IDs und Ads-SDK für ${variant.name}"
            buildType.set(variant.buildType ?: "unknown")
            adMode.set(adModeSetting.name)
            appId.set(variant.manifestPlaceholders.getting("admobAppId"))
            runtimeModules.set(
                runtime.incoming.resolutionResult.rootComponent.map { root ->
                    val seen = linkedSetOf<String>()
                    fun walk(c: org.gradle.api.artifacts.result.ResolvedComponentResult) {
                        c.dependencies.filterIsInstance<org.gradle.api.artifacts.result.ResolvedDependencyResult>().forEach { d ->
                            val m = d.selected.moduleVersion ?: return@forEach
                            if (seen.add("${m.group}:${m.name}")) walk(d.selected)
                        }
                    }
                    walk(root)
                    seen.toList()
                },
            )
            report.set(layout.buildDirectory.file("reports/ad-config/${variant.name}.txt"))
        }
        tasks.matching { it.name == "pre${name}Build" }.configureEach { dependsOn(task) }
    }
}

dependencies {
    implementation(project(":core:model"))
    implementation(project(":core:data"))
    implementation(project(":core:ads"))
    implementation(project(":feature:player"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons)
    implementation(libs.webkit)
    implementation(libs.profileinstaller)
    baselineProfile(project(":baselineprofile"))
    implementation(libs.hilt.android)
    implementation(libs.hilt.navigation.compose)
    implementation(libs.hilt.work)
    ksp(libs.hilt.androidx.compiler)
    implementation(libs.work.runtime)
    implementation(libs.okhttp)
    // Play Games only in the Play build; the GitHub build stays free of Google's proprietary SDK.
    "playImplementation"(libs.play.games.v2)
    implementation(libs.coil.compose)
    implementation(libs.coil.okhttp)
    implementation(libs.browser)
    implementation(libs.kotlinx.coroutines.android)
    ksp(libs.hilt.compiler)
    debugImplementation(libs.compose.ui.tooling)

    testImplementation(libs.junit)
    testImplementation(libs.truth)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
    debugImplementation(libs.compose.ui.test.manifest)
    androidTestImplementation(libs.androidx.test.junit)
    androidTestImplementation(libs.androidx.test.runner)
}
