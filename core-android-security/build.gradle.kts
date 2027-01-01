// Restructure Phase 1 (rebuild ADR-0001, owner prompt 006): an Android-only core module (core-android-*).
// It may use Android APIs and depend on core-* / core-android-* modules only; no pure core-* module may depend on it.
// scripts/ci/module_rules.sh enforces both rules. AGP 9 compiles Kotlin itself (no Kotlin Android plugin).
plugins {
  alias(libs.plugins.android.library)
}

android {
  namespace = "dev.asfakul.yumeiro.security.core"
  compileSdk { version = release(37) }
  defaultConfig {
    minSdk = 24 // the TV app's floor; the phone app is 28
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }
}

// Restructure P1-7: plain JUnit tests for the pure parts (SealedEnvelope, Redaction); CI: :core-android-security:testDebugUnitTest.
dependencies {
  // P2-6: PrivacyState has StateFlow in its public API, so this is api (the app already has the same version).
  api(libs.kotlinx.coroutines.core)
  testImplementation(libs.junit)
}
