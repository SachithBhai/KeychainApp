package com.sacbuilds.keychain

import android.content.Context

object KeychainPrefs {
    private const val PREF_NAME = "keychain_studio_prefs"
    private const val KEY_DEVICE_ADDR = "device_addr"
    private const val KEY_DEVICE_NAME = "device_name"
    private const val KEY_USER_DISCONNECTED = "user_disconnected"
    private const val KEY_ALLOWED_APPS = "allowed_apps"
    private const val KEY_OTP_GUARD = "otp_guard"
    private const val KEY_QUIET_UNLOCKED = "quiet_unlocked"
    private const val KEY_WEATHER_CITY = "weather_city"
    private const val KEY_LYRIC_MODE = "lyric_mode"
    private const val KEY_CLEAR_STAMP = "clear_before_stamp"

    // Curated presets; SMS is intentionally OFF by default for privacy
    val PRESET_APPS = listOf(
        "com.whatsapp" to "WhatsApp",
        "com.whatsapp.w4b" to "WhatsApp Business",
        "com.instagram.android" to "Instagram",
        "com.google.android.gm" to "Gmail",
        "com.google.android.calendar" to "Google Calendar",
        "com.google.android.apps.tasks" to "Google Tasks",
        "com.google.android.keep" to "Google Keep",
        "org.telegram.messenger" to "Telegram",
        "com.discord" to "Discord",
        "com.snapchat.android" to "Snapchat",
        "com.google.android.deskclock" to "Clock / Alarm",
        "com.google.android.dialer" to "Phone Calls",
        "com.google.android.apps.messaging" to "Messages (SMS)",
        "com.microsoft.teams" to "Microsoft Teams"
    )

    private val DEFAULT_ALLOWED_APPS = setOf(
        "com.whatsapp",
        "com.instagram.android",
        "com.google.android.gm",
        "com.google.android.calendar",
        "com.google.android.apps.tasks",
        "com.google.android.deskclock",
        "com.discord",
        "org.telegram.messenger"
    )

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    fun getSavedAddress(ctx: Context): String? = prefs(ctx).getString(KEY_DEVICE_ADDR, null)
    fun getSavedName(ctx: Context): String = prefs(ctx).getString(KEY_DEVICE_NAME, "Keychain") ?: "Keychain"

    fun saveDevice(ctx: Context, address: String, name: String) {
        prefs(ctx).edit()
            .putString(KEY_DEVICE_ADDR, address)
            .putString(KEY_DEVICE_NAME, name)
            .putBoolean(KEY_USER_DISCONNECTED, false)
            .apply()
    }

    fun clearDevice(ctx: Context) {
        prefs(ctx).edit()
            .remove(KEY_DEVICE_ADDR)
            .remove(KEY_DEVICE_NAME)
            .putBoolean(KEY_USER_DISCONNECTED, true)
            .apply()
    }

    fun isUserDisconnected(ctx: Context): Boolean = prefs(ctx).getBoolean(KEY_USER_DISCONNECTED, false)
    fun setUserDisconnected(ctx: Context, value: Boolean) {
        prefs(ctx).edit().putBoolean(KEY_USER_DISCONNECTED, value).apply()
    }

    fun getAllowedApps(ctx: Context): Set<String> {
        val saved = prefs(ctx).getStringSet(KEY_ALLOWED_APPS, null)
        return saved?.toSet() ?: DEFAULT_ALLOWED_APPS
    }

    fun setAppAllowed(ctx: Context, pkg: String, allowed: Boolean) {
        val set = getAllowedApps(ctx).toMutableSet()
        if (allowed) set.add(pkg) else set.remove(pkg)
        prefs(ctx).edit().putStringSet(KEY_ALLOWED_APPS, set).apply()
    }

    fun isOtpGuardEnabled(ctx: Context): Boolean = prefs(ctx).getBoolean(KEY_OTP_GUARD, true)
    fun setOtpGuardEnabled(ctx: Context, enabled: Boolean) {
        prefs(ctx).edit().putBoolean(KEY_OTP_GUARD, enabled).apply()
    }

    fun isQuietWhenUnlocked(ctx: Context): Boolean = prefs(ctx).getBoolean(KEY_QUIET_UNLOCKED, false)
    fun setQuietWhenUnlocked(ctx: Context, enabled: Boolean) {
        prefs(ctx).edit().putBoolean(KEY_QUIET_UNLOCKED, enabled).apply()
    }

    fun getWeatherCity(ctx: Context): String = prefs(ctx).getString(KEY_WEATHER_CITY, "Bengaluru") ?: "Bengaluru"
    fun setWeatherCity(ctx: Context, city: String) {
        prefs(ctx).edit().putString(KEY_WEATHER_CITY, city.trim()).apply()
    }

    fun getLyricMode(ctx: Context): Int = prefs(ctx).getInt(KEY_LYRIC_MODE, KeychainProtocol.LYRIC_MODE_TRANSLATE_EN)
    fun setLyricMode(ctx: Context, mode: Int) {
        prefs(ctx).edit().putInt(KEY_LYRIC_MODE, mode).apply()
    }

    fun isClearBeforeStamp(ctx: Context): Boolean = prefs(ctx).getBoolean(KEY_CLEAR_STAMP, true)
    fun setClearBeforeStamp(ctx: Context, enabled: Boolean) {
        prefs(ctx).edit().putBoolean(KEY_CLEAR_STAMP, enabled).apply()
    }
}
