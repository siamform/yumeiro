# :core-android-streams-model

Responsibility: the stream models the player, the resolver, the playlists and the screens share. Restructure P2-25c,
stream contract step 1 (the rebuild's features/stream.md), moved unchanged from `:app` in the same package
`dev.asfakul.yumeiro.stream`, so no caller changed an import.

- `StreamModels.kt`: `StreamFormat` (with its media3 mime type), `UserAgentPreset`, `StreamSubtitle`, `StreamAudio`,
  `StreamRequest` (a stream and its headers, DRM, tracks and playlist metadata), `parseHeaderLines`, `detectFormat`,
  `looksLikeM3uPlaylist`, `guessTitle`, `magnetName`.
- `SniffModels.kt` (split out of `StreamSniffer.kt` in P2-25a): `MediaKind`, `Sniff` (what a probe found).
- `Resolution.kt` (split out of `StreamResolver.kt` in P2-25a): `Resolution` (what a link resolved to).
- Their 14 labels (`hls_m3u8`, `dash_mpd`, `smooth_streaming`, `progressive_mp4_ts_mkv`, `chrome_android`,
  `chrome_desktop`, `safari_iphone`, `network_stream`, `hls_stream`, `mpeg_dash_stream`, `iptv_channel_list`,
  `video_file_stream`, `audio_file_stream`, `web_page`), in this module's res, every language they had in `:app`.
  `:app` names this module's R in full where it shows `network_stream` or `hls_stream` itself.

Made public in the move (it was `internal`, and `:app`'s `MagnetTitleTest` uses it): `magnetName`.

Dependencies: `:core-streams-model` (api: `StreamRequest.drmScheme` is a `DrmScheme`; `ByteSource` is there too),
`:core-android-l10n` (`tr`), and `media3-common` (`MimeTypes`; `:app` already resolves the same version through
`media3-exoplayer`). `android.net.Uri` and `org.json` come from the platform.
Their tests stay in `:app`.
