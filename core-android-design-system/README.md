# :core-android-design-system

Responsibility: Design tokens on Material 3 with the liquid-glass layer (rebuild ADR-0005). Tokens are extracted from the existing `ui/theme`; the module owns them.

State: **empty** (restructure Phase 1). Nothing depends on it yet, so it adds nothing to the APK.

Rules: Android library; may use Android APIs; must not import app UI; depends on core modules only; no dependency on `:app` or any feature (scripts/ci/module_rules.sh).
Plan: `siamform/yumeiro-rebuild` → `phases/phase-1-foundation/plan.md`.
