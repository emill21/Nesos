package com.emill21.nesos

import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** Entry animations played around the island as something arrives. Shared by the island and the editor preview. */
object EntryArt {
    val all = listOf(
        "none" to "None", "sprinkles" to "Sprinkles", "radar" to "Radar", "wavy" to "Wavy", "halo" to "Halo", "pixels" to "Pixels",
        "ripple" to "Ripple", "shock" to "Shockwave", "trace" to "Trace", "comet" to "Comet", "orbit" to "Orbit",
        "rays" to "Rays", "bars" to "Sound bars", "dashes" to "Dashes", "neon" to "Neon", "rainbow" to "Rainbow",
        "confetti" to "Confetti", "fireworks" to "Fireworks", "sparkle" to "Sparkle", "bubbles" to "Bubbles",
        "hearts" to "Hearts", "snow" to "Snow", "rain" to "Rain", "embers" to "Embers", "flames" to "Flames",
        "petals" to "Petals", "notes" to "Music notes", "lightning" to "Lightning", "splash" to "Splash",
        "spiral" to "Spiral", "echo" to "Echo", "beacon" to "Beacon", "gather" to "Gather", "dots" to "Dot ring",
        "blocks" to "Blocks", "pinwheel" to "Pinwheel",
    )

    /** How long one takes at normal speed. */
    const val MS = 1000f

    fun label(key: String?) = all.firstOrNull { it.first == (key ?: "none") }?.second ?: "None"

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG)
    private var glowBlur = 0f
    private val tmp = RectF()
    private val path = Path()
    private val party = intArrayOf(
        0xFFFF6B6B.toInt(), 0xFFFFD166.toInt(), 0xFF06D6A0.toInt(), 0xFF4DABF7.toInt(), 0xFFB197FC.toInt(), 0xFFFF8CC6.toInt(),
    )

    // The point [edge] last worked out, and the direction pointing away from the island there.
    private var ex = 0f
    private var ey = 0f
    private var nx = 0f
    private var ny = 0f

    private fun withAlpha(c: Int, a: Float) = (c and 0x00FFFFFF) or ((Color.alpha(c) * a.coerceIn(0f, 1f)).toInt() shl 24)

    private fun hsv(h: Float) = Color.HSVToColor(floatArrayOf(((h % 360f) + 360f) % 360f, 0.6f, 1f))

    /** A made-up but steady number from 0 to 1 for item [i]. */
    private fun rnd(i: Int, salt: Int = 0): Float {
        val v = sin(i * 12.9898 + salt * 78.233) * 43758.5453
        return (v - Math.floor(v)).toFloat()
    }

    /** The point [t] (0→1) of the way round the island's outline, pushed out by [g]. */
    private fun edge(isl: RectF, t: Float, g: Float) {
        val r = isl.height() / 2
        val rr = r + g
        val line = (isl.width() - 2 * r).coerceAtLeast(0f)
        val arc = (PI * rr).toFloat()
        val total = 2 * line + 2 * arc
        var s = ((t % 1f) + 1f) % 1f * total
        val cy = isl.centerY()
        val l = isl.left + r
        val rt = l + line
        if (s < line) {
            ex = l + s; ey = cy - rr; nx = 0f; ny = -1f
            return
        }
        s -= line
        if (s < arc) {
            val a = -PI / 2 + s / rr
            nx = cos(a).toFloat(); ny = sin(a).toFloat()
            ex = rt + nx * rr; ey = cy + ny * rr
            return
        }
        s -= arc
        if (s < line) {
            ex = rt - s; ey = cy + rr; nx = 0f; ny = 1f
            return
        }
        s -= line
        val a = PI / 2 + s / rr
        nx = cos(a).toFloat(); ny = sin(a).toFloat()
        ex = l + nx * rr; ey = cy + ny * rr
    }

    private fun blur(d: Float) {
        val b = 10f * d
        if (glowBlur != b) {
            glowBlur = b
            glow.maskFilter = BlurMaskFilter(b, BlurMaskFilter.Blur.NORMAL)
        }
    }

    private fun outline(c: Canvas, isl: RectF, r: Float, g: Float, p: Paint) {
        tmp.set(isl)
        tmp.inset(-g, -g)
        c.drawRoundRect(tmp, r + g, r + g, p)
    }

    /** Draws [style] around [isl] (corner radius [r]); [p] runs 0 to 1 over the animation. */
    fun draw(c: Canvas, style: String, isl: RectF, r: Float, color: Int, p: Float, a: Float, d: Float, now: Long) {
        val e = 1f - (1f - p) * (1f - p)
        val fade = (1f - p) * a
        val hump = sin(PI * p).toFloat() * a
        when (style) {
            "radar" -> for (k in 0..1) {
                val q = (p - k * 0.25f).coerceIn(0f, 1f)
                if (q <= 0f) continue
                val g = 16f * d * (1f - (1f - q) * (1f - q))
                tmp.set(isl)
                tmp.inset(-g, -g)
                stroke.strokeWidth = 2f * d * (1f - q) + 0.5f * d
                stroke.color = withAlpha(color, 0.7f * (1f - q) * a)
                c.drawRoundRect(tmp, r + g, r + g, stroke)
            }
            "halo" -> {
                val blur = 10f * d
                if (glowBlur != blur) {
                    glowBlur = blur
                    glow.maskFilter = android.graphics.BlurMaskFilter(blur, android.graphics.BlurMaskFilter.Blur.NORMAL)
                }
                val g = 4f * d * e
                tmp.set(isl)
                tmp.inset(-g, -g)
                glow.color = withAlpha(color, 0.75f * sin(PI * p).toFloat() * a)
                c.drawRoundRect(tmp, r + g, r + g, glow)
            }
            "wavy" -> {
                val g = 10f * d * e
                stroke.strokeWidth = 1.6f * d
                stroke.color = withAlpha(color, 0.8f * fade)
                path.reset()
                val n = 64
                for (i in 0..n) {
                    val ang = 2 * PI * i / n
                    val wob = 2.5f * d * sin(ang * 10 + p * 12).toFloat()
                    val px = isl.centerX() + cos(ang).toFloat() * (isl.width() / 2 + g + wob)
                    val py = isl.centerY() + sin(ang).toFloat() * (isl.height() / 2 + g + wob)
                    if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                }
                path.close()
                c.drawPath(path, stroke)
            }
            "sprinkles" -> for (i in 0 until 14) {
                val ang = 2 * PI * i / 14 + i * 0.37
                val dist = 6f * d + 22f * d * e
                val px = isl.centerX() + cos(ang).toFloat() * (isl.width() / 2 + dist * 0.6f)
                val py = isl.centerY() + sin(ang).toFloat() * (isl.height() / 2 + dist * 0.45f)
                fill.color = withAlpha(if (i % 3 == 0) Color.WHITE else color, fade)
                c.drawCircle(px, py, 1.4f * d + 0.8f * d * (i % 2), fill)
            }
            "pixels" -> for (i in 0 until 22) {
                val ang = 2 * PI * i / 22
                val jitter = ((i * 37) % 11) / 11f
                val dist = 3f * d + 14f * d * e * (0.5f + jitter)
                val px = isl.centerX() + cos(ang).toFloat() * (isl.width() / 2 + dist)
                val py = isl.centerY() + sin(ang).toFloat() * (isl.height() / 2 + dist * 0.6f)
                val sz = 2.2f * d
                val blink = if (((now / 60) + i) % 3 == 0L) 0.4f else 1f
                fill.color = withAlpha(color, fade * blink)
                c.drawRect(px - sz / 2, py - sz / 2, px + sz / 2, py + sz / 2, fill)
            }
            "ripple" -> for (k in 0..2) {
                val q = (p * 1.3f - k * 0.15f).coerceIn(0f, 1f)
                if (q <= 0f) continue
                stroke.strokeWidth = 1.2f * d
                stroke.color = withAlpha(color, 0.9f * (1f - q) * a)
                outline(c, isl, r, 20f * d * q, stroke)
            }
            "shock" -> {
                val q = 1f - (1f - p) * (1f - p) * (1f - p)
                stroke.strokeWidth = 7f * d * (1f - p) + 0.4f * d
                stroke.color = withAlpha(color, 0.75f * fade)
                outline(c, isl, r, 24f * d * q, stroke)
            }
            "trace" -> {
                // A line draws itself round the island, then lets go.
                val head = min(1f, p * 1.5f)
                val tail = ((p - 0.45f) / 0.55f).coerceIn(0f, 1f)
                stroke.strokeWidth = 2.2f * d
                stroke.color = withAlpha(color, a)
                if (head > tail) {
                    path.reset()
                    val n = 48
                    for (i in 0..n) {
                        edge(isl, 0.25f + tail + (head - tail) * i / n, 3f * d)
                        if (i == 0) path.moveTo(ex, ey) else path.lineTo(ex, ey)
                    }
                    c.drawPath(path, stroke)
                }
            }
            "comet" -> for (i in 0 until 26) {
                edge(isl, e * 1.4f - i * 0.011f, 4f * d)
                val k = 1f - i / 26f
                fill.color = withAlpha(if (i < 2) Color.WHITE else color, k * k * min(1f, (1f - p) * 4f) * a)
                c.drawCircle(ex, ey, (0.5f + 2.3f * k) * d, fill)
            }
            "orbit" -> for (k in 0 until 3) {
                for (i in 0 until 6) {
                    edge(isl, p * 0.9f + k / 3f - i * 0.012f, 7f * d)
                    val q = 1f - i / 6f
                    fill.color = withAlpha(color, q * hump)
                    c.drawCircle(ex, ey, 2.4f * d * q, fill)
                }
            }
            "rays" -> for (i in 0 until 28) {
                edge(isl, i / 28f, 0f)
                val len = (7f + 6f * rnd(i)) * d
                val from = 3f * d + 14f * d * e
                stroke.strokeWidth = 1.7f * d
                stroke.color = withAlpha(color, fade)
                c.drawLine(ex + nx * from, ey + ny * from, ex + nx * (from + len * (1f - p)), ey + ny * (from + len * (1f - p)), stroke)
            }
            "bars" -> for (i in 0 until 34) {
                edge(isl, i / 34f, 2.5f * d)
                val v = abs(sin(now / 110.0 + i * 1.7)).toFloat() * hump
                stroke.strokeWidth = 2.2f * d
                stroke.color = withAlpha(color, 0.9f * hump)
                c.drawLine(ex, ey, ex + nx * 12f * d * v, ey + ny * 12f * d * v, stroke)
            }
            "dashes" -> for (i in 0 until 16) {
                val t = i / 16f + p * 0.35f
                stroke.strokeWidth = 2.4f * d
                stroke.color = withAlpha(color, hump)
                edge(isl, t, 5f * d)
                val sx = ex
                val sy = ey
                edge(isl, t + 0.022f, 5f * d)
                c.drawLine(sx, sy, ex, ey, stroke)
            }
            "neon" -> {
                blur(d)
                val on = if (p < 0.08f || p in 0.13f..0.17f || p in 0.24f..0.27f) 0.15f else 1f
                val k = on * min(1f, (1f - p) * 2.4f) * a
                glow.color = withAlpha(color, 0.8f * k)
                outline(c, isl, r, 2f * d, glow)
                stroke.strokeWidth = 1.8f * d
                stroke.color = withAlpha(Color.WHITE, 0.9f * k)
                outline(c, isl, r, 2.5f * d, stroke)
            }
            "rainbow" -> {
                stroke.strokeWidth = 3f * d
                val n = 48
                for (i in 0 until n) {
                    edge(isl, i / n.toFloat(), 3f * d + 4f * d * e)
                    val sx = ex
                    val sy = ey
                    edge(isl, (i + 1f) / n, 3f * d + 4f * d * e)
                    stroke.color = withAlpha(hsv(360f * i / n + p * 500f), hump)
                    c.drawLine(sx, sy, ex, ey, stroke)
                }
            }
            "confetti" -> for (i in 0 until 34) {
                edge(isl, rnd(i), 0f)
                val go = (10f + 20f * rnd(i, 1)) * d * e
                val px = ex + nx * go + (rnd(i, 2) - 0.5f) * 10f * d * p
                val py = ey + ny * go * 0.8f + 16f * d * p * p
                fill.color = withAlpha(party[i % party.size], min(1f, (1f - p) * 2f) * a)
                c.save()
                c.rotate(360f * (rnd(i, 3) + p * (1f + rnd(i, 4))), px, py)
                c.drawRect(px - 1.9f * d, py - 1.1f * d, px + 1.9f * d, py + 1.1f * d, fill)
                c.restore()
            }
            "fireworks" -> for (k in 0 until 4) {
                val q = ((p - k * 0.16f) / 0.5f).coerceIn(0f, 1f)
                if (q <= 0f || q >= 1f) continue
                edge(isl, floatArrayOf(0.12f, 0.58f, 0.36f, 0.86f)[k], 13f * d)
                val ox = ex
                val oy = ey
                val grow = 1f - (1f - q) * (1f - q)
                for (i in 0 until 10) {
                    val an = 2 * PI * i / 10 + k
                    fill.color = withAlpha(party[(k * 2 + i % 2) % party.size], (1f - q) * a)
                    c.drawCircle(ox + cos(an).toFloat() * 13f * d * grow, oy + sin(an).toFloat() * 13f * d * grow + 3f * d * q * q, 1.5f * d * (1f - 0.5f * q), fill)
                }
            }
            "sparkle" -> for (i in 0 until 14) {
                val q = ((p - 0.45f * rnd(i, 1)) / 0.55f).coerceIn(0f, 1f)
                edge(isl, i / 14f + 0.03f * rnd(i), (4f + 14f * rnd(i, 2)) * d)
                val s = sin(PI * q).toFloat()
                fill.color = withAlpha(if (i % 3 == 0) Color.WHITE else color, s * a)
                Bits.star(c, ex, ey, (3f + 3.5f * rnd(i, 3)) * d * s, path, fill)
            }
            "bubbles" -> for (i in 0 until 16) {
                val q = ((p - 0.3f * rnd(i, 1)) / 0.7f).coerceIn(0f, 1f)
                edge(isl, rnd(i), 2f * d)
                stroke.strokeWidth = 1.1f * d
                stroke.color = withAlpha(color, sin(PI * q).toFloat() * a)
                c.drawCircle(ex + nx * 18f * d * q + 2f * d * sin(q * 9.0 + i).toFloat(), ey + ny * 14f * d * q - 6f * d * q, (1.6f + 2.6f * rnd(i, 2)) * d * (0.5f + 0.5f * q), stroke)
            }
            "hearts" -> for (i in 0 until 12) {
                val q = ((p - 0.3f * rnd(i, 1)) / 0.7f).coerceIn(0f, 1f)
                edge(isl, i / 12f, 2f * d)
                fill.color = withAlpha(if (i % 2 == 0) 0xFFFF5C8A.toInt() else color, sin(PI * q).toFloat() * a)
                Bits.heart(c, ex + nx * 17f * d * q + 2f * d * sin(q * 8.0 + i).toFloat(), ey + ny * 14f * d * q, (2.4f + 1.8f * rnd(i, 2)) * d, path, fill)
            }
            "snow" -> for (i in 0 until 24) {
                val q = (p * 1.2f - 0.2f * rnd(i, 1)).coerceIn(0f, 1f)
                val px = isl.left - 16f * d + (isl.width() + 32f * d) * rnd(i)
                val py = isl.top - 16f * d + (isl.height() + 36f * d) * ((rnd(i, 2) + q * 0.7f) % 1f)
                fill.color = withAlpha(Color.WHITE, sin(PI * q).toFloat() * a)
                c.drawCircle(px + 3f * d * sin(q * 6.0 + i).toFloat(), py, (1f + 1.2f * rnd(i, 3)) * d, fill)
            }
            "rain" -> for (i in 0 until 26) {
                val q = (rnd(i, 1) + p * 1.6f) % 1f
                val px = isl.left - 14f * d + (isl.width() + 28f * d) * rnd(i)
                val py = isl.top - 14f * d + (isl.height() + 40f * d) * q
                stroke.strokeWidth = 1.2f * d
                stroke.color = withAlpha(0xFF7CC4FF.toInt(), 0.9f * hump)
                c.drawLine(px, py, px - 1.6f * d, py + 7f * d, stroke)
            }
            "embers" -> for (i in 0 until 24) {
                val q = ((p - 0.25f * rnd(i, 1)) / 0.75f).coerceIn(0f, 1f)
                edge(isl, rnd(i), d)
                fill.color = withAlpha(if (i % 2 == 0) 0xFFFFB13D.toInt() else 0xFFFF5A36.toInt(), sin(PI * q).toFloat() * a)
                c.drawCircle(ex + nx * 14f * d * q + 3f * d * sin(q * 9.0 + i).toFloat(), ey + ny * 10f * d * q - 12f * d * q, (2f - 1.2f * q) * d, fill)
            }
            "flames" -> for (layer in 0..1) {
                val n = 72
                path.reset()
                for (i in 0..n) {
                    val lick = abs(sin(i * PI / 3)).toFloat() * (0.6f + 0.4f * sin(now / 70.0 + (i % n) * 1.3).toFloat())
                    edge(isl, i / n.toFloat(), (1f + (if (layer == 0) 15f else 8f) * lick * sin(PI * p).toFloat()) * d)
                    if (i == 0) path.moveTo(ex, ey) else path.lineTo(ex, ey)
                }
                path.close()
                fill.color = withAlpha(if (layer == 0) 0xFFFF4D2E.toInt() else 0xFFFFC23D.toInt(), 0.85f * hump)
                c.drawPath(path, fill)
            }
            "petals" -> for (i in 0 until 16) {
                val q = ((p - 0.2f * rnd(i, 1)) / 0.8f).coerceIn(0f, 1f)
                edge(isl, i / 16f, 3f * d)
                val px = ex + nx * 18f * d * q + 4f * d * sin(q * 5.0 + i).toFloat()
                val py = ey + ny * 10f * d * q + 10f * d * q * q
                fill.color = withAlpha(if (i % 2 == 0) 0xFFFFB3D1.toInt() else 0xFFFF8FBC.toInt(), sin(PI * q).toFloat() * a)
                c.save()
                c.rotate(360f * (rnd(i, 2) + q * 0.8f), px, py)
                c.drawOval(px - 3.2f * d, py - 1.7f * d, px + 3.2f * d, py + 1.7f * d, fill)
                c.restore()
            }
            "notes" -> for (i in 0 until 9) {
                val q = ((p - 0.3f * rnd(i, 1)) / 0.7f).coerceIn(0f, 1f)
                edge(isl, i / 9f, 4f * d)
                val px = ex + nx * 14f * d * q + 3f * d * sin(q * 7.0 + i).toFloat()
                val py = ey + ny * 12f * d * q
                Glyphs.draw(c, "music", px - 5f * d, py, 10f * d, withAlpha(if (i % 2 == 0) color else Color.WHITE, sin(PI * q).toFloat() * a))
            }
            "lightning" -> {
                val beat = (p * 9).toInt()
                if (beat % 2 == 0 && p < 0.8f) for (i in 0 until 7) {
                    edge(isl, rnd(i, beat), d)
                    path.reset()
                    path.moveTo(ex, ey)
                    for (k in 1..4) {
                        val j = (rnd(i * 5 + k, beat + 9) - 0.5f) * 9f * d
                        path.lineTo(ex + nx * 5f * d * k - ny * j, ey + ny * 5f * d * k + nx * j)
                    }
                    stroke.strokeWidth = 1.7f * d
                    stroke.color = withAlpha(if (i % 2 == 0) Color.WHITE else color, a * (1f - p * 0.6f))
                    c.drawPath(path, stroke)
                }
            }
            "splash" -> for (i in 0 until 22) {
                edge(isl, i / 22f, 0f)
                val go = (12f + 16f * rnd(i, 1)) * d
                fill.color = withAlpha(color, min(1f, (1f - p) * 2f) * a)
                c.drawCircle(ex + nx * go * e, ey + ny * go * e + 20f * d * p * p, (1.2f + 1.8f * rnd(i, 2)) * d * (1f - 0.6f * p), fill)
            }
            "spiral" -> for (i in 0 until 44) {
                val k = i / 44f
                edge(isl, k * 2f + p * 0.8f, (1f + 20f * k * e) * d)
                fill.color = withAlpha(color, hump * (1f - k * 0.7f))
                c.drawCircle(ex, ey, (2.1f - 1.1f * k) * d, fill)
            }
            "echo" -> for (k in 3 downTo 1) {
                val q = (p * 1.25f - k * 0.06f).coerceIn(0f, 1f)
                fill.color = withAlpha(color, 0.28f * (1f - q) * a)
                outline(c, isl, r, 6f * d * k * sin(PI * q / 2).toFloat(), fill)
            }
            "beacon" -> {
                blur(d)
                val k = abs(sin(p * 2 * PI)).toFloat() * a
                glow.color = withAlpha(color, 0.85f * k)
                outline(c, isl, r, 5f * d * k, glow)
            }
            "gather" -> for (i in 0 until 26) {
                // Dots fly in from outside and land on the edge.
                val q = ((p - 0.35f * rnd(i, 1)) / 0.65f).coerceIn(0f, 1f)
                edge(isl, i / 26f, 24f * d * (1f - q) * (1f - q))
                fill.color = withAlpha(color, sin(PI * q).toFloat() * a)
                c.drawCircle(ex, ey, (1.2f + 1.2f * rnd(i, 2)) * d, fill)
            }
            "dots" -> for (i in 0 until 30) {
                val lit = 0.5f + 0.5f * sin(p * 14.0 - i * 2 * PI / 15).toFloat()
                edge(isl, i / 30f, (4f + 4f * lit) * d)
                fill.color = withAlpha(color, hump * (0.3f + 0.7f * lit))
                c.drawCircle(ex, ey, (1f + 1.2f * lit) * d, fill)
            }
            "blocks" -> for (i in 0 until 20) {
                val q = ((p - 0.3f * (i % 5) / 5f) / 0.7f).coerceIn(0f, 1f)
                edge(isl, i / 20f, (3f + 12f * q) * d)
                val sz = 3.2f * d * (1f - q)
                fill.color = withAlpha(if (i % 2 == 0) color else hsv(i * 18f), (1f - q) * a)
                c.drawRoundRect(ex - sz, ey - sz, ex + sz, ey + sz, sz * 0.35f, sz * 0.35f, fill)
            }
            "pinwheel" -> for (i in 0 until 12) {
                edge(isl, i / 12f + p * 0.5f, 3f * d)
                val sx = ex
                val sy = ey
                edge(isl, i / 12f + p * 0.5f + 0.05f, 17f * d * sin(PI * p).toFloat() + 3f * d)
                stroke.strokeWidth = 2f * d
                stroke.color = withAlpha(if (i % 2 == 0) color else Color.WHITE, hump)
                c.drawLine(sx, sy, ex, ey, stroke)
            }
        }
    }
}
