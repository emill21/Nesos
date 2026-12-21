package com.emill21.nesos

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import kotlin.math.cos
import kotlin.math.sin

/**
 * Small line icons the island draws itself (no image files), for alerts and Nesos's own pills.
 * Each one fills a square of [s] whose left edge is [x] and whose middle is [cy].
 */
object Glyphs {
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val path = Path()
    private val box = RectF()

    fun draw(c: Canvas, name: String, x: Float, cy: Float, s: Float, color: Int) {
        stroke.color = color
        stroke.strokeWidth = s * 0.11f
        fill.color = color
        val cx = x + s / 2
        val top = cy - s / 2
        val bottom = cy + s / 2
        when (name) {
            "wifi" -> {
                for (i in 1..3) {
                    val r = s * 0.17f * i
                    box.set(cx - r, bottom - s * 0.12f - r, cx + r, bottom - s * 0.12f + r)
                    c.drawArc(box, 225f, 90f, false, stroke)
                }
                c.drawCircle(cx, bottom - s * 0.12f, s * 0.07f, fill)
            }
            "hotspot" -> {
                c.drawCircle(cx, cy, s * 0.09f, fill)
                for (i in 1..2) {
                    val r = s * 0.2f * i
                    box.set(cx - r, cy - r, cx + r, cy + r)
                    c.drawArc(box, 200f, 140f, false, stroke)
                    c.drawArc(box, 20f, 140f, false, stroke)
                }
            }
            "vpn" -> {
                // A key.
                c.drawCircle(x + s * 0.28f, cy, s * 0.17f, stroke)
                c.drawLine(x + s * 0.45f, cy, x + s * 0.95f, cy, stroke)
                c.drawLine(x + s * 0.8f, cy, x + s * 0.8f, cy + s * 0.18f, stroke)
                c.drawLine(x + s * 0.66f, cy, x + s * 0.66f, cy + s * 0.14f, stroke)
            }
            "plane" -> {
                path.reset()
                path.moveTo(cx, top)
                path.lineTo(cx + s * 0.08f, cy - s * 0.12f)
                path.lineTo(x + s, cy + s * 0.1f)
                path.lineTo(x + s, cy + s * 0.2f)
                path.lineTo(cx + s * 0.08f, cy + s * 0.08f)
                path.lineTo(cx + s * 0.06f, bottom - s * 0.16f)
                path.lineTo(cx + s * 0.2f, bottom - s * 0.02f)
                path.lineTo(cx - s * 0.2f, bottom - s * 0.02f)
                path.lineTo(cx - s * 0.06f, bottom - s * 0.16f)
                path.lineTo(cx - s * 0.08f, cy + s * 0.08f)
                path.lineTo(x, cy + s * 0.2f)
                path.lineTo(x, cy + s * 0.1f)
                path.lineTo(cx - s * 0.08f, cy - s * 0.12f)
                path.close()
                c.drawPath(path, fill)
            }
            "location" -> {
                path.reset()
                path.moveTo(cx, bottom)
                path.cubicTo(cx - s * 0.5f, cy, cx - s * 0.38f, top, cx, top)
                path.cubicTo(cx + s * 0.38f, top, cx + s * 0.5f, cy, cx, bottom)
                c.drawPath(path, stroke)
                c.drawCircle(cx, cy - s * 0.12f, s * 0.11f, fill)
            }
            "sun" -> {
                c.drawCircle(cx, cy, s * 0.2f, stroke)
                for (i in 0 until 8) {
                    val ang = Math.PI * i / 4
                    val r0 = s * 0.33f
                    val r1 = s * 0.46f
                    c.drawLine(
                        cx + (cos(ang) * r0).toFloat(), cy + (sin(ang) * r0).toFloat(),
                        cx + (cos(ang) * r1).toFloat(), cy + (sin(ang) * r1).toFloat(), stroke,
                    )
                }
            }
            "theme" -> {
                c.drawCircle(cx, cy, s * 0.42f, stroke)
                box.set(cx - s * 0.42f, cy - s * 0.42f, cx + s * 0.42f, cy + s * 0.42f)
                c.drawArc(box, 90f, 180f, true, fill)
            }
            "rotate" -> {
                box.set(cx - s * 0.38f, cy - s * 0.38f, cx + s * 0.38f, cy + s * 0.38f)
                c.drawArc(box, 200f, 120f, false, stroke)
                c.drawArc(box, 20f, 120f, false, stroke)
                // Arrow heads.
                val ax = cx + s * 0.38f * cos(Math.toRadians(320.0)).toFloat()
                val ay = cy + s * 0.38f * sin(Math.toRadians(320.0)).toFloat()
                c.drawLine(ax, ay, ax - s * 0.16f, ay - s * 0.02f, stroke)
                c.drawLine(ax, ay, ax + s * 0.02f, ay + s * 0.16f, stroke)
                val bx = cx + s * 0.38f * cos(Math.toRadians(140.0)).toFloat()
                val by = cy + s * 0.38f * sin(Math.toRadians(140.0)).toFloat()
                c.drawLine(bx, by, bx + s * 0.16f, by + s * 0.02f, stroke)
                c.drawLine(bx, by, bx - s * 0.02f, by - s * 0.16f, stroke)
            }
            "usb" -> {
                c.drawLine(cx, top + s * 0.08f, cx, bottom - s * 0.12f, stroke)
                c.drawCircle(cx, bottom - s * 0.08f, s * 0.09f, fill)
                c.drawLine(cx, cy + s * 0.12f, cx - s * 0.26f, cy - s * 0.04f, stroke)
                c.drawLine(cx - s * 0.26f, cy - s * 0.04f, cx - s * 0.26f, cy - s * 0.16f, stroke)
                c.drawCircle(cx - s * 0.26f, cy - s * 0.2f, s * 0.07f, fill)
                c.drawLine(cx, cy + s * 0.02f, cx + s * 0.24f, cy - s * 0.12f, stroke)
                box.set(cx + s * 0.17f, cy - s * 0.28f, cx + s * 0.31f, cy - s * 0.14f)
                c.drawRect(box, fill)
                path.reset()
                path.moveTo(cx, top)
                path.lineTo(cx - s * 0.1f, top + s * 0.14f)
                path.lineTo(cx + s * 0.1f, top + s * 0.14f)
                path.close()
                c.drawPath(path, fill)
            }
            "saver" -> {
                box.set(cx - s * 0.22f, top + s * 0.1f, cx + s * 0.22f, bottom)
                c.drawRoundRect(box, s * 0.08f, s * 0.08f, stroke)
                c.drawLine(cx - s * 0.08f, top + s * 0.02f, cx + s * 0.08f, top + s * 0.02f, stroke)
                c.drawLine(cx - s * 0.11f, cy + s * 0.05f, cx + s * 0.11f, cy + s * 0.05f, stroke)
                c.drawLine(cx, cy - s * 0.06f, cx, cy + s * 0.16f, stroke)
            }
            "note" -> {
                box.set(x + s * 0.14f, top + s * 0.06f, x + s * 0.86f, bottom - s * 0.06f)
                c.drawRoundRect(box, s * 0.12f, s * 0.12f, stroke)
                c.drawLine(x + s * 0.3f, cy - s * 0.16f, x + s * 0.7f, cy - s * 0.16f, stroke)
                c.drawLine(x + s * 0.3f, cy + s * 0.02f, x + s * 0.7f, cy + s * 0.02f, stroke)
                c.drawLine(x + s * 0.3f, cy + s * 0.2f, x + s * 0.54f, cy + s * 0.2f, stroke)
            }
            "mic" -> {
                box.set(cx - s * 0.15f, top + s * 0.04f, cx + s * 0.15f, cy + s * 0.14f)
                c.drawRoundRect(box, s * 0.15f, s * 0.15f, fill)
                box.set(cx - s * 0.3f, cy - s * 0.2f, cx + s * 0.3f, cy + s * 0.3f)
                c.drawArc(box, 0f, 180f, false, stroke)
                c.drawLine(cx, cy + s * 0.3f, cx, bottom - s * 0.02f, stroke)
            }
            "speaker" -> {
                path.reset()
                path.moveTo(x + s * 0.06f, cy - s * 0.14f)
                path.lineTo(x + s * 0.24f, cy - s * 0.14f)
                path.lineTo(x + s * 0.48f, cy - s * 0.36f)
                path.lineTo(x + s * 0.48f, cy + s * 0.36f)
                path.lineTo(x + s * 0.24f, cy + s * 0.14f)
                path.lineTo(x + s * 0.06f, cy + s * 0.14f)
                path.close()
                c.drawPath(path, fill)
                for (i in 1..2) {
                    val r = s * 0.17f * i
                    box.set(x + s * 0.5f - r, cy - r, x + s * 0.5f + r, cy + r)
                    c.drawArc(box, -45f, 90f, false, stroke)
                }
            }
            "speed" -> {
                // Down and up arrows side by side.
                val lx = x + s * 0.3f
                val rx = x + s * 0.7f
                c.drawLine(lx, top + s * 0.08f, lx, bottom - s * 0.08f, stroke)
                c.drawLine(lx, bottom - s * 0.08f, lx - s * 0.14f, bottom - s * 0.24f, stroke)
                c.drawLine(lx, bottom - s * 0.08f, lx + s * 0.14f, bottom - s * 0.24f, stroke)
                c.drawLine(rx, bottom - s * 0.08f, rx, top + s * 0.08f, stroke)
                c.drawLine(rx, top + s * 0.08f, rx - s * 0.14f, top + s * 0.24f, stroke)
                c.drawLine(rx, top + s * 0.08f, rx + s * 0.14f, top + s * 0.24f, stroke)
            }
            "torch" -> {
                path.reset()
                path.moveTo(x + s * 0.2f, top + s * 0.04f)
                path.lineTo(x + s * 0.8f, top + s * 0.04f)
                path.lineTo(x + s * 0.68f, cy - s * 0.06f)
                path.lineTo(x + s * 0.68f, bottom - s * 0.02f)
                path.lineTo(x + s * 0.32f, bottom - s * 0.02f)
                path.lineTo(x + s * 0.32f, cy - s * 0.06f)
                path.close()
                c.drawPath(path, fill)
            }
            "bluetooth" -> {
                val l = x + s * 0.24f
                val m = x + s * 0.5f
                val r = x + s * 0.76f
                path.reset()
                path.moveTo(l, cy - s * 0.22f)
                path.lineTo(r, cy + s * 0.2f)
                path.lineTo(m, bottom - s * 0.04f)
                path.lineTo(m, top + s * 0.04f)
                path.lineTo(r, cy - s * 0.2f)
                path.lineTo(l, cy + s * 0.22f)
                c.drawPath(path, stroke)
            }
            "headphones" -> {
                box.set(x + s * 0.1f, top + s * 0.08f, x + s * 0.9f, bottom + s * 0.1f)
                c.drawArc(box, 180f, 180f, false, stroke)
                box.set(x + s * 0.06f, cy, x + s * 0.32f, bottom - s * 0.04f)
                c.drawRoundRect(box, s * 0.08f, s * 0.08f, fill)
                box.set(x + s * 0.68f, cy, x + s * 0.94f, bottom - s * 0.04f)
                c.drawRoundRect(box, s * 0.08f, s * 0.08f, fill)
            }
            else -> c.drawCircle(cx, cy, s * 0.4f, fill)
        }
    }

    /** A slash through an icon, for things that turned off. */
    fun slash(c: Canvas, x: Float, cy: Float, s: Float, color: Int, gapColor: Int) {
        stroke.strokeWidth = s * 0.2f
        stroke.color = gapColor
        c.drawLine(x + s * 0.08f, cy - s * 0.48f, x + s * 0.92f, cy + s * 0.48f, stroke)
        stroke.strokeWidth = s * 0.1f
        stroke.color = color
        c.drawLine(x + s * 0.08f, cy - s * 0.48f, x + s * 0.92f, cy + s * 0.48f, stroke)
    }
}
