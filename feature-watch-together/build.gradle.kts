// Restructure P2-16 (rebuild ADR-0001; features/watch.md level 2): Watch Together (same Wi-Fi rooms and internet rooms),
// WatchTogether, moved from :app in the same package dev.asfakul.yumeiro.watch, so no caller changed an import.
// A feature depends on core modules only: never on :app or another feature (scripts/ci/module_rules.sh). The app parts
// it used (the online player's state, opening a title, the error message, CLOUD_HOST) are the hooks nowPlaying,
// openTitle, showError and cloudHost, set by MTApplication. The screens (ui/screens/watch) stay in :app with the other
// screens. AGP 9 compiles Kotlin itself.
plugins {
  alias(libs.plugins.android.library)
}

android {
  namespace = "dev.asfakul.yumeiro.watch"
  compileSdk { version = release(37) }
  defaultConfig {
    minSdk = 24 // the TV app's floor; the phone app is 28
  }
  // The room's messages are this module's strings (R = dev.asfakul.yumeiro.watch.R), in every app language.
  androidResources { enable = true }
  // WatchTogetherHooksTest reads the real room name ("Yumeiro room") from these resources.
  testOptions { unitTests { isIncludeAndroidResources = true } }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }
}

// Tests (CI: :feature-watch-together:testDebugUnitTest): R48WatchTogetherRulesTest (moved from :app) and
// WatchTogetherHooksTest. WatchTogetherHostTest stays in :app: it runs through MTApplication's hooks and the Toast.
dependencies {
  implementation(project(":core-android-l10n")) // tr: the room's messages in the picked language
  implementation(project(":core-android-network")) // NetworkClient: the guest poll, the online room's calls
  // bind(Player) is public API. Same artifact and version :app uses.
  api(libs.media3.common)
  // status / found are StateFlows (public API).
  api(libs.kotlinx.coroutines.core)
  // follow and startOnline switch to Dispatchers.Main, which this artifact provides (:app has it too).
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.okhttp) // the guest poll, POST /action and the online room's WebSocket
  implementation(libs.nanohttpd) // the host's room server on the local network
  testImplementation(libs.junit)
  // org.json, NSD and the main looper are the platform's: Robolectric. Same versions as :app's tests.
  testImplementation(libs.robolectric)
  testImplementation(libs.androidx.test.core)
}
