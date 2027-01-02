/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.profiles

import android.content.Context
import android.content.SharedPreferences

/** How [ProfilePrefs.open] fills a profile's copy of a settings file from the main profile's. */
internal object ProfileSeed {
    /** BUG-017: files that became a profile's own with [ProfilePrefs.LATE_SETTINGS] (same one-time copy for older profiles). */
    private val LATE_OTHERS = setOf("yu_find2")
    private val LATE_PATTERNS = listOf(Regex("mirutime_.+"), Regex("sea_prefs_.+"))
    private const val LATE_MARKED = "late1_marked"

    /** [name] became a profile's own in prompt 031 (BUG-017 / BUG-022). */
    fun late(name: String) = name in ProfilePrefs.LATE_SETTINGS || name in LATE_OTHERS || LATE_PATTERNS.any { it.matches(name) }

    /**
     * BUG-017 / BUG-022: true when the profile with [suffix] ("@p<id>") was there before the update that made
     * [ProfilePrefs.LATE_SETTINGS] (and the other [late] files) per profile. The first time this runs, every profile
     * on the list that has no mark yet gets one; [ProfilePrefFiles.markNew] marks a profile made (or reset) later as
     * not late, so it starts at the defaults.
     */
    fun existedBefore(context: Context, seeded: SharedPreferences, suffix: String): Boolean {
        val mark = ProfilePrefs.LATE
        if (!seeded.getBoolean(LATE_MARKED, false)) synchronized(this) {
            if (!seeded.getBoolean(LATE_MARKED, false)) {
                val e = seeded.edit()
                runCatching { Profiles.all(context) }.getOrDefault(emptyList()).map { it.id }.filter { it != Profiles.DEFAULT }
                    .forEach { id -> if (!seeded.contains("$mark@p$id")) e.putBoolean("$mark@p$id", true) }
                e.putBoolean(LATE_MARKED, true).commit()
            }
        }
        return seeded.getBoolean(mark + suffix, false)
    }

    /** Copies one value of any preference type. */
    @Suppress("UNCHECKED_CAST")
    fun put(e: SharedPreferences.Editor, k: String, v: Any?) {
        when (v) {
            is Boolean -> e.putBoolean(k, v)
            is Int -> e.putInt(k, v)
            is Long -> e.putLong(k, v)
            is Float -> e.putFloat(k, v)
            is String -> e.putString(k, v)
            is Set<*> -> e.putStringSet(k, v as Set<String>)
        }
    }
}
