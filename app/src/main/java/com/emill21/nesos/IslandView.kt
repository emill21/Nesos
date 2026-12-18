package com.emill21.nesos

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.CornerPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.text.TextPaint
import android.text.TextUtils
import android.util.TypedValue
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import android.view.animation.LinearInterpolator
import android.view.animation.OvershootInterpolator
import android.view.animation.PathInterpolator
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * The island itself: one black shape that morphs between idle, music, alerts,
 * notifications and the expanded player. Everything is drawn by hand on a Canvas.
 *
 * Smoothness notes:
 *  - The shape is always drawn at its absolute screen position (from getLocationOnScreen),
 *    so resizing the overlay window never makes it jump.
 *  - Width and height animate on slightly staggered curves, like the iPhone's island,
 *    with no overshoot unless "Bouncy" is switched on.
 *  - Old content fades and shrinks away while new content fades and grows in.
 */
@SuppressLint("ViewConstructor")
class IslandView(context: Context, private val host: Host) : View(context) {

    interface Host {
        fun setWindow(width: Int, height: Int, centerX: Int, touchable: Boolean)
        fun openSettings()
        fun media(): MediaWatcher?
    }

    private enum class Kind { HIDDEN, IDLE, BATTERY, MEDIA, ALERT, NOTIF, PLAYER }
    private enum class Btn { NONE, PREV, PLAY, NEXT }

    /** w/h/r/alpha = geometry; cw/ch = the size its content is laid out for. */
    private class Shape(
        val kind: Kind,
        val w: Float,
        val h: Float,
        val r: Float,
        val alpha: Float,
        val payload: Any?,
        val cw: Float = w,
        val ch: Float = h,
    )

    private val density = resources.displayMetrics.density
    private fun dp(v: Float) = v * density
    private var textScale = 1f
    private fun sp(v: Float) =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, resources.displayMetrics) * textScale

    private val main = Handler(Looper.getMainLooper())

    // ---- configuration ----
    private var screenW = 1080
    private var centerX = 540
    private var topY = 0f
    private var holeW = 0f
    private var landscape = false
    private var statusBarVisible = true
    private var lastCutout: Rect? = null

    // ---- settings ----
    private var enabled = true
    private var idleW = dp(96f)
    private var barH = dp(32f)
    private var musicExtra = dp(24f)
    private var edgeMargin = dp(10f)
    private var showMedia = true
    private var artInPill = true
    private var waveform = true
    private var waveAlbum = true
    private var playerTint = true
    private var chargePill = false
    private var hideIdle = false
    private var hideLandscape = true
    private var hideFullscreen = false
    private var hideLocked = false
    private var haptics = true
    private var hapticStrength = "light"
    private var privateOnLock = true
    private var showAppName = true
    private var bouncy = false
    private var speed = 1f
    private var tapMusic = "player"
    private var longPress = "settings"
    private var outline = "none"
    private var notifMs = 4000L
    private var playerMs = 10_000L
    private var lingerMs = 20_000L

    // ---- state ----
    private var media: MediaInfo? = null
    private var pausedAt = 0L
    private var transient: Any? = null
    private var expanded = false
    private var charging = false
    private var batteryLevel = -1
    private var locked = false

    private var from = Shape(Kind.HIDDEN, idleW, barH, barH / 2, 0f, null)
    private var to = from
    private var t = 1f
    private var growing = true
    private var animator: ValueAnimator? = null

    private var scrubbing = false
    private var scrubFrac = 0f
    private var pressed = Btn.NONE

    // Window bookkeeping (so we only resize when we must).
    private var winW = 0
    private var winH = 0
    private var winTouch = false

    // ---- paints ----
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val iconFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { pathEffect = CornerPathEffect(density * 2.5f) }
    private val tintPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val text = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val bold = Typeface.create("sans-serif", Typeface.BOLD)
    private val medium = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    private val regular = Typeface.create("sans-serif", Typeface.NORMAL)

    private val island = RectF()
    private val tmp = RectF()
    private val tmp2 = RectF()
    private val clip = Path()
    private val iconPath = Path()
    private val loc = IntArray(2)

    private var tintKey = ""
    private var tintShader: Shader? = null

    // Hit areas of the expanded player (filled while drawing).
    private val hitPrev = RectF()
    private val hitPlay = RectF()
    private val hitNext = RectF()
    private val hitBar = RectF()
    private val hitHeader = RectF()
    private var barX0 = 0f
    private var barX1 = 1f

    private val smoothEase = PathInterpolator(0.25f, 0.1f, 0.05f, 1f)
    private val bouncyEase = OvershootInterpolator(1.15f)

    private val clearTransient = Runnable {
        transient = null
        evaluate()
    }
    private val collapse = Runnable {
        if (scrubbing) {
            bumpCollapse()
        } else {
            expanded = false
            evaluate()
        }
    }
    private val recheck = Runnable { evaluate() }
    private val tick = Runnable { invalidate() }

    init {
        setOnApplyWindowInsetsListener { _, insets ->
            val visible = insets.isVisible(WindowInsets.Type.statusBars())
            if (visible != statusBarVisible) {
                statusBarVisible = visible
                evaluate()
            }
            insets
        }
    }

    // ================= public API =================

    fun configure(screenWidth: Int, cutout: Rect?, isLandscape: Boolean) {
        screenW = screenWidth
        landscape = isLandscape
        readPrefs(cutout)
        evaluate(force = true)
    }

    fun prefsChanged() {
        readPrefs(lastCutout)
        evaluate(force = true)
    }

    private fun readPrefs(cutout: Rect?) {
        lastCutout = cutout
        val c = context
        enabled = Prefs.bool(c, Prefs.ENABLED)
        showMedia = Prefs.bool(c, Prefs.MEDIA)
        artInPill = Prefs.bool(c, Prefs.ART_IN_PILL)
        waveform = Prefs.bool(c, Prefs.WAVEFORM)
        waveAlbum = Prefs.bool(c, Prefs.WAVE_ALBUM_COLOR)
        playerTint = Prefs.bool(c, Prefs.PLAYER_TINT)
        chargePill = Prefs.bool(c, Prefs.CHARGE_PILL)
        hideIdle = Prefs.bool(c, Prefs.HIDE_IDLE)
        hideLandscape = Prefs.bool(c, Prefs.HIDE_LANDSCAPE)
        hideFullscreen = Prefs.bool(c, Prefs.HIDE_FULLSCREEN)
        hideLocked = Prefs.bool(c, Prefs.HIDE_LOCKED)
        haptics = Prefs.bool(c, Prefs.HAPTICS)
        hapticStrength = Prefs.str(c, Prefs.HAPTIC_STRENGTH)
        privateOnLock = Prefs.bool(c, Prefs.PRIVATE_LOCK)
        showAppName = Prefs.bool(c, Prefs.NOTIF_APPNAME)
        bouncy = Prefs.bool(c, Prefs.BOUNCY)
        speed = Prefs.float(c, Prefs.ANIM_SPEED).coerceIn(0.3f, 3f)
        textScale = Prefs.float(c, Prefs.TEXT_SCALE).coerceIn(0.7f, 1.5f)
        tapMusic = Prefs.str(c, Prefs.TAP_MUSIC)
        longPress = Prefs.str(c, Prefs.LONG_PRESS)
        outline = Prefs.str(c, Prefs.OUTLINE)
        idleW = dp(Prefs.float(c, Prefs.WIDTH))
        barH = dp(Prefs.float(c, Prefs.HEIGHT))
        musicExtra = dp(Prefs.float(c, Prefs.MUSIC_EXTRA))
        edgeMargin = dp(Prefs.float(c, Prefs.EDGE_MARGIN))
        notifMs = (Prefs.float(c, Prefs.NOTIF_SECONDS) * 1000).toLong()
        playerMs = (Prefs.float(c, Prefs.PLAYER_SECONDS) * 1000).toLong()
        lingerMs = (Prefs.float(c, Prefs.PAUSE_LINGER) * 1000).toLong()
        val offX = dp(Prefs.float(c, Prefs.OFFSET_X))
        val offY = dp(Prefs.float(c, Prefs.OFFSET_Y))

        val hasCutout = cutout != null && !cutout.isEmpty && !landscape
        val baseX = if (hasCutout) cutout!!.exactCenterX() else screenW / 2f
        val baseTop = if (hasCutout) cutout!!.exactCenterY() - barH / 2f else dp(6f)
        holeW = if (hasCutout) cutout!!.width().toFloat() else 0f
        centerX = (baseX + offX).toInt()
        topY = max(0f, baseTop + offY)
        if (!showMedia) expanded = false
        winW = 0 // force a window update with the new geometry
    }

    fun setMedia(info: MediaInfo?) {
        val wasPlaying = media?.playing == true
        media = info
        if (info == null) {
            expanded = false
        } else if (wasPlaying && !info.playing) {
            pausedAt = SystemClock.elapsedRealtime()
            main.removeCallbacks(recheck)
            main.postDelayed(recheck, lingerMs + 100)
        }
        evaluate()
    }

    fun setBattery(isCharging: Boolean, level: Int) {
        if (isCharging == charging && level == batteryLevel) return
        charging = isCharging
        batteryLevel = level
        evaluate()
    }

    fun setLocked(isLocked: Boolean) {
        if (isLocked == locked) return
        locked = isLocked
        evaluate()
    }

    fun showNotification(n: NotifInfo) {
        if (!enabled || (hideLocked && locked)) return
        var info = n
        if (privateOnLock) {
            val km = context.getSystemService(KeyguardManager::class.java)
            if (km?.isKeyguardLocked == true) {
                info = n.copy(title = n.appName, text = "New notification", icon = n.appIcon, iconIsAvatar = false)
            }
        }
        expanded = false
        showTransient(info, notifMs)
    }

    fun showAlert(a: AlertInfo) {
        if (!enabled || (hideLocked && locked)) return
        if (transient is NotifInfo) return // don't cover a notification that's still up
        showTransient(a, 2600L)
    }

    private fun showTransient(tr: Any, ms: Long) {
        transient = tr
        main.removeCallbacks(clearTransient)
        main.postDelayed(clearTransient, ms)
        evaluate()
        buzz()
    }

    // ================= state machine =================

    private fun mediaVisible(): Boolean {
        val m = media ?: return false
        if (!showMedia) return false
        return m.playing || SystemClock.elapsedRealtime() - pausedAt < lingerMs
    }

    private fun fullWidth() = min(screenW - 2 * edgeMargin, dp(440f))
    private fun compactWidth() = min(idleW + 2 * musicExtra, fullWidth())
    private fun alertWidth() = min(idleW + dp(112f), fullWidth())
    private fun playerHeight() = dp(218f) * (0.85f + 0.15f * textScale)

    private fun targetShape(): Shape {
        val hidden = !enabled || (landscape && hideLandscape) ||
            (hideFullscreen && !statusBarVisible) || (hideLocked && locked)
        if (hidden) return Shape(Kind.HIDDEN, idleW, barH, barH / 2, 0f, null)
        val tr = transient
        val m = media
        return when {
            expanded && m != null -> Shape(Kind.PLAYER, fullWidth(), playerHeight(), dp(46f), 1f, m)
            tr is NotifInfo -> {
                val h = barH + if (tr.text.isNotEmpty()) dp(64f) * (0.8f + 0.2f * textScale) else dp(44f)
                Shape(Kind.NOTIF, fullWidth(), h, min(h / 2, dp(40f)), 1f, tr)
            }
            tr is AlertInfo -> Shape(Kind.ALERT, alertWidth(), barH, barH / 2, 1f, tr)
            mediaVisible() -> Shape(Kind.MEDIA, compactWidth(), barH, barH / 2, 1f, m)
            chargePill && charging && batteryLevel >= 0 -> {
                val w = min(idleW + 2 * max(musicExtra, dp(26f)), fullWidth())
                Shape(Kind.BATTERY, w, barH, barH / 2, 1f, batteryLevel)
            }
            else -> Shape(Kind.IDLE, idleW, barH, barH / 2, if (hideIdle) 0f else 1f, null)
        }
    }

    private fun sameShape(a: Shape, b: Shape) =
        a.kind == b.kind && a.w == b.w && a.h == b.h && a.r == b.r && a.alpha == b.alpha

    private fun evaluate(force: Boolean = false) {
        val target = targetShape()
        if (sameShape(target, to)) {
            // Same shape, new data (next song, new level...): swap content, no morph.
            to = target
            if (animator == null) {
                from = target
                if (force) applyWindow(target, target, allowShrink = true)
            }
            invalidate()
            return
        }

        // Morph from exactly where we are right now.
        val cur = Shape(
            to.kind,
            lerp(from.w, to.w, wT()),
            lerp(from.h, to.h, hT()),
            lerp(from.r, to.r, hT()),
            lerp(from.alpha, to.alpha, t.coerceIn(0f, 1f)),
            to.payload,
            to.cw,
            to.ch,
        )
        animator?.removeAllListeners()
        animator?.cancel()
        growing = target.w * target.h >= cur.w * cur.h
        from = cur
        to = target
        t = 0f
        if (to.kind != Kind.PLAYER) {
            scrubbing = false
            pressed = Btn.NONE
        }
        applyWindow(from, to, allowShrink = false)

        val base = if (growing) 520f else 440f
        val anim = ValueAnimator.ofFloat(0f, 1f)
        anim.duration = (base / speed).toLong()
        anim.interpolator = LinearInterpolator() // easing is applied per-axis in wT()/hT()
        anim.addUpdateListener {
            t = it.animatedValue as Float
            invalidate()
        }
        anim.addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: Animator) {
                t = 1f
                from = to
                animator = null
                applyWindow(to, to, allowShrink = true)
                invalidate()
            }
        })
        animator = anim
        anim.start()
    }

    private fun ease(x: Float): Float {
        val c = x.coerceIn(0f, 1f)
        return if (bouncy) bouncyEase.getInterpolation(c) else smoothEase.getInterpolation(c)
    }

    /** Width leads when opening, height leads when closing (like the iPhone). */
    private fun wT(): Float = if (growing) ease(t / 0.82f) else ease((t - 0.14f) / 0.86f)
    private fun hT(): Float = if (growing) ease((t - 0.12f) / 0.88f) else ease(t / 0.82f)

    private fun applyWindow(a: Shape, b: Shape, allowShrink: Boolean) {
        val slack = if (bouncy) 1.1f else 1.02f
        // Never shrink below the music-pill size: fewer resizes, fewer chances to stutter.
        val minW = compactWidth()
        val needW = (max(max(a.w, b.w), minW) * slack + dp(16f)).toInt()
        val needH = (topY + max(a.h, b.h) * slack + dp(10f)).toInt()
        val touchable = b.alpha > 0f && b.kind != Kind.HIDDEN
        val grow = needW > winW || needH > winH
        val shrink = allowShrink && (needW < winW - dp(4f) || needH < winH - dp(4f))
        if (grow || shrink || touchable != winTouch) {
            winW = if (grow && !allowShrink) max(needW, winW) else needW
            winH = if (grow && !allowShrink) max(needH, winH) else needH
            winTouch = touchable
            host.setWindow(max(1, winW), max(1, winH), centerX, touchable)
        }
    }

    private fun buzz() {
        if (!haptics) return
        try {
            val effect = when (hapticStrength) {
                "strong" -> VibrationEffect.EFFECT_HEAVY_CLICK
                "medium" -> VibrationEffect.EFFECT_CLICK
                else -> VibrationEffect.EFFECT_TICK
            }
            context.getSystemService(Vibrator::class.java)?.vibrate(VibrationEffect.createPredefined(effect))
        } catch (_: Exception) {
        }
    }

    // ================= drawing =================

    override fun onDraw(c: Canvas) {
        getLocationOnScreen(loc)
        val cx = centerX - loc[0].toFloat()
        val top = topY - loc[1].toFloat()

        val w = lerp(from.w, to.w, wT())
        val h = lerp(from.h, to.h, hT())
        val r = min(lerp(from.r, to.r, hT()), h / 2)
        val tc = t.coerceIn(0f, 1f)
        val a = lerp(from.alpha, to.alpha, smooth(0f, 0.6f, tc))
        island.set(cx - w / 2, top, cx + w / 2, top + h)

        if (a > 0.01f && w > 1f && h > 1f) {
            bgPaint.alpha = (255 * a).toInt()
            c.drawRoundRect(island, r, r, bgPaint)

            c.save()
            clip.reset()
            clip.addRoundRect(island, r, r, Path.Direction.CW)
            c.clipPath(clip)

            val changed = from.kind != to.kind || from.payload !== to.payload
            if (changed && animator != null) {
                val oldA = (1f - smooth(0f, 0.28f, tc)) * a
                if (oldA > 0.01f) drawContent(c, from, cx, top, oldA, 1f - 0.05f * (1f - oldA / a.coerceAtLeast(0.01f)), false)
                val inA = smooth(0.3f, 0.85f, tc)
                if (inA > 0.01f) drawContent(c, to, cx, top, inA * a, 0.94f + 0.06f * inA, true)
            } else {
                drawContent(c, to, cx, top, a, 1f, true)
            }
            c.restore()

            if (outline != "none") {
                val oc = if (outline == "album" && media != null && (to.kind == Kind.MEDIA || to.kind == Kind.PLAYER))
                    media!!.accent else Color.WHITE
                strokePaint.strokeWidth = dp(1.2f)
                strokePaint.color = alphaOf(oc, a * if (outline == "album") 0.75f else 0.16f)
                tmp.set(island)
                tmp.inset(dp(0.6f), dp(0.6f))
                c.drawRoundRect(tmp, r, r, strokePaint)
            }
        }

        val m = media
        val live = (to.kind == Kind.MEDIA && m?.playing == true && waveform) ||
            to.kind == Kind.PLAYER
        if (live && animator == null) {
            main.removeCallbacks(tick)
            main.postDelayed(tick, 33L)
        }
    }

    private fun drawContent(c: Canvas, s: Shape, cx: Float, top: Float, alpha: Float, scale: Float, record: Boolean) {
        // Content is laid out for its own natural size; the clip and fades do the morph.
        val r = RectF(cx - s.cw / 2, top, cx + s.cw / 2, top + s.ch)
        c.save()
        if (scale != 1f) c.scale(scale, scale, cx, top + min(s.ch, island.height()) / 2)
        when (s.kind) {
            Kind.MEDIA -> (s.payload as? MediaInfo)?.let { drawMediaPill(c, r, it, alpha) }
            Kind.BATTERY -> (s.payload as? Int)?.let { drawBatteryPill(c, r, it, alpha) }
            Kind.ALERT -> (s.payload as? AlertInfo)?.let { drawAlert(c, r, it, alpha) }
            Kind.NOTIF -> (s.payload as? NotifInfo)?.let { drawNotif(c, r, it, alpha) }
            Kind.PLAYER -> (s.payload as? MediaInfo)?.let { drawPlayer(c, r, media ?: it, alpha, record) }
            Kind.IDLE, Kind.HIDDEN -> Unit
        }
        c.restore()
    }

    private fun smooth(e0: Float, e1: Float, x: Float): Float {
        val k = ((x - e0) / (e1 - e0)).coerceIn(0f, 1f)
        return k * k * (3 - 2 * k)
    }

    private fun alphaOf(color: Int, a: Float): Int =
        Color.argb((Color.alpha(color) * a.coerceIn(0f, 1f)).toInt(), Color.red(color), Color.green(color), Color.blue(color))

    private fun drawBitmapRounded(c: Canvas, bmp: Bitmap, dst: RectF, radius: Float, a: Float) {
        c.save()
        iconPath.reset()
        iconPath.addRoundRect(dst, radius, radius, Path.Direction.CW)
        c.clipPath(iconPath)
        bmpPaint.alpha = (255 * a).toInt()
        c.drawBitmap(bmp, null, dst, bmpPaint)
        c.restore()
    }

    private fun waveColor(m: MediaInfo) = if (waveAlbum) m.accent else Color.WHITE

    /** Animated equalizer bars. */
    private fun drawBars(c: Canvas, right: Float, cy: Float, maxH: Float, color: Int, playing: Boolean, a: Float) {
        val n = 4
        val bw = dp(2.6f)
        val gap = dp(2.2f)
        val now = SystemClock.uptimeMillis() / 1000f
        fill.color = alphaOf(color, a)
        var x = right - n * bw - (n - 1) * gap
        for (i in 0 until n) {
            val bh = if (playing) {
                val v = 0.5f + 0.25f * sin(now * (5.1f + i * 1.7f) + i * 1.3f) +
                    0.25f * sin(now * (8.3f - i * 0.9f) + i * 2.1f)
                max(dp(3f), maxH * v)
            } else dp(3f)
            tmp2.set(x, cy - bh / 2, x + bw, cy + bh / 2)
            c.drawRoundRect(tmp2, bw / 2, bw / 2, fill)
            x += bw + gap
        }
    }

    private fun drawMusicIcon(c: Canvas, m: MediaInfo, dst: RectF, radius: Float, a: Float) {
        val bmp = if (artInPill) (m.art ?: m.appIcon) else (m.appIcon ?: m.art)
        if (bmp != null) {
            drawBitmapRounded(c, bmp, dst, radius, a)
        } else {
            fill.color = alphaOf(m.accent, a * 0.9f)
            c.drawRoundRect(dst, radius, radius, fill)
            drawNote(c, dst, alphaOf(Color.BLACK, a))
        }
    }

    private fun drawMediaPill(c: Canvas, r: RectF, m: MediaInfo, a: Float) {
        val h = r.height()
        val s = h - dp(9f)
        val inset = (h - s) / 2
        val icon = RectF(r.left + inset + dp(1f), r.centerY() - s / 2, r.left + inset + dp(1f) + s, r.centerY() + s / 2)
        drawMusicIcon(c, m, icon, s * 0.3f, a)
        if (waveform) {
            drawBars(c, r.right - inset - dp(3f), r.centerY(), s * 0.78f, waveColor(m), m.playing, a)
        } else if (!m.playing) {
            drawPause(c, r.right - inset - s / 2, r.centerY(), s * 0.3f, alphaOf(Color.WHITE, a * 0.8f))
        }
    }

    private fun drawBatteryPill(c: Canvas, r: RectF, level: Int, a: Float) {
        val h = r.height()
        val pad = max(dp(10f), (h - dp(16f)) / 2 + dp(4f))
        val green = 0xFF34C759.toInt()
        val icon = min(h - dp(14f), dp(15f))
        drawBolt(c, RectF(r.left + pad, r.centerY() - icon / 2, r.left + pad + icon * 0.7f, r.centerY() + icon / 2), alphaOf(green, a))
        text.typeface = bold
        text.textSize = sp(12.5f)
        text.color = alphaOf(green, a)
        text.textAlign = Paint.Align.RIGHT
        c.drawText("$level%", r.right - pad, r.centerY() - (text.ascent() + text.descent()) / 2, text)
        text.textAlign = Paint.Align.LEFT
    }

    private fun drawAlert(c: Canvas, r: RectF, al: AlertInfo, a: Float) {
        val h = r.height()
        val pad = max(dp(10f), (h - dp(16f)) / 2 + dp(4f))
        val leftZoneEnd = r.centerX() - max(holeW / 2 + dp(8f), dp(10f))
        var x = r.left + pad
        val icon = min(h - dp(14f), dp(16f))
        when (al.kind) {
            AlertKind.CHARGING, AlertKind.UNPLUGGED -> {
                drawBolt(c, RectF(x, r.centerY() - icon / 2, x + icon * 0.7f, r.centerY() + icon / 2), alphaOf(al.color, a))
                x += icon * 0.7f + dp(6f)
            }
            AlertKind.LOW_BATTERY -> {
                drawBatteryIcon(c, RectF(x, r.centerY() - icon * 0.34f, x + icon * 1.3f, r.centerY() + icon * 0.34f), 0.15f, alphaOf(al.color, a))
                x += icon * 1.3f + dp(7f)
            }
            AlertKind.RINGER -> {
                fill.color = alphaOf(al.color, a)
                c.drawCircle(x + dp(4f), r.centerY(), dp(4f), fill)
                x += dp(14f)
            }
        }
        text.typeface = medium
        text.textSize = sp(13f)
        text.color = alphaOf(Color.WHITE, a)
        text.textAlign = Paint.Align.LEFT
        val label = TextUtils.ellipsize(al.label, text, max(0f, leftZoneEnd - x), TextUtils.TruncateAt.END)
        val base = r.centerY() - (text.ascent() + text.descent()) / 2
        c.drawText(label, 0, label.length, x, base, text)

        text.typeface = bold
        text.color = alphaOf(al.color, a)
        text.textAlign = Paint.Align.RIGHT
        c.drawText(al.value, r.right - pad, base, text)
        text.textAlign = Paint.Align.LEFT
    }

    private fun drawNotif(c: Canvas, r: RectF, n: NotifInfo, a: Float) {
        val iconS = dp(44f)
        val ix = r.left + dp(16f)
        val bodyTop = r.top + barH * 0.55f
        val iy = bodyTop + (r.bottom - bodyTop - iconS) / 2
        val iconRect = RectF(ix, iy, ix + iconS, iy + iconS)
        val bmp = n.icon
        if (bmp != null) {
            drawBitmapRounded(c, bmp, iconRect, if (n.iconIsAvatar) iconS / 2 else dp(12f), a)
            val small = n.appIcon
            if (n.iconIsAvatar && small != null) {
                val ss = dp(18f)
                val badge = RectF(iconRect.right - ss + dp(3f), iconRect.bottom - ss + dp(3f), iconRect.right + dp(3f), iconRect.bottom + dp(3f))
                fill.color = alphaOf(Color.BLACK, a)
                c.drawCircle(badge.centerX(), badge.centerY(), ss / 2 + dp(2f), fill)
                drawBitmapRounded(c, small, badge, ss / 2, a)
            }
        } else {
            fill.color = alphaOf(0xFF3A3A3C.toInt(), a)
            c.drawRoundRect(iconRect, dp(12f), dp(12f), fill)
        }

        val tx = iconRect.right + dp(12f)
        val tRight = r.right - dp(20f)

        text.typeface = regular
        text.textSize = sp(12f)
        text.color = alphaOf(0xFF9A9AA0.toInt(), a)
        val bandBase = r.top + barH / 2 - (text.ascent() + text.descent()) / 2
        if (showAppName) {
            val bandLimit = r.centerX() - max(holeW / 2 + dp(10f), dp(12f))
            val app = TextUtils.ellipsize(n.appName, text, max(0f, bandLimit - tx), TextUtils.TruncateAt.END)
            c.drawText(app, 0, app.length, tx, bandBase, text)
        }
        text.textAlign = Paint.Align.RIGHT
        c.drawText("now", tRight, bandBase, text)
        text.textAlign = Paint.Align.LEFT

        text.typeface = bold
        text.textSize = sp(15f)
        text.color = alphaOf(Color.WHITE, a)
        val hasBody = n.text.isNotEmpty()
        val titleBase = if (hasBody) r.top + barH + sp(17f) else iconRect.centerY() - (text.ascent() + text.descent()) / 2
        val title = TextUtils.ellipsize(n.title, text, max(0f, tRight - tx), TextUtils.TruncateAt.END)
        c.drawText(title, 0, title.length, tx, titleBase, text)

        if (hasBody) {
            text.typeface = regular
            text.textSize = sp(14f)
            text.color = alphaOf(0xFFB8B8BE.toInt(), a)
            val body = TextUtils.ellipsize(n.text, text, max(0f, tRight - tx), TextUtils.TruncateAt.END)
            c.drawText(body, 0, body.length, tx, titleBase + sp(21f), text)
        }
    }

    private fun drawPlayer(c: Canvas, r: RectF, m: MediaInfo, a: Float, record: Boolean) {
        val pad = dp(22f)

        // Soft wash of the album colour across the card.
        if (playerTint) {
            val key = "${r.left},${r.top},${r.right},${r.bottom},${m.accent}"
            if (key != tintKey) {
                tintKey = key
                tintShader = LinearGradient(
                    r.left, r.top, r.right, r.bottom,
                    intArrayOf(alphaOf(m.accent, 0.42f), alphaOf(m.accent, 0.12f), Color.TRANSPARENT),
                    floatArrayOf(0f, 0.5f, 1f),
                    Shader.TileMode.CLAMP,
                )
            }
            tintPaint.shader = tintShader
            tintPaint.alpha = (255 * a).toInt()
            c.drawRect(r, tintPaint)
        }

        // Artwork with the playing app's icon as a badge.
        val artS = dp(68f)
        val artRect = RectF(r.left + pad, r.top + dp(20f), r.left + pad + artS, r.top + dp(20f) + artS)
        if (m.art != null) drawBitmapRounded(c, m.art, artRect, dp(16f), a)
        else {
            fill.color = alphaOf(m.accent, a * 0.9f)
            c.drawRoundRect(artRect, dp(16f), dp(16f), fill)
            drawNote(c, artRect, alphaOf(Color.BLACK, a))
        }
        val appIcon = m.appIcon
        if (appIcon != null && m.art != null) {
            val bs = dp(22f)
            val b = RectF(artRect.right - bs + dp(5f), artRect.bottom - bs + dp(5f), artRect.right + dp(5f), artRect.bottom + dp(5f))
            fill.color = alphaOf(Color.BLACK, a)
            c.drawCircle(b.centerX(), b.centerY(), bs / 2 + dp(2.5f), fill)
            drawBitmapRounded(c, appIcon, b, bs / 2, a)
        }

        // Title, artist, waveform.
        val tx = artRect.right + dp(16f)
        val waveRight = r.right - pad
        val tRight = if (waveform) waveRight - dp(30f) else waveRight
        text.typeface = bold
        text.textSize = sp(16.5f)
        val titleBase = max(artRect.centerY() - dp(3f), r.top + barH + dp(4f) - text.ascent())
        text.color = alphaOf(Color.WHITE, a)
        val title = TextUtils.ellipsize(m.title, text, max(0f, tRight - tx), TextUtils.TruncateAt.END)
        c.drawText(title, 0, title.length, tx, titleBase, text)
        text.typeface = regular
        text.textSize = sp(14f)
        text.color = alphaOf(Color.WHITE, a * 0.6f)
        val sub = m.artist.ifEmpty { m.appName }
        val artist = TextUtils.ellipsize(sub, text, max(0f, tRight - tx), TextUtils.TruncateAt.END)
        c.drawText(artist, 0, artist.length, tx, titleBase + sp(20f), text)
        if (waveform) drawBars(c, waveRight, titleBase + dp(4f), dp(20f), waveColor(m), m.playing, a)

        // Progress / scrubber.
        val barY = artRect.bottom + dp(28f)
        val bx0 = r.left + pad
        val bx1 = r.right - pad
        val dur = m.duration
        val pos = if (scrubbing && dur > 0) (dur * scrubFrac).toLong() else m.currentPosition()
        val frac = if (dur > 0) (pos.toFloat() / dur).coerceIn(0f, 1f) else 0f
        val bh = if (scrubbing) dp(9f) else dp(5f)
        fill.color = alphaOf(Color.WHITE, a * 0.2f)
        tmp2.set(bx0, barY - bh / 2, bx1, barY + bh / 2)
        c.drawRoundRect(tmp2, bh / 2, bh / 2, fill)
        fill.color = alphaOf(Color.WHITE, a * if (scrubbing) 1f else 0.92f)
        tmp2.set(bx0, barY - bh / 2, bx0 + max(bh, (bx1 - bx0) * frac), barY + bh / 2)
        c.drawRoundRect(tmp2, bh / 2, bh / 2, fill)

        text.typeface = medium
        text.textSize = sp(11.5f)
        text.color = alphaOf(Color.WHITE, a * 0.55f)
        val timeBase = barY + dp(12f) - text.ascent()
        c.drawText(formatTime(pos), bx0, timeBase, text)
        text.textAlign = Paint.Align.RIGHT
        c.drawText(if (dur > 0) "-" + formatTime(dur - pos) else "--:--", bx1, timeBase, text)
        text.textAlign = Paint.Align.LEFT

        // Controls.
        val cy = timeBase + dp(34f)
        val cx = r.centerX()
        val gapX = dp(92f)
        val white = alphaOf(Color.WHITE, a)
        val playR = dp(27f)

        if (pressed == Btn.PREV) {
            fill.color = alphaOf(Color.WHITE, a * 0.14f)
            c.drawCircle(cx - gapX, cy, dp(26f), fill)
        }
        if (pressed == Btn.NEXT) {
            fill.color = alphaOf(Color.WHITE, a * 0.14f)
            c.drawCircle(cx + gapX, cy, dp(26f), fill)
        }
        drawSkip(c, cx - gapX, cy, dp(11f), forward = false, color = white)
        drawSkip(c, cx + gapX, cy, dp(11f), forward = true, color = white)

        fill.color = white
        c.drawCircle(cx, cy, if (pressed == Btn.PLAY) playR * 0.9f else playR, fill)
        val black = alphaOf(Color.BLACK, a)
        if (m.playing) drawPause(c, cx, cy, dp(10.5f), black) else drawPlay(c, cx + dp(2f), cy, dp(11f), black)

        if (record) {
            val hs = dp(32f)
            hitPrev.set(cx - gapX - hs, cy - hs, cx - gapX + hs, cy + hs)
            hitPlay.set(cx - hs, cy - hs, cx + hs, cy + hs)
            hitNext.set(cx + gapX - hs, cy - hs, cx + gapX + hs, cy + hs)
            hitBar.set(bx0 - dp(10f), barY - dp(18f), bx1 + dp(10f), barY + dp(14f))
            hitHeader.set(r.left, r.top, r.right, artRect.bottom + dp(6f))
            barX0 = bx0
            barX1 = bx1
        }
    }

    // ---- tiny vector icons ----

    private fun drawPlay(c: Canvas, cx: Float, cy: Float, s: Float, color: Int) {
        iconFill.color = color
        iconPath.reset()
        iconPath.moveTo(cx - s * 0.75f, cy - s)
        iconPath.lineTo(cx + s, cy)
        iconPath.lineTo(cx - s * 0.75f, cy + s)
        iconPath.close()
        c.drawPath(iconPath, iconFill)
    }

    private fun drawPause(c: Canvas, cx: Float, cy: Float, s: Float, color: Int) {
        fill.color = color
        val bw = s * 0.55f
        val rr = bw * 0.35f
        tmp2.set(cx - s * 0.7f, cy - s, cx - s * 0.7f + bw, cy + s)
        c.drawRoundRect(tmp2, rr, rr, fill)
        tmp2.set(cx + s * 0.7f - bw, cy - s, cx + s * 0.7f, cy + s)
        c.drawRoundRect(tmp2, rr, rr, fill)
    }

    private fun drawSkip(c: Canvas, cx: Float, cy: Float, s: Float, forward: Boolean, color: Int) {
        iconFill.color = color
        val d = if (forward) 1f else -1f
        for (i in 0..1) {
            val ox = cx - d * s + d * i * s
            iconPath.reset()
            iconPath.moveTo(ox, cy - s * 0.85f)
            iconPath.lineTo(ox + d * s * 1.05f, cy)
            iconPath.lineTo(ox, cy + s * 0.85f)
            iconPath.close()
            c.drawPath(iconPath, iconFill)
        }
    }

    private fun drawBolt(c: Canvas, r: RectF, color: Int) {
        iconFill.color = color
        iconPath.reset()
        iconPath.moveTo(r.left + r.width() * 0.62f, r.top)
        iconPath.lineTo(r.left, r.top + r.height() * 0.58f)
        iconPath.lineTo(r.left + r.width() * 0.46f, r.top + r.height() * 0.58f)
        iconPath.lineTo(r.left + r.width() * 0.36f, r.bottom)
        iconPath.lineTo(r.right, r.top + r.height() * 0.4f)
        iconPath.lineTo(r.left + r.width() * 0.54f, r.top + r.height() * 0.4f)
        iconPath.close()
        c.drawPath(iconPath, iconFill)
    }

    private fun drawBatteryIcon(c: Canvas, r: RectF, level: Float, color: Int) {
        strokePaint.color = color
        strokePaint.strokeWidth = dp(1.3f)
        val body = RectF(r.left, r.top, r.right - dp(2.5f), r.bottom)
        c.drawRoundRect(body, dp(3f), dp(3f), strokePaint)
        fill.color = color
        tmp2.set(body.right + dp(0.8f), r.centerY() - r.height() * 0.2f, r.right, r.centerY() + r.height() * 0.2f)
        c.drawRoundRect(tmp2, dp(1f), dp(1f), fill)
        tmp2.set(body.left + dp(2f), body.top + dp(2f), body.left + dp(2f) + (body.width() - dp(4f)) * level, body.bottom - dp(2f))
        c.drawRoundRect(tmp2, dp(1.5f), dp(1.5f), fill)
    }

    private fun drawNote(c: Canvas, r: RectF, color: Int) {
        fill.color = color
        val s = r.width()
        c.drawCircle(r.left + s * 0.38f, r.top + s * 0.68f, s * 0.12f, fill)
        tmp2.set(r.left + s * 0.46f, r.top + s * 0.24f, r.left + s * 0.54f, r.top + s * 0.70f)
        c.drawRect(tmp2, fill)
        tmp2.set(r.left + s * 0.46f, r.top + s * 0.24f, r.left + s * 0.70f, r.top + s * 0.34f)
        c.drawRect(tmp2, fill)
    }

    // ================= touch =================

    private val gestures = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent) = true

        override fun onSingleTapUp(e: MotionEvent): Boolean {
            onTap(e.x, e.y)
            return true
        }

        override fun onLongPress(e: MotionEvent) {
            when (to.kind) {
                Kind.MEDIA, Kind.PLAYER -> {
                    host.media()?.openApp()
                    expanded = false
                    evaluate()
                }
                else -> if (longPress == "settings") host.openSettings() else return
            }
            buzz()
        }

        override fun onFling(e1: MotionEvent?, e2: MotionEvent, velocityX: Float, velocityY: Float): Boolean {
            if (abs(velocityY) < abs(velocityX)) return false
            if (velocityY < 0) {
                when (to.kind) {
                    Kind.NOTIF, Kind.ALERT -> dismissTransient()
                    Kind.PLAYER -> {
                        expanded = false
                        evaluate()
                    }
                    else -> Unit
                }
            } else if (to.kind == Kind.MEDIA || (to.kind == Kind.IDLE && media != null && showMedia)) {
                expand()
            }
            return true
        }
    })

    private fun dismissTransient() {
        main.removeCallbacks(clearTransient)
        transient = null
        evaluate()
    }

    private fun expand() {
        if (media == null) return
        expanded = true
        transient = null
        main.removeCallbacks(clearTransient)
        bumpCollapse()
        evaluate()
        buzz()
    }

    private fun bumpCollapse() {
        main.removeCallbacks(collapse)
        main.postDelayed(collapse, playerMs)
    }

    private fun onTap(x: Float, y: Float) {
        when (to.kind) {
            Kind.MEDIA -> when (tapMusic) {
                "playpause" -> {
                    host.media()?.playPause()
                    buzz()
                }
                "app" -> host.media()?.openApp()
                else -> expand()
            }
            Kind.ALERT, Kind.BATTERY -> dismissTransient()
            Kind.NOTIF -> {
                val n = to.payload as? NotifInfo
                dismissTransient()
                n?.intent?.let { sendPendingIntent(context, it) }
            }
            Kind.PLAYER -> {
                val mw = host.media()
                bumpCollapse()
                when {
                    hitPlay.contains(x, y) -> mw?.playPause()
                    hitPrev.contains(x, y) -> mw?.previous()
                    hitNext.contains(x, y) -> mw?.next()
                    hitHeader.contains(x, y) -> {
                        expanded = false
                        evaluate()
                        mw?.openApp()
                    }
                    else -> {
                        expanded = false
                        evaluate()
                    }
                }
                buzz()
            }
            Kind.IDLE -> if (media != null && showMedia) expand()
            Kind.HIDDEN -> Unit
        }
    }

    private fun fracAt(x: Float) = ((x - barX0) / max(1f, barX1 - barX0)).coerceIn(0f, 1f)

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_OUTSIDE -> {
                if (to.kind == Kind.PLAYER) {
                    expanded = false
                    evaluate()
                }
                return false
            }
            MotionEvent.ACTION_DOWN -> {
                tmp.set(island)
                tmp.inset(-dp(6f), -dp(6f))
                if (!tmp.contains(e.x, e.y) || to.alpha <= 0f) {
                    if (to.kind == Kind.PLAYER) {
                        expanded = false
                        evaluate()
                    }
                    return false
                }
                if (to.kind == Kind.PLAYER && animator == null) {
                    if (hitBar.contains(e.x, e.y) && (media?.duration ?: 0L) > 0L) {
                        scrubbing = true
                        scrubFrac = fracAt(e.x)
                        parent?.requestDisallowInterceptTouchEvent(true)
                        bumpCollapse()
                        invalidate()
                        return true
                    }
                    pressed = when {
                        hitPlay.contains(e.x, e.y) -> Btn.PLAY
                        hitPrev.contains(e.x, e.y) -> Btn.PREV
                        hitNext.contains(e.x, e.y) -> Btn.NEXT
                        else -> Btn.NONE
                    }
                    if (pressed != Btn.NONE) invalidate()
                }
            }
            MotionEvent.ACTION_MOVE -> if (scrubbing) {
                scrubFrac = fracAt(e.x)
                invalidate()
                return true
            }
            MotionEvent.ACTION_UP -> if (scrubbing) {
                scrubFrac = fracAt(e.x)
                val d = media?.duration ?: 0L
                if (d > 0) host.media()?.seekTo((d * scrubFrac).toLong())
                scrubbing = false
                bumpCollapse()
                buzz()
                invalidate()
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                scrubbing = false
                pressed = Btn.NONE
                invalidate()
            }
        }
        val handled = gestures.onTouchEvent(e)
        if (e.actionMasked == MotionEvent.ACTION_UP && pressed != Btn.NONE) {
            pressed = Btn.NONE
            invalidate()
        }
        return handled
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        animator?.removeAllListeners()
        animator?.cancel()
        main.removeCallbacksAndMessages(null)
    }

    private fun lerp(a: Float, b: Float, f: Float) = a + (b - a) * f
}
