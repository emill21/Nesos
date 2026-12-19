package com.emill21.nesos

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.MotionEvent
import android.view.View
import android.view.animation.OvershootInterpolator
import android.view.animation.PathInterpolator
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * The volume slider beside the physical buttons.
 *  - Every press pushes a little drop out of the button that flows into the slider.
 *  - The fill sloshes like liquid when the level changes.
 *  - Hitting the top or bottom stretches the slider like rubber.
 *  - Tap ⋯ to fan out Ring, Alarm and Call sliders.
 */
@SuppressLint("ViewConstructor")
class VolumeView(context: Context, private val onTouchable: (Boolean) -> Unit) : View(context) {

    private val d = resources.displayMetrics.density
    private fun dp(v: Float) = v * d
    private val main = Handler(Looper.getMainLooper())
    private val audio = context.getSystemService(AudioManager::class.java)

    /** +1 when the buttons are on the right edge, -1 on the left. */
    var side = 1

    private class Slider(val stream: Int, val label: String) {
        var shown = 0f
        val rect = RectF()
    }

    private var stream = AudioManager.STREAM_MUSIC
    private var label = "Media"
    private var level = 0
    private var maxLevel = 15
    private var shownFrac = 0f

    private val extras = listOf(
        Slider(AudioManager.STREAM_RING, "Ring"),
        Slider(AudioManager.STREAM_ALARM, "Alarm"),
        Slider(AudioManager.STREAM_VOICE_CALL, "Call"),
    )
    private var expanded = false
    private var expandAt = 0L

    private var target = 0f
    private var fromP = 0f
    private var startAt = 0L

    // A drop per press: when it left the button, and from where (up or down button).
    private class Drop(val at: Long, val yFrac: Float)
    private val drops = ArrayList<Drop>()

    private var sloshAt = 0L
    private var sloshDir = 1f
    private var bandAt = 0L
    private var bandDir = 1

    private var dragging: Slider? = null
    private var draggingMain = false
    private var downY = 0f
    private var moved = false

    private val openEase = OvershootInterpolator(1.4f)
    private val closeEase = PathInterpolator(0.4f, 0f, 0.6f, 1f)
    private val smooth = PathInterpolator(0.25f, 0.1f, 0.05f, 1f)

    private val bg = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create("sans-serif", Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }
    private val path = Path()
    private val pill = RectF()
    private val tmp = RectF()
    private val ringBtn = RectF()
    private val moreBtn = RectF()

    private val hide = Runnable { setShown(false) }

    private fun now() = SystemClock.uptimeMillis()

    private fun p(): Float {
        val dur = if (target > fromP) 420f else 300f
        val e = ((now() - startAt) / dur).coerceIn(0f, 1f)
        val k = if (target > fromP) openEase.getInterpolation(e) else closeEase.getInterpolation(e)
        return fromP + (target - fromP) * k
    }

    private fun setShown(show: Boolean) {
        val t = if (show) 1f else 0f
        if (t == target) return
        fromP = p()
        target = t
        startAt = now()
        if (!show) expanded = false
        onTouchable(show)
        invalidate()
    }

    private fun scheduleHide() {
        main.removeCallbacks(hide)
        main.postDelayed(hide, if (expanded) 4000L else 2200L)
    }

    /**
     * A volume button was pressed. [dir] is +1 for up, -1 for down; [changed] is false
     * when the level was already at the top or bottom (then the slider stretches).
     */
    fun show(stream: Int, level: Int, max: Int, label: String, dir: Int = 0, changed: Boolean = true) {
        val wasShown = target == 1f
        this.stream = stream
        if (level != this.level) {
            sloshAt = now()
            sloshDir = if (level > this.level) 1f else -1f
        }
        this.level = level
        this.maxLevel = max(1, max)
        this.label = label
        if (dir != 0) {
            // The up button sits above the down button: drops come out of the one you pressed.
            drops.add(Drop(now() + if (wasShown) 0 else 140, if (dir > 0) 0.32f else 0.68f))
            if (drops.size > 6) drops.removeAt(0)
            if (!changed) {
                bandAt = now()
                bandDir = dir
            }
        }
        setShown(true)
        scheduleHide()
        invalidate()
    }

    fun dismiss() {
        main.removeCallbacks(hide)
        setShown(false)
    }

    // ------------------------------------------------------------ drawing

    override fun onDraw(c: Canvas) {
        val pr = p()
        if (pr <= 0.001f && target == 0f) return
        val w = width.toFloat()
        val h = height.toFloat()
        val edge = if (side > 0) w else 0f
        val t = now()
        var busy = t - startAt < 460

        val pw = dp(56f)
        var ph = dp(214f)
        val cy = h / 2 - dp(26f)
        val gap = dp(14f)

        // Rubber band at the limits: stretch towards the pressed end, then spring back.
        var bandTop = 0f
        var bandBottom = 0f
        val bq = (t - bandAt) / 380f
        if (bq in 0f..1f) {
            val k = sin(PI.toFloat() * bq) * (1f - bq) * dp(16f)
            if (bandDir > 0) bandTop = k else bandBottom = k
            busy = true
        }

        val wNow = pw * pr.coerceAtLeast(0f)
        val hNow = ph * (0.45f + 0.55f * pr.coerceIn(0f, 1.2f))
        val outer = edge - side * gap * pr.coerceIn(0f, 1.1f)
        val inner = outer - side * wNow
        pill.set(min(outer, inner), cy - hNow / 2 - bandTop, max(outer, inner), cy + hNow / 2 + bandBottom)
        ph = pill.height()
        val r = min(pill.width(), pill.height()) / 2

        val a = pr.coerceIn(0f, 1f)
        bg.color = Color.argb((238 * a).toInt(), 20, 20, 26)

        // Opening: the whole slider squeezes out of the edge on a liquid neck.
        val k0 = (1f - pr).coerceIn(0f, 1f)
        if (k0 > 0.02f && pill.width() > 1f) {
            bridge(c, edge + side * dp(4f), pill.height() * 0.7f, if (side > 0) pill.right - dp(4f) else pill.left + dp(4f), pill.height() * 0.7f, k0, cy)
        }

        // Each press: a drop leaves the button and flows into the slider.
        val it = drops.iterator()
        var squeeze = 0f
        while (it.hasNext()) {
            val dr = it.next()
            val q = (t - dr.at) / 460f
            if (q > 1f) {
                it.remove()
                continue
            }
            if (q < 0f) {
                busy = true
                continue
            }
            busy = true
            val e = smooth.getInterpolation(q)
            val dy = pill.top + pill.height() * dr.yFrac
            val startX = edge + side * dp(2f)
            val endX = if (side > 0) pill.right - dp(6f) else pill.left + dp(6f)
            val dx = startX + (endX - startX) * e
            val rad = dp(9f) * (1f - 0.35f * e)
            // Leaving the button: a neck back to the edge that pinches off.
            if (q < 0.4f) {
                val kk = 1f - q / 0.4f
                bridge(c, startX + side * dp(2f), rad * 2.4f, dx, rad * 2f, kk, dy)
            }
            // Arriving: it melts into the slider.
            if (q > 0.55f) {
                val kk = (q - 0.55f) / 0.45f
                bridge(c, dx, rad * 2f, endX, rad * 2.6f, kk, dy)
                squeeze = max(squeeze, sin(PI.toFloat() * kk) * dp(3f))
            }
            bg.color = Color.argb((238 * a).toInt(), 20, 20, 26)
            c.drawCircle(dx, dy, rad, bg)
        }
        if (squeeze > 0f) {
            // The slider bulges a touch as the drop joins it.
            if (side > 0) pill.right += squeeze else pill.left -= squeeze
        }

        bg.color = Color.argb((238 * a).toInt(), 20, 20, 26)
        c.drawRoundRect(pill, r, r, bg)
        stroke.strokeWidth = dp(1f)
        stroke.color = Color.argb((42 * a).toInt(), 255, 255, 255)
        c.drawRoundRect(pill, r, r, stroke)

        // Liquid fill with a surface that sloshes after a change.
        val targetFrac = level / maxLevel.toFloat()
        shownFrac += (targetFrac - shownFrac) * 0.3f
        val moving = abs(targetFrac - shownFrac) > 0.002f
        if (!moving) shownFrac = targetFrac
        val sq = (t - sloshAt) / 900f
        val amp = if (sq in 0f..1f) dp(5f) * exp(-sq * 3.5f) else 0f
        if (amp > 0.1f) busy = true
        c.save()
        path.reset()
        path.addRoundRect(pill, r, r, Path.Direction.CW)
        c.clipPath(path)
        val fillTop = pill.bottom - pill.height() * shownFrac
        fill.color = Color.argb((255 * a).toInt(), 255, 255, 255)
        path.reset()
        path.moveTo(pill.left, pill.bottom)
        val steps = 12
        for (i in 0..steps) {
            val fx = i / steps.toFloat()
            val x = pill.left + pill.width() * fx
            val y = fillTop + amp * sloshDir * sin(fx * PI.toFloat() * 2f + t / 90f)
            path.lineTo(x, y)
        }
        path.lineTo(pill.right, pill.bottom)
        path.close()
        c.drawPath(path, fill)
        c.restore()

        if (pr > 0.5f) {
            val ca = ((pr - 0.5f) / 0.5f).coerceIn(0f, 1f)
            val dark = Color.argb((255 * ca).toInt(), 20, 20, 26)
            val light = Color.argb((255 * ca).toInt(), 255, 255, 255)
            val iy = pill.bottom - dp(24f)
            drawSpeaker(c, pill.centerX(), iy, dp(7f), level, if (iy > fillTop) dark else light)
            val pct = (targetFrac * 100).roundToInt()
            text.textSize = dp(13f)
            val ty = pill.top + dp(26f)
            text.color = if (ty > fillTop) dark else light
            c.drawText("$pct", pill.centerX(), ty, text)

            // Stream name.
            text.textSize = dp(11f)
            text.color = Color.argb((210 * ca).toInt(), 255, 255, 255)
            fill.color = Color.argb((190 * ca).toInt(), 20, 20, 26)
            val lw = text.measureText(label) + dp(16f)
            tmp.set(pill.centerX() - lw / 2, pill.top - dp(30f), pill.centerX() + lw / 2, pill.top - dp(8f))
            c.drawRoundRect(tmp, dp(11f), dp(11f), fill)
            c.drawText(label, pill.centerX(), tmp.centerY() + dp(4f), text)

            // Ring mode and "more" buttons under the slider.
            val bs = dp(42f)
            ringBtn.set(pill.centerX() - bs / 2, pill.bottom + dp(12f), pill.centerX() + bs / 2, pill.bottom + dp(12f) + bs)
            moreBtn.set(ringBtn.left, ringBtn.bottom + dp(8f), ringBtn.right, ringBtn.bottom + dp(8f) + bs)
            fill.color = Color.argb((238 * ca).toInt(), 20, 20, 26)
            c.drawOval(ringBtn, fill)
            drawRingMode(c, ringBtn.centerX(), ringBtn.centerY(), dp(8f), ca)
            fill.color = Color.argb((238 * ca).toInt(), if (expanded) 255 else 20, if (expanded) 255 else 20, if (expanded) 255 else 26)
            c.drawOval(moreBtn, fill)
            fill.color = if (expanded) Color.argb((255 * ca).toInt(), 20, 20, 26) else light
            for (i in -1..1) c.drawCircle(moreBtn.centerX() + i * dp(6f), moreBtn.centerY(), dp(2f), fill)
        } else {
            ringBtn.setEmpty()
            moreBtn.setEmpty()
        }

        // More sliders fanning out beside the main one.
        val ex = smooth.getInterpolation(((t - expandAt) / 360f).coerceIn(0f, 1f))
        val showExtras = if (expanded) ex else 1f - ex
        if (t - expandAt < 380) busy = true
        if (showExtras > 0.01f && pr > 0.5f) {
            for ((i, sl) in extras.withIndex()) {
                val stagger = ((showExtras * 1.3f) - i * 0.15f).coerceIn(0f, 1f)
                if (stagger <= 0f) {
                    sl.rect.setEmpty()
                    continue
                }
                val ew = dp(40f)
                val eh = pill.height() * 0.82f * (0.5f + 0.5f * stagger)
                val step = (ew + dp(10f)) * (i + 1)
                val ox = if (side > 0) pill.left - dp(10f) - step + ew else pill.right + dp(10f) + step - ew
                val x0 = if (side > 0) ox - ew + (1f - stagger) * step else ox - (1f - stagger) * step
                sl.rect.set(x0, pill.centerY() - eh / 2 + pill.height() * 0.06f, x0 + ew, pill.centerY() + eh / 2 + pill.height() * 0.06f)
                val er = ew / 2
                bg.color = Color.argb((238 * a * stagger).toInt(), 20, 20, 26)
                c.drawRoundRect(sl.rect, er, er, bg)
                val mx = max(1, audio?.getStreamMaxVolume(sl.stream) ?: 7)
                val lv = audio?.getStreamVolume(sl.stream) ?: 0
                sl.shown += (lv / mx.toFloat() - sl.shown) * 0.3f
                c.save()
                path.reset()
                path.addRoundRect(sl.rect, er, er, Path.Direction.CW)
                c.clipPath(path)
                fill.color = Color.argb((235 * a * stagger).toInt(), 255, 255, 255)
                c.drawRect(sl.rect.left, sl.rect.bottom - sl.rect.height() * sl.shown, sl.rect.right, sl.rect.bottom, fill)
                c.restore()
                text.textSize = dp(10f)
                text.color = Color.argb((220 * stagger).toInt(), 255, 255, 255)
                fill.color = Color.argb((190 * stagger).toInt(), 20, 20, 26)
                val lw = text.measureText(sl.label) + dp(12f)
                tmp.set(sl.rect.centerX() - lw / 2, sl.rect.top - dp(24f), sl.rect.centerX() + lw / 2, sl.rect.top - dp(6f))
                c.drawRoundRect(tmp, dp(9f), dp(9f), fill)
                c.drawText(sl.label, sl.rect.centerX(), tmp.centerY() + dp(3.5f), text)
            }
        } else extras.forEach { it.rect.setEmpty() }

        if (busy || moving || (target == 1f && pr < 1f) || drops.isNotEmpty()) postInvalidateOnAnimation()
    }

    /** A liquid neck between two points on the same row; [k] = 1 joined, 0 snapped. */
    private fun bridge(c: Canvas, x0: Float, h0: Float, x1: Float, h1: Float, k: Float, cy: Float) {
        val waist = min(h0, h1) * 0.55f * k * k
        if (waist < dp(0.6f) || abs(x1 - x0) < dp(1f)) return
        val xm = (x0 + x1) / 2
        path.reset()
        path.moveTo(x0, cy - h0 / 2)
        path.cubicTo(x0 + (xm - x0) * 0.6f, cy - h0 / 2, xm - (xm - x0) * 0.3f, cy - waist / 2, xm, cy - waist / 2)
        path.cubicTo(xm + (x1 - xm) * 0.3f, cy - waist / 2, x1 - (x1 - xm) * 0.6f, cy - h1 / 2, x1, cy - h1 / 2)
        path.lineTo(x1, cy + h1 / 2)
        path.cubicTo(x1 - (x1 - xm) * 0.6f, cy + h1 / 2, xm + (x1 - xm) * 0.3f, cy + waist / 2, xm, cy + waist / 2)
        path.cubicTo(xm - (xm - x0) * 0.3f, cy + waist / 2, x0 + (xm - x0) * 0.6f, cy + h0 / 2, x0, cy + h0 / 2)
        path.close()
        c.drawPath(path, bg)
    }

    private fun drawSpeaker(c: Canvas, x: Float, cy: Float, s: Float, lvl: Int, color: Int) {
        fill.color = color
        path.reset()
        path.moveTo(x - s, cy - s * 0.35f)
        path.lineTo(x - s * 0.45f, cy - s * 0.35f)
        path.lineTo(x + s * 0.15f, cy - s * 0.9f)
        path.lineTo(x + s * 0.15f, cy + s * 0.9f)
        path.lineTo(x - s * 0.45f, cy + s * 0.35f)
        path.lineTo(x - s, cy + s * 0.35f)
        path.close()
        c.drawPath(path, fill)
        stroke.color = color
        stroke.strokeWidth = dp(1.5f)
        if (lvl == 0) {
            c.drawLine(x + s * 0.45f, cy - s * 0.4f, x + s * 1.15f, cy + s * 0.4f, stroke)
            c.drawLine(x + s * 1.15f, cy - s * 0.4f, x + s * 0.45f, cy + s * 0.4f, stroke)
        } else {
            for (i in 1..2) {
                val rr = s * 0.45f * i
                tmp.set(x + s * 0.2f - rr, cy - rr, x + s * 0.2f + rr, cy + rr)
                c.drawArc(tmp, -45f, 90f, false, stroke)
            }
        }
    }

    private fun drawRingMode(c: Canvas, x: Float, y: Float, s: Float, a: Float) {
        val mode = audio?.ringerMode ?: AudioManager.RINGER_MODE_NORMAL
        val col = when (mode) {
            AudioManager.RINGER_MODE_SILENT -> Color.argb((255 * a).toInt(), 255, 159, 10)
            AudioManager.RINGER_MODE_VIBRATE -> Color.argb((255 * a).toInt(), 191, 90, 242)
            else -> Color.argb((255 * a).toInt(), 255, 255, 255)
        }
        fill.color = col
        path.reset()
        path.moveTo(x - s * 0.75f, y + s * 0.45f)
        path.quadTo(x - s * 0.7f, y - s * 0.9f, x, y - s * 0.95f)
        path.quadTo(x + s * 0.7f, y - s * 0.9f, x + s * 0.75f, y + s * 0.45f)
        path.close()
        c.drawPath(path, fill)
        c.drawCircle(x, y + s * 0.7f, s * 0.2f, fill)
        if (mode != AudioManager.RINGER_MODE_NORMAL) {
            stroke.color = col
            stroke.strokeWidth = dp(1.8f)
            c.drawLine(x - s, y - s, x + s, y + s, stroke)
        }
    }

    // ------------------------------------------------------------ touch

    private fun tick() {
        if (!Prefs.bool(context, Prefs.HAPTICS)) return
        try {
            context.getSystemService(Vibrator::class.java)?.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK))
        } catch (_: Exception) {
        }
    }

    private fun setFromY(sl: Slider?, rect: RectF, y: Float) {
        if (rect.height() <= 0f) return
        val f = ((rect.bottom - y) / rect.height()).coerceIn(0f, 1f)
        val st = sl?.stream ?: stream
        val mx = max(1, audio?.getStreamMaxVolume(st) ?: maxLevel)
        val lvl = (f * mx).roundToInt()
        val before = audio?.getStreamVolume(st) ?: -1
        try {
            audio?.setStreamVolume(st, lvl, 0)
        } catch (_: Exception) {
        }
        val after = audio?.getStreamVolume(st) ?: lvl
        if (after != before) tick()
        if (sl == null) {
            if (after != level) {
                sloshAt = now()
                sloshDir = if (after > level) 1f else -1f
            }
            level = after
        }
        invalidate()
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (target == 0f) return false
        when (e.actionMasked) {
            MotionEvent.ACTION_OUTSIDE -> {
                dismiss()
                return false
            }
            MotionEvent.ACTION_DOWN -> {
                main.removeCallbacks(hide)
                moved = false
                downY = e.y
                dragging = null
                draggingMain = false
                if (!ringBtn.isEmpty && ringBtn.contains(e.x, e.y)) return true
                if (!moreBtn.isEmpty && moreBtn.contains(e.x, e.y)) return true
                extras.firstOrNull { !it.rect.isEmpty && RectF(it.rect).apply { inset(-dp(6f), -dp(6f)) }.contains(e.x, e.y) }?.let {
                    dragging = it
                    return true
                }
                tmp.set(pill)
                tmp.inset(-dp(14f), -dp(14f))
                if (!tmp.contains(e.x, e.y)) {
                    dismiss()
                    return false
                }
                draggingMain = true
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (abs(e.y - downY) > dp(4f)) moved = true
                if (moved) {
                    dragging?.let { setFromY(it, it.rect, e.y) }
                    if (draggingMain) setFromY(null, pill, e.y)
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                when {
                    dragging == null && !draggingMain && !ringBtn.isEmpty && ringBtn.contains(e.x, e.y) -> cycleRinger()
                    dragging == null && !draggingMain && !moreBtn.isEmpty && moreBtn.contains(e.x, e.y) -> {
                        expanded = !expanded
                        expandAt = now()
                        tick()
                        invalidate()
                    }
                    dragging != null -> dragging?.let { setFromY(it, it.rect, e.y) }
                    draggingMain && !moved -> if (e.y > pill.bottom - dp(48f)) toggleMute() else setFromY(null, pill, e.y)
                    draggingMain -> setFromY(null, pill, e.y)
                }
                dragging = null
                draggingMain = false
                scheduleHide()
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                dragging = null
                draggingMain = false
                scheduleHide()
            }
        }
        return true
    }

    private fun toggleMute() {
        try {
            audio?.adjustStreamVolume(stream, AudioManager.ADJUST_TOGGLE_MUTE, 0)
        } catch (_: Exception) {
        }
        level = audio?.getStreamVolume(stream) ?: level
        sloshAt = now()
        tick()
        invalidate()
    }

    private fun cycleRinger() {
        val am = audio ?: return
        val next = when (am.ringerMode) {
            AudioManager.RINGER_MODE_NORMAL -> AudioManager.RINGER_MODE_VIBRATE
            AudioManager.RINGER_MODE_VIBRATE -> AudioManager.RINGER_MODE_SILENT
            else -> AudioManager.RINGER_MODE_NORMAL
        }
        try {
            am.ringerMode = next
        } catch (_: SecurityException) {
            try {
                am.ringerMode = AudioManager.RINGER_MODE_NORMAL
            } catch (_: Exception) {
            }
        }
        tick()
        invalidate()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        main.removeCallbacksAndMessages(null)
    }
}
