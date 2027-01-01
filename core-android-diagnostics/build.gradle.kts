// Restructure P2-10b (rebuild ADR-0001 L23: core-android-diagnostics, the diagnostics code that touches Android).
// Residents, moved from :app in the same package dev.asfakul.yumeiro.diagnostics, so no caller changed an import:
// WindowRoots (the process's window roots and their WebViews) and ExitReasons (which Android exit records become a
// crash report), P2-10b; DiagLog (the diagnostics log; feature health through DiagLog.setErrorSink), P2-10c;
// DiagNetwork (the OkHttp interceptor that logs network problems) and OffMain (the runBlocking bridge), P2-10e.
// An Android-only core module (core-android-*): it may use Android APIs and depend on core-* / core-android-* modules
// only; no pure core-* module may depend on it. scripts/ci/module_rules.sh enforces both rules. AGP 9 compiles Kotlin.
plugins {
  alias(libs.plugins.android.library)
}

android {
  namespace = "dev.asfakul.yumeiro.androiddiagnostics"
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
  // DiagLog scrubs every line with the crash-report rules (Redaction, restructure P1-7), as CrashLog.scrub did.
  implementation(project(":core-android-security"))
  // DiagNetwork is an okhttp3.Interceptor (public supertype), so OkHttp is api. Same artifact and version :app uses.
  api(libs.okhttp)
  // OffMain.block takes a suspend CoroutineScope block (public API) and calls runBlocking.
  api(libs.kotlinx.coroutines.core)
  // ExitReasons.of is @RequiresApi(30) (class retention): compile-only, so the app's runtime classpath is unchanged.
  compileOnly(libs.androidx.annotation)
  testImplementation(libs.junit)
  // WindowRootsTest builds real views and WebViews (Robolectric). Same versions as :app's tests.
  testImplementation(libs.robolectric)
  testImplementation(libs.androidx.test.core)
}
