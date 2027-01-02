/*
 * Yumeiro — Copyright (C) 2026 siamform
 * Licensed under the GNU General Public License v3.0 or later. See LICENSE and TRADEMARKS.md.
 * Do not remove or alter this notice.
 */
package dev.asfakul.yumeiro.backup

/**
 * BUG-001 (prompt 031): what a backup may carry, as an allowlist. Before, every preference file and every top-level
 * `.json` file went in unless a strip list named it, so a new file holding a token was in the next backup by default.
 * Now a file goes in only when it is named here (or matches a pattern); everything else stays on the device.
 * BackupRegistryGuardTest fails the build when code opens a file that is in neither [PREFS] nor [DEVICE_ONLY_PREFS].
 *
 * Decision (agent, prompt 031): [PREFS] and [FILES] are exactly what backups held before the fix, so no backup loses
 * anything; moving a file between the lists is a separate, reviewed change (so far: "cloud_alerts", NT-02). A restore
 * still takes every file that isn't device-only (an older backup, or another phone's extension files, must keep
 * restoring).
 */
internal object BackupRegistry {
    /** Preference files a backup carries (names without the "@p<id>" profile suffix). */
    val PREFS: Set<String> = setOf(
        "access_ladder", "activity_log", "app_feed", "audio_stories", "auto_download", "background_work", "blacksource",
        "browser_check", "data_cache", "discord_presence", "discovery_state", "download_settings",
        "episode_seen", "ext_languages", "extension_order", "extension_popups", "feature_flags", "feature_switches",
        "genre_memory", "home_layout", "home_servers", "intel_ai", "library_order", "live_tv", "local_library",
        "lyrics_online", "manga_home", "manga_reader", "manga_scanlators_v1", "mt_appearance", "mt_language",
        "mt_network", "mt_player", "mt_player_eq_prefs", "mt_player_music_prefs", "mt_player_video_prefs", "mt_streams",
        "mt_subtitle_style", "music_queue_swipe", "music_taste", "new_episodes", "notify_pacer", "notify_settings",
        "novel_reader", "online", "online_settings", "permission_center", "pinned_extensions", "pinned_playlists",
        "play_counts", "private_vault", "profiles", "provider_logos", "provider_overrides", "raw_titles",
        "rebuild_preference", "reddit_prefs", "release_reminders", "reliability_guide", "reminders", "scrobble",
        "search_recent", "seasonal", "setup_guide", "shelf_layout", "shorts_providers", "shorts_rest",
        "shorts_settings", "site_clones", "song_edits", "sub_tl", "tachiyomi_bridge", "telegram_account_hint",
        "telegram_accounts", "telegram_bots", "telegram_cache", "telegram_channel_avatars", "telegram_me_hint",
        "telegram_miniapp", "telegram_shelf", "title_page", "title_track_v1", "tracking_v2", "upcoming",
        "verification_center", "watch_prefs", "web_files", "ym_downloaded_playlists", "ym_song_cache", "ym_speed_dial",
        "yt_history", "yt_library", "yt_prefs", "yt_topics", "ytg_cloud", "yu_addons", "yu_adlists", "yu_anticipation",
        "yu_audio_quality", "yu_browse_shield", "yu_browser_filters", "yu_ext_bgload", "yu_ext_heldback_told",
        "yu_ext_popup_rules", "yu_ext_speed", "yu_ext_update_never", "yu_ext_update_quiet", "yu_find2", "yu_jf_layout",
        "yu_last_played", "yu_nav", "yu_opening_kinds", "yu_other_sources", "yu_phone_sync", "yu_picture",
        "yu_site_rules", "yu_sites", "yu_sites_recent", "yu_sort", "yu_source_notify", "yu_source_status", "yu_startup",
        "yu_startup_guard", "yu_streaming", "yu_top_nav", "yu_torrent", "yu_tv_sync", "yu_video_prefs", "yu_web_block",
        "yu_web_safety", "yumeiro_anime", "yumeiro_catalog", "yumeiro_classics", "yumeiro_crash_export",
        "yumeiro_crashlog", "yumeiro_drama", "yumeiro_drama.health", "yumeiro_drc", "yumeiro_listening",
        "yumeiro_server_memory", "yumeiro_space", "yumeiro_wwe", "yumix_deck", "yumix_defaults", "yumix_episodes",
        "yumix_layout",
    )

    /**
     * Per-extension settings (Mihon / Aniyomi "source_<id>", JS, script, MiruTime and Seanime plugins) and the
     * AndroidX default file CloudStream uses ("<applicationId>_preferences", any build's suffix).
     */
    val PREF_PATTERNS: List<Regex> = listOf(
        Regex("source_-?\\d+"), Regex("js_source_.+"), Regex("script_kv_.+"), Regex("mirutime_.+"), Regex("sea_prefs_.+"),
        Regex("dev\\.asfakul\\.yumeiro(\\.[a-z]+)?_preferences"),
    )

    /** Preference files that must stay on this device: secrets, sign-ins, device state. */
    val DEVICE_ONLY_PREFS: Set<String> = setOf(
        "mt_updater", "online_secrets", "privacy", "WebViewChromiumPrefs", "fcm_push", "push_wake",
        "mt_oauth_guard", "yt_account", "site_logins", "telegram_account", dev.asfakul.yumeiro.network.AppProxy.SECRET_PREFS,
        // r58 item 33: the WireGuard config holds a private key; it stays on this device.
        dev.asfakul.yumeiro.network.YuWireGuard.SECRET_PREFS, "yumeiro_tv_mode", BackupMeta.PREFS,
        // NT-02 (prompt 031): this device's cloud-alert registration (fingerprint, sync time, retry timer) and its AniList
        // id cache, keyed by the bookmark ("api|url") of every profile that was ever open. In a backup made from one
        // profile it named the titles other profiles follow; it is rebuilt here a few lookups per run.
        "cloud_alerts",
    )

    // r55 item 27: sealed Telegram / YTG Cloud secrets (api hash, TDLib database keys, cloud passphrases). They only open
    // with this phone's Keystore key, and the TDLib database itself is never backed up, so they have no place in a zip.
    val DEVICE_ONLY_PREF_PREFIXES: List<String> = listOf(
        "com.google.", "androidx.", "WebView", "org.chromium", "_",
        "telegram_keys", "telegram_account@", dev.asfakul.yumeiro.cloud.CloudSettings.SECRET_PREFS,
    )

    /** Top-level files under filesDir a backup carries (the Library section). Folders are [Backup.dataDirs]. */
    val FILES: Set<String> = setOf(
        "online_history.json", "online_bookmarks.json", "ytg_cloud_index.json", "library_categories_video.json",
        "library_categories_reading.json", "title_notes.json", "next_vault.json", "anticipation.json",
        "episode_alerts.json", "tracking_v2.json", "mal_links.json", "moments.json", "inbox.json",
        // The Subsonic server: address and user; the password is sealed with this phone's Keystore key.
        "music_server.json",
        dev.asfakul.yumeiro.profiles.ProfileScope.FILE,
    )

    /** Top-level files that stay on this device. */
    val DEVICE_ONLY_FILES: Set<String> = setOf(
        "online_downloads.json", dev.asfakul.yumeiro.player.LastPlayed.QUEUE_FILE, // G6-QP: device URIs, refills on play
    )

    /** [name] without the "@p<id>" suffix of a profile's copy. */
    fun base(name: String): String = name.lastIndexOf("@p").let { if (it > 0) name.substring(0, it) else name }

    /** A file that never leaves this device (checked on the full name: the prefixes include "telegram_account@"). */
    fun deviceOnly(name: String): Boolean = name in DEVICE_ONLY_PREFS || DEVICE_ONLY_PREF_PREFIXES.any { name.startsWith(it) }

    /** Named here as backup material. Pure. */
    fun registered(name: String): Boolean = base(name).let { b -> b in PREFS || PREF_PATTERNS.any { it.matches(b) } }

    /** A top-level file a backup carries. Pure. */
    fun fileKept(name: String): Boolean = name in FILES && name !in DEVICE_ONLY_FILES
}
