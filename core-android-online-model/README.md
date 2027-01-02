# :core-android-online-model

Responsibility: the online models the screens and the online engine share (no extension objects in screens). Restructure
P2-24c, online contract step 1 (the rebuild's features/online.md), moved unchanged from `:app` in the same package
`dev.asfakul.yumeiro.online` (`RangeResume` and `TsRuns` in `dev.asfakul.yumeiro.online.download`), so no caller changed an
import.

- `OnlineModels.kt`: `OnlineKind`, `OnlineItem`, `OnlineRow`, `OnlinePage`, `OnlineEpisode`, `OnlineSeason`,
  `OnlineDetail`, `OnlineCast`, `OnlineNextAiring`, `OnlineLink`, `OnlineSubtitle`, `SkipKind`, `OnlineDrm`, `LinkEvent`
  (split out of `OnlineRepository.kt` in P2-24a).
- `TitleDedupe`: a title's identity across extensions (DEDUP-1): `key`, `compute`, `Seen`, `combine`,
  `acrossExtensions`, `exploreCandidates`, `Cache`.
- `ReleaseTags`: the poster tags (language, release source, resolution, kind) and their 2 labels (`hc_hdrip`,
  `dual_audio`, in this module's res, every language they had in `:app`).
- `ExtensionModels.kt` (P2-24d): `ExtensionRepo`, `RemoteExtension`, `InstalledExtension`, `ExtensionFormats` (repository
  parsing), `normalizeRepoUrl`, and the JSON helpers `strings()` and `optStringOrNull` (the platform's `org.json`).
- `ExtensionProfileFlags` (P2-24d): each profile's on/off and auto-update switches for installed extensions.
- `ShortDramaWords` (P2-24d): the short-drama words (`SHORT_DRAMA`, `isShortDrama`), moved unchanged from
  `sources.drama.YumeiroDrama`, which keeps both names as delegates; `ExtensionFormats.withShortDrama` reads them here.
- `RepoOrderRules` (P2-24e): the user's repository order (`ordered`, `moved`), from `ExtensionSettingsStores.kt`.
- `download/RangeResume.kt` (P2-24e, package `dev.asfakul.yumeiro.online.download`): what to do with the answer to a
  `Range: bytes=have-` request (`decide`, `Action`), from `download/DownloadWorker.kt`.
- `download/TsRuns.kt` (P2-24f, package `dev.asfakul.yumeiro.online.download`, moved whole with its private `TsTables`):
  the MPEG-TS program runs of a joined HLS download (`scan`, `unifyInPlace`), used by `SeekIndex`, `MediaMux` and
  `player.SeekRepair`.

Made public in the move (they were `internal`, and `:app` uses them): `OnlineItem.titleKey`, `OnlineLink.rank`,
`TitleDedupe.compute`; P2-24d: `ExtensionProfileFlags`, `strings()`, `optStringOrNull`; P2-24e: `RangeResume`.

Dependencies: `:core-streams-model` (api: `OnlineDrm.scheme` is a `DrmScheme`), `:core-android-l10n` (`tr`),
`kotlinx-coroutines-core` (P2-24f: `TsRuns`' `CancellationException`), and the CloudStream library compile-only without
its dependencies (`OnlineLink.raw` is an `ExtractorLink`; `:app` brings the library and its resolution rules).
The pattern holders (`OnlineModelsKt`, `TitleDedupe`, `ReleaseTags`; since P2-24d also `ExtensionFormats`,
`ExtensionModelsKt`, `ShortDramaWords`) stay listed in `:app`'s `OnlinePatternHolders`, with their `-keepnames` rules.
Their tests stay in `:app`.
