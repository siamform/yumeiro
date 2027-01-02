# :core-android-online-model

Responsibility: the online models the screens and the online engine share (no extension objects in screens). Restructure
P2-24c, online contract step 1 (the rebuild's features/online.md), moved unchanged from `:app` in the same package
`dev.asfakul.yumeiro.online`, so no caller changed an import.

- `OnlineModels.kt`: `OnlineKind`, `OnlineItem`, `OnlineRow`, `OnlinePage`, `OnlineEpisode`, `OnlineSeason`,
  `OnlineDetail`, `OnlineCast`, `OnlineNextAiring`, `OnlineLink`, `OnlineSubtitle`, `SkipKind`, `OnlineDrm`, `LinkEvent`
  (split out of `OnlineRepository.kt` in P2-24a).
- `TitleDedupe`: a title's identity across extensions (DEDUP-1): `key`, `compute`, `Seen`, `combine`,
  `acrossExtensions`, `exploreCandidates`, `Cache`.
- `ReleaseTags`: the poster tags (language, release source, resolution, kind) and their 2 labels (`hc_hdrip`,
  `dual_audio`, in this module's res, every language they had in `:app`).

Made public in the move (they were `internal`, and `:app` uses them): `OnlineItem.titleKey`, `OnlineLink.rank`,
`TitleDedupe.compute`.

Dependencies: `:core-streams-model` (api: `OnlineDrm.scheme` is a `DrmScheme`), `:core-android-l10n` (`tr`), and the
CloudStream library compile-only without its dependencies (`OnlineLink.raw` is an `ExtractorLink`; `:app` brings the
library and its resolution rules). The pattern holders (`OnlineModelsKt`, `TitleDedupe`, `ReleaseTags`) stay listed in
`:app`'s `OnlinePatternHolders`, with their `-keepnames` rules. Their tests stay in `:app`.
