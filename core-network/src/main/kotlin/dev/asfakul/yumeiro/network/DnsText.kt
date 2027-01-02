/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.network

/**
 * Restructure P2-9b: the text the DNS choices show ([DnsProvider.label], [DnsTransport.label] and
 * [DnsTransport.description], [DnsMode.label], [DnsConfig.summary]). The app sets [active] to its translations once
 * at start-up, right after its language is set. Until then (and in pure JVM use) the English text answers, as the
 * app's `tr` did before start-up.
 */
interface DnsText {
    fun label(provider: DnsProvider): String = provider.englishLabel
    fun label(transport: DnsTransport): String = transport.englishLabel
    fun description(transport: DnsTransport): String = transport.englishDescription
    fun label(mode: DnsMode): String = mode.englishLabel

    /** [DnsConfig.summary] with System DNS: with or without the automatic bypass. */
    fun systemSummary(auto: Boolean): String = if (auto) SYSTEM_AUTO else DnsProvider.SYSTEM.englishLabel

    /** English only. */
    object English : DnsText

    companion object {
        /** English text of [systemSummary] with the bypass on. */
        const val SYSTEM_AUTO = "System DNS · auto bypass for blocked sites"

        @Volatile private var chosen: DnsText? = null

        /**
         * The text in use: the app's once it set it, [English] before. Read through a getter, not stored as the
         * starting value: [English] implements this interface, and a starting value would make the two class
         * initialisers wait on each other (touching [English] first left this null).
         */
        var active: DnsText
            get() = chosen ?: English
            set(value) { chosen = value }
    }
}
