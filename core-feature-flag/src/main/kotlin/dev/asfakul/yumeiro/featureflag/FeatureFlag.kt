/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.featureflag

/**
 * Restructure Phase 1, P1-6 (rebuild ADR-0001, owner prompt 006): local-only feature flags and kill switches.
 * This module holds the contract and the pure rules. The storage stays where it is today (app FeatureFlags,
 * prefs file feature_flags; FeatureContainment, prefs file feature_switches); they implement these types. No network.
 */

/** One flag: its saved key and the value it has when nothing is saved. */
interface FlagKey {
    val key: String
    val default: Boolean
}

/** Reads a flag. The app's FeatureFlags object is the implementation. */
fun interface FeatureFlagReader {
    fun isOn(flag: FlagKey): Boolean
}

/** A feature the user (Settings > Diagnostics) or Safe Mode can switch off. It owns the flags that then read false. */
interface KillSwitchFeature {
    val flagKeys: List<String>

    /** Only a feature that owns at least one flag can be switched off. */
    val switchable: Boolean get() = flagKeys.isNotEmpty()
}

/** The pure rules, unchanged from FeatureFlags.load and FeatureContainment.blockedFlagKeys (22-Dec item 72). */
object FlagRules {
    /** A blocked flag reads false; otherwise the saved value, else the default. */
    fun resolve(flag: FlagKey, saved: Boolean?, blocked: Set<String>): Boolean =
        flag.key !in blocked && (saved ?: flag.default)

    /** Flag keys that must read false: those of every feature switched off, or of every switchable one in Safe Mode. */
    fun <F : KillSwitchFeature> blockedKeys(all: Collection<F>, off: Set<F>, safeMode: Boolean): Set<String> =
        (if (safeMode) all.filter { it.switchable } else off.toList()).flatMap { it.flagKeys }.toSet()
}
