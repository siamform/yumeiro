# :core-diagnostics

Responsibility: the pure pieces of diagnostics that need no Android calls.
- `TombstoneText`: reads a native crash tombstone (signal, abort message, top frames) into short readable text.
- `DrawCounter`: counts recompositions/draws per screen key (one map lookup and an increment), drained by the
  memory watch in `:app`.
- Failure metrics (package `dev.asfakul.yumeiro.metrics`, was `:core-metrics` until restructure P2-4, ADR-0001 Q1):
  `HealthWindow` turns a list of error times into Healthy / Degraded / Failing for a time window; `CrashStreak` counts
  starts that crashed before the app was ready and says when Safe Mode turns on. Package name unchanged, so no call site
  changed. Used by `FeatureContainment` and `StartupGuard` in `:app`.

Tests (restructure P2-10a, plain JUnit, run in CI by `:core-diagnostics:test`): `HealthWindowTest` (window edges,
levels, crash streak), `DrawCounterTest` and `R61TombstoneTest` (both moved from `:app`). `:app` keeps
`r74/R74CoreMetricsTest.kt`, which checks that `FeatureContainment` and `StartupGuard` give the same answers.

API: `TombstoneText.*`, `DrawCounter.hit(key)`, `DrawCounter.drain()`, `DrawCounter.resetForTests()`,
`HealthWindow.count(at, now, windowMs)`, `HealthWindow.level(at, now, windowMs, failingAt)`, `HealthWindow.Level`,
`CrashStreak.next(crashedStarts, safeAfter)`.

Rules: pure Kotlin/JVM, no Android calls, no dependency on `:app` or any feature (scripts/ci/module_rules.sh).
The Android-bound diagnostics go to `:core-android-diagnostics` (restructure P2-10b: `WindowRoots`, `ExitReasons`; P2-10c: `DiagLog`);
the crash handler, memory watch and feature containment stay in `:app` for the next P2-10 slices.
