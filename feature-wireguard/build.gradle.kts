// Restructure P2-9e (rebuild ADR-0001; features/network.md "P2-9c" decision): bring-your-own WireGuard, its own
// feature module, so the tunnel library (wireguard-go natives, APK size: ADR-0011) sits behind one module edge.
// YuWireGuard and WgConfig moved from :app unchanged, same package dev.asfakul.yumeiro.network, so no caller changed an
// import. A feature depends on core modules only: never on :app or another feature (scripts/ci/module_rules.sh).
// The WireGuard keep rules stay in app/proguard-rules.pro (R8 runs once, for the whole app). AGP 9 compiles Kotlin itself.
plugins {
  alias(libs.plugins.android.library)
}

android {
  namespace = "dev.asfakul.yumeiro.wireguard"
  compileSdk { version = release(37) }
  defaultConfig {
    minSdk = 24 // the TV app's floor; the phone app is 28
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }
}

// Tests (CI: :feature-wireguard:testDebugUnitTest): R58WireGuardConfigTest (Robolectric; moved from :app). The device
// test R58WireGuardDeviceTest stays in :app's androidTest. Test libraries are the app's, same versions.
dependencies {
  implementation(project(":core-android-security")) // SecretBox: the config is sealed at rest
  // YuWireGuard.status is a StateFlow (public API).
  api(libs.kotlinx.coroutines.core)
  // The tunnel library (Apache-2.0, userspace wireguard-go). api: WgConfig's public API has its Config type.
  // Same artifact and version :app used; its manifest (GoBackend's VpnService) merges as before.
  api(libs.wireguard.tunnel)
  testImplementation(libs.junit)
  testImplementation(libs.robolectric)
}
