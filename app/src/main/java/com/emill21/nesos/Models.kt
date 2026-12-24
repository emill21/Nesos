package com.emill21.nesos

import android.app.PendingIntent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import kotlin.math.max
import kotlin.math.min

data class MediaInfo(
    val title: String,
    val artist: String,
    val art: Bitmap?,
    val accent: Int,
    val playing: Boolean,
    val duration: Long,
    val position: Long,
    val positionTime: Long,
    val speed: Float,
    val pkg: String,
    val appIcon: Bitmap? = null,
    val appName: String = "",
    /** A tiny copy of the art; stretched smoothly it makes a soft, blurred backdrop. */
    val blur: Bitmap? = null,
    /** Songs coming up next, if the app shares its queue. */
    val queue: List<QueueEntry> = emptyList(),
    /** Extra buttons the app offers (like, shuffle, repeat…). */
    val customActions: List<MediaAction> = emptyList(),
) {
    fun currentPosition(): Long {
        val p = if (!playing) position
        else position + ((SystemClock.elapsedRealtime() - positionTime) * speed).toLong()
        return if (duration > 0) p.coerceIn(0, duration) else max(0, p)
    }
}

data class LiveAction(val title: String, val intent: PendingIntent)

/** A button a music app offers on top of play/pause (like, shuffle, repeat, …). */
data class MediaAction(val action: String, val name: String, val icon: Bitmap?)

/** The volume pill: which stream and where it is. */

data class QueueEntry(
    val id: Long,
    val title: String,
    val subtitle: String,
    val icon: Bitmap?,
)

data class NotifInfo(
    val key: String,
    val pkg: String,
    val appName: String,
    val title: String,
    val text: String,
    val icon: Bitmap?,
    val appIcon: Bitmap?,
    val iconIsAvatar: Boolean,
    val intent: PendingIntent?,
    /** The notification's buttons (Reply, Mark as read, …). */
    val actions: List<NotifAction> = emptyList(),
    /** A colour picked from the app's icon, for the card's tint and buttons. */
    val accent: Int = android.graphics.Color.WHITE,
    val postedAt: Long = System.currentTimeMillis(),
)

data class NotifAction(val title: String, val intent: PendingIntent, val remoteInput: android.app.RemoteInput?)

enum class AlertKind {
    CHARGING, UNPLUGGED, LOW_BATTERY, FULL, RINGER, DND, TORCH, NETWORK, HEADSET, BLUETOOTH, UNLOCK, RAIN,
    SAVER, WIFI, HOTSPOT, VPN, AIRPLANE, LOCATION, BRIGHTNESS, THEME, ROTATE, USB, NOTE, SCREEN_TIME,
}

/** Everything the charging card shows. Null fields mean the phone didn't report them. */
data class BatteryDetails(
    val level: Int,
    val charging: Boolean,
    val full: Boolean,
    val source: String,
    val currentMa: Int?,
    val watts: Float?,
    val voltage: Float?,
    val tempC: Float?,
    val health: String,
    val timeToFullMs: Long,
    val cycles: Int,
)

/** An ongoing timer, stopwatch, call, recording or download shown as a pill. */
data class LiveActivity(
    val key: String,
    val pkg: String,
    val appName: String,
    val title: String,
    val icon: android.graphics.Bitmap?,
    val base: Long,
    val countDown: Boolean,
    val isTimer: Boolean,
    val isCall: Boolean,
    val progress: Int,
    val progressMax: Int,
    val indeterminate: Boolean,
    val intent: PendingIntent?,
    /** Paused timers: the time to show, frozen. -1 when running. */
    val frozenMs: Long = -1L,
    /** True when the app didn't say how much time is left; we show its title instead. */
    val timeUnknown: Boolean = false,
    /** Google Maps turn-by-turn: title = distance, subtitle = the instruction. */
    val isNav: Boolean = false,
    /** Screen recording in progress. */
    val isRecord: Boolean = false,
    /** Everything else the notification says, like "12 MB / 80 MB". */
    val detail: String = "",
    /** The notification's flat icon, used as a stencil so it can take the pill's color. */
    val mono: android.graphics.Bitmap? = null,
    /** A call that is ringing and not answered yet. */
    val incoming: Boolean = false,
    val subtitle: String = "",
    /** Buttons the app put on its notification (Hang up, Speaker, Stop…). */
    val actions: List<LiveAction> = emptyList(),
    /** Countdowns longer than a day show days and hours. */
    val longCountdown: Boolean = false,
    /** Overrides the pill's colour (0 = pick from the kind). */
    val color: Int = 0,
    /** A drawn icon (see [Glyphs]) used when there's no app icon. */
    val glyph: String = "",
    /** What tapping the pill does, for Nesos's own pills (flashlight, voice note…). */
    val onTap: (() -> Unit)? = null,
    /** The setting this pill belongs to (its switch's key), for per-item styles. */
    val item: String = "",
) {
    /** What the timer reads right now, or null when unknown. */
    fun timerText(): String? {
        if (!isTimer || timeUnknown) return null
        if (frozenMs >= 0) return formatTime(frozenMs)
        val now = System.currentTimeMillis()
        val ms = if (countDown) base - now else now - base
        if (longCountdown && ms >= 86_400_000L) {
            val d = ms / 86_400_000L
            val h = (ms % 86_400_000L) / 3_600_000L
            return "${d}d ${h}h"
        }
        return (if (ms < 0) "-" else "") + formatTime(kotlin.math.abs(ms))
    }
}

data class AlertInfo(
    val kind: AlertKind,
    val label: String,
    val value: String,
    val color: Int,
    /** Something turned off: the icon gets a slash through it. */
    val off: Boolean = false,
    /** The setting this alert belongs to (its switch's key), for per-item styles. */
    val item: String = "",
    /** A drawn icon chosen for this item, replacing the built-in one. */
    val glyph: String = "",
    /** What tapping it does, instead of just putting it away. */
    val onTap: (() -> Unit)? = null,
)

/** Hands events from the notification listener to the island (both run in the same process). */
object IslandBus {
    private val main = Handler(Looper.getMainLooper())
    var onNotification: ((NotifInfo) -> Unit)? = null
    var onListenerConnected: (() -> Unit)? = null
    var onLive: ((LiveActivity) -> Unit)? = null
    var onLiveRemoved: ((String) -> Unit)? = null

    fun postLive(a: LiveActivity) {
        main.post { onLive?.invoke(a) }
    }

    /** Set by the notification listener: reads one tucked-away notification again. */
    var onRefresh: ((String) -> Unit)? = null

    fun refresh(key: String) {
        main.post { onRefresh?.invoke(key) }
    }

    fun liveRemoved(key: String) {
        main.post { onLiveRemoved?.invoke(key) }
    }

    fun postNotification(n: NotifInfo) {
        main.post { onNotification?.invoke(n) }
    }

    fun listenerConnected() {
        main.post { onListenerConnected?.invoke() }
    }
}

/** Draws any drawable into a square bitmap, center-cropping photos so they don't stretch. */
fun Drawable.toSquareBitmap(size: Int): Bitmap {
    val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(out)
    if (this is BitmapDrawable && bitmap != null) {
        val src = bitmap
        val s = min(src.width, src.height)
        val l = (src.width - s) / 2
        val t = (src.height - s) / 2
        canvas.drawBitmap(src, Rect(l, t, l + s, t + s), Rect(0, 0, size, size), null)
    } else {
        setBounds(0, 0, size, size)
        draw(canvas)
    }
    return out
}

fun Bitmap.squareScaled(size: Int): Bitmap {
    val s = min(width, height)
    if (s <= 0) return this
    val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val l = (width - s) / 2
    val t = (height - s) / 2
    val paint = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)
    Canvas(out).drawBitmap(this, Rect(l, t, l + s, t + s), Rect(0, 0, size, size), paint)
    return out
}

/** Picks the most vivid colour in a picture so the island's waveform matches the album art. */
fun accentFrom(bmp: Bitmap?): Int {
    if (bmp == null) return Color.WHITE
    val small = Bitmap.createScaledBitmap(bmp, 24, 24, true)
    val hsv = FloatArray(3)
    var best = Color.WHITE
    var bestScore = 0.12f
    for (y in 0 until small.height) for (x in 0 until small.width) {
        val c = small.getPixel(x, y)
        Color.colorToHSV(c, hsv)
        val score = hsv[1] * hsv[2]
        if (hsv[2] > 0.25f && score > bestScore) {
            bestScore = score
            best = c
        }
    }
    if (best == Color.WHITE) return Color.WHITE
    Color.colorToHSV(best, hsv)
    hsv[1] = min(1f, hsv[1] * 1.1f)
    hsv[2] = max(hsv[2], 0.85f)
    return Color.HSVToColor(hsv)
}

fun formatTime(ms: Long): String {
    val total = max(0L, ms / 1000)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}
