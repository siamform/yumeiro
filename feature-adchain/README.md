# :feature-adchain

Responsibility: the link-shortener walk (ADCHAIN-3, owner item 28). `AdChainHttp` walks a shortener chain with plain HTTP
(redirects, meta / JS jumps, token wrappers, WP Safelink, AdLinkFly with the site's own timer) and stops at a step that
needs a browser or a person. `AdChainPages` names the kind of page; `AdChainDestinations` says where a chain may go and
where it ends. Moved from `app/.../adchain` in restructure P2-14. The code, names and behaviour are unchanged.

API (package `dev.asfakul.yumeiro.adchain`, the same as before the move):
- `AdChainHttp(client, userAgent, wait, budgetMs)`: `walk`, `jar` (`SessionJar`: `all`, `header`), `Outcome` (`Reached`,
  `NeedsBrowser`, `NotAChain`, `Failed`), `MAX_HOPS`, `MAX_WAIT_S`, `MAX_BODY`.
- `AdChainPages`: `Family`, `Check`, `Page`, `unwrap`, `check`, `waitSeconds`, `classify`, `resolve`.
- `AdChainDestinations`: `hostOf`, `isGate`, `looksLikeChain`, `isMediaOrFileHost`, `refusal`, `unwrapTracking`,
  `allowLoopbackForTest`, and the hooks `isAd` and `isFileLink`. `AdchainPatternHolders`: for `:app`'s `RegexWarmup`.

Hooks set by `MTApplication.onCreate`: `isAd` = `AdFilter.isAd` (the app's one ad list), `isFileLink` =
`LinkHosts.classify` is Direct, Browser or TelegramPost. Until they are set, every address counts as an ad (the walk opens
nothing) and nothing is a file host.

Callers in `:app`: `stream/AdChainBridge` (from `StreamResolver`), `RegexWarmup`. The `-keepnames` rules for
`AdChainDestinations` and `AdChainPages` stay in `app/proguard-pattern-holders.pro`.

Dependencies: `:core-common`, OkHttp (api), coroutines (api), Jsoup. `org.json` is the Android platform's.

Tests: `AdChainHooksTest` here (`:feature-adchain:testDebugUnitTest`). In `:app`: `AdChain28Test` (the walk against
MockWebServer with the real ad list and file hosts), `Adchain3eShortLinkCardTest` and `AdChainWiringTest`.
