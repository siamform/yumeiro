# :feature-watch-together

Responsibility: Watch Together. On the same Wi-Fi with no server, one phone hosts a small HTTP room (advertised with
Android NSD / mDNS) and the others poll it and send their own changes back. Over the internet (r48 item 41), a room
lives on Yumeiro's Cloudflare Worker (a 6-character code, up to 8 people, WebSocket). Everyone in a room can play,
pause, seek and change the episode; the newest change wins. Each device streams from the source itself. Moved from
`app/.../watch` in restructure P2-16. The code, names and behaviour are unchanged.

API (package `dev.asfakul.yumeiro.watch`, the same as before the move):
- `WatchTogether`: `Role`, `RoomState`, `Status`, `Found`, `status`, `found`, `host`, `discover`, `stopDiscovery`,
  `join`, `startOnline`, `joinOnline`, `normalizeCode` (public since the move: the online screen in `:app` calls it),
  `bind`, `leave`, `SERVICE_TYPE`, `DRIFT_MS`, `ROOM_ALPHABET`, `ROOM_CODE_LENGTH`.
- Hooks, set by `MTApplication.onCreate` before any screen:
  - `nowPlaying` = the online player's state (`OnlineSession.state`) as a `Now` (api, url, version, index, title).
  - `openTitle` = find the room's extension (`ExtensionManager.provider`; none → `Open.NO_SOURCE`), call `onFound`, load
    the title (`OnlineRepository.load`; fails → `Open.FAILED`), read `targetAt`, play on the main thread
    (`OnlineSession.play`) → `Open.OPENED`. The module keeps every message and state change, in the same order.
  - `showError` = `AppMessages.error`. `cloudHost` = `BuildConfig.CLOUD_HOST`.
  - Unset: nothing is playing, no title opens, no message, no online room.

Strings: the room's messages (9 keys) moved from the 25 `app/src/main/res/values*/strings.xml` files with every
translation. `watch_connecting` is the app's `connecting` (same text in every language); `connecting` stays in `:app`,
where the WireGuard card and the online screen use it, because one key may be in one resource root only.

Callers in `:app`: `ui/screens/watch/WatchTogetherScreen.kt`, `ui/screens/watch/WatchTogetherOnline.kt`,
`ui/screens/video/VideoPlayerModal.kt` (bind), `MTApplication` (hooks); device tests `GroupR48WatchTogetherDeviceTest`
and `FinalCoverageDeviceTest`.

Dependencies: `:core-android-l10n` (`tr`), `:core-android-network` (`NetworkClient`), media3-common (API), coroutines
(API, plus the Android main dispatcher), OkHttp, NanoHTTPD.

Tests: `R48WatchTogetherRulesTest` (moved from `:app`) and `WatchTogetherHooksTest` (Robolectric), run by CI as
`:feature-watch-together:testDebugUnitTest`. The app's side: `WatchTogetherHostTest` and `UniversalSourcesLogicTest`
in `:app`. CodeQL's reviewed pinning entry (item 13) names the new path too.
