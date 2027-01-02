/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.backup

import dev.asfakul.yumeiro.testing.SourceTree
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * BUG-001 (prompt 031): a backup carries only what [BackupRegistry] names. This guard reads every main source (the app,
 * every core and feature module) and fails when code opens a preference file, or names a top-level `.json` file, that
 * is in no list: a new file is neither silently in backups (the old strip list) nor silently missing from them.
 */
class BackupRegistryGuardTest {
    private fun sorted(n: String) = BackupRegistry.deviceOnly(n) || BackupRegistry.registered(n)

    @Test fun everyPrefsFileIsSorted() {
        val sites = sites()
        val unknown = sites.filter { (site, name) -> name == null && site !in PASS_THROUGH }
        assertTrue("getSharedPreferences / prefsName argument the guard cannot resolve: $unknown", unknown.isEmpty())
        val gone = PASS_THROUGH - sites.map { it.first }.toSet()
        assertTrue("pass-through sites no longer exist (drop them): $gone", gone.isEmpty())
        val drift = sites.mapNotNull { it.second }.filter { it != SKIP && !sorted(it) }.distinct()
        assertTrue("prefs file in neither BackupRegistry.PREFS nor DEVICE_ONLY_PREFS: $drift", drift.isEmpty())
        val found = sites.mapNotNull { it.second }.toSet()
        val stale = BackupRegistry.PREFS.filter { it !in found }
        assertTrue("BackupRegistry.PREFS names no longer opened (drop them): $stale", stale.isEmpty())
        val both = BackupRegistry.PREFS.filter { BackupRegistry.deviceOnly(it) }
        assertTrue("both backed up and device-only: $both", both.isEmpty())
    }

    @Test fun everyTopLevelJsonFileIsSorted() {
        val lit = Regex(""""([A-Za-z0-9_.-]+\.json)"""")
        val names = SourceTree.kotlinFiles().flatMap { f -> lit.findAll(f.readText()).map { it.groupValues[1] }.toList() }.toSet()
        val known = BackupRegistry.FILES + BackupRegistry.DEVICE_ONLY_FILES + NOT_TOP_LEVEL
        val drift = names - known
        assertTrue("a .json file name in no BackupRegistry list (FILES, DEVICE_ONLY_FILES) nor NOT_TOP_LEVEL: $drift", drift.isEmpty())
        val stale = known - names
        assertTrue("file names no longer in the code (drop them): $stale", stale.isEmpty())
        val both = BackupRegistry.FILES.filter { it in BackupRegistry.DEVICE_ONLY_FILES || it in NOT_TOP_LEVEL }
        assertTrue("in two lists: $both", both.isEmpty())
    }

    /** The rule itself (a guard over a rule that passes anything would pass anything). */
    @Test fun anUnknownFileStaysOut() {
        assertFalse("an unregistered prefs file is backed up", BackupRegistry.registered("some_new_store"))
        assertFalse("an unregistered top-level file is backed up", BackupRegistry.fileKept("some_new_store.json"))
        assertTrue(BackupRegistry.registered("mt_player"))
        assertTrue("a profile's copy", BackupRegistry.registered("mt_player@p2"))
        assertTrue(BackupRegistry.registered("source_-4921"))
        assertTrue(BackupRegistry.registered("dev.asfakul.yumeiro.debug_preferences"))
        assertFalse(BackupRegistry.registered("com.example_preferences"))
        assertTrue(BackupRegistry.deviceOnly(dev.asfakul.yumeiro.network.AppProxy.SECRET_PREFS))
        assertTrue(BackupRegistry.deviceOnly("telegram_account@p3"))
        assertFalse("the downloads list is device-only", BackupRegistry.fileKept("online_downloads.json"))
        assertTrue(BackupRegistry.fileKept("online_history.json"))
    }

    /**
     * Every `getSharedPreferences(…)` and `prefsName(<context>, …)` call as ("<rel file>:<kind><argument>", file name):
     * a sample for a computed name, [SKIP] (the name is checked at its `prefsName` call), or null (not resolved).
     * Comment lines are skipped. Same resolver as ProfilePrefListsGuardTest, over every module.
     */
    private fun sites(): List<Pair<String, String?>> {
        val constRe = Regex("""const\s+val\s+([A-Za-z_][A-Za-z0-9_]*)\s*(?::\s*String\s*)?=\s*"([^"$]+)"""")
        val calls = listOf(
            "" to Regex("""getSharedPreferences\(\s*([^,]*?)\s*,"""),
            "prefsName:" to Regex("""prefsName\(\s*[A-Za-z_][A-Za-z0-9_.]*(?:\(\))?\s*,\s*([^)]*?)\s*\)"""),
        )
        val out = ArrayList<Pair<String, String?>>()
        SourceTree.kotlinFiles().forEach { f ->
            val t = f.readText()
            val decls = constRe.findAll(t).toList()
            calls.forEach { (kind, re) ->
                re.findAll(t).filterNot { inComment(t, it.range.first) }.forEach { m ->
                    val above = decls.filter { it.range.first < m.range.first }
                    val local = (decls - above.toSet() + above).associate { it.groupValues[1] to it.groupValues[2] }
                    val arg = m.groupValues[1]
                    out += "${SourceTree.rel(f).replace('\\', '/')}:$kind$arg" to resolve(arg, local, t)
                }
            }
        }
        return out
    }

    private fun inComment(text: String, at: Int): Boolean {
        val line = text.substring(text.lastIndexOf('\n', at - 1) + 1, at).trimStart()
        return line.startsWith("*") || line.startsWith("//") || line.startsWith("/*")
    }

    private fun resolve(arg: String, local: Map<String, String>, text: String): String? {
        // getSharedPreferences(Profiles.prefsName(context, X), …): cut at the comma; the prefsName call resolves X.
        if ("prefsName(" in arg && !arg.endsWith(")")) return SKIP
        COMPUTED[arg]?.let { return it }
        Regex("""^"([^"$]*)"$""").find(arg)?.let { return it.groupValues[1] }
        Regex("""^"([a-z0-9_]+)"\s*\+""").find(arg)?.let { return it.groupValues[1] + "x" }
        val tmpl = Regex("""^"([a-z0-9_]*)\$(?:\{([^}]*)\}|([A-Za-z_][A-Za-z0-9_]*))([a-z0-9_.]*)"$""").find(arg)
        if (tmpl != null) {
            val (pre, braced, bare, post) = tmpl.destructured
            return pre + (local[braced.ifEmpty { bare }] ?: "x") + post
        }
        val qualified = Regex("""^([A-Z][A-Za-z0-9_]*)\.([A-Z][A-Z0-9_]*)$""").find(arg)
        if (qualified != null) {
            val (owner, name) = qualified.destructured
            return if (Regex("""\bobject\s+$owner\b""").containsMatchIn(text)) local[name] else null
        }
        return local[arg]
    }

    private companion object {
        const val SKIP = "<profile-named>"

        /** Names built by a helper or a const of another file (the real value). */
        val COMPUTED = mapOf(
            "SeanimeAdapter.prefsName(p)" to "sea_prefs_x", "prefsName(p)" to "sea_prefs_x", // "sea_prefs_" + store
            "dev.asfakul.yumeiro.data.MusicPlayHistory.PREFS" to dev.asfakul.yumeiro.data.MusicPlayHistory.PREFS,
            "dev.asfakul.yumeiro.network.AppProxy.SECRET_PREFS" to dev.asfakul.yumeiro.network.AppProxy.SECRET_PREFS,
        )

        /** Calls that open a name chosen by the caller's caller (checked where it is chosen). */
        val PASS_THROUGH = setOf(
            // The Context overrides and the start-up warm-up: whatever name the caller asked for.
            "com/lagradost/cloudstream3/MainActivity.kt:name", "com/lagradost/cloudstream3/MainActivity.kt:name: String?",
            "dev/asfakul/yumeiro/MTApplication.kt:n", "dev/asfakul/yumeiro/MTApplication.kt:name: String?",
            "dev/asfakul/yumeiro/MTApplication.kt:prefsName:name",
            "dev/asfakul/yumeiro/service/PlaybackService.kt:name", "dev/asfakul/yumeiro/service/PlaybackService.kt:name: String?",
            "dev/asfakul/yumeiro/service/VideoPlaybackService.kt:name",
            "dev/asfakul/yumeiro/service/VideoPlaybackService.kt:name: String?",
            "dev/asfakul/yumeiro/startup/PrefsWarmup.kt:name", "dev/asfakul/yumeiro/startup/PrefsWarmup.kt:prefsName:n",
            "dev/asfakul/yumeiro/profiles/ProfilePrefs.kt:name", // ProfilePrefs.raw(context, name)
            // A name made by prefsName a line above (resolved at that call).
            "dev/asfakul/yumeiro/backup/HistoryWipe.kt:name", // episode_seen, live_tv
            "dev/asfakul/yumeiro/cloud/CloudSettings.kt:name", // ytg_cloud
            "dev/asfakul/yumeiro/online/meta/TitlePagePrefs.kt:name", // title_page
            "dev/asfakul/yumeiro/online/upcoming/ReleaseReminders.kt:prefsName(c)", // release_reminders
            "dev/asfakul/yumeiro/ui/navigation/NavPrefs.kt:name", // yu_nav
            "dev/asfakul/yumeiro/ui/screens/online/SearchFiltersUi.kt:name", // online
            "dev/asfakul/yumeiro/ui/screens/online/SearchFiltersUi.kt:prefsName(c)", // online
            // A list of literal names in the same file.
            "dev/asfakul/yumeiro/backup/SecretsBackup.kt:f", // PLAIN_PREFS: yt_account (device-only; sealed in SECRETS)
            "dev/asfakul/yumeiro/sources/hub/YumeiroHub.kt:it", // PART_PREFS: yumeiro_drama, yumeiro_classics, yumeiro_anime
            // Mihon / Aniyomi source settings: "source_<id>" (a BackupRegistry pattern).
            "eu/kanade/tachiyomi/animesource/ConfigurableAnimeSource.kt:key",
            "eu/kanade/tachiyomi/animesource/ConfigurableAnimeSource.kt:preferenceKey()",
            "eu/kanade/tachiyomi/animesource/utils/Preferences.kt:key",
            "eu/kanade/tachiyomi/source/ConfigurableSource.kt:key",
            "eu/kanade/tachiyomi/source/ConfigurableSource.kt:preferenceKey()",
        )

        /** `.json` names that only live inside a folder, a zip or a staging directory, never at the top of filesDir. */
        val NOT_TOP_LEVEL = setOf(
            "manifest.json", "book.json", "repos.json", "meta.json", "plugins.json", "sources.json", "plugin.json",
            "index.json", "repo.json", "state.json", "sites.json", "servers.json", "registry.json", "playlists.json",
            "market.json", "details.json", "addons.json", "index.min.json", "anime_index.json", "vosk-index.json",
            Backup.MANIFEST, Backup.PREFS_JSON, SecretsBackup.ENTRY, SecretsBackup.STAGED, "plan.json", ProfileBackup.CLAIMS,
            ".skips.json",
        )
    }
}
