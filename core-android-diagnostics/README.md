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
- `DiagLog` (r48 item 30, P2-10c): the categorized diagnostics log (Settings › Crash reports › Diagnostics log). Same
  file `files/diag/events.jsonl`, same line format, same 400-event ring, same scrubbing (`Redaction.scrub` from
  `:core-android-security`, which `CrashLog.scrub` also calls, so the text is identical). `install`, `log`, `error`,
  `events`, `tail`, `clear`, `format`, `report`, `counts`, `filter`, `shortUrl`, `flushNow`, `Cat`, `Event`, `Window`,
  `ReportMeta`. Feature health: `error` hands each error to the sink `:app` sets first thing in `MTApplication.onCreate`
  (`setErrorSink`, a lambda calling `FeatureContainment.noteError(where, error, at)`, so `FeatureContainment` still starts
  on its first error). Errors logged before that wait in `DiagLog` (at most `MAX_PENDING` = 100, the first ones) and
  are handed over with their own time, so none is lost. Test hooks (`@VisibleForTesting`, public since the move):
  `forgetInstall`, `merged`, `clean`, `encode`, `decode`, `resetErrorSinkForTests`, `pendingErrorCount`.
- `DiagNetwork` (r48 item 30, P2-10e): the OkHttp interceptor `:app`'s `NetworkClient` adds last. A failed request, a 403,
  429 or 5xx, or one slower than 10 s becomes a Network line (host, the start of the path, the code and the time; never
  the query or headers), the same host and outcome once per 30 s. `outcome(code, ms)` is the pure rule.
- `OffMain` (item 70, P2-10e): `block(where) { … }`, the bridge into suspend code where an API forces a blocking call.
  The work always runs; on the main thread the wait is also named in the log (Performance, once per place per 30 s).
  `SourceGuardTest` in `:app` keeps new `runBlocking` calls going through it.

Dependencies: `:core-android-security` (implementation, `Redaction`), OkHttp and kotlinx-coroutines (api: `DiagNetwork` is an
`Interceptor`, `OffMain.block` takes a `CoroutineScope` block; the same artifacts and versions `:app` uses), `androidx.annotation` compile-only (`@RequiresApi`, class retention), so the app's runtime classpath is
unchanged.

Tests: `./gradlew :core-android-diagnostics:testDebugUnitTest` (CI "Unit tests (restructure core modules)"):
`R62ExitReasonsTest` (10, plain JUnit; the Android constants are compile-time ints, so no Android class loads),
`DiagLogErrorSinkTest` (5, plain JUnit: an early error is handed over with its own time, later ones go straight
through, at most 100 wait, a failing sink does not lose the others, the scrubbing), `DiagNetworkTest` (3, plain
JUnit: the outcomes moved from `:app` `r48/DiagLogTest`, plus the boundaries). Its two
`DiagLog` / `DiagLife` tests stay in `:app` as `r62/R62DiagnosticsLogTest`. `WindowRoots` has no test anywhere (it needs real
windows); it moved byte-for-byte, so its behaviour cannot have changed. A test is a gap to fill when views can be
faked (noted in features/diagnostics.md).

The file, JSON and Robolectric tests stay in `:app` (`r48/DiagLogTest`, `r62/R62DiagnosticsLogTest`), with
`DiagLogFeatureHealthWiringTest` pinning the sink `MTApplication` sets, and `diagnostics/OffMainTest` (Robolectric:
`OffMain` needs a Looper).

Still in `:app/diagnostics`, next slice of P2-10: the `CrashLog` ↔ `FeatureContainment` cycle (features/diagnostics.md
contract: same crash file format, folder and prefs; a package-prefix registry; a test for the `META-INF/services` file).
