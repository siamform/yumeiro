# :core-streams-model

Responsibility: the pure-Kotlin model of network streams (no Android). Restructure P2-24b, moved unchanged from `:app`
(the stream contract in the rebuild's features/stream.md: `StreamRequest`, `Resolution`, `Sniff`, `MediaKind`,
`StreamFormat`, `DrmScheme`, `ByteSource`, with no `:app` edges; youtube, shorts, online, sources and player depend on
this, not on the stream feature).

- `DrmScheme` (package `dev.asfakul.yumeiro.stream`, unchanged, so no caller changed an import): `NONE`, `WIDEVINE`,
  `CLEARKEY`, each with its label. It is here first because the online models (`OnlineDrm.scheme`) need it before they
  leave `:app` (online contract step 1, P2-24). The rest of the model joins it with the stream slice.

The contract: `StreamRequest` saves the name (`"drm"`) and reads it back with `valueOf`, so the names never change.
`DrmSchemeGoldenTest` pins the names, their order and the labels.

Dependencies: none (Kotlin stdlib). Tests: JUnit 4.
