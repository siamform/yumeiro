# :core-android-performance

Responsibility: Device tiers and the performance profile (rebuild ADR-0008): Low → Mid → High, first match wins; TV takes precedence. User override Normal / Balanced / Performance. Replaces `DeviceClass.lowEnd` in Phase 2.

State: **empty** (restructure Phase 1). Nothing depends on it yet, so it adds nothing to the APK.

Rules: Android library; may use Android APIs; must not import app UI; depends on core modules only; no dependency on `:app` or any feature (scripts/ci/module_rules.sh).
Plan: `siamform/yumeiro-rebuild` → `phases/phase-1-foundation/plan.md`.
