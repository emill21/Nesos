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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.TopAppBar
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/** Swatches offered for colors. */
private val swatches = listOf(
    0xFFFFFFFF, 0xFFFF453A, 0xFFFF6B6B, 0xFFFF9F0A, 0xFFFFC145, 0xFFFFD60A, 0xFF9BE15D, 0xFF34C759,
    0xFF5EEAD4, 0xFF30B0C7, 0xFF64B5FF, 0xFF0A84FF, 0xFF7D7AFF, 0xFFB99CFF, 0xFFBF5AF2, 0xFFFF7EB6,
    0xFFFF8A65, 0xFFE0E0E6, 0xFFB0B0B8, 0xFF6E6E78,
).map { it.toInt() }

private val morphs = listOf(null to "Default", "smooth" to "Smooth", "bouncy" to "Bouncy", "jelly" to "Jelly", "snappy" to "Snappy", "gentle" to "Gentle")
private val contents = listOf(null to "Default", "fade" to "Fade", "slide" to "Slide", "pop" to "Pop")
private val speeds = listOf("0.5" to "0.5×", "0.75" to "0.75×", null to "Normal", "1.5" to "1.5×", "2" to "2×")
private val effects = listOf(null to "None", "wiggle" to "Wiggle", "pulse" to "Pulse", "bounce" to "Bounce", "ripple" to "Ripple")
private val times = listOf(null to "Default", "1.5" to "1.5 s", "2.5" to "2.5 s", "4" to "4 s", "6" to "6 s", "10" to "10 s")
private val buzzes = listOf(null to "Default", "true" to "On", "false" to "Off")
private val sizes = listOf("small" to "Small", null to "Medium", "large" to "Large")
private val iconBgs = listOf(null to "None", "circle" to "Circle", "square" to "Square")
private val sides = listOf(null to "Left", "true" to "Right")
private val weights = listOf("false" to "Regular", null to "Bold")
private val edges = listOf(null to "None", "line" to "Line", "glow" to "Glow")
private val progressStyles = listOf(null to "Ring", "bar" to "Bar", "percent" to "Number")

/** Items whose pill shows progress (so the progress style applies). */
private val progressItems = setOf(Prefs.LIVE_PROGRESS, Prefs.LIVE_VOLUME)

/** One page of an item's settings, swiped through sideways under the preview. */
private class ItemTab(val title: String, val content: @Composable () -> Unit)

/**
 * One item's own settings. The preview stays pinned at the top; the sections sit in tabs
 * you swipe through sideways, and each row of choices scrolls sideways too.
 */
@Composable
fun ItemScreen(key: String, onBack: () -> Unit) {
    val item = Items.byKey(key)
    if (item == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var tick by remember { mutableIntStateOf(0) }
    val style = remember(tick) { ItemStyles.get(ctx, key) }
    val set: (String, String?) -> Unit = { field, value ->
        ItemStyles.set(ctx, key, field, value)
        tick++
    }
    val colorString: (Int) -> String = { c -> (c.toLong() and 0xFFFFFFFFL).toString() }
    val accent = style.color ?: item.color
    val glyph = style.glyph ?: item.glyph
    var copyAsk by remember { mutableStateOf(false) }
    val siblings = (if (item.alert) Items.events else Items.live).flatMap { it.items }.map { it.key }

    val tabs = ArrayList<ItemTab>()
    tabs.add(ItemTab("Colors") {
            SwatchRow("Accent", "The value, timer, progress and edge", item.color, style.color) {
                set("color", it?.let(colorString))
            }
            RowDivider()
            SwatchRow("Icon", "Defaults to the accent", accent, style.iconColor) {
                set("iconColor", it?.let(colorString))
            }
            if (item.alert) {
                RowDivider()
                SwatchRow("Words", "Defaults to white", 0xFFFFFFFF.toInt(), style.textColor) {
                    set("textColor", it?.let(colorString))
                }
            }
        })
    tabs.add(ItemTab("Icon") {
            ToggleRow("Show icon", style.showIcon != false) { set("showIcon", if (it) null else "false") }
            RowDivider()
            Text("Icon", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 20.dp, top = 10.dp))
            val iconCol = Color(style.iconColor ?: accent)
            Row(
                Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                GlyphTile(item.glyph, iconCol, style.glyph == null, label = "Auto") { set("glyph", null) }
                Glyphs.all.forEach { (name, label) ->
                    GlyphTile(name, iconCol, style.glyph == name, label = label) { set("glyph", name) }
                }
            }
            if (!item.alert) {
                Hint(
                    "Pills from other apps show the app's own icon unless you pick one here.",
                    Modifier.padding(start = 20.dp, end = 20.dp, bottom = 6.dp),
                )
            }
            RowDivider()
            ChoiceRow("Size", sizes, style.iconSize) { set("iconSize", it) }
            RowDivider()
            ChoiceRow("Background", iconBgs, style.iconBg) { set("iconBg", it) }
        })
    tabs.add(ItemTab("Layout") {
            ChoiceRow("Icon side", sides, if (style.swap == true) "true" else null) { set("swap", it) }
            RowDivider()
            if (item.alert) {
                ToggleRow("Show words", style.showLabel != false) { set("showLabel", if (it) null else "false") }
                RowDivider()
            }
            ToggleRow(if (item.alert) "Show value" else "Show time or progress", style.showValue != false) {
                set("showValue", if (it) null else "false")
            }
            RowDivider()
            ChoiceRow("Text size", sizes, style.textSize) { set("textSize", it) }
            RowDivider()
            ChoiceRow("Text weight", weights, if (style.bold == false) "false" else null) { set("bold", it) }
            if (key in progressItems) {
                RowDivider()
                ChoiceRow("Progress", progressStyles, style.progress) { set("progress", it) }
            }
        })
    if (item.alert) tabs.add(ItemTab("Words") {
            var label by remember(tick) { mutableStateOf(style.label ?: "") }
            var value by remember(tick) { mutableStateOf(style.value ?: "") }
            OutlinedTextField(
                value = label,
                onValueChange = {
                    label = it.take(28)
                    ItemStyles.set(ctx, key, "label", label.trim().ifEmpty { null })
                },
                label = { Text("Words beside the icon") },
                placeholder = { Text(item.label) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp),
            )
            OutlinedTextField(
                value = value,
                onValueChange = {
                    value = it.take(16)
                    ItemStyles.set(ctx, key, "value", value.trim().ifEmpty { null })
                },
                label = { Text("Value on the other side") },
                placeholder = { Text(item.value.ifEmpty { "Nothing" }) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            )
            Hint(
                "Leave a box empty to keep what Nesos would normally show (like the battery %).",
                Modifier.padding(start = 20.dp, end = 20.dp, bottom = 12.dp),
            )
        })
    tabs.add(ItemTab("Island") {
            ChoiceRow("Edge", edges, style.edge) { set("edge", it) }
            RowDivider()
            ToggleRow("Tint the island", style.tint == true, "A soft wash of the accent color") {
                set("tint", if (it) "true" else null)
            }
        })
    tabs.add(ItemTab("Animation") {
            ChoiceRow("Opening and closing", morphs, style.anim) { set("anim", it) }
            RowDivider()
            ChoiceRow("Content appears", contents, style.content) { set("content", it) }
            RowDivider()
            ChoiceRow("Speed", speeds, style.speed?.let { s -> speeds.firstOrNull { it.first?.toFloatOrNull() == s }?.first }) { set("speed", it) }
            RowDivider()
            ChoiceRow("When it arrives", effects, style.effect) { set("effect", it) }
            Hint(
                "Default follows Customize → Animations. Tap the preview to replay.",
                Modifier.padding(start = 20.dp, end = 20.dp, bottom = 12.dp),
            )
        })
    if (item.alert) tabs.add(ItemTab("Timing") {
            ChoiceRow("Stays for", times, style.secs?.let { s -> times.firstOrNull { it.first?.toFloatOrNull() == s }?.first }) { set("secs", it) }
            RowDivider()
            ChoiceRow("Vibrate", buzzes, style.haptic?.toString()) { set("haptic", it) }
        })
    val pager = rememberPagerState(pageCount = { tabs.size })

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(item.title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") }
                },
            )
        },
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
            // Pinned: always in view while you change things below.
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                PillPreview(item, style, accent, glyph, tick)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(
                        enabled = IslandService.instance != null,
                        onClick = { IslandService.instance?.previewItem(key) },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 8.dp),
                    ) { Text("Try it", maxLines = 1) }
                    OutlinedButton(
                        enabled = !style.isDefault,
                        onClick = {
                            ItemStyles.reset(ctx, key)
                            tick++
                        },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 8.dp),
                    ) { Text("Reset", maxLines = 1) }
                    OutlinedButton(
                        enabled = !style.isDefault,
                        onClick = { copyAsk = true },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 8.dp),
                    ) { Text("Copy to all", maxLines = 1) }
                }
            }
            Spacer(Modifier.height(6.dp))
            @Suppress("DEPRECATION")
            ScrollableTabRow(
                selectedTabIndex = pager.currentPage,
                edgePadding = 12.dp,
                containerColor = MaterialTheme.colorScheme.surface,
                divider = {},
            ) {
                tabs.forEachIndexed { i, t ->
                    Tab(
                        selected = pager.currentPage == i,
                        onClick = { scope.launch { pager.animateScrollToPage(i) } },
                        text = { Text(t.title) },
                    )
                }
            }
            HorizontalPager(
                state = pager,
                modifier = Modifier.fillMaxWidth().weight(1f),
                verticalAlignment = Alignment.Top,
                beyondViewportPageCount = 1,
            ) { page ->
                Column(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
                ) {
                    Section { tabs[page].content() }
                    if (page == 0) {
                        Hint(item.desc, Modifier.padding(start = 8.dp, end = 8.dp, top = 12.dp))
                    }
                }
            }
        }
    }

    if (copyAsk) {
        AlertDialog(
            onDismissRequest = { copyAsk = false },
            title = { Text("Copy this look?") },
            text = {
                Text(
                    "Every other ${if (item.alert) "event" else "live activity"} gets these colors, icon settings, layout, words and " +
                        "animations, replacing their own. You can reset any of them afterwards.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    ItemStyles.copy(ctx, key, siblings)
                    copyAsk = false
                }) { Text("Copy") }
            },
            dismissButton = { TextButton(onClick = { copyAsk = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun ToggleRow(title: String, on: Boolean, desc: String? = null, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onChange(!on) }
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (desc != null) Hint(desc, Modifier.padding(top = 2.dp))
        }
        Spacer(Modifier.width(14.dp))
        CheckSwitch(checked = on, onCheckedChange = onChange)
    }
}

/** A titled row of choices that scrolls sideways. */
@Composable
private fun ChoiceRow(title: String, options: List<Pair<String?, String>>, selected: String?, onPick: (String?) -> Unit) {
    Column(Modifier.padding(vertical = 10.dp)) {
        Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 20.dp))
        Spacer(Modifier.height(8.dp))
        Row(
            Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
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

/** A titled row of colour swatches that scrolls sideways. */
@Composable
private fun SwatchRow(title: String, desc: String, auto: Int, chosen: Int?, onPick: (Int?) -> Unit) {
    Column(Modifier.padding(vertical = 10.dp)) {
        Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 20.dp))
        Hint(desc, Modifier.padding(start = 20.dp, end = 20.dp, top = 2.dp))
        Spacer(Modifier.height(10.dp))
        Row(
            Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Swatch(Color(auto), chosen == null, auto = true) { onPick(null) }
            swatches.forEach { c -> Swatch(Color(c), chosen == c) { onPick(c) } }
        }
    }
}

@Composable
private fun Swatch(c: Color, selected: Boolean, auto: Boolean = false, onClick: () -> Unit) {
    val ring = MaterialTheme.colorScheme.primary
    Box(
        Modifier
            .size(40.dp)
            .clip(CircleShape)
            .border(BorderStroke(if (selected) 3.dp else 1.dp, if (selected) ring else MaterialTheme.colorScheme.outlineVariant), CircleShape)
            .clickable(onClick = onClick)
            .padding(5.dp)
            .background(c, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (auto) Text("A", style = MaterialTheme.typography.labelLarge, color = Color(0xFF1C1B22), fontWeight = FontWeight.Bold)
        else if (selected) Icon(Icons.Rounded.Check, contentDescription = "Selected", tint = Color(0xFF1C1B22), modifier = Modifier.size(16.dp))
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
private fun PillPreview(item: IslandItem, style: ItemStyle, accent: Int, glyph: String, tick: Int) {
    val ctx = LocalContext.current
    val grow = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    val anim = style.anim ?: Prefs.str(ctx, Prefs.ANIM_STYLE)
    val speed = style.speed ?: 1f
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
            grow.animateTo(1f, spring(dampingRatio = damping, stiffness = stiffness * speed * speed))
        }
        Unit
    }
    LaunchedEffect(tick) { play() }
    val label = if (item.alert) (style.label ?: item.label) else item.label
    val value = if (item.alert) (style.value ?: item.value) else item.value
    Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.fillMaxWidth()) {
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(120.dp)
                .clickable { play() }
        ) {
            drawPill(grow.value, label, value, accent, glyph, item.off, style)
        }
    }
}

private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG)

private fun DrawScope.drawPill(g: Float, label: String, value: String, accent: Int, glyph: String, off: Boolean, st: ItemStyle) {
    val h = 36.dp.toPx()
    val fullW = minOf(size.width - 32.dp.toPx(), 300.dp.toPx())
    val minW = 96.dp.toPx()
    val w = (minW + (fullW - minW) * g).coerceAtLeast(h)
    val hh = h * (0.85f + 0.15f * g.coerceIn(0f, 1.2f))
    val left = (size.width - w) / 2
    val top = (size.height - hh) / 2
    val acc = Color(accent)
    if (st.edge == "glow") {
        drawRoundRect(
            acc.copy(alpha = 0.35f), Offset(left - 4.dp.toPx(), top - 4.dp.toPx()),
            Size(w + 8.dp.toPx(), hh + 8.dp.toPx()), CornerRadius(hh / 2 + 4.dp.toPx()),
        )
    }
    drawRoundRect(Color.Black, Offset(left, top), Size(w, hh), CornerRadius(hh / 2))
    if (st.tint == true) drawRoundRect(acc.copy(alpha = 0.18f), Offset(left, top), Size(w, hh), CornerRadius(hh / 2))
    if (st.edge == "line" || st.edge == "glow") {
        drawRoundRect(acc.copy(alpha = 0.85f), Offset(left, top), Size(w, hh), CornerRadius(hh / 2), style = Stroke(1.4.dp.toPx()))
    }
    // The front camera in the middle.
    drawCircle(Color(0xFF1C1C22), 6.dp.toPx(), Offset(size.width / 2, size.height / 2))
    val a = ((g - 0.4f) / 0.6f).coerceIn(0f, 1f)
    if (a <= 0f) return
    val alpha = (a * 255).toInt()
    val withA: (Int) -> Int = { c -> (c and 0x00FFFFFF) or (alpha shl 24) }
    val icon = 16.dp.toPx() * st.iconScale()
    val pad = 14.dp.toPx()
    val cy = size.height / 2
    val gap = 14.dp.toPx()
    val swap = st.swap == true
    val gStart = if (swap) size.width / 2 + gap else left + pad
    val gEnd = if (swap) left + w - pad else size.width / 2 - gap
    val vStart = if (swap) left + pad else size.width / 2 + gap
    val vEnd = if (swap) size.width / 2 - gap else left + w - pad
    val iconCol = withA(st.iconColor ?: accent)
    val showIcon = st.showIcon != false
    drawIntoCanvas { cv ->
        val nc = cv.nativeCanvas
        var iconRoom = 0f
        if (showIcon) {
            val ix = if (swap) gEnd - icon else gStart
            if (st.iconBg == "circle" || st.iconBg == "square") {
                val bs = minOf(hh - 6.dp.toPx(), icon + 9.dp.toPx())
                textPaint.color = (iconCol and 0x00FFFFFF) or ((alpha * 0.24f).toInt() shl 24)
                val bl = ix + icon / 2 - bs / 2
                if (st.iconBg == "circle") nc.drawOval(bl, cy - bs / 2, bl + bs, cy + bs / 2, textPaint)
                else nc.drawRoundRect(bl, cy - bs / 2, bl + bs, cy + bs / 2, bs * 0.3f, bs * 0.3f, textPaint)
            }
            Glyphs.draw(nc, glyph, ix, cy, icon, iconCol)
            if (off) Glyphs.slash(nc, ix, cy, icon, iconCol, android.graphics.Color.BLACK)
            iconRoom = icon + 8.dp.toPx()
        }
        textPaint.textSize = 13.dp.toPx() * st.textScale()
        val baseline = cy - (textPaint.ascent() + textPaint.descent()) / 2
        if (st.showLabel != false && label.isNotEmpty()) {
            textPaint.typeface = if (st.bold == true) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            textPaint.color = withA(st.textColor ?: 0xFFFFFFFF.toInt())
            val room = gEnd - gStart - iconRoom
            var t = label
            while (t.isNotEmpty() && textPaint.measureText(t) > room) t = t.dropLast(1)
            if (t.length < label.length && t.isNotEmpty()) t = t.dropLast(1) + "…"
            if (swap) {
                textPaint.textAlign = Paint.Align.RIGHT
                nc.drawText(t, gEnd - iconRoom, baseline, textPaint)
            } else {
                textPaint.textAlign = Paint.Align.LEFT
                nc.drawText(t, gStart + iconRoom, baseline, textPaint)
            }
        }
        if (st.showValue != false && value.isNotEmpty()) {
            textPaint.typeface = if (st.bold == false) Typeface.DEFAULT else Typeface.DEFAULT_BOLD
            textPaint.color = withA(accent)
            textPaint.textAlign = if (swap) Paint.Align.LEFT else Paint.Align.RIGHT
            nc.drawText(value, if (swap) vStart else vEnd, baseline, textPaint)
        }
        textPaint.textAlign = Paint.Align.LEFT
    }
}
