# :core-android-performance

Responsibility: Device tiers and the performance profile (rebuild ADR-0008): Low → Mid → High, first match wins; TV takes precedence. User override Normal / Balanced / Performance. Also the app's current low-end switch, `DeviceClass` (P2-9d-1); the tiers replace it after the runtime baseline (ADR-0011).
Also the start-up task registry (restructure P2-2, startup level-2 map).

State: Phase 1. `TierRules` (pure tier and profile rules, unit-tested in `src/test`) and `DeviceFactsReader` (heap class, cores, API level).
P2-9d-1: `DeviceClass` (package `dev.asfakul.yumeiro`, moved unchanged from `:app`, Round 13): `lowEnd` (set once by
`init(context)` in `MTApplication.onCreate`) and the pure rule `isLowEnd(lowRamFlag, memoryClassMb, totalMemBytes,
cores)`: a Go device, a heap of 192 MB or less, 3 GiB of RAM or less, or 4 cores or fewer; 0 means unknown and never
counts. Tested in `DeviceClassTest` (6, each edge; mutation 4/4 killed). It sizes the shared network client's pool
(`NetworkClient`); 23 app source files read it.
Decision (agent, P2-9d-1): `DeviceClass.lowEnd` is not replaced by `TierRules` yet. The two rules differ (the tier
reads API level, not RAM), so replacing it would change behaviour on real devices; that waits for the runtime
baseline (ADR-0011), as the tier thresholds do.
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
