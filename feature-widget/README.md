# :feature-widget

Responsibility: the home-screen "Continue watching" widget. It shows the most recent title from the watch history, with
its poster, episode, progress bar and a Resume button. It hides its contents while privacy mode is on or a locked profile
is active, and a tap opens the title in the app. Moved from `app/.../widget` in restructure P2-11c-3. The code, names
and behaviour are unchanged.

API (package `dev.asfakul.yumeiro.widget`):
- `ContinueWidget`: the `AppWidgetProvider`. It is declared in this module's manifest (full class name), and
  `app/proguard-rules.pro` keeps its constructor.
  - `attach(context, bus)` subscribes once to `ContinueStateChanged` on the app's `EventBus` and refreshes at start.
    `MTApplication` calls it after `Privacy.load`.
  - `refresh(context, force)` and `on(event)`.
  - `itemFrom(intent)` reads a tap back as an `OpenTitle`; `MainActivity` uses it.
  - `ACTION_OPEN_TITLE` and `EXTRA_*`: the tap intent contract. These are stable names.
- `WidgetHost` (fun interface): gives the screen a tap opens. The app binds `ShellWidgetHost` (MainActivity) in
  `AppGraph`.
- Internal: `WidgetDeps` resolves the contracts from Koin at render time, `WidgetPoster` loads posters through the app's
  one Coil `ImageLoader`, and `WidgetRules` / `RenderThrottle` hold the render and throttle rules.

Contracts it reads (it never imports `:app`):
- `ContinueSource` and `ContinueEntry` come from `:core-common` (the app binds `OnlineContinueSource`).
- `PrivacyState` and `ProfileLockState` come from `:core-android-security`.
- `EventBus` and `ContinueStateChanged` come from `:core-common`. The publishers are OnlineHistory, Privacy, Profiles
  and OnlineSettings.

Resources:
- The layout, the widget info and the drawables `widget_bg`, `widget_pill` and `widget_poster_bg` are here.
- The widget-only strings (`widget_description`, `widget_overline`, `widget_empty_title`, `widget_empty_body`,
  `widget_hidden`) are here in every language.
- The shared words (`widget_name`, `widget_open`, `widget_resume`) and `ic_app_logo` are in
  `:core-android-design-system`.
- The app's localisation checks read this folder (`ResRoots`, `tools/l10n/resroots.py`). The string-writing tools still
  write only `app/src/main/res`, so edit this module's strings here.

Tests (`./gradlew :feature-widget:testDebugUnitTest`, run in CI's core step):
- `WidgetRulesTest` (JUnit) covers the rules and the throttle.
- `ContinueWidgetIntentTest` (Robolectric) covers the tap intent round trip and the poster request (BUG-004).
- The app's `ContinueWidgetUpdatesTest` covers the wiring: the graph bindings, one subscription, events, the main screen
  a tap opens, and no direct calls.
- `WidgetUpdatesDeviceTest` is the app's device test.

Rules: Android library. It depends on core modules only, with no dependency on `:app` or any other feature
(scripts/ci/module_rules.sh).
Plan: `siamform/yumeiro-rebuild` → `phases/phase-2-migration/plan.md` (P2-11).
