/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.network

import dev.asfakul.yumeiro.R
import dev.asfakul.yumeiro.l10n.tr

/**
 * Restructure P2-9b: the DNS choices' text in the app's language, for :core-network's [DnsText] (set at start-up).
 * The labels are made once, the first time any is shown, as the enums made them once before; a language change
 * restarts the app, so they are never mixed. The summary is made each time, as before.
 */
internal object DnsTextTr : DnsText {
    private val providers by lazy {
        DnsProvider.entries.associateWith { p -> if (p == DnsProvider.SYSTEM) tr(R.string.system_dns, "System DNS") else p.englishLabel }
    }

    private val transports by lazy {
        DnsTransport.entries.associateWith { t ->
            when (t) {
                DnsTransport.DOH -> tr(R.string.dns_over_https, "DNS over HTTPS") to
                    tr(R.string.encrypted_port_443_works_on_most, "Encrypted, port 443 — works on most networks")
                DnsTransport.DOT -> tr(R.string.dns_over_tls, "DNS over TLS") to
                    tr(R.string.encrypted_port_853_may_be_blocked, "Encrypted, port 853 — may be blocked on some networks")
                DnsTransport.PLAIN -> tr(R.string.plain_dns, "Plain DNS") to
                    tr(R.string.unencrypted_udp_port_53_fastest_visible, "Unencrypted UDP port 53 — fastest, visible to the network")
            }
        }
    }

    private val modes by lazy {
        DnsMode.entries.associateWith { m ->
            when (m) {
                DnsMode.FALLBACK -> tr(R.string.only_when_system_dns_fails, "Only when system DNS fails")
                DnsMode.ALWAYS -> tr(R.string.always_use_it, "Always use it")
            }
        }
    }

    override fun label(provider: DnsProvider): String = providers.getValue(provider)
    override fun label(transport: DnsTransport): String = transports.getValue(transport).first
    override fun description(transport: DnsTransport): String = transports.getValue(transport).second
    override fun label(mode: DnsMode): String = modes.getValue(mode)

    override fun systemSummary(auto: Boolean): String =
        if (auto) tr(R.string.system_dns_auto_bypass_for_blocked, "System DNS · auto bypass for blocked sites") else tr(R.string.system_dns, "System DNS")
}
