# :feature-tvsync

Responsibility: the phone-to-TV extension sync protocol (r73 item 57). `TvSync` is pure: the pairing code the TV shows
as a QR, the AES-256-GCM sealing of every message under the shared key, the JSON message, and the plan the TV applies.
Moved from `app/.../sync` in restructure P2-15. The code, names and behaviour are unchanged (the file is byte-identical).

API (package `dev.asfakul.yumeiro.sync`, the same as before the move):
- `TvSync`: `PREFIX`, `DEFAULT_PORT`, `MAX_BODY`, `Code`, `newKey`, `b64` / `unb64`, `format` / `parse`, `seal` / `open`,
  `Ext`, `State`, `toJson` / `fromJson`, `Plan`, `plan`.

Not here: `TvSyncLink` (the TV's listener, the phone's sender and watcher). It stays in `:app`, because it drives the app's
extension engine (ExtensionManager, ExtensionSources, ExtensionReview, the CloudStream data store), reads `Edition` and
uses app strings. It moves when the extension engine has its module.

Callers in `:app`: `TvSyncLink`, `TgQr` (draws a QR only for a text `TvSync.parse` accepts), `TvSyncSettings` through
`TvSyncLink`, and the device test `R73TvSyncDeviceTest` (reflection by class name; the package is unchanged).

Dependencies: none (Android platform: `android.util.Base64`, `org.json`; `javax.crypto`).

Tests: `TvSyncTest` (Robolectric, for `android.util.Base64`), run by CI as `:feature-tvsync:testDebugUnitTest`. The QR
read-back, address and `TgQr` tests stay in `:app`'s `R73TvSyncTest`.
