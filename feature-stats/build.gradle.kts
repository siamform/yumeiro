// Restructure P2-12 (rebuild ADR-0001; features/stats.md level 2): the profile statistics (F-17), ActivityLog and
// StatsMath, moved from :app unchanged in the same package dev.asfakul.yumeiro.stats, so no caller changed an import.
// A feature depends on core modules only: never on :app or another feature (scripts/ci/module_rules.sh). The two app
// facts ActivityLog read (the profile's file name, incognito + the PROFILE_STATS flag) are hooks MTApplication sets.
// The screen (ui/screens/stats/StatsScreen) stays in :app with the other screens. AGP 9 compiles Kotlin itself.
plugins {
  alias(libs.plugins.android.library)
}

android {
  namespace = "dev.asfakul.yumeiro.stats"
  compileSdk { version = release(37) }
  defaultConfig {
    minSdk = 24 // the TV app's floor; the phone app is 28
  }
  // StatsMath's milestone word is this module's string (R = dev.asfakul.yumeiro.stats.R), in every app language.
  androidResources { enable = true }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }
}

// Tests (CI: :feature-stats:testDebugUnitTest): F17StatsTest (plain JUnit, moved from :app) and ActivityLogHooksTest.
dependencies {
  implementation(project(":core-android-l10n")) // tr: the milestone word in the picked language
  // ActivityLog.days is a StateFlow (public API).
  api(libs.kotlinx.coroutines.core)
  testImplementation(libs.junit)
  // ActivityLogHooksTest reads and writes real SharedPreferences (Robolectric). Same versions as :app's tests.
  testImplementation(libs.robolectric)
  testImplementation(libs.androidx.test.core)
}
