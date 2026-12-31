# :core-feature-flag

Responsibility: Local-only feature flags and kill switches (rebuild ADR-0009). No remote config, no server. Phase 1 adds the interface that wraps the app's `FeatureFlags` (106 flags, prefs `feature_flags`) and the kill switches in `diagnostics/FeatureContainment`; Phase 2 moves the code.

State: **empty** (restructure Phase 1). Nothing depends on it yet, so it adds nothing to the APK.

Rules: pure Kotlin/JVM, no Android calls; depends on core modules only; no dependency on `:app` or any feature (scripts/ci/module_rules.sh).
Plan: `siamform/yumeiro-rebuild` → `phases/phase-1-foundation/plan.md`.
