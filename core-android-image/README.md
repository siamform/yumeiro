# :core-android-image

Responsibility: image loading for the app's single Coil `ImageLoader` (rebuild features/ui.md, ui Decision slice 1).
Restructure P2-20, moved unchanged from `:app` in the same package `dev.asfakul.yumeiro.ui.image`, so no caller changed
an import, the pattern-holder owner stays `ui` and the baseline profile keeps its names.

- `ImageHttp` (NBUG-14, NB14-2): the picture HTTP client, the shared `NetworkClient` (`:core-android-network`: same DNS,
  pool, request cap) plus a named User-Agent on requests that have none (`namedAgent`, `userAgent()`, `client(context)`).
  Hook: `versionName`, the app version for the User-Agent; `MTApplication.newImageLoader` sets it to
  `BuildConfig.VERSION_NAME` in Coil's client factory right before it calls `client` (the only caller). Unset, the
  agent reads `Yumeiro/ (…)`. Since the move `scripts/ci/layer_rules.sh` has no `ui/` OkHttp exception left in `:app`.
- `ImageThreads` (Q8, r52): the decode pool below UI priority (`NAME_PREFIX` `yu-img-`, `NICE` 5, `count(lowEnd)`,
  `decoder(lowEnd)`).
- `ImageDecoders` (NB14-OB1): the extra decoders (SVG channel logos). coil-svg is this module's implementation
  dependency; `:app` keeps it for tests only.
- `VideoThumbnailFetcher` + `VideoThumb`, `Factory`, `Keyer`: local video thumbnails from MediaStore with a frame-grab
  fallback.
- `YtThumbs` (r37 item 11): full-resolution YouTube thumbnails and YouTube Music art; `Upgrade` is the Coil interceptor.
  Its regexes are warmed by `UiPatternHolders` in `:app` (class name in a string; R8 `-keepnames` in
  `app/proguard-pattern-holders.pro`).

Tests here: `ImageHttpTest` (the hook and the agent, MockWebServer) and `r37/YtThumbsTest` (moved with its code: it
uses the `internal` test hooks). In `:app`: `ui/image/ImageWiringTest` (the hook is set before the client),
`bugs/WsFBugBatch1Test` (SVG decoder), `r48/UpNextArtworkTest` (`VideoThumb`), androidTest `Q8ImageThreadsDeviceTest`.
