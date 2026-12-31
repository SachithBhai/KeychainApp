package com.sacbuilds.keychain

import java.text.Normalizer
import java.util.UUID

/**
 * Shared GATT UUIDs and protocol helpers matching `keychain_ble.ino`.
 */
object KeychainProtocol {
    val SVC_UUID: UUID    = UUID.fromString("6e400001-b5a3-f393-e0a9-e50e24dcca9e")
    val CMD_UUID: UUID    = UUID.fromString("6e400002-b5a3-f393-e0a9-e50e24dcca9e")
    val STATE_UUID: UUID  = UUID.fromString("6e400003-b5a3-f393-e0a9-e50e24dcca9e")
    val LYRICS_UUID: UUID = UUID.fromString("6e400004-b5a3-f393-e0a9-e50e24dcca9e")
    val NOTIFY_UUID: UUID = UUID.fromString("6e400005-b5a3-f393-e0a9-e50e24dcca9e")
    val CANVAS_UUID: UUID = UUID.fromString("6e400006-b5a3-f393-e0a9-e50e24dcca9e")
    val CCCD_UUID: UUID   = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

    val SCREEN_MODES = listOf(
        "Auto Cycle",
        "Face Only",
        "Music & Lyrics",
        "Clock HUD",
        "Weather HUD",
        "BLE Pair Card",
        "Pixel Canvas",
        "Screen Off"
    )

    val LYRIC_ANIMS = listOf("Slide", "Type", "Wave")

    val FALLBACK_FACES = listOf(
        "Flame", "Angry", "Smile", "Gengar", "Headlights", "Kiss",
        "Lighteyes", "Sleepy", "Smirkcry", "Sneezing", "Wheel",
        "Glitch_eye", "Love", "Meteor"
    )

    val FACE_EMOJIS = mapOf(
        "Flame" to "\uD83D\uDD25",
        "Angry" to "\uD83D\uDE20",
        "Smile" to "\uD83D\uDE0A",
        "Gengar" to "\uD83D\uDC7B",
        "Headlights" to "\uD83D\uDE97",
        "Kiss" to "\uD83D\uDE18",
        "Lighteyes" to "\uD83D\uDCA1",
        "Sleepy" to "\uD83D\uDE34",
        "Smirkcry" to "\uD83D\uDE22",
        "Sneezing" to "\uD83E\uDD27",
        "Wheel" to "\uD83C\uDFA2",
        "Glitch_eye" to "\uD83D\uDC41",
        "Love" to "\uD83D\uDC96",
        "Meteor" to "\uD83C\uDF20"
    )

    private val DIACRITICS_REGEX = Regex("\\p{InCombiningDiacriticalMarks}+")
    private val OTP_KEYWORD_REGEX = Regex(
        "\\b(otp|one[-\\s]?time|verification\\s+code|security\\s+code|login\\s+code|passcode|auth\\s+code|2fa|cvv|mpin|upi\\s+pin|secret\\s+code|do\\s+not\\s+share)\\b",
        RegexOption.IGNORE_CASE
    )
    private val CODE_DIGIT_REGEX = Regex("\\b\\d{4,8}\\b")
    private val CODE_CONTEXT_REGEX = Regex(
        "\\b(code|pin|verify|confirm|valid\\s+for|expire|bank|upi|credited|debited|txn|transaction|password)\\b",
        RegexOption.IGNORE_CASE
    )

    /** Detects OTPs, 2FA codes, and sensitive banking notifications so they stay off the OLED. */
    fun containsSensitiveOtp(title: String, body: String): Boolean {
        val combined = "$title $body"
        if (OTP_KEYWORD_REGEX.containsMatchIn(combined)) return true
        return CODE_DIGIT_REGEX.containsMatchIn(combined) && CODE_CONTEXT_REGEX.containsMatchIn(combined)
    }

    /** Decomposes accented Latin characters (e.g. Señorita -> Senorita, Déjà -> Deja). */
    private fun foldLatinAccents(raw: String): String {
        val folded = Normalizer.normalize(raw, Normalizer.Form.NFD)
        return DIACRITICS_REGEX.replace(folded, "")
            .replace("\u00DF", "ss")
            .replace("\u00F8", "o").replace("\u00D8", "O")
            .replace("\u00E6", "ae").replace("\u00C6", "AE")
            .replace("\u0153", "oe").replace("\u0152", "OE")
            .replace("\u0142", "l").replace("\u0141", "L")
            .replace("\u0111", "d").replace("\u0110", "D")
    }

    /**
     * Sanitizes UTF-8 into crisp OLED-friendly ASCII while preserving accented letters.
     * If non-Latin script or emojis leave an empty result, returns a readable placeholder.
     */
    fun toOledAscii(input: String, maxLen: Int = 120, fallbackOnEmpty: String = ""): String {
        val normalized = foldLatinAccents(input)
        val sb = StringBuilder()
        for (ch in normalized) {
            if (sb.length >= maxLen) break
            when (ch) {
                '\u2018', '\u2019' -> sb.append('\'')
                '\u201C', '\u201D' -> sb.append('"')
                '\u2013', '\u2014', '\u2022', '\u00B7' -> sb.append('-')
                '\u2026' -> if (sb.length + 3 <= maxLen) sb.append("...")
                '\u266A', '\u266B' -> sb.append('~')
                '\n', '\r', '\t' -> sb.append(' ')
                '|' -> sb.append('/') // Reserve pipe as protocol delimiter
                else -> if (ch.code in 32..126) sb.append(ch)
            }
        }
        val clean = sb.toString().trim()
        if (clean.isNotEmpty() || input.isBlank()) return clean
        if (fallbackOnEmpty.isNotEmpty()) return fallbackOnEmpty
        val hasNonLatinLetters = input.any { Character.isLetter(it) }
        return if (hasNonLatinLetters) "[Non-Latin Text]" else "[Emoji]"
    }

    /** Sanitizes multi-line LRC text while folding Latin accents and keeping newlines intact. */
    fun sanitizeLrc(input: String): String {
        val normalized = foldLatinAccents(input)
        val sb = StringBuilder(normalized.length)
        for (ch in normalized) {
            when (ch) {
                '\n' -> sb.append('\n')
                '\r' -> Unit
                '\u2018', '\u2019' -> sb.append('\'')
                '\u201C', '\u201D' -> sb.append('"')
                '\u2013', '\u2014' -> sb.append('-')
                '\u2026' -> sb.append("...")
                '\u266A', '\u266B' -> sb.append('~')
                else -> if (ch.code in 32..126) sb.append(ch)
            }
        }
        return sb.toString()
    }

    /** Minimal JSON string escaper (keeps APK tiny with zero external JSON libs). */
    fun jsonEscape(input: String): String {
        val sb = StringBuilder(input.length + 8)
        for (ch in input) {
            when (ch) {
                '\\' -> sb.append("\\\\")
                '"' -> sb.append("\\\"")
                '\n', '\r', '\t' -> sb.append(' ')
                else -> if (ch.code in 32..126) sb.append(ch)
            }
        }
        return sb.toString()
    }

    fun cleanTrackTitle(raw: String): String {
        var s = raw
        listOf(" (", " [", " - ").forEach { sep ->
            val p = s.indexOf(sep)
            if (p > 2) s = s.substring(0, p)
        }
        return s.trim()
    }

    fun cleanArtistName(raw: String): String {
        var s = raw
        val low = s.lowercase()
        val seps = listOf(" - ", ", ", " feat.", " feat ", " ft.", " ft ", " & ", " x ")
        var cut = -1
        for (sep in seps) {
            val p = low.indexOf(sep)
            if (p > 1 && (cut == -1 || p < cut)) cut = p
        }
        if (cut > 1) s = s.substring(0, cut)
        return s.trim()
    }

    /** Converts Open-Meteo WMO code to OpenWeatherMap code used by OLED icons. */
    fun wmoToOwm(wmo: Int): Int = when {
        wmo == 0 -> 800
        wmo in 1..2 -> 801
        wmo == 3 -> 803
        wmo == 45 || wmo == 48 -> 741
        wmo in 51..67 -> 500
        wmo in 71..77 -> 600
        wmo in 80..82 -> 521
        wmo >= 95 -> 211
        else -> 803
    }
}

enum class BleConnStatus { DISCONNECTED, SCANNING, CONNECTING, PAIRING, CONNECTED }

data class ScannedDevice(
    val name: String,
    val address: String,
    val rssi: Int
)

data class KeychainState(
    val faces: List<String> = emptyList(),
    val faceL: Int = 0,
    val faceR: Int = 0,
    val drawMode: Boolean = false,
    val shuffleOn: Boolean = true,
    val shuffleMask: Int = 16383,
    val invFace: Boolean = false,
    val invDraw: Boolean = false,
    val brightness: Int = 200,
    val stayOnMusic: Boolean = true,
    val lyricOffsetTenths: Int = 0,
    val modeL: Int = 1,
    val modeR: Int = 0,
    val mirrorRight: Boolean = true,
    val burnShift: Boolean = true,
    val nightDim: Boolean = true,
    val nightNow: Boolean = false,
    val lyricAnim: Int = 0,
    val deviceName: String = "",
    val ecoMode: Boolean = false,
    val idleOffMin: Int = 0,
    val city: String = "BLR",
    val tzMin: Int = 330,
    val use24: Boolean = false,
    val nightFrom: Int = 0,
    val nightTo: Int = 6,
    val scrollSpeed: Int = 30
)

data class TelemetryState(
    val playing: Boolean = false,
    val paused: Boolean = false,
    val hasLyrics: Boolean = false,
    val hasSyncedLyrics: Boolean = false,
    val tempC: Float = 0f,
    val humidity: Int = -1,
    val weatherCode: Int = 800,
    val title: String = "Nothing Playing",
    val artist: String = "Play music on any app for instant lyrics",
    val activeLyric: String = "Waiting for music..."
)

data class ToolTelemetry(
    val swRunning: Boolean = false,
    val swMs: Long = 0L,
    val tmRunning: Boolean = false,
    val tmLeftMs: Long = 300_000L,
    val tmDurMs: Long = 300_000L,
    val ringing: Boolean = false
)

data class LyricResult(
    val text: String,
    val synced: Boolean,
    val durationMs: Long,
    val fromCache: Boolean
)

data class AppToggleItem(
    val packageName: String,
    val label: String,
    val enabled: Boolean
)
