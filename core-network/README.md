# :core-network

Responsibility (first part, 22-Dec item 74): the address rules every network path shares. `AddressRules` says whether
an address is the user's own network (loopback, private, CGNAT, link-local, unique-local IPv6, multicast) and whether a
host name is a LAN name.

API: `AddressRules.isBogon(InetAddress)`, `AddressRules.isPrivate(InetAddress)`, `AddressRules.isLocalName(String)`.

Restructure P2-9a (moved unchanged from `:app`, package `dev.asfakul.yumeiro.network`, so no caller changed an import):
- `CrashSafeCalls`: the shared client's first interceptor; any non-I/O error becomes an `IOException` with the real
  cause (a cancellation only on OkHttp's own threads), so a dispatcher thread never takes the app down (r75).
- `CrossHostCookies`: `tag(request, builder, pairs)`, `strip(request)`; cookies the app added for one site never follow
  a redirect to another (r57 SEC4-1). Network interceptor, before the session jar.
- `SessionCookies`: the shared client's in-memory cookie store (`NetworkClient.cookies`); merges with a request's own
  `Cookie` header, keeps cookies set on redirect hops, at most 300.
- `PublicOnly`: network interceptor for script requests; refuses private, loopback and link-local addresses on every
  hop (DNS-rebinding safe), except through the user's proxy. `MESSAGE`, `isPrivate(address)`,
  `allowLoopbackForTests` (device tests only; public since the move, because the module is pure and has no
  `@VisibleForTesting`).
- `AccountCookies`: `isAccountHost`, `isAccountUrl`, `Strip` (network interceptor) and `ScriptJar`; the Google / YouTube
  session never reaches script sources (r55 SEC, r56 SEC3).
- `InputStream.readAtMost(limit)` (`BoundedRead.kt`): `readNBytes` without API 33.
- `ResponseBody.stringAtMost(limit)` / `bytesAtMost(limit)` (`BodyCap.kt`, SO-15 / SO-38 / ON-12): `string()` and
  `bytes()` with a cap. They decode like OkHttp, read at most the cap + 1 bytes and throw `BodyCap.BodyTooLarge` (an
  `IOException`) past it. `BodyCap.TEXT` (8 MB) for text answers, `BodyCap.IMAGE` (32 MB) for one image.

Restructure P2-9d-2b (moved from `:app`, same package and name):
- `TmdbKey`: the shared client's second interceptor (r75). It adds the person's own TMDB key (`X-Tmdb-Key`) to HTTPS
  Yumeiro Cloud calls under `/v1/hub/`, and never replaces a header the request already has. `valid`, `isV3`,
  `current()`, `forScrapers()` (JSON, v3 only), `HEADER`. Its two app reads became hooks that `MTApplication.onCreate`
  sets before the network settings attach: `savedKey` (`OnlineSettings.tmdbKey`, read on every call as before) and
  `cloudHosts` (`BuildConfig.CLOUD_HOST` and `CLOUD_HUB_FALLBACK`; blank names dropped). Until they are set there is no
  key, the same as no key saved. `kotlinx-serialization-json` is `implementation` (same version as the app).
  Tests: `TmdbKeyTest` (5: the rules, the hooks, the interceptor with a local answer; mutation 5/5 killed); the app's
  `TmdbKeyWiringTest` checks where it is used and that the hooks are set before the network starts.

Restructure P2-9b (same package; only the app calls below became hooks):
- `DnsProvider`, `DnsTransport`, `DnsMode`, `DnsConfig` (`DnsTypes.kt`, from `NetworkSettings.kt`). The saved names
  and values are unchanged. The shown text (`label`, `description`, `summary`) comes from `DnsText.active`: English
  (`englishLabel`, `englishDescription`) until the app sets its translations at start-up (`:app`'s `DnsTextTr`).
- `SmartDns`: the app's DNS (system, automatic bypass, NBUG-6 fallback chain, DoH / DoT / plain). `DnsMessage` and
  `DnsWireClient`: the RFC 1035 wire format for plain DNS and DNS-over-TLS.
- `AutoBypassInterceptor`: retries once over encrypted DNS when a system-resolved host looks blocked.
- `DnsEnvironment`: what those need from the app, set by the app object that owns it the first time it is used:
  `ensureLoaded`, `settings`, `fallbackAllowed`, `saveBypass` (NetworkSettings), `online` (Connectivity), `log`
  (start-up). The defaults are what those objects gave before then.
- Public test seams (the app's Robolectric and device tests set them from another module): `SmartDns.system`,
  `alternativeOverride`, `now`, `online`, `dohFactory`, `dohEndpoint`, `dohV4Factory`, `resetEnginesForTests`,
  `AUTO_PROVIDERS`, `FALLBACK_ATTEMPT_MS`, `PARTIAL_ANSWER_MS`, `fallbackAttempts`, `fallbackMaxConcurrent`,
  `sessionResolver` (read only), `isBogon`, `isIpLiteral`; `AutoBypassInterceptor.looksLikeBlocking`; `DnsMessage`.

P2-9c moved `Connectivity`, `ModernTls` and `NetworkSettings` (saved prefs) to the Android module
`:core-android-network` (it depends on this one). Still in `:app/network`: `TmdbKey`, `NetworkParity`, `NetworkClient`, `AppProxy`;
`YuWireGuard` goes to its own feature module.

Rules: pure Kotlin/JVM, no Android calls, no dependency on `:app` or any feature (scripts/ci/module_rules.sh).
Dependencies: OkHttp (api, the interceptors' public types), okhttp-dnsoverhttps (implementation). Tests (JUnit 4 +
MockWebServer, real calls on loopback): `CookieSafetyTest`, `RequestSafetyTest`, `SessionCookiesTest`, `BoundedReadTest`,
`DnsTypesTest`, `DnsEnvironmentTest`, `DnsWireClientTest`, `r34/FirewallRetryTest`, `r74/R74CoreNetworkTest` (the last
three moved from `:app` with their code). The DNS behaviour tests that need the saved settings (`SmartDnsTest`,
`Nbug6FallbackTest` and others) stay in `:app` with Robolectric; `DnsAppHooksTest` and `NetworkClientOrderTest` pin the
app side.

Next update: the rest of the client set-up (above). The `ui/image/ImageHttp.kt` exception in `scripts/ci/layer_rules.sh`
is gone: P2-20 moved `ImageHttp` to `:core-android-image`.
