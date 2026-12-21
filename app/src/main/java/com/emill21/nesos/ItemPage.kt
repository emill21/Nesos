@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
)

package com.emill21.nesos

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/** Swatches offered for an item's colour. */
private val swatches = listOf(
    0xFFFFFFFF, 0xFFFF453A, 0xFFFF9F0A, 0xFFFFD60A, 0xFF34C759, 0xFF5EEAD4, 0xFF30B0C7,
    0xFF64B5FF, 0xFF0A84FF, 0xFF7D7AFF, 0xFFBF5AF2, 0xFFFF7EB6, 0xFFB0B0B8,
).map { it.toInt() }

private val morphs = listOf(null to "Default", "smooth" to "Smooth", "bouncy" to "Bouncy", "jelly" to "Jelly", "snappy" to "Snappy", "gentle" to "Gentle")
private val contents = listOf(null to "Default", "fade" to "Fade", "slide" to "Slide", "pop" to "Pop")
private val times = listOf(null to "Default", "1.5" to "1.5 s", "2.5" to "2.5 s", "4" to "4 s", "6" to "6 s")
private val buzzes = listOf(null to "Default", "true" to "On", "false" to "Off")

/** One item's own settings: colour, icon, animation and (for alerts) words and timing. */
@Composable
fun ItemScreen(key: String, onBack: () -> Unit) {
    val item = Items.byKey(key)
    if (item == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    val style = remember(tick) { ItemStyles.get(ctx, key) }
    val set: (String, String?) -> Unit = { field, value ->
        ItemStyles.set(ctx, key, field, value)
        tick++
    }
    val color = style.color ?: item.color
    val glyph = style.glyph ?: item.glyph
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                title = { Text(item.title, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") }
                },
                scrollBehavior = scroll,
            )
        },
    ) { pad ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(pad)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Hint(item.desc, Modifier.padding(horizontal = 8.dp))
            PillPreview(item, style, color, glyph, tick)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FilledTonalButton(
                    enabled = IslandService.instance != null,
                    onClick = { IslandService.instance?.previewItem(key) },
                    modifier = Modifier.weight(1f),
                ) { Text("Show on island") }
                OutlinedButton(
                    enabled = !style.isDefault,
                    onClick = {
                        ItemStyles.reset(ctx, key)
                        tick++
                    },
                    modifier = Modifier.weight(1f),
                ) { Text("Reset") }
            }

            Section("Color") {
                FlowRow(
                    Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Swatch(Color(item.color), style.color == null, auto = true) { set("color", null) }
                    swatches.forEach { c ->
                        Swatch(Color(c), style.color == c) { set("color", (c.toLong() and 0xFFFFFFFFL).toString()) }
                    }
                }
            }

            Section("Icon") {
                FlowRow(
                    Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    GlyphTile(item.glyph, Color(color), style.glyph == null, label = "Auto") { set("glyph", null) }
                    Glyphs.all.forEach { (name, label) ->
                        GlyphTile(name, Color(color), style.glyph == name, label = label) { set("glyph", name) }
                    }
                }
                if (!item.alert) {
                    Hint(
                        "Pills from other apps show the app's icon unless you pick one here.",
                        Modifier.padding(start = 20.dp, end = 20.dp, bottom = 10.dp),
                    )
                }
            }

            Section("Animation") {
                ChoiceRow("Opening and closing", morphs, style.anim) { set("anim", it) }
                RowDivider()
                ChoiceRow("Content appears", contents, style.content) { set("content", it) }
                Hint(
                    "Default follows Customize → Animations. Tap the preview to see the style.",
                    Modifier.padding(start = 20.dp, end = 20.dp, bottom = 10.dp),
                )
            }

            if (item.alert) {
                Section("Alert") {
                    var label by remember(tick) { mutableStateOf(style.label ?: "") }
                    OutlinedTextField(
                        value = label,
                        onValueChange = {
                            label = it.take(28)
                            ItemStyles.set(ctx, key, "label", label.trim().ifEmpty { null })
                        },
                        label = { Text("Words on the island") },
                        placeholder = { Text(item.label) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                    )
                    RowDivider()
                    ChoiceRow("Stays for", times, style.secs?.let { s -> times.firstOrNull { it.first?.toFloatOrNull() == s }?.first }) { set("secs", it) }
                    RowDivider()
                    ChoiceRow("Vibrate", buzzes, style.haptic?.toString()) { set("haptic", it) }
                }
            }
            Spacer(Modifier.height(28.dp))
        }
    }
}

@Composable
private fun ChoiceRow(title: String, options: List<Pair<String?, String>>, selected: String?, onPick: (String?) -> Unit) {
    Column(Modifier.padding(horizontal = 20.dp, vertical = 10.dp)) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        Spacer(Modifier.height(8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            options.forEach { (v, name) ->
                FilterChip(
                    selected = v == selected,
                    onClick = { onPick(v) },
                    label = { Text(name) },
                    shape = RoundedCornerShape(12.dp),
                )
            }
        }
    }
}

@Composable
private fun Swatch(c: Color, selected: Boolean, auto: Boolean = false, onClick: () -> Unit) {
    val ring = MaterialTheme.colorScheme.primary
    Box(
        Modifier
            .size(44.dp)
            .clip(CircleShape)
            .border(BorderStroke(if (selected) 3.dp else 1.dp, if (selected) ring else MaterialTheme.colorScheme.outlineVariant), CircleShape)
            .clickable(onClick = onClick)
            .padding(5.dp)
            .background(c, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (auto) Text("A", style = MaterialTheme.typography.labelLarge, color = Color(0xFF1C1B22), fontWeight = FontWeight.Bold)
        else if (selected) Icon(Icons.Rounded.Check, contentDescription = "Selected", tint = Color(0xFF1C1B22), modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun GlyphTile(name: String, color: Color, selected: Boolean, label: String, onClick: () -> Unit) {
    Column(
        Modifier
            .width(62.dp)
            .clip(RoundedCornerShape(16.dp))
            .border(
                BorderStroke(if (selected) 2.5.dp else 0.dp, if (selected) MaterialTheme.colorScheme.primary else Color.Transparent),
                RoundedCornerShape(16.dp),
            )
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(44.dp).background(Color.Black, RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.size(22.dp)) {
                drawIntoCanvas { Glyphs.draw(it.nativeCanvas, name, 0f, size.height / 2, size.width, color.toArgb()) }
            }
        }
        Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1, modifier = Modifier.padding(top = 4.dp))
    }
}

/** A black pill on a little wallpaper, drawn with this item's choices. Tap it to replay the animation. */
@Composable
private fun PillPreview(item: IslandItem, style: ItemStyle, color: Int, glyph: String, tick: Int) {
    val ctx = LocalContext.current
    val grow = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    val anim = style.anim ?: Prefs.str(ctx, Prefs.ANIM_STYLE)
    val play: () -> Unit = {
        scope.launch {
            grow.snapTo(0f)
            val (damping, stiffness) = when (anim) {
                "bouncy" -> 0.5f to 320f
                "jelly" -> 0.32f to 240f
                "snappy" -> 1f to 900f
                "gentle" -> 1f to 140f
                else -> 0.85f to 330f
            }
            grow.animateTo(1f, spring(dampingRatio = damping, stiffness = stiffness))
        }
    }
    LaunchedEffect(tick) { play() }
    val label = if (item.alert) (style.label ?: item.label) else item.label
    val scheme = MaterialTheme.colorScheme
    Surface(shape = RoundedCornerShape(28.dp), color = scheme.primaryContainer, modifier = Modifier.fillMaxWidth()) {
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(120.dp)
                .clickable { play() }
        ) {
            drawPill(grow.value, label, item.value, color, glyph, item.off)
        }
    }
}

private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG)

private fun DrawScope.drawPill(g: Float, label: String, value: String, color: Int, glyph: String, off: Boolean) {
    val h = 36.dp.toPx()
    val fullW = minOf(size.width - 32.dp.toPx(), 300.dp.toPx())
    val minW = 96.dp.toPx()
    val w = (minW + (fullW - minW) * g).coerceAtLeast(h)
    val hh = h * (0.85f + 0.15f * g.coerceIn(0f, 1.2f))
    val left = (size.width - w) / 2
    val top = (size.height - hh) / 2
    drawRoundRect(Color.Black, Offset(left, top), Size(w, hh), CornerRadius(hh / 2))
    // The front camera in the middle.
    drawCircle(Color(0xFF1C1C22), 6.dp.toPx(), Offset(size.width / 2, size.height / 2))
    val a = ((g - 0.4f) / 0.6f).coerceIn(0f, 1f)
    if (a <= 0f) return
    val alpha = (a * 255).toInt()
    val icon = 16.dp.toPx()
    val pad = 14.dp.toPx()
    val cy = size.height / 2
    drawIntoCanvas { cv ->
        val nc = cv.nativeCanvas
        val col = (color and 0x00FFFFFF) or (alpha shl 24)
        Glyphs.draw(nc, glyph, left + pad, cy, icon, col)
        if (off) Glyphs.slash(nc, left + pad, cy, icon, col, android.graphics.Color.BLACK)
        textPaint.textSize = 13.dp.toPx()
        textPaint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        textPaint.color = (0xFFFFFF) or (alpha shl 24)
        textPaint.textAlign = Paint.Align.LEFT
        val baseline = cy - (textPaint.ascent() + textPaint.descent()) / 2
        val leftEnd = size.width / 2 - 14.dp.toPx()
        val lx = left + pad + icon + 8.dp.toPx()
        var t = label
        while (t.isNotEmpty() && lx + textPaint.measureText(t) > leftEnd) t = t.dropLast(1)
        if (t.length < label.length && t.isNotEmpty()) t = t.dropLast(1) + "…"
        nc.drawText(t, lx, baseline, textPaint)
        textPaint.typeface = Typeface.DEFAULT_BOLD
        textPaint.color = col
        textPaint.textAlign = Paint.Align.RIGHT
        nc.drawText(value, left + w - pad, baseline, textPaint)
    }
}
