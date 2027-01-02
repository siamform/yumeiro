# :feature-scrobble

Responsibility: Last.fm scrobbling. The person signs in with Last.fm's desktop flow (the password never touches
Yumeiro), then what the music player plays is sent as "now playing" and scrobbled by Last.fm's rules (tracks over 30 s,
after half the track or 4 minutes). Listens made offline wait in a queue on the phone and are sent later, oldest first,
in batches of 50. Nothing is recorded in incognito or while scrobbling is off. Moved from `app/.../scrobble` in
restructure P2-19. The code, names and behaviour are unchanged.

API (package `dev.asfakul.yumeiro.scrobble`, the same as before the move):
- `LastFm`: `apiKey`, `configured`, `session`, `user`, `signedIn`, `requestToken`, `awaitSession`, `signOut`,
  `nowPlaying`, `scrobble`, `ApiException`, `MAX_BATCH`, and `Message` (the cloud-signature texts).
- `Scrobbler`: `enabled`, `pending`, `init`, `setEnabled`, `watch` (takes `Flow<Scrobbler.Now>` since the move), `flush`.
- `ScrobbleRules.kt`: `ScrobblePlay`, `TrackNames` (also used by lyrics), `ScrobbleTracker`. Pure.
- `LastFmSignature`: Last.fm's `api_sig` (MD5 by Last.fm's spec; reviewed CodeQL suppression).
- `ScrobblePatternHolders` (public since the move: `RegexWarmup` in `:app` lists it; the `-keepnames` lines stay in
  `app/proguard-pattern-holders.pro`).

Hooks, set by `app/.../scrobble/ScrobbleAppHooks.kt` early in `MTApplication.onCreate`:
- On `LastFm`: `secret`, `setSecret` (the profile's encrypted secrets, `OnlineSettings`; unset: signed out),
  `builtInKey`, `cloudHost`, `versionName` (the app's `BuildConfig`; unset: blank, so not configured), `message`
  (translated with the same string ids; unset: the English text).
- On `Scrobbler`: `incognito` (`Privacy.incognito`; unset: off).

Stored settings: `scrobble` (`enabled`, `queue`; made per profile by the app's `getSharedPreferences`), and the secrets
`lastfm_key`, `lastfm_secret`, `lastfm_session`, `lastfm_user`. Dependencies: `:core-common`, `:core-android-network`,
okhttp, coroutines. The settings card (`ui/screens/settings/PrivacyTrackingBackup.kt`) stays in `:app`.
