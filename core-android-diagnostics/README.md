# :core-android-diagnostics

Responsibility: the diagnostics code that needs Android (rebuild ADR-0001 L23). Restructure P2-10b, moved unchanged
from `:app` in the same package `dev.asfakul.yumeiro.diagnostics`, so no caller changed an import and the baseline
profile entries keep their names.

- `WindowRoots` (r62): the process's window roots (activity, dialogs, pop-ups, extension windows) and the WebViews in
  them. `all()` (`WindowInspector` on Android 10+, the platform's window list before), `activityRoot(roots)`,
  `concealed(root)`, `forEachWebView(view, block)`. Used by `WebViewQuiet` in `:app`.
- `ExitReasons` (r62, r76): which of Android's exit records become a crash report, and the "previous process ended"
  line the diagnostics log gets on every start. `kind(reason, importance, status, handlerWrote)`, `userFacing`,
  `name`, `statusText`, `importanceText`, `Exit`, `of(ApplicationExitInfo)` (API 30), `previousLine`, `reportHead`,
  `handlerWrote(reportTimes, at)`. Used by `CrashLog` in `:app`. The report kinds and texts are unchanged, so existing
  reports and the Settings › Crash reports screen read the same.

Dependencies: `androidx.annotation` compile-only (`@RequiresApi`, class retention), so the app's runtime classpath is
unchanged.

Tests: `./gradlew :core-android-diagnostics:testDebugUnitTest` (CI "Unit tests (restructure core modules)"):
`R62ExitReasonsTest` (10, plain JUnit; the Android constants are compile-time ints, so no Android class loads). Its two
`DiagLog` / `DiagLife` tests stay in `:app` as `r62/R62DiagnosticsLogTest`. `WindowRoots` has no test anywhere (it needs real
windows); it moved byte-for-byte, so its behaviour cannot have changed. A test is a gap to fill when views can be
faked (noted in features/diagnostics.md).

Still in `:app/diagnostics`, next slices of P2-10: `DiagLog` (hooks for `FeatureContainment.noteError` and
`CrashLog.scrub`), then the `DiagLog` ↔ `CrashLog` ↔ `FeatureContainment` cycle (features/diagnostics.md contract:
same crash file format, folder and prefs; a package-prefix registry; a test for the `META-INF/services` file).
