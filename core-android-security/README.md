# :core-android-security

Responsibility: Android Keystore access, token storage, redaction rules (rebuild ADR-0001, owner prompts 005–006).

API (restructure P1-7, moved unchanged from `app/security` and `app/diagnostics/CrashLog`):
- `SecretSealer` — token storage contract: `isSealed`, `seal` (null if the Keystore is unavailable; never fall back to
  plaintext), `open` (null if it can't be decrypted). The app's `security.SecretBox` implements it by delegation.
- `KeystoreSecretBox` — AES-256-GCM key in the Android Keystore, alias `yumeiro_secrets_v1`, no user authentication.
- `SealedEnvelope` — the stored format, `v1:` + Base64(iv 12 B ‖ ciphertext ‖ tag 16 B). Pure JVM, unit-tested with a
  vector made outside Kotlin. A sealed empty string does not open (shipped behaviour, kept).
- `UserAuthKey` — the app-lock key, alias `yumeiro_lock_v1`, strong biometric or device credential, timeout 0, Android 11+.
  The app's `security.LockKey` delegates to it and keeps `@RequiresApi(R)`.
- `KeystoreAliases` — the two aliases. They are stored data: renaming one signs every user out or resets the app lock.
- `Redaction.scrub` — removes URL query strings, e-mail addresses and `token|key|secret|password|auth=` values from
  text a user may share (crash reports, diagnostics log). `CrashLog.scrub` delegates to it.

Secret-scan patterns: the in-app one is the `name=value` secret rule in `Redaction`. The repository secret scan is
gitleaks in CI (`.gitleaks.toml`, `ci.yml` job "Secret scan"); it is not app code and stays there.

Not here yet: `Privacy`, `IntegrityGuard`, `TrustedSources` stay in `app/security` until the security feature migrates
(Phase 2; level-2 map in the rebuild repo, `features/security.md`).

Rules: Android library; may use Android APIs; must not import app UI; depends on core modules only; no dependency on
`:app` or any feature (scripts/ci/module_rules.sh). Tests: `./gradlew :core-android-security:testDebugUnitTest`.
