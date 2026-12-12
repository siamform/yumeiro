/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.online

import com.lagradost.cloudstream3.utils.CLEARKEY_DRM_UUID
import com.lagradost.cloudstream3.utils.DrmExtractorLink
import com.lagradost.cloudstream3.utils.PLAYREADY_DRM_UUID
import com.lagradost.cloudstream3.utils.WIDEVINE_DRM_UUID
import dev.asfakul.yumeiro.stream.DrmScheme

/**
 * Q1 (r52): CloudStream extensions hand DRM streams over as [DrmExtractorLink]. Yumeiro used to drop every one
 * ("protected source skipped") although Android opens two kinds with standard Media3 DRM, the same way CloudStream
 * and Yumeiro's own Live TV (M3U `#KODIPROP` license lines) do:
 *  - Widevine through the license server the link names (the server decides; Yumeiro only forwards the request),
 *  - ClearKey with the key the source itself publishes with the link.
 * Anything else (PlayReady, which Android phones don't ship, or a link with neither a license server nor a key)
 * stays skipped, now with its scheme named. Pure → unit-testable.
 */
@OptIn(kotlin.uuid.ExperimentalUuidApi::class)
object DrmLinks {
    private val HEX32 = Regex("^[0-9a-fA-F]{32}$")

    fun of(link: DrmExtractorLink): OnlineDrm? = of(
        uuid = runCatching { link.uuid.toString() }.getOrNull(),
        kid = link.kid, key = link.key, licenseUrl = link.licenseUrl,
        params = runCatching { link.keyRequestParameters.toMap() }.getOrDefault(emptyMap()),
    )

    internal fun of(uuid: String?, kid: String?, key: String?, licenseUrl: String?, params: Map<String, String>): OnlineDrm? {
        val license = licenseUrl?.trim()?.takeIf { UrlFix.isHttp(it) }
        return when (uuid?.lowercase()) {
            CLEARKEY -> {
                val k = toHex(kid); val v = toHex(key)
                when {
                    k != null && v != null -> OnlineDrm(DrmScheme.CLEARKEY, clearKeys = "$k:$v", keyRequestParameters = params)
                    license != null -> OnlineDrm(DrmScheme.CLEARKEY, licenseUrl = license, keyRequestParameters = params)
                    else -> null
                }
            }
            WIDEVINE -> license?.let { OnlineDrm(DrmScheme.WIDEVINE, licenseUrl = it, keyRequestParameters = params) }
            else -> null
        }
    }

    fun schemeName(link: DrmExtractorLink): String = schemeName(runCatching { link.uuid.toString() }.getOrNull())

    internal fun schemeName(uuid: String?): String = when (uuid?.lowercase()) {
        CLEARKEY -> "ClearKey without a key"
        WIDEVINE -> "Widevine without a license server"
        PLAYREADY -> "PlayReady"
        else -> "unknown DRM"
    }

    /**
     * A 16-byte key id / key as 32 hex digits. CloudStream passes them as base64url (the JSON Web Key form); some
     * extensions pass hex. Null when it is neither.
     */
    internal fun toHex(v: String?): String? {
        val s = v?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        if (HEX32.matches(s)) return s.lowercase()
        // kotlin.io.encoding (not java.util.Base64, which needs API 26; the TV minSdk is 24).
        val bytes = runCatching {
            kotlin.io.encoding.Base64.UrlSafe.withPadding(kotlin.io.encoding.Base64.PaddingOption.ABSENT_OPTIONAL)
                .decode(s.replace('+', '-').replace('/', '_').trimEnd('='))
        }.getOrNull() ?: return null
        if (bytes.size != 16) return null
        return bytes.joinToString("") { "%02x".format(it.toInt() and 0xff) }
    }

    private val CLEARKEY = CLEARKEY_DRM_UUID.toString().lowercase()
    private val WIDEVINE = WIDEVINE_DRM_UUID.toString().lowercase()
    private val PLAYREADY = PLAYREADY_DRM_UUID.toString().lowercase()
}
