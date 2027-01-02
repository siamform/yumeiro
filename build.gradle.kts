// ENG-1 / E-R8: R8 from the version catalog instead of the copy AGP bundles (bug b/582226640). See r8 in
// gradle/libs.versions.toml. Gradle picks the newer R8 for AGP, for debug (D8) and release (R8).
buildscript {
  repositories { google() }
  dependencies { classpath(libs.r8) }
}

// Top-level build file. Plugins are declared here (apply false) and applied per module.
//
// AGP 9+ ships built-in Kotlin support, so the Kotlin Android plugin is NOT applied to modules.
// It is declared here only to pin the Kotlin Gradle Plugin (KGP) version on the build classpath,
// keeping it in sync with the Compose compiler plugin.
plugins {
  alias(libs.plugins.android.application) apply false
  alias(libs.plugins.android.library) apply false
  alias(libs.plugins.android.test) apply false
  alias(libs.plugins.kotlin.android) apply false
  alias(libs.plugins.kotlin.jvm) apply false
  alias(libs.plugins.kotlin.compose) apply false
  alias(libs.plugins.kotlin.serialization) apply false
  alias(libs.plugins.kover) apply false
}

// ENG-1 guards (configuration time, every build, CI included):
// 1. the R8 that is loaded is the pinned one (a newer AGP can bring a newer R8 and silently win);
// 2. an AGP change makes the owner of the bump re-check the pin (drop it once AGP bundles R8 >= 9.5.31).
run {
  val pinned = libs.versions.r8.get()
  val loaded = com.android.tools.r8.Version.getVersionString()
  check(loaded.startsWith(pinned)) { "ENG-1: R8 on the build classpath is '$loaded', not the pinned $pinned (gradle/libs.versions.toml)." }
  val agp = libs.versions.agp.get()
  val reviewed = libs.versions.r8ReviewedAgp.get()
  check(agp == reviewed) {
    "ENG-1: AGP is $agp but the R8 pin was reviewed for AGP $reviewed. Check the R8 that AGP $agp bundles " +
      "(r8.googlesource.com refs/tags/agp-$agp): if it is >= 9.5.31 remove the pin, else keep it; then set r8ReviewedAgp."
  }
}
