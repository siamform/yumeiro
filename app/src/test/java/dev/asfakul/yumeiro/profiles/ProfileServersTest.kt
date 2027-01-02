/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.profiles

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import dev.asfakul.yumeiro.sources.servers.HomeServers
import dev.asfakul.yumeiro.ui.theme.AccentTone
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * BUG-019 (prompt 031): each profile has its own home servers. Before, the one list showed in every profile (a child
 * or locked one included) and played with the sealed token or password of whoever added it. The servers saved before
 * the update are the main profile's. A profile switch restarts the app: HomeServers.resetForTests() + start().
 * Old code: the kid profile sees the main profile's server, and the main profile sees the kid's.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ProfileServersTest {
    private val ctx get() = ApplicationProvider.getApplicationContext<Application>()
    private val dir get() = File(ctx.filesDir, "servers")
    private val json = Json { ignoreUnknownKeys = true }

    private fun server(id: String) = HomeServers.Server(id = id, kind = HomeServers.Kind.WEBDAV, name = id, url = "https://$id.example/dav")
    private fun onDisk(): List<String> =
        json.decodeFromString(ListSerializer(HomeServers.Server.serializer()), File(dir, "servers.json").readText()).map { it.id }.sorted()
    private fun restartAs(id: String) {
        Profiles.select(ctx, id)
        HomeServers.resetForTests(); ProfileScope.resetMemoryForTests()
        HomeServers.start(ctx)
    }
    private fun mine() = HomeServers.servers.value.map { it.id }.sorted()

    @Before fun setUp() {
        dir.deleteRecursively(); Profiles.resetForTests(ctx); ProfileScope.resetForTests(ctx); HomeServers.resetForTests()
    }
    @After fun tearDown() { HomeServers.resetForTests(); ProfileScope.resetForTests(ctx); Profiles.resetForTests(ctx); dir.deleteRecursively() }

    @Test fun eachProfileSeesOnlyItsOwnServers() {
        val kid = Profiles.add(ctx, "Kid", AccentTone.entries.last()).id
        dir.mkdirs()
        File(dir, "servers.json").writeText(json.encodeToString(ListSerializer(HomeServers.Server.serializer()), listOf(server("old"))))

        restartAs(Profiles.DEFAULT)
        assertEquals("a server saved before the update is the main profile's", listOf("old"), mine())
        restartAs(kid)
        assertEquals("the kid profile does not see it", emptyList<String>(), mine())

        HomeServers.keep(ctx, server("kids"))
        assertEquals(listOf("kids"), mine())
        assertEquals("the file keeps both", listOf("kids", "old"), onDisk())
        restartAs(Profiles.DEFAULT)
        assertEquals("the main profile does not see the kid's server", listOf("old"), mine())

        assertTrue(Profiles.remove(ctx, kid))
        restartAs(Profiles.DEFAULT)
        assertEquals(listOf("old"), mine())
        assertEquals("a removed profile's server leaves the file (its sealed secret with it)", listOf("old"), onDisk())

        HomeServers.remove(ctx, "old")
        assertEquals(emptyList<String>(), mine())
        assertEquals(emptyList<String>(), onDisk())
    }

    @Test fun aResetProfileLosesItsServersOnly() {
        val kid = Profiles.add(ctx, "Kid", AccentTone.entries.last()).id
        restartAs(Profiles.DEFAULT); HomeServers.keep(ctx, server("main"))
        restartAs(kid); HomeServers.keep(ctx, server("kids"))
        ProfileScope.removeAllOf(ctx, kid)
        restartAs(kid)
        assertEquals("the reset profile starts without servers", emptyList<String>(), mine())
        restartAs(Profiles.DEFAULT)
        assertEquals(listOf("main"), mine())
        assertEquals(listOf("main"), onDisk())
    }

    @Test fun theLayoutFileIsAProfilesOwn() {
        assertTrue("yu_jf_layout" in ProfilePrefs.SETTINGS)
    }
}
