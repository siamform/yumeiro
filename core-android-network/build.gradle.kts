// Restructure P2-9c (rebuild ADR-0001 L23: core-android-network, the network code that touches Android). First
// residents: Connectivity (ConnectivityManager) and ModernTls (Conscrypt, Build, SharedPreferences), moved unchanged
// from :app in the same package dev.asfakul.yumeiro.network, so no caller changed an import. An Android-only core
// module (core-android-*): it may use Android APIs and depend on core-* / core-android-* modules only; no pure core-*
// module may depend on it. scripts/ci/module_rules.sh enforces both rules. AGP 9 compiles Kotlin itself.
plugins {
  alias(libs.plugins.android.library)
}

android {
  namespace = "dev.asfakul.yumeiro.androidnetwork"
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
  // SmartDns (Connectivity resets it on a new network) and DnsEnvironment (the online hook).
  implementation(project(":core-network"))
  // Connectivity.online is a StateFlow (public API).
  api(libs.kotlinx.coroutines.core)
  // ModernTls: Conscrypt, TLS 1.3 on Android 7-9 (r58 item 33). Same artifact and version :app used.
  implementation(libs.conscrypt.android)
  // @VisibleForTesting only (class retention): compile-only, so the app's runtime classpath is unchanged.
  compileOnly(libs.androidx.annotation)
  testImplementation(libs.junit)
}

// Same rule as :app (CI 50220627625): JVM unit tests must never load the Android build of Conscrypt.
configurations.configureEach {
  if (name.endsWith("UnitTestRuntimeClasspath")) exclude(group = "org.conscrypt", module = "conscrypt-android")
}
