# :core-error

Responsibility: name what went wrong, and say it to the user in one shared format. `YuError` turns a `Throwable` into a
typed error from class names along the cause chain and well-known message parts only.

Kinds (9): network, parse, auth, player, extension, storage, unknown, and since restructure P1-9 (rebuild ADR-0006):
- security: Keystore and crypto failures (`java.security.GeneralSecurityException` and subclasses such as
  `KeyStoreException`, `UnrecoverableKeyException`, `AEADBadTagException`; `java.security.ProviderException`;
  `android.security.KeyStoreException`). TLS and certificate errors (`javax.net.ssl.*`, `java.security.cert.*`) are not
  security; they keep their old kind (network).
- rate limit: HTTP 429 (`HTTP 429`, `status=429`, `code 429`, `Too Many Requests` in a message).

Severity: info, warning, error, fatal. Rate limit is a warning like network; security is an error. Uncaught is fatal.
Crash logs written before P1-9 are not re-labelled.

API: `YuError.of(error, uncaught, isExtension)`, `YuError.kind(...)`, `YuError.severity(...)`, `YuError.Typed`;
`YuError.Typed.toUserMessage()` → `UserMessage(type, severity, title, body, recoveryLabel, recoveryAction)`, the single
conversion point. `title`, `body` and `recoveryLabel` are message keys (`error_<kind>_title`, `error_<kind>_body`,
`error_action_<action>`), never text; the screen maps them to string resources. `UserMessages` holds the default table
(kind → `RecoveryAction`). Screens switch to it in their Phase 2 migration.

Rules: pure Kotlin/JVM, no Android calls, no dependency on `:app` or any feature (scripts/ci/module_rules.sh).
Used by the crash handler, the diagnostics log and the feature health card in `:app`.
Tests: `core-error/src/test` (plain JUnit, `./gradlew :core-error:test`); the Robolectric `YuErrorTest` stays in `:app`.
