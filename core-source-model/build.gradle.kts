// Restructure P2-26c (rebuild ADR-0001; sources contract in features/sources.md): the pure model of sources. It starts
// with the manga set (MangaModels: the list, details, chapter and page types and MangaWeb; MangaChapterOrder;
// MangaChapterNav; MangaPagePlan), moved unchanged from :app in the same package. The MangaProvider interface stays in
// :app (it names the Mihon FilterList and androidx PreferenceScreen; ERR-014). P2-26d: the novel set (NovelModels,
// NovelBackend) and MiniYaml, which read and build kotlinx-serialization-json elements. Core modules never depend on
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
  // P2-26d: api, because JsonObject / JsonElement are in the public API (NovelPlugin.meta, toJson, from; NovelParse;
  // MiniYaml.parse). Element types only: no @Serializable, so no serialization compiler plugin.
  api(libs.kotlinx.serialization.json)
  testImplementation(libs.junit)
}
