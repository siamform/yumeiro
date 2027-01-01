// Restructure P2-8 (rebuild ADR-0001 L63): a pure Kotlin/JVM core module for files (SafeJsonFile). Core modules never depend on
// :app or on a feature; scripts/ci/module_rules.sh enforces it in CI. See README.md for the responsibility and API.
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
  alias(libs.plugins.kotlin.jvm)
}

java {
  sourceCompatibility = JavaVersion.VERSION_17
  targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
  compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

dependencies {
  testImplementation(libs.junit)
}
