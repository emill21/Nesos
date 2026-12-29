package com.emill21.nesos

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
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
 * battery_v, battery_vo, dot, image, anim, pair (an icon and words), none.
 */
class SideSpec {
    var kind = "none"
    var glyph = ""
    var text = ""
    var level = -1
    var app: Bitmap? = null
    /** A flat version of [app] that takes the side's color whenever it has a tile. */
    var mono: Bitmap? = null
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
    /** For moving icons: ms since it appeared (see [AnimIcons.draw]); -1 plays it on a loop. */
    var age = -1L
    var speed = 1f
    /** For moving icons: false if the thing turned off. */
    var on = true
    /** For moving icons: may move again after arriving. */
    var repeats = true
    /** For "pair": the icon that sits with the words, on the outer end. */
    var icon: SideSpec? = null
    /** For "pair": the words are a value (bold, in the side's color) and not a name. */
    var wordsStrong = false
    /** For words that tick: the widest they get, so the pill doesn't twitch. */
    var widest: String? = null

    /** Puts [words] next to the icon this side already shows. */
    fun pairWith(words: String, strong: Boolean) {
        val i = icon ?: SideSpec().also { icon = it }
        i.kind = kind
        i.glyph = glyph
        i.level = level
        i.app = app
        i.mono = mono
        i.color = color
        i.shape = shape
        i.age = age
        i.speed = speed
        i.on = on
        i.repeats = repeats
        // The words' block sits behind the icon too, so the icon needs no tile of its own.
        i.iconStyle = "plain"
        kind = "pair"
        text = words
        wordsStrong = strong
    }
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
    private val monoPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private var monoTint = 0
    private val path = Path()
    private val box = RectF()
    private val box2 = RectF()

    private const val DARK = 0xFF101014.toInt()

    fun tileSize(h: Float, d: Float) = h - 8f * d

    private fun hasTile(kind: String) = kind == "native" || kind == "glyph" || kind == "app" || kind == "iconlabel" || kind == "battery" || kind == "image" || kind == "anim"

    fun width(s: SideSpec, h: Float, d: Float, tp: TextPaint, textSize: Float): Float {
        val ts = tileSize(h, d)
        return when (s.kind) {
            "none" -> 0f
            "dot" -> 8f * d
            "native", "glyph", "ring", "disc", "app", "battery", "image", "anim" -> ts
            "battery_o" -> ts * 1.05f
            "battery_v", "battery_vo" -> ts * 0.62f
            "label", "text" -> textWidth(tp, s, s.widest ?: s.text, textSize, h, d, s.kind == "text") + if (hasTextBg(s)) 2 * bgPad(d) else 0f
            "pair" -> {
                val i = s.icon ?: return 0f
                val words = textWidth(tp, s, s.widest ?: s.text, textSize, h, d, s.wordsStrong)
                width(i, pairH(s, h, d), d, tp, textSize) + 5f * d + words + if (hasTextBg(s)) 12f * d else 0f
            }
            "iconlabel" -> ts + 6f * d + textWidth(tp, s, s.text, textSize, h, d, false) + if (hasTextBg(s)) bgPad(d) + 3f * d else 0f
            else -> 0f
        }
    }

    /** Shortens [s]'s words with "…" until the whole side is at most [most] wide. */
    fun shorten(s: SideSpec, most: Float, h: Float, d: Float, tp: TextPaint, textSize: Float) {
        if (s.widest != null || s.kind != "label" && s.kind != "text" && s.kind != "iconlabel" && s.kind != "pair") return
        val full = s.text
        if (width(s, h, d, tp, textSize) <= most) return
        var lo = 1
        var hi = full.length - 1
        while (lo < hi) {
            val mid = (lo + hi + 1) / 2
            s.text = full.take(mid).trimEnd() + "…"
            if (width(s, h, d, tp, textSize) <= most) lo = mid else hi = mid - 1
        }
        s.text = full.take(lo).trimEnd() + "…"
    }

    private fun bgPad(d: Float) = 7f * d

    /** The bar height that makes a pair's icon the right size: a bit smaller when it sits on a block. */
    private fun pairH(s: SideSpec, h: Float, d: Float) = tileSize(h, d) * (if (hasTextBg(s)) 0.8f else 0.92f) + 8f * d

    /** Black text on light colors, white on dark ones. */
    fun onColor(c: Int): Int {
        val l = 0.2126f * Color.red(c) + 0.7152f * Color.green(c) + 0.0722f * Color.blue(c)
        return if (l < 110f) Color.WHITE else DARK
    }
    private fun hasTextBg(s: SideSpec) = s.textBg && s.text.isNotBlank() && (s.kind == "label" || s.kind == "text" || s.kind == "iconlabel" || s.kind == "pair")

    /** True if this side keeps moving (effects that animate), so the caller keeps drawing frames. */
    fun animates(s: SideSpec): Boolean = IconFx.animates(s.effect) || (s.kind == "image" && PicStore.moving(s.glyph)) ||
        (s.kind == "pair" && s.icon?.let { it.kind == "image" && PicStore.moving(it.glyph) } == true)

    /** The side's color right now (Color shift keeps changing it). */
    fun tint(s: SideSpec, now: Long) = if (s.effect == "colorshift") IconFx.shifted(s.color, now) else s.color

    /** The color for words or an icon sitting on this side's block or tile. */
    fun inkOn(s: SideSpec, color: Int, filled: Boolean) = when {
        filled -> onColor(color)
        IconFx.recolors(s.effect) -> Color.WHITE
        else -> color
    }

    private val around = RectF()

    /**
     * For the parts the island draws itself (waves, timers, progress): puts the side's effect on
     * whatever [art] draws inside [l], [t], [r], [b].
     */
    fun decorate(c: Canvas, s: SideSpec, l: Float, t: Float, r: Float, b: Float, onArt: Boolean, a: Float, now: Long, d: Float, art: (Float) -> Unit) {
        around.set(l, t, r, b)
        IconFx.wrap(c, s.effect, tint(s, now), around, onArt, a, now, d, s.kind == "image", art)
    }

    /** The flat color block behind words or a timer, with the side's effect on it. */
    fun block(c: Canvas, s: SideSpec, l: Float, t: Float, r: Float, b: Float, radius: Float, a: Float, now: Long, d: Float) {
        val col = tint(s, now)
        path.reset()
        path.addRoundRect(l, t, r, b, radius, radius, Path.Direction.CW)
        fill.shader = null
        fill.color = withAlpha(col, a * if (s.textBgFilled) 1f else 0.26f)
        c.drawPath(path, fill)
        IconFx.paint(c, s.effect, col, path, a, now, d)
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
        val ts = tileSize(h, d)
        val w = width(s, h, d, tp, textSize)
        val solid = hasTextBg(s) || s.kind == "app" || s.kind == "ring" || s.kind == "disc" ||
            (hasTile(s.kind) && s.iconStyle != "plain")
        // Solid shapes paint their own effect; bare icons, batteries, dots and words get it on their pixels.
        decorate(c, s, x, cy - ts / 2, x + w, cy + ts / 2, !solid, a, now, d) { va ->
            drawPlain(c, s, x, cy, h, d, tp, textSize, va, now, native)
        }
    }

    private fun drawPlain(
        c: Canvas, s: SideSpec, x: Float, cy: Float, h: Float, d: Float, tp: TextPaint, textSize: Float,
        a: Float, now: Long, native: ((Canvas, Float, Float, Float, Int) -> Unit)?,
    ) {
        val color = tint(s, now)
        val fx = s.effect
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
            block(c, s, x, cy - bh / 2, x + w, cy + bh / 2, minOf(bh, ts) / 2, a, now, d)
        }
        // Words on a solid block: black, or white if the color itself is dark.
        val onBlock = if (textBg && (s.textBgFilled || IconFx.recolors(fx))) withAlpha(inkOn(s, color, s.textBgFilled), a) else 0
        val plainWords = if (fx == "colorshift") color else Color.WHITE

        // The tile behind the icon.
        if (styled) {
            Shapes.path(s.shape, box, path)
            fill.shader = null
            fill.color = withAlpha(color, a * if (s.iconStyle == "filled") 1f else 0.26f)
            c.drawPath(path, fill)
            if (s.kind != "image" && (s.kind != "app" || s.mono != null)) IconFx.paint(c, fx, color, path, a, now, d)
        }

        val iconCol = withAlpha(if (styled) inkOn(s, color, s.iconStyle == "filled") else color, a)
        val iconSize = if (styled) ts * 0.6f else ts * 0.8f
        val ix = x + ts / 2 - iconSize / 2

        when (s.kind) {
            "native" -> if (native != null) native(c, ix, cy, iconSize, iconCol) else Glyphs.draw(c, s.glyph, ix, cy, iconSize, iconCol)
            "glyph" -> Glyphs.draw(c, s.glyph, ix, cy, iconSize, iconCol)
            "anim" -> {
                // Switches are wide and low, so they can be bigger.
                val k = if (s.glyph.startsWith("switch")) 1.22f else 1f
                AnimIcons.draw(c, s.glyph, x + ts / 2 - iconSize * k / 2, cy, iconSize * k, iconCol, s.age, now, s.on, s.repeats)
            }
            "pair" -> s.icon?.let { i ->
                val ih = pairH(s, h, d)
                val iw = width(i, ih, d, tp, textSize)
                val w = width(s, h, d, tp, textSize)
                val outer = if (textBg) 4f * d else 0f
                val inner = if (textBg) 8f * d else 0f
                i.color = if (onBlock != 0) onBlock or 0xFF000000.toInt() else color
                val icon = if (s.alignEnd) x + w - outer - iw else x + outer
                drawPlain(c, i, icon, cy, ih, d, tp, textSize, a, now, native)
                // drawPlain reuses the scratch boxes, so the words are drawn last.
                drawText(
                    c, s, if (s.alignEnd) x + inner else x + outer + iw + 5f * d, cy, tp, textSize,
                    if (onBlock != 0) onBlock else withAlpha(if (s.wordsStrong) color else plainWords, a), s.wordsStrong, h, d,
                )
            }
            "iconlabel" -> if (textBg) {
                val g = ts * 0.6f
                Glyphs.draw(c, s.glyph, x + bgPad(d) * 0.6f + (ts - g) / 2, cy, g, if (onBlock != 0) onBlock else withAlpha(color, a))
                drawText(c, s, x + ts + 6f * d + bgPad(d) * 0.6f, cy, tp, textSize, if (onBlock != 0) onBlock else withAlpha(plainWords, a), false, h, d)
            } else {
                Glyphs.draw(c, s.glyph, ix, cy, iconSize, iconCol)
                drawText(c, s, x + ts + 6f * d, cy, tp, textSize, withAlpha(plainWords, a), false, h, d)
            }
            "app" -> {
                val bmp = s.app
                val mono = s.mono
                if (mono != null && styled) {
                    // The app's flat icon, tinted, so it matches every other tonal or filled icon.
                    val m = ts * 0.68f
                    box2.set(box.centerX() - m / 2, cy - m / 2, box.centerX() + m / 2, cy + m / 2)
                    if (monoTint != iconCol) {
                        monoTint = iconCol
                        monoPaint.colorFilter = android.graphics.PorterDuffColorFilter(iconCol or 0xFF000000.toInt(), android.graphics.PorterDuff.Mode.SRC_IN)
                    }
                    monoPaint.alpha = Color.alpha(iconCol)
                    c.drawBitmap(mono, null, box2, monoPaint)
                } else if (bmp != null) {
                    val pad = if (styled) ts * 0.14f else 0f
                    box2.set(box.left + pad, box.top + pad, box.right - pad, box.bottom - pad)
                    Shapes.path(s.shape, box2, path)
                    c.save()
                    c.clipPath(path)
                    bmpPaint.alpha = (a * 255).toInt()
                    c.drawBitmap(bmp, null, box2, bmpPaint)
                    if (fx == "colorshift") {
                        fill.shader = null
                        fill.color = withAlpha(color, a * 0.35f)
                        c.drawRect(box2, fill)
                    }
                    c.restore()
                    Shapes.path(s.shape, if (styled) box else box2, path)
                    IconFx.paint(c, fx, color, path, a, now, d)
                } else {
                    fill.color = iconCol
                    c.drawCircle(box.centerX(), cy, iconSize / 2, fill)
                }
            }
            "image" -> PicStore.frame(s.glyph, now)?.let { pic ->
                bmpPaint.alpha = (a.coerceIn(0f, 1f) * 255).toInt()
                if (styled) {
                    // Cut to the side's shape, with the tile showing through any clear parts.
                    c.save()
                    c.clipPath(path)
                    c.drawBitmap(pic, null, box, bmpPaint)
                    if (fx == "colorshift") {
                        fill.shader = null
                        fill.color = withAlpha(color, a * 0.35f)
                        c.drawRect(box, fill)
                    }
                    c.restore()
                    IconFx.paint(c, fx, color, path, a, now, d)
                } else c.drawBitmap(pic, null, box, bmpPaint)
            }
            "ring" -> {
                stroke.color = withAlpha(color, a)
                stroke.strokeWidth = ts * 0.08f
                path.reset()
                path.addCircle(x + ts / 2, cy, ts * 0.44f, Path.Direction.CW)
                IconFx.paint(c, fx, color, path, a, now, d)
                c.drawPath(path, stroke)
                val g = ts * 0.5f
                Glyphs.draw(c, s.glyph, x + ts / 2 - g / 2, cy, g, withAlpha(inkOn(s, color, false), a))
            }
            "disc" -> {
                fill.color = withAlpha(color, a)
                path.reset()
                path.addCircle(x + ts / 2, cy, ts * 0.48f, Path.Direction.CW)
                c.drawPath(path, fill)
                IconFx.paint(c, fx, color, path, a, now, d)
                val g = ts * 0.52f
                Glyphs.draw(c, s.glyph, x + ts / 2 - g / 2, cy, g, withAlpha(onColor(color), a))
            }
            "battery" -> drawBattery(c, x + ts / 2, cy, ts * 0.66f, ts * 0.36f, s.level, iconCol, a, outline = false, d = d)
            "battery_o" -> drawBattery(c, x + ts * 0.5f, cy, ts * 0.9f, ts * 0.46f, s.level, withAlpha(color, a), a, outline = true, d = d)
            "battery_v" -> drawBatteryV(c, x + ts * 0.31f, cy, ts * 0.5f, ts * 0.86f, s.level, withAlpha(color, a), outline = false, d = d)
            "battery_vo" -> drawBatteryV(c, x + ts * 0.31f, cy, ts * 0.5f, ts * 0.86f, s.level, withAlpha(color, a), outline = true, d = d)
            "label", "text" -> drawText(
                c, s, x + if (textBg) bgPad(d) else 0f, cy, tp, textSize,
                if (onBlock != 0) onBlock else withAlpha(if (s.kind == "label") plainWords else color, a), s.kind == "text", h, d,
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
        if (lines == null) return tp.measureText(t).also { tp.fontFeatureSettings = null }
        tp.textSize = stackedSize(tp, tp.textSize, h, d)
        return maxOf(tp.measureText(lines.first), tp.measureText(lines.second))
    }

    private fun setText(tp: TextPaint, s: SideSpec, size: Float, bold: Boolean) {
        tp.textSize = size * s.textScale
        tp.isFakeBoldText = false
        // Digits all the same width, so a running time doesn't wobble.
        tp.fontFeatureSettings = if (s.widest != null) "tnum" else null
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
        tp.fontFeatureSettings = null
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
        val color = tint(s, now)
        decorate(c, s, dst.left, dst.top, dst.right, dst.bottom, false, a, now, d) { va ->
            box.set(dst)
            Shapes.path(s.shape, box, path)
            c.save()
            c.clipPath(path)
            // Centre-crop to a square so covers never stretch.
            val side = minOf(bmp.width, bmp.height)
            src.set((bmp.width - side) / 2, (bmp.height - side) / 2, (bmp.width + side) / 2, (bmp.height + side) / 2)
            if (angle != 0f) c.rotate(angle, box.centerX(), box.centerY())
            bmpPaintF.alpha = (va.coerceIn(0f, 1f) * 255).toInt()
            c.drawBitmap(bmp, src, box, bmpPaintF)
            if (s.effect == "colorshift") {
                fill.shader = null
                fill.color = withAlpha(color, va * 0.28f)
                c.drawRect(box, fill)
            }
            c.restore()
            IconFx.paint(c, s.effect, color, path, va, now, d)
        }
    }
}
