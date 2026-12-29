@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
)

package com.emill21.nesos

import android.text.TextPaint
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.withFrameMillis
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp

/** Swatches for side colors. */
internal val swatches = listOf(
    0xFF86DE8A, 0xFFFFB4A8, 0xFFFFADE4, 0xFF5ED3F3, 0xFFFFB77C, 0xFFB7B4FF, 0xFFFFFFFF, 0xFFFF453A,
    0xFFFF9F0A, 0xFFFFD60A, 0xFF34C759, 0xFF5EEAD4, 0xFF64B5FF, 0xFF0A84FF, 0xFF7D7AFF, 0xFFBF5AF2,
    0xFFFF7EB6, 0xFFE0E0E6, 0xFFB0B0B8, 0xFF6E6E78,
).map { it.toInt() }

internal val speedSteps = listOf(0.25f, 0.4f, 0.5f, 0.6f, 0.75f, 0.85f, 1f, 1.25f, 1.5f, 2f, 3f)

/** Builds what one side shows in the editor preview (mirrors the island's own resolver). */
internal fun previewSpec(item: IslandItem, st: SideStyle, right: Boolean, night: Boolean, variantOverride: String? = null): SideSpec {
    val out = SideSpec()
    val variant = variantOverride ?: st.variant ?: ItemDefaults.variant(item, right)
    val digits = item.value.filter { it.isDigit() }
    val level = digits.take(3).toIntOrNull() ?: -1
    out.glyph = item.glyph
    out.level = level
    when {
        variant == "native" && item.key == Prefs.MEDIA && !right -> {
            out.kind = "disc"
            out.glyph = "music"
        }
        variant == "native" && item.key == Prefs.MEDIA && right -> {
            out.kind = "glyph"
            out.glyph = "equalizer"
        }
        variant == "native" -> out.kind = "glyph"
        variant == "time" -> {
            out.kind = "text"
            out.text = "-" + item.value
        }
        variant.startsWith(PicStore.PREFIX) -> {
            val id = variant.substringAfter(':')
            if (PicStore.exists(id)) {
                out.kind = "image"
                out.glyph = id
            } else out.kind = "glyph"
        }
        variant.startsWith("glyph:") || variant.startsWith("ring:") || variant.startsWith("disc:") -> {
            out.kind = variant.substringBefore(':')
            out.glyph = variant.substringAfter(':')
        }
        variant.startsWith(AnimIcons.PREFIX) -> {
            out.kind = "anim"
            out.glyph = variant.substringAfter(':')
            out.on = !item.off && (!item.alert || AnimIcons.isOn(item.label, item.value))
        }
        variant == "iconlabel" -> {
            out.kind = "iconlabel"
            out.text = item.label
        }
        variant == "label" -> {
            out.kind = "label"
            out.text = item.label
        }
        variant == "value" -> {
            out.kind = if (item.value.isEmpty()) "none" else "text"
            out.text = item.value
        }
        variant == "percent" -> {
            out.kind = "text"
            out.text = if (level >= 0) "$level%" else item.value
        }
        variant == "number" -> {
            out.kind = "text"
            out.text = if (level >= 0) "$level" else item.value
        }
        variant == "timer" -> {
            out.kind = "text"
            out.text = item.value
        }
        else -> out.kind = variant
    }
    out.color = (if (night) st.colorNight else st.colorDay) ?: item.color
    out.iconStyle = st.iconStyle ?: "tonal"
    out.shape = st.shape ?: "squircle"
    out.effect = st.effect ?: "none"
    out.font = st.font ?: "default"
    out.textScale = when (st.textSize) {
        "small" -> 0.86f
        "large" -> 1.16f
        else -> 1f
    }
    out.weight = st.weight ?: ""
    out.stack = st.stack == true
    out.alignEnd = right
    out.textBg = st.iconStyle != "plain"
    out.textBgFilled = st.iconStyle == "filled"
    if (out.kind == "label" || out.kind == "text" || out.kind == "iconlabel") {
        st.text?.let { out.text = it }
        if (st.caps == true) out.text = out.text.uppercase()
    }
    val w = st.words
    if (variantOverride == null && w != null && variant !in ItemDefaults.textVariants && out.kind != "none") {
        val said = st.text ?: previewWords(item, w)
        if (said.isNotBlank()) out.pairWith(if (st.caps == true) said.uppercase() else said, w != "label")
    }
    return out
}

/** What a words choice says in the editor. */
internal fun previewWords(item: IslandItem, words: String) =
    ItemDefaults.words(words, item.label, item.value, if (words == "time") "-" + item.value else item.value)

internal val previewText = TextPaint(android.graphics.Paint.ANTI_ALIAS_FLAG)

/** Draws [spec] centred at ([cx], [cy]) in a bar of height [h]. */
internal fun DrawScope.drawSpec(spec: SideSpec, cx: Float, cy: Float, h: Float, a: Float = 1f) {
    val d = density
    val ts = 13f * d
    val w = SideArt.width(spec, h, d, previewText, ts)
    drawIntoCanvas { SideArt.draw(it.nativeCanvas, spec, cx - w / 2, cy, h, d, previewText, ts, a, System.currentTimeMillis()) }
}

/** The island as it will look, with both sides, opening and playing its entry animation. */
@Composable
internal fun IslandPreview(item: IslandItem, style: ItemStyle, night: Boolean, slideL: Float, slideR: Float, open: Float, entry: Float, frame: Long, zoom: Float = 2.5f, camera: Boolean = false) {
    val l = previewSpec(item, style.left, false, night)
    val r = previewSpec(item, style.right, true, night)
    Canvas(Modifier.fillMaxWidth().height(140.dp)) {
        @Suppress("UNUSED_EXPRESSION") frame // redraw every frame so effects move
        val h = 34.dp.toPx()
        val d = density
        val ts = 13f * d
        val lw = SideArt.width(l, h, d, previewText, ts)
        val rw = SideArt.width(r, h, d, previewText, ts)
        val inset = (h - SideArt.tileSize(h, d)) / 2 + 1f * d
        // Each side is as long as its own content, the same as on the phone.
        val gap = 13.dp.toPx()
        val reachL = if (lw > 0f) gap + inset + lw else 17.dp.toPx()
        val reachR = if (rw > 0f) gap + inset + rw else 17.dp.toPx()
        // Drawn as large as asked, but never so large that long words run off or overlap.
        val z = minOf(zoom, size.width / (reachL + reachR))
        drawContext.canvas.save()
        drawContext.transform.scale(z, z, Offset(size.width / 2, size.height / 2))
        val fullW = reachL + reachR
        val idleW = 80.dp.toPx()
        val w = (idleW + (fullW - idleW) * open).coerceAtLeast(h * 0.8f)
        val hh = h * (0.88f + 0.12f * open.coerceIn(0f, 1.3f))
        val left = (size.width - w) / 2
        val top = (size.height - hh) / 2
        val cy = size.height / 2
        val now = System.currentTimeMillis()
        val entryStyle = style.entry ?: "none"
        if (entryStyle != "none" && entry < 1f) {
            drawIntoCanvas {
                EntryArt.draw(
                    it.nativeCanvas, entryStyle, android.graphics.RectF(left, top, left + w, top + hh), hh / 2,
                    l.color, entry, 1f, d, now,
                )
            }
        }
        drawRoundRect(Color.Black, Offset(left, top), Size(w, hh), CornerRadius(hh / 2))
        // Where the front camera is.
        if (camera) drawCircle(Color(0xFF1D1E25), 5.5.dp.toPx(), Offset(left + w * reachL / fullW, cy))
        val motionL = style.left.motion ?: "motion"
        val motionR = style.right.motion ?: "motion"
        val cam = left + w * reachL / fullW
        fun place(spec: SideSpec, cx: Float, motion: String, onRight: Boolean, sw: Float, slide: Float) {
            drawIntoCanvas { cv ->
                val nc = cv.nativeCanvas
                nc.save()
                // Kept on its own side and inside the pill, so it comes out from behind the camera.
                if (slide < 1f) nc.clipRect(if (onRight) cam else left, top, if (onRight) left + w else cam, top + hh)
                val a = Motions.apply(nc, motion, slide, onRight, cx, cy, sw, h, d)
                SideArt.draw(nc, spec, cx - sw / 2, cy, h, d, previewText, ts, a, now)
                nc.restore()
            }
        }
        // Content shows once the island has mostly opened, like on the phone.
        if (open > 0.55f) {
            place(l, left + inset + lw / 2, motionL, false, lw, slideL)
            place(r, left + w - inset - rw / 2, motionR, true, rw, slideR)
        }
        drawContext.canvas.restore()
    }
}

/** Every way content can come in, each playing on this side's own icon. */
@Composable
internal fun MotionStrip(
    item: IslandItem, side: SideStyle, right: Boolean, night: Boolean, now: String, clock: androidx.compose.runtime.State<Long>, grid: Boolean = false, onPick: (String) -> Unit,
) {
    // One from the animation builder comes first while it's in use.
    val all = if (CustomMotion.isCustom(now)) listOf(now to "Your own") + Motions.all else Motions.all
    ChoiceStrip(grid) {
        all.forEach { (m, name) ->
            RoundChoice(m == now, name, { onPick(m) }) {
                LoopingArt(item, side, right, night, clock) { nc, t, cx, cy, w, h, d ->
                    Motions.apply(nc, m, ((t % 2200L - 150f) / Motions.ms(m)).coerceIn(0f, 1f), right, cx, cy, w, h, d)
                }
            }
        }
    }
}

@Composable
internal fun EffectStrip(
    item: IslandItem, side: SideStyle, right: Boolean, night: Boolean, now: String, clock: androidx.compose.runtime.State<Long>, grid: Boolean = false, onPick: (String) -> Unit,
) {
    ChoiceStrip(grid) {
        IconFx.all.forEach { (fx, name) -> RoundChoice(fx == now, name, { onPick(fx) }) { LoopingArt(item, side, right, night, clock, fx) } }
    }
}

@Composable
internal fun EntryStrip(grid: Boolean, now: String, clock: androidx.compose.runtime.State<Long>, onPick: (String) -> Unit) {
    val tint = MaterialTheme.colorScheme.primary.toArgb()
    ChoiceStrip(grid) {
        EntryArt.all.forEach { (v, name) ->
            RoundChoice(v == now, name, { onPick(v) }) {
                Canvas(Modifier.size(66.dp)) {
                    // A little island playing this animation on a loop.
                    val d = density * 0.62f
                    val t = clock.value
                    val rect = android.graphics.RectF(size.width / 2 - 21f * d, size.height / 2 - 9f * d, size.width / 2 + 21f * d, size.height / 2 + 9f * d)
                    drawIntoCanvas {
                        val q = (t % 1700L) / 1100f
                        if (v != "none" && q < 1f) EntryArt.draw(it.nativeCanvas, v, rect, 9f * d, tint, q, 1f, d, t)
                    }
                    drawRoundRect(Color.Black, Offset(rect.left, rect.top), Size(rect.width(), rect.height()), CornerRadius(9f * d))
                }
            }
        }
    }
}

/** The time, ticking every frame. Read it only while drawing, so just the drawing repeats. */
@Composable
internal fun rememberClock(): androidx.compose.runtime.State<Long> {
    val t = remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) withFrameMillis { t.longValue = System.currentTimeMillis() }
    }
    return t
}

/** This side's own icon or words in a round choice, with an [effect] or a repeating [motion]. */
@Composable
internal fun LoopingArt(
    item: IslandItem, side: SideStyle, right: Boolean, night: Boolean, clock: androidx.compose.runtime.State<Long>, effect: String? = null,
    variant: String? = null,
    motion: ((android.graphics.Canvas, Long, Float, Float, Float, Float, Float) -> Float)? = null,
) {
    val spec = remember(item, side, right, night, effect, variant) {
        previewSpec(item, side, right, night, variant).also {
            if (it.kind == "none") {
                it.kind = "glyph"
                it.glyph = item.glyph
            }
            if (effect != null) it.effect = effect
        }
    }
    Canvas(Modifier.size(62.dp)) {
        val now = clock.value
        val d = density
        val h = 46f * d
        val w = SideArt.width(spec, h, d, previewText, 13f * d)
        val fit = minOf(1f, size.width / w)
        val cx = size.width / 2
        val cy = size.height / 2
        drawIntoCanvas {
            val nc = it.nativeCanvas
            nc.save()
            nc.scale(fit, fit, cx, cy)
            val a = motion?.invoke(nc, now, cx, cy, w, h, d) ?: 1f
            SideArt.draw(nc, spec, cx - w / 2, cy, h, d, previewText, 13f * d, a, now)
            nc.restore()
        }
    }
}

/** A row of round choices that scrolls sideways, or wraps into a grid in list mode. */
@Composable
internal fun ChoiceStrip(grid: Boolean, content: @Composable () -> Unit) {
    if (grid) {
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) { content() }
    } else {
        Row(Modifier.fillMaxWidth().nestedScroll(KeepScroll).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) { content() }
    }
}

@Composable
internal fun RoundChoice(selected: Boolean, label: String?, onClick: () -> Unit, art: @Composable () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(
            onClick = onClick,
            shape = if (selected) RoundedCornerShape(24.dp) else CircleShape,
            color = if (selected) scheme.secondaryContainer else scheme.surfaceContainer,
            contentColor = scheme.onSurface,
            modifier = Modifier.size(70.dp),
        ) { Box(contentAlignment = Alignment.Center) { art() } }
        if (label != null) {
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) scheme.primary else scheme.onSurface,
                maxLines = 1,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
}

/**
 * Rows you can scroll sideways keep the swipe to themselves: reaching the end of a row
 * doesn't move whatever is around it.
 */
private object KeepScroll : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
    override fun onPostScroll(
        consumed: androidx.compose.ui.geometry.Offset,
        available: androidx.compose.ui.geometry.Offset,
        source: androidx.compose.ui.input.nestedscroll.NestedScrollSource,
    ) = androidx.compose.ui.geometry.Offset(available.x, 0f)

    override suspend fun onPostFling(consumed: androidx.compose.ui.unit.Velocity, available: androidx.compose.ui.unit.Velocity) =
        androidx.compose.ui.unit.Velocity(available.x, 0f)
}
