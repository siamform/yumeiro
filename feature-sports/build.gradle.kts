// Restructure P2-17 (rebuild ADR-0001; features/sports.md level 2): live scores, fixtures and match pages (B15),
// SportsScores, SportsPicks and SportsShare, moved from :app in the same package dev.asfakul.yumeiro.sports, so no
// caller changed an import. A feature depends on core modules only: never on :app or another feature
// (scripts/ci/module_rules.sh). It needs no hooks: its only app edge was two tr() calls on values sent to TheSportsDB,
// a bug (BUG-014) fixed in the move, so the module has no text of its own. The screens (ui/screens/stream/Sports*) stay
// in :app with the other screens. AGP 9 compiles Kotlin itself.
plugins {
  alias(libs.plugins.android.library)
}

android {
  namespace = "dev.asfakul.yumeiro.sports"
  compileSdk { version = release(37) }
  defaultConfig {
    minSdk = 24 // the TV app's floor; the phone app is 28
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }
}

// Tests (CI: :feature-sports:testDebugUnitTest): GroupB15SportsTest, GroupB15SportsMoreTest, SportsPicksShareTest and
// SportsBroadcastsTest (moved from :app with the saved ESPN / TheSportsDB answers in src/test/resources/sports), and
// SportsQueryNamesTest (BUG-014). The tests that need app code (the Sports route, StreamLaunch, the match sheet) stay in
// :app.
dependencies {
  implementation(project(":core-common")) // PatternHolders (SportsPatternHolders)
  implementation(project(":core-android-network")) // NetworkClient: the ESPN and TheSportsDB calls
  implementation(libs.okhttp) // Request, the per-call timeout
  // load / loadDetail switch to Dispatchers.IO and share one Mutex.
  implementation(libs.kotlinx.coroutines.core)
  testImplementation(libs.junit)
  // org.json and the test context are the platform's: Robolectric. Same versions as :app's tests.
  testImplementation(libs.robolectric)
  testImplementation(libs.androidx.test.core)
  // The cache and back-off tests answer from a local server.
  testImplementation(libs.okhttp.mockwebserver)
}
