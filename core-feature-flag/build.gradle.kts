// Restructure Phase 1 (rebuild ADR-0001, owner prompt 006): a pure Kotlin/JVM core module (KMP-shareable later).
// Core modules never depend on :app, a feature or a core-android-* module; scripts/ci/module_rules.sh enforces it.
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
