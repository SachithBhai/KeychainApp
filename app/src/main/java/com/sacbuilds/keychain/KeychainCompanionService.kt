package com.sacbuilds.keychain

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest

class KeychainCompanionService : NotificationListenerService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var mediaSessionMgr: MediaSessionManager? = null
    private var activeController: MediaController? = null
    private var weatherJob: Job? = null
    private var lyricsJob: Job? = null

    private var lastTrackKey: String = ""
    private var lastRawLyrics: String = ""
    private var lastRawSynced: Boolean = false
    private var lastActiveNotifyKey: String? = null

    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
        attachBestController(controllers)
    }

    private val controllerCallback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) {
            pushCurrentMediaState(fetchLyricsIfNew = true)
        }

        override fun onPlaybackStateChanged(state: PlaybackState?) {
            pushCurrentMediaState(fetchLyricsIfNew = false)
        }
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
        KeychainBleManager.init(applicationContext)
        KeychainBleManager.setOnConnectedCallback {
            serviceScope.launch {
                pushCurrentMediaState(fetchLyricsIfNew = true, forceSend = true)
                fetchAndPushWeather()
            }
        }
        startForegroundSafe()
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        instance = this
        KeychainBleManager.init(applicationContext)
        startForegroundSafe()

        try {
            val mgr = getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
            mediaSessionMgr = mgr
            val comp = ComponentName(this, KeychainCompanionService::class.java)
            mgr.addOnActiveSessionsChangedListener(sessionsListener, comp)
            attachBestController(mgr.getActiveSessions(comp))
        } catch (_: Exception) {}

        // Cancel any previous weather loop before starting a fresh one
        weatherJob?.cancel()
        weatherJob = serviceScope.launch {
            while (isActive) {
                if (KeychainBleManager.status.value == BleStatus.CONNECTED) {
                    fetchAndPushWeather()
                }
                delay(30 * 60 * 1000L)
            }
        }

        KeychainBleManager.autoReconnectIfSaved(applicationContext)
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        weatherJob?.cancel()
        detachController()
        try {
            mediaSessionMgr?.removeOnActiveSessionsChangedListener(sessionsListener)
        } catch (_: Exception) {}
    }

    override fun onDestroy() {
        super.onDestroy()
        if (instance === this) instance = null
        weatherJob?.cancel()
        lyricsJob?.cancel()
        detachController()
        serviceScope.cancel()
    }

    private fun startForegroundSafe() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val chId = "keychain_ble_companion"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(
                chId,
                "Keychain Sync",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Keeps live lyrics, alerts and clock synced to your keychain"
                setShowBadge(false)
            }
            nm.createNotificationChannel(ch)
        }
        val pi = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notif = Notification.Builder(this, chId)
            .setContentTitle("Keychain Studio active")
            .setContentText("Syncing live lyrics, alerts & clock over Bluetooth")
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setContentIntent(pi)
            .setOngoing(true)
            .build()
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(1001, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
            } else {
                startForeground(1001, notif)
            }
        } catch (_: Exception) {}
    }

    // -------------------------------------------------------------------------
    //  Notification Mirroring (With OTP Guard & Auto-Dismiss)
    // -------------------------------------------------------------------------
    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (KeychainBleManager.status.value != BleStatus.CONNECTED) return
        val pkg = sbn.packageName ?: return
        if (pkg == packageName) return
        val n = sbn.notification ?: return
        if ((n.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return
        if ((n.flags and Notification.FLAG_ONGOING_EVENT) != 0) return

        val allowed = KeychainPrefs.getAllowedApps(this)
        if (pkg !in allowed) return

        if (KeychainPrefs.isQuietWhenScreenOn(this)) {
            val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
            if (pm != null && pm.isInteractive) return
        }

        val extras = n.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty().trim()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty().trim()
        val text = bigText.ifEmpty {
            extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty().trim()
        }
        if (title.isEmpty() && text.isEmpty()) return

        if (KeychainPrefs.isOtpGuardEnabled(this) &&
            KeychainProtocol.isSensitiveOtpOrBank(pkg, title, text)
        ) {
            return
        }

        val appLabel = try {
            val ai = packageManager.getApplicationInfo(pkg, 0)
            packageManager.getApplicationLabel(ai).toString()
        } catch (_: Exception) {
            pkg
        }

        lastActiveNotifyKey = sbn.key
        val json = KeychainProtocol.buildNotifyJson(app = appLabel, title = title, msg = text, sec = 12)
        KeychainBleManager.sendNotificationJson(json)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        if (sbn.key == lastActiveNotifyKey) {
            lastActiveNotifyKey = null
            KeychainBleManager.clearNotification()
        }
    }

    // -------------------------------------------------------------------------
    //  MediaSession Tracking + Two-Stage LRCLIB Lyrics & Hindi->EN Translation
    // -------------------------------------------------------------------------
    private fun detachController() {
        try { activeController?.unregisterCallback(controllerCallback) } catch (_: Exception) {}
        activeController = null
    }

    private fun attachBestController(controllers: List<MediaController>?) {
        val list = controllers.orEmpty()
        val best = list.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
            ?: list.firstOrNull { it.metadata != null }
            ?: list.firstOrNull()

        if (best?.sessionToken == activeController?.sessionToken) return
        detachController()
        activeController = best
        if (best != null) {
            best.registerCallback(controllerCallback)
            pushCurrentMediaState(fetchLyricsIfNew = true)
        } else {
            lastTrackKey = ""
            KeychainBleManager.sendCmd("MEDIA,0,0,180000,0||", withResponse = true)
        }
    }

    private fun estimatePositionMs(ps: PlaybackState?): Long {
        if (ps == null) return 0L
        var pos = ps.position.coerceAtLeast(0L)
        if (ps.state == PlaybackState.STATE_PLAYING && ps.lastPositionUpdateTime > 0L) {
            val delta = (SystemClock.elapsedRealtime() - ps.lastPositionUpdateTime).coerceAtLeast(0L)
            pos += (delta * ps.playbackSpeed).toLong()
        }
        return pos.coerceAtLeast(0L)
    }

    private fun pushCurrentMediaState(fetchLyricsIfNew: Boolean, forceSend: Boolean = false) {
        if (KeychainBleManager.status.value != BleStatus.CONNECTED) return
        val ctrl = activeController ?: return
        val meta = ctrl.metadata
        val ps = ctrl.playbackState

        val rawTitle = meta?.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty().trim()
        val rawArtist = (meta?.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: meta?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)).orEmpty().trim()
        val durMs = (meta?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 180_000L)
            .let { if (it >= 10_000L) it else 180_000L }

        if (rawTitle.isEmpty()) return

        val stCode = when (ps?.state) {
            PlaybackState.STATE_PLAYING, PlaybackState.STATE_BUFFERING -> 1
            PlaybackState.STATE_PAUSED -> 2
            else -> 0
        }
        val posMs = estimatePositionMs(ps)
        val safeTitle = KeychainProtocol.toOledAscii(rawTitle, "Track").take(90)
        val safeArtist = KeychainProtocol.toOledAscii(rawArtist, "Artist").take(60)
        val trackKey = "${rawTitle.lowercase()}|${rawArtist.lowercase()}"
        val isNewSong = trackKey != lastTrackKey

        val shouldFetchLyrics = (isNewSong && stCode != 0) || (forceSend && stCode != 0) ||
            (fetchLyricsIfNew && isNewSong && stCode != 0)
        if (isNewSong) lastTrackKey = trackKey

        // Stage 1: Instant track push (<30ms)
        KeychainBleManager.sendCmd(
            "MEDIA,$stCode,$posMs,$durMs,${if (shouldFetchLyrics) 1 else 0}|$safeTitle|$safeArtist",
            withResponse = true
        )

        if (shouldFetchLyrics) {
            fetchAndPushLyrics(rawTitle, rawArtist, durMs, safeTitle, safeArtist, trackKey)
        }
    }

    private fun fetchAndPushLyrics(
        rawTitle: String,
        rawArtist: String,
        durMs: Long,
        safeTitle: String,
        safeArtist: String,
        trackKey: String
    ) {
        lyricsJob?.cancel()
        lyricsJob = serviceScope.launch {
            val mode = KeychainPrefs.getLyricLangMode(applicationContext)
            val cacheFile = lyricCacheFile(trackKey, mode)
            if (cacheFile.isFile) {
                val cached = cacheFile.readText()
                if (cached.length > 2) {
                    val synced = cached[0] == '1'
                    val body = cached.substring(2)
                    if (lastTrackKey == trackKey) {
                        KeychainBleManager.sendLyrics(body, synced)
                        reSyncCurrentPosition(durMs, safeTitle, safeArtist)
                    }
                    return@launch
                }
            }

            // Fetch from LRCLIB
            val fetched = queryLrcLib(rawTitle, rawArtist, durMs / 1000L)
            if (lastTrackKey != trackKey) return@launch
            if (fetched == null) {
                lastRawLyrics = ""
                KeychainBleManager.clearLyrics()
                return@launch
            }

            val (rawLrc, synced) = fetched
            lastRawLyrics = rawLrc
            lastRawSynced = synced

            val processed = KeychainProtocol.processLyricsForOled(rawLrc, mode)
            if (lastTrackKey != trackKey) return@launch

            try {
                cacheFile.parentFile?.mkdirs()
                cacheFile.writeText("${if (synced) '1' else '0'}\n$processed")
            } catch (_: Exception) {}

            KeychainBleManager.sendLyrics(processed, synced)
            reSyncCurrentPosition(durMs, safeTitle, safeArtist)
        }
    }

    private fun reSyncCurrentPosition(durMs: Long, safeTitle: String, safeArtist: String) {
        val ps = activeController?.playbackState ?: return
        val stCode = when (ps.state) {
            PlaybackState.STATE_PLAYING, PlaybackState.STATE_BUFFERING -> 1
            PlaybackState.STATE_PAUSED -> 2
            else -> return
        }
        val posMs = estimatePositionMs(ps)
        KeychainBleManager.sendCmd("MEDIA,$stCode,$posMs,$durMs,0|$safeTitle|$safeArtist", withResponse = true)
    }

    private fun repushLyricsWithNewMode() {
        val raw = lastRawLyrics
        if (raw.isEmpty() || lastTrackKey.isEmpty()) return
        val keySnap = lastTrackKey
        val syncedSnap = lastRawSynced
        lyricsJob?.cancel()
        lyricsJob = serviceScope.launch {
            val mode = KeychainPrefs.getLyricLangMode(applicationContext)
            val cacheFile = lyricCacheFile(keySnap, mode)
            val processed = if (cacheFile.isFile) {
                cacheFile.readText().drop(2)
            } else {
                val p = KeychainProtocol.processLyricsForOled(raw, mode)
                try {
                    cacheFile.parentFile?.mkdirs()
                    cacheFile.writeText("${if (syncedSnap) '1' else '0'}\n$p")
                } catch (_: Exception) {}
                p
            }
            if (lastTrackKey == keySnap) {
                KeychainBleManager.sendLyrics(processed, syncedSnap)
            }
        }
    }

    private fun lyricCacheFile(trackKey: String, mode: LyricLangMode): File {
        val md = MessageDigest.getInstance("MD5").digest("${trackKey}_${mode.key}".toByteArray())
        val hex = md.joinToString("") { "%02x".format(it) }
        return File(File(filesDir, "lyrics_cache"), "$hex.lrc")
    }

    private fun queryLrcLib(title: String, artist: String, durSec: Long): Pair<String, Boolean>? {
        fun httpGet(urlStr: String): String? {
            return try {
                val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 5000
                    readTimeout = 5000
                    setRequestProperty("User-Agent", "KeychainStudio/1.3.0")
                }
                val txt = if (conn.responseCode == 200) conn.inputStream.bufferedReader().use { it.readText() } else null
                conn.disconnect()
                txt
            } catch (_: Exception) { null }
        }

        // 1. Exact get
        if (artist.isNotEmpty()) {
            val u = "https://lrclib.net/api/get?artist_name=${URLEncoder.encode(artist, "UTF-8")}" +
                "&track_name=${URLEncoder.encode(title, "UTF-8")}&duration=$durSec"
            httpGet(u)?.let { body ->
                val obj = JSONObject(body)
                val synced = obj.optString("syncedLyrics", "").takeIf { it.isNotBlank() && it != "null" }
                if (synced != null) return synced to true
                val plain = obj.optString("plainLyrics", "").takeIf { it.isNotBlank() && it != "null" }
                if (plain != null) return plain to false
            }
        }

        // 2. Fallback search
        val cleanTitle = title.replace(Regex("""\s*[\(\[].*?[\)\]]"""), "").trim().ifEmpty { title }
        val q = URLEncoder.encode("$artist $cleanTitle".trim(), "UTF-8")
        httpGet("https://lrclib.net/api/search?q=$q")?.let { body ->
            val arr = JSONArray(body)
            var plainFallback: String? = null
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val s = item.optString("syncedLyrics", "").takeIf { it.isNotBlank() && it != "null" }
                if (s != null) return s to true
                if (plainFallback == null) {
                    plainFallback = item.optString("plainLyrics", "").takeIf { it.isNotBlank() && it != "null" }
                }
            }
            if (plainFallback != null) return plainFallback to false
        }
        return null
    }

    // -------------------------------------------------------------------------
    //  Open-Meteo Weather Fetch (Zero API Keys Required)
    // -------------------------------------------------------------------------
    private fun fetchAndPushWeather() {
        val cityQuery = KeychainPrefs.getWeatherCity(applicationContext)
        try {
            val geoUrl = "https://geocoding-api.open-meteo.com/v1/search?name=${URLEncoder.encode(cityQuery, "UTF-8")}&count=1"
            val geoTxt = URL(geoUrl).readText()
            val results = JSONObject(geoTxt).optJSONArray("results") ?: return
            if (results.length() == 0) return
            val loc = results.getJSONObject(0)
            val lat = loc.getDouble("latitude")
            val lon = loc.getDouble("longitude")
            val cityName = KeychainProtocol.toOledAscii(loc.optString("name", cityQuery), "BLR").take(14)

            val wxUrl = "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
                "&current=temperature_2m,relative_humidity_2m,apparent_temperature,weather_code"
            val cur = JSONObject(URL(wxUrl).readText()).getJSONObject("current")
            val temp = cur.getDouble("temperature_2m")
            val feels = cur.getDouble("apparent_temperature")
            val hum = cur.getInt("relative_humidity_2m")
            val owm = KeychainProtocol.wmoToOwm(cur.getInt("weather_code"))

            KeychainBleManager.sendCmd(
                "WX,${"%.1f".format(temp)},${"%.1f".format(feels)},$hum,$owm|$cityName",
                withResponse = true
            )
        } catch (_: Exception) {}
    }

    companion object {
        @Volatile
        private var instance: KeychainCompanionService? = null

        fun isListenerEnabled(ctx: Context): Boolean {
            val flat = Settings.Secure.getString(ctx.contentResolver, "enabled_notification_listeners") ?: return false
            return flat.contains(ctx.packageName)
        }

        fun triggerWeatherSync() {
            val svc = instance ?: return
            svc.serviceScope.launch { svc.fetchAndPushWeather() }
        }

        fun repushCurrentTrackLyrics() {
            instance?.repushLyricsWithNewMode()
        }
    }
}
