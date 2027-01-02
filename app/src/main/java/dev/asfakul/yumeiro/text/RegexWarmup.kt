/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.text

import android.util.Log
import dev.asfakul.yumeiro.R
import dev.asfakul.yumeiro.l10n.tr

/**
 * R15: the pattern tables live in objects, and an object's patterns compile on first touch. The
 * first touch used to be a card being composed (release tags under a poster, audio-language
 * chips, Yumix feed rules) — on the main thread, during pager prefetch. The ANR trace from the
 * Xiaomi showed exactly that (`Pattern.compile` under `LazyLayoutPinnableItem`). Touching them
 * here, on the startup background thread, moves that one-time cost off the UI.
 *
 * Restructure P2-3: each package lists its own holder classes in a `<Package>PatternHolders` object, registered with the
 * [PatternWarmup] registry in :core-common; this object is the app's facade over it. The UI list goes first, since a
 * screen's first composition is what touches those classes. BUG-008: a minified build renamed the classes, so every
 * lookup by name failed silently; app/proguard-pattern-holders.pro keeps the names, and a miss is logged now.
 */
object RegexWarmup {
    private const val TAG = "RegexWarmup"
    private const val LOGGED_NAMES = 5

    @Volatile var done = false
        private set

    /** Every package's holder list, in warm-up order (PatternHoldersTest checks the lists and the R8 rules). */
    internal val HOLDERS: List<PatternHolders> = listOf(
        dev.asfakul.yumeiro.ui.UiPatternHolders,
        dev.asfakul.yumeiro.intel.IntelPatternHolders,
        dev.asfakul.yumeiro.discord.DiscordPatternHolders,
        dev.asfakul.yumeiro.shorts.ShortsPatternHolders,
        dev.asfakul.yumeiro.online.OnlinePatternHolders,
        dev.asfakul.yumeiro.audiostory.AudiostoryPatternHolders,
        dev.asfakul.yumeiro.subtitles.SubtitlesPatternHolders,
        dev.asfakul.yumeiro.player.PlayerPatternHolders,
        dev.asfakul.yumeiro.sources.SourcesPatternHolders,
        dev.asfakul.yumeiro.profiles.ProfilesPatternHolders,
        dev.asfakul.yumeiro.tracking.TrackingPatternHolders,
        dev.asfakul.yumeiro.library.LibraryPatternHolders,
        dev.asfakul.yumeiro.cloud.CloudPatternHolders,
        dev.asfakul.yumeiro.network.NetworkPatternHolders,
        dev.asfakul.yumeiro.meta.MetaPatternHolders,
        dev.asfakul.yumeiro.addons.AddonsPatternHolders,
        dev.asfakul.yumeiro.sports.SportsPatternHolders,
        dev.asfakul.yumeiro.adchain.AdchainPatternHolders,
        dev.asfakul.yumeiro.text.ExtensionApiPatternHolders,
        dev.asfakul.yumeiro.update.UpdatePatternHolders,
        dev.asfakul.yumeiro.data.DataPatternHolders,
        dev.asfakul.yumeiro.diagnostics.DiagnosticsPatternHolders,
        dev.asfakul.yumeiro.security.SecurityPatternHolders,
        dev.asfakul.yumeiro.lyrics.LyricsPatternHolders,
        dev.asfakul.yumeiro.notify.NotifyPatternHolders,
        dev.asfakul.yumeiro.cast.CastPatternHolders,
        dev.asfakul.yumeiro.stream.StreamPatternHolders,
        dev.asfakul.yumeiro.sync.SyncPatternHolders,
        dev.asfakul.yumeiro.scrobble.ScrobblePatternHolders,
        dev.asfakul.yumeiro.music.MusicPatternHolders,
        dev.asfakul.yumeiro.youtube.YoutubePatternHolders,
        dev.asfakul.yumeiro.backup.BackupPatternHolders,
    )

    private val registry = PatternWarmup().apply { HOLDERS.forEach(::register) }

    /** JVM names of the classes whose static initialiser compiles patterns (kept complete by RegexGuardTest). */
    val CLASSES: List<String> get() = registry.classNames()

    fun run() {
        if (done) return
        // Each reference forces the object's static initialiser (its Regex constants) to run now.
        listOf<Any>(
            dev.asfakul.yumeiro.online.ReleaseTags,
            dev.asfakul.yumeiro.online.AudioLanguages,
            dev.asfakul.yumeiro.online.SourceFacts,
            dev.asfakul.yumeiro.online.EpisodeMatcher,
            dev.asfakul.yumeiro.ui.screens.online.YumixFeed,
            dev.asfakul.yumeiro.stream.LinkHosts,
            dev.asfakul.yumeiro.stream.WebPageExtractor,
            dev.asfakul.yumeiro.ui.components.Kana,
        ).forEach { it.hashCode() }
        // Every other class that holds a pattern constant.
        val report = registry.run(RegexWarmup::class.java.classLoader)
        if (!report.clean) {
            // Class names only (no user data); a miss in a release build means a -keepnames line is missing.
            Log.w(TAG, "warmed ${report.initialized}, missing ${report.missing.size} ${report.missing.take(LOGGED_NAMES)}, failed ${report.failed.size} ${report.failed.take(LOGGED_NAMES)}")
        }
        // A real parse, so lazily built members are ready too.
        runCatching { dev.asfakul.yumeiro.online.ReleaseTags.parse(tr(R.string.show_s01e01_1080p_web_dl_hevc, "Show S01E01 1080p WEB-DL HEVC x265 DDP5.1 Dual Audio")) }
        runCatching { dev.asfakul.yumeiro.ui.components.Kana.forTitle("Home") }
        done = true
    }
}
