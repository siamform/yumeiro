// Restructure P2-24b (rebuild ADR-0001; stream contract in features/stream.md): the pure model of streams. It starts
// with DrmScheme, which the online models need before they can leave :app (online contract step 1). P2-25b: ByteSource
// (package stream.local). StreamRequest, Resolution, Sniff, MediaKind and StreamFormat go to
// :core-android-streams-model instead (they use Android's Uri, org.json, media3 and strings; rebuild
// features/stream.md). Core modules never depend on :app or on a feature; scripts/ci/module_rules.sh enforces it in
// CI. See README.md for the responsibility and API.
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
  alias(libs.plugins.kotlin.jvm)
}

java {
  sourceCompatibility = JavaVersion.VERSION_17
  targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
  compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

dependencies {
  testImplementation(libs.junit)
}
