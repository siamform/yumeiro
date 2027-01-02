// Restructure P2-27c (rebuild features/player.md, player contract step 1): the player's engine logic with no UI, moved
// from :app in the same packages dev.asfakul.yumeiro.player and dev.asfakul.yumeiro.player.mpv, so no caller changed an
// import and the baseline profile keeps its class names: StreamRecovery.kt (ErrorFacts, RecoveryAction,
// PlaybackRecovery, StreamLoadErrorPolicy), RecoveryRouter.kt, DynamicRangeCompressor.kt, DubMixer.kt,
// AudioCodecInfo.kt and mpv/MpvErrors.kt (split out of MpvSupport.kt in P2-27a), with their 50 labels.
// An Android-only core module (core-android-*): it may use Android APIs and depend on core-* / core-android-* modules
// only; no pure core-* module may depend on it. scripts/ci/module_rules.sh enforces both rules. AGP 9 compiles Kotlin.
plugins {
  alias(libs.plugins.android.library)
}

android {
  namespace = "dev.asfakul.yumeiro.player.engine"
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
  // RecoveryRouter.formatGuessed takes StreamRequest (public API); StreamRecovery reads RetryAfter from the pure
  // :core-streams-model, which this module exposes as api.
  api(project(":core-android-streams-model"))
  // The recovery messages, the compressor's preset names and the codec labels go through tr().
  implementation(project(":core-android-l10n"))
  // Public API: StreamLoadErrorPolicy is a DefaultLoadErrorHandlingPolicy, the compressor and the dub mixer are
  // AudioProcessors, musicRenderers returns a RenderersFactory, ErrorFacts reads PlaybackException and HttpDataSource.
  // media3-exoplayer exposes media3-common and media3-datasource as api. :app already has the same 1.11.1, so the
  // app's runtime graph is exactly as before the move. DubMixer uses android.os.SystemClock; the compressor keeps its
  // presets in SharedPreferences with the platform's org.json.
  api(libs.media3.exoplayer)
  // Public API: the compressor's preset, custom and saved values are StateFlows (the version :app already uses).
  api(libs.kotlinx.coroutines.core)
}
