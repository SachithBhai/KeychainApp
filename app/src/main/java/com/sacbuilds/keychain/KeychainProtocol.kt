package com.sacbuilds.keychain

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.Normalizer
import java.util.UUID

enum class LyricLangMode(val key: String, val label: String) {
    TRANSLATE_EN("en", "Translate EN"),
    HINGLISH("hinglish", "Hinglish"),
    ORIGINAL("orig", "Original");

    companion object {
        fun fromKey(k: String?): LyricLangMode =
            values().firstOrNull { it.key == k } ?: TRANSLATE_EN
    }
}

object KeychainProtocol {
    val SVC_UUID: UUID    = UUID.fromString("6e400001-b5a3-f393-e0a9-e50e24dcca9e")
    val CMD_UUID: UUID    = UUID.fromString("6e400002-b5a3-f393-e0a9-e50e24dcca9e")
    val STATE_UUID: UUID  = UUID.fromString("6e400003-b5a3-f393-e0a9-e50e24dcca9e")
    val LYRICS_UUID: UUID = UUID.fromString("6e400004-b5a3-f393-e0a9-e50e24dcca9e")
    val NOTIFY_UUID: UUID = UUID.fromString("6e400005-b5a3-f393-e0a9-e50e24dcca9e")
    val CANVAS_UUID: UUID = UUID.fromString("6e400006-b5a3-f393-e0a9-e50e24dcca9e")
    val CCCD_UUID: UUID   = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

    val SCREEN_MODES: List<Pair<Int, String>> = listOf(
        0 to "Auto cycle",
        1 to "Face only",
        2 to "Music & lyrics",
        3 to "Clock",
        4 to "Weather",
        5 to "Pairing screen",
        6 to "Canvas",
        7 to "Screen off"
    )

    val DEFAULT_FACES: List<String> = listOf(
        "Flame", "Angry", "Smile", "Gengar", "Headlights", "Kiss",
        "Lighteyes", "Sleepy", "Smirkcry", "Sneezing", "Wheel", "Glitch_eye", "Meteor"
    )

    // Privacy guard: block OTPs, banking alerts, UPI PINs and verification codes
    private val OTP_REGEX = Regex(
        """(?i)\b(otp|one[\s-]?time[\s-]?(pass(word|code)?|pin)|verification\s+code|security\s+code|login\s+code|passcode|auth(entication)?\s+code|cvv|mpin|upi\s+pin|tpin|do\s+not\s+share|debited|credited|a/c\s*x+|acct\s*x+|transaction\s+alert)\b"""
    )
    private val CODE_DIGITS_REGEX = Regex("""(?<!\d)\d{4,8}(?!\d)""")
    private val BANK_PKG_HINTS = listOf(
        "bank", "hdfc", "icici", "sbi", "axis", "kotak", "paytm", "phonepe",
        "paisa", "nbu.paisa", "cred", "bharatpe", "upi", "bhim", "authenticator"
    )

    fun isSensitiveOtpOrBank(pkg: String, title: String, msg: String): Boolean {
        val lowPkg = pkg.lowercase()
        if (BANK_PKG_HINTS.any { lowPkg.contains(it) }) return true
        val combined = "$title $msg"
        if (OTP_REGEX.containsMatchIn(combined)) return true
        if (CODE_DIGITS_REGEX.containsMatchIn(combined) &&
            Regex("""(?i)\b(code|pin|verify|login|sign\s*in|password|valid\s+for|expires|bank|card|upi)\b""")
                .containsMatchIn(combined)
        ) {
            return true
        }
        return false
    }

    // Accent folding + Devanagari offline romanization + OLED ASCII cleanup
    fun toOledAscii(raw: String, fallback: String = ""): String {
        if (raw.isBlank()) return fallback
        val pre = if (containsDevanagari(raw)) transliterateDevanagari(raw) else raw
        val folded = Normalizer.normalize(pre, Normalizer.Form.NFKD)
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
        val sb = StringBuilder(folded.length)
        for (ch in folded) {
            when (ch) {
                '\u2018', '\u2019' -> sb.append('\'')
                '\u201C', '\u201D' -> sb.append('"')
                '\u2013', '\u2014', '\u00B7', '\u2022' -> sb.append('-')
                '\u2026' -> sb.append("...")
                '\u266A', '\u266B' -> sb.append('~')
                '\n' -> sb.append('\n')
                '|' -> sb.append('/')
                else -> if (ch.code in 32..126) sb.append(ch)
            }
        }
        val cleaned = sb.toString().replace(Regex("[ \\t]{2,}"), " ").trim()
        return if (cleaned.isNotEmpty()) cleaned else fallback
    }

    fun buildNotifyJson(
        app: String,
        title: String,
        msg: String,
        sec: Int = 12,
        pin: Boolean = false
    ): String {
        val safeApp = toOledAscii(app, "ALERT").take(16)
        val safeTitle = toOledAscii(title, safeApp).take(34)
        val safeMsg = toOledAscii(msg, if (msg.isNotBlank()) "[Non-Latin / Emoji]" else "").take(116)
        return JSONObject().apply {
            put("app", safeApp)
            put("title", safeTitle)
            put("msg", safeMsg)
            put("sec", sec.coerceIn(3, 120))
            put("pin", pin)
        }.toString()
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

    // -------------------------------------------------------------------------
    //  Hindi / Hinglish Detection, Offline Romanization & English Translation
    // -------------------------------------------------------------------------
    fun containsDevanagari(text: String): Boolean =
        text.any { it.code in 0x0900..0x097F }

    // Distinct Hindi-only romanized words (excludes English collisions like "the", "main", "hum", "sun", "pal", "ab", "tu")
    private val HINGLISH_WORDS = setOf(
        "tum", "tumhe", "tumhara", "tumhari", "tera", "teri", "tere", "mera", "meri", "mere",
        "hain", "nahi", "nahin", "kya", "kyun", "kyon", "kaise", "kaisa", "kaisi",
        "dil", "pyaar", "pyar", "ishq", "mohabbat", "yaar", "yaad", "zindagi", "duniya",
        "saath", "sath", "raat", "khwab", "khwaab", "aankhein", "aankhon", "nazar", "sapna", "sapne",
        "baat", "baatein", "waqt", "safar", "manzil", "jaana", "jaan", "jaane", "raha", "rahi", "rahe",
        "hona", "hota", "hoti", "hote", "karna", "karta", "karti", "lagta", "lagti", "milna", "mile",
        "chaha", "chahat", "chahoon", "chahta", "chahti", "dharkan", "dhadkan", "saans", "saansein",
        "khushi", "gham", "aansu", "baadal", "baarish", "chaand", "chand", "taare", "sitare",
        "humsafar", "mehboob", "sanam", "sajna", "dost", "dosti", "apna", "apni", "apne",
        "kuch", "kuchh", "sabhi", "sirf", "bas", "phir", "fir", "abhi", "kabhi", "jab", "tab",
        "yahan", "wahan", "kahan", "jahan", "mujhe", "mujhko", "tujhe", "tujhko", "uske", "unki",
        "bina", "liye", "wala", "wali", "wale", "dekh", "dekha", "dekhu", "suna", "bola", "kaha",
        "chhod", "khoya", "khoyi", "paas", "door", "adhoora", "adhoori", "poora", "roshni", "andhera",
        "geet", "sangeet", "mast", "deewana", "deewani", "pagal", "bewafa", "junoon", "sukoon", "lamhe"
    )

    fun looksLikeHinglish(text: String): Boolean {
        if (containsDevanagari(text)) return true
        val words = text.lowercase()
            .replace(Regex("""\[\d{1,2}:\d{2}(?:[.:]\d{1,3})?\]"""), " ")
            .split(Regex("[^a-z]+"))
            .filter { it.length >= 3 }
        if (words.isEmpty()) return false
        val matchedDistinct = HashSet<String>()
        var totalHits = 0
        for (w in words) {
            if (w in HINGLISH_WORDS) {
                matchedDistinct.add(w)
                totalHits++
            }
        }
        return matchedDistinct.size >= 2 && (totalHits >= 4 || totalHits.toFloat() / words.size >= 0.08f)
    }

    // Offline Devanagari -> Hinglish transliterator (zero network required)
    private val DEV_VOWELS = mapOf(
        '\u0905' to "a", '\u0906' to "aa", '\u0907' to "i", '\u0908' to "ee",
        '\u0909' to "u", '\u090A' to "oo", '\u090B' to "ri", '\u090F' to "e",
        '\u0910' to "ai", '\u0913' to "o", '\u0914' to "au"
    )
    private val DEV_MATRAS = mapOf(
        '\u093E' to "aa", '\u093F' to "i", '\u0940' to "ee", '\u0941' to "u",
        '\u0942' to "oo", '\u0943' to "ri", '\u0947' to "e", '\u0948' to "ai",
        '\u094B' to "o", '\u094C' to "au", '\u0945' to "e", '\u0949' to "o"
    )
    private val DEV_CONSONANTS = mapOf(
        '\u0915' to "k", '\u0916' to "kh", '\u0917' to "g", '\u0918' to "gh", '\u0919' to "ng",
        '\u091A' to "ch", '\u091B' to "chh", '\u091C' to "j", '\u091D' to "jh", '\u091E' to "ny",
        '\u091F' to "t", '\u0920' to "th", '\u0921' to "d", '\u0922' to "dh", '\u0923' to "n",
        '\u0924' to "t", '\u0925' to "th", '\u0926' to "d", '\u0927' to "dh", '\u0928' to "n",
        '\u092A' to "p", '\u092B' to "ph", '\u092C' to "b", '\u092D' to "bh", '\u092E' to "m",
        '\u092F' to "y", '\u0930' to "r", '\u0932' to "l", '\u0935' to "v", '\u0936' to "sh",
        '\u0937' to "sh", '\u0938' to "s", '\u0939' to "h",
        '\u0958' to "q", '\u0959' to "kh", '\u095A' to "gh", '\u095B' to "z",
        '\u095C' to "r", '\u095D' to "rh", '\u095E' to "f", '\u095F' to "y"
    )

    fun transliterateDevanagari(input: String): String {
        val sb = StringBuilder(input.length * 2)
        val n = input.length
        var i = 0
        while (i < n) {
            val c = input[i]
            when {
                c in DEV_VOWELS -> { sb.append(DEV_VOWELS[c]); i++ }
                c in DEV_CONSONANTS -> {
                    var base = DEV_CONSONANTS[c]!!
                    i++
                    if (i < n && input[i] == '\u093C') { // Nukta
                        base = when (base) {
                            "k" -> "q"; "kh" -> "kh"; "g" -> "gh"; "j" -> "z"
                            "d" -> "r"; "dh" -> "rh"; "ph" -> "f"; else -> base
                        }
                        i++
                    }
                    sb.append(base)
                    when {
                        i < n && input[i] == '\u094D' -> i++ // Halant suppresses schwa
                        i < n && input[i] in DEV_MATRAS -> { sb.append(DEV_MATRAS[input[i]]); i++ }
                        else -> {
                            val nextCh = if (i < n) input[i] else ' '
                            val atWordEnd = !nextCh.isLetter() && nextCh !in '\u0900'..'\u097F'
                            if (!atWordEnd) sb.append('a')
                        }
                    }
                }
                c == '\u0901' || c == '\u0902' -> { sb.append('n'); i++ }
                c == '\u0903' -> { sb.append('h'); i++ }
                c == '\u0964' || c == '\u0965' -> { sb.append('.'); i++ }
                c in '\u0966'..'\u096F' -> { sb.append(('0'.code + (c.code - 0x0966)).toChar()); i++ }
                else -> { sb.append(c); i++ }
            }
        }
        return sb.toString()
    }

    private val LRC_PREFIX_REGEX = Regex("""^((?:\[\d{1,2}:\d{2}(?:[.:]\d{1,3})?\]\s*)+)(.*)$""")

    /**
     * Transforms raw LRC/plain lyrics according to the selected mode while preserving
     * every [mm:ss.xx] timestamp intact. Falls back to offline Hinglish if translation fails.
     */
    fun processLyricsForOled(rawLyrics: String, mode: LyricLangMode): String {
        val hasDev = containsDevanagari(rawLyrics)
        val isHindi = hasDev || looksLikeHinglish(rawLyrics)

        if (mode == LyricLangMode.ORIGINAL) {
            return cleanMultilineForOled(rawLyrics)
        }
        if (mode == LyricLangMode.HINGLISH || !isHindi) {
            val roman = if (hasDev) transliterateDevanagari(rawLyrics) else rawLyrics
            return cleanMultilineForOled(roman)
        }

        // TRANSLATE_EN for Hindi / Hinglish tracks: deduplicate lines & preserve timestamps
        val lines = rawLyrics.split('\n')
        val parsed = ArrayList<Pair<String, String>>(lines.size)
        val uniqueTexts = LinkedHashSet<String>()

        for (line in lines) {
            val trimmed = line.trimEnd('\r')
            val m = LRC_PREFIX_REGEX.matchEntire(trimmed)
            if (m != null) {
                val prefix = m.groupValues[1]
                val body = m.groupValues[2].trim()
                parsed.add(prefix to body)
                if (body.isNotEmpty() && !body.startsWith("~")) uniqueTexts.add(body)
            } else {
                val body = trimmed.trim()
                parsed.add("" to body)
                if (body.isNotEmpty() && !body.startsWith("~")) uniqueTexts.add(body)
            }
        }

        val uniqueList = uniqueTexts.toList()
        val translatedMap = translateHindiLinesToEnglish(uniqueList)

        val out = StringBuilder(rawLyrics.length)
        for ((prefix, body) in parsed) {
            if (out.isNotEmpty()) out.append('\n')
            if (body.isEmpty()) {
                out.append(prefix)
            } else {
                val tr = translatedMap[body] ?: (if (containsDevanagari(body)) transliterateDevanagari(body) else body)
                out.append(prefix).append(toOledAscii(tr))
            }
        }
        return out.toString()
    }

    private fun cleanMultilineForOled(text: String): String {
        return text.split('\n').joinToString("\n") { line ->
            val trimmed = line.trimEnd('\r')
            val m = LRC_PREFIX_REGEX.matchEntire(trimmed)
            if (m != null) {
                m.groupValues[1] + toOledAscii(m.groupValues[2])
            } else {
                toOledAscii(trimmed)
            }
        }
    }

    private fun translateHindiLinesToEnglish(lines: List<String>): Map<String, String> {
        if (lines.isEmpty()) return emptyMap()
        val result = HashMap<String, String>(lines.size)
        val batch = ArrayList<String>()
        var batchChars = 0

        fun flushBatch() {
            if (batch.isEmpty()) return
            try {
                val joined = batch.joinToString("\n")
                val q = URLEncoder.encode(joined, "UTF-8")
                val url = URL("https://translate.googleapis.com/translate_a/single?client=gtx&sl=hi&tl=en&dt=t&q=$q")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    connectTimeout = 4500
                    readTimeout = 4500
                    setRequestProperty("User-Agent", "Mozilla/5.0")
                }
                if (conn.responseCode == 200) {
                    val body = conn.inputStream.bufferedReader().use { it.readText() }
                    val root = JSONArray(body)
                    val segs = root.optJSONArray(0)
                    val full = StringBuilder()
                    if (segs != null) {
                        for (i in 0 until segs.length()) {
                            val seg = segs.optJSONArray(i)
                            val piece = seg?.optString(0, "") ?: ""
                            full.append(piece)
                        }
                    }
                    val translated = full.toString().split('\n')
                    if (translated.size == batch.size) {
                        for (i in batch.indices) {
                            val tr = translated[i].trim()
                            if (tr.isNotEmpty()) result[batch[i]] = tr
                        }
                    }
                }
                conn.disconnect()
            } catch (_: Exception) {
                // Silent fallback -> caller falls back to offline Hinglish
            }
            batch.clear()
            batchChars = 0
        }

        for (line in lines) {
            if (batch.size >= 18 || batchChars + line.length > 900) {
                flushBatch()
            }
            batch.add(line)
            batchChars += line.length + 1
        }
        flushBatch()
        return result
    }
}
