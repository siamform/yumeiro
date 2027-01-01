/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.network

import android.content.Context
import androidx.annotation.VisibleForTesting
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Persisted network preferences (Settings → Network). System DNS is the default. */
object NetworkSettings {
    private const val PREFS = "mt_network"
    private val _dns = MutableStateFlow(DnsConfig())
    val dns: StateFlow<DnsConfig> = _dns.asStateFlow()
    @Volatile private var loaded = false
    @Volatile private var prefs: android.content.SharedPreferences? = null
    private const val BYPASS_KEY = "dns_bypass_hosts"

    /** Remembers which hosts needed the DNS bypass, so the next launch goes straight to it. */
    internal fun saveBypass(hosts: Set<String>) {
        prefs?.edit()?.putStringSet(BYPASS_KEY, HashSet(hosts))?.apply()
    }

    @Volatile private var app: Context? = null

    // Restructure P2-9c: this object is in :core-android-network, and the two feature flags it reads live in :app
    // (FeatureFlags). :app sets these in MTApplication.onCreate, before attach() and before anything can call init()
    // (screens, PrefsWarmup and StreamResolver all run later). The defaults are the flags' own defaults.
    /** NBUG-6 kill switch (FeatureFlags.Flag.DNS_FALLBACK, default on). */
    @Volatile var dnsFallbackFlag: (Context) -> Boolean = { true }
    /** OWN-7 (FeatureFlags.Flag.CLOUDFLARE_DEFAULT_DNS, default off). */
    @Volatile var cloudflareDefaultFlag: (Context) -> Boolean = { false }

    /**
     * G12 X11-2: called first thing in Application.onCreate (no disk access). Requests made before
     * any screen called [init] used the default DNS settings and an empty bypass list; now the first
     * DNS lookup loads the user's settings on the OkHttp thread that needs them ([ensureLoaded]).
     */
    fun attach(context: Context) { app = context.applicationContext ?: context }

    /** NBUG-6: the kill switch; true when no context is attached (unit tests drive [SmartDns] directly). */
    internal fun fallbackAllowed(): Boolean = app?.let { dnsFallbackFlag(it) } ?: true

    /** Loads the settings if [attach] was called and nothing loaded them yet. Disk read: off main. */
    fun ensureLoaded() { if (!loaded) app?.let { init(it) } }

    /**
     * CI-DNS-RACE (unit run 44894173529, Nbug6FallbackTest): [init] read the prefs and then wrote [dns] without
     * looking again, so a setting saved while the prefs were being read (PrefsWarmup / StreamResolver load them on a
     * background thread) was overwritten with the old stored one. Writes now go through [writeLock] (no disk inside):
     * the stored value applies only if nothing was set meanwhile.
     */
    private val writeLock = Any()
    /** Test hook: runs after [init] read the prefs, before it writes. */
    @VisibleForTesting
    @Volatile var afterPrefsReadForTests: (() -> Unit)? = null

    /** CI-DNS-RACE-2: bumped by [resetForTests]; an init that started before a reset must not write after it. */
    @Volatile private var generation = 0

    @Synchronized
    fun init(context: Context) {
        if (loaded) return
        val gen = generation
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val stored = if (!p.contains("dns_provider")) freshDefault(context) else DnsConfig(
            provider = enumOr(p.getString("dns_provider", null), DnsProvider.SYSTEM),
            transport = enumOr(p.getString("dns_transport", null), DnsTransport.DOH),
            mode = enumOr(p.getString("dns_mode", null), DnsMode.FALLBACK),
            auto = p.getBoolean("dns_auto", true),
            fallback = p.getBoolean("dns_fallback_auto", false),
        )
        val bypass = p.getStringSet(BYPASS_KEY, emptySet()).orEmpty()
        afterPrefsReadForTests?.invoke()
        prefs = p
        SmartDns.restoreBypass(bypass)
        synchronized(writeLock) { if (!loaded && gen == generation) { _dns.value = stored; loaded = true } }
    }

    /**
     * OWN-7 / OWN-2: the settings used when the user never saved a DNS choice (fresh install, or an update from a
     * version where they kept the default). Before, that was System DNS + auto bypass, and on networks whose DNS
     * blocks or hijacks the sources' hosts in a way the bypass does not notice, online features failed until the
     * user picked a resolver in Settings → Network (the setup guide's "Set up DNS" step). Now Cloudflare
     * DNS-over-HTTPS answers, system DNS is the safety net when Cloudflare can't be reached, and LAN names still
     * use system DNS. A saved choice (any [setDns]) is always kept. Kill switch: FeatureFlags.Flag.CLOUDFLARE_DEFAULT_DNS
     * ([cloudflareDefaultFlag]).
     */
    @VisibleForTesting
    fun freshDefault(context: Context): DnsConfig =
        if (cloudflareDefaultFlag(context))
            DnsConfig(provider = DnsProvider.CLOUDFLARE, transport = DnsTransport.DOH, mode = DnsMode.ALWAYS, quick = true)
        else DnsConfig()

    fun setDns(context: Context, config: DnsConfig) {
        synchronized(writeLock) { _dns.value = config.copy(quick = false); loaded = true }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("dns_provider", config.provider.name)
            .putString("dns_transport", config.transport.name)
            .putString("dns_mode", config.mode.name)
            .putBoolean("dns_auto", config.auto)
            .putBoolean("dns_fallback_auto", config.fallback)
            .apply()
        SmartDns.clearCache()
    }

    /** For tests. */
    @VisibleForTesting
    fun setForTests(config: DnsConfig) { synchronized(writeLock) { _dns.value = config; loaded = true }; SmartDns.clearCache() }
    @VisibleForTesting
    fun resetForTests() { synchronized(writeLock) { generation++; loaded = false }; app = null; prefs = null; _dns.value = DnsConfig(); SmartDns.clearCache() }

    private inline fun <reified T : Enum<T>> enumOr(name: String?, default: T): T =
        runCatching { enumValueOf<T>(name ?: return default) }.getOrDefault(default)

    // Restructure P2-9b: SmartDns and AutoBypassInterceptor are in :core-network and read the settings through
    // DnsEnvironment, set here when this object is first used. Before that they see what this object would have
    // given them (the defaults: DnsConfig(), nothing loaded, fallback allowed, no prefs to save to).
    init {
        DnsEnvironment.ensureLoaded = ::ensureLoaded
        DnsEnvironment.settings = { dns.value }
        DnsEnvironment.fallbackAllowed = ::fallbackAllowed
        DnsEnvironment.saveBypass = ::saveBypass
    }
}
