/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.sources.servers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** SO-16: posters are kept without the token; the image loader adds it for a saved server only. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class HomeServerArtTest {
    private val jelly = HomeServers.Server(id = "j", kind = HomeServers.Kind.JELLYFIN, name = "J", url = "http://10.0.0.2:8096/")
    private val emby = HomeServers.Server(id = "e", kind = HomeServers.Kind.EMBY, name = "E", url = "http://emby.lan")
    private val plex = HomeServers.Server(id = "p", kind = HomeServers.Kind.PLEX, name = "P", url = "http://10.0.0.3:32400")
    private val servers = listOf(jelly, emby, plex)
    private val secret: (HomeServers.Server) -> String = { "tok-" + it.id }

    @Test fun addsTheRightTokenToEachServersPosters() {
        assertEquals("http://10.0.0.2:8096/Items/1/Images/Primary?maxHeight=600&quality=85&ApiKey=tok-j",
            HomeServerArt.withToken("http://10.0.0.2:8096/Items/1/Images/Primary?maxHeight=600&quality=85", servers, secret))
        assertEquals("http://emby.lan/Items/1/Images/Backdrop?api_key=tok-e",
            HomeServerArt.withToken("http://emby.lan/Items/1/Images/Backdrop", servers, secret))
        assertEquals("http://10.0.0.3:32400/photo/:/transcode?width=400&url=%2Fa&X-Plex-Token=tok-p",
            HomeServerArt.withToken("http://10.0.0.3:32400/photo/:/transcode?width=400&url=%2Fa", servers, secret))
    }

    @Test fun leavesOtherAddressesAlone() {
        // Another site, a stream of the server, a poster that already has a token, a look-alike host.
        assertNull(HomeServerArt.withToken("https://image.tmdb.org/t/p/w500/a.jpg", servers, secret))
        assertNull(HomeServerArt.withToken("http://10.0.0.2:8096/Videos/1/stream?static=true", servers, secret))
        assertNull(HomeServerArt.withToken("http://10.0.0.2:8096/Items/1/Images/Primary?ApiKey=old", servers, secret))
        assertNull(HomeServerArt.withToken("http://emby.lan.evil.example/Items/1/Images/Primary", servers, secret))
        assertNull(HomeServerArt.withToken("http://10.0.0.2:8096/Items/1/Images/Primary", servers) { "" })
    }
}
