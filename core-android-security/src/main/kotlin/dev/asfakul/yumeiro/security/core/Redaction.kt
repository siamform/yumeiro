/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.security.core

/**
 * Restructure P1-7: redaction rules, moved unchanged from `diagnostics.CrashLog.scrub` (v2.7.3). Used for crash reports
 * and the diagnostics log, which a user may share, so nothing private (tokens, signed links, e-mail) is in them.
 *
 * In order: a URL's query string becomes `?…`; an e-mail address becomes `<email>`; `token=`, `key=`, `secret=`,
 * `password=` and `auth=` values (any case) become `…`. Pure: no Android calls.
 */
object Redaction {
    private val QUERY = Regex("""(https?://[^\s?#"']+)\?[^\s"']*""")
    private val EMAIL = Regex("""[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}""")

    /** The secret-shaped `name=value` pattern: the only in-app secret pattern Yumeiro has today. */
    private val SECRET = Regex("""(?i)(token|key|secret|password|auth)=([^\s&]+)""")

    fun scrub(s: String): String = s
        .replace(QUERY, "$1?…")
        .replace(EMAIL, "<email>")
        .replace(SECRET, "$1=…")
}
