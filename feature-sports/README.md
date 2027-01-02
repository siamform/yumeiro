# :feature-sports

Responsibility: live scores, fixtures and match pages for Live TV → Tools → Sports (B15), from free feeds that need no
key: ESPN's public scoreboard and summary feeds, with TheSportsDB's free tier as the fallback (and next to ESPN for
volleyball and handball). Scores are shown only when a source sent one; a feed that cannot be reached gives the last
answer marked stale, or an error. Moved from `app/.../sports` in restructure P2-17. The code, names and behaviour are
unchanged, except BUG-014: the two sport names sent to TheSportsDB (American football, ice hockey) are English again in
every app language.

API (package `dev.asfakul.yumeiro.sports`, the same as before the move):
- `SportsScores`: `Sport`, `State`, `Source`, `Side`, `Match`, `Broadcast`, `League`, `Board`, `Detail` and its parts,
  `Failed`, `Reason`, `load`, `loadDetail`, `espnUrl`, `sportsDbUrl`, `detailUrl`, `parseEspn`, `parseSportsDb`,
  `parseDetail`, `merge`, `channelQuery`, `refreshEveryMs`, `ttlMs`, `MIN_GAP_MS`, `STALE_MAX_MS`.
- `SportsPicks` (several sports and days at once, saved picks) and `SportsShare` (the share text). Both pure.
- `SportsPatternHolders` (public since the move: `RegexWarmup` in `:app` lists it; its `-keepnames` line stays in
  `app/proguard-pattern-holders.pro`).

No hooks, no resources, no stored settings. Dependencies: `:core-common` (PatternHolders), `:core-android-network`
(NetworkClient), okhttp, coroutines. The screens (`ui/screens/stream/SportsScreen`, `SportsMatchSheet`) stay in `:app`.
