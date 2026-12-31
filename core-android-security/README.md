# :core-android-security

Responsibility: Android Keystore access, token storage, redaction and secret-scan patterns (rebuild ADR-0001, ADR-0003). Existing Keystore aliases (`yumeiro_secrets_v1`, `yumeiro_lock_v1`) and the `v1:` envelope must stay readable when `security/` moves here.

State: **empty** (restructure Phase 1). Nothing depends on it yet, so it adds nothing to the APK.

Rules: Android library; may use Android APIs; must not import app UI; depends on core modules only; no dependency on `:app` or any feature (scripts/ci/module_rules.sh).
Plan: `siamform/yumeiro-rebuild` → `phases/phase-1-foundation/plan.md`.
