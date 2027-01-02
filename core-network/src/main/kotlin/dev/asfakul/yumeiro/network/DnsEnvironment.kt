/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.network

/**
 * Restructure P2-9b: what [SmartDns] and [AutoBypassInterceptor] need from the app, which owns the saved settings,
 * the feature flags and the connection signal. Each hook is set by the app object that owns it, the first time that
 * object is used (the settings by NetworkSettings, [online] by Connectivity, [log] at start-up). The defaults are
 * what those objects give before then, so nothing changes before or after they are set.
 */
object DnsEnvironment {
    /** Loads the saved settings if they are not loaded yet (a disk read: never on the main thread). */
    @Volatile var ensureLoaded: () -> Unit = {}

    /** The DNS settings in use now. */
    @Volatile var settings: () -> DnsConfig = { DnsConfig() }

    /** The automatic DNS fallback's kill switch (NBUG-6); true when no app context is set. */
    @Volatile var fallbackAllowed: () -> Boolean = { true }

    /** Saves the hosts that needed the DNS bypass, so the next launch goes straight to it. */
    @Volatile var saveBypass: (Set<String>) -> Unit = {}

    /** The app-wide "is there internet?" signal (true until the app starts watching the connection). */
    @Volatile var online: () -> Boolean = { true }

    /** A line for the system log: tag, message. */
    @Volatile var log: (String, String) -> Unit = { _, _ -> }
}
