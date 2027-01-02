// Restructure P2-5 (rebuild ADR-0001, plan P2-5): the app's language and its text outside screens (Tr, AppLanguage).
// An Android-only core module (core-android-*): it may use Android APIs and depend on core-* / core-android-* modules
// only; no pure core-* module may depend on it. scripts/ci/module_rules.sh enforces both rules. AGP 9 compiles Kotlin
// itself (no Kotlin Android plugin). The pure parts (Coverage, WorldLanguages) live in :core-common, same package.
plugins {
  alias(libs.plugins.android.library)
}

android {
  namespace = "dev.asfakul.yumeiro.l10n"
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
  implementation(project(":core-common")) // Coverage (Lang.complete, available()); not in this module's API
  // @StringRes only (class retention): compile-only, so the app's runtime classpath is unchanged.
  compileOnly(libs.androidx.annotation)
  testImplementation(libs.junit)
}
