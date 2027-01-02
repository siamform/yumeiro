// Restructure P2-19 (rebuild ADR-0001; features/scrobble.md level 2): Last.fm scrobbling (desktop sign-in, now
// playing, the offline queue), LastFm, LastFmSignature, Scrobbler, ScrobbleRules and ScrobblePatternHolders, moved from
// :app in the same package dev.asfakul.yumeiro.scrobble, so no caller changed an import. A feature depends on core
// modules only: never on :app or another feature (scripts/ci/module_rules.sh). Its app edges (the profile's secrets,
// the build's Last.fm key, cloud host and version, the translated messages, incognito) are hooks on LastFm and
// Scrobbler, set by app/.../scrobble/ScrobbleAppHooks.kt; the player state arrives as Scrobbler.Now. The settings card
// (PrivacyTrackingBackup.kt) stays in :app. AGP 9 compiles Kotlin itself.
plugins {
  alias(libs.plugins.android.library)
}

android {
  namespace = "dev.asfakul.yumeiro.scrobble"
  compileSdk { version = release(37) }
  defaultConfig {
    minSdk = 24 // the TV app's floor; the phone app is 28
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }
}

// Tests (CI: :feature-scrobble:testDebugUnitTest): LastFmTest, LastFmCloudSignTest, ScrobbleTrackerTest, TrackNamesTest,
// ScrobbleQueueTest and ScrobbleFlushMockedTest (moved from :app), and ScrobbleHooksTest (P2-19). The player-state
// mapping (ScrobbleAppHooksTest) and the device test (ScrobbleFlushDeviceTest) stay in :app.
dependencies {
  implementation(project(":core-common")) // PatternHolders (ScrobblePatternHolders)
  implementation(project(":core-android-network")) // NetworkClient: the Last.fm and Yumeiro Cloud calls
  implementation(libs.okhttp) // Request, FormBody
  implementation(libs.kotlinx.coroutines.core) // the queue Mutex, the watch scope, the hook flows
  testImplementation(libs.junit)
  // org.json and the test context are the platform's: Robolectric. Same versions as :app's tests.
  testImplementation(libs.robolectric)
  testImplementation(libs.androidx.test.core)
}
