/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.cloud

import android.content.Context
import android.content.SharedPreferences
import dev.asfakul.yumeiro.profiles.Profiles
import dev.asfakul.yumeiro.security.SecretBox
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * r53 item 27 (12): YTG Cloud settings of the open profile. Encryption: [Encrypt.OFF] (Telegram's own storage only),
 * [Encrypt.STANDARD] (TDENC2 with a passphrase kept on this phone, sealed by the Android Keystore, so nothing asks)
 * and [Encrypt.ASK] (TDENC2, the passphrase is asked each time and never stored). See D53-16.
 */
object CloudSettings {
    enum class Encrypt { OFF, STANDARD, ASK }

    const val SAVED = 0L
    val CHUNK_CHOICES = listOf(1, 2, 4, 6, 8)

    data class State(
        /** [SAVED] = Saved Messages, else a channel's chat id. */
        val destination: Long = SAVED,
        val destinationName: String = "",
        /** The account slot the channel belongs to (a channel of one account means nothing to another). */
        val destinationAccount: String = "",
        val template: String = CloudNaming.DEFAULT,
        val chunks: Int = 4,
        val encrypt: Encrypt = Encrypt.OFF,
        val hasPassphrase: Boolean = false,
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()
    @Volatile private var prefs: SharedPreferences? = null

    @Volatile private var prefsName: String? = null

    @Synchronized
    fun init(context: Context) {
        val name = Profiles.prefsName(context, "ytg_cloud")
        if (prefs != null && prefsName == name) return
        val p = context.applicationContext.getSharedPreferences(name, Context.MODE_PRIVATE)
        prefs = p; prefsName = name
        _state.value = State(
            destination = p.getLong("destination", SAVED),
            destinationName = p.getString("destination_name", "").orEmpty(),
            destinationAccount = p.getString("destination_account", "").orEmpty(),
            template = p.getString("template", null)?.takeIf { it.isNotBlank() } ?: CloudNaming.DEFAULT,
            chunks = p.getInt("chunks", 4).takeIf { it in CHUNK_CHOICES } ?: 4,
            encrypt = runCatching { Encrypt.valueOf(p.getString("encrypt", "OFF").orEmpty()) }.getOrDefault(Encrypt.OFF),
            hasPassphrase = p.contains("pass"),
        )
    }

    private fun edit(change: State.() -> State, write: SharedPreferences.Editor.() -> Unit) {
        _state.value = _state.value.change()
        prefs?.edit()?.apply(write)?.apply()
    }

    fun setDestination(chatId: Long, name: String, account: String = "") =
        edit({ copy(destination = chatId, destinationName = name, destinationAccount = account) }) { putLong("destination", chatId); putString("destination_name", name); putString("destination_account", account) }

    /** Where new uploads go for the default account [active]: the chosen channel when it is that account's, else Saved Messages. Pure. */
    fun destinationFor(s: State, active: String): Long = if (s.destination != SAVED && s.destinationAccount == active) s.destination else SAVED
    fun setTemplate(t: String) = edit({ copy(template = t.ifBlank { CloudNaming.DEFAULT }) }) { putString("template", t) }
    fun setChunks(n: Int) { if (n in CHUNK_CHOICES) edit({ copy(chunks = n) }) { putInt("chunks", n) } }
    fun setEncrypt(e: Encrypt) = edit({ copy(encrypt = e, hasPassphrase = hasPassphrase && e == Encrypt.STANDARD) }) { putString("encrypt", e.name); if (e != Encrypt.STANDARD) remove("pass") }

    /** STANDARD: keeps [passphrase] sealed by the Keystore. False when this phone can't seal it. */
    fun rememberPassphrase(passphrase: String): Boolean {
        val sealed = SecretBox.seal(passphrase) ?: return false
        edit({ copy(hasPassphrase = true) }) { putString("pass", sealed) }
        return true
    }

    /** ASK: the passphrase given for one upload, sealed only until that upload is done or deleted. */
    fun putJobPassphrase(id: String, passphrase: String): Boolean {
        val sealed = SecretBox.seal(passphrase) ?: return false
        prefs?.edit()?.putString("job_pass_$id", sealed)?.apply()
        return true
    }
    fun jobPassphrase(id: String): CharArray? = prefs?.getString("job_pass_$id", null)?.let(SecretBox::open)?.toCharArray()
    fun dropJobPassphrase(id: String) { prefs?.edit()?.remove("job_pass_$id")?.apply() }

    fun savedPassphrase(): CharArray? = prefs?.getString("pass", null)?.let(SecretBox::open)?.toCharArray()
}
