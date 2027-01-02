/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.sources.servers

import android.content.Context
import android.net.Uri

/**
 * SO-16: Jellyfin, Emby and Plex posters without the sign-in token.
 *
 * A poster address is kept with search results, history and library entries, and from there it goes into backups. So
 * the providers give posters without the token, and [Mapper] adds the open profile's token for that server only when
 * the picture is loaded (the way `MusicServer.ArtMapper` does for music covers). Streams and subtitles keep the token
 * in the address: players cannot send headers, and those addresses are not saved.
 */
object HomeServerArt {
    /** Query names that carry a home-server token in an address. */
    internal val TOKEN_NAMES = listOf("X-Plex-Token", "ApiKey", "api_key")

    /** The token query (`name=token`) to add to [url], or null when [url] is not a poster of one of [servers]. */
    internal fun tokenQuery(url: String, servers: List<HomeServers.Server>, secret: (HomeServers.Server) -> String): String? {
        val server = servers.takeUnless { hasToken(url) }?.firstOrNull { it.kind in TOKEN_KINDS && isPoster(url, it) } ?: return null
        val name = if (server.kind == HomeServers.Kind.PLEX) "X-Plex-Token" else JellyfinClient.tokenParam(server.kind)
        return secret(server).takeIf { it.isNotBlank() }?.let { "$name=" + Uri.encode(it) }
    }

    /** [url] with the token added when it is a poster of a saved server; null otherwise (Coil then loads it as it is). */
    internal fun withToken(url: String, servers: List<HomeServers.Server>, secret: (HomeServers.Server) -> String): String? =
        tokenQuery(url, servers, secret)?.let { q -> url + (if ('?' in url) "&" else "?") + q }

    private val TOKEN_KINDS = setOf(HomeServers.Kind.JELLYFIN, HomeServers.Kind.EMBY, HomeServers.Kind.PLEX)

    private fun isPoster(url: String, s: HomeServers.Server): Boolean {
        val base = s.url.trimEnd('/')
        if (base.isEmpty() || !url.startsWith("$base/")) return false
        val path = url.substring(base.length).substringBefore('?')
        return if (s.kind == HomeServers.Kind.PLEX) path == "/photo/:/transcode" else path.startsWith("/Items/") && "/Images/" in path
    }

    private fun hasToken(url: String): Boolean {
        val query = url.substringAfter('?', "")
        return query.split('&').any { p -> TOKEN_NAMES.any { p.startsWith("$it=") } }
    }

    /** The addresses of every profile's saved servers, read from `servers.json` (a backup without a password takes their tokens out of saved links). */
    fun savedUrls(context: Context): List<String> {
        val file = java.io.File(java.io.File(context.applicationContext.filesDir, "servers"), "servers.json")
        val list = dev.asfakul.yumeiro.data.SafeJsonFile.read(file) {
            JSON.decodeFromString(kotlinx.serialization.builtins.ListSerializer(HomeServers.Server.serializer()), it)
        }.value.orEmpty()
        return list.map { it.url.trimEnd('/') }.filter { it.isNotEmpty() }.distinct()
    }

    private val JSON = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }

    /** Coil: adds the token to a saved server's poster (see [HomeServerArt]). */
    class Mapper : coil.map.Mapper<String, Uri> {
        private val opened = java.util.concurrent.ConcurrentHashMap<String, String>()

        override fun map(data: String, options: coil.request.Options): Uri? {
            val servers = if (data.startsWith("http")) runCatching { HomeServers.servers.value }.getOrDefault(emptyList()) else emptyList()
            if (servers.isEmpty()) return null
            // The sealed secret is the key, so a new sign-in opens the new token; opening once per server keeps Keystore work off every poster.
            return withToken(data, servers) { s -> opened.getOrPut(s.secret) { s.secretPlain() } }?.let(Uri::parse)
        }
    }
}
