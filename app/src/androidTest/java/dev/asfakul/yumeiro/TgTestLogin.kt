/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro

import android.content.Context
import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import dev.asfakul.yumeiro.online.telegram.td.TgAccounts
import dev.asfakul.yumeiro.online.telegram.td.TgAuthState
import dev.asfakul.yumeiro.online.telegram.td.TgSession
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/**
 * r54: signs the open account slot in on Telegram's TEST data centers (TgAccounts.useTestDc), no SMS: a 99966XYYYY
 * number gets X repeated as its code. The number comes from the instrumentation argument `tgphone` (the TG_TEST_PHONE
 * secret, set by scripts/device-check.sh) and falls back to fresh random 99966 numbers. Nothing here logs a number
 * or a code, only which kind of number worked.
 */
object TgTestLogin {
    private const val TAG = "YuCloudLogin"

    /** Signs in; returns which kind of number worked ("secret" / "random dcN"), or throws with every answer seen. */
    suspend fun signIn(ctx: Context): String {
        FeatureFlags.set(ctx, FeatureFlags.Flag.TELEGRAM_LOGIN, true)
        TgAccounts.useTestDc = true
        val seen = mutableListOf<String>()
        val secret = InstrumentationRegistry.getArguments().getString("tgphone").orEmpty().filter { it.isDigit() }
        val candidates = buildList {
            if (secret.startsWith("99966") && secret.length >= 10) add("secret" to secret) else seen += "secret: " + (if (secret.isEmpty()) "not given" else "not a 99966 test number")
            for (dc in listOf(2, 1, 3)) add("random dc$dc" to "99966$dc" + (1000..9999).random())
        }
        for ((kind, phone) in candidates) {
            val r = runCatching { attempt(ctx, phone) }.getOrElse { "error " + it.javaClass.simpleName }
            Log.i(TAG, "sign-in with $kind: $r")
            if (r == "ready") return kind
            seen += "$kind: $r"
        }
        throw AssertionError("no test-DC sign-in worked: $seen")
    }

    /** One number from a clean start: "ready" when signed in, otherwise what Telegram said (no number in it). */
    private suspend fun attempt(ctx: Context, phone: String): String {
        val s = session(ctx) ?: return "no session"
        var st = withTimeoutOrNull(90_000) { s.state.first { it !is TgAuthState.Starting } } ?: return "starting timeout"
        if (st == TgAuthState.Ready) return "ready"
        if (st !is TgAuthState.WaitPhone) { restart(ctx, s); return attempt2(ctx, phone) }
        if (!s.submitPhone("+$phone")) return "phone refused: " + s.error.value
        st = withTimeoutOrNull(60_000) { s.state.first { it !is TgAuthState.WaitPhone } } ?: return "no code step"
        if (st is TgAuthState.WaitCode) {
            val x = phone[5]
            val lengths = listOf(st.length, 5, 6).filter { it in 4..8 }.distinct()
            var ok = false
            for (n in lengths) { if (s.submitCode(x.toString().repeat(n))) { ok = true; break } }
            if (!ok) { val e = s.error.value; restart(ctx, s); return "code refused: $e" }
            st = withTimeoutOrNull(60_000) { s.state.first { it !is TgAuthState.WaitCode } } ?: return "after code timeout"
        }
        if (st is TgAuthState.WaitRegistration) {
            if (!s.register("Yu", "Cloud")) return "register refused: " + s.error.value
            st = withTimeoutOrNull(60_000) { s.state.first { it !is TgAuthState.WaitRegistration } } ?: return "after register timeout"
        }
        if (st == TgAuthState.Ready) return "ready"
        val what = st.javaClass.simpleName
        restart(ctx, s)
        return "ended at $what"
    }

    private suspend fun attempt2(ctx: Context, phone: String): String {
        val s = session(ctx) ?: return "no session"
        val st = withTimeoutOrNull(90_000) { s.state.first { it !is TgAuthState.Starting } }
        return if (st == TgAuthState.WaitPhone) attempt(ctx, phone) else "stuck at " + st?.javaClass?.simpleName
    }

    private suspend fun session(ctx: Context): TgSession? = withTimeoutOrNull(240_000) { TgAccounts.session(ctx) }

    /** Throws a half-done sign-in away, so the next number starts at the phone question. */
    private suspend fun restart(ctx: Context, s: TgSession) {
        s.restartSignIn()
        withTimeoutOrNull(30_000) { s.state.first { it == TgAuthState.Closed } }
        TgAccounts.closeAll()
    }
}
