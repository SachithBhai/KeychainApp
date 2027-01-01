package com.sacbuilds.keychain

import android.content.Context
import org.json.JSONArray
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.text.Normalizer
import java.util.Locale
import java.util.UUID

object KeychainProtocol {
    val SVC_UUID: UUID = UUID.fromString("6e400001-b5a3-f393-e0a9-e50e24dcca9e")
    val CMD_UUID: UUID = UUID.fromString("6e400002-b5a3-f393-e0a9-e50e24dcca9e")
    val STATE_UUID: UUID = UUID.fromString("6e400003-b5a3-f393-e0a9-e50e24dcca9e")
    val LYRICS_UUID: UUID = UUID.fromString("6e400004-b5a3-f393-e0a9-e50e24dcca9e")
    val NOTIFY_UUID: UUID = UUID.fromString("6e400005-b5a3-f393-e0a9-e50e24dcca9e")
    val CANVAS_UUID: UUID = UUID.fromString("6e400006-b5a3-f393-e0a9-e50e24dcca9e")
    val CCCD_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

    const val LYRIC_MODE_TRANSLATE_EN = 0
    const val LYRIC_MODE_HINGLISH = 1
    const val LYRIC_MODE_ORIGINAL = 2

    val DEFAULT_FACES = listOf(
        "Flame", "Angry", "Smile", "Gengar", "Headlights", "Kiss",
        "Lighteyes", "Sleepy", "Smirkcry", "Sneezing", "Wheel",
        "Glitch_eye", "Love", "Meteor"
    )

    // Fold Latin accents (e.g. Señorita -> Senorita) and strip unsupported glyphs cleanly
    fun toOledAscii(raw: String, emptyFallback: String = ""): String {
        if (raw.isBlank()) return ""
        val pre = raw
            .replace("\u2018", "'").replace("\u2019", "'")
            .replace("\u201C", "\"").replace("\u201D", "\"")
            .replace("\u2013", "-").replace("\u2014", "-")
            .replace("\u2026", "...").replace("\u00B7", "-")
            .replace("\u266A", "~").replace("\u266B", "~")
        val normalized = Normalizer.normalize(pre, Normalizer.Form.NFD)
        val sb = StringBuilder(normalized.length)
        for (ch in normalized) {
            val code = ch.code
            if (code == 10 || (code in 32..126)) {
                sb.append(ch)
            }
        }
        val cleaned = sb.toString().replace(Regex("[ \t]+"), " ").trim()
        return if (cleaned.isNotEmpty()) cleaned else emptyFallback
    }

    fun screenModeLabel(mode: Int): String = when (mode) {
        0 -> "Auto"
        1 -> "Face"
        2 -> "Lyrics"
        3 -> "Clock"
        4 -> "Weather"
        5 -> "Pair"
        6 -> "Canvas"
        7 -> "Off"
        else -> "Auto"
    }

    fun lyricAnimLabel(mode: Int): String = when (mode % 3) {
        0 -> "Slide"
        1 -> "Type"
        else -> "Wave"
    }

    fun wmoToOwm(wmo: Int): Int = when {
        wmo == 0 -> 800
        wmo <= 2 -> 801
        wmo == 3 -> 803
        wmo == 45 || wmo == 48 -> 741
        wmo in 51..67 -> 500
        wmo in 71..77 -> 600
        wmo in 80..82 -> 521
        wmo >= 95 -> 211
        else -> 803
    }

    // Blocks OTPs, verification codes, banking & UPI transaction alerts from glowing on OLED
    private val OTP_REGEX = Regex(
        "\\b(otp|one[\\s-]?time|verification\\s+code|security\\s+code|login\\s+code|passcode|mpin|upi\\s+pin|cvv|secret\\s+code|do\\s+not\\s+share|2fa|auth\\s+code)\\b",
        RegexOption.IGNORE_CASE
    )
    private val BANK_PKG_HINTS = listOf(
        "bank", "paytm", "phonepe", "gpay", "paisa", "cred", "hdfc", "icici",
        "sbi", "axis", "kotak", "bhim", "authenticator", "authy"
    )

    fun isSensitiveOtpOrBank(pkg: String, title: String, msg: String): Boolean {
        val lowPkg = pkg.lowercase(Locale.US)
        if (BANK_PKG_HINTS.any { lowPkg.contains(it) }) return true
        val combined = "$title $msg"
        if (OTP_REGEX.containsMatchIn(combined)) return true
        if (Regex("\\b\\d{4,8}\\b").containsMatchIn(combined) &&
            Regex("\\b(code|pin|verify|login|valid|expire|transaction|debited|credited|rs\\.?|inr)\\b", RegexOption.IGNORE_CASE)
                .containsMatchIn(combined)
        ) {
            return true
        }
        return false
    }
}

enum class ConnectionState {
    DISCONNECTED, SCANNING, CONNECTING, PAIRING, CONNECTED
}

data class ScannedKeychain(
    val name: String,
    val address: String,
    val rssi: Int
)

data class KeychainState(
    val faces: List<String> = KeychainProtocol.DEFAULT_FACES,
    val faceL: Int = 0,
    val faceR: Int = 0,
    val drawMode: Boolean = false,
    val shuffleOn: Boolean = true,
    val shuffleMask: Int = 0x3FFF,
    val invFace: Boolean = false,
    val invDraw: Boolean = false,
    val brightness: Int = 200,
    val stayOnMusic: Boolean = true,
    val lyricOffsetDeciSec: Int = 0,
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
    val city: String = "BLR",
    val ecoMode: Boolean = false,
    val idleOffMin: Int = 0,
    val swRun: Boolean = false,
    val swMs: Long = 0L,
    val tmRun: Boolean = false,
    val tmLeftMs: Long = 300_000L,
    val tmDurMs: Long = 300_000L,
    val tmAlarm: Boolean = false,
    val musicPlaying: Boolean = false,
    val musicPaused: Boolean = false,
    val hasLyrics: Boolean = false,
    val hasSynced: Boolean = false,
    val tempC: Float = 0f,
    val humidity: Int = -1,
    val weatherCode: Int = 800,
    val trackTitle: String = "Nothing Playing",
    val trackArtist: String = "Play music on any app for live lyrics",
    val liveLyric: String = "Waiting for music..."
)

// =============================================================================
//  Hindi -> English Lyric Translator + Offline Devanagari -> Hinglish Engine
// =============================================================================
object LyricsTranslator {
    // Strictly unambiguous Hindi/Urdu Hinglish tokens (zero common English words like "the"/"main"/"sun")
    private val HINGLISH_WORDS = setOf(
        "tum", "tumhe", "tumhara", "tumhari", "tera", "teri", "tere", "tujhe", "tujhse", "tujhko",
        "mera", "meri", "mere", "mujhe", "mujhse", "mujhko", "apna", "apni", "apne",
        "dil", "pyaar", "pyar", "ishq", "mohabbat", "jaan", "zindagi", "duniya", "khuda", "rabba",
        "nahi", "nahin", "kyun", "kya", "kaise", "kahan", "kabhi", "hamesha", "sirf", "bahut",
        "hain", "hai", "tha", "thi", "hoga", "hogi", "raha", "rahi", "rahe", "gaya", "gayi",
        "aaja", "chala", "dekha", "dekh", "sunle", "bol", "karna", "hona", "milna", "jeena", "marna",
        "saath", "paas", "door", "raat", "subah", "shaam", "chand", "taare", "aankhein", "aankhon",
        "khwaab", "yaad", "yaadein", "dard", "aansu", "muskaan", "khushi", "gham", "safar", "manzil",
        "sajna", "maahi", "sanam", "mehboob", "yaar", "dost", "waqt", "lamha", "lamhe", "chahat"
    )

    private val DEVANAGARI_VOWELS = mapOf(
        '\u0905' to "a", '\u0906' to "aa", '\u0907' to "i", '\u0908' to "ee",
        '\u0909' to "u", '\u090A' to "oo", '\u090B' to "ri", '\u090F' to "e",
        '\u0910' to "ai", '\u0913' to "o", '\u0914' to "au", '\u090D' to "e", '\u0911' to "o"
    )

    private val DEVANAGARI_CONSONANTS = mapOf(
        '\u0915' to "k", '\u0916' to "kh", '\u0917' to "g", '\u0918' to "gh", '\u0919' to "ng",
        '\u091A' to "ch", '\u091B' to "chh", '\u091C' to "j", '\u091D' to "jh", '\u091E' to "ny",
        '\u091F' to "t", '\u0920' to "th", '\u0921' to "d", '\u0922' to "dh", '\u0923' to "n",
        '\u0924' to "t", '\u0925' to "th", '\u0926' to "d", '\u0927' to "dh", '\u0928' to "n",
        '\u0929' to "n", '\u092A' to "p", '\u092B' to "ph", '\u092C' to "b", '\u092D' to "bh",
        '\u092E' to "m", '\u092F' to "y", '\u0930' to "r", '\u0931' to "r", '\u0932' to "l",
        '\u0933' to "l", '\u0935' to "v", '\u0936' to "sh", '\u0937' to "sh", '\u0938' to "s",
        '\u0939' to "h", '\u0958' to "q", '\u0959' to "kh", '\u095A' to "gh", '\u095B' to "z",
        '\u095C' to "r", '\u095D' to "rh", '\u095E' to "f", '\u095F' to "y"
    )

    private val DEVANAGARI_MATRAS = mapOf(
        '\u093E' to "a", '\u093F' to "i", '\u0940' to "ee", '\u0941' to "u", '\u0942' to "oo",
        '\u0943' to "ri", '\u0945' to "e", '\u0947' to "e", '\u0948' to "ai",
        '\u0949' to "o", '\u094B' to "o", '\u094C' to "au"
    )

    private val LRC_TAG_REGEX = Regex("^((?:\\[\\d{1,3}:\\d{2}(?:[.:]\\d{1,3})?\\])+)(.*)$")

    fun containsDevanagari(text: String): Boolean = text.any { it in '\u0900'..'\u097F' }

    fun looksLikeHinglish(text: String): Boolean {
        val words = Regex("[a-zA-Z]+").findAll(text.lowercase(Locale.US)).map { it.value }.toList()
        if (words.size < 4) return false
        val distinctHits = words.filter { it in HINGLISH_WORDS }.toSet().size
        return distinctHits >= 2
    }

    fun transliterateDevanagari(input: String): String {
        val sb = StringBuilder(input.length)
        var i = 0
        while (i < input.length) {
            val c = input[i]
            when {
                c in DEVANAGARI_VOWELS -> sb.append(DEVANAGARI_VOWELS[c])
                c in DEVANAGARI_CONSONANTS -> {
                    var base = DEVANAGARI_CONSONANTS[c]!!
                    // Handle Nukta (e.g. क + ़ -> q, फ + ़ -> f, ज + ़ -> z)
                    if (i + 1 < input.length && input[i + 1] == '\u093C') {
                        base = when (c) {
                            '\u0915' -> "q"
                            '\u0916' -> "kh"
                            '\u0917' -> "gh"
                            '\u091C' -> "z"
                            '\u0921' -> "r"
                            '\u0922' -> "rh"
                            '\u092B' -> "f"
                            else -> base
                        }
                        i++
                    }
                    sb.append(base)
                    val next = if (i + 1 < input.length) input[i + 1] else '\u0000'
                    when {
                        next == '\u094D' -> i++ // Halant suppresses inherent 'a'
                        next in DEVANAGARI_MATRAS -> {
                            sb.append(DEVANAGARI_MATRAS[next])
                            i++
                        }
                        next in '\u0900'..'\u097F' && next != '\u0964' && next != '\u0965' -> {
                            sb.append('a')
                        }
                    }
                }
                c == '\u0901' || c == '\u0902' -> sb.append('n')
                c == '\u0903' -> sb.append('h')
                c == '\u0964' || c == '\u0965' -> sb.append('.')
                c in '\u0966'..'\u096F' -> sb.append(('0'.code + (c.code - 0x0966)).toChar())
                else -> sb.append(c)
            }
            i++
        }
        return sb.toString()
    }

    private fun cacheFile(ctx: Context, key: String): File {
        val dir = File(ctx.filesDir, "lyrics_cache").apply { mkdirs() }
        val hash = MessageDigest.getInstance("SHA-1").digest(key.toByteArray())
            .joinToString("") { "%02x".format(it) }
        return File(dir, "$hash.lrc")
    }

    fun processLyrics(ctx: Context, trackKey: String, rawLrc: String, mode: Int): String {
        if (rawLrc.isBlank()) return rawLrc
        val hasDev = containsDevanagari(rawLrc)
        val isHinglish = !hasDev && looksLikeHinglish(rawLrc)

        if (mode == KeychainProtocol.LYRIC_MODE_ORIGINAL) {
            return if (hasDev) transliterateDevanagari(rawLrc) else rawLrc
        }

        if (mode == KeychainProtocol.LYRIC_MODE_HINGLISH) {
            return if (hasDev) transliterateDevanagari(rawLrc) else rawLrc
        }

        // Mode 0: Translate Hindi (Devanagari or Hinglish) -> English
        if (!hasDev && !isHinglish) return rawLrc

        val cache = cacheFile(ctx, "en|$trackKey")
        if (cache.isFile && cache.length() > 4) {
            return cache.readText(Charsets.UTF_8)
        }

        val translated = translatePreservingTimestamps(rawLrc, if (hasDev) "hi" else "hi")
        if (translated != null && translated.isNotBlank()) {
            try { cache.writeText(translated, Charsets.UTF_8) } catch (_: Exception) {}
            return translated
        }

        // Offline / rate-limit fallback -> clean offline Hinglish so OLED never goes blank
        return if (hasDev) transliterateDevanagari(rawLrc) else rawLrc
    }

    private fun translatePreservingTimestamps(lrc: String, srcLang: String): String? {
        val lines = lrc.lines()
        val parsed = ArrayList<Pair<String, String>>(lines.size)
        val uniqueTexts = LinkedHashSet<String>()

        for (line in lines) {
            val m = LRC_TAG_REGEX.matchEntire(line.trim())
            if (m != null) {
                val tag = m.groupValues[1]
                val body = m.groupValues[2].trim()
                parsed.add(tag to body)
                if (body.isNotEmpty() && !body.startsWith("[")) uniqueTexts.add(body)
            } else {
                val trimmed = line.trim()
                parsed.add("" to trimmed)
                if (trimmed.isNotEmpty() && !trimmed.startsWith("[")) uniqueTexts.add(trimmed)
            }
        }

        if (uniqueTexts.isEmpty()) return lrc

        val translationMap = HashMap<String, String>()
        val uniqueList = uniqueTexts.toList()
        var idx = 0
        while (idx < uniqueList.size) {
            val batch = ArrayList<String>()
            var charBudget = 0
            while (idx < uniqueList.size && batch.size < 18 && charBudget + uniqueList[idx].length < 900) {
                batch.add(uniqueList[idx])
                charBudget += uniqueList[idx].length + 2
                idx++
            }
            val joined = batch.joinToString("\n")
            val result = callGoogleTranslate(joined, srcLang) ?: return null
            val outLines = result.lines()
            if (outLines.size == batch.size) {
                for (k in batch.indices) {
                    translationMap[batch[k]] = outLines[k].trim()
                }
            } else {
                // Mismatch fallback: map best-effort or leave transliterated
                for (k in batch.indices) {
                    translationMap[batch[k]] = outLines.getOrNull(k)?.trim() ?: batch[k]
                }
            }
        }

        return parsed.joinToString("\n") { (tag, body) ->
            val mapped = if (body.isEmpty()) "" else (translationMap[body] ?: body)
            if (tag.isNotEmpty()) "$tag$mapped" else mapped
        }
    }

    private fun callGoogleTranslate(text: String, sl: String): String? {
        return try {
            val q = URLEncoder.encode(text, "UTF-8")
            val url = URL("https://translate.googleapis.com/translate_a/single?client=gtx&sl=$sl&tl=en&dt=t&q=$q")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 4500
                readTimeout = 4500
                setRequestProperty("User-Agent", "Mozilla/5.0")
            }
            if (conn.responseCode != 200) return null
            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val outer = JSONArray(body)
            val segments = outer.getJSONArray(0)
            val out = StringBuilder()
            for (i in 0 until segments.length()) {
                val seg = segments.optJSONArray(i)
                val piece = seg?.optString(0, "") ?: ""
                out.append(piece)
            }
            out.toString().trim()
        } catch (_: Exception) {
            null
        }
    }
}
