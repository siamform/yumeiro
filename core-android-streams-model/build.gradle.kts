// Restructure P2-25c (rebuild features/stream.md, stream contract step 1): the stream models, moved from :app in the
// same package dev.asfakul.yumeiro.stream, so no caller changed an import and the baseline profile keeps its names:
// StreamModels.kt (StreamFormat, UserAgentPreset, StreamSubtitle, StreamAudio, StreamRequest, detectFormat,
// parseHeaderLines, looksLikeM3uPlaylist, guessTitle, magnetName), SniffModels.kt (MediaKind, Sniff) and Resolution.kt (Resolution), with their 14 labels.
// DrmScheme and ByteSource stay in the pure :core-streams-model, which this module exposes as api.
// An Android-only core module (core-android-*): it may use Android APIs and depend on core-* / core-android-* modules
// only; no pure core-* module may depend on it. scripts/ci/module_rules.sh enforces both rules. AGP 9 compiles Kotlin.
plugins {
  alias(libs.plugins.android.library)
}

android {
  namespace = "dev.asfakul.yumeiro.stream.model"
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
  // StreamRequest.drmScheme is a DrmScheme (public API), in the pure stream model since P2-24b.
  api(project(":core-streams-model"))
  // The format, user-agent and media-kind labels and guessTitle's fallback go through tr().
  implementation(project(":core-android-l10n"))
  // StreamFormat's mime types are media3 MimeTypes constants; :app already resolves media3-common (1.11.1) through
  // media3-exoplayer, so the app's runtime graph is exactly as before the move. StreamRequest uses android.net.Uri
  // and the platform's org.json.
  implementation(libs.media3.common)
}
