# :core-android-storage

Responsibility: on-device storage that needs Android (files under `cacheDir`, SharedPreferences). Restructure P2-7,
moved unchanged from `:app` (rebuild ADR-0001 L22-23 and L63: `core-storage` holds files, prefs and cache; the
Android part is `core-android-storage`).

- `DataCache` (package `dev.asfakul.yumeiro.cache`, unchanged, so no caller changed an import): what was loaded once
  (Yumix, details pages, searches, feeds) is kept for a while, so screens open without asking every extension again.
  A namespaced key → text store with expiry, a bounded in-memory copy, a janitor and user settings.

API:
- `init(context)`, `read(ns, key, maxAgeMs)`, `write(ns, key, value)`, `remove`, `ageOf`, `dropNamespace`,
  `clearMemory`, `clearAll`, `invalidateAll`, `bytesUsed`, `purge(keepMs, maxBytes, now)`, `runJanitor(context, now)`.
- `DataCache.Settings`: `init`, `enabled`, `freshHours`/`freshMs`, `keepDays`, `cookieDays`, `maxBytes`, `set(…)` (the
  clamps: fresh 1–168 h, keep 1–60 days, cookies 0–365 days, size 16–2048 MB), `lastCookieClear`.
- `DIR` (`data_cache`; `backup.HistoryWipe` deletes `DIR/search`).
- Hooks `:app` sets in `MTApplication.onCreate`, before `init`: `isLowEnd: () -> Boolean` (`DeviceClass.lowEnd`; the
  memory budget is 2 M characters on low-end devices, else 6 M) and `cookieClearer: (() -> Unit)?`
  (`ResetCenter.clearCookies`).
- Test hooks (`@VisibleForTesting`): `fileFor`, `memoryBudgetOverride`, `memoryCharsForTests`, `awaitClearForTests`.

The contract:
- Disk layout is unchanged, so a user's cache survives the update: `cacheDir/data_cache/<ns>/<sha256(key)>.json`, `ns`
  kept to letters, digits and `_`; the first line is the key (first 512 characters) so a hash collision never returns
  another page; written to `.tmp` and renamed. Prefs file `data_cache`, same keys.
- Plain JSON text the app wrote itself; never code, never sign-in data.
- Without the hooks (only if `:app` forgot them): the budget is the 6 M one, and the due cookie clear logs a warning
  and is stamped as done, as a failed clear was before. `DataCacheModuleWiringTest` in `:app` checks the wiring.

Dependencies: `androidx.annotation` compile-only (`@VisibleForTesting`, class retention; 1.10.0, the version
`androidx.core` 1.19.1 already brings).

Tests: `./gradlew :core-android-storage:testDebugUnitTest` (in CI "Unit tests (restructure core modules)"):
`DataCacheDefaultsTest` (the hook defaults and the folder name; plain JUnit, no Android calls). The behaviour needs a
real `Context` and stays in `:app` under Robolectric: `DataCacheBoundsTest`, `ChoiceSettingsEffectTest`,
`DataCacheModuleWiringTest`, `BackupV2Test`, and the feature tests that read the saved files.

Not here: `OnlineCodec` (JSON for the online models) stays in `:app` and moves with the online feature, so this module
never knows a feature's models.

Rules: Android library; may use Android APIs; must not import app UI; depends on core modules only; no dependency on
`:app` or any feature; no `"dev.asfakul.yumeiro.…"` strings in main sources (scripts/ci/module_rules.sh).
Plan: `siamform/yumeiro-rebuild` → `phases/phase-2-migration/plan.md` (P2-7).
