/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.backup

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import dev.asfakul.yumeiro.sources.servers.HomeServers
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipInputStream

/** SO-16: a backup without a password carries no home-server token in saved links; a locked one keeps them. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BackupServerTokenTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private val poster = "http://10.9.9.9:8096/Items/so16/Images/Primary?maxHeight=600&quality=85"
    private val addon = "https://addon.example/so16/manifest.json?api_key=mine"

    private fun setUp() {
        val server = HomeServers.Server(id = "so16", kind = HomeServers.Kind.JELLYFIN, name = "Home", url = "http://10.9.9.9:8096")
        File(ctx.filesDir, "servers").mkdirs()
        File(ctx.filesDir, "servers/servers.json").writeText(Json.encodeToString(ListSerializer(HomeServers.Server.serializer()), listOf(server)))
        File(ctx.filesDir, "online_history.json").writeText("""[{"poster":"$poster&ApiKey=secret-a","addon":"$addon"}]""")
        ctx.getSharedPreferences("mt_player", Context.MODE_PRIVATE).edit().putString("so16", "$poster&ApiKey=secret-b").commit()
    }

    private fun zipText(bytes: ByteArray): String {
        val sb = StringBuilder()
        ZipInputStream(bytes.inputStream()).use { z -> while (z.nextEntry != null) sb.append(z.readBytes().decodeToString()).append('\n') }
        return sb.toString()
    }

    @Test fun aBackupWithoutPasswordHasNoServerToken() = runBlocking {
        setUp()
        val out = ByteArrayOutputStream()
        Backup.export(ctx, out, Backup.Section.entries.toSet() - Backup.Section.EXTENSION_FILES)
        val text = zipText(out.toByteArray())
        assertTrue("the history is in the backup", "Items/so16" in text)
        assertFalse("no token in a history file", "secret-a" in text)
        assertFalse("no token in a setting", "secret-b" in text)
        assertTrue("another link keeps its own key", "api_key=mine" in text)
    }

    @Test fun aLockedBackupKeepsTheLinksAsTheyAre() {
        setUp()
        val files = File(ctx.filesDir, "online_history.json").readText()
        assertTrue("secret-a" in files)
        val locked = Backup.prefsSnapshot(ctx, Backup.Section.entries.toSet()).toString()
        assertTrue("a password-locked backup keeps the link", "secret-b" in locked)
    }
}
