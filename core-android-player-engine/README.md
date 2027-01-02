# :core-android-player-engine

Responsibility: the player's engine logic with no UI: what a playback error means and what to do next, the audio
processors, and the codec labels. Restructure P2-27c, player contract step 1 (the rebuild's features/player.md), moved
unchanged from `:app` in the same packages `dev.asfakul.yumeiro.player` and `dev.asfakul.yumeiro.player.mpv`, so no
caller changed an import.

- `StreamRecovery.kt`: `ErrorFacts` (the facts about a playback error that recovery decisions depend on),
  `RecoveryAction`, `PlaybackRecovery` (the recovery decision) and `StreamLoadErrorPolicy` (media3's retry policy,
  with `Retry-After`).
- `RecoveryRouter.kt`: `RecoveryRouter` (the order of the recovery steps, first match wins: play without the GPU
  effect, software decoders, the mpv engine, the next local file, wait for the network, a fresh link, the header
  variants, the next online source, then `PlaybackRecovery`).
- `DynamicRangeCompressor.kt`: the compressor (presets, saved presets, its `AudioProcessor` and `musicRenderers`).
- `DubMixer.kt`: `DubMixer` (mixes the spoken subtitle lines into the decoded sound).
- `AudioCodecInfo.kt`: `AudioCodecInfo` (what is being decoded, with its labels).
- `mpv/MpvErrors.kt` (split out of `MpvSupport.kt` in P2-27a): `MpvErrors` (mpv's errors as `PlaybackException`s).
- Their 50 labels, in this module's res, every language and regional folder they had in `:app` (1,245 entries in 33
  folders). `:app` names this module's R in full where it shows one of them itself (`StreamResolver`: 5 HTTP and
  network labels; `NowPlayingScreen`: `playback_error`).

Made public in the move (they were `internal`, and `:app` uses them): `DynamicRangeCompressor.cleanName`
(`DrcControls`), `decodeSaved` and `reloadForTest` (tests), and the setter of `DubMixer.mediaUs` (`SubtitleDub`).
The baseline profile's `decodeSaved$app` rule became `decodeSaved`.

Dependencies: `:core-android-streams-model` (api: `RecoveryRouter.formatGuessed` takes `StreamRequest`; `RetryAfter` is
in `:core-streams-model`), `:core-android-l10n` (`tr`), `media3-exoplayer` (api; it exposes `media3-common` and
`media3-datasource`) and `kotlinx-coroutines-core` (api: the compressor's `StateFlow`s); `:app` already has the same
versions. `Context`, `SharedPreferences`, `SystemClock` and `org.json` come from the platform.
Their tests stay in `:app`.

Stay in `:app` (they name `:app` types): `HeatGuard`, `QualityEngine`, `FrameBlend`, `MpvOptions`, `MpvTracks`.
