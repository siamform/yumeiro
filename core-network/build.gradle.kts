// 22-Dec item 74 (incremental clean architecture): a pure Kotlin/JVM core module. Core modules never depend on
// :app or on a feature; scripts/ci/module_rules.sh enforces it in CI. See README.md for the responsibility and API.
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
  // Restructure P2-9a: the interceptors and the cookie store have OkHttp types in their public API, so this is api.
  api(libs.okhttp)
  // Restructure P2-9b: SmartDns builds its DNS-over-HTTPS engines (used inside, not in the API).
  implementation(libs.okhttp.dnsoverhttps)
  // Restructure P2-9d-2b: TmdbKey.forScrapers quotes the key as JSON (JsonPrimitive), as in :app; same version.
  implementation(libs.kotlinx.serialization.json)
  testImplementation(libs.junit)
  testImplementation(libs.okhttp.mockwebserver)
}
