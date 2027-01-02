// Restructure P2-15 (rebuild ADR-0001; features/sync.md level 2): the phone-to-TV sync protocol (r73 item 57), TvSync,
// moved from :app unchanged in the same package dev.asfakul.yumeiro.sync, so no caller changed an import.
// A feature depends on core modules only: never on :app or another feature (scripts/ci/module_rules.sh). TvSync needs
// none: the Android platform (Base64, org.json) and javax.crypto. TvSyncLink (the TV listener and the phone sender) stays
// in :app: it drives the app's extension engine, and moves when that engine has its module.
plugins {
  alias(libs.plugins.android.library)
}

android {
  namespace = "dev.asfakul.yumeiro.sync"
  compileSdk { version = release(37) }
  defaultConfig {
    minSdk = 24 // the TV app's floor; the phone app is 28
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }
}

// Tests (CI: :feature-tvsync:testDebugUnitTest): TvSyncTest, the five protocol tests moved from :app's R73TvSyncTest.
dependencies {
  testImplementation(libs.junit)
  // android.util.Base64 and org.json are the platform's: Robolectric. Same version as :app's tests.
  testImplementation(libs.robolectric)
}
