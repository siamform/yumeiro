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

Stays in the app for Phase 1 (not tokens, or tied to app resources / user settings):
- Colours: `MtPalette` / palettes (616 references in 142 files; they also drive the DreamScene backdrop).
- Fonts (`R.font`), the `UiScale` user setting, `LiquidGlass` / `GlassStyle` / `ModalGlass`, `DreamBackdrop`,
  `yuRound(n)` (889 references in 187 files).

Hard-coded value baseline outside `ui/theme` at P1-4 (for the ADR-0005 lint rule, measured on this commit):
`Color(0x` 155 hits in 44 files; raw `N.dp` 7,290 in 269 files; raw `N.sp` 2,118 in 225 files; `tween(` / `spring(`
200 in 49 files (`ui/motion` excluded). Counts are matches (`rg -o`), not lines, in `app/src/main/java`. The lint rule that blocks new hard-coded values (ADR-0005 decision 3) is not added yet.

Tests: `./gradlew :core-android-design-system:testDebugUnitTest` (token values) and the app's `DesignTokenParityTest`
(old literal values = new token values); `GroupQTest` and `GroupR33SizesTest` also cover the corner rule and type sizes.

Rules: Android library; may use Android APIs; must not import app UI; depends on core modules only; no dependency on `:app` or any feature (scripts/ci/module_rules.sh).
Plan: `siamform/yumeiro-rebuild` → `phases/phase-1-foundation/plan.md`.
