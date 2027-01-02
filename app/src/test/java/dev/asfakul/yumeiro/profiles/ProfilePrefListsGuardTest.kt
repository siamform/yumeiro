/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.profiles

import dev.asfakul.yumeiro.testing.SourceTree
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * BUG-017 / BUG-022 (prompt 031): every preference file the sources and online code opens is either a profile's own
 * (in a [ProfilePrefs] / [Profiles] list or an extension pattern) or on the written device-wide list below. Before,
 * the Yumeiro WWE switch, MiruTime / Seanime plugin settings, remembered matches and eight online choices were one
 * file for every profile because no list named them, and nothing noticed.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ProfilePrefListsGuardTest {
    private fun own(n: String) = n in ProfilePrefs.SETTINGS || n in ProfilePrefs.DATA || n in Profiles.SCOPED_PREFS ||
        n in ProfilePrefs.PER_PROFILE_TOO || ProfilePrefs.ownPattern(n)

    @Test fun everySourcesAndOnlinePrefsFileIsListed() {
        val sites = sites()
        val unknown = sites.filter { (site, name) -> name == null && site !in PASS_THROUGH }
        assertTrue("getSharedPreferences argument the guard cannot resolve: $unknown", unknown.isEmpty())
        val drift = sites.filter { (_, n) -> n != null && n != SKIP && !own(n) && n !in DEVICE_WIDE }
        assertTrue("prefs file in no profile list and not written down as device-wide: $drift", drift.isEmpty())
        val names = sites.map { it.second }.toSet()
        val stale = DEVICE_WIDE.filter { d -> d !in names }
        assertTrue("device-wide names no longer opened (drop them): $stale", stale.isEmpty())
        val gone = PASS_THROUGH - sites.map { it.first }.toSet()
        assertTrue("pass-through sites still exist: $gone", gone.isEmpty())
        val both = DEVICE_WIDE.filter { own(it) }
        assertTrue("both device-wide and per profile: $both", both.isEmpty())
    }

    /**
     * BUG-020: the platform's deleteSharedPreferences is not redirected to the open profile, so sources and add-ons
     * delete a preference file only through ProfilePrefs.delete (else another profile's "Clear data" removes the main
     * profile's file).
     */
    @Test fun sourcesAndAddonsDeletePrefsOnlyThroughTheProfile() {
        val pkg = Regex("""dev/asfakul/yumeiro/(sources|addons)/""")
        val raw = SourceTree.kotlinFiles().filter { pkg.containsMatchIn(SourceTree.rel(it).replace('\\', '/')) }
            .filter { "deleteSharedPreferences(" in it.readText() }.map { SourceTree.rel(it) }
        assertTrue("use ProfilePrefs.delete: $raw", raw.isEmpty())
    }

    /** The lists the fix added (a guard that resolves nothing would pass anything). */
    @Test fun theFixedFilesAreAProfilesOwn() {
        listOf("yumeiro_wwe", "yu_ext_popup_rules", "yu_site_rules", "yu_other_sources", "yu_source_notify", "yu_browse_shield",
            "yu_browser_filters", "yu_web_safety", "blacksource", "yu_find2", "mirutime_plugin_1", "sea_prefs_store")
            .forEach { assertTrue("$it is a profile's own", own(it)) }
        val found = sites().map { it.second }.toSet()
        listOf("yu_ext_popup_rules", "yu_site_rules", "yumeiro_wwe", "yu_find2", "mirutime_x", "sea_prefs_x", "yu_source_status", "yu_web_safety", "yumeiro_drama.health")
            .forEach { assertTrue("resolver finds $it", it in found) }
        assertEquals("telegram_keys stays device-wide (BUG-022 decision)", false, own("telegram_keys"))
    }

    /**
     * Every call as ("<rel file>:<argument>", file name): a sample for a computed name, [SKIP], or null (not
     * resolved). A const is the nearest one declared above the call: one file can hold two objects with their own
     * `PREFS` (ExtensionSettingsStores: PopupRules and SiteRules).
     */
    private fun sites(): List<Pair<String, String?>> {
        val constRe = Regex("""const\s+val\s+([A-Za-z_][A-Za-z0-9_]*)\s*(?::\s*String\s*)?=\s*"([^"$]+)"""")
        val callRe = Regex("""getSharedPreferences\(\s*([^,]*?)\s*,""")
        val out = ArrayList<Pair<String, String?>>()
        SourceTree.kotlinFiles().filter { PKG.containsMatchIn(SourceTree.rel(it).replace('\\', '/')) }.forEach { f ->
            val t = f.readText()
            val decls = constRe.findAll(t).toList()
            callRe.findAll(t).forEach { m ->
                val above = decls.filter { it.range.first < m.range.first }
                val local = (decls - above.toSet() + above).associate { it.groupValues[1] to it.groupValues[2] }
                val arg = m.groupValues[1]
                out += "${SourceTree.rel(f).replace('\\', '/')}:$arg" to resolve(arg, local, t)
            }
        }
        return out
    }

    private fun resolve(arg: String, local: Map<String, String>, text: String): String? {
        // Opened under the profile's name: ProfileDataGoesWithItTest checks those against the profile lists.
        if ("Profiles.prefsName(" in arg) return SKIP
        if (arg in COMPUTED) return COMPUTED[arg]
        val lit = Regex("""^"([^"$]*)"$""").find(arg)
        if (lit != null) return lit.groupValues[1]
        val plus = Regex("""^"([a-z0-9_]+)"\s*\+""").find(arg)
        if (plus != null) return plus.groupValues[1] + "x"
        // "$PREFS.health", "script_kv_$name", "script_kv_${p.storeName}": a const is resolved, anything else is a sample.
        val tmpl = Regex("""^"([a-z0-9_]*)\$(?:\{([^}]*)\}|([A-Za-z_][A-Za-z0-9_]*))([a-z0-9_.]*)"$""").find(arg)
        if (tmpl != null) {
            val (pre, braced, bare, post) = tmpl.destructured
            return pre + (local[braced.ifEmpty { bare }] ?: "x") + post
        }
        // SourceStatusLog.NOTIFY_PREFS from a file-level function: the const of an object declared in the same file.
        val qualified = Regex("""^([A-Z][A-Za-z0-9_]*)\.([A-Z][A-Z0-9_]*)$""").find(arg)
        if (qualified != null) {
            val (owner, name) = qualified.destructured
            return if (Regex("""\bobject\s+$owner\b""").containsMatchIn(text)) local[name] else null
        }
        return local[arg]
    }

    private companion object {
        const val SKIP = "<profile-named>"
        val PKG = Regex("""dev/asfakul/yumeiro/(sources|online)/""")

        /** Names built by a helper (the helper's shape). */
        val COMPUTED = mapOf(
            "SeanimeAdapter.prefsName(p)" to "sea_prefs_x", // "sea_prefs_" + store
            "prefsName(p)" to "sea_prefs_x",                // same helper, inside SeanimeAdapter
        )

        /** Calls that open a name chosen by the caller's caller (checked where it is chosen). */
        val PASS_THROUGH = setOf(
            "dev/asfakul/yumeiro/sources/hub/YumeiroHub.kt:it",                     // PART_PREFS: the three built-in sources (SETTINGS)
            "dev/asfakul/yumeiro/online/meta/TitlePagePrefs.kt:name",                // Profiles.prefsName(context, FILE)
            "dev/asfakul/yumeiro/online/upcoming/ReleaseReminders.kt:prefsName(c)",  // Profiles.prefsName(c, "release_reminders")
        )

        /**
         * Device-wide on purpose: facts about the device, the network or the sources, not a person's choices
         * (BUG-022 "checked and left device-wide"), plus the profile-keyed hint files and the sealed secrets.
         */
        val DEVICE_WIDE = setOf(
            "yu_ext_bgload", "yu_ext_speed", "yumeiro_server_memory", "access_ladder", "yu_ext_heldback_told",
            "yu_source_status",        // the attempts log (the notify marks moved to yu_source_notify)
            "verification_center", "browser_check", "web_files", "telegram_channel_avatars", "mt_oauth_guard",
            "telegram_account_hint", "telegram_me_hint", // keyed by profile id inside
            "telegram_keys",           // BUG-022 Decision (agent): the app client's keys, not an account
            "online_secrets",          // sealed secrets, each keyed by its own per-profile name
            "yumeiro_drama.health",    // health record of the built-in source
            // Decision (agent, prompt 031): extension repositories and the Keystore-sealed trusted signers; a
            // settings reset keeps them on purpose (SettingsResetTest), backup files them under Sources.
            "tachiyomi_bridge",
        )
    }
}
