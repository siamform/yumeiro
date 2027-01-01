# :core-android-security

Responsibility: Android Keystore access, token storage, redaction rules (rebuild ADR-0001, owner prompts 005–006).

API (restructure P1-7, moved unchanged from `app/security` and `app/diagnostics/CrashLog`):
- `SecretSealer` — token storage contract: `isSealed`, `seal` (null if the Keystore is unavailable; never fall back to
  plaintext), `open` (null if it can't be decrypted). `security.SecretBox` implements it by delegation (in this module since P2-9d-2a).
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

API (restructure P2-6, the rest of `app/security`; the rules move, the app objects delegate, call sites unchanged):
- `PrivacyState`: the privacy switches as read-only `StateFlow`s (`incognito`, `lockEnabled`, `lockAfter` in seconds,
  `hideInRecents`, `locked`). The app's `security.Privacy` implements it and keeps the writes, the `privacy` prefs file and
  the lock prompt, which need `:app` (strings, the widget refresh). Features read `PrivacyState`, never the object.
  Wiring it into the DI graph waits for the first feature that reads it (P2-11 widget).
- `ProfileLockState` (restructure P2-11b): `currentProfileLocked()`, whether the open profile is locked (PR-1: a
  locked profile hides from the widget). The app implements it over its profiles.
- `SigningCheck`: `expectedDigest(masked, key)` unmasks the build's certificate digest (character i is
  `masked[i] xor ((key + i * 7) and 0xFF)`; obfuscation, not secrecy). `status(debug, expected, signerDigests)` gives
  `OFFICIAL` / `DEVELOPMENT` / `UNOFFICIAL`:
  - debug, or no 64-character digest baked in: `DEVELOPMENT`, and the signers are not read;
  - a signer matches: `OFFICIAL`;
  - none matches or the signers can't be read: `UNOFFICIAL`.
  The app's `security.IntegrityGuard` passes BuildConfig and the package's signer digests, and caches the verdict.
- `TrustedUrls`: the trust-boundary allowlist, on an already-parsed URL (`TrustedUrls.ParsedUrl`: HTTPS flag, host,
  port, path segments):
  - `isOfficialCatalog`: `raw.githubusercontent.com`, port 443, `siamform/yumeiro/{market|streams|extensions|feed}/…`,
    with no `.` or `..` segment;
  - `isOfficialReleaseAsset`: the GitHub browser and API release-asset forms;
  - `isGitHubDownloadHost`.
  The app's `security.TrustedSources` parses with OkHttp as before, so this module needs no HTTP library. It keeps
  `fetchCatalogText`, which uses the app's `NetworkClient` and moves with the network module (P2-9).

Still in `app/security`: `Privacy` (writes, BiometricPrompt, window flags), the `IntegrityGuard` and `TrustedSources` shells,
and the `LockKey` delegate from P1-7.

P2-9d-2a: `security.SecretBox` (`object SecretBox : SecretSealer by KeystoreSecretBox()`) moved here unchanged, same
package and name. The app's 14 callers don't change, and `:core-android-network`'s `AppProxy` (P2-9d-2) can seal the
proxy password with the same Keystore key.

Dependencies: `kotlinx-coroutines-core` as `api` (P2-6: `StateFlow` is in `PrivacyState`; the app already has the same
version).

Rules: Android library; may use Android APIs; must not import app UI; depends on core modules only; no dependency on
`:app` or any feature (scripts/ci/module_rules.sh). Tests: `./gradlew :core-android-security:testDebugUnitTest`
(`SealedEnvelopeTest`, `RedactionTest`, and from P2-6 `SigningCheckTest` and `TrustedUrlsTest`; plain JUnit).
