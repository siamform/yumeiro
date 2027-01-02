// Restructure Phase 1 (rebuild ADR-0001, owner prompt 006): an Android-only core module (core-android-*).
// It may use Android APIs and depend on core-* / core-android-* modules only; no pure core-* module may depend on it.
// scripts/ci/module_rules.sh enforces both rules. AGP 9 compiles Kotlin itself (no Kotlin Android plugin).
plugins {
  alias(libs.plugins.android.library)
  // Restructure P2-21b: the theme (ui/theme, @Composable code) lives here now, so the module compiles Compose.
  alias(libs.plugins.kotlin.compose)
}

android {
  namespace = "dev.asfakul.yumeiro.designsystem"
  compileSdk { version = release(37) }
  defaultConfig {
    minSdk = 24 // the TV app's floor; the phone app is 28
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }
  buildFeatures { compose = true }
}

// Restructure P1-4: tokens are Compose values (Dp, FontWeight, spring specs). Versions come from the same BOM as the app;
// nothing new reaches the APK. (P2-21b added the Compose compiler plugin above for the theme's @Composable code.)
// P2-11c-3 CI fix (ERR-003): the BOM is `api`, because the three `api` libraries below have no version of their own.
// With `implementation`, a module that uses this one without the BOM (`:feature-widget`) can't resolve them
// ("Could not find androidx.compose.ui:ui-unit:."). The app declares the same BOM, so its versions don't change.
dependencies {
  api(platform(libs.androidx.compose.bom))
  api(libs.androidx.compose.ui.unit)
  api(libs.androidx.compose.ui.text)
  api(libs.androidx.compose.animation.core)
  // Restructure P2-21b (rebuild features/ui.md P2-21): the theme moved here from :app in the same packages
  // (dev.asfakul.yumeiro.ui.theme, ui.tv.LocalTvMode). Its public API is Compose types (MtPalette colours, Shapes,
  // TextStyle, Modifier, CompositionLocals, HazeState), so those libraries are `api`; all are the artifacts and BOM
  // versions :app already ships, so nothing new reaches the APK.
  api(libs.androidx.compose.ui)
  api(libs.androidx.compose.ui.graphics)
  api(libs.androidx.compose.material3)
  api(libs.haze)
  // Restructure P2-22b (features/ui.md P2-22): ui/motion (FluidMotion, PerfMode, MotionHooks) moved here too, same
  // package. It needs nothing new: Android framework APIs, coroutines, and the Compose libraries above (PerfOverlay's
  // Box / Text come with material3's foundation).
  // ThemeSettings / DreamBackdrop / FluidMotion expose StateFlows.
  api(libs.kotlinx.coroutines.core)
  // Ambient turns the poster drawable into a bitmap (toBitmap).
  implementation(libs.androidx.core.ktx)
  // rememberMtPalette collects ThemeSettings' flows with the lifecycle (collectAsStateWithLifecycle).
  implementation(libs.androidx.lifecycle.runtime.compose)
  // Ambient reads poster colours through the app's Coil loader (context.imageLoader); coil core, the same artifact.
  implementation(libs.coil.core)
  // Restructure P2-23a (features/ui.md P2-23): the 28 pure ui/components files moved here, same package.
  // AdaptiveLogo / Artwork load images with coil-compose (AsyncImage); Artwork / ChapterSwipe use material
  // icons (MusicNote, the auto-mirrored arrows). Both are the artifacts :app already ships, so nothing new reaches the APK.
  implementation(libs.coil.compose)
  implementation(libs.androidx.compose.material.icons.extended)
  // Restructure P2-23c-3 (ERR-007): SourceSelector closes on back with BackHandler (activity-compose). material3
  // ships it only at runtime, so a module compiling against it needs it named. :app already ships it; nothing new.
  implementation(libs.androidx.activity.compose)
  // Restructure P2-23c-3 (ERR-011): LanguagePicker lists languages and countries from WorldLanguages, which is in
  // :core-common (package l10n, like tr() in :core-android-l10n). A core-android module may depend on a core one
  // (ADR-0001); :app already has it, so nothing new reaches the APK.
  implementation(project(":core-common"))
  // LiquidGlass picks its tier from DeviceClass.lowEnd; ThemeSettings / DreamBackdrop / AccentTone label with tr().
  implementation(project(":core-android-performance"))
  implementation(project(":core-android-l10n"))
  // Restructure P2-23d-3: AppMessages (StateViews) logs every error message the user sees to DiagLog.
  // :core-android-diagnostics depends only on :core-android-security, so there is no cycle.
  implementation(project(":core-android-diagnostics"))
  testImplementation(libs.junit)
}
