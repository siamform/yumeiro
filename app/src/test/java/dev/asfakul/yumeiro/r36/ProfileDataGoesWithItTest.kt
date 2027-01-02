package dev.asfakul.yumeiro.r36

import androidx.test.core.app.ApplicationProvider
import dev.asfakul.yumeiro.online.telegram.td.TgAccounts
import dev.asfakul.yumeiro.profiles.ProfilePrefFiles
import dev.asfakul.yumeiro.profiles.ProfilePrefs
import dev.asfakul.yumeiro.profiles.Profiles
import dev.asfakul.yumeiro.testing.SourceTree
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** r36 R3 (#52 / #47 regression): everything kept per profile leaves the phone with the profile. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ProfileDataGoesWithItTest {
    private val ctx: android.content.Context = ApplicationProvider.getApplicationContext()

    @Test fun everyPerProfilePrefsFileIsRemovedWithItsProfile() {
        // Every Profiles.prefsName(.., x) in any module must name a file in SCOPED_PREFS or PER_PROFILE_TOO, or
        // "x@p<id>" outlives the profile, a main-profile reset keeps "x", and backup / restore treat it as device-wide.
        // BUG-013: the old check matched string literals in :app only, so six files opened through a constant were missed.
        val used = prefsNameArgs()
        val known = Profiles.SCOPED_PREFS.toSet() + ProfilePrefs.PER_PROFILE_TOO
        val missing = used.filter { (_, n) -> n != null && n !in known }
        assertTrue("per-profile prefs in no profile list: $missing", missing.isEmpty())
        val unresolved = used.filter { (site, name) -> name == null && site !in passThrough }
        assertTrue("prefsName argument the guard cannot resolve (use a literal or a const): $unresolved", unresolved.isEmpty())
        // The resolver itself: the six BUG-013 names are found through their constants.
        val found = used.mapNotNull { it.second }.toSet()
        listOf("audio_stories", "music_queue_swipe", "music_taste", "raw_titles", "telegram_miniapp", "ym_speed_dial", "telegram_shelf")
            .forEach { assertTrue("resolver finds $it", it in found) }
        assertTrue("both pass-throughs still exist (else drop them from passThrough)", passThrough.all { p -> used.any { it.first == p } })
    }

    /** BUG-013: a main-profile reset empties every file it keeps under its plain name, the PER_PROFILE_TOO ones too. */
    @Test fun aMainProfileResetEmptiesItsPerProfileFiles() {
        Profiles.resetForTests(ctx)
        val names = ProfilePrefs.PER_PROFILE_TOO + Profiles.SCOPED_PREFS.filter { it != "online_settings" }
        names.forEach { ProfilePrefs.raw(ctx, it).edit().putString("k", "v").commit() }
        ProfilePrefs.raw(ctx, "mt_network").edit().putString("k", "v").commit()
        ProfilePrefFiles.resetProfile(ctx, Profiles.DEFAULT)
        names.forEach { assertFalse("$it is emptied by a main-profile reset", ProfilePrefs.raw(ctx, it).contains("k")) }
        assertTrue("a device-wide file stays", ProfilePrefs.raw(ctx, "mt_network").contains("k"))
    }

    /** Every call as (module-relative file + argument, resolved file name or null when it is not a constant). */
    private fun prefsNameArgs(): List<Pair<String, String?>> {
        val files = SourceTree.kotlinFiles()
        val texts = files.associateWith { it.readText() }
        val constRe = Regex("""const\s+val\s+([A-Z_][A-Z0-9_]*)\s*(?::\s*String\s*)?=\s*"([a-z0-9_]+)"""")
        fun consts(t: String) = constRe.findAll(t).associate { it.groupValues[1] to it.groupValues[2] }
        val callRe = Regex("""prefsName\(\s*[^,()]*,\s*("([a-z0-9_]+)"|[A-Za-z_][A-Za-z0-9_.]*)\s*[,)]""")
        val out = ArrayList<Pair<String, String?>>()
        texts.forEach { (f, t) ->
            val decls = constRe.findAll(t).toList()
            callRe.findAll(t).forEach { m ->
                // The nearest const declared above the call (one file can hold two objects with their own PREFS).
                val above = decls.filter { it.range.first < m.range.first }
                val local = (decls - above.toSet() + above).associate { it.groupValues[1] to it.groupValues[2] }
                val arg = m.groupValues[1]
                val name = when {
                    arg.startsWith("\"") -> m.groupValues[2]
                    '.' !in arg -> local[arg]
                    else -> {
                        // a.b.Owner.CONST: the const in the file that declares object / class Owner.
                        val owner = arg.substringBeforeLast('.').substringAfterLast('.')
                        val decl = Regex("""(object|class)\s+$owner\b""")
                        texts.values.firstOrNull { decl.containsMatchIn(it) && arg.substringAfterLast('.') in consts(it) }
                            ?.let { consts(it)[arg.substringAfterLast('.')] }
                    }
                }
                out += "${SourceTree.rel(f)}:$arg" to name
            }
        }
        return out
    }

    /** prefsName calls that pass another caller's name through on purpose (the name is checked where it is chosen). */
    private val passThrough = setOf(
        "dev/asfakul/yumeiro/startup/PrefsWarmup.kt:n", // warms only names already in SCOPED_PREFS / PER_PROFILE_TOO
        "dev/asfakul/yumeiro/MTApplication.kt:name", // ActivityLog.prefsName hook (:feature-stats calls it with a const)
    )

    @Test fun aDeletedProfileTakesItsTelegramAccount() {
        val db = File(ctx.noBackupFilesDir, "tg/p9/db").apply { mkdirs() }
        File(db, "td.binlog").writeText("x")
        val cache = File(ctx.cacheDir, "tg/p9").apply { mkdirs() }
        val other = File(ctx.noBackupFilesDir, "tg/p8/db").apply { mkdirs() }
        runBlocking { TgAccounts.forgetProfile(ctx, "p9") }
        assertFalse(File(ctx.noBackupFilesDir, "tg/p9").exists())
        assertFalse(cache.exists())
        assertTrue("another profile's account stays", other.exists())
        val remove = listOf(File("src/main/java"), File("app/src/main/java")).first { it.exists() }
            .resolve("dev/asfakul/yumeiro/profiles/ProfileData.kt").readText().substringAfter("fun wipe(").substringBefore("\n    }\n")
        // r62 item 7: Profiles.remove / reset go through ProfileData.wipe, the one list of a profile's stores.
        assertTrue("Profiles.remove forgets the Telegram account", "TgAccounts.forgetProfile" in remove)
    }
}
