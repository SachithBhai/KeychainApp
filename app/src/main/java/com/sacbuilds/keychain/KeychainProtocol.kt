package com.sacbuilds.keychain

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.Ringtone
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.text.Normalizer
import java.util.Calendar
import java.util.Locale
import java.util.UUID

object KeychainProtocol {
    val SERVICE_UUID: UUID = UUID.fromString("6e400001-b5a3-f393-e0a9-e50e24dcca9e")
    val CMD_UUID: UUID = UUID.fromString("6e400002-b5a3-f393-e0a9-e50e24dcca9e")
    val STATE_UUID: UUID = UUID.fromString("6e400003-b5a3-f393-e0a9-e50e24dcca9e")
    val LYRICS_UUID: UUID = UUID.fromString("6e400004-b5a3-f393-e0a9-e50e24dcca9e")
    val NOTIFY_UUID: UUID = UUID.fromString("6e400005-b5a3-f393-e0a9-e50e24dcca9e")
    val CANVAS_UUID: UUID = UUID.fromString("6e400006-b5a3-f393-e0a9-e50e24dcca9e")
    val CCCD_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

    val DEFAULT_FACES = listOf(
        "Flame", "Angry", "Smile", "Gengar", "Headlights", "Kiss",
        "Lighteyes", "Sleepy", "Smirkcry", "Sneezing", "Wheel",
        "Glitch_eye", "Love", "Meteor"
    )

    val MODE_LABELS = listOf(
        "Auto cycle", "Face only", "Music & lyrics", "Clock",
        "Weather", "Pairing card", "Canvas", "Screen off"
    )

    val LYRIC_ANIM_LABELS = listOf("Slide", "Type", "Wave")
    val LYRIC_MODE_LABELS = listOf("Translate EN", "Hinglish", "Original")
}

enum class ConnectionState { DISCONNECTED, SCANNING, CONNECTING, PAIRING, CONNECTED }

data class ScanEntry(
    val name: String,
    val address: String,
    val rssi: Int,
    val device: android.bluetooth.BluetoothDevice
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
    val lyricOffsetDeci: Int = 0,
    val modeL: Int = 1,
    val modeR: Int = 0,
    val mirrorR: Boolean = true,
    val burnShift: Boolean = true,
    val nightDim: Boolean = true,
    val nightDimActive: Boolean = false,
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
    val tmLeftMs: Long = 300_000L,
    val tmDurMs: Long = 300_000L,
    val tmAlarm: Boolean = false,
    val musicPlaying: Boolean = false,
    val musicPaused: Boolean = false,
    val hasLyrics: Boolean = false,
    val hasSyncedLyrics: Boolean = false,
    val tempC: Float? = null,
    val humidity: Int = -1,
    val wcode: Int = 800,
    val trackTitle: String = "Nothing Playing",
    val trackArtist: String = "Play music on any app for live lyrics",
    val liveLyric: String = "Waiting for music..."
)

data class KeychainAlarm(
    val id: String = UUID.randomUUID().toString(),
    val hour: Int = 7,
    val minute: Int = 30,
    val label: String = "Alarm",
    val enabled: Boolean = true,
    val repeatDaily: Boolean = false
)

// =============================================================================
//  Phone Alarm & Timer Beep Engine (Audio + Vibration on Phone, Synced w/ OLED)
// =============================================================================
object PhoneAlarmPlayer {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _isRinging = MutableStateFlow(false)
    val isRinging: StateFlow<Boolean> = _isRinging.asStateFlow()

    private val _activeReason = MutableStateFlow<String?>(null)
    val activeReason: StateFlow<String?> = _activeReason.asStateFlow()

    private var activeRingtone: Ringtone? = null
    private var beepFallbackJob: Job? = null
    private var autoStopJob: Job? = null
    private var activeVibrator: Vibrator? = null
    @Volatile private var lastFiredAlarmStamp = ""

    @Synchronized
    fun startRinging(ctx: Context, reason: String) {
        val appCtx = ctx.applicationContext
        stopInternal()
        _isRinging.value = true
        _activeReason.value = reason

        // 1. Play system alarm sound on USAGE_ALARM channel (falls back to tone beeps)
        var ringStarted = false
        try {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            if (uri != null) {
                val rt = RingtoneManager.getRingtone(appCtx, uri)
                if (rt != null) {
                    rt.audioAttributes = AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                    if (Build.VERSION.SDK_INT >= 28) rt.isLooping = true
                    rt.play()
                    activeRingtone = rt
                    ringStarted = true
                }
            }
        } catch (_: Exception) {}

        if (!ringStarted) {
            beepFallbackJob = scope.launch {
                val tg = try { ToneGenerator(AudioManager.STREAM_ALARM, 95) } catch (_: Exception) { null }
                try {
                    while (isActive && _isRinging.value) {
                        tg?.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 420)
                        delay(780L)
                    }
                } finally {
                    try { tg?.release() } catch (_: Exception) {}
                }
            }
        }

        // 2. Repeating alarm vibration pulse
        try {
            val vib = if (Build.VERSION.SDK_INT >= 31) {
                (appCtx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                appCtx.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            activeVibrator = vib
            val pattern = longArrayOf(0L, 450L, 350L, 450L, 800L)
            vib?.vibrate(VibrationEffect.createWaveform(pattern, 0))
        } catch (_: Exception) {}

        // 3. Auto-silence after 45 seconds so it never rings indefinitely
        autoStopJob = scope.launch {
            delay(45_000L)
            stopRinging()
        }
    }

    @Synchronized
    fun stopRinging() {
        stopInternal()
        _isRinging.value = false
        _activeReason.value = null
    }

    private fun stopInternal() {
        autoStopJob?.cancel(); autoStopJob = null
        beepFallbackJob?.cancel(); beepFallbackJob = null
        try { activeRingtone?.stop() } catch (_: Exception) {}
        activeRingtone = null
        try { activeVibrator?.cancel() } catch (_: Exception) {}
        activeVibrator = null
    }

    fun checkScheduledAlarms(ctx: Context) {
        val alarms = KeychainPrefs.getAlarms(ctx)
        if (alarms.none { it.enabled }) return
        val cal = Calendar.getInstance()
        val curH = cal.get(Calendar.HOUR_OF_DAY)
        val curM = cal.get(Calendar.MINUTE)
        val dayKey = "${cal.get(Calendar.YEAR)}-${cal.get(Calendar.DAY_OF_YEAR)}-$curH-$curM"

        var changed = false
        val updated = alarms.map { alarm ->
            val stamp = "${alarm.id}|$dayKey"
            if (alarm.enabled && alarm.hour == curH && alarm.minute == curM && stamp != lastFiredAlarmStamp) {
                lastFiredAlarmStamp = stamp
                val timeStr = String.format(Locale.US, "%02d:%02d", alarm.hour, alarm.minute)
                val titleStr = alarm.label.ifBlank { "Alarm $timeStr" }
                startRinging(ctx, "$titleStr ($timeStr)")
                KeychainBleManager.pushNotification(
                    app = "ALARM",
                    title = timeStr,
                    msg = alarm.label.ifBlank { "Alarm ringing! Tap Stop on phone." },
                    sec = 60,
                    pin = true
                )
                if (!alarm.repeatDaily) {
                    changed = true
                    alarm.copy(enabled = false)
                } else {
                    alarm
                }
            } else {
                alarm
            }
        }
        if (changed) {
            KeychainPrefs.saveAlarms(ctx, updated)
        }
    }
}

// =============================================================================
//  OTP & Banking Privacy Filter
// =============================================================================
object NotificationPrivacyFilter {
    private val SENSITIVE_KEYWORDS = listOf(
        "otp", "one time password", "one-time password", "verification code",
        "security code", "passcode", "login code", "auth code", "2fa", "cvv",
        "mpin", "upi pin", "do not share", "debited", "credited", "a/c", "acct"
    )
    private val CODE_DIGITS = Regex("\\b\\d{4,8}\\b")
    private val BANK_PACKAGES = listOf(
        "hdfc", "icici", "sbi", "axis", "kotak", "paytm", "phonepe",
        "paisa", "cred", "bharatpe", "authenticator", "authy"
    )

    fun isSensitive(pkg: String, title: String, body: String): Boolean {
        val lowPkg = pkg.lowercase(Locale.US)
        if (BANK_PACKAGES.any { lowPkg.contains(it) }) return true
        val combined = "$title $body".lowercase(Locale.US)
        if (SENSITIVE_KEYWORDS.any { combined.contains(it) }) return true
        if ((combined.contains("code") || combined.contains("pin") || combined.contains("verify")) &&
            CODE_DIGITS.containsMatchIn(combined)
        ) return true
        return false
    }
}

// =============================================================================
//  ASCII Sanitizer & Accent Normalizer for Adafruit_GFX 5x7 Font
// =============================================================================
fun toOledAscii(src: String, keepNewlines: Boolean = false, fallbackIfEmpty: String = ""): String {
    if (src.isBlank()) return fallbackIfEmpty
    val normalized = Normalizer.normalize(src, Normalizer.Form.NFKD)
        .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
    val sb = StringBuilder(normalized.length)
    for (ch in normalized) {
        when {
            ch == '\n' && keepNewlines -> sb.append('\n')
            ch == '\r' -> Unit
            ch.code in 32..126 -> sb.append(ch)
            ch == '\u2018' || ch == '\u2019' -> sb.append('\'')
            ch == '\u201C' || ch == '\u201D' -> sb.append('"')
            ch == '\u2013' || ch == '\u2014' || ch == '\u00B7' || ch == '\u2022' -> sb.append('-')
            ch == '\u2026' -> sb.append("...")
            ch == '\u266A' || ch == '\u266B' -> sb.append('~')
        }
    }
    val out = sb.toString().trim()
    return if (out.isEmpty()) fallbackIfEmpty else out
}

// =============================================================================
//  Hindi -> English Lyric Translator + Offline Devanagari -> Hinglish Engine
// =============================================================================
object LyricTranslator {
    // Strictly unambiguous Hindi/Urdu words (zero common English collisions like "the"/"main"/"sun")
    private val HINGLISH_WORDS = setOf(
        "tum", "tera", "teri", "tere", "mera", "meri", "mere", "dil", "pyaar", "pyar",
        "ishq", "mohabbat", "zindagi", "duniya", "khuda", "yaar", "yaad", "raat",
        "subah", "sapna", "sapne", "aankhein", "aankhon", "khwab", "jaan", "sanam",
        "mehboob", "dhadkan", "saath", "humsafar", "lamha", "lamhe", "waqt",
        "kyun", "kya", "nahi", "nahin", "hoon", "hain", "hai", "tha", "thi",
        "tujhe", "mujhe", "humko", "tumko", "tere", "meri", "mere", "humne",
        "tumne", "kuch", "kabhi", "abhi", "bhi", "phir", "chalo", "chale",
        "jaana", "aana", "milna", "rasta", "raaste", "manzil", "baarish", "hawa",
        "chaand", "taare", "aasmaan", "zameen", "khushi", "gham", "dard", "aansu",
        "muskaan", "deewana", "deewani", "pagal", "bewafa", "junoon", "sukoon",
        "rehna", "kehna", "sunna", "dekhna", "chahoon", "chahta", "chahti",
        "lagta", "lagti", "hota", "hoti", "karna", "karke", "mera", "apna", "apni",
        "sabse", "jitna", "utna", "kaise", "jaise", "waise", "yahaan", "wahaan",
        "kahaan", "jahaan", "har", "ek", "do", "teen", "baar", "saal", "din"
    )

    private val DEV_CONSONANTS = mapOf(
        'क' to "k", 'ख' to "kh", 'ग' to "g", 'घ' to "gh", 'ङ' to "ng",
        'च' to "ch", 'छ' to "chh", 'ज' to "j", 'झ' to "jh", 'ञ' to "ny",
        'ट' to "t", 'ठ' to "th", 'ड' to "d", 'ढ' to "dh", 'ण' to "n",
        'त' to "t", 'थ' to "th", 'द' to "d", 'ध' to "dh", 'न' to "n",
        'प' to "p", 'फ' to "ph", 'ब' to "b", 'भ' to "bh", 'म' to "m",
        'य' to "y", 'र' to "r", 'ल' to "l", 'व' to "v", 'श' to "sh",
        'ष' to "sh", 'स' to "s", 'ह' to "h", 'ळ' to "l",
        'क़' to "q", 'ख़' to "kh", 'ग़' to "gh", 'ज़' to "z", 'ड़' to "r", 'ढ़' to "rh", 'फ़' to "f"
    )

    private val DEV_VOWELS = mapOf(
        'अ' to "a", 'आ' to "aa", 'इ' to "i", 'ई' to "ee", 'उ' to "u", 'ऊ' to "oo",
        'ऋ' to "ri", 'ए' to "e", 'ऐ' to "ai", 'ओ' to "o", 'औ' to "au", 'ऑ' to "o"
    )

    private val DEV_MATRAS = mapOf(
        'ा' to "aa", 'ि' to "i", 'ी' to "ee", 'ु' to "u", 'ू' to "oo",
        'ृ' to "ri", 'े' to "e", 'ै' to "ai", 'ो' to "o", 'ौ' to "au", 'ॉ' to "o"
    )

    private val LRC_TAG = Regex("^((?:\\[\\d{1,2}:\\d{2}(?:[.:]\\d{1,3})?\\])+)\\s*(.*)$")

    fun hasDevanagari(text: String): Boolean = text.any { it.code in 0x0900..0x097F }

    fun looksHindiOrHinglish(text: String): Boolean {
        if (hasDevanagari(text)) return true
        val words = Regex("[a-zA-Z]{2,}")
            .findAll(text.lowercase(Locale.US))
            .map { it.value }
            .toSet()
        var distinctHits = 0
        for (w in words) {
            if (w in HINGLISH_WORDS) {
                distinctHits++
                if (distinctHits >= 2) return true
            }
        }
        return false
    }

    fun transliterateDevanagari(input: String): String {
        val sb = StringBuilder(input.length * 2)
        val n = input.length
        var i = 0
        while (i < n) {
            val ch = input[i]
            when {
                ch in DEV_VOWELS -> { sb.append(DEV_VOWELS[ch]); i++ }
                ch in DEV_CONSONANTS -> {
                    sb.append(DEV_CONSONANTS[ch])
                    val next = if (i + 1 < n) input[i + 1] else '\u0000'
                    when {
                        next == '्' -> i += 2
                        next in DEV_MATRAS -> { sb.append(DEV_MATRAS[next]); i += 2 }
                        next == '़' -> i += 2
                        else -> {
                            val endOfWord = (next == '\u0000' || next.isWhitespace() || next in ",.!?;:|[]()")
                            if (!endOfWord) sb.append('a')
                            i++
                        }
                    }
                }
                ch in DEV_MATRAS -> { sb.append(DEV_MATRAS[ch]); i++ }
                ch == 'ं' || ch == 'ँ' -> { sb.append('n'); i++ }
                ch == 'ः' -> { sb.append('h'); i++ }
                ch == '।' -> { sb.append('.'); i++ }
                ch.code in 0x0966..0x096F -> { sb.append(('0'.code + (ch.code - 0x0966)).toChar()); i++ }
                else -> { sb.append(ch); i++ }
            }
        }
        return sb.toString()
    }

    fun processLyricsForOled(ctx: Context, rawLrc: String, mode: Int): String {
        // mode: 0 = Translate EN, 1 = Offline Hinglish, 2 = Original ASCII
        if (rawLrc.isBlank()) return ""
        if (mode == 2) return toOledAscii(rawLrc, keepNewlines = true)

        val isDev = hasDevanagari(rawLrc)
        val isHindi = isDev || looksHindiOrHinglish(rawLrc)
        if (!isHindi) return toOledAscii(rawLrc, keepNewlines = true)

        if (mode == 1) {
            val out = if (isDev) transliterateDevanagari(rawLrc) else rawLrc
            return toOledAscii(out, keepNewlines = true)
        }

        // Mode 0: Translate Hindi/Hinglish -> English with persistent on-device cache
        val cacheFile = cacheFileFor(ctx, "en_v2_$rawLrc")
        if (cacheFile.isFile) {
            val cached = runCatching { cacheFile.readText(Charsets.UTF_8) }.getOrNull()
            if (!cached.isNullOrBlank()) return cached
        }

        val translated = translateLrcToEnglish(rawLrc)
        if (!translated.isNullOrBlank()) {
            val clean = toOledAscii(translated, keepNewlines = true)
            if (clean.isNotBlank()) {
                runCatching { cacheFile.writeText(clean, Charsets.UTF_8) }
                return clean
            }
        }

        // Offline / rate-limit fallback -> Hinglish transliteration
        val fallback = if (isDev) transliterateDevanagari(rawLrc) else rawLrc
        return toOledAscii(fallback, keepNewlines = true)
    }

    private fun cacheFileFor(ctx: Context, key: String): File {
        val dir = File(ctx.filesDir, "lrc_trans_cache").apply { mkdirs() }
        val hash = MessageDigest.getInstance("SHA-1")
            .digest(key.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        return File(dir, "$hash.lrc")
    }

    private fun translateLrcToEnglish(rawLrc: String): String? {
        val lines = rawLrc.lines()
        val prefixes = ArrayList<String>(lines.size)
        val bodies = ArrayList<String>(lines.size)
        for (line in lines) {
            val m = LRC_TAG.matchEntire(line.trim())
            if (m != null) {
                prefixes.add(m.groupValues[1])
                bodies.add(m.groupValues[2].trim())
            } else {
                prefixes.add("")
                bodies.add(line.trim())
            }
        }

        val outBodies = bodies.toMutableList()
        val batchIndices = ArrayList<Int>()
        val batchTexts = ArrayList<String>()
        var batchChars = 0

        fun flushBatch(): Boolean {
            if (batchTexts.isEmpty()) return true
            val joined = batchTexts.joinToString("\n")
            val trans = callGoogleTranslate(joined) ?: return false
            val parts = trans.split("\n")
            for (k in batchIndices.indices) {
                if (k < parts.size && parts[k].isNotBlank()) {
                    outBodies[batchIndices[k]] = parts[k].trim()
                }
            }
            batchIndices.clear()
            batchTexts.clear()
            batchChars = 0
            return true
        }

        for (i in bodies.indices) {
            val b = bodies[i]
            if (b.isBlank() || b == "~ ..." || b.startsWith("[")) continue
            if (batchChars + b.length > 900 || batchTexts.size >= 24) {
                if (!flushBatch()) return null
            }
            batchIndices.add(i)
            batchTexts.add(b)
            batchChars += b.length + 1
        }
        if (!flushBatch()) return null

        val sb = StringBuilder()
        for (i in lines.indices) {
            val p = prefixes[i]
            val b = outBodies[i]
            if (p.isNotEmpty()) sb.append(p).append(b).append('\n')
            else if (b.isNotEmpty()) sb.append(b).append('\n')
        }
        return sb.toString().trim()
    }

    private fun callGoogleTranslate(text: String): String? {
        return try {
            val q = URLEncoder.encode(text, "UTF-8")
            val url = URL("https://translate.googleapis.com/translate_a/single?client=gtx&sl=hi&tl=en&dt=t&q=$q")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 4500
                readTimeout = 5500
                setRequestProperty("User-Agent", "Mozilla/5.0")
            }
            if (conn.responseCode != 200) return null
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val arr = JSONArray(body).getJSONArray(0)
            val sb = StringBuilder()
            for (i in 0 until arr.length()) {
                sb.append(arr.getJSONArray(i).optString(0, ""))
            }
            sb.toString()
        } catch (_: Exception) {
            null
        }
    }
}
