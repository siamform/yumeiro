# :core-android-performance

Responsibility: Device tiers and the performance profile (rebuild ADR-0008): Low → Mid → High, first match wins; TV takes precedence. User override Normal / Balanced / Performance. Replaces `DeviceClass.lowEnd` in Phase 2.

State: Phase 1. `TierRules` (pure tier and profile rules, unit-tested in `src/test`) and `DeviceFactsReader` (heap class, cores, API level).
Nothing in `:app` uses it yet; Phase 2 replaces `DeviceClass.lowEnd` with it. Until then it adds nothing to the APK.

API: `TierRules.tier(facts)`, `TierRules.defaultProfile(tier)`, `TierRules.profile(facts, userOverride)`, `DeviceFactsReader.read(context, isTv)`.

Rules: Android library; may use Android APIs; must not import app UI; depends on core modules only; no dependency on `:app` or any feature (scripts/ci/module_rules.sh).
Plan: `siamform/yumeiro-rebuild` → `phases/phase-1-foundation/plan.md`.
