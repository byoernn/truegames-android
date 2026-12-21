plugins {
    alias(libs.plugins.android.test)
    alias(libs.plugins.baselineprofile)
}

android {
    namespace = "io.github.byoernn.truegames.baselineprofile"
    compileSdk = 37
    compileSdkMinor = 2
    defaultConfig {
        minSdk = 28
        targetSdk = 36
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    targetProjectPath = ":app"
    flavorDimensions += "dist"
    productFlavors { create("play") { dimension = "dist" } }
}

// Generated on a device/emulator: ./gradlew :app:generatePlayReleaseBaselineProfile
baselineProfile { useConnectedDevices = true }

dependencies {
    implementation(libs.androidx.test.junit)
    implementation(libs.androidx.test.runner)
    implementation(libs.benchmark.macro)
}
