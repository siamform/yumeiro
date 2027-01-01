// Restructure P2-11c-3 (rebuild ADR-0001): the first feature module, the home-screen Continue Watching widget.
// A feature depends on core modules only: never on :app or another feature (scripts/ci/module_rules.sh). It reads the
// app through core contracts (ContinueSource, PrivacyState, ProfileLockState, WidgetHost) bound in the app's Koin graph,
// and hears changes on the EventBus. AGP 9 compiles Kotlin itself (no Kotlin Android plugin).
plugins {
  alias(libs.plugins.android.library)
}

android {
  namespace = "dev.asfakul.yumeiro.widget"
  compileSdk { version = release(37) }
  defaultConfig {
    minSdk = 24 // the TV app's floor; the phone app is 28
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }
  // The layout, the provider info and the widget's own words live here (placed widgets keep working: same receiver name).
  androidResources { enable = true }
  // Robolectric reads the module's resources (the layout and strings the intent and poster tests touch).
  testOptions { unitTests { isIncludeAndroidResources = true } }
}

// Tests (CI: :feature-widget:testDebugUnitTest): WidgetRulesTest (plain JUnit) and ContinueWidgetIntentTest
// (Robolectric: the open intent, the poster request). The tests that need the app's history and settings stay in :app
// (ContinueWidgetUpdatesTest). Test libraries are the app's, same versions.
dependencies {
  implementation(project(":core-common")) // EventBus, the Continue Watching contracts
  implementation(project(":core-android-security")) // PrivacyState, ProfileLockState
  implementation(project(":core-android-diagnostics")) // DiagLog
  implementation(project(":core-android-design-system")) // the logo and the shared words (Open, Resume)
  implementation(libs.kotlinx.coroutines.core)
  implementation(libs.koin.core)
  implementation(libs.coil.core)
  testImplementation(libs.junit)
  testImplementation(libs.robolectric)
  testImplementation(libs.androidx.test.core)
}
