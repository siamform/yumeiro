/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import dev.asfakul.yumeiro.ui.image.VideoThumbnailFetcher

class MTApplication : Application(), ImageLoaderFactory {
    /**
     * ST-20: extensions keep the application context (`context.applicationContext`) for their
     * settings, so the guard sits here, where every lookup ends (the Activity hands its own lookups
     * here too, X2-3). Device run 43825449454 (api33-lowram): `DonationManager.recordShown` still
     * committed on main with the guard only on the Activity. Yumeiro's own files come back unwrapped.
     */
    override fun getSharedPreferences(name: String?, mode: Int): android.content.SharedPreferences =
        dev.asfakul.yumeiro.online.ExtensionPrefs.wrapIfExtension(name,
            // r41 item 57: personal settings files are the open profile's own (ProfilePrefs).
            dev.asfakul.yumeiro.profiles.ProfilePrefs.open(this, name, mode) { n, m -> super.getSharedPreferences(n, m) },
            MTApplication::class.java.classLoader!!)

    override fun onCreate() {
        super.onCreate()
        // The helper process that restarts the app after a restore does nothing else.
        if (dev.asfakul.yumeiro.backup.Restart.isRestartProcess(this)) return
        // Restructure P2-21a: the theme's three app hooks (ui/theme/ThemeHooks.kt), first of all, so the TV app's
        // standard corners and text hold from the first UiScale read, the palette loads the provider-logo settings as
        // before, and a failed backdrop photo import still lands in Crash reports.
        dev.asfakul.yumeiro.ui.theme.ThemeHooks.isTvEdition = { dev.asfakul.yumeiro.Edition.isTv }
        dev.asfakul.yumeiro.ui.theme.ThemeHooks.onPaletteInit = { c -> dev.asfakul.yumeiro.ui.components.ProviderLogoSettings.load(c) }
        dev.asfakul.yumeiro.ui.theme.ThemeHooks.nonFatal = { where, error -> dev.asfakul.yumeiro.diagnostics.CrashLog.nonFatal(where, error) }
        // Restructure P2-22a: motion's two app hooks (ui/motion/MotionHooks.kt), with the theme's.
        dev.asfakul.yumeiro.ui.motion.MotionHooks.isHot = { dev.asfakul.yumeiro.player.HeatGuard.level.value != dev.asfakul.yumeiro.player.HeatGuard.Level.COOL }
        dev.asfakul.yumeiro.ui.motion.MotionHooks.isDebugBuild = { dev.asfakul.yumeiro.BuildConfig.DEBUG }
        // Restructure P2-23c-1: the sheet's two app hooks (ui/components/SheetHooks.kt): r48's extension cards wait
        // while a sheet is open.
        dev.asfakul.yumeiro.ui.components.SheetHooks.onOpened = { dev.asfakul.yumeiro.online.ExtensionPopups.sheetOpened() }
        dev.asfakul.yumeiro.ui.components.SheetHooks.onClosed = { dev.asfakul.yumeiro.online.ExtensionPopups.sheetClosed() }
        // Restructure P2-10c: DiagLog is in :core-android-diagnostics; a logged error still counts against its feature's
        // health (22-Dec item 72 B). First of all, so errors of the restore below count; earlier ones waited in DiagLog.
        // A lambda, not FeatureContainment::noteError, so FeatureContainment still starts on its first error, as before.
        dev.asfakul.yumeiro.diagnostics.DiagLog.setErrorSink { where, error, at -> dev.asfakul.yumeiro.diagnostics.FeatureContainment.noteError(where, error, at) }
        // Restructure P2-8: SafeJsonFile is in :core-storage (pure Kotlin); its notes go to both logs, as before, set
        // before the restore below or any store reads a file.
        dev.asfakul.yumeiro.data.SafeJsonFile.logger = dev.asfakul.yumeiro.data.SafeJsonFileLog::write
        // Round 12: a staged restore / reset is applied before anything reads a setting or file.
        // Restructure P2-2: the RESTORE phase of the start-up registry (startup/AppStartup.kt), first of all.
        dev.asfakul.yumeiro.startup.AppStartup.restore(this)
        // Restructure Phase 1 (rebuild ADR-0001): the DI graph; features register into it as they move (P2-11b: the widget).
        dev.asfakul.yumeiro.di.AppGraph.start(this)
        // R28-33: the open profile's own web sign-ins; must run before anything creates a WebView.
        dev.asfakul.yumeiro.profiles.ProfileWebView.apply(this)
        // r76 item 73: WebView's UI-thread start-up in short tasks where the provider supports it (also before any WebView).
        dev.asfakul.yumeiro.online.web.WebViewWarmup.configure(this)
        // Restructure P2-5: :core-android-l10n restarts the app through :app's restart (a language change, see AppLanguage).
        dev.asfakul.yumeiro.l10n.AppLanguage.restarter = dev.asfakul.yumeiro.backup.Restart::now
        // F19: text made outside screens (messages, labels, notifications) in the picked language from the start.
        dev.asfakul.yumeiro.l10n.Tr.startProcess(dev.asfakul.yumeiro.l10n.AppLanguage.wrap(this), dev.asfakul.yumeiro.l10n.AppLanguage.saved(this))
        // Restructure P2-9b: :core-network's DNS choices show the app's translations, made once like the labels before,
        // and its bypass note goes to the system log as before.
        dev.asfakul.yumeiro.network.DnsText.active = dev.asfakul.yumeiro.network.DnsTextTr
        dev.asfakul.yumeiro.network.DnsEnvironment.log = { tag, line -> android.util.Log.i(tag, line) }
        // FF-LOAD: flags read without a context load the saved file (not the defaults); no disk read here.
        FeatureFlags.attach(this)
        // Restructure P2-12: ActivityLog is in :feature-stats; the open profile's file and "may it record" come from the
        // app, set before the warm-up below can load the log and before anything can play. Both read on every call.
        dev.asfakul.yumeiro.stats.ActivityLog.prefsName = { c, name -> dev.asfakul.yumeiro.profiles.Profiles.prefsName(c, name) }
        dev.asfakul.yumeiro.stats.ActivityLog.paused = { c ->
            dev.asfakul.yumeiro.security.Privacy.incognito.value || !FeatureFlags.on(c, FeatureFlags.Flag.PROFILE_STATS)
        }
        // Restructure P2-13: CastSupport is in :feature-cast; subtitles it converts for the TV are decoded by the app's
        // code-page detection, as before the move. Set before any screen (only the online player casts).
        dev.asfakul.yumeiro.cast.CastSupport.decodeText = { bytes -> dev.asfakul.yumeiro.online.subtitles.SubtitleArchive.decode(bytes) }
        // Restructure P2-14: the shortener walk is in :feature-adchain; the app's one ad list and its file hosts decide,
        // as before the move. Set before any link can resolve (unwired, the walk refuses every address).
        dev.asfakul.yumeiro.adchain.AdChainDestinations.isAd = { url -> dev.asfakul.yumeiro.online.web.AdFilter.isAd(url) }
        dev.asfakul.yumeiro.adchain.AdChainDestinations.isFileLink = { url ->
            when (dev.asfakul.yumeiro.stream.LinkHosts.classify(url)) {
                is dev.asfakul.yumeiro.stream.LinkHosts.Direct, is dev.asfakul.yumeiro.stream.LinkHosts.Browser,
                is dev.asfakul.yumeiro.stream.LinkHosts.TelegramPost -> true
                else -> false
            }
        }
        // Restructure P2-16: WatchTogether is in :feature-watch-together; what this phone plays, opening the room's title,
        // the error message and the room server are the app's, as before the move. Set before any screen can open a room.
        dev.asfakul.yumeiro.watch.WatchTogether.nowPlaying = {
            dev.asfakul.yumeiro.online.OnlineSession.state.value?.let { s ->
                dev.asfakul.yumeiro.watch.WatchTogether.Now(api = s.api, url = s.detail.url, version = s.version, index = s.index, title = s.title)
            }
        }
        dev.asfakul.yumeiro.watch.WatchTogether.openTitle = open@{ context, room, onFound, targetAt ->
            val api = dev.asfakul.yumeiro.online.ExtensionManager.provider(room.api) ?: return@open dev.asfakul.yumeiro.watch.WatchTogether.Open.NO_SOURCE
            onFound()
            val detail = runCatching { dev.asfakul.yumeiro.online.OnlineRepository.load(api, room.url) }
                .getOrElse { return@open dev.asfakul.yumeiro.watch.WatchTogether.Open.FAILED }
            val target = targetAt()
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                dev.asfakul.yumeiro.online.OnlineSession.play(context, detail,
                    room.version.ifBlank { dev.asfakul.yumeiro.online.OnlineSession.defaultVersion(detail.versions) }, room.index, target)
            }
            dev.asfakul.yumeiro.watch.WatchTogether.Open.OPENED
        }
        dev.asfakul.yumeiro.watch.WatchTogether.showError = { context, text -> dev.asfakul.yumeiro.ui.components.AppMessages.error(context, text) }
        dev.asfakul.yumeiro.watch.WatchTogether.cloudHost = dev.asfakul.yumeiro.BuildConfig.CLOUD_HOST
        // r44 N9: streamed Telegram video a closed or killed app left behind is deleted before Telegram opens.
        dev.asfakul.yumeiro.online.telegram.td.TgAccounts.purgeLeftovers(this)
        // Restructure P2-9c: NetworkSettings is in :core-android-network; its two kill switches read the app's flags,
        // set before attach and before any screen, warm-up or resolver can load the settings.
        dev.asfakul.yumeiro.network.NetworkSettings.dnsFallbackFlag = { FeatureFlags.on(it, FeatureFlags.Flag.DNS_FALLBACK) }
        dev.asfakul.yumeiro.network.NetworkSettings.cloudflareDefaultFlag = { FeatureFlags.on(it, FeatureFlags.Flag.CLOUDFLARE_DEFAULT_DNS) }
        // Restructure P2-9d-2c: AppProxy is in :core-android-network; its two kill switches and its error words come
        // from the app, set with the other network hooks, before any client is built or the proxy settings can load.
        dev.asfakul.yumeiro.network.AppProxy.proxyFlag = { FeatureFlags.on(it, FeatureFlags.Flag.APP_PROXY) }
        dev.asfakul.yumeiro.network.AppProxy.reachFirstFlag = { FeatureFlags.isOn(FeatureFlags.Flag.PROXY_REACH_FIRST) }
        dev.asfakul.yumeiro.network.AppProxy.friendlyError = { e, fallback -> dev.asfakul.yumeiro.online.OnlineErrors.friendly(e, fallback) }
        // Restructure P2-9d-2b: TmdbKey is in :core-network; the person's own key and the Yumeiro Cloud hosts come
        // from the app, set before the network settings attach and before any client is built. The key is read on
        // every call, as before.
        dev.asfakul.yumeiro.network.TmdbKey.savedKey = { dev.asfakul.yumeiro.online.OnlineSettings.tmdbKey.value }
        dev.asfakul.yumeiro.network.TmdbKey.cloudHosts = setOf(dev.asfakul.yumeiro.BuildConfig.CLOUD_HOST, dev.asfakul.yumeiro.BuildConfig.CLOUD_HUB_FALLBACK)
        // G12 X11-2: the first network request loads the user's DNS settings (not the defaults).
        dev.asfakul.yumeiro.network.NetworkSettings.attach(this)
        // r58 item 33: Conscrypt first among the TLS providers (Android 7–9 by default) before any client is built.
        dev.asfakul.yumeiro.network.ModernTls.install(this)
        // NBUG-13 (ADR-045): proxy settings load with the first request; WebView set-up only when it is on, at idle.
        dev.asfakul.yumeiro.network.AppProxy.attach(this)
        runCatching { dev.asfakul.yumeiro.network.AppProxy.applyWhenIdle(this) }
        // R15: load the settings files the first screen reads, off the main thread (P2-2: the WARM and FIRST_FRAME phases).
        dev.asfakul.yumeiro.startup.PrefsWarmup.start(this)
        // Round 2: crash reports are written to the phone (Settings → Crash reports) before anything else can fail.
        runCatching { dev.asfakul.yumeiro.diagnostics.CrashLog.install(this) }
        // r48 item 30: the categorized diagnostics log (Settings → Crash reports → Diagnostics log).
        runCatching { dev.asfakul.yumeiro.diagnostics.DiagLog.install(this); dev.asfakul.yumeiro.diagnostics.DiagLife.install(this) }
        // Restructure P2-7: DataCache is in :core-android-storage; it gets the two :app facts it used through hooks.
        dev.asfakul.yumeiro.cache.DataCache.isLowEnd = { DeviceClass.lowEnd }
        // ST-02 / ERR-018: clearCookies takes the context now (it also cleans the stream history's cookies).
        dev.asfakul.yumeiro.cache.DataCache.cookieClearer = { dev.asfakul.yumeiro.backup.ResetCenter.clearCookies(this) }
        dev.asfakul.yumeiro.cache.DataCache.init(this)
        dev.asfakul.yumeiro.online.download.OfflineMeta.init(this)
        DeviceClass.init(this)
        // Must come first: a crashing extension must never take the whole app down.
        dev.asfakul.yumeiro.online.ExtensionGuard.install()
        // FINAL-17 (ADR-049): a full disk inside WorkManager's own threads no longer takes the app down.
        dev.asfakul.yumeiro.diagnostics.DiskFullGuard.install()
        dev.asfakul.yumeiro.security.Privacy.load(this)
        // BUG-005: the widget follows controls changed before this start (a profile switch restarts the app). Right
        // after Privacy.load, never from the warm-up thread, which may run before it (the widget would read "not hidden").
        dev.asfakul.yumeiro.widget.ContinueWidget.attach(this, dev.asfakul.yumeiro.di.AppGraph.events)
        // r76 DRP: Discord Rich Presence loads its settings off the main thread; nothing connects unless it is on.
        // P2-18: its app parts (secrets, music, incognito) are hooks, set first so DiscordPresence.init sees them.
        dev.asfakul.yumeiro.discord.DiscordAppHooks.install()
        dev.asfakul.yumeiro.discord.DiscordPresence.install(this)
        // P2-19: Last.fm's app parts (secrets, build keys, messages, incognito) are hooks on :feature-scrobble.
        dev.asfakul.yumeiro.scrobble.ScrobbleAppHooks.install()
        // Foreground/background tracking for seamless (Messenger-style) background updates.
        dev.asfakul.yumeiro.update.AppVisibility.install(this)
        // Round 2: thermal status + battery saver slow polling and extension work down.
        runCatching { dev.asfakul.yumeiro.player.HeatGuard.install(this) }
        // Per-host header profiles that unlocked refused (HTTP 403) streams before.
        runCatching { dev.asfakul.yumeiro.online.AccessLadder.attach(this) }
        // YouTube / YouTube Music (no login): NewPipe init + fresh-link refresher for 403/expiry.
        runCatching { dev.asfakul.yumeiro.youtube.YouTubePlayback.install(this) }
        // r73 item 57: a paired TV listens for its phone; a paired phone sends its extensions when they change.
        runCatching { dev.asfakul.yumeiro.sync.TvSyncLink.start(this) }
        // F-02 / F-03 (ADR-042): fresh-link refreshers for Telegram posts and TeraBox / DiskWala pages (no I/O here).
        runCatching { dev.asfakul.yumeiro.online.telegram.TelegramPlayback.install(this) }
        runCatching { dev.asfakul.yumeiro.stream.CloudRecapture.install(this) }
        // B-29: TeraBox's API reuses the sign-in the user made in the web view (read lazily, off the main thread).
        dev.asfakul.yumeiro.stream.TeraBoxApi.canPlayAv1 = {
            runCatching {
                android.media.MediaCodecList(android.media.MediaCodecList.ALL_CODECS).codecInfos
                    .any { !it.isEncoder && it.supportedTypes.any { t -> t.equals("video/av01", true) } }
            }.getOrDefault(false)
        }
        dev.asfakul.yumeiro.stream.TeraBoxApi.cookieSource = { url -> runCatching { android.webkit.CookieManager.getInstance().getCookie(url) }.getOrNull() }
        // DW-BOT-1: DiskWala shares open through a Telegram downloader bot once an account is signed in (read when a link resolves, off the main thread).
        dev.asfakul.yumeiro.stream.StreamResolver.telegramSignedIn = {
            runCatching { dev.asfakul.yumeiro.FeatureFlags.on(this, dev.asfakul.yumeiro.FeatureFlags.Flag.TELEGRAM_LOGIN) && dev.asfakul.yumeiro.online.telegram.td.TgAccounts.signedInHint(this) }.getOrDefault(false)
        }
        runCatching { dev.asfakul.yumeiro.notify.AppNotifier.ensureChannels(this) }
        runCatching { dev.asfakul.yumeiro.network.Connectivity.start(this) }
        runCatching { dev.asfakul.yumeiro.player.AudioQuality.init(this) }
        runCatching { dev.asfakul.yumeiro.player.VideoPrefs.init(this) }
        runCatching { dev.asfakul.yumeiro.online.meta.TitlePagePrefs.init(this) }
        runCatching { dev.asfakul.yumeiro.online.StreamPrefs.init(this) }
        runCatching { dev.asfakul.yumeiro.player.VideoAgent.init(this) }
        runCatching { dev.asfakul.yumeiro.player.Anime4kV2.init(this) }
        runCatching { dev.asfakul.yumeiro.player.VisualLook.init(this) }
        runCatching { dev.asfakul.yumeiro.player.PictureLook.init(this) }
        runCatching { dev.asfakul.yumeiro.stream.TorrentSettings.init(this) }
        // R15: memory / thread breadcrumbs for crash reports, StrictMode in debug builds.
        runCatching { dev.asfakul.yumeiro.diagnostics.MemoryWatch.install(this) }
        runCatching { dev.asfakul.yumeiro.diagnostics.DevStrictMode.install() }
        // R15: everything below touches disk, Firebase or WorkManager and used to run on the main
        // thread before the first frame. None of it is needed to draw the first screen.
        Thread({
            val app = this
            // r76 gate: load the time-zone rules here; on the Android 7 TV build (desugared java.time) the first
            // LocalDate.now() / ZoneId.systemDefault() otherwise reads the zone database on the main thread.
            runCatching { java.time.ZoneId.systemDefault().rules.getOffset(java.time.Instant.now()) }
            // Precompile the big pattern tables (release tags, audio languages, source facts, Yumix
            // feed rules) here so the first list that shows a card never compiles them on the main thread.
            runCatching { dev.asfakul.yumeiro.text.RegexWarmup.run() }
            // B20 S6: translated-subtitle folders older than 48 h (unless it is the episode to resume) and over 30 MB.
            runCatching {
                dev.asfakul.yumeiro.online.OnlineHistory.ensureLoaded(app)
                dev.asfakul.yumeiro.subtitles.translate.SubtitleTemp.sweep(app) { api, data ->
                    dev.asfakul.yumeiro.online.OnlineHistory.progressOf(api, data)?.let { p -> p.durationMs <= 0 || p.positionMs < p.durationMs * 0.92 } ?: false
                }
            }
            // r77: the mpv crash marker + exit record and the Shorts picks are read here, not on main when the first
            // video or the Shorts page opens (StrictMode DiskRead in run 51985829216, api33-lowram).
            runCatching { dev.asfakul.yumeiro.player.mpv.MpvCrashGuard.warm(app) }
            runCatching {
                dev.asfakul.yumeiro.shorts.ShortsProviders.init(app)
                dev.asfakul.yumeiro.shorts.ShortsSettings.init(app)
                dev.asfakul.yumeiro.shorts.RestShortsProviders.init(app)
            }
            // E4: measured extension speeds (prefs read, so here and not on main).
            runCatching { dev.asfakul.yumeiro.online.ExtensionSpeed.init(app) }
            runCatching { dev.asfakul.yumeiro.online.SourceStatusLog.init(app) } // 22-Dec item 67
            runCatching { dev.asfakul.yumeiro.online.ExtensionPopupRules.init(app) } // 22-Dec item 65 B
            runCatching { dev.asfakul.yumeiro.online.SiteRules.init(app) } // 22-Dec item 65 A
            // FIND-2: remembered title → source matches (prefs read).
            runCatching { dev.asfakul.yumeiro.sources.hub.SourceFinder2.init(app) }
            // TRACK-2: Tracking V2 switch and its queue file (disk read, so here and not on main).
            runCatching { dev.asfakul.yumeiro.tracking.v2.TrackV2.init(app) }
            // ADCHAIN-2: the page browser's ad-filter / short-link switches (prefs read, so here and not on main).
            runCatching { dev.asfakul.yumeiro.online.web.BrowserFilters.start(app) }
            // R16 (ST-7): build the source-menu icons (Material vectors, the Yumix logo) here, not in
            // the first composition on main. Icon getters cache what they build; a race only builds twice.
            runCatching {
                dev.asfakul.yumeiro.ui.screens.online.videoSourceOptions(0, 0, true)
                dev.asfakul.yumeiro.ui.screens.music.musicSourceOptions(0, true)
            }
            // Background work for online videos: new-episode checks and unfinished downloads.
            runCatching { dev.asfakul.yumeiro.online.NewEpisodesWorker.schedule(app) }
            // Feed (new extensions / playlists / news) and occasional suggestions (each switchable in Settings).
            runCatching { dev.asfakul.yumeiro.notify.DiscoveryWorker.schedule(app) }
            // r48 item 28: Upcoming reminders survive restarts (WorkManager keeps the wake; this re-plans it).
            runCatching { dev.asfakul.yumeiro.online.upcoming.ReleaseReminders.schedule(app) }
            // Instant notices (FCM): set up Firebase from BuildConfig and sync registration/topics in the background.
            runCatching { dev.asfakul.yumeiro.notify.FcmPush.start(app) }
            runCatching { dev.asfakul.yumeiro.online.download.OnlineDownloads.resumeQueued(app) }
            runCatching {
                dev.asfakul.yumeiro.online.download.OnlineDownloads.cleanup(app)
                dev.asfakul.yumeiro.online.download.OnlineDownloads.scheduleCleanup(app)
                // r46 Q2: Permanent downloads made before r46 show in the gallery too (own thread, off startup).
                dev.asfakul.yumeiro.online.download.OnlineDownloads.phoneCopies(app)
            }
            runCatching { dev.asfakul.yumeiro.backup.AutoBackupWorker.schedule(app) }
            // Time limits for saved pages and website cookies.
            runCatching { dev.asfakul.yumeiro.cache.DataCache.runJanitor(app) }
            // B23: the Anticipation Engine's 7-day cleanup (its own file only; never downloads, history or bookmarks).
            runCatching { dev.asfakul.yumeiro.online.anticipation.PrepStore.cleanup(app) }
            // B20: read the open profile's taste store here (library hooks call it on main), importing what the
            // profile already watched and read the first time.
            runCatching { dev.asfakul.yumeiro.intel.TasteImport.ensure(app) }
        }, "yu-startup").apply { priority = Thread.NORM_PRIORITY - 1 }.start()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        runCatching { dev.asfakul.yumeiro.diagnostics.MemoryWatch.onTrim(this, level) }
        if (level == android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW || level == android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL)
            runCatching { dev.asfakul.yumeiro.diagnostics.DiagLog.log(dev.asfakul.yumeiro.diagnostics.DiagLog.Cat.PERFORMANCE, "memory", "Android asked to free memory while in use (level $level)", key = "trim$level") }
        // A closed player kept for its short reopen grace goes at once when memory is tight.
        if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) runCatching { dev.asfakul.yumeiro.player.PlaybackSession.releaseIfDetached() }
        // E4 part 2: background feed work steps back to one job for a minute when memory is short (FeedThrottle).
        // FE-T1: only when the trim is backed by a real shortage (FeedThrottle.confirmed).
        runCatching { dev.asfakul.yumeiro.online.FeedThrottle.onTrim(this, level) }
        // r63: decoded manga pages go back too (r62 manga lane; kept a quarter when only the UI is hidden).
        runCatching { dev.asfakul.yumeiro.ui.screens.manga.trimMangaPages(level) }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        runCatching { dev.asfakul.yumeiro.diagnostics.MemoryWatch.onTrim(this, android.content.ComponentCallbacks2.TRIM_MEMORY_COMPLETE) }
        // AR-04: wrapped like every other memory hook, so a failing hook never crashes a low-memory call.
        runCatching { dev.asfakul.yumeiro.online.FeedThrottle.memoryLow() }
    }

    override fun newImageLoader(): ImageLoader = ImageLoader.Builder(this)
        // R15: posters share the app's HTTP client (same DNS, pool and request cap) instead of Coil
        // building its own; at most a few bitmaps decode at once (each decode is a memory spike).
        // NBUG-14 (NB14-2): the same client with a named User-Agent (Wikimedia refuses okhttp's).
        // P2-20: ImageHttp is in :core-android-image; its User-Agent reads the app version from this hook, set right
        // before the client is made (Coil calls this once, on the first picture).
        .okHttpClient {
            dev.asfakul.yumeiro.ui.image.ImageHttp.versionName = BuildConfig.VERSION_NAME
            dev.asfakul.yumeiro.ui.image.ImageHttp.client(this)
        }
        .fetcherDispatcher(kotlinx.coroutines.Dispatchers.IO.limitedParallelism(if (DeviceClass.lowEnd) 4 else 8))
        // Q8 (r52): decoding on its own threads below the UI in priority (ImageThreads).
        .decoderDispatcher(dev.asfakul.yumeiro.ui.image.ImageThreads.decoder(DeviceClass.lowEnd))
        .components {
            dev.asfakul.yumeiro.ui.image.ImageDecoders.factories().forEach { add(it) }
            add(dev.asfakul.yumeiro.ui.image.YtThumbs.Upgrade()) // r37 item 11: full-resolution YouTube thumbnails
            add(dev.asfakul.yumeiro.music.server.MusicServer.ArtMapper(this@MTApplication)) // r50 item 41: music-server covers
            add(dev.asfakul.yumeiro.sources.servers.HomeServerArt.Mapper()) // SO-16: home-server posters get their token here
            add(VideoThumbnailFetcher.Keyer())
            add(VideoThumbnailFetcher.Factory(this@MTApplication))
        }
        .memoryCache { MemoryCache.Builder(this).maxSizePercent(if (DeviceClass.lowEnd && !Edition.isTv) 0.15 else Edition.imageMemoryShare).build() }
        .diskCache { DiskCache.Builder().directory(cacheDir.resolve("image_cache")).maxSizeBytes(dev.asfakul.yumeiro.performance.ImageCacheSize.bytes(this)).build() }
        // TV: no crossfade (cheap TV GPUs drop frames while a rail scrolls) and 16-bit posters.
        // Round 13: the same on low-end phones (smooth scrolling over pretty fades).
        .crossfade(if (Edition.isTv || DeviceClass.lowEnd) 0 else 150)
        .allowRgb565(Edition.isTv || DeviceClass.lowEnd)
        .respectCacheHeaders(false)
        .build()
}
