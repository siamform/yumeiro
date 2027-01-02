# :core-streams-model

Responsibility: the pure-Kotlin model of network streams (no Android). Restructure P2-24b, moved unchanged from `:app`
(the stream contract in the rebuild's features/stream.md: `StreamRequest`, `Resolution`, `Sniff`, `MediaKind`,
`StreamFormat`, `DrmScheme`, `ByteSource`, with no `:app` edges; youtube, shorts, online, sources and player depend on
this, not on the stream feature).

- `DrmScheme` (package `dev.asfakul.yumeiro.stream`, unchanged, so no caller changed an import): `NONE`, `WIDEVINE`,
  `CLEARKEY`, each with its label. It is here first because the online models (`OnlineDrm.scheme`) need it before they
  leave `:app` (online contract step 1, P2-24).
- `ByteSource` (P2-25b, package `dev.asfakul.yumeiro.stream.local`, unchanged): bytes that are still arriving (a
  Telegram file, a torrent's pieces, a cloud file's parts) for the local stream server: `length`, `mimeType`, `read`,
  `release`, `begin`. Implemented in `:app` by `TdFileSource`, `TorrentSource` and `CloudStream`'s `Parts`, `Decrypt` and
  `Local`.
- `RetryAfter` (P2-27b, package `dev.asfakul.yumeiro.stream`, unchanged; P2-27a split it out of `StreamProbe.kt`): the
  `Retry-After` header as a delay in seconds (seconds or an HTTP date, RFC 9110 §10.2.3). `StreamProbe` and the player's
  `ErrorFacts` read it, so the player engine module (player contract step 1) can use it without `:app`.

The rest of the stream model (`StreamRequest`, `Resolution`, `Sniff`, `MediaKind`, `StreamFormat`) uses Android's `Uri`,
`org.json`, media3 and strings, so it goes to `:core-android-streams-model` (rebuild features/stream.md, plan of
2027-01-02 16:14), not here.

The contract: `StreamRequest` saves the name (`"drm"`) and reads it back with `valueOf`, so the names never change.
`DrmSchemeGoldenTest` pins the names, their order and the labels.

Dependencies: none (Kotlin stdlib). Tests: JUnit 4.
