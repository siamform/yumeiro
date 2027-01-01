// Restructure P2-10b (rebuild ADR-0001 L23: core-android-diagnostics, the diagnostics code that touches Android).
// First residents: WindowRoots (the process's window roots and their WebViews) and ExitReasons (which Android exit
// records become a crash report), moved unchanged from :app in the same package dev.asfakul.yumeiro.diagnostics, so no
// caller changed an import. An Android-only core module (core-android-*): it may use Android APIs and depend on
// core-* / core-android-* modules only; no pure core-* module may depend on it. scripts/ci/module_rules.sh enforces
// both rules. AGP 9 compiles Kotlin itself.
plugins {
  alias(libs.plugins.android.library)
}

android {
  namespace = "dev.asfakul.yumeiro.androiddiagnostics"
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
  // ExitReasons.of is @RequiresApi(30) (class retention): compile-only, so the app's runtime classpath is unchanged.
  compileOnly(libs.androidx.annotation)
  testImplementation(libs.junit)
}
