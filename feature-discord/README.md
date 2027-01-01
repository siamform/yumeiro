# :feature-discord

Responsibility: Discord Rich Presence (r76 DRP). It shows on the person's own Discord account what this profile is
watching, reading, listening to or browsing (the site name only). It is off until they turn it on, read the ToS notice
and sign in. It uses its own small gateway client: no SDK and no application id (owner decision). Moved from
`app/.../discord` in restructure P2-18. The code, names and behaviour are unchanged.

API (package `dev.asfakul.yumeiro.discord`, the same as before the move):
- `DiscordPresence`: `Status`, `Ui`, `ui`, `enabled`, `options`, `install`, `init`, `signedIn`, `warned`, `markWarned`,
  `setEnabled`, `setOptions`, `signIn`, `signOut`, `reconnect`, the inputs `watching`, `reading`, `browsing`, `shorts`,
  `clear`, and `PREFS`, `TOKEN`, `USER`. `gatewayUrl` is public since the move (`@VisibleForTesting`: the device test in
  `:app` sets it).
- `DiscordGateway`: HELLO, IDENTIFY, HEARTBEAT, RESUME and PRESENCE_UPDATE on OkHttp's WebSocket.
- `PresenceRules` and `TokenRules`: pure.
- `DiscordPatternHolders` (public since the move: `RegexWarmup` in `:app` lists it; the `-keepnames` line for
  `TokenRules` stays in `app/proguard-pattern-holders.pro`).

Hooks on `DiscordPresence`, set by `app/.../discord/DiscordAppHooks.kt` right before `DiscordPresence.install`:
- `secret`, `setSecret`, `initSecrets`: the profile's encrypted secrets store (`OnlineSettings`). Unset: signed out.
- `music`: the music player's state as `Listening`. Unset: no music.
- `incognito`: `Privacy.incognito`. Unset: off.

Stored settings: `discord_presence` (made per profile by the app's `getSharedPreferences`), and the secrets
`discord_token` and `discord_user` (never backed up). Dependencies: `:core-common`, `:core-android-network`,
`:core-circuit-breaker`, okhttp, coroutines, androidx.annotation (compile only). The settings screen
(`ui/screens/settings/DiscordSettings.kt`) and the screens that report what is on stay in `:app`.
