# :core-android-l10n

Responsibility: the app's language and its text outside screens (restructure P2-5, moved unchanged from `:app`).
- `Tr`, `tr(id, en)`, `tr(id, en, args…)`, `trPlural(id, count, one, other, args…)`: user-facing text in view models,
  resolvers, notifications and errors, from the app's own resources (values-<lang>/strings.xml), offline. Each call
  carries its English text, shown before start-up and in pure JVM tests.
- `AppLanguage`: the language pick (device by default), the shipped languages (`SHIPPED`, `available()`), tag
  matching (`normalize`), the wrapped context (`wrap`), Android 13+ per-app language sync, and the restart after a change.

The pure half (`Coverage`, `WorldLanguages`) lives in `:core-common`, in the same package `dev.asfakul.yumeiro.l10n`, so
no caller changed an import.

API:
- `Tr.startProcess(context, tag)` (once per process, Application.onCreate), `Tr.use(context)` (each activity),
  `Tr.markProcess(tag)`, `Tr.staleFor(tag)`, `Tr.processTag`, `Tr.reset()` (tests), `Tr.get`, `Tr.format`, `Tr.plural`.
- `AppLanguage.saved(context)`, `set(context, tag)`, `normalize(tag)`, `available()`, `current(context)`,
  `deviceLocale()`, `wrap(base)`, `restartInto(context)`, `takeReopenSettings(context)`, `resetCache()`,
  `restarter: ((Context) -> Unit)?`.

The contract:
- `tr()` keeps its signature. Missing resources, an unknown id or a translation whose format does not fit give the
  English text, never a key and never an exception from a bad translation.
- A language change restarts the app when this process already made text in another language (`Tr.staleFor`), so no
  screen mixes two languages. Settings open again after the restart (`takeReopenSettings`).
- The restart itself belongs to `:app` (`backup.Restart`, a helper process). `:app` sets `AppLanguage.restarter` in
  Application.onCreate, before the language is first used (`LanguageRestartWiringTest` in `:app`). Until it is set,
  `restartInto` only logs a warning (the pick is already saved), and the new language shows from the next start.

Dependencies: `:core-common` (Coverage) as `implementation`; `androidx.annotation` compile-only (`@StringRes`, class
retention; 1.10.0, the version `androidx.core` 1.19.1 already brings).

Tests: `./gradlew :core-android-l10n:testDebugUnitTest` (in CI "Unit tests (restructure core modules)"). `TrTest`
(English fallbacks, arguments, plural forms, the process language) and `AppLanguageModuleTest` (Coverage across the
module line, every shipped tag normalizes to itself, no restarter by default). Plain JUnit, no Android calls. The
resource-side checks stay in `:app`: `L10nGuardTest` (every `tr()` call matches values/strings.xml) and
`GroupSLocalizationTest`.

Rules: Android library; may use Android APIs; must not import app UI; depends on core modules only; no dependency on
`:app` or any feature; no `"dev.asfakul.yumeiro.…"` strings in main sources (scripts/ci/module_rules.sh).
Plan: `siamform/yumeiro-rebuild` → `phases/phase-2-migration/plan.md` (P2-5).
