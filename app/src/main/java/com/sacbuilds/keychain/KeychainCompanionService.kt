package com.sacbuilds.keychain

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.ServiceInfo
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.roundToLong

class KeychainCompanionService : NotificationListenerService() {

    companion object {
        private const val CHANNEL_ID = "keychain_companion_channel"
        private const val NOTIF_ID = 1007

        @Volatile
        private var activeInstance: KeychainCompanionService? = null

        fun triggerWeatherSync() {
            activeInstance?.launchWeatherFetch()
        }

        fun repushCurrentTrackLyrics() {
            activeInstance?.repushLyricsForCurrentTrack()
        }

        fun isListenerEnabled(ctx: Context): Boolean {
            val flat = android.provider.Settings.Secure.getString(
                ctx.contentResolver,
                "enabled_notification_listeners"
            ) ?: return false
            return flat.contains(ctx.packageName)
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var mediaManager: MediaSessionManager? = null
    private var activeController: MediaController? = null
    private var weatherJob: Job? = null
    private var lyricFetchJob: Job? = null

    private var lastTrackKey: String = ""
    private var lastTitle: String = ""
    private var lastArtist: String = ""
    private var lastDurMs: Long = 180_000L
    private var lastPlayState: Int = 0
    private var activeNotifKey: String? = null

    private val sessionListener = MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
        attachPrimaryController(controllers)
    }

    private val mediaCallback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) {
            pushMediaSnapshot(forceLyricCheck = true)
        }

        override fun onPlaybackStateChanged(state: PlaybackState?) {
            pushMediaSnapshot(forceLyricCheck = false)
        }
    }

    override fun onCreate() {
        super.onCreate()
        activeInstance = this
        KeychainBleManager.init(applicationContext) {
            // Fires immediately on BLE onDescriptorWrite readiness
            launchWeatherFetch()
            pushMediaSnapshot(forceLyricCheck = true)
        }
        startCompanionForeground()
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        activeInstance = this
        KeychainBleManager.init(applicationContext) {
            launchWeatherFetch()
            pushMediaSnapshot(forceLyricCheck = true)
        }
        startCompanionForeground()
        setupMediaObserver()
        startWeatherLoop()
        KeychainBleManager.autoReconnectIfSaved(applicationContext)
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        weatherJob?.cancel()
        detachMediaObserver()
    }

    override fun onDestroy() {
        super.onDestroy()
        if (activeInstance === this) activeInstance = null
        weatherJob?.cancel()
        lyricFetchJob?.cancel()
        detachMediaObserver()
        scope.cancel()
    }

    private fun startCompanionForeground() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(
                CHANNEL_ID,
                "Keychain BLE Sync",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Keeps encrypted BLE sync active for lyrics, clock & alerts"
                setShowBadge(false)
            }
            nm.createNotificationChannel(ch)
        }

        val notif = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setContentTitle("Keychain Studio Active")
            .setContentText("Syncing live music, clock & alerts over BLE")
            .setOngoing(true)
            .setSilent(true)
            .build()

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
            } else {
                startForeground(NOTIF_ID, notif)
            }
        } catch (_: Exception) {
            // Android 14+ may defer connectedDevice FGS until Bluetooth permission is granted
        }
    }

    // Cancels any existing weather loop first (fixes duplicate loop bug on listener reconnect!)
    private fun startWeatherLoop() {
        weatherJob?.cancel()
        weatherJob = scope.launch {
            while (isActive) {
                if (KeychainBleManager.status.value == BleStatus.CONNECTED) {
                    fetchAndPushWeather()
                }
                delay(30 * 60 * 1000L)
            }
        }
    }

    fun launchWeatherFetch() {
        scope.launch { fetchAndPushWeather() }
    }

    private fun fetchAndPushWeather() {
        val city = KeychainPrefs.getWeatherCity(applicationContext)
        try {
            val encCity = URLEncoder.encode(city, "UTF-8")
            val geoRaw = httpGet("https://geocoding-api.open-meteo.com/v1/search?name=$encCity&count=1")
                ?: return
            val results = JSONObject(geoRaw).optJSONArray("results") ?: return
            if (results.length() == 0) return
            val loc = results.getJSONObject(0)
            val lat = loc.getDouble("latitude")
            val lon = loc.getDouble("longitude")
            val name = KeychainProtocol.toOledAscii(loc.optString("name", city), "CITY").take(14)

            val wxRaw = httpGet(
                "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
                    "&current=temperature_2m,relative_humidity_2m,apparent_temperature,weather_code"
            ) ?: return
            val cur = JSONObject(wxRaw).optJSONObject("current") ?: return
            val temp = cur.optDouble("temperature_2m", 0.0)
            val feels = cur.optDouble("apparent_temperature", temp)
            val hum = cur.optInt("relative_humidity_2m", -1)
            val owm = KeychainProtocol.wmoToOwm(cur.optInt("weather_code", 0))

            KeychainBleManager.sendCmd(
                "WX,${"%.1f".format(temp)},${"%.1f".format(feels)},$hum,$owm|$name",
                withResponse = true
            )
        } catch (_: Exception) {}
    }

    // =========================================================================
    //  MediaSession & Instant Lyrics + Hindi -> English Translation
    // =========================================================================
    private fun setupMediaObserver() {
        detachMediaObserver()
        try {
            val mgr = getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
            mediaManager = mgr
            val comp = ComponentName(this, KeychainCompanionService::class.java)
            mgr.addOnActiveSessionsChangedListener(sessionListener, comp)
            attachPrimaryController(mgr.getActiveSessions(comp))
        } catch (_: SecurityException) {
            // Notification listener permission not yet granted
        } catch (_: Exception) {}
    }

    private fun detachMediaObserver() {
        try { activeController?.unregisterCallback(mediaCallback) } catch (_: Exception) {}
        activeController = null
        try { mediaManager?.removeOnActiveSessionsChangedListener(sessionListener) } catch (_: Exception) {}
    }

    private fun attachPrimaryController(controllers: List<MediaController>?) {
        val chosen = controllers?.firstOrNull {
            it.playbackState?.state == PlaybackState.STATE_PLAYING
        } ?: controllers?.firstOrNull()

        if (chosen?.sessionToken == activeController?.sessionToken) {
            pushMediaSnapshot(forceLyricCheck = false)
            return
        }
        try { activeController?.unregisterCallback(mediaCallback) } catch (_: Exception) {}
        activeController = chosen
        try { chosen?.registerCallback(mediaCallback) } catch (_: Exception) {}
        pushMediaSnapshot(forceLyricCheck = true)
    }

    private fun computeExactPosMs(pb: PlaybackState?): Long {
        if (pb == null) return 0L
        var pos = pb.position.coerceAtLeast(0L)
        if (pb.state == PlaybackState.STATE_PLAYING && pb.lastPositionUpdateTime > 0L) {
            val dt = (SystemClock.elapsedRealtime() - pb.lastPositionUpdateTime).coerceAtLeast(0L)
            pos += (dt * pb.playbackSpeed).roundToLong()
        }
        return pos.coerceAtLeast(0L)
    }

    private fun pushMediaSnapshot(forceLyricCheck: Boolean) {
        if (KeychainBleManager.status.value != BleStatus.CONNECTED) return
        val ctrl = activeController
        val meta = ctrl?.metadata
        val pb = ctrl?.playbackState

        val title = meta?.getString(MediaMetadata.METADATA_KEY_TITLE)?.trim().orEmpty()
        val artist = (meta?.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: meta?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST))?.trim().orEmpty()
        val dur = (meta?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L).let {
            if (it >= 10_000L) it else 180_000L
        }

        val stateCode = when (pb?.state) {
            PlaybackState.STATE_PLAYING, PlaybackState.STATE_BUFFERING -> 1
            PlaybackState.STATE_PAUSED -> 2
            else -> 0
        }

        if (title.isEmpty() || stateCode == 0) {
            if (lastPlayState != 0) {
                lastPlayState = 0
                KeychainBleManager.sendMedia(0, 0, 180_000, false, "", "")
            }
            return
        }

        val posMs = computeExactPosMs(pb)
        val trackKey = "$artist|$title"
        val isNewTrack = trackKey != lastTrackKey || forceLyricCheck

        lastTitle = title
        lastArtist = artist
        lastDurMs = dur
        lastPlayState = stateCode

        // Stage 1: Instant Track Push
        KeychainBleManager.sendMedia(stateCode, posMs, dur, expectLyrics = isNewTrack, title = title, artist = artist)

        if (isNewTrack) {
            lastTrackKey = trackKey
            launchLyricsPipeline(title, artist, dur)
        }
    }

    fun repushLyricsForCurrentTrack() {
        if (lastTitle.isBlank() || KeychainBleManager.status.value != BleStatus.CONNECTED) return
        launchLyricsPipeline(lastTitle, lastArtist, lastDurMs)
    }

    private fun launchLyricsPipeline(title: String, artist: String, durMs: Long) {
        lyricFetchJob?.cancel()
        lyricFetchJob = scope.launch {
            val mode = KeychainPrefs.getLyricLangMode(applicationContext)

            // 1. Check offline local cache first (0 ms repeat playback!)
            val cached = KeychainPrefs.getCachedLyrics(applicationContext, mode, artist, title)
            if (cached != null) {
                KeychainBleManager.sendLyrics(cached.second, cached.first)
                resyncClockAfterLyrics(title, artist, durMs)
                return@launch
            }

            // 2. Fetch raw lyrics from LRCLIB
            val fetched = fetchLrclib(title, artist)
            if (fetched == null) {
                KeychainBleManager.clearLyrics()
                return@launch
            }

            // 3. Apply Hindi -> English translation / Hinglish romanization (timestamp-safe!)
            val processed = transformLyricsForMode(fetched.second, fetched.first, mode)
            KeychainPrefs.putCachedLyrics(applicationContext, mode, artist, title, fetched.first, processed)

            if (isActive && "$artist|$title" == lastTrackKey) {
                KeychainBleManager.sendLyrics(processed, fetched.first)
                resyncClockAfterLyrics(title, artist, durMs)
            }
        }
    }

    private fun resyncClockAfterLyrics(title: String, artist: String, durMs: Long) {
        val pb = activeController?.playbackState ?: return
        val st = when (pb.state) {
            PlaybackState.STATE_PLAYING, PlaybackState.STATE_BUFFERING -> 1
            PlaybackState.STATE_PAUSED -> 2
            else -> return
        }
        KeychainBleManager.sendMedia(st, computeExactPosMs(pb), durMs, expectLyrics = false, title = title, artist = artist)
    }

    private fun fetchLrclib(title: String, artist: String): Pair<Boolean, String>? {
        val cleanTit = title.replace(Regex("\\s*[\\(\\[].*?[\\)\\]]"), "").trim().ifEmpty { title }
        try {
            val encA = URLEncoder.encode(artist, "UTF-8")
            val encT = URLEncoder.encode(cleanTit, "UTF-8")
            val raw = httpGet("https://lrclib.net/api/get?artist_name=$encA&track_name=$encT")
            if (raw != null) {
                val obj = JSONObject(raw)
                val synced = obj.optString("syncedLyrics", "").trim()
                if (synced.length > 10) return true to synced
                val plain = obj.optString("plainLyrics", "").trim()
                if (plain.length > 10) return false to plain
            }
        } catch (_: Exception) {}

        // Fallback search endpoint
        try {
            val q = URLEncoder.encode("$artist $cleanTit".trim(), "UTF-8")
            val raw = httpGet("https://lrclib.net/api/search?q=$q") ?: return null
            val arr = JSONArray(raw)
            var plainFallback: String? = null
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val synced = obj.optString("syncedLyrics", "").trim()
                if (synced.length > 10) return true to synced
                val plain = obj.optString("plainLyrics", "").trim()
                if (plainFallback == null && plain.length > 10) plainFallback = plain
            }
            if (plainFallback != null) return false to plainFallback
        } catch (_: Exception) {}

        return null
    }

    /**
     * Preserves every [mm:ss.xx] LRC timestamp tag while translating Hindi/Hinglish
     * lyrics into English (or romanizing Devanagari to offline Hinglish).
     */
    private fun transformLyricsForMode(rawLrc: String, synced: Boolean, mode: LyricLangMode): String {
        val hasDeva = KeychainProtocol.containsDevanagari(rawLrc)
        val hasHinglish = !hasDeva && KeychainProtocol.looksRomanizedHindi(rawLrc)

        if (mode == LyricLangMode.ORIGINAL) {
            return KeychainProtocol.toOledAscii(rawLrc, preserveNewlines = true)
        }
        if (mode == LyricLangMode.HINGLISH) {
            val rom = if (hasDeva) KeychainProtocol.devanagariToHinglish(rawLrc) else rawLrc
            return KeychainProtocol.toOledAscii(rom, preserveNewlines = true)
        }

        // TRANSLATE_EN mode: zero overhead if already English!
        if (!hasDeva && !hasHinglish) {
            return KeychainProtocol.toOledAscii(rawLrc, preserveNewlines = true)
        }

        val tagRegex = Regex("^((?:\\[\\d{1,3}:\\d{2}(?:[.:]\\d{1,3})?])+)(.*)$")
        val parsed = rawLrc.lines().map { line ->
            if (synced) {
                val m = tagRegex.find(line.trim())
                if (m != null) m.groupValues[1] to m.groupValues[2].trim()
                else "" to line.trim()
            } else {
                "" to line.trim()
            }
        }

        // Deduplicate chorus lines so translation is fast (~200ms)
        val uniqueTexts = parsed.map { it.second }
            .filter { it.isNotBlank() && !it.startsWith("[") }
            .distinct()

        val translations = HashMap<String, String>(uniqueTexts.size)
        val batch = mutableListOf<String>()
        var batchChars = 0

        fun flushBatch() {
            if (batch.isEmpty()) return
            val joined = batch.joinToString("\n")
            val translated = translateHindiBatchToEnglish(joined)
            if (translated != null) {
                val outLines = translated.split("\n")
                if (outLines.size == batch.size) {
                    for (i in batch.indices) {
                        translations[batch[i]] = KeychainProtocol.toOledAscii(outLines[i])
                    }
                } else {
                    // Fallback line-by-line if translator merged/split newlines
                    for (item in batch) {
                        val single = translateHindiBatchToEnglish(item)
                        translations[item] = KeychainProtocol.toOledAscii(
                            single ?: KeychainProtocol.devanagariToHinglish(item)
                        )
                    }
                }
            } else {
                // Offline fallback: clean Hinglish romanization so OLED is never blank!
                for (item in batch) {
                    translations[item] = KeychainProtocol.toOledAscii(KeychainProtocol.devanagariToHinglish(item))
                }
            }
            batch.clear()
            batchChars = 0
        }

        for (txt in uniqueTexts) {
            if (batch.size >= 14 || batchChars + txt.length > 650) {
                flushBatch()
            }
            batch.add(txt)
            batchChars += txt.length + 1
        }
        flushBatch()

        val sb = StringBuilder(rawLrc.length)
        for ((tags, text) in parsed) {
            if (tags.isEmpty() && text.isEmpty()) continue
            val outText = if (text.isEmpty()) "" else (translations[text] ?: KeychainProtocol.toOledAscii(text))
            if (tags.isNotEmpty()) sb.append(tags)
            sb.append(outText).append('\n')
        }
        return sb.toString().trim()
    }

    private fun translateHindiBatchToEnglish(text: String): String? {
        return try {
            val q = URLEncoder.encode(text, "UTF-8")
            // sl=hi handles both Devanagari Hindi ("तुम ही हो") AND Romanized Hinglish ("Tum hi ho")!
            val url = "https://translate.googleapis.com/translate_a/single?client=gtx&sl=hi&tl=en&dt=t&q=$q"
            val raw = httpGet(url, timeoutMs = 4500) ?: return null
            val root = JSONArray(raw)
            val segments = root.optJSONArray(0) ?: return null
            val out = StringBuilder()
            for (i in 0 until segments.length()) {
                val seg = segments.optJSONArray(i) ?: continue
                val piece = seg.optString(0, "")
                out.append(piece)
            }
            out.toString().trim().takeIf { it.isNotEmpty() }
        } catch (_: Exception) {
            null
        }
    }

    // =========================================================================
    //  Notification Mirroring (With OTP Privacy Guard & Auto-Dismiss)
    // =========================================================================
    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        if (KeychainBleManager.status.value != BleStatus.CONNECTED) return
        val pkg = sbn.packageName ?: return
        if (pkg == packageName) return

        val n = sbn.notification ?: return
        if ((n.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return
        if ((n.flags and Notification.FLAG_ONGOING_EVENT) != 0) return

        val allowed = KeychainPrefs.getAllowedApps(applicationContext)
        if (pkg !in allowed) return

        if (KeychainPrefs.isQuietWhenScreenOn(applicationContext)) {
            val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
            if (pm?.isInteractive == true) return
        }

        val extras = n.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val body = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
            ?: extras.getCharSequence(Notification.EXTRA_TEXT))?.toString()?.trim().orEmpty()

        if (title.isEmpty() && body.isEmpty()) return

        // OTP & Banking Privacy Guard (ON by default)
        if (KeychainPrefs.isOtpGuardEnabled(applicationContext) &&
            KeychainProtocol.isSensitiveOtpOrBank(title, body, pkg)
        ) {
            return
        }

        val appLabel = try {
            val ai = packageManager.getApplicationInfo(pkg, 0)
            packageManager.getApplicationLabel(ai).toString()
        } catch (_: Exception) {
            pkg
        }

        activeNotifKey = sbn.key
        val json = KeychainProtocol.buildNotifyJson(app = appLabel, title = title, msg = body, sec = 12, pin = false)
        KeychainBleManager.sendNotificationJson(json)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn == null) return
        if (sbn.key == activeNotifKey) {
            activeNotifKey = null
            KeychainBleManager.clearNotification()
        }
    }

    private fun httpGet(urlStr: String, timeoutMs: Int = 5500): String? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                setRequestProperty("User-Agent", "KeychainStudio/1.2 (sac.builds)")
            }
            if (conn.responseCode in 200..299) {
                conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } else {
                null
            }
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }
}
