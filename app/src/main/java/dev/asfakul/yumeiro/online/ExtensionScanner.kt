/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.online

import dev.asfakul.yumeiro.l10n.tr
import dev.asfakul.yumeiro.R
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.zip.ZipInputStream

// Precompiled once (never during composition, scrolling or per call): see docs/STABILITY-R15.md.
private val RX_EXTENSIONSCANNER_1 = Regex("^classes\\d*\\.dex$")

/**
 * Safety check that runs between "download" and "install" for every extension (market, repository,
 * file, link and updates). It never runs the code: it opens the `.cs3` (a zip with `classes.dex` and
 * `manifest.json`), reads the DEX tables of referenced classes, methods and strings, and flags APIs a
 * streaming source has no business using — running shell commands, loading hidden code, reading
 * SMS / contacts / location, recording, installing apps, accessibility control, wiping storage,
 * miners and trackers.
 *
 * The indicator rules are stored as fingerprints, not readable text; see [Dex].
 *
 * It's a static, best-effort check — a clean result means "nothing obviously harmful", not a
 * guarantee — so the UI words it that way. Pure → unit tested with synthetic DEX files.
 */
object ExtensionScanner {

    enum class Level { SAFE, CAUTION, DANGER }

    data class Finding(val level: Level, val title: String, val detail: String)

    data class Report(
        val level: Level,
        val findings: List<Finding>,
        val classes: Int = 0,
        val methods: Int = 0,
        val sizeBytes: Int = 0,
        /** False when the file couldn't be read at all (not a valid extension). */
        val readable: Boolean = true,
    ) {
        val summary: String get() = when {
            !readable -> tr(R.string.this_file_couldnt_be_checked_it, "This file couldn't be checked — it isn't a valid extension")
            level == Level.DANGER -> tr(R.string.possibly_harmful_code_found, "Possibly harmful code found")
            level == Level.CAUTION -> tr(R.string.nothing_harmful_found_but_some_things, "Nothing harmful found, but some things are worth knowing")
            else -> tr(R.string.no_risky_code_found, "No risky code found")
        }
    }

    internal data class Rule(val level: Level, val title: String, val detail: String, val match: (Dex) -> Boolean)

    /**
     * What a DEX file references, reduced to a set of normalised keys and their 64-bit fingerprints.
     *
     * Why fingerprints instead of plain text: the scanner's job is to recognise malware indicators
     * (miner pool schemes, SMS/contacts URIs, device-admin and installer APIs...). Shipping those
     * indicators as plain string constants made Yumeiro's own `classes.dex` look like the thing it
     * was looking for, and antivirus heuristics flagged the app (Kaspersky
     * `HEUR:RiskTool.AndroidOS.Miner`). The rules now hold FNV-1a fingerprints of the indicator keys;
     * the readable indicator list lives in the unit test (`ExtensionScannerTest.INDICATORS`) and in
     * docs/security/AUDIT.md, and the test fails if the two ever drift apart. Detection behaviour is
     * unchanged: every key below is derived from the extension's own DEX tables.
     *
     * Key kinds: `t:` exact type, `c:` outer class (type without `$Inner` / `;`), `p:` every parent
     * package (ending in `/`), `m:` `owner->method`, `s:` URI scheme, `u:` `scheme://authority`,
     * `h:` host and each parent domain, `w:` word, `x:` whole lower-cased string.
     */
    class Dex(
        val types: Set<String>, val methods: Set<String>, val strings: List<String>,
        /**
         * r48: outer classes (no `$Inner`) whose code deletes files, and those whose code names shared storage.
         * Null when the code couldn't be walked (synthetic test DEX or an odd file); the rule then falls back to
         * the file-wide check. See [deletesSharedFiles].
         */
        val deleteClasses: Set<String>? = null,
        val sharedClasses: Set<String>? = null,
    ) {
        fun method(owner: String, vararg names: String) = names.any { "$owner->$it" in methods }
        fun ownerAny(prefix: String) = methods.any { it.startsWith(prefix) }
        fun str(vararg needles: String) = strings.any { s -> needles.any { s.contains(it, ignoreCase = true) } }

        val fingerprints: Set<Long> by lazy { keys().mapTo(HashSet()) { fingerprint(it) } }
        fun has(prints: LongArray) = prints.any { it in fingerprints }

        internal fun keys(): Set<String> {
            val out = HashSet<String>()
            for (t in types) {
                out += "t:$t"
                out += "c:" + t.substringBefore('$').removeSuffix(";")
                var i = t.indexOf('/')
                while (i > 0) { out += "p:" + t.substring(0, i + 1); i = t.indexOf('/', i + 1) }
            }
            for (m in methods) out += "m:$m"
            for (raw in strings) {
                if (raw.isEmpty() || raw.length > 4096) continue
                val s = raw.lowercase()
                out += "x:" + s.trim()
                for (u in URI.findAll(s)) {
                    out += "s:" + u.groupValues[1]
                    out += "u:" + u.groupValues[1] + "://" + u.groupValues[2]
                }
                for (tok in s.split(NOT_HOST)) {
                    if ('.' !in tok) continue
                    var d = tok.trim('.', '-')
                    while ('.' in d) { out += "h:$d"; d = d.substringAfter('.') }
                }
                for (w in s.split(NOT_WORD)) if (w.length >= 4) out += "w:$w"
            }
            return out
        }
    }

    private val URI = Regex("([a-z][a-z0-9+.-]*)://([^/?#\\s]*)")
    private val NOT_HOST = Regex("[^a-z0-9.-]+")
    private val NOT_WORD = Regex("[^a-z0-9_-]+")

    /** 64-bit FNV-1a over UTF-16 code units. Pure; the test recomputes every rule from plain text. */
    internal fun fingerprint(key: String): Long {
        var h = -3750763034362895579L
        for (ch in key) { h = h xor ch.code.toLong(); h *= 1099511628211L }
        return h
    }

    /** Fingerprints per rule title (plus "Android ID", used inside the identifiers rule). */
    internal val PRINTS: Map<String, LongArray> = mapOf(
"Runs system commands" to longArrayOf(-8515285176054807133L, 824854758198270122L, -3088690013225074758L),
        "Loads hidden code" to longArrayOf(6412061160159583850L, 4016095347430006182L, -6072442011111908598L, -7969573423343877787L),
        "Loads native code" to longArrayOf(-7536426817983834016L, 8741940318201221973L, -6264855173204871543L, 6963941040179462486L),
        "Reads or sends SMS" to longArrayOf(5823415202459178909L, 2393136113756540946L, 2068931913688755404L),
        "Reads contacts or call log" to longArrayOf(-5125429051731922203L, -9062252826201702932L, -5770238714235745384L, -383747214944912672L, 1215786470683453330L),
        "Tracks location" to longArrayOf(6659045308175126886L, -487602606115300494L, -6757485564638235336L, 2712146006843241429L),
        "Records camera or microphone" to longArrayOf(2010411781217233058L, 538531614352695442L, -2542712398305458092L, 5264090595065035547L),
        "Installs apps or controls the device" to longArrayOf(5810971674429543178L, 2952588882313615237L, -202641046673432505L, 3588168015629564960L),
        "Reads your accounts" to longArrayOf(7990218430549916703L, 8933879542739483002L, -8113821619219923038L, -50644448056283099L),
        "Crypto miner" to longArrayOf(-5922478972328333164L, -7961361658109483247L, -4400792159314210929L, -6369912979274310061L, -784066563150807279L, 1241591426987859522L),
        "Reads device identifiers" to longArrayOf(-1114911356981229772L),
        "Android ID" to longArrayOf(6997208227483349513L),
        "Lists your installed apps" to longArrayOf(-262755896195567880L, -6354673130514848958L, 5204021051242794842L),
        "Reads the clipboard" to longArrayOf(-2955764606371679387L, 8805050876464635652L),
        "Defines code at run time" to longArrayOf(6971146242821264772L),
        "Analytics or ad trackers" to longArrayOf(6602032456394241178L, 4394798964339181464L, 5236129178452524100L, 5007435865945107896L, -408720940404878409L, 1528976097608244986L, -8955142192909190277L, 8968025067809325227L, -1725342892645124720L, 5433735315999159342L),
        "JavaScript bridge in a web page" to longArrayOf(1379443387417517185L),
        "Shows its own notifications or starts services" to longArrayOf(3300855383696586903L, -5614417512824944907L, -447133521103251304L, -7096003695154740569L),
    )

    /**
     * [key] is the English rule name that keys [PRINTS]; [title] is what the user reads (translated). Keying by the
     * translated title broke the whole scanner in every other language: the lookup threw while this object loaded, so
     * every later install failed with NoClassDefFoundError (shown as "s72" in the minified release, 9 Dec 2026).
     */
    private fun rule(level: Level, key: String, title: String, detail: String, also: (Dex) -> Boolean = { false }): Rule {
        val prints = PRINTS.getValue(key)
        return Rule(level, title, detail) { it.has(prints) || also(it) }
    }

    private val RULES = buildRules()

    /** The rules in the app's current language (internal: a test builds them in every shipped language). */
    internal fun buildRules(): List<Rule> = listOf(
        rule(Level.DANGER, "Runs system commands", tr(R.string.runs_system_commands, "Runs system commands"), tr(R.string.can_start_shell_commands_on_your, "Can start shell commands on your phone (Runtime.exec / ProcessBuilder).")),
        rule(Level.DANGER, "Loads hidden code", tr(R.string.loads_hidden_code, "Loads hidden code"), tr(R.string.downloads_or_unpacks_extra_code_at, "Downloads or unpacks extra code at run time, which this check can't see.")),
        rule(Level.DANGER, "Loads native code", tr(R.string.loads_native_code, "Loads native code"), tr(R.string.loads_native_libraries_system_loadlibrary_system, "Loads native libraries (System.loadLibrary / System.load).")),
        rule(Level.DANGER, "Reads or sends SMS", tr(R.string.reads_or_sends_sms, "Reads or sends SMS"), tr(R.string.uses_the_sms_manager_or_sms, "Uses the SMS manager or SMS inbox.")),
        rule(Level.DANGER, "Reads contacts or call log", tr(R.string.reads_contacts_or_call_log, "Reads contacts or call log"), tr(R.string.reads_your_contacts_or_call_history, "Reads your contacts or call history.")),
        rule(Level.DANGER, "Tracks location", tr(R.string.tracks_location, "Tracks location"), tr(R.string.asks_android_for_your_location, "Asks Android for your location.")),
        rule(Level.DANGER, "Records camera or microphone", tr(R.string.records_camera_or_microphone, "Records camera or microphone"), tr(R.string.uses_the_camera_or_records_audio, "Uses the camera or records audio.")),
        rule(Level.DANGER, "Installs apps or controls the device", tr(R.string.installs_apps_or_controls_the_device, "Installs apps or controls the device"), tr(R.string.uses_the_app_installer_device_admin, "Uses the app installer, device admin or accessibility control.")),
        rule(Level.DANGER, "Reads your accounts", tr(R.string.reads_your_accounts, "Reads your accounts"), tr(R.string.lists_the_accounts_on_this_phone, "Lists the accounts on this phone.")),
        rule(Level.DANGER, "Crypto miner", tr(R.string.crypto_miner, "Crypto miner"), tr(R.string.contains_crypto_mining_code_or_pool, "Contains crypto-mining code or pool addresses.")),
        Rule(Level.DANGER, tr(R.string.deletes_files_on_your_storage, "Deletes files on your storage"), tr(R.string.deletes_files_in_shared_storage_not, "Deletes files in shared storage (not just its own cache).")) {
            deletesSharedFiles(it)
        },
        rule(Level.CAUTION, "Reads device identifiers", tr(R.string.reads_device_identifiers, "Reads device identifiers"), tr(R.string.reads_the_android_id_or_phone, "Reads the Android ID or phone details, which can identify your device.")) {
            it.method("Landroid/provider/Settings\$Secure;", "getString") && it.has(PRINTS.getValue("Android ID"))
        },
        rule(Level.CAUTION, "Lists your installed apps", tr(R.string.lists_your_installed_apps, "Lists your installed apps"), tr(R.string.reads_which_apps_are_installed, "Reads which apps are installed.")),
        rule(Level.CAUTION, "Reads the clipboard", tr(R.string.reads_the_clipboard, "Reads the clipboard"), tr(R.string.can_read_what_you_copied, "Can read what you copied.")),
        rule(Level.CAUTION, "Defines code at run time", tr(R.string.defines_code_at_run_time, "Defines code at run time"), tr(R.string.builds_classes_at_run_time_often, "Builds classes at run time (often a JavaScript engine for a site's player).")),
        Rule(Level.CAUTION, tr(R.string.reaches_into_yumeiro_itself, "Reaches into Yumeiro itself"), tr(R.string.references_yumeiros_own_classes_which_extensions, "References Yumeiro's own classes, which extensions normally never do.")) {
            it.types.any { t -> t.startsWith("Ldev/asfakul/yumeiro/") } || it.str("dev.asfakul.yumeiro")
        },
        rule(Level.CAUTION, "Analytics or ad trackers", tr(R.string.analytics_or_ad_trackers, "Analytics or ad trackers"), tr(R.string.contains_analytics_ad_network_addresses, "Contains analytics / ad-network addresses.")),
        rule(Level.CAUTION, "JavaScript bridge in a web page", tr(R.string.javascript_bridge_in_a_web_page, "JavaScript bridge in a web page"), "Exposes code to web pages (addJavascriptInterface)."),
        rule(Level.CAUTION, "Shows its own notifications or starts services", tr(R.string.shows_its_own_notifications_or_starts, "Shows its own notifications or starts services"), tr(R.string.posts_notifications_or_runs_background_work, "Posts notifications or runs background work.")),
    )

    internal fun isDeleteRef(m: String) = m == "Ljava/io/File;->delete" || m == "Ljava/io/File;->deleteRecursively" ||
        (m.startsWith("Lkotlin/io/FilesKt") && m.endsWith("->deleteRecursively"))
    internal fun isSharedRef(m: String) = m == "Landroid/os/Environment;->getExternalStorageDirectory" ||
        m == "Landroid/os/Environment;->getExternalStoragePublicDirectory"
    internal fun isSharedPath(s: String) = s.contains("/sdcard/", true) || s.contains("/storage/emulated/", true)

    /**
     * r48 (Ultima false positive, round 18 of r46): a delete call and a shared-storage path count only when the same
     * class (with its inner and lambda classes) has both. File-wide, Ultima's own plugin cleanup (app-private files)
     * plus an unrelated debug picture written to /sdcard combined into "Deletes files on your storage".
     * When the code couldn't be walked, the old file-wide check applies (never weaker than before for odd files).
     */
    internal fun deletesSharedFiles(d: Dex): Boolean {
        val del = d.deleteClasses; val shared = d.sharedClasses
        if (del != null && shared != null) return del.any { it in shared }
        return (d.method("Ljava/io/File;", "delete", "deleteRecursively") || d.ownerAny("Lkotlin/io/FilesKt") && d.str("deleteRecursively")) &&
            (d.method("Landroid/os/Environment;", "getExternalStorageDirectory", "getExternalStoragePublicDirectory") || d.str("/sdcard/", "/storage/emulated/"))
    }

    internal const val MAX_DEX = 48 * 1024 * 1024
    /** BUG-023: all `classes*.dex` together; a real extension is a few MB. */
    internal const val MAX_CODE = 2 * MAX_DEX
    /** BUG-023: a real extension has a handful of entries. */
    internal const val MAX_ENTRIES = 4096
    private const val READ_CHUNK = 64 * 1024

    /**
     * BUG-023: the bytes of [input] up to its end, or null as soon as more than [limit] bytes come (the rest is never
     * read). Before, `readBytes()` unpacked a whole entry first, so a small zip holding a huge all-zero dex ran the phone
     * out of memory. Pure, unit tested.
     */
    internal fun readAtMost(input: InputStream, limit: Int): ByteArray? {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(READ_CHUNK)
        var total = 0L
        while (true) {
            val n = input.read(buf)
            if (n < 0) return out.toByteArray()
            total += n
            if (total > limit) return null
            out.write(buf, 0, n)
        }
    }

    fun scan(bytes: ByteArray): Report {
        val dexes = mutableListOf<ByteArray>()
        val entryFindings = mutableListOf<Finding>()
        var entries = 0
        var codeBytes = 0
        var tooLarge = false
        try {
            ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
                while (!tooLarge) {
                    val e = zip.nextEntry ?: break
                    entries++
                    val name = e.name
                    val lower = name.lowercase()
                    when {
                        entries > MAX_ENTRIES -> tooLarge = true
                        RX_EXTENSIONSCANNER_1.matches(name) -> {
                            // BUG-023: bounded read; a dex over the cap used to be skipped silently (the rest was still checked).
                            val d = readAtMost(zip, minOf(MAX_DEX, MAX_CODE - codeBytes))
                            if (d == null) tooLarge = true else { codeBytes += d.size; dexes += d }
                        }
                        lower.endsWith(".so") -> entryFindings += Finding(Level.DANGER, tr(R.string.ships_native_code, "Ships native code"), tr(R.string.contains_a_native_library_this_check, "Contains a native library (%1\$s) this check can't read.", name))
                        lower.endsWith(".dex") || lower.endsWith(".apk") || lower.endsWith(".jar") || lower.endsWith(".odex") ->
                            entryFindings += Finding(Level.DANGER, tr(R.string.hides_extra_code, "Hides extra code"), tr(R.string.contains_another_code_file_that_could, "Contains another code file (%1\$s) that could be loaded later.", name))
                        lower.endsWith(".sh") || lower.endsWith(".elf") || lower == "busybox" ->
                            entryFindings += Finding(Level.DANGER, tr(R.string.ships_a_program, "Ships a program"), tr(R.string.contains_an_executable, "Contains an executable (%1\$s).", name))
                    }
                }
            }
        } catch (_: Exception) {
            return Report(Level.DANGER, listOf(Finding(Level.DANGER, tr(R.string.unreadable_file, "Unreadable file"), tr(R.string.the_extension_file_is_damaged_or, "The extension file is damaged or not a .cs3."))), readable = false)
        }
        if (tooLarge) {
            return Report(Level.DANGER, entryFindings + Finding(Level.DANGER, tr(R.string.code_too_large_to_check, "Code too large to check"),
                tr(R.string.the_code_in_this_file_is_too_large, "The code in this file is too large for this check to read.")),
                sizeBytes = bytes.size, readable = false)
        }
        if (entries == 0 || dexes.isEmpty()) {
            return Report(Level.DANGER, entryFindings + Finding(Level.DANGER, tr(R.string.no_code_found, "No code found"), tr(R.string.the_file_has_no_classes_dex, "The file has no classes.dex — it isn't a CloudStream extension.")),
                sizeBytes = bytes.size, readable = false)
        }
        val parsed = dexes.mapNotNull { runCatching { parseDex(it) }.getOrNull() }
        if (parsed.isEmpty()) {
            return Report(Level.DANGER, entryFindings + Finding(Level.DANGER, tr(R.string.unreadable_code, "Unreadable code"), "classes.dex couldn't be read."), sizeBytes = bytes.size, readable = false)
        }
        val walked = parsed.all { it.deleteClasses != null && it.sharedClasses != null }
        val dex = Dex(parsed.flatMap { it.types }.toSet(), parsed.flatMap { it.methods }.toSet(), parsed.flatMap { it.strings },
            deleteClasses = if (walked) parsed.flatMapTo(HashSet()) { it.deleteClasses!! } else null,
            sharedClasses = if (walked) parsed.flatMapTo(HashSet()) { it.sharedClasses!! } else null)
        return report(dex, entryFindings, bytes.size)
    }

    /** Applies the rules to an already-parsed [dex]. Pure → unit tested. */
    fun report(dex: Dex, extra: List<Finding> = emptyList(), size: Int = 0): Report {
        val findings = extra + RULES.filter { r -> runCatching { r.match(dex) }.getOrDefault(false) }.map { Finding(it.level, it.title, it.detail) }
        val plainHttp = dex.strings.count { s -> s.startsWith("http://") && !s.startsWith("http://localhost") && !s.startsWith("http://127.") && !s.startsWith("http://schemas.") && !s.startsWith("http://www.w3.org") }
        val all = if (plainHttp > 0) findings + Finding(Level.SAFE, tr(R.string.unencrypted_links, "Unencrypted links"), "Uses $plainHttp plain http:// address${if (plainHttp == 1) "" else "es"} that others on your network could read.") else findings
        val level = when {
            all.any { it.level == Level.DANGER } -> Level.DANGER
            all.any { it.level == Level.CAUTION } -> Level.CAUTION
            else -> Level.SAFE
        }
        val sorted = all.distinctBy { it.title }.sortedBy { -it.level.ordinal }
        return Report(level, sorted, classes = dex.types.size, methods = dex.methods.size, sizeBytes = size)
    }

    // region DEX parsing (format: https://source.android.com/docs/core/runtime/dex-format)

    internal fun parseDex(d: ByteArray): Dex {
        require(d.size >= 0x70 && d[0] == 'd'.code.toByte() && d[1] == 'e'.code.toByte() && d[2] == 'x'.code.toByte()) { "not a dex" }
        fun u32(o: Int): Int = (d[o].toInt() and 0xff) or ((d[o + 1].toInt() and 0xff) shl 8) or
            ((d[o + 2].toInt() and 0xff) shl 16) or ((d[o + 3].toInt() and 0xff) shl 24)
        fun u16(o: Int): Int = (d[o].toInt() and 0xff) or ((d[o + 1].toInt() and 0xff) shl 8)
        val stringCount = u32(0x38); val stringOff = u32(0x3C)
        val typeCount = u32(0x40); val typeOff = u32(0x44)
        val methodCount = u32(0x58); val methodOff = u32(0x5C)
        require(stringCount in 0..2_000_000 && typeCount in 0..200_000 && methodCount in 0..500_000) { "bad sizes" }
        val strings = ArrayList<String>(stringCount)
        for (i in 0 until stringCount) {
            var p = u32(stringOff + i * 4)
            // uleb128 utf16 length, then MUTF-8 bytes ending in 0.
            while (p < d.size && (d[p].toInt() and 0x80) != 0) p++
            p++
            val start = p
            while (p < d.size && d[p].toInt() != 0) p++
            strings += String(d, start, (p - start).coerceAtLeast(0), Charsets.UTF_8)
        }
        val types = ArrayList<String>(typeCount)
        for (i in 0 until typeCount) types += strings.getOrElse(u32(typeOff + i * 4)) { "" }
        val methods = HashSet<String>(methodCount * 2)
        val methodRefs = arrayOfNulls<String>(methodCount)
        for (i in 0 until methodCount) {
            val o = methodOff + i * 8
            val cls = types.getOrElse(u16(o)) { "" }
            val name = strings.getOrElse(u32(o + 4)) { "" }
            val ref = "$cls->$name"
            methodRefs[i] = ref
            methods += ref
        }
        val walk = runCatching { classFacts(d, types, strings, methodRefs) }.getOrNull()
        return Dex(types.toSet(), methods, strings, walk?.first, walk?.second)
    }

    private fun outerClass(t: String) = t.substringBefore('$').removeSuffix(";")

    /**
     * Walks every method's bytecode once and records, per outer class, whether it calls a delete API and whether it
     * names shared storage (Environment call or a /sdcard path string). Pure, bounded by the file size.
     */
    internal fun classFacts(d: ByteArray, types: List<String>, strings: List<String>, methodRefs: Array<String?>): Pair<Set<String>, Set<String>> {
        fun u32(o: Int): Int = (d[o].toInt() and 0xff) or ((d[o + 1].toInt() and 0xff) shl 8) or
            ((d[o + 2].toInt() and 0xff) shl 16) or ((d[o + 3].toInt() and 0xff) shl 24)
        fun u16(o: Int): Int = (d[o].toInt() and 0xff) or ((d[o + 1].toInt() and 0xff) shl 8)
        var p = 0
        fun uleb(): Int {
            var result = 0; var shift = 0
            while (true) {
                val b = d[p++].toInt() and 0xff
                result = result or ((b and 0x7f) shl shift)
                if (b and 0x80 == 0) return result
                shift += 7
                require(shift <= 28) { "bad uleb" }
            }
        }
        val del = HashSet<String>(); val shared = HashSet<String>()
        val sharedString = BooleanArray(strings.size) { isSharedPath(strings[it]) }
        val classCount = u32(0x60); val classOff = u32(0x64)
        require(classCount in 0..200_000) { "bad class count" }
        for (c in 0 until classCount) {
            val base = classOff + c * 32
            val owner = outerClass(types.getOrElse(u32(base)) { "" })
            val dataOff = u32(base + 24)
            if (dataOff == 0) continue
            p = dataOff
            val sf = uleb(); val inf = uleb(); val dm = uleb(); val vm = uleb()
            repeat(sf + inf) { uleb(); uleb() }
            var deletes = false; var names = false
            repeat(dm + vm) {
                uleb(); uleb(); val codeOff = uleb()
                if (codeOff != 0) {
                    val size = u32(codeOff + 12)
                    val start = codeOff + 16
                    require(size >= 0 && start.toLong() + size * 2L <= d.size) { "bad code" }
                    var i = 0
                    while (i < size) {
                        val at = start + i * 2
                        val unit = u16(at)
                        val op = unit and 0xff
                        when (op) {
                            0x1a -> { val s = u16(at + 2); if (s < sharedString.size && sharedString[s]) names = true }
                            0x1b -> { val s = u32(at + 2); if (s in sharedString.indices && sharedString[s]) names = true }
                            in 0x6e..0x72, in 0x74..0x78 -> {
                                val ref = methodRefs.getOrNull(u16(at + 2))
                                if (ref != null) { if (isDeleteRef(ref)) deletes = true; if (isSharedRef(ref)) names = true }
                            }
                        }
                        i += insnUnits(d, at, unit, op)
                    }
                }
            }
            if (deletes) del += owner
            if (names) shared += owner
        }
        return del to shared
    }

    /** Length in 16-bit code units of the instruction at [at] (Dalvik formats, incl. switch / array payloads). */
    private fun insnUnits(d: ByteArray, at: Int, unit: Int, op: Int): Int {
        fun u16(o: Int): Int = (d[o].toInt() and 0xff) or ((d[o + 1].toInt() and 0xff) shl 8)
        fun u32(o: Int): Int = u16(o) or (u16(o + 2) shl 16)
        if (op == 0x00) return when (unit) {
            0x0100 -> u16(at + 2) * 2 + 4
            0x0200 -> u16(at + 2) * 4 + 2
            0x0300 -> { val w = u16(at + 2); val n = u32(at + 4); ((n.toLong() * w + 1) / 2 + 4).toInt().also { require(it > 0) { "bad payload" } } }
            else -> 1
        }
        return INSN_UNITS[op]
    }

    private val INSN_UNITS = IntArray(256).also { u ->
        fun set(r: IntRange, n: Int) { for (i in r) u[i] = n }
        set(0x00..0xff, 1)
        u[0x02] = 2; u[0x03] = 3; u[0x05] = 2; u[0x06] = 3; u[0x08] = 2; u[0x09] = 3
        u[0x13] = 2; u[0x14] = 3; u[0x15] = 2; u[0x16] = 2; u[0x17] = 3; u[0x18] = 5; u[0x19] = 2
        u[0x1a] = 2; u[0x1b] = 3; u[0x1c] = 2; u[0x1f] = 2; u[0x20] = 2; u[0x22] = 2; u[0x23] = 2
        u[0x24] = 3; u[0x25] = 3; u[0x26] = 3; u[0x29] = 2; u[0x2a] = 3; u[0x2b] = 3; u[0x2c] = 3
        set(0x2d..0x3d, 2); set(0x44..0x6d, 2); set(0x6e..0x72, 3); set(0x74..0x78, 3)
        set(0x90..0xaf, 2); set(0xd0..0xe2, 2)
        u[0xfa] = 4; u[0xfb] = 4; u[0xfc] = 3; u[0xfd] = 3; u[0xfe] = 2; u[0xff] = 2
    }

    // endregion
}
