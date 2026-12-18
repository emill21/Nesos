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
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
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
import android.view.animation.OvershootInterpolator
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * The island itself: one black shape that morphs between idle, music, alerts,
 * notifications and the expanded player. Everything is drawn by hand on a Canvas
 * so the morph stays smooth.
 */
@SuppressLint("ViewConstructor")
class IslandView(context: Context, private val host: Host) : View(context) {

    interface Host {
        fun setWindow(width: Int, height: Int, centerX: Int, touchable: Boolean)
        fun openSettings()
        fun media(): MediaWatcher?
    }

    private enum class Kind { HIDDEN, IDLE, MEDIA, ALERT, NOTIF, PLAYER }

    private class Shape(
        val kind: Kind,
        val w: Float,
        val h: Float,
        val r: Float,
        val alpha: Float,
        val payload: Any?,
    )

    private val density = resources.displayMetrics.density
    private fun dp(v: Float) = v * density
    private fun sp(v: Float) =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, resources.displayMetrics)

    private val main = Handler(Looper.getMainLooper())

    // ---- configuration ----
    private var screenW = 1080
    private var centerX = 540
    private var topY = 0f
    private var holeW = 0f
    private var landscape = false
    private var statusBarVisible = true

    private var enabled = true
    private var idleW = dp(96f)
    private var barH = dp(32f)
    private var showMedia = true
    private var showAlerts = true
    private var hideIdle = false
    private var hideLandscape = true
    private var hideFullscreen = false
    private var haptics = true
    private var privateOnLock = true
    private var notifMs = 4000L

    // ---- state ----
    private var media: MediaInfo? = null
    private var pausedAt = 0L
    private var transient: Any? = null
    private var expanded = false

    private var from = Shape(Kind.HIDDEN, idleW, barH, barH / 2, 0f, null)
    private var to = from
    private var p = 1f
    private var animator: ValueAnimator? = null

    // ---- paints ----
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val text = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val bold = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    private val rect = RectF()
    private val tmp = RectF()
    private val clip = Path()
    private val iconPath = Path()

    // Hit areas of the expanded player (filled while drawing).
    private val hitPrev = RectF()
    private val hitPlay = RectF()
    private val hitNext = RectF()
    private val hitBar = RectF()
    private val hitHeader = RectF()

    private val clearTransient = Runnable {
        transient = null
        evaluate()
    }
    private val collapse = Runnable {
        expanded = false
        evaluate()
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

    private var lastCutout: Rect? = null

    private fun readPrefs(cutout: Rect?) {
        lastCutout = cutout
        val c = context
        enabled = Prefs.bool(c, Prefs.ENABLED)
        showMedia = Prefs.bool(c, Prefs.MEDIA)
        showAlerts = Prefs.bool(c, Prefs.SYSTEM_ALERTS)
        hideIdle = Prefs.bool(c, Prefs.HIDE_IDLE)
        hideLandscape = Prefs.bool(c, Prefs.HIDE_LANDSCAPE)
        hideFullscreen = Prefs.bool(c, Prefs.HIDE_FULLSCREEN)
        haptics = Prefs.bool(c, Prefs.HAPTICS)
        privateOnLock = Prefs.bool(c, Prefs.PRIVATE_LOCK)
        idleW = dp(Prefs.float(c, Prefs.WIDTH))
        barH = dp(Prefs.float(c, Prefs.HEIGHT))
        notifMs = (Prefs.float(c, Prefs.NOTIF_SECONDS) * 1000).toLong()
        val offX = dp(Prefs.float(c, Prefs.OFFSET_X))
        val offY = dp(Prefs.float(c, Prefs.OFFSET_Y))

        val hasCutout = cutout != null && !cutout.isEmpty && !landscape
        val baseX = if (hasCutout) cutout!!.exactCenterX() else screenW / 2f
        val baseTop = if (hasCutout) cutout!!.exactCenterY() - barH / 2f else dp(6f)
        holeW = if (hasCutout) cutout!!.width().toFloat() else 0f
        centerX = (baseX + offX).toInt()
        topY = max(0f, baseTop + offY)
        if (!showMedia) expanded = false
    }

    fun prefsChanged() {
        readPrefs(lastCutout)
        evaluate(force = true)
    }

    fun setMedia(info: MediaInfo?) {
        val wasPlaying = media?.playing == true
        media = info
        if (info == null) {
            expanded = false
        } else if (wasPlaying && !info.playing) {
            pausedAt = SystemClock.elapsedRealtime()
            main.removeCallbacks(recheck)
            main.postDelayed(recheck, PAUSE_LINGER_MS + 100)
        }
        evaluate()
    }

    fun showNotification(n: NotifInfo) {
        if (!enabled) return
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
        if (!enabled || !showAlerts) return
        // Don't cover a notification that's still on screen.
        if (transient is NotifInfo) return
        showTransient(a, 2600L)
    }

    private fun showTransient(t: Any, ms: Long) {
        transient = t
        main.removeCallbacks(clearTransient)
        main.postDelayed(clearTransient, ms)
        evaluate()
        buzz()
    }

    // ================= state machine =================

    private fun mediaVisible(): Boolean {
        val m = media ?: return false
        if (!showMedia) return false
        return m.playing || SystemClock.elapsedRealtime() - pausedAt < PAUSE_LINGER_MS
    }

    private fun targetShape(): Shape {
        val hidden = !enabled || (landscape && hideLandscape) || (hideFullscreen && !statusBarVisible)
        if (hidden) return Shape(Kind.HIDDEN, idleW, barH, barH / 2, 0f, null)
        val full = min(screenW - dp(20f), dp(440f))
        val compact = min(idleW + dp(124f), full)
        val t = transient
        val m = media
        return when {
            expanded && m != null -> {
                val h = max(dp(184f), barH + dp(148f))
                Shape(Kind.PLAYER, full, h, dp(44f), 1f, m)
            }
            t is NotifInfo -> {
                val h = barH + dp(62f)
                Shape(Kind.NOTIF, full, h, min(h / 2, dp(38f)), 1f, t)
            }
            t is AlertInfo -> Shape(Kind.ALERT, compact, barH, barH / 2, 1f, t)
            mediaVisible() -> Shape(Kind.MEDIA, compact, barH, barH / 2, 1f, m)
            else -> Shape(Kind.IDLE, idleW, barH, barH / 2, if (hideIdle) 0f else 1f, null)
        }
    }

    private fun evaluate(force: Boolean = false) {
        val target = targetShape()
        val sameGeometry = target.kind == to.kind && target.w == to.w && target.h == to.h &&
            target.alpha == to.alpha && target.r == to.r
        if (sameGeometry && !force) {
            // Same shape, new data (e.g. next song): swap content without morphing.
            to = target
            if (animator == null) from = target
            invalidate()
            return
        }
        if (sameGeometry && animator == null) {
            to = target
            from = target
            applyWindow(target, target)
            invalidate()
            return
        }

        // Morph from wherever we are right now.
        val pc = p
        val cur = Shape(
            to.kind,
            lerp(from.w, to.w, pc),
            lerp(from.h, to.h, pc),
            lerp(from.r, to.r, pc),
            lerp(from.alpha, to.alpha, pc.coerceIn(0f, 1f)),
            to.payload,
        )
        animator?.removeAllListeners()
        animator?.cancel()
        from = cur
        to = target
        p = 0f
        applyWindow(from, to)

        val growing = target.w * target.h > cur.w * cur.h
        val anim = ValueAnimator.ofFloat(0f, 1f)
        anim.duration = if (growing) 520L else 420L
        anim.interpolator = OvershootInterpolator(if (growing) 1.25f else 0.9f)
        anim.addUpdateListener {
            p = it.animatedValue as Float
            invalidate()
        }
        anim.addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: Animator) {
                p = 1f
                from = to
                animator = null
                applyWindow(to, to)
                invalidate()
            }
        })
        animator = anim
        anim.start()
    }

    private fun applyWindow(a: Shape, b: Shape) {
        val w = max(a.w, b.w) * 1.1f + dp(12f)
        val h = topY + max(a.h, b.h) * 1.1f + dp(10f)
        val touchable = b.alpha > 0f && b.kind != Kind.HIDDEN
        host.setWindow(max(1, w.toInt()), max(1, h.toInt()), centerX, touchable)
    }

    private fun buzz() {
        if (!haptics) return
        try {
            val v = context.getSystemService(Vibrator::class.java)
            v?.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK))
        } catch (_: Exception) {
        }
    }

    // ================= drawing =================

    override fun onDraw(c: Canvas) {
        val t = p
        val pc = t.coerceIn(0f, 1f)
        val w = lerp(from.w, to.w, t)
        val h = lerp(from.h, to.h, t)
        val r = min(lerp(from.r, to.r, t), h / 2)
        val a = lerp(from.alpha, to.alpha, pc)
        if (a > 0.01f && w > 1f && h > 1f) {
            val cx = width / 2f
            rect.set(cx - w / 2, topY, cx + w / 2, topY + h)
            bgPaint.alpha = (255 * a).toInt()
            c.drawRoundRect(rect, r, r, bgPaint)

            c.save()
            clip.reset()
            clip.addRoundRect(rect, r, r, Path.Direction.CW)
            c.clipPath(clip)
            val changed = from.kind != to.kind || from.payload !== to.payload
            if (changed && animator != null) {
                val oldA = (1f - pc / 0.3f).coerceIn(0f, 1f) * a
                if (oldA > 0f) drawContent(c, from.kind, from.payload, to.w, to.h, cx, oldA, sourceShape = true)
                val newA = ((pc - 0.35f) / 0.5f).coerceIn(0f, 1f) * a
                if (newA > 0f) drawContent(c, to.kind, to.payload, to.w, to.h, cx, newA, sourceShape = false)
            } else {
                drawContent(c, to.kind, to.payload, to.w, to.h, cx, a, sourceShape = false)
            }
            c.restore()
        }

        val m = media
        val live = (to.kind == Kind.MEDIA && m?.playing == true) || to.kind == Kind.PLAYER
        if (live && animator == null) {
            main.removeCallbacks(tick)
            main.postDelayed(tick, 33L)
        }
    }

    private fun drawContent(
        c: Canvas, kind: Kind, payload: Any?, tw: Float, th: Float, cx: Float, alpha: Float,
        sourceShape: Boolean,
    ) {
        // Lay content out for the shape it belongs to; the clip handles the morph.
        val w = if (sourceShape) lerp(from.w, to.w, p) else tw
        val h = if (sourceShape) lerp(from.h, to.h, p) else th
        tmp.set(cx - w / 2, topY, cx + w / 2, topY + h)
        when (kind) {
            Kind.MEDIA -> (payload as? MediaInfo)?.let { drawMediaCompact(c, tmp, it, alpha) }
            Kind.ALERT -> (payload as? AlertInfo)?.let { drawAlert(c, tmp, it, alpha) }
            Kind.NOTIF -> (payload as? NotifInfo)?.let { drawNotif(c, tmp, it, alpha) }
            Kind.PLAYER -> (payload as? MediaInfo)?.let { drawPlayer(c, tmp, it, alpha, record = !sourceShape) }
            else -> Unit
        }
    }

    private fun alphaOf(color: Int, a: Float): Int =
        Color.argb((Color.alpha(color) * a).toInt(), Color.red(color), Color.green(color), Color.blue(color))

    private fun drawBitmapRounded(c: Canvas, bmp: Bitmap, dst: RectF, radius: Float, a: Float) {
        c.save()
        iconPath.reset()
        iconPath.addRoundRect(dst, radius, radius, Path.Direction.CW)
        c.clipPath(iconPath)
        bmpPaint.alpha = (255 * a).toInt()
        c.drawBitmap(bmp, null, dst, bmpPaint)
        c.restore()
    }

    /** Animated equalizer bars in the music's colour. */
    private fun drawBars(c: Canvas, right: Float, cy: Float, maxH: Float, color: Int, playing: Boolean, a: Float) {
        val n = 4
        val bw = dp(3f)
        val gap = dp(2.5f)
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

    private val tmp2 = RectF()

    private fun sidePad(h: Float) = max(dp(8f), (h - dp(22f)) / 2 + dp(4f))

    private fun drawMediaCompact(c: Canvas, r: RectF, m: MediaInfo, a: Float) {
        val h = r.height()
        val s = min(h - dp(8f), dp(24f))
        val pad = sidePad(h)
        val art = m.art
        val artRect = RectF(r.left + pad, r.centerY() - s / 2, r.left + pad + s, r.centerY() + s / 2)
        if (art != null) {
            drawBitmapRounded(c, art, artRect, dp(6f), a)
        } else {
            fill.color = alphaOf(m.accent, a * 0.9f)
            c.drawRoundRect(artRect, dp(6f), dp(6f), fill)
            drawNote(c, artRect, alphaOf(Color.BLACK, a))
        }
        drawBars(c, r.right - pad, r.centerY(), s * 0.85f, m.accent, m.playing, a)
    }

    private fun drawAlert(c: Canvas, r: RectF, al: AlertInfo, a: Float) {
        val h = r.height()
        val pad = sidePad(h)
        val leftZoneEnd = r.centerX() - max(holeW / 2 + dp(8f), dp(10f))
        var x = r.left + pad
        val icon = min(h - dp(12f), dp(16f))
        if (al.kind == AlertKind.CHARGING) {
            drawBolt(c, RectF(x, r.centerY() - icon / 2, x + icon * 0.7f, r.centerY() + icon / 2), alphaOf(al.color, a))
            x += icon * 0.7f + dp(5f)
        } else {
            fill.color = alphaOf(al.color, a)
            c.drawCircle(x + dp(4f), r.centerY(), dp(4f), fill)
            x += dp(13f)
        }
        text.typeface = bold
        text.textSize = sp(13f)
        text.color = alphaOf(Color.WHITE, a)
        text.textAlign = Paint.Align.LEFT
        val label = TextUtils.ellipsize(al.label, text, max(0f, leftZoneEnd - x), TextUtils.TruncateAt.END)
        val base = r.centerY() - (text.ascent() + text.descent()) / 2
        c.drawText(label, 0, label.length, x, base, text)

        text.color = alphaOf(al.color, a)
        text.textAlign = Paint.Align.RIGHT
        c.drawText(al.value, r.right - pad, base, text)
        text.textAlign = Paint.Align.LEFT
    }

    private fun drawNotif(c: Canvas, r: RectF, n: NotifInfo, a: Float) {
        val iconS = dp(44f)
        val ix = r.left + dp(16f)
        val iy = r.top + barH * 0.55f + (r.height() - barH * 0.55f - iconS) / 2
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

        // App name + "now" sit in the band beside the camera.
        text.typeface = Typeface.DEFAULT
        text.textSize = sp(12f)
        text.color = alphaOf(0xFF9A9AA0.toInt(), a)
        val bandBase = r.top + barH / 2 - (text.ascent() + text.descent()) / 2
        val bandLimit = r.centerX() - max(holeW / 2 + dp(10f), dp(12f))
        val app = TextUtils.ellipsize(n.appName, text, max(0f, bandLimit - tx), TextUtils.TruncateAt.END)
        c.drawText(app, 0, app.length, tx, bandBase, text)
        text.textAlign = Paint.Align.RIGHT
        c.drawText("now", tRight, bandBase, text)
        text.textAlign = Paint.Align.LEFT

        text.typeface = bold
        text.textSize = sp(15f)
        text.color = alphaOf(Color.WHITE, a)
        val titleBase = r.top + barH + dp(18f)
        val title = TextUtils.ellipsize(n.title, text, max(0f, tRight - tx), TextUtils.TruncateAt.END)
        c.drawText(title, 0, title.length, tx, titleBase, text)

        if (n.text.isNotEmpty()) {
            text.typeface = Typeface.DEFAULT
            text.textSize = sp(14f)
            text.color = alphaOf(0xFFB8B8BE.toInt(), a)
            val body = TextUtils.ellipsize(n.text, text, max(0f, tRight - tx), TextUtils.TruncateAt.END)
            c.drawText(body, 0, body.length, tx, titleBase + dp(21f), text)
        }
    }

    private fun drawPlayer(c: Canvas, r: RectF, m: MediaInfo, a: Float, record: Boolean) {
        val pad = dp(20f)
        val artS = dp(64f)
        val artRect = RectF(r.left + pad, r.top + dp(18f), r.left + pad + artS, r.top + dp(18f) + artS)
        val art = m.art
        if (art != null) {
            drawBitmapRounded(c, art, artRect, dp(14f), a)
        } else {
            fill.color = alphaOf(m.accent, a * 0.9f)
            c.drawRoundRect(artRect, dp(14f), dp(14f), fill)
            drawNote(c, artRect, alphaOf(Color.BLACK, a))
        }

        val tx = artRect.right + dp(14f)
        val barsRight = r.right - pad
        val tRight = barsRight - dp(30f)
        val titleBase = max(r.top + barH + dp(18f), artRect.centerY() - dp(2f))
        text.typeface = bold
        text.textSize = sp(16f)
        text.color = alphaOf(Color.WHITE, a)
        val title = TextUtils.ellipsize(m.title, text, max(0f, tRight - tx), TextUtils.TruncateAt.END)
        c.drawText(title, 0, title.length, tx, titleBase, text)
        text.typeface = Typeface.DEFAULT
        text.textSize = sp(14f)
        text.color = alphaOf(0xFFA8A8AE.toInt(), a)
        val artist = TextUtils.ellipsize(m.artist, text, max(0f, tRight - tx), TextUtils.TruncateAt.END)
        c.drawText(artist, 0, artist.length, tx, titleBase + dp(20f), text)
        drawBars(c, barsRight, titleBase + dp(4f), dp(20f), m.accent, m.playing, a)

        // Progress bar
        val progY = artRect.bottom + dp(26f)
        text.textSize = sp(12f)
        text.typeface = Typeface.DEFAULT
        text.color = alphaOf(0xFF9A9AA0.toInt(), a)
        val pos = m.currentPosition()
        val dur = m.duration
        val left = formatTime(pos)
        val right = if (dur > 0) "-" + formatTime(dur - pos) else "--:--"
        val tw = text.measureText("-00:00") + dp(4f)
        val base = progY - (text.ascent() + text.descent()) / 2
        c.drawText(left, r.left + pad, base, text)
        text.textAlign = Paint.Align.RIGHT
        c.drawText(right, r.right - pad, base, text)
        text.textAlign = Paint.Align.LEFT
        val bx0 = r.left + pad + tw + dp(6f)
        val bx1 = r.right - pad - tw - dp(6f)
        val bh = dp(6f)
        fill.color = alphaOf(0xFF3A3A3C.toInt(), a)
        tmp2.set(bx0, progY - bh / 2, bx1, progY + bh / 2)
        c.drawRoundRect(tmp2, bh / 2, bh / 2, fill)
        val frac = if (dur > 0) (pos.toFloat() / dur).coerceIn(0f, 1f) else 0f
        fill.color = alphaOf(Color.WHITE, a)
        tmp2.set(bx0, progY - bh / 2, bx0 + (bx1 - bx0) * frac, progY + bh / 2)
        if (tmp2.width() > 0f) c.drawRoundRect(tmp2, bh / 2, bh / 2, fill)

        // Controls
        val cy = progY + dp(42f)
        val gapX = dp(84f)
        val cx = r.centerX()
        val white = alphaOf(Color.WHITE, a)
        drawSkip(c, cx - gapX, cy, dp(13f), forward = false, color = white)
        if (m.playing) drawPause(c, cx, cy, dp(17f), white) else drawPlay(c, cx, cy, dp(17f), white)
        drawSkip(c, cx + gapX, cy, dp(13f), forward = true, color = white)

        if (record) {
            val hs = dp(30f)
            hitPrev.set(cx - gapX - hs, cy - hs, cx - gapX + hs, cy + hs)
            hitPlay.set(cx - hs, cy - hs, cx + hs, cy + hs)
            hitNext.set(cx + gapX - hs, cy - hs, cx + gapX + hs, cy + hs)
            hitBar.set(bx0, progY - dp(16f), bx1, progY + dp(16f))
            hitHeader.set(r.left, r.top, r.right, artRect.bottom + dp(6f))
        }
    }

    // ---- tiny vector icons ----

    private fun drawPlay(c: Canvas, cx: Float, cy: Float, s: Float, color: Int) {
        fill.color = color
        iconPath.reset()
        iconPath.moveTo(cx - s * 0.6f, cy - s)
        iconPath.lineTo(cx + s, cy)
        iconPath.lineTo(cx - s * 0.6f, cy + s)
        iconPath.close()
        c.drawPath(iconPath, fill)
    }

    private fun drawPause(c: Canvas, cx: Float, cy: Float, s: Float, color: Int) {
        fill.color = color
        val bw = s * 0.42f
        val rr = bw * 0.3f
        tmp2.set(cx - s * 0.6f, cy - s, cx - s * 0.6f + bw, cy + s)
        c.drawRoundRect(tmp2, rr, rr, fill)
        tmp2.set(cx + s * 0.6f - bw, cy - s, cx + s * 0.6f, cy + s)
        c.drawRoundRect(tmp2, rr, rr, fill)
    }

    private fun drawSkip(c: Canvas, cx: Float, cy: Float, s: Float, forward: Boolean, color: Int) {
        fill.color = color
        val d = if (forward) 1f else -1f
        for (i in 0..1) {
            val ox = cx + d * (i * s - s * 0.5f) - d * s * 0.5f
            iconPath.reset()
            iconPath.moveTo(ox, cy - s * 0.8f)
            iconPath.lineTo(ox + d * s, cy)
            iconPath.lineTo(ox, cy + s * 0.8f)
            iconPath.close()
            c.drawPath(iconPath, fill)
        }
    }

    private fun drawBolt(c: Canvas, r: RectF, color: Int) {
        fill.color = color
        iconPath.reset()
        iconPath.moveTo(r.left + r.width() * 0.62f, r.top)
        iconPath.lineTo(r.left, r.top + r.height() * 0.58f)
        iconPath.lineTo(r.left + r.width() * 0.46f, r.top + r.height() * 0.58f)
        iconPath.lineTo(r.left + r.width() * 0.36f, r.bottom)
        iconPath.lineTo(r.right, r.top + r.height() * 0.4f)
        iconPath.lineTo(r.left + r.width() * 0.54f, r.top + r.height() * 0.4f)
        iconPath.close()
        c.drawPath(iconPath, fill)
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
                Kind.MEDIA, Kind.PLAYER -> host.media()?.openApp()
                else -> host.openSettings()
            }
            buzz()
        }

        override fun onFling(e1: MotionEvent?, e2: MotionEvent, vx: Float, vy: Float): Boolean {
            if (abs(vy) < abs(vx)) return false
            if (vy < 0) {
                // Swipe up: tuck it away.
                when (to.kind) {
                    Kind.NOTIF, Kind.ALERT -> dismissTransient()
                    Kind.PLAYER -> {
                        expanded = false
                        evaluate()
                    }
                    else -> Unit
                }
            } else if (to.kind == Kind.MEDIA) {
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
        main.postDelayed(collapse, 9000L)
    }

    private fun onTap(x: Float, y: Float) {
        when (to.kind) {
            Kind.MEDIA -> expand()
            Kind.ALERT -> dismissTransient()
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
                    hitBar.contains(x, y) -> {
                        val d = media?.duration ?: 0L
                        if (d > 0) {
                            val f = ((x - hitBar.left) / hitBar.width()).coerceIn(0f, 1f)
                            mw?.seekTo((d * f).toLong())
                        }
                    }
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
            Kind.IDLE -> {
                if (media != null && showMedia) expand()
            }
            Kind.HIDDEN -> Unit
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_OUTSIDE) {
            when (to.kind) {
                Kind.PLAYER -> {
                    expanded = false
                    evaluate()
                }
                else -> Unit
            }
            return false
        }
        if (e.actionMasked == MotionEvent.ACTION_DOWN) {
            val cx = width / 2f
            val inside = abs(e.x - cx) <= to.w / 2 + dp(6f) && e.y >= topY - dp(6f) && e.y <= topY + to.h + dp(6f)
            if (!inside || to.alpha <= 0f) {
                if (to.kind == Kind.PLAYER) {
                    expanded = false
                    evaluate()
                }
                return false
            }
        }
        return gestures.onTouchEvent(e)
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        animator?.removeAllListeners()
        animator?.cancel()
        main.removeCallbacksAndMessages(null)
    }

    private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t

    companion object {
        const val PAUSE_LINGER_MS = 20_000L
    }
}
