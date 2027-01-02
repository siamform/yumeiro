# :core-android-design-system

Responsibility: Design tokens on Material 3 with the liquid-glass layer (rebuild ADR-0005). Tokens are extracted from the existing `ui/theme`; the module owns them.

API (restructure P1-4, values moved unchanged from `app/ui/theme`):
- `YumeTokens` — spacing (`s2`..`s32`, `gutter`, `sectionGap`), `touch`, radii (`Radius.XS` 6 / `SM` 10 / `MD` 16 /
  `LG` 22 / `XL` 28 dp), Material shape sizes (`MaterialShape` 10/12/18/24/28 dp), `elevationDock` 8, `elevationDialog`
  14, `moonStroke` 3 dp. The app's `ui.theme.Yume` delegates to it with the same names, so no call site changed.
- `CornerScale` — the rule that shrinks corners for the compact UI scale: `corner(dp) = max(FLOOR 8, round(dp × FACTOR
  0.78))`. The app's `UiScale.corner` delegates to it.
- `Motion` — the three springs the app uses: `settle` (damping 0.82, StiffnessMediumLow), `quick` (1, StiffnessMedium),
  `settleOffset` (0.86, StiffnessMediumLow).
- `TypeScale` / `TypeToken` — the 18 text styles as plain data (face HEADING or BODY, size, line height, weight,
  tracking). The app turns them into `TextStyle` with `TypeToken.style()` in `Type.kt`, because the font files are app
  resources (`R.font`).

Resources (restructure P2-11c-2, moved unchanged from `app/src/main/res`, same names and translations):
- `drawable/ic_app_logo` — the app logo (rounded tile): app screens (setup guide, watch, settings, TV rail) and the
  widget's fallback poster.
- `widget_name` ("Continue watching"), `widget_open` ("Open"), `widget_resume` ("Resume") in `values` and every
  language that had them — shared words the app's screens and the home-screen widget both show. The names are kept
  (translators' keys); code names them `dev.asfakul.yumeiro.designsystem.R` (non-transitive R classes). The app's
  localisation checks read this folder too (`ResRoots`, `tools/l10n/resroots.py`).

The theme (restructure P2-21b, rebuild features/ui.md P2-21), moved from `app/ui/theme` with `git mv` in the same
packages, so no caller changed an import and the baseline profile keeps its class names:
- `dev.asfakul.yumeiro.ui.theme`: `MtPalette` / palettes (`Color.kt`, `Yumekage`, `AccentTone`, `ThemeSettings`,
  `PosterTheme`, `Ambient`), `MTPlayerTheme` / `rememberMtPalette` (`Theme.kt`), `Typography` and the fonts (`Type.kt`,
  `res/font`: Manrope, Unbounded), `UiScale` / `yuRound`, `LiquidGlass` / `GlassStyle` / `ModalGlass`, `DreamBackdrop`
  (`BackdropSettings`), `PressIndication`, `DesignSystem`, `Tokens`, and `ThemeHooks`.
- `dev.asfakul.yumeiro.ui.tv.LocalTvMode` (the theme's focus lift reads it; `TvMode`'s detection stays in the app).
- `ThemeHooks` is what the theme needs from the app, set first in `MTApplication.onCreate` (P2-21a):
  `onPaletteInit` (the provider-logo settings), `isTvEdition` (`Edition.isTv`), `nonFatal` (`CrashLog.nonFatal`).
- The theme's words (54 keys) are in `res/values*/strings.xml` with all their translations; seven of them the app also
  shows (`system`, `your_photo` and five picture-import messages, used by `ProfilePhotos` / Settings through
  `dev.asfakul.yumeiro.designsystem.R`). `backdrop_scene_yumeiro` is the backdrop's "Yumeiro" label (same text as the
  app's `app_name`, which stays with the app's manifest).
- `LaunchLook` stays in the app (window and start-up code: launch styles, splash gate, profile logo).

Motion (restructure P2-22b, rebuild features/ui.md P2-22), moved from `app/ui/motion` with `git mv` in the same package
`dev.asfakul.yumeiro.ui.motion`:
- `FluidMotion`: the screen's refresh rates, the window's display mode (`decide`), the player's interpolation rate
  (`videoTarget`, from `FluidMotion.Smoothing`, which each `PictureLook.Interp` names) and the jank counter.
- `PerfMode` / `PerfOverlay`: the debug-build FPS, slow-frame and memory readout.
- `MotionHooks` is what motion needs from the app, set in `MTApplication.onCreate` next to `ThemeHooks` (P2-22a):
  `isHot` (the heat level is not COOL) and `isDebugBuild` (`BuildConfig.DEBUG`).

Components (restructure P2-23a, rebuild features/ui.md P2-23), the 28 pure files of `app/ui/components` moved with
`git mv` in the same package `dev.asfakul.yumeiro.ui.components` (they use only the theme, motion, each other and the
two core modules): `A11yLabel`, `AdaptiveLogo`, `AfterFirstFrame`, `Artwork`, `AtLeastColumns`, `ChapterSwipe`,
`Entrance`, `FloatingPlayerArea`, `GlassButtons`, `HideOnScroll`, `Kana`, `LifecycleState`, `LogoUrls`,
`ModeSwitcher`, `Motion`, `PageChrome`, `PageSwap`, `Pills`, `ShaderPrewarm`, `SpaceSeal`, `StagedList`, `TabItems`,
`TabSearch`, `TabSwipe`, `YuIcon`, `YuMark`, `YuTabs`, `YumixLogo`. Four members the app uses became public
(`drawVinylRings`, `Kana.containsWord`, `HideOnScrollState.consume` and its `heightPx` setter, the `ShaderPrewarm.stepsDrawn`
setter). The components that need app resources, settings or features stay in the app for now.
- P2-23b-1: `BrandMarks`, `ToolLook` and `ErrorHelp` followed with their resources: the 17 brand marks
  (`res/drawable/ic_brand_*`, `res/drawable-nodpi/brand_*`; the app's Discord / GitHub / Reddit / Telegram links name
  `dev.asfakul.yumeiro.designsystem.R.drawable`) and ErrorHelp's 46 tips in every language (`res/values*/strings.xml`).
- P2-23b-2: `OfflineNotice`, `YuEditorial` and `YuLoader` with their 8 words (`youre_offline`,
  `needs_the_internet_these_still_work`, `device_videos`, and `device_music`, `downloads`, `library`, `new_2`, `loading`,
  which the app's screens also show through `dev.asfakul.yumeiro.designsystem.R.string`).
- P2-23c-1 / P2-23c-2: `YuSheet` (the one bottom sheet, with `YuMenu`), `YumeKit` and `TsukiDialog` (it renders inside
  the sheet). `SheetHooks` is what the sheet needs from the app, set in `MTApplication.onCreate` after `MotionHooks`:
  `onOpened` / `onClosed` (r48: extension message cards wait while a sheet is open). Their 7 words in every language
  (`close`, `see_all`, `done`, `cant_be_undone`, `good_to_know`, `heads_up`, `important`); the app's screens show the
  first three through `dev.asfakul.yumeiro.designsystem.R.string`.
- P2-23c-3: `YuSearch`, `SourceSelector` and `LanguagePicker` (they open the sheet) with their 13 words (`cancel`,
  `search`, `reset`, `selected`, `filters`, `clear_search`, `close_search`, `refine` and the five `lp_*`); the app's
  screens show the first seven through `dev.asfakul.yumeiro.designsystem.R.string`.
- P2-23d-1: `SpaceKit` (no app code) and `MarkProgressSheet` with its 6 `mark_*` words.
- P2-23d-2: `ReaderRotation` (the TV edition through `ThemeHooks.isTvEdition`) with its 4 `rd_rot*` words, and
  `ScrollMemory` (its debug logcat trace through `MotionHooks.isDebugBuild`; `keptCount` / `hold` are public for the
  app's ScrollKeptLeakTest).
- P2-23d-3: `StateViews` (AppMessages, skeletons, empty / error states, sub-page header, YumeiroMark, offline pill)
  with its 2 words; it logs error messages to `DiagLog` (`:core-android-diagnostics`, new dependency). YumeiroMark
  reads the module's `backdrop_scene_yumeiro` ("Yumeiro" in every language, like `:app`'s `app_name`).

Hard-coded value baseline outside `ui/theme` at P1-4 (historic; `ui/theme` is in this module since P2-21b) (for the ADR-0005 lint rule, measured on this commit):
`Color(0x` 155 hits in 44 files; raw `N.dp` 7,290 in 269 files; raw `N.sp` 2,118 in 225 files; `tween(` / `spring(`
200 in 49 files (`ui/motion` excluded). Counts are matches (`rg -o`), not lines, in `app/src/main/java`. The lint rule that blocks new hard-coded values (ADR-0005 decision 3) is not added yet.

Tests: `./gradlew :core-android-design-system:testDebugUnitTest` (token values) and the app's `DesignTokenParityTest`
(old literal values = new token values); `GroupQTest` and `GroupR33SizesTest` also cover the corner rule and type sizes.

Rules: Android library with the Compose compiler (P2-21b); may use Android APIs; must not import app UI; depends on core modules only; no dependency on `:app` or any feature (scripts/ci/module_rules.sh).
Plan: `siamform/yumeiro-rebuild` → `phases/phase-1-foundation/plan.md`.
