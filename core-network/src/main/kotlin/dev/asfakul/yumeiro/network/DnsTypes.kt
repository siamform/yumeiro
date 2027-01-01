/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.network

// Restructure P2-9b: the DNS choices and settings value, moved unchanged from :app's NetworkSettings.kt (which keeps
// the saved preferences). The shown text moved out to DnsText, because translations are app resources.

/**
 * Public DNS resolvers that can be used instead of (or as a fallback for) the system resolver.
 *
 * These are plain DNS services: no VPN, no account and no Cloudflare WARP / paid plan involved.
 * [bootstrap] holds the resolver's own IP addresses so it can be reached without DNS.
 * Restructure P2-9b: the shown name is [label] ([DnsText]); [englishLabel] is its English text.
 */
enum class DnsProvider(
    val englishLabel: String,
    val primaryIp: String,
    val bootstrap: List<String>,
    /** DNS-over-HTTPS endpoint (RFC 8484). */
    val dohUrl: String?,
    /** Hostname on the resolver's TLS certificate, used for DNS-over-TLS (RFC 7858). */
    val tlsHost: String?,
) {
    SYSTEM("System DNS", "", emptyList(), null, null),
    CLOUDFLARE("Cloudflare", "1.1.1.1", listOf("1.1.1.1", "1.0.0.1", "2606:4700:4700::1111", "2606:4700:4700::1001"),
        "https://cloudflare-dns.com/dns-query", "cloudflare-dns.com"),
    QUAD9("Quad9", "9.9.9.9", listOf("9.9.9.9", "149.112.112.112", "2620:fe::fe", "2620:fe::9"),
        "https://dns.quad9.net/dns-query", "dns.quad9.net"),
    GOOGLE("Google", "8.8.8.8", listOf("8.8.8.8", "8.8.4.4", "2001:4860:4860::8888", "2001:4860:4860::8844"),
        "https://dns.google/dns-query", "dns.google"),
    // r57 network parity (owner directive 22:39): the fourth resolver the reference apps offer.
    ADGUARD("AdGuard", "94.140.14.14", listOf("94.140.14.14", "94.140.15.15", "2a10:50c0::ad1:ff", "2a10:50c0::ad2:ff"),
        "https://dns.adguard-dns.com/dns-query", "dns.adguard-dns.com"),
    ;

    /** The name shown to the user, in the app's language ([DnsText.active]). */
    val label: String get() = DnsText.active.label(this)
}

/** How the alternative resolver is reached. Encrypted transports hide lookups from the network. */
enum class DnsTransport(val englishLabel: String, val englishDescription: String) {
    DOH("DNS over HTTPS", "Encrypted, port 443 — works on most networks"),
    DOT("DNS over TLS", "Encrypted, port 853 — may be blocked on some networks"),
    PLAIN("Plain DNS", "Unencrypted UDP port 53 — fastest, visible to the network"),
    ;

    /** The name shown to the user ([DnsText.active]). */
    val label: String get() = DnsText.active.label(this)

    /** The one-line explanation shown under the choice ([DnsText.active]). */
    val description: String get() = DnsText.active.description(this)
}

/** When the alternative resolver is used. */
enum class DnsMode(val englishLabel: String) {
    /** System DNS first; the alternative is tried only after a real resolution failure. */
    FALLBACK("Only when system DNS fails"),
    /** Every lookup goes to the alternative resolver (system DNS is the safety net). */
    ALWAYS("Always use it"),
    ;

    /** The name shown to the user ([DnsText.active]). */
    val label: String get() = DnsText.active.label(this)
}

data class DnsConfig(
    val provider: DnsProvider = DnsProvider.SYSTEM,
    val transport: DnsTransport = DnsTransport.DOH,
    val mode: DnsMode = DnsMode.FALLBACK,
    /**
     * With System DNS: detect hosts the current network blocks (no answer, sinkhole address, or
     * connections reset right after a system lookup) and quietly resolve them over encrypted DNS
     * (Cloudflare → Quad9 → Google). On by default; nothing changes for hosts that work.
     */
    val auto: Boolean = true,
    /**
     * NBUG-6 (ADR-046) "Automatic DNS fallback", default Off. With System DNS: when the system
     * resolver itself fails or times out, ask 1.1.1.1 and then 9.9.9.9 in turn (3.5 s each, never at
     * once) and keep the one that answered for the rest of the session. Kill switch
     * `nbug6_dns_fallback`.
     */
    val fallback: Boolean = false,
    /**
     * ONLINE-INIT-1 (R19): true only for the built-in default (Cloudflare DoH, never saved by the user). Each
     * Cloudflare lookup then has the short [SmartDns.FALLBACK_ATTEMPT_MS] budget before system DNS answers, so
     * Cloudflare being slow or unreachable cannot hold startup (field run 45115735797: a dead 1.1.1.1 connection
     * held the first lookups 5.5 s). Not saved; a choice the user saves keeps the normal timeouts.
     */
    val quick: Boolean = false,
) {
    val usesAlternative: Boolean get() = provider != DnsProvider.SYSTEM
    val summary: String get() = if (!usesAlternative) DnsText.active.systemSummary(auto) else "${provider.label} (${provider.primaryIp}) · ${transport.label} · ${mode.label.lowercase()}"
}
