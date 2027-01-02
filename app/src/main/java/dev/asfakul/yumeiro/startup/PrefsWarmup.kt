/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.startup

import android.content.Context
import dev.asfakul.yumeiro.performance.startup.StartupPhase
import dev.asfakul.yumeiro.performance.startup.StartupRegistry

/**
 * R15 audit: the first frame reads the theme, music library, equalizer and scrobbler settings on the
 * main thread. The first `getSharedPreferences` call for a file checks the disk and every read waits
 * for the XML to be parsed, which StrictMode flagged at startup (and which costs tens of milliseconds
 * on a slow eMMC phone). Opening those files on a background thread right after a staged restore has
 * been applied means the main thread later gets the cached, already-loaded instance.
 *
 * Must run after [dev.asfakul.yumeiro.backup.PendingRestore.applyIfAny]: a restore replaces these files
 * and the framework caches the instance for the life of the process.
 *
 * Restructure P2-2: the warm-up is a set of tasks in [AppStartup]'s registry (WARM: the settings files, then
 * FIRST_FRAME: the first screen's data), which runs them after the restore on the `yu-prefs` thread, each guarded.
 */
object PrefsWarmup {
    /** Files read while the first screen is drawn. */
    val FIRST_FRAME = listOf(
        "yumeiro_tv_mode",        // TvMode, read in MainActivity.onCreate (R16 stall, run 43671209244)
        "play_counts",            // PlayCounts (Home "Most played")
        "mt_appearance",          // ThemeSettings
        "mt_player_video_prefs",  // OfflineMediaRepository: favourites, hidden folders
        "mt_player_music_prefs",  // OfflineMediaRepository: favourites, playlists, history
        "mt_player_eq_prefs",     // EqualizerManager
        "scrobble",               // Scrobbler
        "online_settings",
        "online",
        "pinned_extensions",
        "extension_order", // 22-Dec item 38: ExtensionOrder.init
        "shorts_providers", // item 84: ShortsProviders.init
        "download_settings",
        "provider_overrides",
        // Second StrictMode pass (device run 43629395323):
        "mt_streams",             // StreamRepository
        "mt_updater",             // UpdatePreferences
        "yu_opening_kinds",       // OpeningKinds
        "watch_prefs",            // AudioLanguages
        "mt_subtitle_style",      // SubtitleStyleSettings
        "mt_player",              // PlayerSettings
        "yu_last_played",         // LastPlayed
        "yumeiro_listening",      // ListeningTime
        "browser_check",          // BrowserCheck cached UA
        // R16 third StrictMode pass (device run 43683520404, api36), still read on main at start:
        "yu_nav",                 // NavPrefs
        "setup_guide",            // SetupGuide.shouldAutoShow
        "home_layout",            // HomeLayout.load
        "yt_topics",              // YtTopics.load
        "search_recent",          // RecentSearches
        "backup_meta",            // BackupMeta.takeNote
        "notify_settings",        // NotifySettings
        "permission_center",      // PermissionCenter
        "push_wake",              // PushWake
        "background_work",        // BackgroundHealth
        "yu_sort",                // MainViewModel sort orders (R16 G5)
        "discovery_state",
        "reliability_guide",      // ReliabilityGuide
        "reminders",              // Reminders
        "mt_network",             // NetworkSettings (G12 X11-2; Settings and the first request read it)
        "feature_flags",          // FeatureFlags (FF-LOAD: isOn reads the saved file, first frame included)
        // r34 item 11 (GroupR34NavLagDeviceTest run 47433528042, StrictMode): still read on main at start or on a
        // page move.
        "yu_top_nav",             // TopNavPrefs.init
        "yumix_defaults",         // YumixDefaults.init
        "yt_library",             // r36 B7 YtSubs/YtPlaylists (YouTube page; was read on main, TV run 47600102470)
        "yumix_deck",             // r36 YumixDeckPrefs.init (Yumix home's card switches; was read on main, TV run 47597134914)
        "yumeiro_catalog",        // YumeiroHub.seedDefault
        "activity_log",           // ActivityLog (Library's activity card, first Library visit)
        "_profile_pass",          // Profiles.consumePass (ProfileSession.decide, MainActivity.onCreate)
        "shelf_layout", // r75 ShelfLayout.init (Library / Reading grid; read on main, GroupR34NavLag run 51835276503)
    )

    /** Files opened under the profile's name ([dev.asfakul.yumeiro.profiles.Profiles.prefsName]) that are not in
     *  SCOPED_PREFS (the backup's per-profile list). Startup audit I-2: the one list in [dev.asfakul.yumeiro.profiles.ProfilePrefs]. */
    val PER_PROFILE_TOO: Set<String> get() = dev.asfakul.yumeiro.profiles.ProfilePrefs.PER_PROFILE_TOO

    /**
     * BUG-006: per-profile files whose reader falls back to the plain (main profile's) file while the profile has
     * not changed its own (NavPrefs.prefs). In another profile both names are warmed.
     */
    val ALSO_PLAIN = setOf("yu_nav")

    /** The preference file names [start] warms, in order, for the open profile. */
    internal fun names(app: Context): List<String> = FIRST_FRAME.flatMap { n ->
        val scoped = n in dev.asfakul.yumeiro.profiles.Profiles.SCOPED_PREFS || n in PER_PROFILE_TOO
        val name = if (scoped) dev.asfakul.yumeiro.profiles.Profiles.prefsName(app, n) else n
        if (name != n && n in ALSO_PLAIN) listOf(name, n) else listOf(name)
    }

    /** The warm-up thread's name (tests join it by this name). */
    const val THREAD = "yu-prefs"

    /** P2-2: the WARM task's name. */
    const val WARM_FILES = "prefs.files"

    /** P2-2: registers the warm-up in [tasks], in the order the old thread ran it. Each task is guarded by the registry. */
    internal fun register(tasks: StartupRegistry<Context>) {
        tasks.register(StartupPhase.WARM, WARM_FILES) { app ->
            // filesDir is cached by the context after the first call (a stat/mkdir on disk).
            runCatching { app.filesDir }
            // getSharedPreferences() starts each file's load on its own thread, so asking for all
            // of them first loads them side by side; the main thread then finds most ready instead
            // of waiting for a file far down a one-by-one list (R16: 3rd entry still read on main).
            // B19 (GH-47): files kept per profile are warmed under the open profile's name.
            val all = (runCatching { names(app) }.getOrNull() ?: FIRST_FRAME).mapNotNull { name ->
                runCatching { app.getSharedPreferences(name, Context.MODE_PRIVATE) }.getOrNull()
            }
            // contains() waits for the load, so any parse cost lands here, not on the main thread.
            for (p in all) runCatching { p.contains("") }
        }
        fun firstFrame(name: String, task: (Context) -> Unit) = tasks.register(StartupPhase.FIRST_FRAME, name, task)
        // FF-LOAD: the flag map is built here so the first isOn on the main thread finds it ready.
        firstFrame("FeatureFlags.warm") { app -> dev.asfakul.yumeiro.FeatureFlags.warm(app) }
        // The inbox JSON file is read when Home draws its bell badge.
        firstFrame("notify.Inbox.ensureLoaded") { app -> dev.asfakul.yumeiro.notify.Inbox.ensureLoaded(app) }
        // Issue #79: own posters / banners are known before the Library draws (no flash of the source's art).
        firstFrame("library.TitleArt.warm") { app -> dev.asfakul.yumeiro.library.TitleArt.warm(app) }
        // r34 item 11: the Library's activity card decoded this list on main during the move to Library.
        firstFrame("stats.ActivityLog.ensureLoaded") { app -> dev.asfakul.yumeiro.stats.ActivityLog.ensureLoaded(app) }
        // R35b item 3: tracker tokens are opened through the Keystore (~150 ms each) here, not while Tracking draws.
        firstFrame("online.OnlineSettings.warmSecrets") { app -> dev.asfakul.yumeiro.online.OnlineSettings.warmSecrets(app) }
        // Startup audit I-1: FINAL-47's WhatsNew.postOnce is no longer called here. Its shouldPost is true only for
        // 1.9./2.0./2.1. versions, so since 2.2 it only cost a getPackageInfo call on every start.
        // R16 (stress 43687396407 StrictMode): the page backdrop checks its photo file, Home
        // reads the bookmarks and downloads JSON files; all three ran on main at first draw.
        firstFrame("ui.theme.BackdropSettings.init") { app -> dev.asfakul.yumeiro.ui.theme.BackdropSettings.init(app) }
        firstFrame("online.OnlineBookmarks.ensureLoaded") { app -> dev.asfakul.yumeiro.online.OnlineBookmarks.ensureLoaded(app) }
        firstFrame("online.download.OnlineDownloads.ensureLoaded") { app -> dev.asfakul.yumeiro.online.download.OnlineDownloads.ensureLoaded(app) }
        firstFrame("network.NetworkSettings.init") { app -> dev.asfakul.yumeiro.network.NetworkSettings.init(app) }
        // G12 X2-2: Home's setup checklist asks for the media and notification permission;
        // the first binder call in a process is uncached, so make it here, not in composition.
        firstFrame("ui.screens.extras.PermissionCenter.readSetupPerms") { app -> dev.asfakul.yumeiro.ui.screens.extras.PermissionCenter.readSetupPerms(app) }
        // Loading the FFmpeg native libraries reads the APK; do it here, not when the first player is built.
        firstFrame("stream.YumeiroRenderersFactory.ffmpegAvailable") { dev.asfakul.yumeiro.stream.YumeiroRenderersFactory.ffmpegAvailable }
    }

    /** Starts the warm-up on the [THREAD] thread, after the staged restore, once per process ([AppStartup.startWarmup]). */
    fun start(context: Context) {
        AppStartup.startWarmup(context)
    }
}
