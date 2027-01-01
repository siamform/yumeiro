// Restructure P2-13 (rebuild ADR-0001; features/cast.md level 2): Chromecast. CastSupport, CastSubtitleServer, SrtToVtt
// and CastPatternHolders moved from :app unchanged in the same package dev.asfakul.yumeiro.cast, so no caller changed an
// import. A feature depends on core modules only: never on :app or another feature (scripts/ci/module_rules.sh). The one
// app call it made (SubtitleArchive.decode) is the hook CastSupport.decodeText, set by MTApplication. The Cast options
// meta-data is in this module's manifest; the R8 rules stay in app/proguard-rules.pro (R8 runs once, for the whole app).
// AGP 9 compiles Kotlin itself.
plugins {
  alias(libs.plugins.android.library)
}

android {
  namespace = "dev.asfakul.yumeiro.cast"
  compileSdk { version = release(37) }
  defaultConfig {
    minSdk = 24 // the TV app's floor; the phone app is 28
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }
}

// Tests (CI: :feature-cast:testDebugUnitTest): Issue63CastTest, SrtToVttTest, CastSubtitlesTest (plain JUnit) and
// CastSubtitleServerTest (Robolectric, real loopback sockets), moved from :app; CastHooksTest. Same versions as :app's.
dependencies {
  // NetworkClient (the subtitle fetch); its api brings :core-network (readAtMost) and OkHttp.
  implementation(project(":core-android-network"))
  implementation(project(":core-common")) // PatternHolders (CastPatternHolders, warmed by :app's RegexWarmup)
  // CastSupport.ready is a StateFlow (public API).
  api(libs.kotlinx.coroutines.core)
  // The Cast framework (Play services). api: CastSupport's public API has its types (CastContext), and :app's compile
  // classpath stays what it was when :app declared it. Same artifact and version :app used.
  api(libs.cast.framework)
  implementation(libs.androidx.mediarouter) // the device picker (MediaRouteChooserDialog); same artifact and version
  testImplementation(libs.junit)
  testImplementation(libs.robolectric)
}
