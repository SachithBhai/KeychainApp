package com.sacbuilds.keychain

import android.content.Context
import android.content.SharedPreferences

object KeychainPrefs {
    private const val PREF_NAME = "keychain_studio_prefs"
    private const val LYRIC_CACHE_PREF = "keychain_lyric_cache_v2"

    // SMS is deliberately OFF by default so bank OTPs never leak on screen
    val DEFAULT_ALLOWED_APPS = setOf(
        "com.whatsapp",
        "com.whatsapp.w4b",
        "com.instagram.android",
        "com.google.android.gm",
        "com.google.android.calendar",
        "com.google.android.apps.tasks",
        "com.discord",
        "org.telegram.messenger"
    )

    val KNOWN_APPS = listOf(
        "com.whatsapp" to "WhatsApp",
        "com.whatsapp.w4b" to "WhatsApp Business",
        "com.instagram.android" to "Instagram",
        "com.google.android.gm" to "Gmail",
        "com.google.android.calendar" to "Google Calendar",
        "com.google.android.apps.tasks" to "Google Tasks",
        "com.discord" to "Discord",
        "org.telegram.messenger" to "Telegram",
        "com.google.android.apps.messaging" to "Messages (SMS)",
        "com.google.android.dialer" to "Phone Calls",
        "com.snapchat.android" to "Snapchat",
        "com.twitter.android" to "X / Twitter",
        "com.google.android.keep" to "Google Keep",
        "com.Slack" to "Slack"
    )

    private fun prefs(ctx: Context): SharedPreferences =
        ctx.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    private fun lyricCache(ctx: Context): SharedPreferences =
        ctx.applicationContext.getSharedPreferences(LYRIC_CACHE_PREF, Context.MODE_PRIVATE)

    fun getSavedMac(ctx: Context): String? = prefs(ctx).getString("saved_mac", null)
    fun getSavedName(ctx: Context): String? = prefs(ctx).getString("saved_name", null)

    fun saveDevice(ctx: Context, mac: String, name: String) {
        prefs(ctx).edit()
            .putString("saved_mac", mac)
            .putString("saved_name", name)
            .putBoolean("user_disconnected", false)
            .apply()
    }

    fun clearDevice(ctx: Context) {
        prefs(ctx).edit()
            .remove("saved_mac")
            .remove("saved_name")
            .putBoolean("user_disconnected", true)
            .apply()
    }

    fun isUserDisconnected(ctx: Context): Boolean = prefs(ctx).getBoolean("user_disconnected", false)
    fun setUserDisconnected(ctx: Context, v: Boolean) {
        prefs(ctx).edit().putBoolean("user_disconnected", v).apply()
    }

    fun getAllowedApps(ctx: Context): Set<String> {
        val stored = prefs(ctx).getStringSet("allowed_apps", null)
        return stored?.toSet() ?: DEFAULT_ALLOWED_APPS
    }

    fun setAppAllowed(ctx: Context, pkg: String, allowed: Boolean) {
        val next = getAllowedApps(ctx).toMutableSet()
        if (allowed) next.add(pkg) else next.remove(pkg)
        prefs(ctx).edit().putStringSet("allowed_apps", next).apply()
    }

    fun isOtpGuardEnabled(ctx: Context): Boolean = prefs(ctx).getBoolean("otp_guard", true)
    fun setOtpGuardEnabled(ctx: Context, enabled: Boolean) {
        prefs(ctx).edit().putBoolean("otp_guard", enabled).apply()
    }

    fun isQuietWhenScreenOn(ctx: Context): Boolean = prefs(ctx).getBoolean("quiet_screen_on", false)
    fun setQuietWhenScreenOn(ctx: Context, enabled: Boolean) {
        prefs(ctx).edit().putBoolean("quiet_screen_on", enabled).apply()
    }

    fun getWeatherCity(ctx: Context): String = prefs(ctx).getString("weather_city", "Bengaluru") ?: "Bengaluru"
    fun setWeatherCity(ctx: Context, city: String) {
        prefs(ctx).edit().putString("weather_city", city.trim().ifEmpty { "Bengaluru" }).apply()
    }

    fun getLyricLangMode(ctx: Context): LyricLangMode =
        LyricLangMode.fromCode(prefs(ctx).getString("lyric_lang_mode", LyricLangMode.TRANSLATE_EN.code))

    fun setLyricLangMode(ctx: Context, mode: LyricLangMode) {
        prefs(ctx).edit().putString("lyric_lang_mode", mode.code).apply()
    }

    // Offline lyric cache keyed by mode + artist + title
    fun getCachedLyrics(ctx: Context, mode: LyricLangMode, artist: String, title: String): Pair<Boolean, String>? {
        val key = "${mode.code}|${artist.lowercase().trim()}|${title.lowercase().trim()}"
        val raw = lyricCache(ctx).getString(key, null) ?: return null
        if (raw.length < 2) return null
        val synced = raw[0] == '1'
        return synced to raw.substring(2)
    }

    fun putCachedLyrics(ctx: Context, mode: LyricLangMode, artist: String, title: String, synced: Boolean, lrc: String) {
        val sp = lyricCache(ctx)
        if (sp.all.size > 120) {
            sp.edit().clear().apply()
        }
        val key = "${mode.code}|${artist.lowercase().trim()}|${title.lowercase().trim()}"
        val payload = (if (synced) "1|" else "0|") + lrc
        sp.edit().putString(key, payload).apply()
    }
}
