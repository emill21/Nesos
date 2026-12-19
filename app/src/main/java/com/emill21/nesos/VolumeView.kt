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
import android.view.MotionEvent
import android.view.View
import android.view.animation.OvershootInterpolator
import android.view.animation.PathInterpolator
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The volume slider that squeezes out of the screen edge right next to the
 * physical volume buttons, like a drop of liquid, and slides back in when done.
 */
@SuppressLint("ViewConstructor")
class VolumeView(context: Context, private val onTouchable: (Boolean) -> Unit) : View(context) {

    private val d = resources.displayMetrics.density
    private fun dp(v: Float) = v * d
    private val main = Handler(Looper.getMainLooper())
    private val audio = context.getSystemService(AudioManager::class.java)

    // Which edge the buttons are on: +1 right, -1 left.
    var side = 1

    private var stream = AudioManager.STREAM_MUSIC
    private var label = "Media"
    private var level = 0
    private var maxLevel = 15
    private var shownFrac = 0f

    private var target = 0f
    private var fromP = 0f
    private var startAt = 0L
    private var dragging = false
    private var downY = 0f
    private var moved = false

    private val openEase = OvershootInterpolator(1.4f)
    private val closeEase = PathInterpolator(0.4f, 0f, 0.6f, 1f)

    private val bg = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create("sans-serif", Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }
    private val path = Path()
    private val pill = RectF()
    private val tmp = RectF()
    private val ringBtn = RectF()

    private val hide = Runnable { setShown(false) }

    private fun p(): Float {
        val dur = if (target > fromP) 420f else 280f
        val e = ((SystemClock.uptimeMillis() - startAt) / dur).coerceIn(0f, 1f)
        val k = if (target > fromP) openEase.getInterpolation(e) else closeEase.getInterpolation(e)
        return fromP + (target - fromP) * k
    }

    private fun animating() = SystemClock.uptimeMillis() - startAt < 440

    private fun setShown(show: Boolean) {
        val t = if (show) 1f else 0f
        if (t == target) return
        fromP = p()
        target = t
        startAt = SystemClock.uptimeMillis()
        onTouchable(show)
        invalidate()
    }

    /** A volume button was pressed (or held): show where it is now. */
    fun show(stream: Int, level: Int, max: Int, label: String) {
        this.stream = stream
        this.level = level
        this.maxLevel = max(1, max)
        this.label = label
        setShown(true)
        main.removeCallbacks(hide)
        main.postDelayed(hide, 2200L)
        invalidate()
    }

    fun dismiss() {
        main.removeCallbacks(hide)
        setShown(false)
    }

    override fun onDraw(c: Canvas) {
        val pr = p()
        if (pr <= 0.001f && target == 0f) return
        val w = width.toFloat()
        val h = height.toFloat()
        val edge = if (side > 0) w else 0f

        val pw = dp(54f)
        val ph = dp(210f)
        val cy = h / 2 - dp(24f)
        val gap = dp(14f)
        // Finished position.
        val restOuter = edge - side * gap
        // Grows out of the edge: width first, then height; overshoots a touch.
        val wNow = pw * pr.coerceAtLeast(0f)
        val hNow = ph * (0.45f + 0.55f * pr.coerceIn(0f, 1.2f))
        val outer = edge - side * gap * pr.coerceIn(0f, 1.1f)
        val inner = outer - side * wNow
        pill.set(min(outer, inner), cy - hNow / 2, max(outer, inner), cy + hNow / 2)
        val r = min(pill.width(), pill.height()) / 2

        val a = pr.coerceIn(0f, 1f)
        bg.color = Color.argb((235 * a).toInt(), 20, 20, 26)

        // Liquid neck back to the edge (the button) while it squeezes out.
        val k = (1f - pr).coerceIn(0f, 1f)
        if (k > 0.02f && pill.width() > 1f) {
            val waist = pill.height() * 0.5f * k * k
            val x0 = edge + side * dp(4f)
            val x1 = if (side > 0) pill.right - dp(4f) else pill.left + dp(4f)
            val hh = pill.height() * 0.7f
            val xm = (x0 + x1) / 2
            path.reset()
            path.moveTo(x0, cy - hh / 2)
            path.cubicTo(x0 + (xm - x0) * 0.6f, cy - hh / 2, xm, cy - waist / 2, xm, cy - waist / 2)
            path.cubicTo(xm, cy - waist / 2, x1, cy - hh / 2, x1, cy - hh / 2)
            path.lineTo(x1, cy + hh / 2)
            path.cubicTo(x1, cy + hh / 2, xm, cy + waist / 2, xm, cy + waist / 2)
            path.cubicTo(xm, cy + waist / 2, x0 + (xm - x0) * 0.6f, cy + hh / 2, x0, cy + hh / 2)
            path.close()
            c.drawPath(path, bg)
        }

        c.drawRoundRect(pill, r, r, bg)
        stroke.strokeWidth = dp(1f)
        stroke.color = Color.argb((40 * a).toInt(), 255, 255, 255)
        c.drawRoundRect(pill, r, r, stroke)

        // Level fill from the bottom, eased.
        val targetFrac = level / maxLevel.toFloat()
        shownFrac += (targetFrac - shownFrac) * 0.35f
        val moving = abs(targetFrac - shownFrac) > 0.002f
        if (!moving) shownFrac = targetFrac
        c.save()
        path.reset()
        path.addRoundRect(pill, r, r, Path.Direction.CW)
        c.clipPath(path)
        val fillTop = pill.bottom - pill.height() * shownFrac
        fill.color = Color.argb((255 * a).toInt(), 255, 255, 255)
        c.drawRect(pill.left, fillTop, pill.right, pill.bottom, fill)
        c.restore()

        if (pr > 0.5f) {
            val ca = ((pr - 0.5f) / 0.5f).coerceIn(0f, 1f)
            // Speaker icon at the bottom: dark on the white fill.
            val iy = pill.bottom - dp(24f)
            val onFill = iy > fillTop
            drawSpeaker(c, pill.centerX(), iy, dp(7f), level, if (onFill) Color.argb((255 * ca).toInt(), 20, 20, 26) else Color.argb((255 * ca).toInt(), 255, 255, 255))
            // Percentage at the top.
            val pct = (targetFrac * 100).roundToInt()
            text.textSize = dp(13f)
            val ty = pill.top + dp(24f)
            text.color = if (ty > fillTop) Color.argb((255 * ca).toInt(), 20, 20, 26) else Color.argb((255 * ca).toInt(), 255, 255, 255)
            c.drawText("$pct", pill.centerX(), ty, text)
            // Stream name above the pill.
            text.textSize = dp(11f)
            text.color = Color.argb((200 * ca).toInt(), 255, 255, 255)
            fill.color = Color.argb((180 * ca).toInt(), 20, 20, 26)
            val lw = text.measureText(label) + dp(16f)
            tmp.set(pill.centerX() - lw / 2, pill.top - dp(30f), pill.centerX() + lw / 2, pill.top - dp(8f))
            c.drawRoundRect(tmp, dp(11f), dp(11f), fill)
            c.drawText(label, pill.centerX(), tmp.centerY() + dp(4f), text)

            // Ring mode button under the pill.
            val bs = dp(44f)
            ringBtn.set(pill.centerX() - bs / 2, pill.bottom + dp(12f), pill.centerX() + bs / 2, pill.bottom + dp(12f) + bs)
            fill.color = Color.argb((235 * ca).toInt(), 20, 20, 26)
            c.drawOval(ringBtn, fill)
            drawRingMode(c, ringBtn.centerX(), ringBtn.centerY(), dp(8f), ca)
        } else ringBtn.setEmpty()

        if (animating() || moving || target == 1f && pr < 1f) postInvalidateOnAnimation()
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
        stroke.strokeCap = Paint.Cap.ROUND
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
        // A simple bell.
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

    private fun setFromY(y: Float) {
        if (pill.height() <= 0f) return
        val f = ((pill.bottom - y) / pill.height()).coerceIn(0f, 1f)
        val lvl = (f * maxLevel).roundToInt()
        try {
            audio?.setStreamVolume(stream, lvl, 0)
        } catch (_: Exception) {
        }
        level = audio?.getStreamVolume(stream) ?: lvl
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
                tmp.set(pill)
                tmp.inset(-dp(14f), -dp(14f))
                if (!ringBtn.isEmpty && ringBtn.contains(e.x, e.y)) return true
                if (!tmp.contains(e.x, e.y)) {
                    dismiss()
                    return false
                }
                dragging = true
                moved = false
                downY = e.y
                return true
            }
            MotionEvent.ACTION_MOVE -> if (dragging) {
                if (abs(e.y - downY) > dp(4f)) moved = true
                if (moved) setFromY(e.y)
                return true
            }
            MotionEvent.ACTION_UP -> {
                if (!ringBtn.isEmpty && ringBtn.contains(e.x, e.y) && !dragging) {
                    cycleRinger()
                } else if (dragging && !moved) {
                    // A tap: on the icon mutes / unmutes, elsewhere jumps to that level.
                    if (e.y > pill.bottom - dp(48f)) toggleMute() else setFromY(e.y)
                } else if (dragging) setFromY(e.y)
                dragging = false
                main.postDelayed(hide, 2200L)
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                dragging = false
                main.postDelayed(hide, 2200L)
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
            // Silent needs Do Not Disturb access; skip back to ring.
            try {
                am.ringerMode = AudioManager.RINGER_MODE_NORMAL
            } catch (_: Exception) {
            }
        }
        invalidate()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        main.removeCallbacksAndMessages(null)
    }
}
