package com.sacbuilds.keychain

import android.content.Context
import android.content.SharedPreferences
import java.io.File
import java.security.MessageDigest

/**
 * Stores paired device info, allowed notification apps, OTP guard, weather city,
 * and an offline disk cache for LRCLIB lyrics (enables 0ms repeat-song lyrics).
 */
class KeychainPrefs(context: Context) {
    private val appCtx = context.applicationContext
    private val prefs: SharedPreferences =
        appCtx.getSharedPreferences("keychain_studio_prefs", Context.MODE_PRIVATE)
    private val cacheDir = File(appCtx.filesDir, "lyrics_cache").apply { mkdirs() }

    companion object {
        // SMS is intentionally OFF by default to keep bank OTPs private; users can opt in under Alerts.
        private val DEFAULT_ALLOWED_APPS = setOf(
            "com.whatsapp",
            "com.whatsapp.w4b",
            "com.instagram.android",
            "com.google.android.gm",
            "com.google.android.calendar",
            "com.google.android.apps.tasks",
            "org.telegram.messenger",
            "com.discord",
            "com.android.dialer",
            "com.google.android.dialer"
        )
    }

    var lastDeviceMac: String?
        get() = prefs.getString("last_mac", null)
        set(value) = prefs.edit().putString("last_mac", value).apply()

    var lastDeviceName: String
        get() = prefs.getString("last_name", "Keychain") ?: "Keychain"
        set(value) = prefs.edit().putString("last_name", value).apply()

    var userDisconnected: Boolean
        get() = prefs.getBoolean("user_disconnected", false)
        set(value) = prefs.edit().putBoolean("user_disconnected", value).apply()

    var weatherCity: String
        get() = prefs.getString("weather_city", "Bengaluru") ?: "Bengaluru"
        set(value) = prefs.edit().putString("weather_city", value).apply()

    var quietWhenScreenOn: Boolean
        get() = prefs.getBoolean("quiet_screen_on", false)
        set(value) = prefs.edit().putBoolean("quiet_screen_on", value).apply()

    var blockOtpAlerts: Boolean
        get() = prefs.getBoolean("block_otp_alerts", true)
        set(value) = prefs.edit().putBoolean("block_otp_alerts", value).apply()

    var use24Hour: Boolean
        get() = prefs.getBoolean("use_24h", false)
        set(value) = prefs.edit().putBoolean("use_24h", value).apply()

    fun getAllowedPackages(): Set<String> {
        return prefs.getStringSet("allowed_pkgs", null) ?: DEFAULT_ALLOWED_APPS
    }

    fun isPackageAllowed(pkg: String): Boolean = getAllowedPackages().contains(pkg)

    fun setPackageAllowed(pkg: String, allowed: Boolean) {
        val updated = getAllowedPackages().toMutableSet()
        if (allowed) updated.add(pkg) else updated.remove(pkg)
        prefs.edit().putStringSet("allowed_pkgs", updated).apply()
    }

    private fun lyricCacheFile(artist: String, title: String): File {
        val key = "${artist.lowercase().trim()}|${title.lowercase().trim()}"
        val hash = MessageDigest.getInstance("SHA-256")
            .digest(key.toByteArray())
            .joinToString("") { "%02x".format(it) }
            .take(24)
        return File(cacheDir, "$hash.lrc")
    }

    fun getCachedLyrics(artist: String, title: String): LyricResult? {
        return try {
            val f = lyricCacheFile(artist, title)
            if (!f.exists()) return null
            val lines = f.readLines()
            if (lines.size < 2) return null
            val meta = lines[0].split(",")
            val synced = meta.getOrNull(0) == "1"
            val durMs = meta.getOrNull(1)?.toLongOrNull() ?: 180_000L
            val body = lines.drop(1).joinToString("\n")
            if (body.isBlank()) null else LyricResult(body, synced, durMs, fromCache = true)
        } catch (_: Exception) {
            null
        }
    }

    fun saveCachedLyrics(artist: String, title: String, text: String, synced: Boolean, durMs: Long) {
        try {
            val f = lyricCacheFile(artist, title)
            f.writeText("${if (synced) 1 else 0},$durMs\n$text")
        } catch (_: Exception) {
        }
    }

    fun clearLyricsCache(): Int {
        val files = cacheDir.listFiles() ?: return 0
        var count = 0
        files.forEach { if (it.delete()) count++ }
        return count
    }
}
