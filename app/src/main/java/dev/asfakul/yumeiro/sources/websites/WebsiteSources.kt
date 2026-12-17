/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.sources.websites

import android.content.Context
import android.util.Log
import dev.asfakul.yumeiro.R
import dev.asfakul.yumeiro.l10n.tr
import dev.asfakul.yumeiro.profiles.ProfileScope
import dev.asfakul.yumeiro.sources.SourceHub
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import java.io.File

/**
 * Item 33, Universal Web Extension: websites the user added as sources ("Add anything" or
 * Sources → Websites). Each becomes a [WebsiteProvider] in every place a video source shows
 * (browse, search, details, player, history). Kept in filesDir/websites/sites.json per profile
 * (same rules as Stremio add-ons); nothing is pre-installed. Removing a site removes its source.
 */
object WebsiteSources {
    private const val TAG = "WebsiteSources"
    internal const val PLUGIN_PREFIX = "yumeiro-bridge:website:"
    private const val BRIDGE = "websites"

    private val _sites = MutableStateFlow<List<SiteProbe.Profile>>(emptyList())
    val sites: StateFlow<List<SiteProbe.Profile>> = _sites.asStateFlow()

    private val lock = Any()
    @Volatile private var started = false
    @Volatile private var appContext: Context? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val listSer = ListSerializer(SiteProbe.Profile.serializer())

    private fun file(context: Context) = File(File(context.filesDir, "websites").apply { mkdirs() }, "sites.json")

    internal fun contextOrNull(): Context? = appContext

    fun start(context: Context) {
        if (started) return
        started = true
        val app = context.applicationContext
        appContext = app
        scope.launch {
            val saved = savedAll(app)
            val (mine, _, gone) = ProfileScope.splitAll(app, ProfileScope.WEBSITES, saved) { it.base }
            synchronized(lock) {
                if (gone.isNotEmpty()) save(app, saved - gone.toSet())
                _sites.update { cur -> (mine + cur).distinctBy { it.base } }
            }
            publish()
        }
    }

    /** Reads [raw]'s home page and adds it as a source. Fails with the reason when it isn't a site with titles. */
    suspend fun add(context: Context, raw: String): Result<SiteProbe.Profile> = withContext(Dispatchers.IO) {
        runCatching {
            if (!started) start(context)
            val url = SiteText.withScheme(raw).let { if (SiteText.host(it) != null && it.count { c -> c == '/' } <= 2) "$it/" else it }
            val (html, finalUrl) = SiteHttp.page(url, null)
            when (val r = SiteProbe.probe(html, finalUrl)) {
                is SiteProbe.Result.Ok -> r.profile.also { keep(context, it) }
                is SiteProbe.Result.NotASite -> error(reason(r.why))
            }
        }
    }

    fun reason(why: SiteProbe.Why): String = when (why) {
        SiteProbe.Why.BROWSER_CHECK -> tr(R.string.ws_browser_check, "This website shows a browser check first, so Yumeiro can't read its pages yet.")
        SiteProbe.Why.NO_TITLES -> tr(R.string.ws_no_titles, "Yumeiro couldn't find movies or shows on this website's front page.")
    }

    private fun keep(context: Context, p: SiteProbe.Profile) {
        synchronized(lock) {
            _sites.update { cur -> cur.filterNot { it.base == p.base } + p }
            save(context, savedAll(context).filterNot { it.base == p.base } + p)
        }
        ProfileScope.claim(context, ProfileScope.WEBSITES, p.base)
        publish()
    }

    fun remove(context: Context, base: String) {
        synchronized(lock) {
            if (!ProfileScope.release(context, ProfileScope.WEBSITES, base)) save(context, savedAll(context).filterNot { it.base == base })
            _sites.update { cur -> cur.filterNot { it.base == base } }
        }
        publish()
    }

    private fun savedAll(context: Context): List<SiteProbe.Profile> =
        dev.asfakul.yumeiro.data.SafeJsonFile.read(file(context)) { WebsiteProvider.json.decodeFromString(listSer, it) }.value.orEmpty()

    private fun save(context: Context, list: List<SiteProbe.Profile>) =
        dev.asfakul.yumeiro.data.SafeJsonFile.write(file(context), WebsiteProvider.json.encodeToString(listSer, list.distinctBy { it.base }))

    private fun publish() {
        val taken = HashSet<String>()
        val apis = _sites.value.map { WebsiteProvider(it, SourceHub.uniqueName(it.name, null, taken).also(taken::add)) }
        SourceHub.publishVideo(BRIDGE, SourceHub.Ecosystem.WEBSITE, apis)
        Log.i(TAG, "published ${apis.size} websites")
    }
}
