# :core-android-network

Responsibility: the network code that needs Android (rebuild ADR-0001 L23). Restructure P2-9c, moved unchanged from
`:app` in the same package `dev.asfakul.yumeiro.network`, so no caller changed an import.

- `Connectivity`: the app-wide "is there internet?" signal (offline banner, online screens, downloads, music mode).
  `online: StateFlow<Boolean>` (true until the first network callback), `isOnline(context)`, `vpnActive(context)`,
  `openVpnSettings(context)`, `start(context)` (once per process, `MTApplication`). On a new default network it resets
  `SmartDns` (`onNetworkChanged`). Its `init` sets `DnsEnvironment.online`, so `:core-network`'s DNS code reads the
  signal from the first use (P2-9b).
- `ModernTls`: Settings → Network → Modern TLS. Puts Conscrypt ahead of the platform TLS on Android 7–9 (TLS 1.3).
  `defaultOn()`, `enabled`, `setEnabled`, `restartNeeded`, `install(context)` (`MTApplication.onCreate`, before any
  client), `installed`. Prefs file `mt_network`, key `tls_conscrypt` (unchanged, so the saved choice survives).
- `NetworkSettings`: the saved DNS choice (Settings → Network). `dns: StateFlow<DnsConfig>`, `attach(context)` (first
  thing in `MTApplication.onCreate`, no disk), `init(context)`, `ensureLoaded()`, `setDns(context, config)`. Prefs file
  `mt_network`, keys `dns_provider`, `dns_transport`, `dns_mode`, `dns_auto`, `dns_fallback_auto`, `dns_bypass_hosts`
  (unchanged). Its `init` sets `DnsEnvironment.ensureLoaded`, `settings`, `fallbackAllowed` and `saveBypass` (P2-9b).
  Hooks `:app` sets in `MTApplication.onCreate` before `attach`: `dnsFallbackFlag` (`FeatureFlags.Flag.DNS_FALLBACK`,
  default on) and `cloudflareDefaultFlag` (`FeatureFlags.Flag.CLOUDFLARE_DEFAULT_DNS`, default off). Nothing can load
  the settings earlier: screens, `PrefsWarmup` and `StreamResolver` all run after `onCreate`.
- Test hooks (`@VisibleForTesting`, public since the move because the app's tests call them from another module):
  `Connectivity.overrideForTests(online)`, `Connectivity.callback()`, `NetworkSettings.setForTests`, `resetForTests`,
  `freshDefault`, `afterPrefsReadForTests`.

Dependencies: `:core-network` (implementation; its OkHttp `api` comes with it), `kotlinx-coroutines-core` (api, the
`StateFlow`), `conscrypt-android` (implementation, same version `:app` used), `androidx.annotation` compile-only. The
JVM unit-test classpath excludes `conscrypt-android`, as `:app`'s does (CI 50220627625).

Tests: `./gradlew :core-android-network:testDebugUnitTest` (CI "Unit tests (restructure core modules)"):
`ConnectivityHookTest` (3, plain JUnit, no Android calls): the DNS hook follows the signal, a fresh process starts
online with the hook set on first use (fresh class loader), the saved key. `NetworkSettingsHooksTest` (2): without an
attached app the fallback is allowed and the flag is not asked; the starting hooks are the flag defaults (fresh class
loader). The Android behaviour stays tested in `:app` under Robolectric (`ConnectivityLostTest`,
`R58WireGuardConfigTest`, `DnsSettingsRaceTest`, `Own7CloudflareDefaultTest`, `Nbug6FallbackTest`,
`DefaultDnsBudgetTest`, the screen tests that set `overrideForTests`; the flag tests also check the start-up wiring)
and on devices (`R58ModernTlsDeviceTest`).

Still in `:app/network`, next slice (P2-9d): `AppProxy`
(translated messages, `SecretBox`, `FeatureFlags`, `OnlineErrors`), `NetworkClient` (`DeviceClass` is in `:core-android-performance` since P2-9d-1, `TmdbKey` in `:core-network` since
P2-9d-2b, `DiagNetwork` in `:core-android-diagnostics` since P2-10e; it and `AppProxy` call each other, so they move
together), `NetworkParity`; `YuWireGuard` goes to its
own feature module.

Rules: Android library; may use Android APIs; must not import app UI; depends on core modules only; no dependency on
`:app` or any feature; no `"dev.asfakul.yumeiro.…"` strings in main sources (scripts/ci/module_rules.sh).
Plan: `siamform/yumeiro-rebuild` → `phases/phase-2-migration/plan.md` (P2-9c).
