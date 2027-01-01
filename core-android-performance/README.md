# :core-android-performance

Responsibility: Device tiers and the performance profile (rebuild ADR-0008): Low → Mid → High, first match wins; TV takes precedence. User override Normal / Balanced / Performance. Replaces `DeviceClass.lowEnd` in Phase 2.
Also the start-up task registry (restructure P2-2, startup level-2 map).

State: Phase 1. `TierRules` (pure tier and profile rules, unit-tested in `src/test`) and `DeviceFactsReader` (heap class, cores, API level).
Phase 2 replaces `DeviceClass.lowEnd` with the tier rules.
P2-2: `startup.StartupRegistry` and `startup.StartupPhase`, used by `:app` (`startup/AppStartup.kt`, `startup/PrefsWarmup.kt`).
P2-7: `ImageCacheSize` (moved unchanged from `:app`'s `cache` package): the poster disk-cache size, 2 % of free space,
64–512 MB; `bytes(context)` (used by `MTApplication.newImageLoader`) and `pick(freeBytes)` (`@VisibleForTesting`, tested in
`ImageCacheSizeTest`). `androidx.annotation` is compile-only for that annotation.

API: `TierRules.tier(facts)`, `TierRules.defaultProfile(tier)`, `TierRules.profile(facts, userOverride)`, `DeviceFactsReader.read(context, isTv)`.

Start-up registry API: `StartupRegistry<C>(onFailure)`, `register(phase, name, task)`, `names(phase)`, `runRestore(arg)`,
`restoreRan(arg)`, `startBackground(arg, threadName, priority)`; `enum StartupPhase { RESTORE, WARM, FIRST_FRAME }`.
The contract:
- Phases run in `StartupPhase` order, and tasks in registration order within a phase. Registering a name again
  replaces the task in place.
- RESTORE runs on the caller, once per argument, and is not guarded: an exception reaches the caller and is not retried.
- WARM and FIRST_FRAME run on one background thread, each task guarded. A failure goes to `onFailure(name, error)`
  and the next task still runs.
- `startBackground` runs the restore first if it has not run for that argument yet, and starts the thread once per
  argument: a later call returns the first call's thread.
- No Android calls: tested with plain JUnit (`StartupRegistryTest`, 10 tests).

Rules: Android library; may use Android APIs; must not import app UI; depends on core modules only; no dependency on `:app` or any feature (scripts/ci/module_rules.sh).
Plan: `siamform/yumeiro-rebuild` → `phases/phase-1-foundation/plan.md`.
