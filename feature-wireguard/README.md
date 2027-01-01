# :feature-wireguard

Responsibility: bring-your-own WireGuard (r58 item 33). The user pastes or imports a WireGuard config from their own
server or a VPN provider they chose. Yumeiro runs it with the WireGuard tunnel library (Apache-2.0, userspace
wireguard-go) through Android's `VpnService`, for Yumeiro's own traffic only. Yumeiro ships no servers and no keys. Off
is the default. Moved from `app/.../network` in restructure P2-9e. The code, names and behaviour are unchanged.

API (package `dev.asfakul.yumeiro.network`, the same as before the move):
- `YuWireGuard`: `status` (a `StateFlow<Status>`), `Phase`, `Summary`, `isOn`, `save`, `remove`, `consentIntent`,
  `connect`, `disconnect`, `lastHandshakeAgoMs`, `restoreIfOn` (called by `MainActivity`), `SECRET_PREFS` (the sealed
  config file; `Backup` excludes it and `ResetCenter` clears it), `TUNNEL_NAME`.
- `WgConfig`: `parse` (limits any config to this app), `summary` / `savedSummary` (never a key), `reason` (readable
  errors).

Callers in `:app`: `WireGuardSettingsCard` (Settings), `MainActivity`, `Backup`, `ResetCenter`, and the device test
`R58WireGuardDeviceTest`.

Dependencies: `:core-android-security` (`SecretBox`), the tunnel library, coroutines. The R8 keep rules for
`com.wireguard.**` stay in `app/proguard-rules.pro`.

Tests: `R58WireGuardConfigTest` (Robolectric), run by CI as `:feature-wireguard:testDebugUnitTest`.
