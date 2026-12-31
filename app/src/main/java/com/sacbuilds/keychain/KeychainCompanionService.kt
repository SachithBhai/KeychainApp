package com.sacbuilds.keychain

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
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
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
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
import java.net.URLEncoder

/**
 * OS-managed companion service that completely replaces Automate:
 *  1. Reads ALL music players via MediaSessionManager -> instant song title (<25ms)
 *     + offline-cached / fast LRCLIB synced lyrics + exact millisecond Play/Pause/Seek.
 *  2. Mirrors selected app notifications -> OTP/Banking Guard + summary filter + auto-dismiss.
 *  3. Maintains silent BLE auto-reconnect + deduplicated periodic weather refresh.
 */
class KeychainCompanionService : NotificationListenerService() {

    companion object {
        private const val TAG = "KeychainSvc"
        private const val CHANNEL_ID = "keychain_ble_sync"
        private const val NOTIF_ID = 4201
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var prefs: KeychainPrefs
    private var mediaSessionMgr: MediaSessionManager? = null
    private var activeController: MediaController? = null

    private var lastTrackKey = ""
    private var lastPushedPlayState = -1
    private var lastPushedPosMs = -1L
    private var lastPushTimeMs = 0L
    private var lyricFetchJob: Job? = null
    private var weatherLoopJob: Job? = null
    private var connObserveJob: Job? = null
    private var lastMirroredNotifKey: String? = null

    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
        attachBestMediaController(controllers)
    }

    private val mediaCallback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) {
            pushCurrentMedia(forceLyrics = false)
        }

        override fun onPlaybackStateChanged(state: PlaybackState?) {
            pushCurrentMedia(forceLyrics = false)
        }
    }

    override fun onCreate() {
        super.onCreate()
        prefs = KeychainPrefs(this)
        KeychainBleManager.init(this)
        promoteForegroundIfAllowed()
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        Log.d(TAG, "NotificationListener connected!")
        KeychainBleManager.log("Background Music & Notification Sync ACTIVE")
        promoteForegroundIfAllowed()
        startMediaSessionMonitor()
        KeychainBleManager.autoReconnectIfSaved()

        // Cancel any previous loops on service rebind so duplicates never accumulate
        weatherLoopJob?.cancel()
        weatherLoopJob = scope.launch {
            while (isActive) {
                delay(30 * 60 * 1000L)
                if (KeychainBleManager.isConnected()) {
                    KeychainBleManager.syncWeather(prefs.weatherCity)
                }
            }
        }

        // Push currently playing track automatically the moment BLE finishes connecting
        connObserveJob?.cancel()
        connObserveJob = scope.launch {
            KeychainBleManager.connStatus.collect { st ->
                if (st == BleConnStatus.CONNECTED) {
                    delay(350) // Let SYNC/TIME settle first
                    lastTrackKey = ""
                    lastPushedPlayState = -1
                    pushCurrentMedia(forceLyrics = true)
                }
            }
        }
    }

    override fun onDestroy() {
        detachMediaController()
        try {
            mediaSessionMgr?.removeOnActiveSessionsChangedListener(sessionsListener)
        } catch (_: Exception) {
        }
        scope.cancel()
        super.onDestroy()
    }

    private fun promoteForegroundIfAllowed() {
        try {
            val nm = getSystemService(NotificationManager::class.java)
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val ch = NotificationChannel(
                    CHANNEL_ID,
                    "Keychain BLE Sync",
                    NotificationManager.IMPORTANCE_MIN
                ).apply {
                    description = "Keeps live lyrics & notifications synced with your Keychain"
                    setShowBadge(false)
                }
                nm.createNotificationChannel(ch)
            }

            val openIntent = PendingIntent.getActivity(
                this, 0,
                Intent(this, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE
            )
            val notif = NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
                .setContentTitle("Keychain Studio Active")
                .setContentText("Syncing live lyrics & notifications over BLE")
                .setOngoing(true)
                .setPriority(NotificationCompat.PRIORITY_MIN)
                .setContentIntent(openIntent)
                .build()

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val hasBt = ContextCompat.checkSelfPermission(
                    this, Manifest.permission.BLUETOOTH_CONNECT
                ) == PackageManager.PERMISSION_GRANTED
                if (hasBt) {
                    startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
                }
            } else {
                startForeground(NOTIF_ID, notif)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Foreground promotion skipped: ${e.message}")
        }
    }

    // =========================================================================
    //  1. Universal Instant Music & Zero-Delay Lyrics (MediaSessionManager)
    // =========================================================================

    private fun startMediaSessionMonitor() {
        try {
            mediaSessionMgr = getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
            val comp = ComponentName(this, KeychainCompanionService::class.java)
            try { mediaSessionMgr?.removeOnActiveSessionsChangedListener(sessionsListener) } catch (_: Exception) {}
            mediaSessionMgr?.addOnActiveSessionsChangedListener(sessionsListener, comp)
            val initial = mediaSessionMgr?.getActiveSessions(comp)
            attachBestMediaController(initial)
        } catch (e: SecurityException) {
            Log.w(TAG, "MediaSession permission pending: ${e.message}")
        } catch (e: Exception) {
            Log.w(TAG, "MediaSession init error: ${e.message}")
        }
    }

    private fun detachMediaController() {
        try {
            activeController?.unregisterCallback(mediaCallback)
        } catch (_: Exception) {
        }
        activeController = null
    }

    private fun attachBestMediaController(controllers: List<MediaController>?) {
        if (controllers.isNullOrEmpty()) {
            detachMediaController()
            if (lastPushedPlayState == 1) {
                lastPushedPlayState = 0
                KeychainBleManager.pushMediaState(0, 0, 180_000, false, "", "")
            }
            return
        }
        // Prefer whichever player is currently PLAYING, otherwise first active session
        val best = controllers.firstOrNull {
            it.playbackState?.state == PlaybackState.STATE_PLAYING
        } ?: controllers.first()

        if (activeController?.sessionToken == best.sessionToken) return
        detachMediaController()
        activeController = best
        best.registerCallback(mediaCallback)
        pushCurrentMedia(forceLyrics = true)
    }

    private fun computeLivePositionMs(pb: PlaybackState): Long {
        if (pb.position == PlaybackState.PLAYBACK_POSITION_UNKNOWN) return 0L
        if (pb.state != PlaybackState.STATE_PLAYING) return pb.position.coerceAtLeast(0L)
        val delta = (SystemClock.elapsedRealtime() - pb.lastPositionUpdateTime).coerceAtLeast(0L)
        val speed = if (pb.playbackSpeed > 0f) pb.playbackSpeed else 1f
        return (pb.position + (delta * speed).toLong()).coerceAtLeast(0L)
    }

    private fun pushCurrentMedia(forceLyrics: Boolean) {
        val ctrl = activeController ?: return
        if (!KeychainBleManager.isConnected()) return

        val meta = ctrl.metadata
        val pb = ctrl.playbackState
        val title = meta?.getString(MediaMetadata.METADATA_KEY_TITLE)?.trim().orEmpty()
        val artist = (meta?.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: meta?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            ?: "").trim()
        val album = meta?.getString(MediaMetadata.METADATA_KEY_ALBUM)?.trim().orEmpty()
        val durMs = (meta?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L)
            .let { if (it > 10_000L) it else 180_000L }

        val playState = when (pb?.state) {
            PlaybackState.STATE_PLAYING, PlaybackState.STATE_BUFFERING -> 1
            PlaybackState.STATE_PAUSED -> 2
            else -> 0
        }

        if (playState == 0 || title.isBlank()) {
            if (lastPushedPlayState != 0) {
                lastPushedPlayState = 0
                lastTrackKey = ""
                KeychainBleManager.pushMediaState(0, 0, 180_000, false, "", "")
            }
            return
        }

        val posMs = pb?.let { computeLivePositionMs(it) } ?: 0L
        val trackKey = "$title|$artist"
        val isNewTrack = (trackKey != lastTrackKey) || forceLyrics
        val now = SystemClock.elapsedRealtime()

        val expectedPos = if (lastPushedPlayState == 1) lastPushedPosMs + (now - lastPushTimeMs) else lastPushedPosMs
        val seekDelta = kotlin.math.abs(posMs - expectedPos)
        if (!isNewTrack && playState == lastPushedPlayState && seekDelta < 1200L && (now - lastPushTimeMs) < 1500L) {
            return
        }

        lastTrackKey = trackKey
        lastPushedPlayState = playState
        lastPushedPosMs = posMs
        lastPushTimeMs = now

        if (!isNewTrack) {
            KeychainBleManager.pushMediaState(playState, posMs, durMs, false, title, artist)
            return
        }

        // Check offline cache first for true 0ms delay!
        val cached = prefs.getCachedLyrics(artist, title)
        if (cached != null) {
            KeychainBleManager.pushMediaState(playState, posMs, cached.durationMs, true, title, artist)
            KeychainBleManager.pushLyricsChunked(cached.text, cached.synced)
            val lockPos = ctrl.playbackState?.let { computeLivePositionMs(it) } ?: posMs
            KeychainBleManager.pushMediaState(playState, lockPos, cached.durationMs, false, title, artist)
            KeychainBleManager.log("0ms cached lyrics pushed: $title")
            return
        }

        // Stage 1: Push track title immediately (<25ms!)
        KeychainBleManager.pushMediaState(playState, posMs, durMs, true, title, artist)
        if (playState == 1) KeychainBleManager.log("Now Playing: $title - $artist")

        // Stage 2: Fetch LRCLIB on phone's fast network, cache forever, push & re-lock timestamp
        lyricFetchJob?.cancel()
        lyricFetchJob = scope.launch {
            val res = fetchLrclib(artist, title, album, durMs)
            if (trackKey != lastTrackKey) return@launch
            if (res != null) {
                prefs.saveCachedLyrics(artist, title, res.text, res.synced, res.durationMs)
                KeychainBleManager.pushLyricsChunked(res.text, res.synced)
                val lockPos = activeController?.playbackState?.let { computeLivePositionMs(it) } ?: posMs
                KeychainBleManager.pushMediaState(
                    lastPushedPlayState, lockPos, res.durationMs, false, title, artist
                )
                KeychainBleManager.log("LRCLIB pushed (${if (res.synced) "SYNCED" else "PLAIN"})")
            } else {
                KeychainBleManager.clearLyrics()
                KeychainBleManager.log("No LRCLIB lyrics for '$title'")
            }
        }
    }

    private fun fetchLrclib(artist: String, title: String, album: String, fallbackDurMs: Long): LyricResult? {
        val cleanArt = KeychainProtocol.cleanArtistName(artist)
        val cleanTit = KeychainProtocol.cleanTrackTitle(title)
        val encA = URLEncoder.encode(cleanArt, "UTF-8")
        val encT = URLEncoder.encode(cleanTit, "UTF-8")

        try {
            var url = "https://lrclib.net/api/get?artist_name=$encA&track_name=$encT"
            if (album.isNotBlank()) url += "&album_name=${URLEncoder.encode(album, "UTF-8")}"
            val obj = JSONObject(KeychainBleManager.httpGet(url))
            extractLyric(obj, fallbackDurMs)?.let { return it }
        } catch (_: Exception) {
        }

        try {
            val q = URLEncoder.encode("$cleanArt $cleanTit", "UTF-8")
            val arr = JSONArray(KeychainBleManager.httpGet("https://lrclib.net/api/search?q=$q"))
            var plainFallback: LyricResult? = null
            for (i in 0 until arr.length()) {
                val r = extractLyric(arr.getJSONObject(i), fallbackDurMs) ?: continue
                if (r.synced) return r
                if (plainFallback == null) plainFallback = r
            }
            return plainFallback
        } catch (_: Exception) {
        }
        return null
    }

    private fun extractLyric(obj: JSONObject, fallbackDurMs: Long): LyricResult? {
        val durSec = obj.optDouble("duration", 0.0)
        val durMs = if (durSec > 10.0) (durSec * 1000.0).toLong() else fallbackDurMs
        val synced = obj.optString("syncedLyrics", "").trim()
        if (synced.length > 10 && synced != "null") return LyricResult(synced, true, durMs, false)
        val plain = obj.optString("plainLyrics", "").trim()
        if (plain.length > 10 && plain != "null") return LyricResult(plain, false, durMs, false)
        return null
    }

    // =========================================================================
    //  2. Smart Notification Mirroring + OTP Guard + Auto-Dismiss
    // =========================================================================

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (!KeychainBleManager.isConnected()) return
        val pkg = sbn.packageName ?: return
        if (pkg == packageName) return

        val n = sbn.notification ?: return
        if ((n.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return
        if ((n.flags and Notification.FLAG_ONGOING_EVENT) != 0) return
        if (n.extras?.containsKey(Notification.EXTRA_MEDIA_SESSION) == true) return

        if (!prefs.isPackageAllowed(pkg)) return

        if (prefs.quietWhenScreenOn) {
            val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
            if (pm?.isInteractive == true) return
        }

        val extras = n.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val text = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
            ?: extras.getCharSequence(Notification.EXTRA_TEXT))?.toString()?.trim().orEmpty()
        if (title.isBlank() && text.isBlank()) return

        val appLabel = try {
            val ai = packageManager.getApplicationInfo(pkg, 0)
            packageManager.getApplicationLabel(ai).toString().uppercase()
        } catch (_: Exception) {
            pkg.substringAfterLast('.').uppercase()
        }

        // Privacy Guard: never display OTPs, 2FA codes, or banking PINs on the glowing OLED
        if (prefs.blockOtpAlerts && KeychainProtocol.containsSensitiveOtp(title, text)) {
            KeychainBleManager.log("OTP Guard blocked sensitive alert [$appLabel]")
            return
        }

        lastMirroredNotifKey = sbn.key
        KeychainBleManager.pushNotification(
            app = appLabel,
            title = title.ifBlank { appLabel },
            msg = text,
            sec = 12,
            pin = false
        )
        KeychainBleManager.log("Alert mirrored: [$appLabel]")
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        if (sbn.key == lastMirroredNotifKey && KeychainBleManager.isConnected()) {
            lastMirroredNotifKey = null
            KeychainBleManager.dismissNotification()
        }
    }
}
