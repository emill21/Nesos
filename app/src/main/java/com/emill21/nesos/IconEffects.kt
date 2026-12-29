package com.emill21.nesos

import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

private fun fadeColor(c: Int, a: Float) = (c and 0x00FFFFFF) or ((Color.alpha(c) * a.coerceIn(0f, 1f)).toInt() shl 24)

private fun hue(color: Int, by: Float): Int {
    val hsv = FloatArray(3)
    Color.colorToHSV(color, hsv)
    if (hsv[1] < 0.15f) hsv[1] = 0.6f
    hsv[0] = ((hsv[0] + by) % 360f + 360f) % 360f
    return Color.HSVToColor(Color.alpha(color), hsv)
}

/**
 * Looks that can go on any icon, cover, battery or words. Three sorts:
 * paint laid over the art (it takes the art's own outline), things drawn around it, and movement.
 */
object IconFx {
    /** (key, name), in the order the picker shows them. */
    val all = listOf(
        "none" to "None", "glass" to "Glass", "softglass" to "Soft glass", "chrome" to "Chrome",
        "duotone" to "Duotone", "rainbow" to "Rainbow", "colorshift" to "Color shift", "hologram" to "Hologram",
        "shimmer" to "Shimmer", "aurora" to "Aurora", "fire" to "Fire", "water" to "Water", "candy" to "Candy",
        "scan" to "Scan", "neon" to "Neon", "particles" to "Particles", "sparkle" to "Sparkle", "orbit" to "Orbit",
        "ripple" to "Ripple", "embers" to "Embers", "bubbles" to "Bubbles", "snow" to "Snow",
        "pulse" to "Pulse", "heartbeat" to "Heartbeat", "breathe" to "Breathe", "bounce" to "Bounce",
        "float" to "Float", "wiggle" to "Wiggle", "swing" to "Swing", "spin" to "Spin", "flip" to "Flip",
        "jelly" to "Jelly", "glitch" to "Glitch",
    )

    fun label(key: String?) = all.firstOrNull { it.first == (key ?: "none") }?.second ?: "None"

    private val still = setOf("none", "glass", "softglass", "chrome", "duotone")
    private val painted = setOf(
        "glass", "softglass", "chrome", "duotone", "rainbow", "hologram", "shimmer", "aurora", "fire", "water", "candy", "scan",
    )

    fun animates(fx: String) = fx !in still

    /** True if this effect paints over the art itself. */
    fun paints(fx: String) = fx in painted

    /** True if this paint changes a tile's color so much that an icon in the old color would get lost on it. */
    fun recolors(fx: String) = fx == "chrome" || fx == "duotone" || fx == "rainbow" || fx == "aurora" || fx == "fire" || fx == "water"

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG)
    private var glowBlur = 0f
    private val atop = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP)
    private val b = RectF()
    private val wave = Path()
    private val star = Path()

    fun shifted(color: Int, now: Long) = hue(color, (now % 4000L) / 4000f * 360f)

    /** 0→1, over and over, every [ms]. */
    private fun loop(now: Long, ms: Long, offset: Float = 0f) = ((now % ms) / ms.toFloat() + offset) % 1f

    /**
     * Draws [art] (which fills [bounds]) with [fx] applied to it. When [onArt] is true the paint sort
     * follows the art's own pixels; pass false if the art calls [paint] itself on a solid shape.
     */
    fun wrap(c: Canvas, fx: String, color: Int, bounds: RectF, onArt: Boolean, a: Float, now: Long, d: Float, sheer: Boolean = false, art: (Float) -> Unit) {
        if (fx == "none") {
            art(a)
            return
        }
        val l = bounds.left
        val t = bounds.top
        val r = bounds.right
        val bt = bounds.bottom
        c.save()
        val ma = a * move(c, fx, (l + r) / 2, (t + bt) / 2, r - l, bt - t, now, d)
        b.set(l, t, r, bt)
        behind(c, fx, color, a, now, d)
        if (onArt && fx in painted) {
            val id = c.saveLayer(l - 3f * d, t - 3f * d, r + 3f * d, bt + 3f * d, null)
            art(ma)
            b.set(l, t, r, bt)
            // Pictures get the see-through strength, or they would vanish under the paint.
            coat(c, fx, color, a, now, d, !sheer, true)
            c.restoreToCount(id)
        } else {
            art(ma)
        }
        b.set(l, t, r, bt)
        around(c, fx, color, a, now, d)
        c.restore()
    }

    /** Paints [fx] over a solid shape. */
    fun paint(c: Canvas, fx: String, color: Int, shape: Path, a: Float, now: Long, d: Float) {
        if (fx !in painted) return
        shape.computeBounds(b, true)
        c.save()
        c.clipPath(shape)
        coat(c, fx, color, a, now, d, false, false)
        c.restore()
        if (fx == "glass" || fx == "softglass") {
            stroke.strokeWidth = d
            stroke.color = fadeColor(Color.WHITE, a * if (fx == "glass") 0.4f else 0.18f)
            c.drawPath(shape, stroke)
        }
    }

    /** The paint itself. On bare art it's stronger, since there's far less surface to see it on. */
    private fun coat(c: Canvas, fx: String, color: Int, a: Float, now: Long, d: Float, bare: Boolean, onPixels: Boolean) {
        val w = b.width()
        val h = b.height()
        if (onPixels) {
            fill.xfermode = atop
            stroke.xfermode = atop
        }
        // A paint's own alpha dims its gradient, so start from a solid one.
        fill.color = Color.BLACK
        val opaque = 0xFF000000.toInt() or color
        when (fx) {
            "glass", "softglass" -> {
                val k = if (fx == "glass") 1f else 0.5f
                fill.shader = LinearGradient(
                    0f, b.top, 0f, b.top + h * 0.55f,
                    fadeColor(Color.WHITE, a * k * if (bare) 0.95f else 0.5f), fadeColor(Color.WHITE, 0f), Shader.TileMode.CLAMP,
                )
                c.drawRect(b, fill)
                if (bare) {
                    // A darker foot, so the shine shows on light colors too.
                    fill.shader = LinearGradient(
                        0f, b.top + h * 0.45f, 0f, b.bottom,
                        fadeColor(Color.BLACK, 0f), fadeColor(Color.BLACK, a * k * 0.6f), Shader.TileMode.CLAMP,
                    )
                    c.drawRect(b, fill)
                }
            }
            "chrome" -> {
                val k = a * if (bare) 0.9f else 0.5f
                fill.shader = LinearGradient(
                    b.left, b.top, b.left + w * 0.3f, b.bottom,
                    intArrayOf(0xFFFFFFFF.toInt(), 0xFFB9BEC8.toInt(), 0xFF5E6470.toInt(), 0xFFE9ECF2.toInt(), 0xFF9AA0AC.toInt()).map { fadeColor(it, k) }.toIntArray(),
                    floatArrayOf(0f, 0.38f, 0.5f, 0.56f, 1f), Shader.TileMode.CLAMP,
                )
                c.drawRect(b, fill)
            }
            "duotone" -> {
                val k = a * if (bare) 1f else 0.6f
                fill.shader = LinearGradient(b.left, b.top, b.right, b.bottom, fadeColor(hue(opaque, -35f), k), fadeColor(hue(opaque, 75f), k), Shader.TileMode.CLAMP)
                c.drawRect(b, fill)
            }
            "rainbow" -> {
                val k = a * if (bare) 1f else 0.55f
                val cols = IntArray(7) { fadeColor(Color.HSVToColor(floatArrayOf(it * 60f % 360f, 0.55f, 1f)), k) }
                val off = loop(now, 3000L) * w * 2
                fill.shader = LinearGradient(b.left - off, b.top, b.left - off + w * 2, b.top + h * 0.6f, cols, null, Shader.TileMode.REPEAT)
                c.drawRect(b, fill)
            }
            "hologram" -> {
                stroke.strokeWidth = h * 0.14f
                val off = loop(now, 1600L) * h * 2
                var i = -3
                while (b.left - h + off + i * h * 0.5f < b.right + h) {
                    val sx = b.left - h + off + i * h * 0.5f
                    stroke.color = fadeColor(shifted(opaque, now + (i + 8) * 300L), a * if (bare) 0.85f else 0.45f)
                    c.drawLine(sx, b.bottom, sx + h, b.top, stroke)
                    i++
                }
            }
            "shimmer" -> {
                val x = b.left - h + (w + 2 * h) * min(1f, loop(now, 1800L) * 1.4f)
                val hi = if (bare) 0.95f else 0.6f
                if (bare) {
                    fill.shader = null
                    fill.color = fadeColor(Color.BLACK, a * 0.3f)
                    c.drawRect(b, fill)
                }
                fill.color = Color.BLACK
                fill.shader = LinearGradient(
                    x - h * 0.35f, b.top, x + h * 0.35f, b.top + h * 0.3f,
                    intArrayOf(fadeColor(Color.WHITE, 0f), fadeColor(Color.WHITE, a * hi), fadeColor(Color.WHITE, 0f)), null, Shader.TileMode.CLAMP,
                )
                c.drawRect(b, fill)
            }
            "aurora" -> {
                val k = a * if (bare) 1f else 0.6f
                val q = loop(now, 5000L) * 2 * PI
                val x = b.left + w * (0.5f + 0.35f * sin(q).toFloat())
                fill.shader = LinearGradient(
                    x - w * 0.8f, b.top, x + w * 0.8f, b.bottom,
                    intArrayOf(0xFF4DFFC3.toInt(), 0xFF5AA8FF.toInt(), 0xFFB16CFF.toInt(), 0xFF4DFFC3.toInt()).map { fadeColor(it, k) }.toIntArray(),
                    null, Shader.TileMode.MIRROR,
                )
                c.drawRect(b, fill)
            }
            "fire" -> {
                val k = a * if (bare) 1f else 0.7f
                val top = b.top + h * (0.12f + 0.10f * sin(now / 90.0).toFloat() + 0.06f * sin(now / 47.0).toFloat())
                fill.shader = LinearGradient(
                    0f, top, 0f, b.bottom,
                    intArrayOf(0xFFFFE27A.toInt(), 0xFFFF9A2E.toInt(), 0xFFFF3D2E.toInt()).map { fadeColor(it, k) }.toIntArray(), null, Shader.TileMode.CLAMP,
                )
                c.drawRect(b, fill)
            }
            "water" -> {
                val level = b.top + h * (0.48f + 0.10f * sin(now / 900.0).toFloat())
                wave.reset()
                wave.moveTo(b.left, b.bottom)
                val n = 14
                for (i in 0..n) {
                    val x = b.left + w * i / n
                    wave.lineTo(x, level + h * 0.06f * sin(now / 220.0 + i * 0.9).toFloat())
                }
                wave.lineTo(b.right, b.bottom)
                wave.close()
                fill.shader = null
                fill.color = fadeColor(0xFF2E9BFF.toInt(), a * if (bare) 0.9f else 0.55f)
                c.drawPath(wave, fill)
            }
            "candy" -> {
                stroke.strokeWidth = h * 0.16f
                val step = h * 0.4f
                var x = b.left - h - step + loop(now, 1200L) * step
                while (x < b.right + h) {
                    stroke.color = fadeColor(if (bare) hue(opaque, 180f) else Color.WHITE, a * if (bare) 0.9f else 0.3f)
                    c.drawLine(x, b.bottom + h * 0.1f, x + h, b.top - h * 0.1f, stroke)
                    x += step
                }
            }
            "scan" -> {
                fill.shader = null
                fill.color = fadeColor(Color.BLACK, a * 0.3f)
                var y = b.top
                while (y < b.bottom) {
                    c.drawRect(b.left, y, b.right, y + d, fill)
                    y += 2.6f * d
                }
                val sy = b.top + h * loop(now, 1500L)
                fill.color = fadeColor(Color.WHITE, a * 0.8f)
                c.drawRect(b.left, sy - d, b.right, sy + d, fill)
            }
        }
        fill.shader = null
        fill.xfermode = null
        stroke.xfermode = null
    }

    /** Light that sits behind the art. */
    private fun behind(c: Canvas, fx: String, color: Int, a: Float, now: Long, d: Float) {
        when (fx) {
            "neon" -> {
                val blur = 4f * d
                if (glowBlur != blur) {
                    glowBlur = blur
                    glow.maskFilter = BlurMaskFilter(blur, BlurMaskFilter.Blur.NORMAL)
                }
                val hum = 0.75f + 0.25f * sin(now / 260.0).toFloat()
                val flick = if (now % 2600L in 0..70 || now % 2600L in 140..190) 0.25f else 1f
                glow.color = fadeColor(color, a * 0.75f * hum * flick)
                val rr = min(b.width(), b.height()) * 0.4f
                c.drawRoundRect(b.left + d, b.top + d, b.right - d, b.bottom - d, rr, rr, glow)
            }
            "ripple" -> for (k in 0..1) {
                val q = loop(now, 1700L, k * 0.5f)
                stroke.strokeWidth = 1.4f * d
                stroke.color = fadeColor(color, a * 0.8f * (1f - q))
                val base = min(b.width(), b.height()) / 2
                c.drawCircle(b.centerX(), b.centerY(), base * (0.45f + 0.85f * q), stroke)
            }
        }
    }

    /** Little things that move around or over the art. */
    private fun around(c: Canvas, fx: String, color: Int, a: Float, now: Long, d: Float) {
        val cx = b.centerX()
        val cy = b.centerY()
        val w = b.width()
        val h = b.height()
        when (fx) {
            "particles" -> for (i in 0 until 5) {
                val ang = loop(now, 3000L) * 2 * PI + i * 2 * PI / 5
                val tw = 0.5f + 0.5f * sin(now / 180.0 + i).toFloat()
                fill.color = fadeColor(color, a * (0.4f + 0.6f * tw))
                c.drawCircle(cx + cos(ang).toFloat() * w * 0.62f, cy + sin(ang).toFloat() * h * 0.38f, (0.9f + 0.7f * tw) * d, fill)
            }
            "sparkle" -> for (i in 0 until 4) {
                val q = loop(now, 1700L, i * 0.27f)
                val s = sin(PI * q).toFloat()
                val seed = ((now + (i * 0.27f * 1700).toLong()) / 1700L + i * 3) % 7
                val px = b.left + w * (0.12f + 0.76f * ((seed * 37 + i * 23) % 100) / 100f)
                val py = b.top + h * (0.12f + 0.76f * ((seed * 53 + i * 41) % 100) / 100f)
                fill.color = fadeColor(Color.WHITE, a * s)
                Bits.star(c, px, py, 3.4f * d * s, star, fill)
            }
            "orbit" -> {
                stroke.strokeWidth = 0.8f * d
                stroke.color = fadeColor(color, a * 0.35f)
                c.save()
                c.rotate(-24f, cx, cy)
                c.drawOval(cx - w * 0.56f, cy - h * 0.2f, cx + w * 0.56f, cy + h * 0.2f, stroke)
                val ang = loop(now, 1800L) * 2 * PI
                fill.color = fadeColor(Color.WHITE, a)
                c.drawCircle(cx + cos(ang).toFloat() * w * 0.56f, cy + sin(ang).toFloat() * h * 0.2f, 1.7f * d, fill)
                c.restore()
            }
            "embers" -> for (i in 0 until 6) {
                val q = loop(now, 1500L, i / 6f)
                val px = b.left + w * (0.15f + 0.14f * i) + 2f * d * sin(q * 7.0 + i).toFloat()
                fill.color = fadeColor(if (i % 2 == 0) 0xFFFFB13D.toInt() else 0xFFFF5A36.toInt(), a * (1f - q))
                c.drawCircle(px, b.bottom - h * 1.05f * q, (1.6f - 0.8f * q) * d, fill)
            }
            "bubbles" -> for (i in 0 until 5) {
                val q = loop(now, 2300L, i * 0.21f)
                val px = b.left + w * (0.15f + 0.175f * i) + 1.5f * d * sin(q * 9.0 + i).toFloat()
                stroke.strokeWidth = 0.9f * d
                stroke.color = fadeColor(Color.WHITE, a * 0.85f * sin(PI * q).toFloat())
                c.drawCircle(px, b.bottom - h * q, (1.2f + 0.5f * (i % 3)) * d, stroke)
            }
            "snow" -> for (i in 0 until 7) {
                val q = loop(now, 2600L, i * 0.143f)
                val px = b.left + w * (0.06f + 0.145f * i) + 2f * d * sin(q * 6.0 + i).toFloat()
                fill.color = fadeColor(Color.WHITE, a * sin(PI * q).toFloat())
                c.drawCircle(px, b.top + h * q, (0.8f + 0.35f * (i % 3)) * d, fill)
            }
        }
    }

    /** Moves the canvas for the movement sort. Returns how visible the art should be. */
    private fun move(c: Canvas, fx: String, cx: Float, cy: Float, w: Float, h: Float, now: Long, d: Float): Float {
        // Words are wide, so big turns would leave the island. They rock or fold instead.
        val wide = w > h * 1.4f
        when (fx) {
            "pulse" -> (1f + 0.09f * sin(now / 260.0).toFloat()).let { c.scale(it, it, cx, cy) }
            "heartbeat" -> {
                val q = loop(now, 1100L)
                val k = max(0f, 1f - abs(q - 0.12f) / 0.10f) + 0.7f * max(0f, 1f - abs(q - 0.36f) / 0.10f)
                (0.94f + 0.16f * k).let { c.scale(it, it, cx, cy) }
            }
            "breathe" -> return 0.45f + 0.55f * (0.5f + 0.5f * sin(now / 520.0).toFloat())
            "bounce" -> {
                val q = abs(sin(now / 230.0)).toFloat()
                c.translate(0f, 1.2f * d - 3.6f * d * q)
                c.scale(1f + 0.08f * (1f - q), 1f - 0.08f * (1f - q), cx, cy + h / 2)
            }
            "float" -> c.translate(1.2f * d * sin(now / 700.0).toFloat(), 2.2f * d * sin(now / 460.0).toFloat())
            "wiggle" -> {
                // A quick shake, then a rest.
                val q = loop(now, 1500L)
                val k = max(0f, 1f - q / 0.45f)
                c.rotate((if (wide) 4f else 14f) * k * sin(q * 60.0).toFloat(), cx, cy)
            }
            "swing" -> c.rotate((if (wide) 3f else 13f) * sin(now / 330.0).toFloat(), cx, cy - h / 2)
            "spin" -> if (wide) c.scale(1f, fold(loop(now, 2400L)), cx, cy) else c.rotate(360f * loop(now, 2400L), cx, cy)
            "flip" -> {
                val q = min(1f, loop(now, 2200L) * 2f)
                val k = fold(q * q * (3 - 2 * q))
                if (wide) c.scale(1f, k, cx, cy) else c.scale(k, 1f, cx, cy)
            }
            "jelly" -> {
                val k = 0.09f * sin(now / 170.0).toFloat()
                c.scale(1f + k, 1f - k, cx, cy)
            }
            "glitch" -> {
                val beat = now / 70L
                if (beat % 17L < 4L) {
                    c.translate((((beat * 7919) % 5) - 2) * 1.1f * d, (((beat * 104729) % 3) - 1) * 0.7f * d)
                    return if (beat % 3L == 0L) 0.55f else 1f
                }
            }
        }
        return 1f
    }

    private fun fold(q: Float): Float {
        val k = cos(q * 2 * PI).toFloat()
        // Never mirrored: icons and words stay readable all the way round.
        return max(0.04f, abs(k))
    }
}

/** Ways the content of a side can arrive. */
object Motions {
    val all = listOf(
        "still" to "Still", "motion" to "Slide", "glide" to "Glide", "cross" to "Cross", "fade" to "Fade",
        "rise" to "Rise", "drop" to "Drop", "zoom" to "Zoom", "shrink" to "Shrink", "pop" to "Pop",
        "bounce" to "Bounce", "elastic" to "Elastic", "spin" to "Spin", "roll" to "Roll", "flip" to "Flip",
        "fold" to "Fold", "swing" to "Swing", "tilt" to "Tilt", "stretch" to "Stretch", "squash" to "Squash",
        "jelly" to "Jelly", "shake" to "Shake", "wipe" to "Wipe", "iris" to "Iris", "blink" to "Blink",
        "glitch" to "Glitch",
    )

    fun label(key: String?) = if (key != null && CustomMotion.isCustom(key)) "Your own"
        else all.firstOrNull { it.first == (key ?: "motion") }?.second ?: "Slide"

    private val mine = HashMap<String, CustomMotion?>()

    /** How long one takes at normal speed. The springy ones need room to settle. */
    fun ms(kind: String) = if (CustomMotion.isCustom(kind)) {
        if (kind.endsWith(",smooth")) 650f else 1000f
    } else when (kind) {
        "pop", "elastic", "swing", "jelly", "shake", "glitch", "blink", "bounce" -> 1050f
        "spin", "roll", "flip", "fold", "wipe", "iris" -> 850f
        else -> 700f
    }

    private val iris = Path()

    private fun back(p: Float): Float {
        val q = p - 1f
        return 1f + 2.7f * q * q * q + 1.7f * q * q
    }

    private fun spring(p: Float) = if (p >= 1f) 1f else (1f - Math.pow(2.0, -9.0 * p) * cos(p * 15.0)).toFloat()

    private fun dropBounce(p: Float): Float {
        val n = 7.5625f
        return when {
            p < 1 / 2.75f -> n * p * p
            p < 2 / 2.75f -> (p - 1.5f / 2.75f).let { n * it * it + 0.75f }
            p < 2.5f / 2.75f -> (p - 2.25f / 2.75f).let { n * it * it + 0.9375f }
            else -> (p - 2.625f / 2.75f).let { n * it * it + 0.984375f }
        }
    }

    /**
     * Moves [c] for content of size [w] × [h] centred at ([cx], [cy]) that is [p] (0→1) of the way in.
     * Returns how visible it is. The caller saves and restores the canvas.
     */
    fun apply(c: Canvas, kind: String, p: Float, right: Boolean, cx: Float, cy: Float, w: Float, h: Float, d: Float): Float {
        if (kind == "still") return if (p > 0f) 1f else 0f
        if (p >= 1f) return 1f
        if (p <= 0f) return 0f
        val e = 1f - (1f - p) * (1f - p) * (1f - p)
        // Far enough to start completely out of sight.
        val far = w + 10f * d
        val dir = if (right) -1f else 1f
        if (CustomMotion.isCustom(kind)) {
            val m = mine.getOrPut(kind) { CustomMotion.parse(kind) } ?: return e
            val left = 1f - when (m.curve) {
                "spring" -> spring(p)
                "bounce" -> dropBounce(p)
                "over" -> back(p)
                else -> e
            }
            c.translate(dir * m.x * d * left, m.y * d * left)
            // Words are too wide to turn far inside the island.
            val turn = if (w > h * 1.4f) m.turn.coerceIn(-14, 14) else m.turn
            if (turn != 0) c.rotate(dir * turn * left, cx, cy)
            val size = max(0.01f, 1f + (m.size / 100f - 1f) * left)
            if (m.size != 100) c.scale(size, size, cx, cy)
            return if (m.fade) min(1f, p * 1.6f) else 1f
        }
        val quick = min(1f, p * 5f)
        when (kind) {
            "glide" -> {
                c.translate(-dir * (1f - e) * far, 0f)
                return quick
            }
            "cross" -> (0.2f + 0.8f * e).let { c.scale(it, it, cx, cy) }
            "fade" -> return p * p * (3f - 2f * p)
            "rise" -> {
                c.translate(0f, (1f - e) * h * 1.1f)
                return quick
            }
            "drop" -> {
                c.translate(0f, -(1f - e) * h * 1.1f)
                return quick
            }
            "zoom" -> {
                c.scale(max(0.01f, e), max(0.01f, e), cx, cy)
                return quick
            }
            "shrink" -> {
                (1f + 1.8f * (1f - e)).let { c.scale(it, it, cx, cy) }
                return min(1f, p * 2.5f)
            }
            "pop" -> {
                // Goes a good fifth past full size, then settles.
                val q = p - 1f
                max(0.01f, 1f + 3.9f * q * q * q + 2.9f * q * q).let { c.scale(it, it, cx, cy) }
                return quick
            }
            "bounce" -> {
                c.translate(0f, -(1f - dropBounce(p)) * h * 1.1f)
                return quick
            }
            "elastic" -> {
                c.translate(dir * (1f - spring(p)) * (w * 0.5f + 14f * d), 0f)
                return quick
            }
            "spin" -> {
                c.rotate(-dir * 420f * (1f - e), cx, cy)
                (0.15f + 0.85f * e).let { c.scale(it, it, cx, cy) }
                return quick
            }
            "roll" -> {
                c.translate(dir * (1f - e) * far, 0f)
                if (w <= h * 1.4f) c.rotate(dir * 360f * (1f - e), cx, cy)
                return quick
            }
            // Turns over a few times, slower and slower.
            "flip" -> {
                c.scale(max(0.03f, abs(cos((1f - e) * 3 * PI)).toFloat()), 1f, cx, cy)
                return quick
            }
            "fold" -> {
                c.scale(1f, max(0.03f, abs(cos((1f - e) * 2.5 * PI)).toFloat()), cx, cy)
                return quick
            }
            "swing" -> {
                c.rotate((if (w > h * 1.4f) 20f else 75f) * (1f - spring(p)), cx, cy - h / 2)
                return quick
            }
            "tilt" -> {
                c.translate(dir * (1f - e) * far * 0.6f, 0f)
                c.rotate(-dir * (if (w > h * 1.4f) 22f else 60f) * (1f - e), cx, cy)
                return quick
            }
            "stretch" -> {
                c.scale(max(0.02f, 0.05f + 0.95f * back(p)), 1f + 0.5f * (1f - e), cx, cy)
                return quick
            }
            "squash" -> {
                c.scale(1f + 0.7f * (1f - e), max(0.02f, 0.05f + 0.95f * back(p)), cx, cy + h / 2)
                return quick
            }
            "jelly" -> {
                val k = 0.6f * (1f - p) * cos(p * 20.0).toFloat()
                c.scale(1f + k, 1f - k, cx, cy)
                return quick
            }
            "shake" -> {
                c.translate((1f - p) * 10f * d * sin(p * 42.0).toFloat(), 0f)
                return quick
            }
            "wipe" -> {
                // Uncovered from the camera outwards.
                val l = cx - w / 2 - 4f * d
                val r = cx + w / 2 + 4f * d
                if (right) c.clipRect(l, cy - h, l + (r - l) * e, cy + h) else c.clipRect(r - (r - l) * e, cy - h, r, cy + h)
                return 1f
            }
            "iris" -> {
                iris.reset()
                iris.addCircle(cx, cy, max(w, h) * 0.75f * e + 0.1f, Path.Direction.CW)
                c.clipPath(iris)
                return 1f
            }
            "blink" -> return if ((p * 7).toInt() % 2 == 0) 0f else 1f
            "glitch" -> {
                val k = (p * 14).toInt()
                if (k < 11) c.translate((((k * 7919) % 7) - 3) * 2.6f * d, (((k * 31) % 3) - 1) * 2.5f * d)
                return if (k < 11 && k % 3 == 0) 0.2f else 1f
            }
            else -> { // slide: all the way out from behind the camera
                c.translate(dir * (1f - e) * far, 0f)
                return quick
            }
        }
        return e
    }
}

/** A motion made in the animation builder: where content starts from, and how it settles. */
data class CustomMotion(
    /** Where it starts, in dp: plus is from the camera, minus from the edge. */
    val x: Int = 10,
    /** Plus is from below, minus from above. */
    val y: Int = 0,
    val turn: Int = 0,
    /** Starting size in percent. */
    val size: Int = 100,
    val fade: Boolean = true,
    /** smooth | spring | bounce | over */
    val curve: String = "smooth",
) {
    override fun toString() = "$PRE$x,$y,$turn,$size,${if (fade) 1 else 0},$curve"

    companion object {
        private const val PRE = "custom:"
        fun isCustom(kind: String) = kind.startsWith(PRE)
        fun parse(kind: String): CustomMotion? = try {
            val f = kind.removePrefix(PRE).split(',')
            CustomMotion(f[0].toInt(), f[1].toInt(), f[2].toInt(), f[3].toInt(), f[4] == "1", f[5])
        } catch (_: Exception) {
            null
        }
    }
}

/** Small shapes shared by the effects and the entry animations. */
internal object Bits {
    /** A four-pointed twinkle. */
    fun star(c: Canvas, x: Float, y: Float, r: Float, p: Path, paint: Paint) {
        if (r <= 0f) return
        val k = r * 0.16f
        p.reset()
        p.moveTo(x, y - r)
        p.quadTo(x + k, y - k, x + r, y)
        p.quadTo(x + k, y + k, x, y + r)
        p.quadTo(x - k, y + k, x - r, y)
        p.quadTo(x - k, y - k, x, y - r)
        p.close()
        c.drawPath(p, paint)
    }

    fun heart(c: Canvas, x: Float, y: Float, r: Float, p: Path, paint: Paint) {
        if (r <= 0f) return
        p.reset()
        p.moveTo(x, y + r * 0.9f)
        p.cubicTo(x - r * 1.5f, y - r * 0.1f, x - r * 0.8f, y - r * 1.1f, x, y - r * 0.35f)
        p.cubicTo(x + r * 0.8f, y - r * 1.1f, x + r * 1.5f, y - r * 0.1f, x, y + r * 0.9f)
        p.close()
        c.drawPath(p, paint)
    }
}
