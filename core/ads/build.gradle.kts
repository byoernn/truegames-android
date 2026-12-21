plugins {
    alias(libs.plugins.kotlin.jvm)
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }

dependencies {
    testImplementation(libs.junit)
    testImplementation(libs.truth)
}

// AdRules.kt is shared with buildSrc (build-time ID check), see buildSrc/build.gradle.kts.
sourceSets { main { kotlin.srcDir("src/shared/kotlin") } }
