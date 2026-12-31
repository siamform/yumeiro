/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.diagnostics

/**
 * What the user can do about an error (rebuild ADR-0006 decision 2). The screen that shows a [UserMessage] runs it.
 */
enum class RecoveryAction { RETRY, SWITCH_SOURCE, SIGN_IN, OPEN_SETTINGS, NONE }

/**
 * Restructure P1-9 (rebuild ADR-0006, owner prompts 010-011): the one shape every user-facing error message has.
 *
 * [title], [body] and [recoveryLabel] are stable message keys, not text: this module is pure Kotlin and holds no string
 * resources. The screen maps each key to the Android string resource with the same name, translated in every app
 * language. [recoveryLabel] is null when there is nothing to do ([RecoveryAction.NONE]).
 *
 * Defined in Phase 1; screens switch to it when their feature migrates (Phase 2). The cause is never part of it: technical
 * detail goes to diagnostics, not to the user.
 */
data class UserMessage(
    val type: YuError.Kind,
    val severity: YuError.Severity,
    val title: String,
    val body: String,
    val recoveryLabel: String?,
    val recoveryAction: RecoveryAction,
)

/** The single conversion point from a typed error to what the user sees. */
fun YuError.Typed.toUserMessage(): UserMessage {
    val action = UserMessages.recoveryFor(kind)
    val key = UserMessages.keyOf(kind)
    return UserMessage(
        type = kind,
        severity = severity,
        title = "error_${key}_title",
        body = "error_${key}_body",
        recoveryLabel = UserMessages.labelFor(action),
        recoveryAction = action,
    )
}

/** The default message format, the same everywhere in the app (rebuild ADR-0006, default table). */
object UserMessages {
    /** The key part for [kind]: its name in lower case (`RATE_LIMIT` → `rate_limit`). */
    fun keyOf(kind: YuError.Kind): String = kind.name.lowercase()

    /** The default recovery for each kind. `when` is exhaustive, so a new kind can't be added without a default. */
    fun recoveryFor(kind: YuError.Kind): RecoveryAction = when (kind) {
        YuError.Kind.NETWORK, YuError.Kind.RATE_LIMIT, YuError.Kind.UNKNOWN -> RecoveryAction.RETRY
        YuError.Kind.PARSE, YuError.Kind.PLAYER, YuError.Kind.EXTENSION -> RecoveryAction.SWITCH_SOURCE
        YuError.Kind.AUTH -> RecoveryAction.SIGN_IN
        YuError.Kind.STORAGE, YuError.Kind.SECURITY -> RecoveryAction.OPEN_SETTINGS
    }

    /** The message key of the button for [action], or null for [RecoveryAction.NONE]. */
    fun labelFor(action: RecoveryAction): String? =
        if (action == RecoveryAction.NONE) null else "error_action_${action.name.lowercase()}"
}
