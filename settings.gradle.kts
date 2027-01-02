pluginManagement {
  // Item 59: the jsoup doctype bytecode fix (an included build so it shares AGP's classloader).
  includeBuild("build-logic")
  repositories {
    google {
      content {
        includeGroupByRegex("com\\.android.*")
        includeGroupByRegex("com\\.google.*")
        includeGroupByRegex("androidx.*")
      }
    }
    // r58: Google's Maven Central mirror first; Central itself answered 429 to GitHub runners (CI 50137737967,
    // device run 50211307953) and Gradle then disables it for the whole build. Same artifacts, same checksums.
    maven("https://maven-central.storage-download.googleapis.com/maven2/") { name = "MavenCentralMirror" }
    mavenCentral()
    gradlePluginPortal()
  }
}

plugins { id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0" }

dependencyResolutionManagement {
  repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
  repositories {
    google()
    // r58: Google's Maven Central mirror first; Central itself answered 429 to GitHub runners (CI 50137737967,
    // device run 50211307953) and Gradle then disables it for the whole build. Same artifacts, same checksums.
    maven("https://maven-central.storage-download.googleapis.com/maven2/") { name = "MavenCentralMirror" }
    mavenCentral()
    // CloudStream extension API (and its NiceHttp / NewPipeExtractor deps) is published on JitPack.
    maven("https://jitpack.io") {
      content {
        includeGroup("com.github.recloudstream.cloudstream")
        includeGroup("com.github.Blatzar")
        includeGroup("com.github.mihonapp") // injekt (Aniyomi / Mihon extensions)
        includeGroup("com.github.teamnewpipe")
        includeGroupByRegex("com\\.github\\.TeamNewPipe.*")
      }
    }
  }
}

rootProject.name = "Yumeiro"

include(":app")
// G12 X2: cold-start Macrobenchmark + baseline profile generator for the R8 preview build.
include(":benchmark")
include(":core-common")
include(":core-error")
include(":core-circuit-breaker")
include(":core-diagnostics")
include(":core-network")
// Restructure P2-8: pure file storage (SafeJsonFile: personal-data JSON files, read with recovery, written atomically).
include(":core-storage")
// Restructure P2-24b: the pure stream model (DrmScheme first; the rest with the stream slice; same package as before).
include(":core-streams-model")
// Restructure P2-26c: the pure sources model (the manga set first; same package as before).
include(":core-source-model")
// Restructure Phase 1 (owner prompt 006): new, empty foundation modules.
include(":core-feature-flag")
include(":core-android-performance")
include(":core-android-security")
include(":core-android-design-system")
// Restructure P2-5: the app's language and its text outside screens (Tr, AppLanguage).
include(":core-android-l10n")
// Restructure P2-7: on-device storage (DataCache: the namespaced cache of loaded pages, same disk layout).
include(":core-android-storage")
// Restructure P2-9c: network code that needs Android (Connectivity, ModernTls; same package as before).
include(":core-android-network")
// Restructure P2-10b: diagnostics code that needs Android (WindowRoots, ExitReasons; same package as before).
include(":core-android-diagnostics")
// Restructure P2-20: image loading (ImageHttp, ImageThreads, ImageDecoders, VideoThumbnailFetcher, YtThumbs; same
// package dev.asfakul.yumeiro.ui.image as before).
include(":core-android-image")
// Restructure P2-24c: the online models (OnlineItem … LinkEvent, TitleDedupe, ReleaseTags; same package as before).
include(":core-android-online-model")
// Restructure P2-25c: the stream models (StreamRequest, StreamFormat, Sniff, Resolution …; same package as before).
include(":core-android-streams-model")
// Restructure P2-27c: the player engine logic (ErrorFacts, RecoveryRouter, the compressor, DubMixer …; same packages as before).
include(":core-android-player-engine")
// Restructure P2-13: Chromecast (CastSupport, the Cast subtitle server, SrtToVtt; same package as before).
include(":feature-cast")
// Restructure P2-14: the link-shortener walk (AdChainHttp, AdChainPages, AdChainDestinations; same package as before).
include(":feature-adchain")
// Restructure P2-18: Discord Rich Presence (DiscordPresence, DiscordGateway; same package as before; the settings
// screen stays in :app).
include(":feature-discord")
// Restructure P2-19: Last.fm scrobbling (LastFm, Scrobbler, ScrobbleRules; same package as before; the settings card
// stays in :app).
include(":feature-scrobble")
// Restructure P2-17: live scores and fixtures (SportsScores, SportsPicks; same package as before; the screens stay in
// :app).
include(":feature-sports")
// Restructure P2-12: the profile statistics (ActivityLog, StatsMath; same package as before).
include(":feature-stats")
// Restructure P2-15: the phone-to-TV sync protocol (TvSync; same package as before; TvSyncLink stays in :app).
include(":feature-tvsync")
// Restructure P2-16: Watch Together (WatchTogether; same package as before; the screens stay in :app).
include(":feature-watch-together")
// Restructure P2-11c-3: the first feature module (ADR-0001): the home-screen Continue Watching widget.
include(":feature-widget")
include(":feature-wireguard")
