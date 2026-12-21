plugins { `kotlin-dsl` }

repositories { mavenCentral() }

// Same source as :core:ads, so the build-time check and the unit-tested rule cannot drift apart.
sourceSets { main { kotlin.srcDir("../core/ads/src/shared/kotlin") } }
