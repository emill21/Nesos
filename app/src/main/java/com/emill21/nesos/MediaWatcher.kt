package com.emill21.nesos

import android.app.ActivityOptions
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock

/** Follows whatever app is playing music/video and exposes simple controls for it. */
class MediaWatcher(
    private val ctx: Context,
    private val onChange: (MediaInfo?) -> Unit,
) {
    private val msm = ctx.getSystemService(MediaSessionManager::class.java)
    private val component = ComponentName(ctx, NotifListener::class.java)
    private val handler = Handler(Looper.getMainLooper())

    private var controllers: List<MediaController> = emptyList()
    private var active: MediaController? = null
    private var started = false

    private var lastRawArt: Bitmap? = null
    private var art: Bitmap? = null
    private var accent: Int = Color.WHITE
    private var blur: Bitmap? = null
    private val queueIcons = HashMap<String, Bitmap?>()
    private val actionIcons = HashMap<String, Bitmap?>()

    private fun readActions(c: MediaController, st: PlaybackState?): List<MediaAction> {
        val list = st?.customActions ?: return emptyList()
        val res = try {
            ctx.packageManager.getResourcesForApplication(c.packageName)
        } catch (_: Exception) {
            null
        }
        val size = (ctx.resources.displayMetrics.density * 28).toInt()
        return list.take(4).map { a ->
            val k = c.packageName + "/" + a.icon
            val icon = actionIcons.getOrPut(k) {
                try {
                    res?.getDrawable(a.icon, null)?.toSquareBitmap(size)
                } catch (_: Exception) {
                    null
                }
            }
            MediaAction(a.action, a.name?.toString() ?: "", icon)
        }
    }

    fun sendAction(action: String) {
        active?.transportControls?.sendCustomAction(action, null)
    }

    // Covers that apps share as links (content:// or https) are fetched in the background.
    private val loader = java.util.concurrent.Executors.newFixedThreadPool(2)
    private val loading = HashSet<String>()
    private val failed = HashMap<String, Long>()
    private val uriCache = android.util.LruCache<String, Bitmap>(48)

    private fun coverFromUri(uri: android.net.Uri?, size: Int): Bitmap? {
        if (uri == null) return null
        val key = uri.toString() + "@" + size
        uriCache.get(key)?.let { return it }
        // A link that just failed isn't asked for again at every play and pause.
        if (SystemClock.elapsedRealtime() < (failed[key] ?: 0L)) return null
        if (!loading.add(key)) return null
        loader.execute {
            val bmp = try {
                decode(uri, size)?.squareScaled(size)
            } catch (_: Throwable) {
                null
            }
            handler.post {
                loading.remove(key)
                if (bmp != null) {
                    uriCache.put(key, bmp)
                    failed.remove(key)
                    refresh()
                } else {
                    if (failed.size > 100) failed.clear()
                    failed[key] = SystemClock.elapsedRealtime() + 60_000L
                }
            }
        }
        return null
    }

    private fun open(uri: android.net.Uri): java.io.InputStream? = when (uri.scheme) {
        "http", "https" -> {
            val conn = java.net.URL(uri.toString()).openConnection()
            conn.connectTimeout = 5000
            conn.readTimeout = 5000
            conn.getInputStream()
        }
        else -> ctx.contentResolver.openInputStream(uri)
    }

    private fun decode(uri: android.net.Uri, size: Int): Bitmap? {
        val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= size && bounds.outHeight / (sample * 2) >= size) sample *= 2
        val opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }
        return open(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, opts) }
    }
    private var iconPkg: String? = null
    private var appIcon: Bitmap? = null
    private var appName: String = ""

    private val callback = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) = refresh()
        override fun onMetadataChanged(metadata: MediaMetadata?) = refresh()
        override fun onSessionDestroyed() = refresh()
        override fun onQueueChanged(queue: MutableList<MediaSession.QueueItem>?) = refresh()
    }

    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { list ->
        setControllers(list ?: emptyList())
    }

    fun start() {
        if (started) return
        try {
            msm.addOnActiveSessionsChangedListener(sessionsListener, component, handler)
            setControllers(msm.getActiveSessions(component))
            started = true
        } catch (_: SecurityException) {
            // Notification access not granted yet; we'll retry when the listener connects.
        }
    }

    fun shutdown() {
        stop()
        loader.shutdownNow()
    }

    fun stop() {
        try {
            msm.removeOnActiveSessionsChangedListener(sessionsListener)
        } catch (_: Exception) {
        }
        controllers.forEach { runCatching { it.unregisterCallback(callback) } }
        controllers = emptyList()
        active = null
        started = false
    }

    private fun setControllers(list: List<MediaController>) {
        controllers.forEach { runCatching { it.unregisterCallback(callback) } }
        controllers = list
        list.forEach { runCatching { it.registerCallback(callback, handler) } }
        refresh()
    }

    private fun stateOf(c: MediaController): Int = c.playbackState?.state ?: PlaybackState.STATE_NONE

    private fun refresh() {
        val playing = controllers.firstOrNull { stateOf(it) == PlaybackState.STATE_PLAYING }
        val keep = active?.let { a -> controllers.firstOrNull { it.sessionToken == a.sessionToken } }
        val c = playing
            ?: keep?.takeIf { stateOf(it) != PlaybackState.STATE_NONE && stateOf(it) != PlaybackState.STATE_STOPPED }
            ?: controllers.firstOrNull {
                stateOf(it) == PlaybackState.STATE_PAUSED || stateOf(it) == PlaybackState.STATE_BUFFERING
            }
        active = c
        if (c == null) {
            onChange(null)
            return
        }
        val md = c.metadata
        val st = c.playbackState
        val title = md?.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?: md?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
            ?: ""
        if (title.isBlank()) {
            onChange(null)
            return
        }
        val artist = md?.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: md?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            ?: md?.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)
            ?: ""
        val rawArt = md?.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: md?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: md?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
            ?: coverFromUri(
                (md?.getString(MediaMetadata.METADATA_KEY_ART_URI)
                    ?: md?.getString(MediaMetadata.METADATA_KEY_ALBUM_ART_URI)
                    ?: md?.getString(MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI))?.let { android.net.Uri.parse(it) },
                320,
            )
        // Every update hands over a fresh copy of the same cover, so compare the pictures themselves.
        if (rawArt !== lastRawArt && !(rawArt != null && lastRawArt?.sameAs(rawArt) == true)) {
            lastRawArt = rawArt
            art = try {
                rawArt?.squareScaled(192)
            } catch (_: Exception) {
                null
            }
            accent = accentFrom(art)
            blur = try {
                art?.let { Bitmap.createScaledBitmap(it, 6, 6, true) }
            } catch (_: Exception) {
                null
            }
        }
        if (c.packageName != iconPkg) {
            iconPkg = c.packageName
            val pm = ctx.packageManager
            appIcon = try {
                pm.getApplicationIcon(c.packageName).toSquareBitmap((ctx.resources.displayMetrics.density * 40).toInt())
            } catch (_: Exception) {
                null
            }
            appName = try {
                pm.getApplicationLabel(pm.getApplicationInfo(c.packageName, 0)).toString()
            } catch (_: Exception) {
                ""
            }
        }
        onChange(
            MediaInfo(
                title = title,
                artist = artist,
                art = art,
                accent = accent,
                playing = st?.state == PlaybackState.STATE_PLAYING,
                duration = md?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L,
                position = st?.position ?: 0L,
                positionTime = st?.lastPositionUpdateTime ?: 0L,
                speed = st?.playbackSpeed?.takeIf { it > 0f } ?: 1f,
                pkg = c.packageName,
                appIcon = appIcon,
                appName = appName,
                blur = blur,
                queue = readQueue(c, st),
                customActions = readActions(c, st),
            )
        )
    }

    private fun readQueue(c: MediaController, st: PlaybackState?): List<QueueEntry> {
        val q = try {
            c.queue
        } catch (_: Exception) {
            null
        } ?: return emptyList()
        if (q.isEmpty()) return emptyList()
        val activeId = st?.activeQueueItemId ?: -1L
        val idx = q.indexOfFirst { it.queueId == activeId }
        val upcoming = if (idx >= 0) q.drop(idx + 1) else q
        val size = (ctx.resources.displayMetrics.density * 44).toInt()
        val keep = HashSet<String>()
        val out = upcoming.take(8).map { item ->
            val d = item.description
            // Different apps, and new playlists, use the same numbers for other songs.
            val id = "${c.packageName}/${item.queueId}/${d.title}"
            keep.add(id)
            val icon = queueIcons[id] ?: (try {
                d.iconBitmap?.squareScaled(size)
            } catch (_: Exception) {
                null
            } ?: coverFromUri(d.iconUri, size))?.also { queueIcons[id] = it }
            QueueEntry(item.queueId, d.title?.toString() ?: "", d.subtitle?.toString() ?: "", icon)
        }
        queueIcons.keys.retainAll(keep)
        return out
    }

    fun skipTo(id: Long) {
        active?.transportControls?.skipToQueueItem(id)
    }

    fun playPause() {
        val c = active ?: return
        if (stateOf(c) == PlaybackState.STATE_PLAYING) c.transportControls.pause()
        else c.transportControls.play()
    }

    fun next() {
        active?.transportControls?.skipToNext()
    }

    fun previous() {
        active?.transportControls?.skipToPrevious()
    }

    fun seekTo(ms: Long) {
        active?.transportControls?.seekTo(ms)
    }

    fun openApp() {
        val c = active ?: return
        val pi = c.sessionActivity
        if (pi != null) {
            sendPendingIntent(ctx, pi)
        } else {
            ctx.packageManager.getLaunchIntentForPackage(c.packageName)?.let {
                it.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                runCatching { ctx.startActivity(it) }
            }
        }
    }
}

/** Opens a notification's / player's target, allowing the launch from our overlay. */
fun sendPendingIntent(ctx: Context, pi: android.app.PendingIntent) {
    try {
        if (Build.VERSION.SDK_INT >= 34) {
            val opts = ActivityOptions.makeBasic()
            @Suppress("DEPRECATION")
            opts.setPendingIntentBackgroundActivityStartMode(
                ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
            )
            pi.send(ctx, 0, null, null, null, null, opts.toBundle())
        } else {
            pi.send()
        }
    } catch (_: Exception) {
    }
}
