package com.sacbuilds.keychain

import org.json.JSONObject
import java.text.Normalizer
import java.util.UUID

enum class LyricLangMode(val code: String, val label: String) {
    TRANSLATE_EN("en", "Translate EN"),
    HINGLISH("hi_latn", "Hinglish"),
    ORIGINAL("orig", "Original");

    companion object {
        fun fromCode(code: String?): LyricLangMode =
            values().firstOrNull { it.code == code } ?: TRANSLATE_EN
    }
}

data class KeychainState(
    val faces: List<String> = KeychainProtocol.FALLBACK_FACES,
    val faceL: Int = 0,
    val faceR: Int = 0,
    val drawMode: Boolean = false,
    val shuffleOn: Boolean = true,
    val shuffleMask: Int = 0x3FFF,
    val invFace: Boolean = false,
    val invDraw: Boolean = false,
    val brightness: Int = 200,
    val stayOnMusic: Boolean = true,
    val lyricOffsetDeci: Int = 0,
    val modeL: Int = 1,
    val modeR: Int = 0,
    val mirrorRight: Boolean = true,
    val burnShift: Boolean = true,
    val nightDim: Boolean = true,
    val isNightDimmed: Boolean = false,
    val lyricAnim: Int = 0,
    val deviceName: String = "Keychain",
    val tzMin: Int = 330,
    val use24: Boolean = false,
    val nightFrom: Int = 0,
    val nightTo: Int = 6,
    val scrollSpd: Int = 30,
    val city: String = "Bengaluru",
    val ecoMode: Boolean = false,
    val idleOffMin: Int = 0,
    val swRun: Boolean = false,
    val swMs: Long = 0L,
    val tmRun: Boolean = false,
    val tmMs: Long = 300_000L,
    val tmDurMs: Long = 300_000L,
    val tmAlarm: Boolean = false,
    val musicActive: Boolean = false,
    val musicPaused: Boolean = false,
    val hasLyrics: Boolean = false,
    val hasSyncedLyrics: Boolean = false,
    val tempC: Float = 0f,
    val hum: Int = -1,
    val wcode: Int = 800,
    val songTitle: String = "Nothing Playing",
    val songArtist: String = "Play music on any app for instant lyrics",
    val activeLyric: String = "Waiting for music..."
)

object KeychainProtocol {
    val SVC_UUID: UUID    = UUID.fromString("6e400001-b5a3-f393-e0a9-e50e24dcca9e")
    val CMD_UUID: UUID    = UUID.fromString("6e400002-b5a3-f393-e0a9-e50e24dcca9e")
    val STATE_UUID: UUID  = UUID.fromString("6e400003-b5a3-f393-e0a9-e50e24dcca9e")
    val LYRICS_UUID: UUID = UUID.fromString("6e400004-b5a3-f393-e0a9-e50e24dcca9e")
    val NOTIFY_UUID: UUID = UUID.fromString("6e400005-b5a3-f393-e0a9-e50e24dcca9e")
    val CANVAS_UUID: UUID = UUID.fromString("6e400006-b5a3-f393-e0a9-e50e24dcca9e")
    val CCCD_UUID: UUID   = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

    // Matches keychain_ble.ino face order (including Lighteyes)
    val FALLBACK_FACES = listOf(
        "Flame", "Angry", "Smile", "Gengar", "Headlights", "Kiss",
        "Lighteyes", "Sleepy", "Smirkcry", "Sneezing", "Wheel",
        "Glitch_eye", "Love", "Meteor"
    )

    val SCREEN_MODES = listOf(
        0 to "Auto Cycle",
        1 to "Face Only",
        2 to "Music & Lyrics",
        3 to "Clock",
        4 to "Weather",
        5 to "BLE Card",
        6 to "Canvas",
        7 to "Screen Off"
    )

    private val DIACRITICS_REGEX = Regex("\\p{InCombiningDiacriticalMarks}+")
    private val OTP_KEYWORD_REGEX = Regex(
        "(?i)\\b(otp|one[-\\s]?time|verification\\s+code|login\\s+code|security\\s+code|" +
            "passcode|cvv|mpin|upi\\s*pin|tpin|do\\s+not\\s+share|secret\\s+code)\\b"
    )
    private val BANK_KEYWORD_REGEX = Regex(
        "(?i)\\b(debited|credited|a/c|acct|account|txn|upi|imps|neft|rtgs|" +
            "hdfc|icici|sbi|axis|kotak|yes\\s*bank|paytm|phonepe|gpay|card\\s+ending)\\b"
    )
    private val DIGIT_CODE_REGEX = Regex("\\b\\d{4,8}\\b")

    private val HINGLISH_WORDS = setOf(
        "tum", "tumhe", "tumhein", "tumse", "tumhara", "tumhari", "tumhare",
        "tera", "teri", "tere", "tujhe", "tujhse", "tujhko", "tu",
        "mera", "meri", "mere", "mujhe", "mujhse", "mujhko", "main", "mein", "hum", "humein", "humko",
        "dil", "pyaar", "pyar", "ishq", "mohabbat", "zindagi", "khuda", "rab",
        "nahi", "nahin", "kya", "kyun", "kyon", "kabhi", "yaad", "yaadein", "raat", "raatein",
        "chaand", "chand", "saath", "sath", "khwab", "aankhon", "aankhein", "dhadkan", "jaan",
        "humsafar", "lamhe", "baatein", "saanson", "duniya", "abhi", "sanam", "yaara",
        "chahun", "chaha", "bina", "wafa", "intezaar", "khushi", "gham", "aashiq", "deewana",
        "khamoshi", "darmiyan", "rehna", "jeena", "marna", "hai", "hain", "hoon", "tha", "thi", "the",
        "koi", "kuch", "sab", "yeh", "woh", "ab", "phir", "sirf", "bas", "aur", "lekin", "magar",
        "har", "pal", "kal", "aaj", "subah", "shaam", "baadal", "baarish", "hawa", "safar", "manzil"
    )

    fun containsDevanagari(text: String): Boolean {
        for (ch in text) {
            if (ch in '\u0900'..'\u097F') return true
        }
        return false
    }

    fun looksRomanizedHindi(text: String): Boolean {
        val tokens = text.lowercase()
            .replace(Regex("\\[\\d+:\\d+(?:\\.\\d+)?]"), " ")
            .split(Regex("[^a-z]+"))
            .filter { it.length >= 2 }
        if (tokens.size < 4) return false
        var hits = 0
        for (w in tokens) {
            if (w in HINGLISH_WORDS) hits++
        }
        return hits >= 4 && (hits.toFloat() / tokens.size.toFloat()) >= 0.14f
    }

    /**
     * Offline Devanagari -> readable Hinglish transliterator.
     * Used for Hinglish mode, offline fallback, and Hindi WhatsApp alerts!
     */
    fun devanagariToHinglish(input: String): String {
        if (!containsDevanagari(input)) return input

        val vowels = mapOf(
            '\u0905' to "a",  '\u0906' to "aa", '\u0907' to "i",  '\u0908' to "ee",
            '\u0909' to "u",  '\u090A' to "oo", '\u090B' to "ri", '\u090F' to "e",
            '\u0910' to "ai", '\u0913' to "o",  '\u0914' to "au", '\u090D' to "e", '\u0911' to "o"
        )
        val matras = mapOf(
            '\u093E' to "a",  '\u093F' to "i",  '\u0940' to "ee", '\u0941' to "u",
            '\u0942' to "oo", '\u0943' to "ri", '\u0947' to "e",  '\u0948' to "ai",
            '\u094B' to "o",  '\u094C' to "au", '\u0945' to "e",  '\u0949' to "o"
        )
        val consonants = mapOf(
            '\u0915' to "k",  '\u0916' to "kh", '\u0917' to "g",  '\u0918' to "gh", '\u0919' to "ng",
            '\u091A' to "ch", '\u091B' to "chh",'\u091C' to "j",  '\u091D' to "jh", '\u091E' to "ny",
            '\u091F' to "t",  '\u0920' to "th", '\u0921' to "d",  '\u0922' to "dh", '\u0923' to "n",
            '\u0924' to "t",  '\u0925' to "th", '\u0926' to "d",  '\u0927' to "dh", '\u0928' to "n",
            '\u0929' to "n",  '\u092A' to "p",  '\u092B' to "ph", '\u092C' to "b",  '\u092D' to "bh",
            '\u092E' to "m",  '\u092F' to "y",  '\u0930' to "r",  '\u0931' to "r",  '\u0932' to "l",
            '\u0933' to "l",  '\u0935' to "v",  '\u0936' to "sh", '\u0937' to "sh", '\u0938' to "s",
            '\u0939' to "h",  '\u0958' to "q",  '\u0959' to "kh", '\u095A' to "gh", '\u095B' to "z",
            '\u095C' to "r",  '\u095D' to "rh", '\u095E' to "f",  '\u095F' to "y"
        )
        val nuktaMap = mapOf(
            '\u0915' to "q", '\u0916' to "kh", '\u0917' to "gh", '\u091C' to "z",
            '\u0921' to "r", '\u0922' to "rh", '\u092B' to "f"
        )

        val sb = StringBuilder(input.length + 16)
        var i = 0
        val n = input.length
        while (i < n) {
            val ch = input[i]
            when {
                ch in '\u0966'..'\u096F' -> sb.append(('0'.code + (ch.code - 0x0966)).toChar())
                ch == '\u0964' || ch == '\u0965' -> sb.append('.')
                ch == '\u0901' || ch == '\u0902' -> sb.append('n')
                ch == '\u0903' -> sb.append('h')
                vowels.containsKey(ch) -> sb.append(vowels[ch])
                consonants.containsKey(ch) -> {
                    var base = consonants[ch]!!
                    if (i + 1 < n && input[i + 1] == '\u093C') {
                        base = nuktaMap[ch] ?: base
                        i++
                    }
                    sb.append(base)
                    val next = if (i + 1 < n) input[i + 1] else '\u0000'
                    when {
                        next == '\u094D' -> {
                            // Halant suppresses inherent vowel
                            i++
                        }
                        matras.containsKey(next) -> {
                            sb.append(matras[next])
                            i++
                        }
                        next in '\u0901'..'\u0903' -> {
                            sb.append('a')
                        }
                        // Add inherent 'a' only if another Devanagari letter follows in the same word
                        next in '\u0905'..'\u0939' || next in '\u0958'..'\u095F' -> {
                            sb.append('a')
                        }
                    }
                }
                ch == '\u094D' || ch == '\u093C' -> { /* skip stray combining marks */ }
                else -> sb.append(ch)
            }
            i++
        }
        return sb.toString()
    }

    /**
     * Folds accented Latin (Senorita, Deja Vu), transliterates Devanagari,
     * maps smart punctuation, and guarantees OLED-safe 7-bit ASCII.
     */
    fun toOledAscii(
        input: String,
        fallback: String = "",
        preserveNewlines: Boolean = false
    ): String {
        if (input.isBlank()) return ""
        val pre = if (containsDevanagari(input)) devanagariToHinglish(input) else input
        val folded = DIACRITICS_REGEX.replace(Normalizer.normalize(pre, Normalizer.Form.NFKD), "")
        val sb = StringBuilder(folded.length)
        for (ch in folded) {
            when {
                ch == '\r' -> {}
                ch == '\n' && preserveNewlines -> sb.append('\n')
                ch == '\n' -> sb.append(' ')
                ch.code in 32..126 -> sb.append(ch)
                ch == '\u2018' || ch == '\u2019' -> sb.append('\'')
                ch == '\u201C' || ch == '\u201D' -> sb.append('"')
                ch == '\u2013' || ch == '\u2014' || ch == '\u2022' || ch == '\u00B7' -> sb.append('-')
                ch == '\u2026' -> sb.append("...")
                ch == '\u266A' || ch == '\u266B' -> sb.append('~')
            }
        }
        val cleaned = if (preserveNewlines) sb.toString().trim() else sb.toString().replace(Regex("\\s+"), " ").trim()
        return cleaned.ifEmpty { fallback }
    }

    fun isSensitiveOtpOrBank(title: String, body: String, pkg: String): Boolean {
        val combined = "$title $body"
        if (OTP_KEYWORD_REGEX.containsMatchIn(combined)) return true
        if (BANK_KEYWORD_REGEX.containsMatchIn(combined) && DIGIT_CODE_REGEX.containsMatchIn(combined)) return true
        val lowPkg = pkg.lowercase()
        if (lowPkg.contains("bank") || lowPkg.contains("upi") || lowPkg.contains("authenticator")) return true
        return false
    }

    fun buildNotifyJson(app: String, title: String, msg: String, sec: Int = 12, pin: Boolean = false): String {
        val obj = JSONObject()
        obj.put("app", toOledAscii(app, "ALERT").take(16))
        obj.put("title", toOledAscii(title, "Notification").take(34))
        obj.put("msg", toOledAscii(msg, if (msg.isNotBlank()) "[Non-Latin / Emoji]" else "").take(116))
        obj.put("sec", sec.coerceIn(3, 120))
        obj.put("pin", pin)
        return obj.toString()
    }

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

    fun parseStateLine(line: String, cur: KeychainState): KeychainState {
        if (line.length < 2) return cur
        return try {
            when {
                line.startsWith("N,") -> {
                    val list = line.substring(2).split("|").filter { it.isNotBlank() }
                    if (list.isNotEmpty()) cur.copy(faces = list) else cur
                }
                line.startsWith("S,") -> {
                    val p = line.split(",")
                    if (p.size < 18) return cur
                    cur.copy(
                        faceL = p[1].toIntOrNull() ?: cur.faceL,
                        faceR = p[2].toIntOrNull() ?: cur.faceR,
                        drawMode = p[3] == "1",
                        shuffleOn = p[4] == "1",
                        shuffleMask = p[5].toIntOrNull() ?: cur.shuffleMask,
                        invFace = p[6] == "1",
                        invDraw = p[7] == "1",
                        brightness = p[8].toIntOrNull() ?: cur.brightness,
                        stayOnMusic = p[9] == "1",
                        lyricOffsetDeci = p[10].toIntOrNull() ?: cur.lyricOffsetDeci,
                        modeL = p[11].toIntOrNull() ?: cur.modeL,
                        modeR = p[12].toIntOrNull() ?: cur.modeR,
                        mirrorRight = p[13] == "1",
                        burnShift = p[14] == "1",
                        nightDim = p[15] == "1",
                        isNightDimmed = p[16] == "1",
                        lyricAnim = p[17].toIntOrNull() ?: cur.lyricAnim,
                        deviceName = p.getOrNull(18)?.takeIf { it.isNotBlank() } ?: cur.deviceName
                    )
                }
                line.startsWith("C,") -> {
                    val pipe = line.indexOf('|')
                    val head = if (pipe > 0) line.substring(2, pipe) else line.substring(2)
                    val cityStr = if (pipe > 0 && pipe + 1 < line.length) line.substring(pipe + 1) else cur.city
                    val p = head.split(",")
                    if (p.size < 5) return cur
                    cur.copy(
                        tzMin = p[0].toIntOrNull() ?: cur.tzMin,
                        use24 = p[1] == "1",
                        nightFrom = p[2].toIntOrNull() ?: cur.nightFrom,
                        nightTo = p[3].toIntOrNull() ?: cur.nightTo,
                        scrollSpd = p[4].toIntOrNull() ?: cur.scrollSpd,
                        city = cityStr.ifBlank { cur.city }
                    )
                }
                line.startsWith("P,") -> {
                    val p = line.split(",")
                    if (p.size < 3) return cur
                    cur.copy(
                        ecoMode = p[1] == "1",
                        idleOffMin = p[2].toIntOrNull() ?: cur.idleOffMin
                    )
                }
                line.startsWith("K,") -> {
                    val p = line.split(",")
                    if (p.size < 7) return cur
                    cur.copy(
                        swRun = p[1] == "1",
                        swMs = p[2].toLongOrNull() ?: cur.swMs,
                        tmRun = p[3] == "1",
                        tmMs = p[4].toLongOrNull() ?: cur.tmMs,
                        tmDurMs = p[5].toLongOrNull() ?: cur.tmDurMs,
                        tmAlarm = p[6] == "1"
                    )
                }
                line.startsWith("T,") -> {
                    val p = line.split(",")
                    if (p.size < 9) return cur
                    val tail = p.drop(8).joinToString(",")
                    val parts = tail.split("|")
                    cur.copy(
                        musicActive = p[1] == "1",
                        musicPaused = p[2] == "1",
                        hasLyrics = p[3] == "1",
                        hasSyncedLyrics = p[4] == "1",
                        tempC = p[5].toFloatOrNull() ?: cur.tempC,
                        hum = p[6].toIntOrNull() ?: cur.hum,
                        wcode = p[7].toIntOrNull() ?: cur.wcode,
                        songTitle = parts.getOrNull(0)?.ifBlank { "Nothing Playing" } ?: cur.songTitle,
                        songArtist = parts.getOrNull(1) ?: cur.songArtist,
                        activeLyric = parts.getOrNull(2)?.ifBlank { "Waiting for music..." } ?: cur.activeLyric
                    )
                }
                else -> cur
            }
        } catch (_: Exception) {
            cur
        }
    }
}
