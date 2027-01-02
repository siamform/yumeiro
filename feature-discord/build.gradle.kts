// Restructure P2-18 (rebuild ADR-0001; features/discord.md level 2): Discord Rich Presence (r76 DRP), DiscordPresence,
// DiscordGateway, PresenceRules and TokenRules, moved from :app in the same package dev.asfakul.yumeiro.discord, so no
// caller changed an import. A feature depends on core modules only: never on :app or another feature
// (scripts/ci/module_rules.sh). Its app edges (the profile's secrets, the music player's state, incognito) are hooks
// on DiscordPresence, set by app/.../discord/DiscordAppHooks.kt. The settings screen (DiscordSettings.kt) and the
// screens that report what is on stay in :app. AGP 9 compiles Kotlin itself.
plugins {
  alias(libs.plugins.android.library)
}

android {
  namespace = "dev.asfakul.yumeiro.discord"
  compileSdk { version = release(37) }
  defaultConfig {
    minSdk = 24 // the TV app's floor; the phone app is 28
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }
}

// Tests (CI: :feature-discord:testDebugUnitTest): PresenceRulesTest and DiscordGatewayTest (moved from :app; the
// gateway one answers from a local WebSocket server) and DiscordHooksTest (P2-18). The backup rule for the Discord
// secrets (SecretsBackup) and the player-state mapping are app code, so their tests stay in :app.
dependencies {
  implementation(project(":core-common")) // PatternHolders (DiscordPatternHolders)
  implementation(project(":core-android-network")) // NetworkClient: the gateway's OkHttp client
  implementation(project(":core-circuit-breaker")) // Backoff, Breakers, CircuitBreaker.Kind.PRESENCE
  implementation(libs.okhttp) // the WebSocket
  implementation(libs.kotlinx.coroutines.core) // the serial scopes, the hook flows
  compileOnly(libs.androidx.annotation) // @VisibleForTesting
  testImplementation(libs.junit)
  // org.json and the test context are the platform's: Robolectric. Same versions as :app's tests.
  testImplementation(libs.robolectric)
  testImplementation(libs.androidx.test.core)
  testImplementation(libs.okhttp.mockwebserver)
}
