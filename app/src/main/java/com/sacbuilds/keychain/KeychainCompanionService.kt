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
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.Locale

class KeychainCompanionService : NotificationListenerService() {
    companion object {
        private const val FG_CHANNEL_ID = "keychain_companion_channel"
        private const val FG_NOTIF_ID = 4210
        @Volatile private var instance: KeychainCompanionService? = null

        fun triggerWeatherSync() {
            instance?.let { svc -> svc.serviceScope.launch { svc.syncWeatherNow() } }
        }

        fun refreshLyricsNow() {
            instance?.let { svc -> svc.serviceScope.launch { svc.pushActiveMediaSnapshot(forceLyrics = true) } }
        }
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var mediaSessionManager: MediaSessionManager? = null
    private val activeCallbacks = HashMap<MediaController, MediaController.Callback>()
    private var weatherJob: Job? = null
    private var lyricsJob: Job? = null
    private var alarmTickerJob: Job? = null

    @Volatile private var lastTrackKey = ""
    @Volatile private var lastPushedNotifKey: String? = null

    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
        attachMediaControllers(controllers ?: emptyList())
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
        KeychainBleManager.init(this)
        KeychainBleManager.setOnConnectedHook {
            serviceScope.launch {
                syncWeatherNow()
                pushActiveMediaSnapshot(forceLyrics = true)
            }
        }
        startCompanionForeground()
        startAlarmTicker()
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        KeychainBleManager.autoReconnectIfSaved()
        startMediaWatcher()
        startWeatherLoop()
    }

    override fun onListenerDisconnected() {
        clearMediaControllers()
        weatherJob?.cancel()
        super.onListenerDisconnected()
    }

    override fun onDestroy() {
        clearMediaControllers()
        weatherJob?.cancel()
        lyricsJob?.cancel()
        alarmTickerJob?.cancel()
        serviceScope.cancel()
        if (instance === this) instance = null
        super.onDestroy()
    }

    private fun startAlarmTicker() {
        alarmTickerJob?.cancel()
        alarmTickerJob = serviceScope.launch {
            while (isActive) {
                PhoneAlarmPlayer.checkScheduledAlarms(this@KeychainCompanionService)
                delay(1000L)
            }
        }
    }

    private fun startCompanionForeground() {
        try {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val ch = NotificationChannel(
                FG_CHANNEL_ID,
                "Keychain Connection",
                NotificationManager.IMPORTANCE_MIN
            ).apply {
                description = "Keeps your Dual OLED keychain synced in the background"
                setShowBadge(false)
            }
            nm.createNotificationChannel(ch)

            val launchIntent = PendingIntent.getActivity(
                this, 0,
                Intent(this, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )

            val notif = Notification.Builder(this, FG_CHANNEL_ID)
                .setContentTitle("Keychain Studio")
                .setContentText("Background Bluetooth sync active")
                .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
                .setContentIntent(launchIntent)
                .setOngoing(true)
                .build()

            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(FG_NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
            } else {
                startForeground(FG_NOTIF_ID, notif)
            }
        } catch (_: Exception) {}
    }

    private fun startMediaWatcher() {
        try {
            val msm = getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager ?: return
            mediaSessionManager = msm
            val comp = ComponentName(this, KeychainCompanionService::class.java)
            msm.removeOnActiveSessionsChangedListener(sessionsListener)
            msm.addOnActiveSessionsChangedListener(sessionsListener, comp)
            attachMediaControllers(msm.getActiveSessions(comp))
        } catch (_: Exception) {}
    }

    private fun clearMediaControllers() {
        activeCallbacks.forEach { (ctrl, cb) ->
            try { ctrl.unregisterCallback(cb) } catch (_: Exception) {}
        }
        activeCallbacks.clear()
        try { mediaSessionManager?.removeOnActiveSessionsChangedListener(sessionsListener) } catch (_: Exception) {}
    }

    private fun attachMediaControllers(controllers: List<MediaController>) {
        val currentSet = controllers.toSet()
        val iter = activeCallbacks.entries.iterator()
        while (iter.hasNext()) {
            val (ctrl, cb) = iter.next()
            if (ctrl !in currentSet) {
                try { ctrl.unregisterCallback(cb) } catch (_: Exception) {}
                iter.remove()
            }
        }
        for (ctrl in controllers) {
            if (ctrl in activeCallbacks) continue
            val cb = object : MediaController.Callback() {
                override fun onMetadataChanged(metadata: MediaMetadata?) {
                    pushActiveMediaSnapshot(forceLyrics = false)
                }
                override fun onPlaybackStateChanged(state: PlaybackState?) {
                    pushActiveMediaSnapshot(forceLyrics = false)
                }
            }
            try {
                ctrl.registerCallback(cb)
                activeCallbacks[ctrl] = cb
            } catch (_: Exception) {}
        }
        pushActiveMediaSnapshot(forceLyrics = false)
    }

    private fun pickBestController(): MediaController? {
        val ctrls = activeCallbacks.keys.toList()
        if (ctrls.isEmpty()) return null
        return ctrls.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
            ?: ctrls.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PAUSED }
            ?: ctrls.firstOrNull { it.metadata != null }
    }

    private fun computeLivePositionMs(pb: PlaybackState): Long {
        val base = pb.position.coerceAtLeast(0L)
        if (pb.state != PlaybackState.STATE_PLAYING) return base
        val dt = (SystemClock.elapsedRealtime() - pb.lastPositionUpdateTime).coerceAtLeast(0L)
        val speed = if (pb.playbackSpeed > 0f) pb.playbackSpeed else 1f
        return base + (dt * speed).toLong()
    }

    fun pushActiveMediaSnapshot(forceLyrics: Boolean) {
        val ctrl = pickBestController()
        if (ctrl == null) {
            lastTrackKey = ""
            KeychainBleManager.pushMedia(0, 0L, 180_000L, false, "", "")
            return
        }
        val meta = ctrl.metadata
        val pb = ctrl.playbackState
        val title = meta?.getString(MediaMetadata.METADATA_KEY_TITLE)?.trim().orEmpty()
        val artist = (meta?.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: meta?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)).orEmpty().trim()
        val durMs = (meta?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 180_000L).coerceAtLeast(15_000L)
        val stateCode = when (pb?.state) {
            PlaybackState.STATE_PLAYING -> 1
            PlaybackState.STATE_PAUSED, PlaybackState.STATE_BUFFERING -> 2
            else -> 0
        }
        val posMs = if (pb != null) computeLivePositionMs(pb) else 0L

        if (stateCode == 0 || title.isEmpty()) {
            lastTrackKey = ""
            KeychainBleManager.pushMedia(0, 0L, durMs, false, "", "")
            return
        }

        val trackKey = "${title.lowercase(Locale.US)}||${artist.lowercase(Locale.US)}"
        val isNewSong = (trackKey != lastTrackKey) || forceLyrics
        if (isNewSong) lastTrackKey = trackKey

        // Stage 1: Instant Track Push
        KeychainBleManager.pushMedia(
            state = stateCode,
            posMs = posMs,
            durMs = durMs,
            expectLyrics = isNewSong && stateCode == 1,
            title = title,
            artist = artist
        )

        // Stage 2: Fetch / Cache / Translate Lyrics -> Chunked BLE push
        if (isNewSong) {
            lyricsJob?.cancel()
            lyricsJob = serviceScope.launch {
                val mode = KeychainPrefs.getLyricMode(this@KeychainCompanionService)
                val fetched = fetchOrLoadCachedLyrics(title, artist, durMs)
                if (lastTrackKey != trackKey) return@launch
                if (fetched != null) {
                    val processed = LyricTranslator.processLyricsForOled(
                        this@KeychainCompanionService,
                        fetched.first,
                        mode
                    )
                    if (lastTrackKey != trackKey) return@launch
                    if (processed.isNotBlank()) {
                        KeychainBleManager.pushLyricsChunked(processed, fetched.second)
                        // Re-lock exact timestamp right after lyrics arrive
                        val curPb = ctrl.playbackState
                        if (curPb != null) {
                            val st2 = if (curPb.state == PlaybackState.STATE_PLAYING) 1 else 2
                            KeychainBleManager.pushMedia(st2, computeLivePositionMs(curPb), durMs, false, title, artist)
                        }
                        return@launch
                    }
                }
                KeychainBleManager.clearLyrics()
            }
        }
    }

    private fun fetchOrLoadCachedLyrics(title: String, artist: String, durMs: Long): Pair<String, Boolean>? {
        val cacheDir = File(filesDir, "lrc_cache").apply { mkdirs() }
        val key = "${artist.lowercase(Locale.US)}|${title.lowercase(Locale.US)}"
        val hash = MessageDigest.getInstance("SHA-1")
            .digest(key.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        val cacheFile = File(cacheDir, "$hash.json")
        if (cacheFile.isFile) {
            try {
                val o = JSONObject(cacheFile.readText(Charsets.UTF_8))
                val lrc = o.optString("lrc", "")
                val synced = o.optBoolean("synced", false)
                if (lrc.isNotBlank()) return lrc to synced
            } catch (_: Exception) {}
        }

        val fetched = queryLrcLib(title, artist, durMs / 1000L)
        if (fetched != null) {
            runCatching {
                val o = JSONObject().apply {
                    put("lrc", fetched.first)
                    put("synced", fetched.second)
                }
                cacheFile.writeText(o.toString(), Charsets.UTF_8)
            }
        }
        return fetched
    }

    private fun queryLrcLib(title: String, artist: String, durSec: Long): Pair<String, Boolean>? {
        fun httpGet(urlStr: String): String? = try {
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                connectTimeout = 5000
                readTimeout = 6000
                setRequestProperty("User-Agent", "KeychainStudio/1.5.0 (https://sacbuilds.app)")
            }
            if (conn.responseCode == 200) conn.inputStream.bufferedReader().use { it.readText() } else null
        } catch (_: Exception) { null }

        val cleanTitle = title.replace(Regex("\\s*[(\\[].*?(feat|ft\\.|remix|official|video|audio|lyrics).*?[)\\]]", RegexOption.IGNORE_CASE), "").trim()
        val encT = URLEncoder.encode(cleanTitle.ifEmpty { title }, "UTF-8")
        val encA = URLEncoder.encode(artist, "UTF-8")

        val exact = httpGet("https://lrclib.net/api/get?artist_name=$encA&track_name=$encT&duration=$durSec")
        if (exact != null) {
            try {
                val o = JSONObject(exact)
                val synced = o.optString("syncedLyrics", "").trim()
                if (synced.isNotEmpty()) return synced to true
                val plain = o.optString("plainLyrics", "").trim()
                if (plain.isNotEmpty()) return plain to false
            } catch (_: Exception) {}
        }

        val q = URLEncoder.encode("$artist ${cleanTitle.ifEmpty { title }}".trim(), "UTF-8")
        val search = httpGet("https://lrclib.net/api/search?q=$q") ?: return null
        return try {
            val arr = JSONArray(search)
            var plainFallback: String? = null
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val s = o.optString("syncedLyrics", "").trim()
                if (s.isNotEmpty()) return s to true
                if (plainFallback == null) {
                    val p = o.optString("plainLyrics", "").trim()
                    if (p.isNotEmpty()) plainFallback = p
                }
            }
            if (plainFallback != null) plainFallback to false else null
        } catch (_: Exception) { null }
    }

    // =========================================================================
    //  Notifications Mirroring + Privacy Guard + Auto-Dismiss
    // =========================================================================
    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        if (sbn.packageName == packageName) return
        val notif = sbn.notification ?: return
        if ((notif.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return
        if ((notif.flags and Notification.FLAG_ONGOING_EVENT) != 0) return

        val allowed = KeychainPrefs.getAllowedApps(this)
        if (sbn.packageName !in allowed) return

        if (KeychainPrefs.isQuietWhenUnlocked(this)) {
            val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
            if (pm?.isInteractive == true) return
        }

        val extras = notif.extras
        val title = extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val text = (extras?.getCharSequence(Notification.EXTRA_BIG_TEXT)
            ?: extras?.getCharSequence(Notification.EXTRA_TEXT))?.toString()?.trim().orEmpty()
        if (title.isEmpty() && text.isEmpty()) return

        if (KeychainPrefs.isOtpGuardEnabled(this) &&
            NotificationPrivacyFilter.isSensitive(sbn.packageName, title, text)
        ) {
            return
        }

        val appLabel = try {
            val ai = packageManager.getApplicationInfo(sbn.packageName, 0)
            packageManager.getApplicationLabel(ai).toString()
        } catch (_: Exception) {
            sbn.packageName.substringAfterLast('.')
        }

        lastPushedNotifKey = sbn.key
        KeychainBleManager.pushNotification(
            app = appLabel,
            title = title.ifEmpty { appLabel },
            msg = text.ifEmpty { title },
            sec = 12,
            pin = false
        )
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn != null && sbn.key == lastPushedNotifKey) {
            lastPushedNotifKey = null
            KeychainBleManager.dismissNotification()
        }
    }

    // =========================================================================
    //  Open-Meteo Weather Sync (Zero API Key)
    // =========================================================================
    private fun startWeatherLoop() {
        weatherJob?.cancel()
        weatherJob = serviceScope.launch {
            while (isActive) {
                if (KeychainBleManager.connectionState.value == ConnectionState.CONNECTED) {
                    syncWeatherNow()
                }
                delay(30 * 60_000L)
            }
        }
    }

    private fun wmoToOwm(wmo: Int): Int = when {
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

    private fun syncWeatherNow() {
        if (KeychainBleManager.connectionState.value != ConnectionState.CONNECTED) return
        val city = KeychainPrefs.getWeatherCity(this)
        try {
            val q = URLEncoder.encode(city, "UTF-8")
            val geoJson = URL("https://geocoding-api.open-meteo.com/v1/search?name=$q&count=1")
                .readText(Charsets.UTF_8)
            val results = JSONObject(geoJson).optJSONArray("results") ?: return
            if (results.length() == 0) return
            val loc = results.getJSONObject(0)
            val lat = loc.getDouble("latitude")
            val lon = loc.getDouble("longitude")
            val locName = toOledAscii(loc.optString("name", city)).take(16)

            val wxJson = URL(
                "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
                    "&current=temperature_2m,relative_humidity_2m,apparent_temperature,weather_code"
            ).readText(Charsets.UTF_8)
            val cur = JSONObject(wxJson).getJSONObject("current")
            val temp = cur.getDouble("temperature_2m")
            val feels = cur.getDouble("apparent_temperature")
            val hum = cur.getInt("relative_humidity_2m")
            val owm = wmoToOwm(cur.getInt("weather_code"))

            val cmd = String.format(Locale.US, "WX,%.1f,%.1f,%d,%d|%s", temp, feels, hum, owm, locName)
            KeychainBleManager.sendCommand(cmd, reliable = true)
        } catch (_: Exception) {}
    }
}
