// Restructure Phase 1 (rebuild ADR-0001, owner prompt 006): an Android-only core module (core-android-*).
// It may use Android APIs and depend on core-* / core-android-* modules only; no pure core-* module may depend on it.
// scripts/ci/module_rules.sh enforces both rules. AGP 9 compiles Kotlin itself (no Kotlin Android plugin).
plugins {
  alias(libs.plugins.android.library)
}

android {
  namespace = "dev.asfakul.yumeiro.designsystem"
  compileSdk { version = release(37) }
  defaultConfig {
    minSdk = 24 // the TV app's floor; the phone app is 28
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }
}

// Restructure P1-4: tokens are Compose values (Dp, FontWeight, spring specs). No @Composable code here, so no Compose
// compiler plugin. Versions come from the same BOM as the app; nothing new reaches the APK.
// P2-11c-3 CI fix (ERR-003): the BOM is `api`, because the three `api` libraries below have no version of their own.
// With `implementation`, a module that uses this one without the BOM (`:feature-widget`) can't resolve them
// ("Could not find androidx.compose.ui:ui-unit:."). The app declares the same BOM, so its versions don't change.
dependencies {
  api(platform(libs.androidx.compose.bom))
  api(libs.androidx.compose.ui.unit)
  api(libs.androidx.compose.ui.text)
  api(libs.androidx.compose.animation.core)
  testImplementation(libs.junit)
}
