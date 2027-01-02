// Restructure P2-24c (rebuild features/online.md, online contract step 1): the online models, moved from :app in the
// same package dev.asfakul.yumeiro.online, so no caller changed an import and the baseline profile keeps its names:
// OnlineModels.kt (OnlineKind … LinkEvent), TitleDedupe (a title's identity across extensions) and ReleaseTags (the
// poster tags), with ReleaseTags' 2 labels. P2-24d: ExtensionModels.kt (the extension data model and repository
// parsing), ExtensionProfileFlags and ShortDramaWords (from sources.drama.YumeiroDrama). P2-24e: the pure rule objects
// RepoOrderRules (from ExtensionSettingsStores.kt) and RangeResume (package online.download, from DownloadWorker.kt).
// P2-24f: TsRuns (package online.download, the MPEG-TS program runs of a joined HLS download).
// An Android-only core module (core-android-*): it may use Android APIs and depend on core-* / core-android-* modules
// only; no pure core-* module may depend on it. scripts/ci/module_rules.sh enforces both rules. AGP 9 compiles Kotlin.
plugins {
  alias(libs.plugins.android.library)
}

android {
  namespace = "dev.asfakul.yumeiro.online.model"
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
  // ExtensionModels and ExtensionProfileFlags use the platform's org.json (an Android module, so the same org.json runs).
  // OnlineDrm.scheme is a DrmScheme (public API), in the pure stream model since P2-24b.
  api(project(":core-streams-model"))
  // ReleaseTags' labels go through tr().
  implementation(project(":core-android-l10n"))
  // OnlineLink.raw is the extension's own CloudStream ExtractorLink. Compile only, without its dependencies: :app keeps
  // implementation(libs.cloudstream.library) with its resolution rules (the NewPipeExtractor substitution, the forced
  // org.json, the Jackson lines per edition), so the app's runtime graph is exactly as before the move.
  compileOnly(libs.cloudstream.library) { isTransitive = false }
  // P2-24f: TsRuns stops a long convert with kotlinx.coroutines.CancellationException (the version :app resolves).
  implementation(libs.kotlinx.coroutines.core)
}
