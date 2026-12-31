// Restructure Phase 1 (rebuild ADR-0001, owner prompt 006): an Android-only core module (core-android-*).
// It may use Android APIs and depend on core-* / core-android-* modules only; no pure core-* module may depend on it.
// scripts/ci/module_rules.sh enforces both rules. AGP 9 compiles Kotlin itself (no Kotlin Android plugin).
plugins {
  alias(libs.plugins.android.library)
}

android {
  namespace = "dev.asfakul.yumeiro.performance"
  compileSdk { version = release(37) }
  defaultConfig {
    minSdk = 24 // the TV app's floor; the phone app is 28
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }
}

dependencies {
  testImplementation(libs.junit)
}
