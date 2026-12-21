package com.emill21.nesos

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.text.TextPaint
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** The shapes an icon tile can take. */
object Shapes {
    val all = listOf(
        "circle" to "Circle", "squircle" to "Squircle", "rounded" to "Rounded", "square" to "Square",
        "leaf" to "Leaf", "pebble" to "Pebble", "arrow" to "Arrow", "diamond" to "Diamond", "cookie" to "Cookie",
    )

    fun path(shape: String, r: RectF, out: Path) {
        out.reset()
        val s = min(r.width(), r.height())
        when (shape) {
            "circle" -> out.addOval(r, Path.Direction.CW)
            "rounded" -> out.addRoundRect(r, s * 0.18f, s * 0.18f, Path.Direction.CW)
            "square" -> out.addRoundRect(r, s * 0.05f, s * 0.05f, Path.Direction.CW)
            "leaf" -> {
                val big = s * 0.5f
                val small = s * 0.12f
                out.addRoundRect(r, floatArrayOf(big, big, small, small, big, big, small, small), Path.Direction.CW)
            }
            "pebble" -> {
                val a = s * 0.5f
                val b = s * 0.36f
                out.addRoundRect(r, floatArrayOf(a, b, b, a, a, b, b, a), Path.Direction.CW)
            }
            "arrow" -> {
                // A rounded play shape.
                val k = s * 0.16f
                out.moveTo(r.left + k, r.top)
                out.lineTo(r.left + s * 0.5f, r.top)
                out.quadTo(r.right, r.top + s * 0.1f, r.right, r.centerY())
                out.quadTo(r.right, r.bottom - s * 0.1f, r.left + s * 0.5f, r.bottom)
                out.lineTo(r.left + k, r.bottom)
                out.quadTo(r.left, r.bottom, r.left, r.bottom - k)
                out.lineTo(r.left, r.top + k)
                out.quadTo(r.left, r.top, r.left + k, r.top)
                out.close()
            }
            "diamond" -> {
                val cx = r.centerX()
                val cy = r.centerY()
                val h = s * 0.56f
                out.moveTo(cx, cy - h)
                out.lineTo(cx + h, cy)
                out.lineTo(cx, cy + h)
                out.lineTo(cx - h, cy)
                out.close()
            }
            "cookie" -> {
                val cx = r.centerX()
                val cy = r.centerY()
                val n = 9
                for (i in 0..72) {
                    val ang = 2 * PI * i / 72
                    val rr = s / 2 * (0.88f + 0.12f * cos(ang * n).toFloat())
                    val x = cx + (cos(ang) * rr).toFloat()
                    val y = cy + (sin(ang) * rr).toFloat()
                    if (i == 0) out.moveTo(x, y) else out.lineTo(x, y)
                }
                out.close()
            }
            else -> out.addRoundRect(r, s * 0.32f, s * 0.32f, Path.Direction.CW) // squircle
        }
    }
}

/**
 * What one side of the camera shows, fully worked out, ready to draw.
 * [kind] is one of: native, glyph, ring, disc, app, iconlabel, label, text, battery, battery_o,
 * battery_v, battery_vo, dot, none.
 */
class SideSpec {
    var kind = "none"
    var glyph = ""
    var text = ""
    var level = -1
    var app: Bitmap? = null
    var color = Color.WHITE
    var iconStyle = "tonal"
    var shape = "squircle"
    var effect = "none"
}

/** Draws side content; shared by the island and the editor preview so they match. */
object SideArt {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val path = Path()
    private val box = RectF()
    private val box2 = RectF()

    private const val DARK = 0xFF101014.toInt()

    fun tileSize(h: Float, d: Float) = h - 8f * d

    private fun hasTile(kind: String) = kind == "native" || kind == "glyph" || kind == "app" || kind == "iconlabel" || kind == "battery"

    fun width(s: SideSpec, h: Float, d: Float, tp: TextPaint, textSize: Float): Float {
        val ts = tileSize(h, d)
        return when (s.kind) {
            "none" -> 0f
            "dot" -> 8f * d
            "native", "glyph", "ring", "disc", "app", "battery" -> ts
            "battery_o" -> ts * 1.05f
            "battery_v", "battery_vo" -> ts * 0.62f
            "label", "text" -> {
                tp.textSize = textSize
                tp.measureText(s.text)
            }
            "iconlabel" -> {
                tp.textSize = textSize
                ts + 6f * d + tp.measureText(s.text)
            }
            else -> 0f
        }
    }

    /** True if this side keeps moving (effects that animate), so the caller keeps drawing frames. */
    fun animates(s: SideSpec) = s.effect == "colorshift" || s.effect == "hologram" || s.effect == "particles"

    private fun shifted(color: Int, now: Long): Int {
        val hsv = FloatArray(3)
        Color.colorToHSV(color, hsv)
        if (hsv[1] < 0.15f) hsv[1] = 0.6f
        hsv[0] = (hsv[0] + (now % 4000L) / 4000f * 360f) % 360f
        return Color.HSVToColor(Color.alpha(color), hsv)
    }

    private fun withAlpha(c: Int, a: Float) = (c and 0x00FFFFFF) or ((Color.alpha(c) * a.coerceIn(0f, 1f)).toInt() shl 24)

    /**
     * Draws [s] starting at [x] (its left edge), centred on [cy].
     * [native] draws the island's own built-in icon for alerts: (canvas, x, cy, size, color).
     */
    fun draw(
        c: Canvas, s: SideSpec, x: Float, cy: Float, h: Float, d: Float, tp: TextPaint, textSize: Float,
        a: Float, now: Long, native: ((Canvas, Float, Float, Float, Int) -> Unit)? = null,
    ) {
        if (s.kind == "none" || a <= 0f) return
        val color = if (s.effect == "colorshift") shifted(s.color, now) else s.color
        val ts = tileSize(h, d)
        val tile = hasTile(s.kind)
        val styled = tile && s.iconStyle != "plain"
        if (tile) box.set(x, cy - ts / 2, x + ts, cy + ts / 2)

        // The tile behind the icon.
        if (styled) {
            Shapes.path(s.shape, box, path)
            fill.shader = null
            fill.color = withAlpha(if (s.iconStyle == "filled") color else color, a * if (s.iconStyle == "filled") 1f else 0.26f)
            c.drawPath(path, fill)
            drawEffect(c, s, color, a, now, d)
        } else if (tile && s.effect == "particles") {
            drawEffect(c, s, color, a, now, d)
        }

        val iconCol = withAlpha(if (styled && s.iconStyle == "filled") DARK else color, a)
        val iconSize = if (styled) ts * 0.6f else ts * 0.8f
        val ix = x + ts / 2 - iconSize / 2

        when (s.kind) {
            "native" -> if (native != null) native(c, ix, cy, iconSize, iconCol) else Glyphs.draw(c, s.glyph, ix, cy, iconSize, iconCol)
            "glyph" -> Glyphs.draw(c, s.glyph, ix, cy, iconSize, iconCol)
            "iconlabel" -> {
                Glyphs.draw(c, s.glyph, ix, cy, iconSize, iconCol)
                drawText(c, s.text, x + ts + 6f * d, cy, tp, textSize, withAlpha(Color.WHITE, a), false)
            }
            "app" -> {
                val bmp = s.app
                if (bmp != null) {
                    val pad = if (styled) ts * 0.14f else 0f
                    box2.set(box.left + pad, box.top + pad, box.right - pad, box.bottom - pad)
                    Shapes.path(s.shape, box2, path)
                    c.save()
                    c.clipPath(path)
                    bmpPaint.alpha = (a * 255).toInt()
                    c.drawBitmap(bmp, null, box2, bmpPaint)
                    c.restore()
                } else {
                    fill.color = iconCol
                    c.drawCircle(box.centerX(), cy, iconSize / 2, fill)
                }
            }
            "ring" -> {
                stroke.color = withAlpha(color, a)
                stroke.strokeWidth = ts * 0.08f
                c.drawCircle(x + ts / 2, cy, ts * 0.44f, stroke)
                val g = ts * 0.5f
                Glyphs.draw(c, s.glyph, x + ts / 2 - g / 2, cy, g, withAlpha(color, a))
            }
            "disc" -> {
                fill.color = withAlpha(color, a)
                c.drawCircle(x + ts / 2, cy, ts * 0.48f, fill)
                val g = ts * 0.52f
                Glyphs.draw(c, s.glyph, x + ts / 2 - g / 2, cy, g, withAlpha(DARK, a))
            }
            "battery" -> drawBattery(c, x + ts / 2, cy, ts * 0.66f, ts * 0.36f, s.level, iconCol, a, outline = false, d = d)
            "battery_o" -> drawBattery(c, x + ts * 0.5f, cy, ts * 0.9f, ts * 0.46f, s.level, withAlpha(color, a), a, outline = true, d = d)
            "battery_v" -> drawBatteryV(c, x + ts * 0.31f, cy, ts * 0.5f, ts * 0.86f, s.level, withAlpha(color, a), outline = false, d = d)
            "battery_vo" -> drawBatteryV(c, x + ts * 0.31f, cy, ts * 0.5f, ts * 0.86f, s.level, withAlpha(color, a), outline = true, d = d)
            "label", "text" -> drawText(c, s.text, x, cy, tp, textSize, withAlpha(if (s.kind == "label") Color.WHITE else color, a), true)
            "dot" -> {
                fill.color = withAlpha(color, a)
                c.drawCircle(x + 4f * d, cy, 4f * d, fill)
            }
        }
    }

    private fun drawText(c: Canvas, t: String, x: Float, cy: Float, tp: TextPaint, size: Float, color: Int, bold: Boolean) {
        tp.textSize = size
        tp.color = color
        tp.isFakeBoldText = false
        val old = tp.textAlign
        tp.textAlign = Paint.Align.LEFT
        tp.typeface = if (bold) android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD)
        else android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
        c.drawText(t, x, cy - (tp.ascent() + tp.descent()) / 2, tp)
        tp.textAlign = old
    }

    private fun drawBattery(c: Canvas, cx: Float, cy: Float, w: Float, h: Float, level: Int, color: Int, a: Float, outline: Boolean, d: Float) {
        val lv = if (level < 0) 0.6f else level / 100f
        box2.set(cx - w / 2, cy - h / 2, cx + w / 2 - w * 0.08f, cy + h / 2)
        stroke.color = color
        stroke.strokeWidth = 1.3f * d
        if (outline) c.drawRoundRect(box2, h * 0.28f, h * 0.28f, stroke)
        else {
            fill.color = withAlpha(color, 0.35f * (Color.alpha(color) / 255f))
            c.drawRoundRect(box2, h * 0.28f, h * 0.28f, fill)
        }
        // The nub.
        fill.color = color
        c.drawRoundRect(box2.right + w * 0.02f, cy - h * 0.2f, box2.right + w * 0.08f, cy + h * 0.2f, w * 0.03f, w * 0.03f, fill)
        val inset = if (outline) 2.2f * d else 0f
        val fw = (box2.width() - inset * 2) * lv.coerceIn(0f, 1f)
        c.drawRoundRect(box2.left + inset, box2.top + inset, box2.left + inset + fw, box2.bottom - inset, h * 0.2f, h * 0.2f, fill)
    }

    private fun drawBatteryV(c: Canvas, cx: Float, cy: Float, w: Float, h: Float, level: Int, color: Int, outline: Boolean, d: Float) {
        val lv = if (level < 0) 0.6f else level / 100f
        box2.set(cx - w / 2, cy - h / 2 + h * 0.1f, cx + w / 2, cy + h / 2)
        fill.color = color
        c.drawRoundRect(cx - w * 0.22f, cy - h / 2, cx + w * 0.22f, cy - h / 2 + h * 0.12f, w * 0.1f, w * 0.1f, fill)
        stroke.color = color
        stroke.strokeWidth = 1.3f * d
        if (outline) c.drawRoundRect(box2, w * 0.25f, w * 0.25f, stroke)
        else {
            fill.color = withAlpha(color, 0.35f * (Color.alpha(color) / 255f))
            c.drawRoundRect(box2, w * 0.25f, w * 0.25f, fill)
            fill.color = color
        }
        val inset = if (outline) 2.2f * d else 0f
        val fh = (box2.height() - inset * 2) * lv.coerceIn(0f, 1f)
        fill.color = color
        c.drawRoundRect(box2.left + inset, box2.bottom - inset - fh, box2.right - inset, box2.bottom - inset, w * 0.2f, w * 0.2f, fill)
    }

    /** Glass, hologram and particles over the tile in [box] (its path is in [path]). */
    private fun drawEffect(c: Canvas, s: SideSpec, color: Int, a: Float, now: Long, d: Float) {
        when (s.effect) {
            "glass", "softglass" -> {
                val strong = s.effect == "glass"
                c.save()
                c.clipPath(path)
                fill.shader = LinearGradient(
                    0f, box.top, 0f, box.centerY(),
                    withAlpha(Color.WHITE, a * if (strong) 0.5f else 0.25f), withAlpha(Color.WHITE, 0f), Shader.TileMode.CLAMP,
                )
                c.drawRect(box, fill)
                fill.shader = null
                c.restore()
                stroke.strokeWidth = 1f * d
                stroke.color = withAlpha(Color.WHITE, a * if (strong) 0.4f else 0.18f)
                c.drawPath(path, stroke)
            }
            "hologram" -> {
                c.save()
                c.clipPath(path)
                stroke.strokeWidth = box.width() * 0.12f
                val off = (now % 1600L) / 1600f * box.width() * 2
                for (i in -2..3) {
                    val sx = box.left - box.width() + off + i * box.width() * 0.5f
                    stroke.color = withAlpha(shifted(color, now + i * 300L), a * 0.35f)
                    c.drawLine(sx, box.bottom, sx + box.height(), box.top, stroke)
                }
                c.restore()
            }
            "particles" -> {
                val cx = box.centerX()
                val cy = box.centerY()
                val rr = box.width() * 0.62f
                for (i in 0 until 5) {
                    val ang = (now % 3000L) / 3000.0 * 2 * PI + i * 2 * PI / 5
                    val px = cx + (cos(ang) * rr).toFloat()
                    val py = cy + (sin(ang) * rr * 0.55f).toFloat()
                    val tw = 0.5f + 0.5f * sin(now / 180.0 + i).toFloat()
                    fill.color = withAlpha(color, a * (0.4f + 0.6f * tw))
                    c.drawCircle(px, py, (0.9f + 0.7f * tw) * d, fill)
                }
            }
        }
    }
}
