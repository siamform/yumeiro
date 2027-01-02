# :feature-cast

Responsibility: Chromecast with Google's default media receiver. `CastSupport` loads the Cast module, opens the device
picker, waits for a session and starts the stream on the TV (and waits for the TV's answer). `CastSubtitleServer` serves
SRT subtitles converted on the phone (`SrtToVtt`) to the TV over the local network. Moved from `app/.../cast` in
restructure P2-13. The code, names and behaviour are unchanged.

API (package `dev.asfakul.yumeiro.cast`, the same as before the move):
- `CastOptionsProvider`: named by this module's manifest meta-data (`OPTIONS_PROVIDER_CLASS_NAME`).
- `CastSupport`: `ready`, `available`, `get`, `warm`, `connected`, `whenConnected`, `pickDevice`, `reachableByTv`, `play`
  (`Media`, `Outcome`, `LOAD_TIMEOUT_MS`), `prepareSubtitles` (`Sub`), and the hook `decodeText`.
- `CastSubtitleServer`: `register`, `stop`, `localAddress`, `MAX_TRACKS`, `MAX_BYTES`.
- `SrtToVtt`: `looksLikeSrt`, `convert`. `CastPatternHolders`: its pattern holder list for `:app`'s `RegexWarmup`.

Hook set by `MTApplication.onCreate`: `decodeText` = `SubtitleArchive.decode` (the app's code-page detection). Until it
is set, subtitle text is read as UTF-8 without a BOM.

Callers in `:app`: `OnlinePlayerUi` (the Cast button and `castCurrent`), `RegexWarmup`, and the device test
`LocalPlayerDeviceTest`. The R8 rules (`-keep` for the Cast framework and `CastOptionsProvider`, `-keepnames` for
`SrtToVtt`) stay in `app/`.

Dependencies: `:core-android-network` (`NetworkClient`, `readAtMost`, OkHttp), `:core-common` (`PatternHolders`),
coroutines, the Cast framework (api) and MediaRouter.

Tests: `Issue63CastTest`, `SrtToVttTest`, `CastSubtitlesTest` (plain JUnit), `CastSubtitleServerTest` and
`CastHooksTest` (Robolectric), run by CI as `:feature-cast:testDebugUnitTest`. The app's side: `CastWiringTest` in `:app`.
