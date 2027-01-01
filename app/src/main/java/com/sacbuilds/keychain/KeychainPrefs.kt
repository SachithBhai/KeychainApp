package com.sacbuilds.keychain

import android.content.Context

object KeychainPrefs {
    private const val PREF_NAME = "keychain_studio_prefs"

    private const val KEY_SAVED_MAC = "saved_mac"
    private const val KEY_SAVED_NAME = "saved_name"
    private const val KEY_USER_DISCONNECTED = "user_disconnected"
    private const val KEY_WEATHER_CITY = "weather_city"
    private const val KEY_OTP_GUARD = "otp_guard"
    private const val KEY_QUIET_SCREEN_ON = "quiet_screen_on"
    private const val KEY_ALLOWED_APPS = "allowed_apps"
    private const val KEY_LYRIC_LANG_MODE = "lyric_lang_mode"

    val KNOWN_APPS: List<Pair<String, String>> = listOf(
        "com.whatsapp" to "WhatsApp",
        "com.whatsapp.w4b" to "WhatsApp Business",
        "com.instagram.android" to "Instagram",
        "com.google.android.gm" to "Gmail",
        "com.google.android.calendar" to "Google Calendar",
        "com.google.android.apps.tasks" to "Google Tasks",
        "com.google.android.keep" to "Google Keep",
        "com.discord" to "Discord",
        "org.telegram.messenger" to "Telegram",
        "com.snapchat.android" to "Snapchat",
        "com.slack" to "Slack",
        "com.microsoft.teams" to "Microsoft Teams",
        "com.google.android.deskclock" to "Clock / Alarms",
        "com.google.android.apps.messaging" to "Messages (SMS)"
    )

    val POPULAR_PACKAGES: Set<String> = KNOWN_APPS.map { it.first }.toSet()

    // SMS is intentionally OFF by default to prevent accidental OTP leaks
    private val DEFAULT_ALLOWED_APPS: Set<String> = setOf(
        "com.whatsapp",
        "com.whatsapp.w4b",
        "com.instagram.android",
        "com.google.android.gm",
        "com.google.android.calendar",
        "com.google.android.apps.tasks",
        "com.discord",
        "org.telegram.messenger",
        "com.google.android.deskclock"
    )

    private fun prefs(ctx: Context) =
        ctx.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    fun saveDevice(ctx: Context, mac: String, name: String) {
        prefs(ctx).edit()
            .putString(KEY_SAVED_MAC, mac)
            .putString(KEY_SAVED_NAME, name)
            .putBoolean(KEY_USER_DISCONNECTED, false)
            .apply()
    }

    fun getSavedMac(ctx: Context): String? = prefs(ctx).getString(KEY_SAVED_MAC, null)
    fun getSavedName(ctx: Context): String? = prefs(ctx).getString(KEY_SAVED_NAME, null)

    fun clearSavedDevice(ctx: Context) {
        prefs(ctx).edit()
            .remove(KEY_SAVED_MAC)
            .remove(KEY_SAVED_NAME)
            .putBoolean(KEY_USER_DISCONNECTED, false)
            .apply()
    }

    fun isUserDisconnected(ctx: Context): Boolean = prefs(ctx).getBoolean(KEY_USER_DISCONNECTED, false)
    fun setUserDisconnected(ctx: Context, v: Boolean) {
        prefs(ctx).edit().putBoolean(KEY_USER_DISCONNECTED, v).apply()
    }

    fun getWeatherCity(ctx: Context): String = prefs(ctx).getString(KEY_WEATHER_CITY, "Bengaluru") ?: "Bengaluru"
    fun setWeatherCity(ctx: Context, city: String) {
        prefs(ctx).edit().putString(KEY_WEATHER_CITY, city.trim().ifEmpty { "Bengaluru" }).apply()
    }

    fun isOtpGuardEnabled(ctx: Context): Boolean = prefs(ctx).getBoolean(KEY_OTP_GUARD, true)
    fun setOtpGuardEnabled(ctx: Context, enabled: Boolean) {
        prefs(ctx).edit().putBoolean(KEY_OTP_GUARD, enabled).apply()
    }

    fun isQuietWhenScreenOn(ctx: Context): Boolean = prefs(ctx).getBoolean(KEY_QUIET_SCREEN_ON, false)
    fun setQuietWhenScreenOn(ctx: Context, enabled: Boolean) {
        prefs(ctx).edit().putBoolean(KEY_QUIET_SCREEN_ON, enabled).apply()
    }

    fun getAllowedApps(ctx: Context): Set<String> {
        val saved = prefs(ctx).getStringSet(KEY_ALLOWED_APPS, null)
        return saved?.toSet() ?: DEFAULT_ALLOWED_APPS
    }

    fun setAppAllowed(ctx: Context, pkg: String, allowed: Boolean) {
        val cur = getAllowedApps(ctx).toMutableSet()
        if (allowed) cur.add(pkg) else cur.remove(pkg)
        prefs(ctx).edit().putStringSet(KEY_ALLOWED_APPS, cur).apply()
    }

    fun getLyricLangMode(ctx: Context): LyricLangMode =
        LyricLangMode.fromKey(prefs(ctx).getString(KEY_LYRIC_LANG_MODE, LyricLangMode.TRANSLATE_EN.key))

    fun setLyricLangMode(ctx: Context, mode: LyricLangMode) {
        prefs(ctx).edit().putString(KEY_LYRIC_LANG_MODE, mode.key).apply()
    }
}
