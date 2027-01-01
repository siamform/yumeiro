// Restructure P2-14 (rebuild ADR-0001; features/adchain.md level 2): the link-shortener walk (ADCHAIN-3). AdChainHttp,
// AdChainPages, AdChainDestinations and AdchainPatternHolders moved from :app in the same package
// dev.asfakul.yumeiro.adchain, so no caller changed an import. A feature depends on core modules only: never on :app or
// another feature (scripts/ci/module_rules.sh). The two app calls it made (AdFilter.isAd, LinkHosts.classify) are the
// hooks AdChainDestinations.isAd / isFileLink, set by MTApplication. The -keepnames rules stay in app/ (R8 runs once).
// AGP 9 compiles Kotlin itself.
plugins {
  alias(libs.plugins.android.library)
}

android {
  namespace = "dev.asfakul.yumeiro.adchain"
  compileSdk { version = release(37) }
  defaultConfig {
    minSdk = 24 // the TV app's floor; the phone app is 28
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }
}

// Tests (CI: :feature-adchain:testDebugUnitTest): AdChainHooksTest. The walk against MockWebServer (AdChain28Test) stays
// in :app, where the real ad list and file hosts are.
dependencies {
  implementation(project(":core-common")) // PatternHolders (AdchainPatternHolders, warmed by :app's RegexWarmup)
  // api: AdChainHttp takes an OkHttpClient and its outcomes carry OkHttp Cookies. Same artifact and version :app uses.
  api(libs.okhttp)
  // AdChainHttp.walk is suspend (delay, withTimeoutOrNull).
  api(libs.kotlinx.coroutines.core)
  // AdChainPages parses pages. The version :app resolves (its security floor constraint, GHSA-65r4-943x-97jj).
  implementation(libs.jsoup)
  testImplementation(libs.junit)
}
