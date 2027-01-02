package com.sacbuilds.keychain

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONObject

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
    private const val KEY_ALARMS_JSON = "alarms_json"

    private val _alarmsVersion = MutableStateFlow(0)
    val alarmsVersion: StateFlow<Int> = _alarmsVersion.asStateFlow()

    // Safe defaults: SMS & banking OFF by default so OTPs never leak on screen
    val DEFAULT_ALLOWED_APPS = setOf(
        "com.whatsapp",
        "com.whatsapp.w4b",
        "com.instagram.android",
        "com.google.android.calendar",
        "com.google.android.apps.tasks",
        "com.google.android.gm",
        "com.discord",
        "org.telegram.messenger"
    )

    private fun prefs(ctx: Context) =
        ctx.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    fun getDeviceAddr(ctx: Context): String? = prefs(ctx).getString(KEY_DEVICE_ADDR, null)
    fun getDeviceName(ctx: Context): String = prefs(ctx).getString(KEY_DEVICE_NAME, "Keychain") ?: "Keychain"

    fun saveDevice(ctx: Context, addr: String, name: String) {
        prefs(ctx).edit()
            .putString(KEY_DEVICE_ADDR, addr)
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
    fun setUserDisconnected(ctx: Context, v: Boolean) {
        prefs(ctx).edit().putBoolean(KEY_USER_DISCONNECTED, v).apply()
    }

    fun getAllowedApps(ctx: Context): Set<String> {
        return prefs(ctx).getStringSet(KEY_ALLOWED_APPS, DEFAULT_ALLOWED_APPS) ?: DEFAULT_ALLOWED_APPS
    }

    fun setAppAllowed(ctx: Context, pkg: String, allowed: Boolean) {
        val next = getAllowedApps(ctx).toMutableSet()
        if (allowed) next.add(pkg) else next.remove(pkg)
        prefs(ctx).edit().putStringSet(KEY_ALLOWED_APPS, next).apply()
    }

    fun isOtpGuardEnabled(ctx: Context): Boolean = prefs(ctx).getBoolean(KEY_OTP_GUARD, true)
    fun setOtpGuardEnabled(ctx: Context, enabled: Boolean) {
        prefs(ctx).edit().putBoolean(KEY_OTP_GUARD, enabled).apply()
    }

    fun isQuietWhenUnlocked(ctx: Context): Boolean = prefs(ctx).getBoolean(KEY_QUIET_UNLOCKED, false)
    fun setQuietWhenUnlocked(ctx: Context, quiet: Boolean) {
        prefs(ctx).edit().putBoolean(KEY_QUIET_UNLOCKED, quiet).apply()
    }

    fun getWeatherCity(ctx: Context): String = prefs(ctx).getString(KEY_WEATHER_CITY, "Bengaluru") ?: "Bengaluru"
    fun setWeatherCity(ctx: Context, city: String) {
        val clean = city.trim().ifEmpty { "Bengaluru" }
        prefs(ctx).edit().putString(KEY_WEATHER_CITY, clean).apply()
    }

    fun getLyricMode(ctx: Context): Int = prefs(ctx).getInt(KEY_LYRIC_MODE, 0).coerceIn(0, 2)
    fun setLyricMode(ctx: Context, mode: Int) {
        prefs(ctx).edit().putInt(KEY_LYRIC_MODE, mode.coerceIn(0, 2)).apply()
    }

    fun isClearBeforeStamp(ctx: Context): Boolean = prefs(ctx).getBoolean(KEY_CLEAR_STAMP, true)
    fun setClearBeforeStamp(ctx: Context, enabled: Boolean) {
        prefs(ctx).edit().putBoolean(KEY_CLEAR_STAMP, enabled).apply()
    }

    fun getAlarms(ctx: Context): List<KeychainAlarm> {
        val raw = prefs(ctx).getString(KEY_ALARMS_JSON, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            val list = ArrayList<KeychainAlarm>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                list.add(
                    KeychainAlarm(
                        id = o.optString("id", java.util.UUID.randomUUID().toString()),
                        hour = o.optInt("hour", 7).coerceIn(0, 23),
                        minute = o.optInt("minute", 0).coerceIn(0, 59),
                        label = o.optString("label", "Alarm"),
                        enabled = o.optBoolean("enabled", true),
                        repeatDaily = o.optBoolean("repeatDaily", false)
                    )
                )
            }
            list.sortedWith(compareBy<KeychainAlarm> { it.hour }.thenBy { it.minute })
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveAlarms(ctx: Context, alarms: List<KeychainAlarm>) {
        val arr = JSONArray()
        alarms.forEach { a ->
            arr.put(
                JSONObject().apply {
                    put("id", a.id)
                    put("hour", a.hour)
                    put("minute", a.minute)
                    put("label", a.label)
                    put("enabled", a.enabled)
                    put("repeatDaily", a.repeatDaily)
                }
            )
        }
        prefs(ctx).edit().putString(KEY_ALARMS_JSON, arr.toString()).apply()
        _alarmsVersion.update { it + 1 }
    }
}
