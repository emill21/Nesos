package com.emill21.nesos

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Icons that move: they draw themselves when a pill opens, then do something small every few
 * seconds. Everything is drawn in a 24-unit box, like the still icons.
 */
object AnimIcons {
    const val PREFIX = "anim:"

    /** Icon and name, in the order they're offered. */
    val all = listOf(
        "check" to "Check", "check_circle" to "Check ring", "check_badge" to "Check badge",
        "cross" to "X", "cross_circle" to "X ring", "check_cross" to "Check or X",
        "exclaim" to "Alert", "exclaim_two" to "Alert ×2", "exclaim_circle" to "Alert ring", "exclaim_badge" to "Alert badge", "warning" to "Warning",
        "question" to "Question", "question_circle" to "Ask ring", "info" to "Info", "plus" to "Plus", "minus" to "Minus",
        "switch" to "Switch", "switch_check" to "Big switch", "checkbox" to "Checkbox", "radio" to "Radio", "power" to "Power", "slider" to "Sliders",
        "lock" to "Lock", "unlock" to "Unlock", "bell" to "Bell", "heart" to "Heart", "star" to "Star", "sparkle" to "Sparkle", "bolt" to "Bolt",
        "clock" to "Clock", "hourglass" to "Hourglass", "loading" to "Loading", "typing" to "Typing", "sound" to "Sound", "pulse" to "Pulse",
        "wifi_round" to "Round Wi-Fi", "wifi" to "Wi-Fi", "battery" to "Charging", "down" to "Down", "up" to "Up", "refresh" to "Refresh", "eye" to "Eye", "smile" to "Smile",
    )
    private val names = all.toMap()

    /** These show whether the thing turned on or off. */
    val follows = setOf("switch", "switch_check", "checkbox", "radio", "power", "check_cross")

    /** These never rest. */
    private val nonstop = setOf("loading", "typing", "sound", "pulse")

    fun label(name: String): String? = names[name]

    private const val DELAY = 150L
    private const val INTRO = 900L
    private const val REST = 2400L
    private const val AGAIN = 900L
    const val NEVER = Long.MAX_VALUE / 4

    /** An age at which everything has finished and holds still. */
    const val STILL = -2L

    /** Still arriving: worth the smoothest drawing. */
    fun arriving(age: Long) = age in 0 until DELAY + INTRO

    /** How long until the icon moves again; 0 while it's moving. */
    fun wait(name: String, age: Long, repeats: Boolean): Long {
        if (arriving(age)) return 0L
        if (!repeats) return NEVER
        if (name in nonstop) return 0L
        val phase = (age - DELAY - INTRO) % (REST + AGAIN)
        return if (phase < REST) REST - phase else 0L
    }

    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val clear = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
    private val path = Path()
    private val part = Path()
    private val measure = PathMeasure()

    private fun seg(p: Float, a: Float, b: Float) = ((p - a) / (b - a)).coerceIn(0f, 1f)
    private fun out(x: Float) = 1f - (1f - x) * (1f - x) * (1f - x)
    private fun inOut(x: Float) = x * x * (3 - 2 * x)

    /** Goes a little past the end and settles back. */
    private fun back(x: Float): Float {
        val k = x - 1f
        return 1f + 2.7f * k * k * k + 1.7f * k * k
    }

    private fun shade(c: Int, a: Float) = (c and 0xFFFFFF) or ((Color.alpha(c) * a.coerceIn(0f, 1f)).toInt() shl 24)

    /** Draws the part of [path] from [from] to [to] (0 to 1 of its length). */
    private fun trim(c: Canvas, to: Float, from: Float = 0f) {
        if (to <= from) return
        measure.setPath(path, false)
        part.reset()
        // Total first, so a shape of several strokes draws one stroke after the other.
        var total = 0f
        do total += measure.length while (measure.nextContour())
        measure.setPath(path, false)
        var passed = 0f
        do {
            val len = measure.length
            val a = (from * total - passed).coerceIn(0f, len)
            val b = (to * total - passed).coerceIn(0f, len)
            if (b > a) measure.getSegment(a, b, part, true)
            passed += len
        } while (measure.nextContour())
        c.drawPath(part, line)
    }

    private inline fun with(c: Canvas, scale: Float = 1f, turn: Float = 0f, dx: Float = 0f, dy: Float = 0f, px: Float = 12f, py: Float = 12f, block: () -> Unit) {
        c.save()
        c.translate(dx, dy)
        if (turn != 0f) c.rotate(turn, px, py)
        if (scale != 1f) c.scale(scale, scale, px, py)
        block()
        c.restore()
    }

    /** [body] with [holes] cut out of it, so the mark shows whatever is behind the icon. */
    private inline fun punched(c: Canvas, body: () -> Unit, holes: () -> Unit) {
        val n = c.saveLayer(-4f, -4f, 28f, 28f, null)
        body()
        line.xfermode = clear
        fill.xfermode = clear
        holes()
        line.xfermode = null
        fill.xfermode = null
        c.restoreToCount(n)
    }

    private fun checkPath(k: Float = 1f) {
        path.reset()
        path.moveTo(12f - 6.5f * k, 12f + 0.6f * k)
        path.lineTo(12f - 2f * k, 12f + 5f * k)
        path.lineTo(12f + 6.8f * k, 12f - 4.8f * k)
    }

    private fun crossPath(k: Float = 1f) {
        val r = 5.6f * k
        path.reset()
        path.moveTo(12f - r, 12f - r)
        path.lineTo(12f + r, 12f + r)
        path.moveTo(12f + r, 12f - r)
        path.lineTo(12f - r, 12f + r)
    }

    /** The "!" at [x]: the bar drops in, then the dot bounces up under it. */
    private fun exclaim(c: Canvas, x: Float, p: Float, k: Float) {
        val b = out(seg(p, 0f, 0.45f))
        val top = 12f - 8f * k
        val end = 12f + 1.8f * k
        if (b > 0f) c.drawLine(x, top, x, top + (end - top) * b, line)
        val d = seg(p, 0.35f, 0.8f)
        if (d > 0f) c.drawCircle(x, 12f + 7f * k - sin(d * PI.toFloat()) * 3f * k, line.strokeWidth * 0.62f * back(d).coerceAtLeast(0f), fill)
    }

    private fun questionPath(k: Float) {
        path.reset()
        path.moveTo(12f - 4f * k, 12f - 4.2f * k)
        path.cubicTo(12f - 4f * k, 12f - 9.6f * k, 12f + 4.4f * k, 12f - 9.6f * k, 12f + 4.4f * k, 12f - 4.4f * k)
        path.cubicTo(12f + 4.4f * k, 12f - 0.8f * k, 12f, 12f - 1f * k, 12f, 12f + 2.4f * k)
    }

    private fun question(c: Canvas, p: Float, k: Float) {
        questionPath(k)
        trim(c, inOut(seg(p, 0f, 0.65f)))
        val d = seg(p, 0.55f, 0.95f)
        if (d > 0f) c.drawCircle(12f, 12f + 7.4f * k, line.strokeWidth * 0.62f * back(d).coerceAtLeast(0f), fill)
    }

    private fun ring(c: Canvas, p: Float, r: Float = 9.6f) {
        if (p > 0f) c.drawArc(12f - r, 12f - r, 12f + r, 12f + r, -90f, 360f * p, false, line)
    }

    private fun heartPath() {
        path.reset()
        path.moveTo(12f, 20.6f)
        path.cubicTo(5f, 15f, 2.2f, 12f, 2.2f, 8.4f)
        path.cubicTo(2.2f, 5.2f, 4.6f, 3f, 7.4f, 3f)
        path.cubicTo(9.2f, 3f, 11f, 4f, 12f, 5.6f)
        path.cubicTo(13f, 4f, 14.8f, 3f, 16.6f, 3f)
        path.cubicTo(19.4f, 3f, 21.8f, 5.2f, 21.8f, 8.4f)
        path.cubicTo(21.8f, 12f, 19f, 15f, 12f, 20.6f)
        path.close()
    }

    private fun starPath(points: Int, outer: Float, inner: Float, cx: Float = 12f, cy: Float = 12f) {
        path.reset()
        for (i in 0 until points * 2) {
            val a = PI * i / points - PI / 2
            val r = if (i % 2 == 0) outer else inner
            val x = cx + (cos(a) * r).toFloat()
            val y = cy + (sin(a) * r).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
    }

    private fun boltPath() {
        path.reset()
        path.moveTo(13.4f, 2f)
        path.lineTo(5f, 13.4f)
        path.lineTo(11f, 13.4f)
        path.lineTo(10.4f, 22f)
        path.lineTo(19f, 10.2f)
        path.lineTo(13f, 10.2f)
        path.close()
    }

    /**
     * Draws [name] in a square of [s] whose left edge is [x] and middle is [cy].
     * [age]: ms since it appeared, [STILL] for the finished picture, or any other negative number to loop as a sample.
     * [on]: for the ones that follow a state. [repeats]: whether it may move again after arriving.
     */
    fun draw(c: Canvas, name: String, x: Float, cy: Float, s: Float, color: Int, age: Long, now: Long, on: Boolean, repeats: Boolean = true) {
        val p: Float
        var e = 0f // a small repeat, 0 to 1; 0 at rest
        when {
            age == STILL -> p = 1f
            age < 0 -> p = seg((Math.floorMod(now, 2800L)).toFloat(), 100f, 1100f)
            else -> {
                p = seg(age.toFloat(), DELAY.toFloat(), (DELAY + INTRO).toFloat())
                if (repeats && p >= 1f) {
                    val phase = (age - DELAY - INTRO) % (REST + AGAIN)
                    if (phase >= REST) e = (phase - REST).toFloat() / AGAIN
                }
            }
        }
        // For the ones that never rest.
        val t = if (age == STILL || !repeats) 0L else now
        val hump = sin(e * PI.toFloat())
        val pop = 1f + 0.16f * hump
        val shake = sin(e * 6 * PI.toFloat()) * 13f * (1f - e)
        c.save()
        c.translate(x, cy - s / 2)
        c.scale(s / 24f, s / 24f)
        line.color = color
        line.strokeWidth = 2.7f
        fill.color = color
        when (name) {
            "check" -> with(c, 1f + 0.1f * hump) {
                line.strokeWidth = 3.2f
                checkPath(1.25f)
                // On repeats it's drawn over itself again.
                if (e > 0f) {
                    line.color = shade(color, 0.35f)
                    trim(c, 1f)
                    line.color = color
                    trim(c, inOut(seg(e, 0f, 0.7f)))
                } else trim(c, inOut(seg(p, 0.05f, 0.7f)))
            }
            "check_circle" -> with(c, pop) {
                ring(c, inOut(seg(p, 0f, 0.6f)))
                checkPath(0.78f)
                trim(c, out(seg(p, 0.5f, 0.95f)))
            }
            "check_badge" -> with(c, back(seg(p, 0f, 0.5f)).coerceAtLeast(0f) * pop, turn = e * 45f) {
                punched(c, {
                    Shapes.path("cookie", android.graphics.RectF(1f, 1f, 23f, 23f), path)
                    c.drawPath(path, fill)
                }) {
                    c.save()
                    c.rotate(-e * 45f, 12f, 12f)
                    checkPath(0.74f)
                    trim(c, out(seg(p, 0.4f, 0.9f)))
                    c.restore()
                }
            }
            "cross" -> with(c, 1f, turn = inOut(e) * 90f) {
                line.strokeWidth = 3.2f
                crossPath(1.3f)
                trim(c, inOut(seg(p, 0.05f, 0.75f)))
            }
            "cross_circle" -> with(c, 1f, turn = shake) {
                ring(c, inOut(seg(p, 0f, 0.6f)))
                crossPath(0.68f)
                trim(c, out(seg(p, 0.45f, 0.95f)))
            }
            "check_cross" -> if (on) with(c, pop) {
                line.strokeWidth = 3.2f
                checkPath(1.25f)
                trim(c, inOut(seg(p, 0.05f, 0.7f)))
            } else with(c, 1f, turn = shake) {
                line.strokeWidth = 3.2f
                crossPath(1.2f)
                trim(c, inOut(seg(p, 0.05f, 0.75f)))
            }
            "exclaim" -> with(c, 1f, turn = shake, py = 20f) {
                line.strokeWidth = 3.4f
                exclaim(c, 12f, p, 1.1f)
            }
            "exclaim_two" -> {
                line.strokeWidth = 3.2f
                val hop = { k: Float -> -3f * sin(seg(e, k, k + 0.6f) * PI.toFloat()) }
                with(c, dy = hop(0f)) { exclaim(c, 7.6f, seg(p, 0f, 0.8f), 1.05f) }
                with(c, dy = hop(0.3f)) { exclaim(c, 16.4f, seg(p, 0.2f, 1f), 1.05f) }
            }
            "exclaim_circle" -> with(c, 1f, turn = shake) {
                ring(c, inOut(seg(p, 0f, 0.55f)))
                exclaim(c, 12f, seg(p, 0.35f, 1f), 0.66f)
            }
            "exclaim_badge" -> with(c, back(seg(p, 0f, 0.5f)).coerceAtLeast(0f) * pop) {
                punched(c, { c.drawCircle(12f, 12f, 11f, fill) }) { exclaim(c, 12f, seg(p, 0.3f, 1f), 0.74f) }
            }
            "warning" -> with(c, 1f, turn = shake, py = 20f) {
                path.reset()
                path.moveTo(12f, 3f)
                path.lineTo(22f, 20.4f)
                path.lineTo(2f, 20.4f)
                path.close()
                line.strokeWidth = 2.5f
                trim(c, inOut(seg(p, 0f, 0.6f)))
                c.translate(0f, 2.2f)
                exclaim(c, 12f, seg(p, 0.4f, 1f), 0.52f)
            }
            "question" -> with(c, 1f, turn = shake, py = 20f) {
                line.strokeWidth = 3.1f
                question(c, p, 1.1f)
            }
            "question_circle" -> with(c, 1f, turn = shake) {
                ring(c, inOut(seg(p, 0f, 0.5f)))
                line.strokeWidth = 2.4f
                question(c, seg(p, 0.35f, 1f), 0.64f)
            }
            "info" -> with(c, pop) {
                ring(c, inOut(seg(p, 0f, 0.55f)))
                val b = out(seg(p, 0.35f, 0.75f))
                if (b > 0f) c.drawLine(12f, 16.8f, 12f, 16.8f - 5.4f * b, line)
                val d = seg(p, 0.6f, 1f)
                if (d > 0f) c.drawCircle(12f, 7.4f - 2.4f * sin((if (e > 0f) e else d) * PI.toFloat()), 1.6f, fill)
            }
            "plus", "minus" -> with(c, 1f, turn = if (name == "plus") inOut(e) * 180f else 0f, dx = if (name == "minus") shake * 0.2f else 0f) {
                line.strokeWidth = 3.4f
                val a = 8f * back(seg(p, 0f, 0.6f)).coerceAtLeast(0f)
                if (a > 0f) c.drawLine(12f - a, 12f, 12f + a, 12f, line)
                val b = 8f * back(seg(p, 0.3f, 0.9f)).coerceAtLeast(0f)
                if (name == "plus" && b > 0f) c.drawLine(12f, 12f - b, 12f, 12f + b, line)
            }
            "switch", "switch_check" -> {
                val big = name == "switch_check"
                val flip = inOut(seg(p, 0.3f, 0.75f))
                val k = if (on) flip else 1f - flip
                // The knob stretches as it slides, and squeezes toward the other side on repeats.
                val stretch = sin(flip * PI.toFloat()) * 1.8f + hump * 2.2f
                val h = if (big) 7.6f else 6.4f
                val r = if (big) 5.6f else 4f
                val kx = 12f - (12f - h) + (24f - 2 * h) * k
                val x0 = kx - r - if (k > 0.5f) stretch else 0f
                val x1 = kx + r + if (k > 0.5f) 0f else stretch
                val grow = back(seg(p, 0f, 0.35f)).coerceAtLeast(0f)
                with(c, grow) {
                    if (k > 0f) {
                        fill.color = shade(color, k)
                        punched(c, { c.drawRoundRect(0f, 12f - h, 24f, 12f + h, h, h, fill) }) {
                            c.drawRoundRect(x0, 12f - r, x1, 12f + r, r, r, fill)
                        }
                    }
                    if (k < 1f) {
                        line.color = shade(color, 1f - k)
                        line.strokeWidth = 1.8f
                        c.drawRoundRect(0.9f, 12.9f - h, 23.1f, 11.1f + h, h - 0.9f, h - 0.9f, line)
                        fill.color = shade(color, 1f - k)
                        val q = r * 0.86f
                        c.drawRoundRect(x0 + r - q, 12f - q, x1 - r + q, 12f + q, q, q, fill)
                    }
                    if (big && on) {
                        // A check in the knob once it has arrived.
                        line.color = color
                        line.strokeWidth = 1.7f
                        c.save()
                        c.translate((x0 + x1) / 2 - 12f, 0f)
                        checkPath(0.4f)
                        trim(c, out(seg(p, 0.72f, 1f)))
                        c.restore()
                    }
                }
            }
            "checkbox" -> with(c, pop) {
                val k = seg(p, 0.35f, 0.6f)
                line.strokeWidth = 2.4f
                if (on && k > 0f) {
                    fill.color = shade(color, k)
                    punched(c, { c.drawRoundRect(2.2f, 2.2f, 21.8f, 21.8f, 5.4f, 5.4f, fill) }) {
                        line.strokeWidth = 2.8f
                        checkPath(0.86f)
                        trim(c, out(seg(p, 0.5f, 0.95f)))
                    }
                } else {
                    // Off: the check that was there wipes away.
                    if (!on && k < 1f) {
                        checkPath(0.86f)
                        trim(c, 1f, seg(p, 0.2f, 0.7f))
                    }
                }
                line.strokeWidth = 2.4f
                line.color = shade(color, if (on) 1f - k else 1f)
                c.drawRoundRect(3.4f, 3.4f, 20.6f, 20.6f, 4.4f, 4.4f, line)
            }
            "radio" -> {
                ring(c, 1f)
                val k = back(seg(p, 0.3f, 0.8f)).coerceAtLeast(0f)
                val r = 5.4f * (if (on) k else 1f - seg(p, 0.3f, 0.7f)) * (1f - 0.3f * hump)
                if (r > 0f) c.drawCircle(12f, 12f, r, fill)
            }
            "power" -> {
                // Off: the ring runs backwards and stays faint.
                val k = inOut(seg(p, 0.1f, 0.75f))
                line.color = shade(color, 0.3f)
                c.drawArc(3.2f, 4f, 20.8f, 21.6f, -52f, 284f, false, line)
                line.color = color
                val sweep = 284f * if (on) k * (1f - 0f) else 1f - k
                if (sweep > 0f) c.drawArc(3.2f, 4f, 20.8f, 21.6f, -52f, sweep, false, line)
                line.color = shade(color, if (on) 1f else 1f - 0.55f * k)
                val drop = 1.6f * hump
                c.drawLine(12f, 2f + drop, 12f, 11f + drop, line)
            }
            "slider" -> {
                line.strokeWidth = 2.2f
                for (i in 0..2) {
                    val y = 5f + i * 7f
                    val rest = floatArrayOf(16f, 8f, 13.5f)[i]
                    val from = floatArrayOf(4f, 20f, 4f)[i]
                    val kx = from + (rest - from) * back(seg(p, i * 0.12f, 0.6f + i * 0.12f)) + sin(e * 2 * PI.toFloat()) * 4f * if (i == 1) -1f else 1f
                    line.color = shade(color, 0.4f)
                    c.drawLine(2f, y, 22f, y, line)
                    line.color = color
                    c.drawLine(2f, y, kx, y, line)
                    c.drawCircle(kx, y, 3f, fill)
                }
            }
            "lock", "unlock" -> with(c, 1f, turn = if (name == "lock") shake * 0.7f else 0f) {
                val move = back(seg(p, 0.25f, 0.65f))
                val open = (if (name == "lock") 1f - move else move) + if (name == "unlock") 0.3f * hump else 0f
                line.strokeWidth = 2.5f
                path.reset()
                path.moveTo(7.2f, 11f - 3.4f * open)
                path.lineTo(7.2f, 7.4f - 3.4f * open)
                path.cubicTo(7.2f, 1f - 3.4f * open, 16.8f, 1f - 3.4f * open, 16.8f, 7.4f - 3.4f * open)
                // The shackle's free leg is short, so it lifts clear when open.
                path.lineTo(16.8f, 11f - 3.4f * open)
                c.save()
                c.translate(0f, 1f)
                c.drawPath(path, line)
                if (open > 0f) c.drawLine(7.2f, 11f, 7.2f, 7f, line)
                punched(c, { c.drawRoundRect(4f, 10f, 20f, 22f, 3f, 3f, fill) }) { c.drawCircle(12f, 16f, 1.9f, fill) }
                c.restore()
            }
            "bell" -> {
                val swing = if (e > 0f) sin(e * 8 * PI.toFloat()) * 20f * (1f - e) else sin(p * 8 * PI.toFloat()) * 24f * (1f - p)
                with(c, back(seg(p, 0f, 0.3f)).coerceAtLeast(0f), turn = swing, py = 3f) {
                    path.reset()
                    path.moveTo(12f, 2.4f)
                    path.cubicTo(7.4f, 3.2f, 6f, 6.6f, 6f, 10f)
                    path.lineTo(6f, 15f)
                    path.lineTo(3.8f, 18.2f)
                    path.lineTo(20.2f, 18.2f)
                    path.lineTo(18f, 15f)
                    path.lineTo(18f, 10f)
                    path.cubicTo(18f, 6.6f, 16.6f, 3.2f, 12f, 2.4f)
                    path.close()
                    line.strokeWidth = 1.4f
                    c.drawPath(path, fill)
                    c.drawPath(path, line)
                    c.drawCircle(12f - swing * 0.1f, 20.6f, 2.1f, fill)
                }
            }
            "heart" -> {
                val beat = 1f + 0.2f * abs(sin(e * 2 * PI.toFloat())) * (1f - e * 0.4f)
                with(c, back(seg(p, 0f, 0.55f)).coerceAtLeast(0f) * beat) {
                    heartPath()
                    c.drawPath(path, fill)
                }
            }
            "star" -> with(c, back(seg(p, 0f, 0.6f)).coerceAtLeast(0f) * pop, turn = -144f * (1f - out(seg(p, 0f, 0.8f))) + inOut(e) * 72f, py = 12.6f) {
                starPath(5, 10.6f, 4.8f, cy = 12.8f)
                line.strokeWidth = 1.6f
                c.drawPath(path, fill)
                c.drawPath(path, line)
            }
            "sparkle" -> for (i in 0..2) {
                val sx = floatArrayOf(10f, 19f, 18f)[i]
                val sy = floatArrayOf(13f, 5f, 19.4f)[i]
                val r = floatArrayOf(9f, 4.6f, 3.6f)[i]
                val twinkle = 1f - 0.75f * sin(seg(e, i * 0.18f, i * 0.18f + 0.6f) * PI.toFloat())
                val k = back(seg(p, i * 0.22f, 0.5f + i * 0.22f)).coerceAtLeast(0f) * twinkle
                if (k > 0f) {
                    starPath(4, r * k, r * k * 0.34f, sx, sy)
                    c.drawPath(path, fill)
                }
            }
            "bolt" -> {
                val flash = if (e > 0f) (if (e in 0.15f..0.3f || e in 0.45f..0.6f) 0.25f else 1f) else if (p in 0.5f..0.6f || p in 0.72f..0.8f) 0.25f else 1f
                with(c, 1f, dy = -14f * (1f - out(seg(p, 0f, 0.4f)))) {
                    boltPath()
                    fill.color = shade(color, flash * seg(p, 0f, 0.2f))
                    c.drawPath(path, fill)
                }
            }
            "clock" -> {
                ring(c, inOut(seg(p, 0f, 0.6f)))
                val go = out(seg(p, 0.2f, 1f)) + inOut(e)
                line.strokeWidth = 2.4f
                val h = ((go * 30f + 30f) - 90f) * PI.toFloat() / 180f
                val m = (go * 360f - 90f) * PI.toFloat() / 180f
                c.drawLine(12f, 12f, 12f + cos(h) * 3.8f, 12f + sin(h) * 3.8f, line)
                c.drawLine(12f, 12f, 12f + cos(m) * 6f, 12f + sin(m) * 6f, line)
            }
            "hourglass" -> {
                val turn = 180f * inOut(if (e > 0f) seg(e, 0.6f, 1f) else 0f)
                val sand = if (e > 0f) 1f - seg(e, 0.6f, 1f) else out(p)
                with(c, seg(p, 0f, 0.2f), turn = turn) {
                    line.strokeWidth = 2.2f
                    c.drawLine(5f, 2.4f, 19f, 2.4f, line)
                    c.drawLine(5f, 21.6f, 19f, 21.6f, line)
                    path.reset()
                    path.moveTo(7f, 2.4f)
                    path.lineTo(7f, 6.6f)
                    path.lineTo(12f, 12f)
                    path.lineTo(7f, 17.4f)
                    path.lineTo(7f, 21.6f)
                    path.moveTo(17f, 2.4f)
                    path.lineTo(17f, 6.6f)
                    path.lineTo(12f, 12f)
                    path.lineTo(17f, 17.4f)
                    path.lineTo(17f, 21.6f)
                    c.drawPath(path, line)
                    // Sand runs from the top half to the bottom.
                    val top = 3.4f * (1f - sand)
                    if (top > 0.2f) tri(c, 12f, 11f, top, up = false)
                    if (sand > 0.05f) tri(c, 12f, 20.6f - 4.6f * sand, 4.6f * sand, up = true)
                }
            }
            "loading" -> {
                line.strokeWidth = 3f
                line.color = shade(color, 0.25f)
                ring(c, 1f, 9.2f)
                line.color = color
                val turn = (t % 1100L) / 1100f * 360f
                val len = 90f + 60f * sin((t % 2200L) / 2200f * 2 * PI.toFloat())
                c.drawArc(2.8f, 2.8f, 21.2f, 21.2f, turn - 90f, len * seg(p, 0f, 0.4f), false, line)
            }
            "typing" -> for (i in 0..2) {
                val w = sin(((t % 1200L) / 1200f - i * 0.16f) * 2 * PI.toFloat())
                val up = (w.coerceAtLeast(0f)) * 4f
                fill.color = shade(color, 0.5f + 0.5f * w.coerceAtLeast(0f))
                val k = back(seg(p, i * 0.1f, 0.4f + i * 0.1f)).coerceAtLeast(0f)
                if (k > 0f) c.drawCircle(4f + i * 8f, 13f - up, 2.9f * k, fill)
            }
            "sound" -> {
                line.strokeWidth = 3f
                for (i in 0..3) {
                    val w = 0.5f + 0.5f * sin(t / 1000f * (6.2f + i * 1.3f) + i * 1.9f)
                    val h = (2f + 7.4f * if (t == 0L) floatArrayOf(0.4f, 1f, 0.65f, 0.3f)[i] else w) * out(seg(p, i * 0.08f, 0.4f + i * 0.08f))
                    c.drawLine(3.6f + i * 5.6f, 12f - h, 3.6f + i * 5.6f, 12f + h, line)
                }
            }
            "pulse" -> {
                val k = if (t == 0L) 0.5f else (t % 1500L) / 1500f
                line.color = shade(color, (1f - k) * 0.9f)
                line.strokeWidth = 2f
                c.drawCircle(12f, 12f, 4f + 7f * k, line)
                c.drawCircle(12f, 12f, 4.6f * back(seg(p, 0f, 0.5f)).coerceAtLeast(0f), fill)
            }
            "wifi", "wifi_round" -> {
                // The same shapes as Android's Wi-Fi icons: pointed, or with round ends like the still one.
                val round = name == "wifi_round"
                line.strokeWidth = 2.8f
                line.strokeCap = if (round) Paint.Cap.ROUND else Paint.Cap.BUTT
                val step = if (e > 0f) e else p
                if (round) c.drawCircle(12f, 18.3f, 2f, fill)
                else c.drawArc(12f - 4.3f, 20f - 4.3f, 12f + 4.3f, 20f + 4.3f, -135f, 90f, true, fill)
                // Round ends stick out a little, so those arcs are a bit shorter.
                val sweep = if (round) 80f else 90f
                for (i in 0..1) {
                    val r = 8.4f + i * 5.7f
                    line.color = shade(color, 0.25f + 0.75f * seg(step, 0.15f + i * 0.28f, 0.35f + i * 0.28f).let { if (e > 0f || p < 1f) it else 1f })
                    c.drawArc(12f - r, 20f - r, 12f + r, 20f + r, -90f - sweep / 2, sweep, false, line)
                }
                line.strokeCap = Paint.Cap.ROUND
            }
            "battery" -> {
                val lv = if (e > 0f) e else p
                line.strokeWidth = 2f
                c.drawRoundRect(1.4f, 6.4f, 20f, 17.6f, 3.4f, 3.4f, line)
                c.drawRoundRect(21.4f, 9.6f, 23.4f, 14.4f, 1f, 1f, fill)
                val w = 14f * inOut(seg(lv, 0.05f, 0.9f)).let { if (e == 0f && p >= 1f) 1f else it }
                if (w > 0.6f) c.drawRoundRect(3.7f, 8.7f, 3.7f + w, 15.3f, 1.6f, 1.6f, fill)
            }
            "down", "up" -> {
                line.strokeWidth = 3f
                if (name == "up") c.rotate(180f, 12f, 12f)
                val hop = if (e > 0f) 3f * abs(sin(e * 2 * PI.toFloat())) else -10f * (1f - back(seg(p, 0f, 0.6f)))
                line.color = shade(color, seg(p, 0f, 0.2f))
                with(c, dy = hop - 0.6f) {
                    c.drawLine(12f, 3f, 12f, 17f, line)
                    path.reset()
                    path.moveTo(6f, 11.6f)
                    path.lineTo(12f, 17.6f)
                    path.lineTo(18f, 11.6f)
                    c.drawPath(path, line)
                }
                line.color = shade(color, 0.55f * seg(p, 0.4f, 0.7f))
                c.drawLine(6f, 22f, 18f, 22f, line)
            }
            "refresh" -> with(c, 1f, turn = 360f * out(seg(p, 0f, 1f)) + 360f * inOut(e)) {
                c.drawArc(3.4f, 3.4f, 20.6f, 20.6f, -20f, 290f, false, line)
                path.reset()
                path.moveTo(12.4f, -0.6f)
                path.lineTo(12.4f, 7.4f)
                path.lineTo(17f, 3.4f)
                path.close()
                c.drawPath(path, fill)
            }
            "eye", "smile" -> {
                // Two quick blinks.
                val shut = if (e > 0f) maxOf(sin(seg(e, 0f, 0.35f) * PI.toFloat()), sin(seg(e, 0.45f, 0.8f) * PI.toFloat())) else 0f
                if (name == "eye") {
                    val o = (back(seg(p, 0.1f, 0.6f)).coerceAtLeast(0f) * (1f - shut)).coerceAtLeast(0.04f)
                    path.reset()
                    path.moveTo(1.6f, 12f)
                    path.quadTo(12f, 12f - 13.6f * o, 22.4f, 12f)
                    path.quadTo(12f, 12f + 13.6f * o, 1.6f, 12f)
                    path.close()
                    line.strokeWidth = 2.3f
                    c.drawPath(path, line)
                    if (o > 0.3f) c.drawCircle(12f + 2f * sin(p * 2 * PI.toFloat()), 12f, 3.3f * minOf(1f, o), fill)
                } else {
                    ring(c, inOut(seg(p, 0f, 0.5f)))
                    val k = seg(p, 0.35f, 0.55f)
                    val ey = 1.8f * k * (1f - 0.85f * shut)
                    if (k > 0f) for (sx in floatArrayOf(8.6f, 15.4f)) c.drawOval(sx - 1.5f, 9.4f - ey, sx + 1.5f, 9.4f + ey, fill)
                    path.reset()
                    path.moveTo(7.4f, 14f)
                    path.quadTo(12f, 19f, 16.6f, 14f)
                    line.strokeWidth = 2.3f
                    trim(c, out(seg(p, 0.5f, 0.95f)))
                }
            }
        }
        c.restore()
    }

    /** A little pile of sand, [h] tall, with its top at [y]. */
    private fun tri(c: Canvas, x: Float, y: Float, h: Float, up: Boolean) {
        path.reset()
        if (up) {
            path.moveTo(x, y)
            path.lineTo(x + h * 0.85f, y + h)
            path.lineTo(x - h * 0.85f, y + h)
        } else {
            path.moveTo(x, y)
            path.lineTo(x + h, y - h)
            path.lineTo(x - h, y - h)
        }
        path.close()
        c.drawPath(path, fill)
    }

    private val offWords = setOf("off", "disconnected", "removed", "offline", "unplugged")

    /** Whether an event's words mean something turned off. */
    fun isOn(label: String, value: String) = value.trim().lowercase() !in offWords && label.trim().lowercase() !in offWords
}
