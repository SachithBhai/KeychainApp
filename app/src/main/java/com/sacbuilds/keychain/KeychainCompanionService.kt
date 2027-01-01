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
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

class KeychainCompanionService : NotificationListenerService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var mediaSessionManager: MediaSessionManager? = null
    private val activeCallbacks = HashMap<MediaController, MediaController.Callback>()
    private var weatherJob: Job? = null
    private var lyricsJob: Job? = null

    private data class CachedTrackLyrics(val rawLrc: String, val synced: Boolean)
    private val rawLyricsMemoryCache = ConcurrentHashMap<String, CachedTrackLyrics>()

    @Volatile private var lastTrackKey = ""
    @Volatile private var lastTitle = ""
    @Volatile private var lastArtist = ""
    @Volatile private var lastDurMs = 180_000L
    @Volatile private var lastPlayState = 0
    @Volatile private var lastPushedPosMs = 0L
    @Volatile private var lastActiveNotifKey: String? = null

    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
        rebindMediaControllers(controllers.orEmpty())
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
        KeychainBleManager.init(this)
        KeychainBleManager.setOnReadyCallback {
            serviceScope.launch {
                syncWeatherNow()
                pushActiveMediaSnapshot(forceLyrics = true)
            }
        }
        startCompanionForeground()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startCompanionForeground()
        KeychainBleManager.autoReconnectIfSaved()
        return START_STICKY
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        instance = this
        KeychainBleManager.init(this)
        startCompanionForeground()
        setupMediaObserver()
        startWeatherLoop()
        KeychainBleManager.autoReconnectIfSaved()
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        clearMediaControllers()
        weatherJob?.cancel()
    }

    override fun onDestroy() {
        clearMediaControllers()
        weatherJob?.cancel()
        lyricsJob?.cancel()
        serviceScope.cancel()
        if (instance === this) instance = null
        super.onDestroy()
    }

    private fun startCompanionForeground() {
        val channelId = "keychain_ble_channel"
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val ch = NotificationChannel(
            channelId,
            "Keychain BLE Sync",
            NotificationManager.IMPORTANCE_MIN
        ).apply {
            description = "Keeps live lyrics, clock, weather and alerts synced to your Dual OLED Keychain"
            setShowBadge(false)
        }
        nm.createNotificationChannel(ch)

        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val notif = Notification.Builder(this, channelId)
            .setContentTitle("Keychain Studio Active")
            .setContentText("Syncing live lyrics, weather and alerts over BLE")
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .build()

        try {
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(101, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
            } else {
                startForeground(101, notif)
            }
        } catch (_: Exception) {}
    }

    // =========================================================================
    //  Weather Sync Loop (Single Cancelable Coroutine — No Duplicates)
    // =========================================================================
    private fun startWeatherLoop() {
        weatherJob?.cancel()
        weatherJob = serviceScope.launch {
            while (isActive) {
                if (KeychainBleManager.connectionState.value == ConnectionState.CONNECTED) {
                    syncWeatherNow()
                }
                delay(30 * 60 * 1000L)
            }
        }
    }

    fun syncWeatherNow() {
        val city = KeychainPrefs.getWeatherCity(this).ifBlank { "Bengaluru" }
        serviceScope.launch {
            try {
                val encCity = URLEncoder.encode(city, "UTF-8")
                val geoJson = httpGet("https://geocoding-api.open-meteo.com/v1/search?name=$encCity&count=1") ?: return@launch
                val results = JSONObject(geoJson).optJSONArray("results") ?: return@launch
                if (results.length() == 0) return@launch
                val loc = results.getJSONObject(0)
                val lat = loc.getDouble("latitude")
                val lon = loc.getDouble("longitude")
                val name = loc.optString("name", city)

                val wxJson = httpGet(
                    "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
                        "&current=temperature_2m,relative_humidity_2m,apparent_temperature,weather_code"
                ) ?: return@launch
                val cur = JSONObject(wxJson).getJSONObject("current")
                val temp = cur.optDouble("temperature_2m", 0.0).toFloat()
                val feels = cur.optDouble("apparent_temperature", temp.toDouble()).toFloat()
                val hum = cur.optInt("relative_humidity_2m", -1)
                val wmo = cur.optInt("weather_code", 0)

                KeychainBleManager.pushWeather(temp, feels, hum, KeychainProtocol.wmoToOwm(wmo), name)
            } catch (_: Exception) {}
        }
    }

    // =========================================================================
    //  Universal MediaSession Observer + Two-Stage Lyric Sync
    // =========================================================================
    private fun setupMediaObserver() {
        try {
            val mgr = getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
            mediaSessionManager = mgr
            val cn = ComponentName(this, KeychainCompanionService::class.java)
            mgr.removeOnActiveSessionsChangedListener(sessionsListener)
            mgr.addOnActiveSessionsChangedListener(sessionsListener, cn)
            rebindMediaControllers(mgr.getActiveSessions(cn))
        } catch (_: Exception) {}
    }

    private fun clearMediaControllers() {
        try {
            mediaSessionManager?.removeOnActiveSessionsChangedListener(sessionsListener)
        } catch (_: Exception) {}
        activeCallbacks.forEach { (controller, cb) ->
            try { controller.unregisterCallback(cb) } catch (_: Exception) {}
        }
        activeCallbacks.clear()
    }

    private fun rebindMediaControllers(controllers: List<MediaController>) {
        activeCallbacks.forEach { (controller, cb) ->
            try { controller.unregisterCallback(cb) } catch (_: Exception) {}
        }
        activeCallbacks.clear()

        for (ctrl in controllers) {
            val cb = object : MediaController.Callback() {
                override fun onMetadataChanged(metadata: MediaMetadata?) {
                    handleControllerUpdate(ctrl, forceLyrics = false)
                }
                override fun onPlaybackStateChanged(state: PlaybackState?) {
                    handleControllerUpdate(ctrl, forceLyrics = false)
                }
            }
            ctrl.registerCallback(cb)
            activeCallbacks[ctrl] = cb
        }
        pushActiveMediaSnapshot(forceLyrics = false)
    }

    private fun computeLivePositionMs(ps: PlaybackState?): Long {
        if (ps == null) return 0L
        var pos = ps.position.coerceAtLeast(0L)
        if (ps.state == PlaybackState.STATE_PLAYING && ps.lastPositionUpdateTime > 0L) {
            val delta = (SystemClock.elapsedRealtime() - ps.lastPositionUpdateTime).coerceAtLeast(0L)
            pos += (delta * ps.playbackSpeed).toLong()
        }
        return pos.coerceAtLeast(0L)
    }

    private fun pushActiveMediaSnapshot(forceLyrics: Boolean) {
        val controllers = activeCallbacks.keys.toList()
        val chosen = controllers.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
            ?: controllers.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PAUSED }
            ?: return
        handleControllerUpdate(chosen, forceLyrics)
    }

    private fun handleControllerUpdate(ctrl: MediaController, forceLyrics: Boolean) {
        val md = ctrl.metadata ?: return
        val ps = ctrl.playbackState
        val title = md.getString(MediaMetadata.METADATA_KEY_TITLE)?.trim().orEmpty()
        if (title.isEmpty()) return
        val artist = (md.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: md.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            ?: "").trim()
        val durMs = md.getLong(MediaMetadata.METADATA_KEY_DURATION).takeIf { it >= 10_000L } ?: 180_000L

        val mappedState = when (ps?.state) {
            PlaybackState.STATE_PLAYING, PlaybackState.STATE_BUFFERING -> 1
            PlaybackState.STATE_PAUSED -> 2
            else -> 0
        }
        val posMs = computeLivePositionMs(ps).coerceAtMost(durMs)
        val trackKey = "${title.lowercase()}|${artist.lowercase()}"
        val isNewTrack = (trackKey != lastTrackKey)

        lastTrackKey = trackKey
        lastTitle = title
        lastArtist = artist
        lastDurMs = durMs
        lastPlayState = mappedState
        lastPushedPosMs = posMs

        if (KeychainBleManager.connectionState.value != ConnectionState.CONNECTED) return

        val expectLyrics = (mappedState == 1) && (isNewTrack || forceLyrics)
        KeychainBleManager.pushMedia(mappedState, posMs, durMs, expectLyrics, title, artist)

        if (expectLyrics) {
            fetchAndPushLyrics(ctrl, trackKey, title, artist, durMs)
        }
    }

    fun repushLyricsWithNewMode() {
        if (lastTitle.isBlank() || lastPlayState != 1) return
        val ctrl = activeCallbacks.keys.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
        fetchAndPushLyrics(ctrl, lastTrackKey, lastTitle, lastArtist, lastDurMs)
    }

    private fun fetchAndPushLyrics(
        ctrl: MediaController?,
        trackKey: String,
        title: String,
        artist: String,
        durMs: Long
    ) {
        lyricsJob?.cancel()
        lyricsJob = serviceScope.launch {
            var cached = rawLyricsMemoryCache[trackKey]
            if (cached == null) {
                val fetched = queryLrcLib(title, artist)
                if (fetched != null) {
                    cached = fetched
                    rawLyricsMemoryCache[trackKey] = fetched
                }
            }
            if (trackKey != lastTrackKey) return@launch

            if (cached == null) {
                KeychainBleManager.clearLyrics()
                return@launch
            }

            val mode = KeychainPrefs.getLyricMode(this@KeychainCompanionService)
            val finalLrc = LyricsTranslator.processLyrics(
                this@KeychainCompanionService,
                trackKey,
                cached.rawLrc,
                mode
            )
            if (trackKey != lastTrackKey) return@launch

            KeychainBleManager.pushLyrics(finalLrc, cached.synced)

            // Stage 3: Re-lock exact millisecond timestamp after BLE transfer completes
            val freshPos = if (ctrl != null) computeLivePositionMs(ctrl.playbackState) else lastPushedPosMs
            val freshState = if (ctrl?.playbackState?.state == PlaybackState.STATE_PAUSED) 2 else 1
            KeychainBleManager.pushMedia(freshState, freshPos, durMs, false, title, artist)
        }
    }

    private fun queryLrcLib(title: String, artist: String): CachedTrackLyrics? {
        try {
            val cleanTitle = title.replace(Regex("\\s*[\\(\\[].*?[\\)\\]]"), "").trim().ifBlank { title }
            val a = URLEncoder.encode(artist, "UTF-8")
            val t = URLEncoder.encode(cleanTitle, "UTF-8")
            val exact = httpGet("https://lrclib.net/api/get?artist_name=$a&track_name=$t")
            if (exact != null) {
                val obj = JSONObject(exact)
                val synced = obj.optString("syncedLyrics", "").trim()
                val plain = obj.optString("plainLyrics", "").trim()
                if (synced.isNotEmpty()) return CachedTrackLyrics(synced, true)
                if (plain.isNotEmpty()) return CachedTrackLyrics(plain, false)
            }

            val q = URLEncoder.encode("$artist $cleanTitle".trim(), "UTF-8")
            val search = httpGet("https://lrclib.net/api/search?q=$q") ?: return null
            val arr = JSONArray(search)
            var bestPlain: String? = null
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val synced = obj.optString("syncedLyrics", "").trim()
                if (synced.isNotEmpty()) return CachedTrackLyrics(synced, true)
                if (bestPlain == null) {
                    val plain = obj.optString("plainLyrics", "").trim()
                    if (plain.isNotEmpty()) bestPlain = plain
                }
            }
            if (bestPlain != null) return CachedTrackLyrics(bestPlain, false)
        } catch (_: Exception) {}
        return null
    }

    // =========================================================================
    //  Notification Mirroring + Privacy OTP Guard + Auto-Dismiss
    // =========================================================================
    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        if (KeychainBleManager.connectionState.value != ConnectionState.CONNECTED) return
        val pkg = sbn.packageName ?: return
        if (pkg == packageName) return

        val n = sbn.notification ?: return
        if ((n.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return
        if ((n.flags and Notification.FLAG_ONGOING_EVENT) != 0) return

        val allowed = KeychainPrefs.getAllowedApps(this)
        if (pkg !in allowed) return

        if (KeychainPrefs.isQuietWhenUnlocked(this)) {
            val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
            if (pm?.isInteractive == true) return
        }

        val extras = n.extras
        val title = extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val bigText = extras?.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim().orEmpty()
        val text = bigText.ifBlank { extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty() }
        if (title.isBlank() && text.isBlank()) return

        if (KeychainPrefs.isOtpGuardEnabled(this) && KeychainProtocol.isSensitiveOtpOrBank(pkg, title, text)) {
            return
        }

        lastActiveNotifKey = sbn.key
        KeychainBleManager.pushNotification(pkg, title.ifBlank { pkg }, text, sec = 12, pin = false)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn != null && sbn.key == lastActiveNotifKey) {
            lastActiveNotifKey = null
            KeychainBleManager.dismissNotification()
        }
    }

    private fun httpGet(urlStr: String): String? {
        return try {
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                connectTimeout = 4500
                readTimeout = 4500
                setRequestProperty("User-Agent", "KeychainStudio/1.4.1 (sac.builds)")
            }
            if (conn.responseCode != 200) return null
            conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        @Volatile private var instance: KeychainCompanionService? = null

        fun triggerWeatherSync() {
            instance?.syncWeatherNow()
        }

        fun repushCurrentTrackLyrics() {
            instance?.repushLyricsWithNewMode()
        }
    }
}
