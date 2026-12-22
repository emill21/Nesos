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
        "clover" to "Clover", "sunny" to "Sunny", "flower" to "Flower",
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
            "cookie", "clover", "sunny", "flower" -> {
                // Soft-lobed shapes: how many lobes, and how deep they are.
                val cx = r.centerX()
                val cy = r.centerY()
                val (n, deep) = when (shape) {
                    "clover" -> 4 to 0.11f
                    "sunny" -> 8 to 0.065f
                    "flower" -> 6 to 0.10f
                    else -> 9 to 0.07f
                }
                val steps = 144
                for (i in 0..steps) {
                    val ang = 2 * PI * i / steps - PI / 2
                    val rr = s / 2 * (1f - deep + deep * cos((ang + PI / 2) * n).toFloat())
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
    /** default | condensed | mono | serif | casual | cursive */
    var font = "default"
    var textScale = 1f
    /** regular | medium | bold, or "" for the kind's own weight. */
    var weight = ""
    /** Put the words on two lines, one over the other. */
    var stack = false
    /** Tonal or Filled picked for a text option: a flat color behind the words. */
    var textBg = false
    /** Filled: the block is solid and the words turn black (white on a dark color). */
    var textBgFilled = false
    /** Right side: line up stacked words on the outer (right) edge. */
    var alignEnd = false
}

/** Text faces for side content. */
object Faces {
    private val cache = HashMap<String, android.graphics.Typeface>()

    fun get(font: String, weight: String): android.graphics.Typeface = cache.getOrPut("$font/$weight") {
        val family = when (font) {
            "condensed" -> "sans-serif-condensed"
            "mono" -> "monospace"
            "serif" -> "serif"
            "casual" -> "casual"
            "cursive" -> "cursive"
            else -> "sans-serif"
        }
        val base = android.graphics.Typeface.create(family, android.graphics.Typeface.NORMAL)
        val w = when (weight) {
            "regular" -> 400
            "medium" -> 500
            else -> 700
        }
        android.graphics.Typeface.create(base, w, false)
    }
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
            "label", "text" -> textWidth(tp, s, s.text, textSize, h, d, s.kind == "text") + if (hasTextBg(s)) 2 * bgPad(d) else 0f
            "iconlabel" -> ts + 6f * d + textWidth(tp, s, s.text, textSize, h, d, false) + if (hasTextBg(s)) bgPad(d) + 3f * d else 0f
            else -> 0f
        }
    }

    private fun bgPad(d: Float) = 7f * d

    /** Black text on light colors, white on dark ones. */
    fun onColor(c: Int): Int {
        val l = 0.2126f * Color.red(c) + 0.7152f * Color.green(c) + 0.0722f * Color.blue(c)
        return if (l < 110f) Color.WHITE else DARK
    }
    private fun hasTextBg(s: SideSpec) = s.textBg && s.text.isNotBlank() && (s.kind == "label" || s.kind == "text" || s.kind == "iconlabel")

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
        val textBg = hasTextBg(s)
        val tile = hasTile(s.kind) && !textBg
        val styled = tile && s.iconStyle != "plain"
        if (tile) box.set(x, cy - ts / 2, x + ts, cy + ts / 2)

        // Tonal text: one flat, rounded color block behind the words (and icon).
        if (textBg) {
            val w = width(s, h, d, tp, textSize)
            // Stacked words are taller than one line, so the block grows to hold both.
            val bh = if (s.stack && twoLines(s.text) != null) maxOf(ts, h - 4f * d) else ts
            box2.set(x, cy - bh / 2, x + w, cy + bh / 2)
            fill.shader = null
            fill.color = withAlpha(color, a * if (s.textBgFilled) 1f else 0.26f)
            val rr = minOf(bh, ts) / 2
            c.drawRoundRect(box2, rr, rr, fill)
        }
        // Words on a solid block: black, or white if the color itself is dark.
        val onBlock = if (textBg && s.textBgFilled) withAlpha(onColor(color), a) else 0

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
            "iconlabel" -> if (textBg) {
                val g = ts * 0.6f
                Glyphs.draw(c, s.glyph, x + bgPad(d) * 0.6f + (ts - g) / 2, cy, g, if (onBlock != 0) onBlock else withAlpha(color, a))
                drawText(c, s, x + ts + 6f * d + bgPad(d) * 0.6f, cy, tp, textSize, if (onBlock != 0) onBlock else withAlpha(Color.WHITE, a), false, h, d)
            } else {
                Glyphs.draw(c, s.glyph, ix, cy, iconSize, iconCol)
                drawText(c, s, x + ts + 6f * d, cy, tp, textSize, withAlpha(Color.WHITE, a), false, h, d)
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
            "label", "text" -> drawText(
                c, s, x + if (textBg) bgPad(d) else 0f, cy, tp, textSize,
                if (onBlock != 0) onBlock else withAlpha(if (s.kind == "label") Color.WHITE else color, a), s.kind == "text", h, d,
            )
            "dot" -> {
                fill.color = withAlpha(color, a)
                c.drawCircle(x + 4f * d, cy, 4f * d, fill)
            }
        }
    }

    /** Splits words into two lines as evenly as it can, or null if there's only one word. */
    fun twoLines(t: String): Pair<String, String>? {
        val words = t.trim().split(Regex("\\s+"))
        if (words.size < 2) return null
        var best = 1
        var bestDiff = Int.MAX_VALUE
        for (i in 1 until words.size) {
            val a = words.subList(0, i).joinToString(" ").length
            val b = words.subList(i, words.size).joinToString(" ").length
            val diff = kotlin.math.abs(a - b)
            if (diff < bestDiff) {
                bestDiff = diff
                best = i
            }
        }
        return words.subList(0, best).joinToString(" ") to words.subList(best, words.size).joinToString(" ")
    }

    /** The text size for stacked lines: smaller, so two lines fit the island's height. */
    private fun stackedSize(tp: TextPaint, base: Float, h: Float, d: Float): Float {
        val fit = (h - 5f * d) / 2f / 1.12f
        return minOf(base * 0.82f, fit)
    }

    private fun textWidth(tp: TextPaint, s: SideSpec, t: String, size: Float, h: Float, d: Float, bold: Boolean): Float {
        setText(tp, s, size, bold)
        val lines = if (s.stack) twoLines(t) else null
        if (lines == null) return tp.measureText(t)
        tp.textSize = stackedSize(tp, tp.textSize, h, d)
        return maxOf(tp.measureText(lines.first), tp.measureText(lines.second))
    }

    private fun setText(tp: TextPaint, s: SideSpec, size: Float, bold: Boolean) {
        tp.textSize = size * s.textScale
        tp.isFakeBoldText = false
        tp.fontFeatureSettings = null
        tp.typeface = Faces.get(s.font, s.weight.ifEmpty { if (bold) "bold" else "medium" })
    }

    private fun drawText(c: Canvas, s: SideSpec, x: Float, cy: Float, tp: TextPaint, size: Float, color: Int, bold: Boolean, h: Float = 0f, d: Float = 1f) {
        setText(tp, s, size, bold)
        tp.color = color
        val old = tp.textAlign
        tp.textAlign = Paint.Align.LEFT
        val lines = if (s.stack && h > 0f) twoLines(s.text) else null
        if (lines == null) {
            c.drawText(s.text, x, cy - (tp.ascent() + tp.descent()) / 2, tp)
        } else {
            tp.textSize = stackedSize(tp, tp.textSize, h, d)
            val w = maxOf(tp.measureText(lines.first), tp.measureText(lines.second))
            val lh = (tp.descent() - tp.ascent()) * 0.9f
            val mid = -(tp.ascent() + tp.descent()) / 2
            val tx = x + w / 2
            tp.textAlign = Paint.Align.CENTER
            c.drawText(lines.first, tx, cy - lh / 2 + mid, tp)
            c.drawText(lines.second, tx, cy + lh / 2 + mid, tp)
        }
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

    private val src = android.graphics.Rect()
    private val bmpPaintF = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    /**
     * An album cover cut to the side's icon shape, with its effect on top.
     * [angle] spins it (for the record look).
     */
    fun drawCover(c: Canvas, s: SideSpec, bmp: android.graphics.Bitmap, dst: RectF, a: Float, now: Long, d: Float, angle: Float = 0f) {
        box.set(dst)
        Shapes.path(s.shape, box, path)
        if (s.effect == "particles") drawEffect(c, s, s.color, a, now, d)
        c.save()
        c.clipPath(path)
        // Centre-crop to a square so covers never stretch.
        val side = minOf(bmp.width, bmp.height)
        src.set((bmp.width - side) / 2, (bmp.height - side) / 2, (bmp.width + side) / 2, (bmp.height + side) / 2)
        if (angle != 0f) c.rotate(angle, box.centerX(), box.centerY())
        bmpPaintF.alpha = (a.coerceIn(0f, 1f) * 255).toInt()
        c.drawBitmap(bmp, src, box, bmpPaintF)
        if (s.effect == "colorshift") {
            fill.shader = null
            fill.color = withAlpha(shifted(s.color, now), a * 0.28f)
            c.drawRect(box, fill)
        }
        c.restore()
        if (s.effect != "particles") drawEffect(c, s, s.color, a, now, d)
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


/** Entry animations played around the island as something arrives. Shared by the island and the editor preview. */
object EntryArt {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG)
    private var glowBlur = 0f
    private val path = Path()
    private val tmp = RectF()

    private fun withAlpha(c: Int, a: Float) = (c and 0x00FFFFFF) or ((255 * a.coerceIn(0f, 1f)).toInt() shl 24)

    /** Draws [style] at progress [p] (0→1) around [isl] with corner [r]. */
    fun draw(c: Canvas, style: String, isl: RectF, r: Float, color: Int, p: Float, a: Float, d: Float, now: Long) {
        val e = 1f - (1f - p) * (1f - p)
        val fade = (1f - p) * a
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
        }
    }
}
