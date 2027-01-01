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

Still in `:app/network`, moving in P2-9b/c: `SmartDns`, `DnsMessage`, `AutoBypassInterceptor`, `NetworkSettings` (DNS
types with translated labels), `TmdbKey`, `NetworkParity`, `NetworkClient`, `AppProxy`, `Connectivity`, `ModernTls`;
`YuWireGuard` goes to its own feature module.

Rules: pure Kotlin/JVM, no Android calls, no dependency on `:app` or any feature (scripts/ci/module_rules.sh).
Dependencies: OkHttp (api, the interceptors' public types). Tests (JUnit 4 + MockWebServer, real calls on loopback):
`CookieSafetyTest`, `RequestSafetyTest`, `SessionCookiesTest`, `BoundedReadTest`. `AddressRules` is also tested by
`app/src/test/.../r74/R74CoreNetworkTest.kt`; the shared client's order is pinned by `NetworkClientOrderTest` in `:app`.

Next update: the rest of the client set-up (above); then the `ui/image/ImageHttp.kt` exception in
`scripts/ci/layer_rules.sh` goes away.
