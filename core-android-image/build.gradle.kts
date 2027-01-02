// Restructure P2-20 (rebuild features/ui.md, ui Decision slice 1): image loading, moved from :app in the same package
// dev.asfakul.yumeiro.ui.image, so no caller changed an import and the baseline profile keeps its names:
// ImageDecoders (the SVG decoder), ImageHttp (the picture HTTP client), ImageThreads (the decode pool),
// VideoThumbnailFetcher (+ VideoThumb), YtThumbs (full-resolution YouTube thumbnails).
// An Android-only core module (core-android-*): it may use Android APIs and depend on core-* / core-android-* modules
// only; no pure core-* module may depend on it. scripts/ci/module_rules.sh enforces both rules. AGP 9 compiles Kotlin.
plugins {
  alias(libs.plugins.android.library)
}

android {
  namespace = "dev.asfakul.yumeiro.image"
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
  // ImageHttp builds on the shared NetworkClient (same DNS, pool and request cap).
  implementation(project(":core-android-network"))
  // Coil types are public API (Decoder.Factory, Fetcher, Keyer, Interceptor). Same artifact and version :app uses.
  api(libs.coil.core)
  // ImageDecoders hands out SvgDecoder.Factory (NB14-OB1: SVG channel logos). It left :app's implementation list.
  implementation(libs.coil.svg)
  // ImageHttp.namedAgent / client are OkHttp types; ImageThreads.decoder is a CoroutineDispatcher.
  api(libs.okhttp)
  api(libs.kotlinx.coroutines.core)
  testImplementation(libs.junit)
  // ImageHttpTest runs the named agent against a loopback server. Same version as :app's tests.
  testImplementation(libs.okhttp.mockwebserver)
}

// Same rule as :app (CI 50220627625): JVM unit tests must never load the Android build of Conscrypt (it comes with
// :core-android-network).
configurations.configureEach {
  if (name.endsWith("UnitTestRuntimeClasspath")) exclude(group = "org.conscrypt", module = "conscrypt-android")
}
