/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.sources.ecosystem

import dev.asfakul.yumeiro.sources.SourceHub
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

private val LUA_GLOBAL = Regex("(?m)^\\s*(id|name|version|baseUrl|language|icon|content_type)\\s*=\\s*[\"']([^\"'\\n]*)[\"']")
private val LUA_FN = Regex("(?m)^\\s*function\\s+(getCatalogList|getChapterText|getVideoList|getPageList)\\s*\\(")
private val REQUIRE_LIB = Regex("require_lib\\s*\\(\\s*[\"']([a-z0-9_]+)[\"']")

/**
 * #109 item 6: MiruTime repositories. A language index lists `sources` (one `.lua` each, `content_type` manga /
 * video / novel by default, `requires` = shared libraries); the root index lists `languages` (child indexes) and
 * `libraries` (id, url, sha256). A single plugin `.lua` reads as a one-plugin repository.
 */
object MiruIndexParser : ManifestParser {
    override val format = "mirutime-index"
    const val FILE = "plugin.lua"
    const val LIBS = "libs"
    const val MAX_LIBS = 200

    private fun sources(root: JsonElement) = with(RepoFormats) {
        ((root as? JsonObject)?.get("sources") ?: JsonArray(emptyList())).objects().filter { o -> o.s("id") != null && o.s("url")?.substringBefore('?')?.endsWith(".lua") == true }
    }

    private fun languages(root: JsonElement) = with(RepoFormats) {
        ((root as? JsonObject)?.get("languages") as? JsonObject).orEmpty().values.mapNotNull { (it as? JsonObject)?.s("url") }
    }

    override fun accepts(root: JsonElement): Boolean = sources(root).isNotEmpty() || languages(root).isNotEmpty()

    /** `libraries:` of a root index → id → `{url, sha256}` (resolved against [sourceUrl]). */
    fun libraries(root: JsonElement, sourceUrl: String): JsonObject = with(RepoFormats) {
        val list = ((root as? JsonObject)?.get("libraries") ?: JsonArray(emptyList())).objects().take(MAX_LIBS)
        JsonObject(list.mapNotNull { o ->
            val id = o.s("id")?.takeIf { MiruHost.LIB_ID.matches(it) } ?: return@mapNotNull null
            val url = o.s("url") ?: return@mapNotNull null
            id to JsonObject(listOfNotNull("url" to JsonPrimitive(resolve(sourceUrl, url)), o.s("sha256")?.let { "sha256" to JsonPrimitive(it.lowercase()) }).toMap())
        }.toMap())
    }

    override fun parse(root: JsonElement, sourceUrl: String): ParsedRepo = with(RepoFormats) {
        val o = root as JsonObject
        val libs = libraries(root, sourceUrl)
        val plugins = sources(root).take(SkyStreamRepoParser.MAX_PLUGINS).map { s -> entry(s, sourceUrl, libs) }.distinctBy { it.id }
        val name = o.s("name")?.let { "MiruTime · $it" } ?: "MiruTime sources"
        ParsedRepo(SourceHub.Ecosystem.MIRUTIME, format, name, plugins, languages(root).map { resolve(sourceUrl, it) })
    }

    fun entry(s: JsonObject, sourceUrl: String, libs: JsonObject): PluginEntry = with(RepoFormats) {
        val kind = s.s("content_type")?.lowercase() ?: "novel"
        val meta = LinkedHashMap<String, JsonElement>(s)
        if (libs.isNotEmpty()) meta[LIBS] = libs
        PluginEntry(
            id = safeId(s.s("id")!!), name = s.s("name") ?: s.s("id")!!, version = s.s("version") ?: "0",
            files = mapOf(FILE to resolve(sourceUrl, s.s("url")!!)),
            types = listOf(kind) + (if (s.b("nsfw") == true || s.b("adult") == true) listOf("nsfw") else emptyList()),
            lang = s.s("language")?.take(40), icon = s.s("icon")?.let { resolve(sourceUrl, it) }, sha256 = s.s("sha256")?.lowercase(),
            meta = JsonObject(meta),
        )
    }

    /** A plugin file itself (MiruTime users share single `.lua` links): its globals give the entry. */
    fun single(code: String, sourceUrl: String): ParsedRepo? {
        val g = LUA_GLOBAL.findAll(code).associate { it.groupValues[1] to it.groupValues[2] }
        val id = g["id"] ?: sourceUrl.substringBefore('?').substringAfterLast('/').removeSuffix(".lua").takeIf { it.isNotBlank() }
        if (LUA_FN.find(code) == null || id == null) return null
        val s = JsonObject(g.mapValues { JsonPrimitive(it.value) } + ("id" to JsonPrimitive(id)) + ("url" to JsonPrimitive(sourceUrl)))
        val e = entry(s, sourceUrl, JsonObject(emptyMap()))
        return ParsedRepo(SourceHub.Ecosystem.MIRUTIME, format, "MiruTime · ${e.name}", listOf(e))
    }

    /** Library ids [code] loads with a literal `require_lib("id")`. */
    fun requiredLibs(code: String): Set<String> = REQUIRE_LIB.findAll(code).map { it.groupValues[1] }.toSet()

    /** Whether [code] reads like a MiruTime index or plugin (Universal add sniffing). */
    fun looksLike(code: String): Boolean = LUA_FN.find(code) != null ||
        ("sources:" in code && ".lua" in code) || code.trimStart().startsWith("languages:")
}
