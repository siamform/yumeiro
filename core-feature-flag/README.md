# :core-feature-flag

Responsibility: Local-only feature flags and kill switches (rebuild ADR-0009). No remote config, no server. Phase 1 adds the interface that wraps the app's `FeatureFlags` (106 flags, prefs `feature_flags`) and the kill switches in `diagnostics/FeatureContainment`; Phase 2 moves the code.

State: **API in place** (P1-6). `:app` depends on it (`implementation`, app/build.gradle.kts), and the app's `FeatureFlags` and
`FeatureContainment` implement the interfaces below. The flag code itself moves in Phase 2.

Rules: pure Kotlin/JVM, no Android calls; depends on core modules only; no dependency on `:app` or any feature (scripts/ci/module_rules.sh).
Plan: `siamform/yumeiro-rebuild` → `phases/phase-1-foundation/plan.md`.

## API (P1-6, done in this slice)
- `FlagKey` — a flag's key and default. Implemented by the app's `FeatureFlags.Flag`.
- `FeatureFlagReader` — `isOn(flag)`. Implemented by the app's `FeatureFlags` object.
- `KillSwitchFeature` — a feature that owns flags and can be switched off. Implemented by `FeatureContainment.Feature`.
- `FlagRules.resolve` / `FlagRules.blockedKeys` — the pure rules, moved here unchanged.

Storage did not move: `feature_flags` and `feature_switches` prefs files, same keys. Local only, no network.
Tests: `./gradlew :core-feature-flag:test` (FlagRulesTest, 6 tests); the app's `R74FeatureContainmentTest` and `FeatureFlagsLoadTest` still cover the wiring.
