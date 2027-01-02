// Restructure P2-7 (rebuild ADR-0001 L22-23 and L63, plan P2-7): on-device storage that touches Android (files under
// cacheDir, SharedPreferences). First resident: DataCache, moved unchanged from :app (same package, disk layout, prefs).
// An Android-only core module (core-android-*): it may use Android APIs and depend on core-* / core-android-* modules
// only; no pure core-* module may depend on it. scripts/ci/module_rules.sh enforces both rules. AGP 9 compiles Kotlin
// itself (no Kotlin Android plugin).
plugins {
  alias(libs.plugins.android.library)
}

android {
  namespace = "dev.asfakul.yumeiro.storage"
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
  // @VisibleForTesting only (class retention): compile-only, so the app's runtime classpath is unchanged.
  compileOnly(libs.androidx.annotation)
  testImplementation(libs.junit)
}
