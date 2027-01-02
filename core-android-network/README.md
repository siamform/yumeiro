# :core-android-network

Responsibility: the network code that needs Android (rebuild ADR-0001 L23). Restructure P2-9c and P2-9d-2c, moved
from `:app` in the same package `dev.asfakul.yumeiro.network`, so no caller changed an import.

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
- `NetworkClient` (P2-9d-2c): the one shared OkHttp client. `get(context)` (pool sized by `DeviceClass`, DNS,
  `AppProxy` as proxy selector and authenticator, `TmdbKey` and `DiagNetwork` interceptors), `noRedirects(context)`,
  `loopback()` (no proxy, local servers), `cookies` (`SessionCookies`). Builder unchanged by the move.
- `AppProxy` (P2-9d-2c): Settings → Network → Proxy (HTTP or SOCKS5, optional login sealed with `SecretBox`).
  `config`, `webState`, `attach(context)` (no disk), `applyWhenIdle`, `load`, `save`, `validate`, `select`, `open`,
  `applyWebView`, `ensureWebView`, `answerWebAuth`, `test`, `message`. Prefs `mt_network` and `mt_proxy_secret`
  (unchanged). Hooks `:app` sets in `MTApplication.onCreate` with the other network hooks, before `attach`:
  `proxyFlag` (`FeatureFlags.Flag.APP_PROXY`, default on), `reachFirstFlag` (`FeatureFlags.Flag.PROXY_REACH_FIRST`,
  default on) and `friendlyError` (`OnlineErrors.friendly`; default: the fallback words). Its four translated
  messages moved here (`res/values*/strings.xml`: `couldnt_store_the_password_safely_on`, `enter_the_proxys_address`,
  `port_must_be_a_number_from`, `failed_the_proxy_wants_a_login`, all 26 languages).
- Test hooks (`@VisibleForTesting`, public since the move because the app's tests call them from another module):
  `Connectivity.overrideForTests(online)`, `Connectivity.callback()`, `NetworkSettings.setForTests`, `resetForTests`,
  `freshDefault`, `afterPrefsReadForTests`, `AppProxy.setForTests`, `AppProxy.resetForTests`, the `AppProxy.TEST_URL`
  setter.

Dependencies: `:core-network` (api since P2-9d-2c: `NetworkClient`'s public API has `SessionCookies` and OkHttp
types), `kotlinx-coroutines-core` (api, the `StateFlow`), `:core-android-performance`, `:core-android-diagnostics`,
`:core-android-security`, `:core-android-l10n`, `androidx.core`, `androidx.webkit` (implementation, same versions
`:app` uses), `conscrypt-android` (implementation, same version `:app` used), `androidx.annotation` compile-only.
Android resources are on (the four strings). The
JVM unit-test classpath excludes `conscrypt-android`, as `:app`'s does (CI 50220627625).

Tests: `./gradlew :core-android-network:testDebugUnitTest` (CI "Unit tests (restructure core modules)"):
`ConnectivityHookTest` (3, plain JUnit, no Android calls): the DNS hook follows the signal, a fresh process starts
online with the hook set on first use (fresh class loader), the saved key. `NetworkSettingsHooksTest` (2): without an
attached app the fallback is allowed and the flag is not asked; the starting hooks are the flag defaults (fresh class
loader). `AppProxyHooksTest` (4): the starting hooks are the flag defaults and the fallback words; PROXY_REACH_FIRST
on decides by the exception type, off keeps the old order; other failures use the app's words on both paths. The
Android behaviour stays tested in `:app` under Robolectric (`ConnectivityLostTest`,
`R58WireGuardConfigTest`, `DnsSettingsRaceTest`, `Own7CloudflareDefaultTest`, `Nbug6FallbackTest`,
`DefaultDnsBudgetTest`, the screen tests that set `overrideForTests`; the flag tests also check the start-up wiring)
`AppProxyTest`, `NetworkClientOrderTest`, `R75NetworkSafetyTest`, `TmdbKeyWiringTest` (the start-up hooks) and on
devices (`R58ModernTlsDeviceTest`, `ProxyDeviceTest`).

Still in `:app/network`: `NetworkParity` (the browser check, moves with the online feature), `YuWireGuard` (its own
feature module, ADR-0011), `DnsTextTr` (the DNS words in the app's language) and `NetworkPatternHolders` (the app's regex warm-up list).

Rules: Android library; may use Android APIs; must not import app UI; depends on core modules only; no dependency on
`:app` or any feature; no `"dev.asfakul.yumeiro.…"` strings in main sources (scripts/ci/module_rules.sh).
Plan: `siamform/yumeiro-rebuild` → `phases/phase-2-migration/plan.md` (P2-9c, P2-9d).
