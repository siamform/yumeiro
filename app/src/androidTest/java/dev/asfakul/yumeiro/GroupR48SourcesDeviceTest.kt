/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.lagradost.cloudstream3.APIHolder
import dev.asfakul.yumeiro.online.ExtensionManager
import dev.asfakul.yumeiro.online.LinkEvent
import dev.asfakul.yumeiro.online.OnlineLink
import dev.asfakul.yumeiro.online.OnlineRepository
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * r48 items 14/20 (and 1/5): real CloudStream extensions run the whole way through Yumeiro's own pipeline (search →
 * title page → links) and the first links are fetched the way the player asks for them (its headers and referer).
 *
 * The sites behind the extensions change every day, so a site that is down or returns nothing is logged, not
 * failed. What fails: a compatibility error inside Yumeiro (missing class or method, wrong API), or no extension at
 * all reaching a link that answers.
 */
@RunWith(AndroidJUnit4::class)
class GroupR48SourcesDeviceTest {
    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val http = OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(20, TimeUnit.SECONDS).build()

    private fun compat(t: Throwable): Boolean = generateSequence(t) { it.cause }.any {
        it is LinkageError || it is ClassCastException || it is AbstractMethodError ||
            (it.message ?: "").contains("needs CloudStream features")
    }

    /** First bytes of [l] with the player's headers: HTTP code and whether it looks like media. */
    private fun probe(l: OnlineLink): String = runCatching {
        val b = Request.Builder().url(l.url)
        l.headers.forEach { (k, v) -> runCatching { b.header(k, v) } }
        l.referer?.takeIf { it.isNotBlank() && l.headers.keys.none { it.equals("Referer", true) } }?.let { b.header("Referer", it) }
        b.header("Range", "bytes=0-2047")
        http.newCall(b.build()).execute().use { r ->
            val head = r.body?.byteStream()?.let { s -> ByteArray(2048).let { buf -> val n = s.read(buf); if (n > 0) buf.copyOf(n) else ByteArray(0) } } ?: ByteArray(0)
            val text = String(head, Charsets.ISO_8859_1)
            val media = text.startsWith("#EXTM3U") || text.contains("<MPD") || (head.size > 8 && (text.substring(4, 8) == "ftyp" || head[0] == 0x47.toByte() || head[0] == 0x1a.toByte()))
            "HTTP ${r.code}${if (media) " media" else ""}"
        }
    }.getOrElse { "error ${it.javaClass.simpleName}: ${it.message?.take(80)}" }

    @Test fun realExtensionsSearchOpenAndPlay() = runBlocking<Unit> {
        ExtensionManager.start(ctx); ExtensionManager.ensureLoaded(ctx)
        val compatFailures = mutableListOf<String>()
        var playable = 0
        for ((name, url, query) in CASES) {
            val before = APIHolder.allProviders.toList().toSet()
            val inst = runCatching { ExtensionManager.installFromUrl(ctx, url, dev.asfakul.yumeiro.online.ExtensionReview.Mode.AUTO) }
            inst.exceptionOrNull()?.let { t ->
                if (compat(t)) compatFailures += "$name install: $t"
                Log.w("MTDeviceTest", "R48_14 $name install: $t"); continue
            }
            val apis = (APIHolder.allProviders.toList() - before).ifEmpty { APIHolder.allProviders.filter { it.name.contains(name, true) } }
            for (api in apis.take(2)) {
                val step = runCatching {
                    val hits = withTimeoutOrNull(60_000) { OnlineRepository.searchPage(api, query, 1) }.orEmpty()
                    Log.i("MTDeviceTest", "R48_14 ${api.name}: search '$query' → ${hits.size}")
                    val hit = hits.firstOrNull() ?: return@runCatching
                    val d = withTimeoutOrNull(60_000) { OnlineRepository.load(api, hit.url) } ?: run { Log.w("MTDeviceTest", "R48_14 ${api.name}: load timed out"); return@runCatching }
                    val data = d.playData ?: d.episodes.values.firstOrNull()?.firstOrNull()?.data
                    Log.i("MTDeviceTest", "R48_14 ${api.name}: '${d.name}' versions=${d.episodes.keys} episodes=${d.episodes.values.sumOf { it.size }}")
                    if (data == null) return@runCatching
                    val events = withTimeoutOrNull(120_000) { OnlineRepository.links(api, data).takeWhile { it !is LinkEvent.Done }.toList() }.orEmpty()
                    val links = events.filterIsInstance<LinkEvent.Link>().map { it.link }
                    Log.i("MTDeviceTest", "R48_14 ${api.name}: ${links.size} links, ${events.count { it is LinkEvent.Subtitle }} subtitles, skipped=${events.filterIsInstance<LinkEvent.Skipped>().map { it.reason }.distinct().take(4)}")
                    for (l in OnlineRepository.sortLinks(links).take(4)) {
                        val p = probe(l)
                        Log.i("MTDeviceTest", "R48_14 ${api.name}: ${l.source} ${l.quality}p hls=${l.isHls} → $p")
                        if (p.startsWith("HTTP 2") && p.endsWith("media")) playable++
                    }
                }
                step.exceptionOrNull()?.let { t ->
                    if (compat(t)) { compatFailures += "${api.name}: $t"; Log.e("MTDeviceTest", "R48_14 ${api.name} compat", t) }
                    else Log.w("MTDeviceTest", "R48_14 ${api.name}: ${if (t is IOException) "network" else "site"}: $t")
                }
            }
        }
        Log.i("MTDeviceTest", "R48_14_RESULT ${if (compatFailures.isEmpty() && playable > 0) "PASS" else "FAIL"} playable=$playable compat=$compatFailures")
        assertTrue("compatibility failures: $compatFailures", compatFailures.isEmpty())
        assertTrue("no extension reached a playable link", playable > 0)
    }

    companion object {
        val CASES = listOf(
            Triple("StreamPlay", "https://raw.githubusercontent.com/phisher98/cloudstream-extensions-phisher/builds/StreamPlay.cs3", "Inception"),
            Triple("CineStream", "https://raw.githubusercontent.com/SaurabhKaperwan/CSX/builds/CineStream.cs3", "Inception"),
            Triple("AniKoto", "https://raw.githubusercontent.com/NivinCNC/CNCVerse-Cloud-Stream-Extension/builds/AniKoto.cs3", "Frieren"),
            Triple("MovieBox", "https://raw.githubusercontent.com/NivinCNC/CNCVerse-Cloud-Stream-Extension/builds/MovieBoxProvider.cs3", "Inception"),
            // r50 item 14: the rest of the owner's list that is public (PenguPlay needs a personal signed-in URL: manual).
            Triple("Eclipsia", "https://cs.eclipsia.dpdns.org/eclipsia.cs3", "Inception"),
            Triple("Way2Movies", "https://raw.githubusercontent.com/kotlinsyd/plaviohd/builds/Way2Movies.cs3", "Inception"),
        )
    }
}
