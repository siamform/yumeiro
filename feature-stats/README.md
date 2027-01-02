# :feature-stats

Responsibility: the profile statistics (F-17). `ActivityLog` keeps one row per day (listening time, watching time and
plays per kind, at most about a year) in the open profile's `activity_log` file. `StatsMath` turns the rows into totals,
streaks and milestones. Moved from `app/.../stats` in restructure P2-12. The code, names and behaviour are unchanged.

API (package `dev.asfakul.yumeiro.stats`, the same as before the move):
- `ActivityLog`: `days` (a `StateFlow`), `today`, `ensureLoaded`, `addTime`, `addPlay`, `flush`, `clear`,
  `VideoClock` (`playing`, `stop`; the shared video player's watching time), and the two hooks `prefsName` and `paused`.
- `StatsMath`: `Kind`, `Day`, `Streaks`, `Totals`, `Milestone`, `level` / `levelOf`, `streaks`, `addTime` / `addPlay`,
  `totals`, `gridStart`, `milestones`, `encode` / `decode`, `duration`. The one word in `milestones` is this module's
  string `first_day_with_yumeiro`, in every app language, moved from `app/src/main/res` as it was.

Hooks set by `MTApplication.onCreate` before the start-up warm-up: `prefsName` = `Profiles.prefsName` (per profile),
`paused` = incognito on or the `PROFILE_STATS` flag off. Both are read on every call. Until they are set nothing is
recorded (privacy-safe default).

Callers in `:app`: `ListeningTime`, `PlaybackSession`, `PlayCounts`, `MediaRepository`, `PrefsWarmup`, `StatsScreen`,
and the device test `ReleaseFeaturesDeviceTest`. `Profiles`, `PrefSections` and `PrefsWarmup` still name the
`activity_log` file.

Dependencies: `:core-android-l10n` (`tr`), coroutines.

Tests: `F17StatsTest` (plain JUnit, moved from `:app`) and `ActivityLogHooksTest` (Robolectric), run by CI as
`:feature-stats:testDebugUnitTest`. The app's side: `StatsWiringTest` in `:app`.
