@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
)

package com.emill21.nesos

import android.text.TextPaint
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.withFrameMillis
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CropSquare
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.FormatBold
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.ViewColumn
import androidx.compose.material.icons.rounded.ViewDay
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlinx.coroutines.launch

/** Swatches for side colors. */
private val swatches = listOf(
    0xFF86DE8A, 0xFFFFB4A8, 0xFFFFADE4, 0xFF5ED3F3, 0xFFFFB77C, 0xFFB7B4FF, 0xFFFFFFFF, 0xFFFF453A,
    0xFFFF9F0A, 0xFFFFD60A, 0xFF34C759, 0xFF5EEAD4, 0xFF64B5FF, 0xFF0A84FF, 0xFF7D7AFF, 0xFFBF5AF2,
    0xFFFF7EB6, 0xFFE0E0E6, 0xFFB0B0B8, 0xFF6E6E78,
).map { it.toInt() }

private val speedSteps = listOf(0.25f, 0.4f, 0.5f, 0.6f, 0.75f, 0.85f, 1f, 1.25f, 1.5f, 2f, 3f)

/** Builds what one side shows in the editor preview (mirrors the island's own resolver). */
private fun previewSpec(item: IslandItem, st: SideStyle, right: Boolean, night: Boolean, variantOverride: String? = null): SideSpec {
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
    return out
}

private val previewText = TextPaint(android.graphics.Paint.ANTI_ALIAS_FLAG)

/** Draws [spec] centred at ([cx], [cy]) in a bar of height [h]. */
private fun DrawScope.drawSpec(spec: SideSpec, cx: Float, cy: Float, h: Float, a: Float = 1f) {
    val d = density
    val ts = 13f * d
    val w = SideArt.width(spec, h, d, previewText, ts)
    drawIntoCanvas { SideArt.draw(it.nativeCanvas, spec, cx - w / 2, cy, h, d, previewText, ts, a, System.currentTimeMillis()) }
}

/**
 * One item's editor: a live preview with Left/Right sides at the top, four tabs (content,
 * icon style, colors, entry animation) you swipe between, and a floating action bar.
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
    val scheme = MaterialTheme.colorScheme
    var tick by remember { mutableIntStateOf(0) }
    val style = remember(tick) { ItemStyles.get(ctx, key) }
    val set: (String, String?) -> Unit = { field, value ->
        ItemStyles.set(ctx, key, field, value)
        tick++
    }
    val systemNight = remember {
        (ctx.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES
    }
    var night by remember { mutableStateOf(systemNight) }
    var right by remember { mutableStateOf(false) }
    var enabled by remember { mutableStateOf(Prefs.bool(ctx, key)) }
    // Two ways to lay the editor out: one side at a time with tabs, or both sides next to each other.
    var both by remember { mutableStateOf(Prefs.str(ctx, Prefs.EDITOR_LAYOUT) == "both") }
    // In the side by side layout: which setting is open in the sheet, and for which side.
    var sheet by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    val ownPill = false
    val pager = rememberPagerState(pageCount = { 4 })
    val onEntry = pager.currentPage == 3
    val p = if (right) "R" else "L"
    val side = style.side(right)

    // The preview plays the whole thing on a loop: the island opens with its entry animation,
    // each side slides in at its own speed, it holds so effects can be seen, then closes.
    // Any change starts the loop over.
    val slideL = remember { Animatable(1f) }
    val slideR = remember { Animatable(1f) }
    val open = remember { Animatable(1f) }
    val entry = remember { Animatable(1f) }
    var frame by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        while (true) withFrameMillis { frame = it }
    }
    LaunchedEffect(tick) {
        // Opens with the same feel as the island's own animation style.
        val (damping, stiffness) = when (Prefs.str(ctx, Prefs.ANIM_STYLE)) {
            "bouncy" -> 0.5f to 260f
            "jelly" -> 0.34f to 200f
            "snappy" -> 0.9f to 700f
            "gentle" -> 1f to 120f
            else -> 0.75f to 260f
        }
        val durL = (Motions.ms(style.left.motion ?: "motion") * 1.2f / (style.left.speed ?: 1f).coerceIn(0.2f, 4f)).toInt()
        val durR = (Motions.ms(style.right.motion ?: "motion") * 1.2f / (style.right.speed ?: 1f).coerceIn(0.2f, 4f)).toInt()
        // The preview opens once and then stays open. Each change replays just the content
        // (its slide-in and the entry animation), so it never pops in and out.
        slideL.snapTo(0f)
        slideR.snapTo(0f)
        entry.snapTo(0f)
        if (open.value < 1f || tick == 0) {
            open.snapTo(0f)
            kotlinx.coroutines.delay(150)
            launch { open.animateTo(1f, spring(dampingRatio = damping, stiffness = stiffness)) }
            kotlinx.coroutines.delay(200)
        }
        launch { entry.animateTo(1f, tween(1100)) }
        launch { slideL.animateTo(1f, tween(durL)) }
        launch { slideR.animateTo(1f, tween(durR)) }
    }
    val pickSide: (Boolean) -> Unit = { r ->
        right = r
        if (onEntry) scope.launch { pager.animateScrollToPage(0) }
    }

    // A Surface, so every word on the page gets a readable color.
    Surface(modifier = Modifier.fillMaxSize(), color = scheme.surface, contentColor = scheme.onSurface) {
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            // Header: back, title, day/night, on/off.
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RoundButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", scheme.surfaceContainerHigh, scheme.onSurface) { onBack() }
                Spacer(Modifier.width(14.dp))
                Text(
                    item.title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Row(
                    Modifier.clip(CircleShape).background(scheme.surfaceContainerHigh).padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    ThemeDot(Icons.Rounded.WbSunny, "Day colors", !night) { night = false }
                    ThemeDot(Icons.Rounded.DarkMode, "Night colors", night) { night = true }
                }
                Spacer(Modifier.width(8.dp))
                RoundButton(
                    Icons.Rounded.PowerSettingsNew, if (enabled) "Turn off" else "Turn on",
                    if (enabled) scheme.primaryContainer else scheme.surfaceContainerHigh,
                    if (enabled) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                ) {
                    enabled = !enabled
                    Prefs.setBool(ctx, key, enabled)
                }
            }

            Row(Modifier.fillMaxWidth().padding(start = 22.dp, end = 14.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (night) "Night preview" else "Day preview",
                    style = MaterialTheme.typography.titleMedium,
                    color = scheme.primary,
                    modifier = Modifier.weight(1f),
                )
                // Switches the layout, and remembers it for every item.
                Row(
                    Modifier
                        .clip(CircleShape)
                        .clickable(onClickLabel = "Change the editor's layout") {
                            both = !both
                            Prefs.setStr(ctx, Prefs.EDITOR_LAYOUT, if (both) "both" else "tabs")
                        }
                        .height(48.dp)
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(if (both) Icons.Rounded.ViewDay else Icons.Rounded.ViewColumn, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                    Text(if (both) "One side at a time" else "Both sides", style = MaterialTheme.typography.labelLarge, color = scheme.onSurfaceVariant)
                }
            }

            if (both) {
                Surface(
                    shape = RoundedCornerShape(40.dp),
                    color = if (night) scheme.surfaceContainer else Color(0xFFE8E6EE),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp).alpha(if (enabled) 1f else 0.55f),
                ) {
                    Box(Modifier.fillMaxWidth().height(156.dp).padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                        IslandPreview(item, style, night, slideL.value, slideR.value, open.value, entry.value, frame)
                    }
                }
                Column(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 120.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SideCard(item, style.left, false, night, Modifier.weight(1f)) { sheet = false to it }
                        SideCard(item, style.right, true, night, Modifier.weight(1f)) { sheet = true to it }
                    }
                    Surface(onClick = { sheet = false to "entry" }, shape = RoundedCornerShape(26.dp), color = scheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            Box(Modifier.size(44.dp).background(Tiles.lilac, RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = Color(0xFF1C1B22))
                            }
                            Column(Modifier.weight(1f)) {
                                Text("Entry animation", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    EntryArt.label(style.entry),
                                    style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant,
                                )
                            }
                            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = scheme.onSurfaceVariant)
                        }
                    }
                }
            } else {
                // Preview card with the Left / Right side pickers.
                Surface(
                    shape = RoundedCornerShape(40.dp),
                    color = if (night) scheme.surfaceContainer else Color(0xFFE8E6EE),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp).alpha(if (enabled) 1f else 0.55f),
                ) {
                    Column {
                        // The pill gets the whole width; the side buttons sit under it.
                        Box(Modifier.fillMaxWidth().height(146.dp).padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                            IslandPreview(item, style, night, slideL.value, slideR.value, open.value, entry.value, frame)
                        }
                        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                            SideButton("L", !right && !onEntry, night) { pickSide(false) }
                            Text(
                                if (onEntry) "Around the island" else if (right) "Right side" else "Left side",
                                style = MaterialTheme.typography.titleSmall,
                                color = if (night) scheme.onSurfaceVariant else Color(0xFF55535E),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                modifier = Modifier.weight(1f),
                            )
                            SideButton("R", right && !onEntry, night) { pickSide(true) }
                        }
                    }
                }

                // Tabs: content, icon style, colors | entry animation.
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        Modifier.weight(3f).clip(RoundedCornerShape(26.dp)).background(scheme.surfaceContainer).padding(6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        TabPill(Icons.Rounded.Home, "Content", pager.currentPage == 0, Modifier.weight(1f)) { scope.launch { pager.animateScrollToPage(0) } }
                        TabPill(Icons.Rounded.Category, "Icon style", pager.currentPage == 1, Modifier.weight(1f)) { scope.launch { pager.animateScrollToPage(1) } }
                        TabPill(Icons.Rounded.Palette, "Colors", pager.currentPage == 2, Modifier.weight(1f)) { scope.launch { pager.animateScrollToPage(2) } }
                    }
                    Row(Modifier.weight(1f).clip(RoundedCornerShape(26.dp)).background(scheme.surfaceContainer).padding(6.dp)) {
                        TabPill(Icons.Rounded.AutoAwesome, "Entry animation", onEntry, Modifier.weight(1f)) { scope.launch { pager.animateScrollToPage(3) } }
                    }
                }

                HorizontalPager(state = pager, modifier = Modifier.fillMaxWidth().weight(1f), verticalAlignment = Alignment.Top) { page ->
                    Column(
                        Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(start = 14.dp, end = 14.dp, bottom = 120.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        when (page) {
                            0 -> ContentTab(item, side, right, night, ownPill, set, p) {
                                ItemStyles.resetContent(ctx, key, right)
                                tick++
                            }
                            1 -> IconStyleTab(night, right, item, side, ownPill, set, p)
                            2 -> ColorsTab(item, side, night, set, p)
                            else -> {
                                MixStrip(item, night) { m ->
                                    Mixes.apply(ctx, m, listOf(key))
                                    tick++
                                }
                                EntryTab(style.entry) { set("entry", it) }
                            }
                        }
                    }
                }
            }
        }

        // Floating actions: reset, show on the island, done.
        Row(
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BarButton(Icons.Rounded.Refresh, "Reset everything", scheme.primaryContainer, scheme.onPrimaryContainer) {
                ItemStyles.reset(ctx, key)
                tick++
            }
            Surface(
                onClick = { IslandService.instance?.previewItem(key) },
                enabled = IslandService.instance != null,
                shape = CircleShape,
                color = scheme.tertiaryContainer,
                contentColor = scheme.onTertiaryContainer,
                modifier = Modifier.height(64.dp),
            ) {
                Row(Modifier.padding(horizontal = 26.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Visibility, contentDescription = null)
                    Spacer(Modifier.width(10.dp))
                    Text(if (item.alert) "Show event" else "Show pill", style = MaterialTheme.typography.titleMedium)
                }
            }
            BarButton(Icons.Rounded.Check, "Done", scheme.primaryContainer, scheme.onPrimaryContainer) { onBack() }
        }
    }
    }

    // Side by side: a row opens just its own choices, low enough that the preview stays in view.
    sheet?.let { (r, what) ->
        val q = if (r) "R" else "L"
        val maxH = (ctx.resources.configuration.screenHeightDp * 0.52f).dp
        ModalBottomSheet(
            onDismissRequest = { sheet = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = scheme.surfaceContainerLow,
            scrimColor = Color.Transparent,
        ) {
            Column(
                Modifier.fillMaxWidth().heightIn(max = maxH).verticalScroll(rememberScrollState()).padding(start = 14.dp, end = 14.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (what != "entry") {
                    Text(if (r) "Right side" else "Left side", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 8.dp))
                }
                val st = style.side(r)
                when (what) {
                    "shows", "motion" -> ContentTab(item, st, r, night, false, set, q, what) {
                        ItemStyles.resetContent(ctx, key, r)
                        tick++
                    }
                    "style", "shape", "effect" -> IconStyleTab(night, r, item, st, false, set, q, what)
                    "color" -> ColorsTab(item, st, night, set, q)
                    else -> {
                        MixStrip(item, night) { m ->
                            Mixes.apply(ctx, m, listOf(key))
                            tick++
                        }
                        EntryTab(style.entry) { set("entry", it) }
                    }
                }
            }
        }
    }
}

/** One side's settings as a short list, for the side by side layout. */
@Composable
private fun SideCard(item: IslandItem, side: SideStyle, right: Boolean, night: Boolean, modifier: Modifier, onOpen: (String) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val spec = previewSpec(item, side, right, night)
    val variant = side.variant ?: ItemDefaults.variant(item, right)
    val shows = (ItemDefaults.iconVariants(item, right) + ItemDefaults.textVariants(item, right)).firstOrNull { it.first == variant }?.second
        ?: if (variant.startsWith(PicStore.PREFIX)) "Picture" else if (variant.startsWith(AnimIcons.PREFIX)) AnimIcons.label(variant.substringAfter(':')) ?: "Icon"
        else Glyphs.label(variant.substringAfter(':')) ?: "Icon"
    Surface(shape = RoundedCornerShape(32.dp), color = scheme.surfaceContainer, modifier = modifier) {
        Column(Modifier.padding(start = 6.dp, end = 6.dp, top = 14.dp, bottom = 6.dp)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp).height(46.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (right) "Right" else "Left", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Canvas(Modifier.size(width = 64.dp, height = 46.dp)) {
                    // Long words shrink to fit the corner.
                    val w = SideArt.width(spec, size.height, density, previewText, 13f * density)
                    if (w > size.width) spec.textScale *= size.width / w
                    spec.age = AnimIcons.STILL
                    if (spec.kind != "none") drawSpec(spec, size.width - minOf(w, size.width) / 2, size.height / 2, size.height)
                }
            }
            SideRow("Shows", shows) { onOpen("shows") }
            SideRow("Style", (side.iconStyle ?: "tonal").replaceFirstChar { it.uppercase() }) { onOpen("style") }
            SideRow("Shape", Shapes.all.firstOrNull { it.first == (side.shape ?: "squircle") }?.second ?: "Squircle") { onOpen("shape") }
            SideRow("Effect", IconFx.label(side.effect)) { onOpen("effect") }
            SideRow("Color", null, Color(spec.color)) { onOpen("color") }
            SideRow("Motion", Motions.label(side.motion)) { onOpen("motion") }
        }
    }
}

@Composable
private fun SideRow(label: String, value: String?, swatch: Color? = null, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick).height(50.dp).padding(start = 10.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
        Spacer(Modifier.width(8.dp))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
            if (swatch != null) Box(Modifier.size(24.dp).background(swatch, RoundedCornerShape(9.dp)))
            else Text(value ?: "", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun RoundButton(icon: ImageVector, desc: String, bg: Color, fg: Color, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = CircleShape, color = bg, contentColor = fg, modifier = Modifier.size(48.dp)) {
        Box(contentAlignment = Alignment.Center) { Icon(icon, contentDescription = desc) }
    }
}

@Composable
private fun BarButton(icon: ImageVector, desc: String, bg: Color, fg: Color, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = RoundedCornerShape(22.dp), color = bg, contentColor = fg, modifier = Modifier.size(64.dp)) {
        Box(contentAlignment = Alignment.Center) { Icon(icon, contentDescription = desc) }
    }
}

@Composable
private fun ThemeDot(icon: ImageVector, desc: String, selected: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (selected) scheme.primaryContainer else Color.Transparent,
        contentColor = if (selected) scheme.onPrimaryContainer else scheme.onSurface,
        modifier = Modifier.size(40.dp),
    ) {
        Box(contentAlignment = Alignment.Center) { Icon(icon, contentDescription = desc, modifier = Modifier.size(22.dp)) }
    }
}

@Composable
private fun SideButton(label: String, selected: Boolean, night: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = if (selected) scheme.primaryContainer else if (night) scheme.surfaceContainerHigh else Color(0xFFD9D6E2),
        contentColor = if (selected) scheme.onPrimaryContainer else if (night) scheme.onSurface else Color(0xFF1C1B22),
        modifier = Modifier.size(48.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(label, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun TabPill(icon: ImageVector, desc: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = if (selected) scheme.primaryContainer else Color.Transparent,
        contentColor = if (selected) scheme.onPrimaryContainer else scheme.onSurface,
        modifier = modifier.height(48.dp),
    ) {
        Box(contentAlignment = Alignment.Center) { Icon(icon, contentDescription = desc) }
    }
}

/** The island as it will look, with both sides, opening and playing its entry animation. */
@Composable
internal fun IslandPreview(item: IslandItem, style: ItemStyle, night: Boolean, slideL: Float, slideR: Float, open: Float, entry: Float, frame: Long, zoom: Float = 2.5f) {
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
        val motionL = style.left.motion ?: "motion"
        val motionR = style.right.motion ?: "motion"
        fun place(spec: SideSpec, cx: Float, motion: String, onRight: Boolean, sw: Float, slide: Float) {
            drawIntoCanvas { cv ->
                val nc = cv.nativeCanvas
                nc.save()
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

@Composable
private fun SectionHead(title: String, extra: String? = null, actions: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        if (extra != null) {
            Spacer(Modifier.width(10.dp))
            Text(extra, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.weight(1f))
        actions()
    }
}

@Composable
private fun LinkText(text: String, onClick: () -> Unit) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick).padding(horizontal = 6.dp, vertical = 2.dp),
    )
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
                    Motions.apply(nc, m, ((t % 2200L - 150f) / (Motions.ms(m) * 1.3f)).coerceIn(0f, 1f), right, cx, cy, w, h, d)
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

/** Animations saved in the builder. Picking one sets both sides, the effect and the entry in one go. */
@Composable
private fun MixStrip(item: IslandItem, night: Boolean, onPick: (Mix) -> Unit) {
    val ctx = LocalContext.current
    val mixes = remember { Mixes.load(ctx) }
    if (mixes.isEmpty()) return
    val clock = rememberClock()
    SectionHead("Your animations")
    ChoiceStrip(false) {
        mixes.forEach { m ->
            RoundChoice(false, m.name, { onPick(m) }) {
                LoopingArt(item, SideStyle(), false, night, clock, m.effect) { nc, t, cx, cy, w, h, d ->
                    Motions.apply(nc, m.motion, ((t % 2200L - 150f) / (Motions.ms(m.motion) / m.speed)).coerceIn(0f, 1f), false, cx, cy, w, h, d)
                }
            }
        }
    }
}

/** Your own pictures and GIFs. [onPick] gets a picture's variant, or null to go back to the usual icon. */
@Composable
private fun PictureRow(item: IslandItem, side: SideStyle, right: Boolean, night: Boolean, current: String, onPick: (String?) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var ids by remember { mutableStateOf(PicStore.ids()) }
    var note by remember { mutableStateOf("") }
    val launcher = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            note = "Adding…"
            scope.launch {
                val id = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { PicStore.add(ctx.applicationContext, uri) }
                ids = PicStore.ids()
                note = if (id == null) "That one couldn't be used. Try a different picture, or a GIF under 25 MB." else ""
                if (id != null) onPick(PicStore.PREFIX + id)
            }
        }
    }
    Surface(
        onClick = {
            launcher.launch(androidx.activity.result.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly))
        },
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(horizontal = 20.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Add, contentDescription = null)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text("Use your own picture or GIF", style = MaterialTheme.typography.titleMedium)
                Text(note.ifEmpty { "Pick one from your phone" }, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    if (ids.isEmpty()) return
    val clock = rememberClock()
    ChoiceStrip(false) {
        ids.forEach { id ->
            val v = PicStore.PREFIX + id
            RoundChoice(v == current, null, { onPick(v) }) { LoopingArt(item, side, right, night, clock, variant = v) }
        }
    }
    if (current.startsWith(PicStore.PREFIX)) {
        Row {
            LinkText("Delete this picture") {
                PicStore.delete(current.substringAfter(':'))
                ids = PicStore.ids()
                onPick(null)
            }
        }
        Hint("Set the icon style to Plain to show it without the tile and without cutting it to a shape.", Modifier.padding(horizontal = 8.dp))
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

@Composable
private fun Segmented(options: List<Triple<String?, String, ImageVector>>, selected: String?, onPick: (String?) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(scheme.surfaceContainer).padding(6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        options.forEach { (v, name, icon) ->
            val on = v == selected
            Surface(
                onClick = { onPick(v) },
                shape = RoundedCornerShape(20.dp),
                color = if (on) scheme.secondaryContainer else Color.Transparent,
                contentColor = if (on) scheme.primary else scheme.onSurface,
                modifier = Modifier.weight(1f),
            ) {
                Column(Modifier.padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(icon, contentDescription = null, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.height(4.dp))
                    Text(name, style = MaterialTheme.typography.titleSmall)
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Content

@Composable
private fun ContentTab(
    item: IslandItem, side: SideStyle, right: Boolean, night: Boolean, ownPill: Boolean,
    set: (String, String?) -> Unit, p: String, only: String? = null, resetContent: () -> Unit,
) {
    if (ownPill) {
        Hint(
            "The ${item.title.lowercase()} pill is drawn from the phone's own info, so its content can't change. " +
                "Its colors and entry animation can.",
            Modifier.padding(8.dp),
        )
        return
    }
    var grid by remember { mutableStateOf(false) }
    val defaultVariant = ItemDefaults.variant(item, right)
    val current = side.variant ?: defaultVariant
    val icons = ItemDefaults.iconVariants(item, right).toMutableList()
    if (grid) {
        // List mode: every icon too.
        Glyphs.all.forEach { (g, name) -> if (icons.none { it.first == "glyph:$g" }) icons.add("glyph:$g" to name) }
    }
    // An icon picked from the library shows first, so you can see what's chosen.
    if (':' in current && !current.startsWith(PicStore.PREFIX) && !current.startsWith(AnimIcons.PREFIX) && icons.none { it.first == current }) icons.add(0, current to (Glyphs.label(current.substringAfter(':')) ?: "Icon"))
    val texts = ItemDefaults.textVariants(item, right)
    var library by remember { mutableStateOf(false) }
    val changed = side.variant != null || side.motion != null || side.speed != null
    if (only != "motion") {
    SectionHead("Content variant") {
        LinkText(if (grid) "Row" else "List") { grid = !grid }
        if (changed) LinkText("Reset") { resetContent() }
    }
    val pick: (String) -> Unit = { v -> set("${p}_variant", if (v == defaultVariant) null else v) }
    val variantArt: @Composable (String) -> Unit = { v ->
        val spec = previewSpec(item, side, right, night, v)
        Canvas(Modifier.size(46.dp)) {
            if (spec.kind == "none") {
                drawLine(
                    Color.Gray, Offset(size.width * 0.3f, size.height * 0.3f),
                    Offset(size.width * 0.7f, size.height * 0.7f), 3f * density,
                )
            } else {
                // Text is shrunk to fit the circle.
                val w = SideArt.width(spec, size.height, density, previewText, 13f * density)
                if (w > size.width) spec.textScale *= size.width / w
                drawSpec(spec, size.width / 2, size.height / 2, size.height)
            }
        }
    }
    if (grid) {
        Text("Icons", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 8.dp))
        ChoiceStrip(true) { icons.forEach { (v, _) -> RoundChoice(v == current, null, { pick(v) }) { variantArt(v) } } }
        androidx.compose.material3.HorizontalDivider(Modifier.padding(vertical = 6.dp))
        Text("Text", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 8.dp))
        ChoiceStrip(true) { texts.forEach { (v, _) -> RoundChoice(v == current, null, { pick(v) }) { variantArt(v) } } }
    } else {
        Row(
            Modifier.fillMaxWidth().nestedScroll(KeepScroll).horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            icons.forEach { (v, _) -> RoundChoice(v == current, null, { pick(v) }) { variantArt(v) } }
            // Icons | words and numbers.
            Box(Modifier.width(2.dp).height(48.dp).background(MaterialTheme.colorScheme.outlineVariant, CircleShape))
            texts.forEach { (v, _) -> RoundChoice(v == current, null, { pick(v) }) { variantArt(v) } }
        }
    }

    SectionHead("Moving icons") { LinkText(if (grid) "Row" else "List") { grid = !grid } }
    val animClock = rememberClock()
    ChoiceStrip(grid) {
        AnimIcons.all.forEach { (key, name) ->
            val v = AnimIcons.PREFIX + key
            RoundChoice(v == current, name, { pick(v) }) { LoopingArt(item, side, right, night, animClock, variant = v) }
        }
    }
    if (item.alert && current.startsWith(AnimIcons.PREFIX) && current.substringAfter(':') in AnimIcons.follows) {
        Hint("This one follows what happened: it switches on when something turns on or connects, and off when it turns off or disconnects.", Modifier.padding(horizontal = 8.dp))
    }

    Surface(
        onClick = { library = true },
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(horizontal = 20.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Search, contentDescription = null)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text("Browse all icons", style = MaterialTheme.typography.titleMedium)
                Text("Over 7,000, with search", style = MaterialTheme.typography.bodyMedium)
            }
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null)
        }
    }
    if (library) IconLibrarySheet(current, { library = false }) { v ->
        set("${p}_variant", if (v == defaultVariant) null else v)
        library = false
    }
    PictureRow(item, side, right, night, current) { pick(it ?: defaultVariant) }

    if (current in ItemDefaults.textVariants) TextOptions(item, side, right, current, set, p)
    }
    if (only == "shows") return

    var animGrid by remember { mutableStateOf(false) }
    SectionHead("Content animation") { LinkText(if (animGrid) "Row" else "List") { animGrid = !animGrid } }
    val motionNow = side.motion ?: "motion"
    val clock = rememberClock()
    MotionStrip(item, side, right, night, motionNow, clock, animGrid) { set("${p}_motion", if (it == "motion") null else it) }

    val speed = side.speed ?: 1f
    val speedText = if (speed == speed.toInt().toFloat()) speed.toInt().toString() else speed.toString()
    SectionHead("Animation speed", "$speedText×")
    val idx = speedSteps.indexOfFirst { abs(it - speed) < 0.01f }.let { if (it < 0) 6 else it }
    val setSpeed: (Int) -> Unit = { i ->
        val v = speedSteps[i.coerceIn(0, speedSteps.size - 1)]
        set("${p}_speed", if (v == 1f) null else v.toString())
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        BarButton(Icons.Rounded.Remove, "Slower", MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.colorScheme.onSurface) { setSpeed(idx - 1) }
        Slider(
            value = idx.toFloat(),
            onValueChange = { setSpeed(it.toInt()) },
            valueRange = 0f..(speedSteps.size - 1).toFloat(),
            steps = speedSteps.size - 2,
            modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
        )
        BarButton(Icons.Rounded.Add, "Faster", MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.colorScheme.onSurface) { setSpeed(idx + 1) }
    }
    if (changed) {
        Box(Modifier.fillMaxWidth().padding(top = 10.dp), contentAlignment = Alignment.Center) {
            Surface(onClick = resetContent, shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainer) {
                Row(Modifier.padding(horizontal = 22.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Text("Reset content", style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}

/**
 * Rows you can scroll sideways keep the swipe to themselves: reaching the end of a row
 * doesn't flip to the next tab. Swiping on anything else still changes tabs.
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

// ---------------------------------------------------------------- Icon style

@Composable
private fun IconStyleTab(
    night: Boolean, right: Boolean,item: IslandItem, side: SideStyle, ownPill: Boolean, set: (String, String?) -> Unit, p: String, only: String? = null) {
    if (only == null || only == "style") {
    SectionHead("Icon style")
    // Tonal is saved as its own choice (not "default"), so text options know you picked it
    // and get their flat color background.
    Segmented(
        listOf(
            Triple<String?, String, ImageVector>("filled", "Filled", Icons.Rounded.CropSquare),
            Triple("tonal", "Tonal", Icons.Rounded.CropSquare),
            Triple("plain", "Plain", Icons.Rounded.CropSquare),
        ),
        side.iconStyle ?: "tonal",
    ) { set("${p}_iconStyle", it) }
    Hint("On text options, Tonal gives the words a soft color background and Filled a solid one with black words (white on dark colors). Plain shows just the words.", Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
    }
    if (ownPill) {
        Hint("The ${item.title.lowercase()} pill keeps its own icon. Its text, colors and entry animation can change.", Modifier.padding(8.dp))
        return
    }

    if (only == null || only == "shape") {
    var shapeGrid by remember { mutableStateOf(false) }
    SectionHead("Icon shape") { LinkText(if (shapeGrid) "Row" else "List") { shapeGrid = !shapeGrid } }
    val shapeNow = side.shape ?: "squircle"
    val tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f).toArgb()
    ChoiceStrip(shapeGrid) {
        Shapes.all.forEach { (sh, _) ->
            RoundChoice(sh == shapeNow, null, { set("${p}_shape", if (sh == "squircle") null else sh) }) {
                Canvas(Modifier.size(40.dp)) {
                    drawIntoCanvas {
                        val path = android.graphics.Path()
                        Shapes.path(sh, android.graphics.RectF(0f, 0f, size.width, size.height), path)
                        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
                        paint.color = tint
                        it.nativeCanvas.drawPath(path, paint)
                    }
                }
            }
        }
    }

    }

    if (only != null && only != "effect") return
    var fxGrid by remember { mutableStateOf(false) }
    SectionHead("Icon effect") { LinkText(if (fxGrid) "Row" else "List") { fxGrid = !fxGrid } }
    val fxNow = side.effect ?: "none"
    val fxClock = rememberClock()
    EffectStrip(item, side, right, night, fxNow, fxClock, fxGrid) { set("${p}_effect", if (it == "none") null else it) }
    Hint("Effects work on every icon, battery, cover and text. The moving ones use a little more battery while the pill is showing.", Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
}

// ---------------------------------------------------------------- Colors

@Composable
private fun ColorsTab(item: IslandItem, side: SideStyle, night: Boolean, set: (String, String?) -> Unit, p: String) {
    val ctx = LocalContext.current
    var tipGone by remember { mutableStateOf(Prefs.sp(ctx).getBoolean("item_color_tip_gone", false)) }
    if (!tipGone) {
        Surface(shape = RoundedCornerShape(26.dp), color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(48.dp).background(MaterialTheme.colorScheme.surfaceContainerHighest, RoundedCornerShape(16.dp)),
                    contentAlignment = Alignment.Center,
                ) { Icon(if (night) Icons.Rounded.DarkMode else Icons.Rounded.WbSunny, contentDescription = null) }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(if (night) "Night theme colors" else "Day theme colors", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "The ${if (night) "day" else "night"} theme is set up separately — switch to it with the sun / moon toggle at the top.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f),
                    )
                }
                IconButton(onClick = {
                    tipGone = true
                    Prefs.sp(ctx).edit().putBoolean("item_color_tip_gone", true).apply()
                }) { Icon(Icons.Rounded.Close, contentDescription = "Dismiss") }
            }
        }
    }
    var grid by remember { mutableStateOf(false) }
    val field = if (night) "${p}_colorNight" else "${p}_colorDay"
    val chosen = if (night) side.colorNight else side.colorDay
    SectionHead(if (night) "Night color" else "Day color", if (chosen == null) "Auto" else "Static") {
        LinkText(if (grid) "Row" else "List") { grid = !grid }
    }
    Surface(
        shape = RoundedCornerShape(34.dp),
        color = if (night) Color.Black else Color.White,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Box(Modifier.padding(12.dp)) {
            ChoiceStrip(grid) {
                ColorDot(Color(item.color), chosen == null, auto = true) { set(field, null) }
                swatches.forEach { c -> ColorDot(Color(c), chosen == c) { set(field, ItemStyles.colorString(c)) } }
            }
        }
    }
}

@Composable
private fun ColorDot(c: Color, selected: Boolean, auto: Boolean = false, onClick: () -> Unit) {
    val shape = if (selected) RoundedCornerShape(20.dp) else CircleShape
    Box(
        Modifier
            .size(60.dp)
            .clip(shape)
            .background(c)
            .border(BorderStroke(1.dp, Color.Black.copy(alpha = 0.15f)), shape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            Box(Modifier.size(34.dp).background(Color(0xFF2E3045), CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Check, contentDescription = "Selected", tint = Color(0xFFC5C8F5), modifier = Modifier.size(20.dp))
            }
        } else if (auto) {
            Text("Auto", style = MaterialTheme.typography.labelMedium, color = Color(0xFF1C1B22), fontWeight = FontWeight.Bold)
        }
    }
}

// ---------------------------------------------------------------- Entry animation

@Composable
private fun EntryTab(entry: String?, onPick: (String?) -> Unit) {
    var grid by remember { mutableStateOf(false) }
    SectionHead("Entry animation") { LinkText(if (grid) "Row" else "List") { grid = !grid } }
    val now = entry ?: "none"
    val clock = rememberClock()
    EntryStrip(grid, now, clock) { onPick(if (it == "none") null else it) }
    Hint("Plays around the island as it opens. Tap Show event to see it for real.", Modifier.padding(8.dp))
}


// ---------------------------------------------------------------- Text options

private val fonts = listOf("default" to "Default", "condensed" to "Condensed", "mono" to "Mono", "serif" to "Serif", "casual" to "Casual", "cursive" to "Cursive")

@Composable
private fun TextOptions(item: IslandItem, side: SideStyle, right: Boolean, current: String, set: (String, String?) -> Unit, p: String) {
    SectionHead("Text")
    Surface(shape = RoundedCornerShape(26.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Font", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(horizontal = 16.dp))
            Row(
                Modifier.fillMaxWidth().nestedScroll(KeepScroll).horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                val now = side.font ?: "default"
                fonts.forEach { (f, name) ->
                    RoundChoice(f == now, name, { set("${p}_font", if (f == "default") null else f) }) {
                        Canvas(Modifier.size(46.dp)) {
                            drawIntoCanvas {
                                previewText.typeface = Faces.get(f, "bold")
                                previewText.textSize = 22f * density
                                previewText.color = android.graphics.Color.WHITE
                                previewText.textAlign = android.graphics.Paint.Align.CENTER
                                it.nativeCanvas.drawText("Aa", size.width / 2, size.height / 2 - (previewText.ascent() + previewText.descent()) / 2, previewText)
                                previewText.textAlign = android.graphics.Paint.Align.LEFT
                            }
                        }
                    }
                }
            }
            Text("Size", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(horizontal = 16.dp))
            Box(Modifier.padding(horizontal = 10.dp)) {
                Segmented(
                    listOf(
                        Triple<String?, String, ImageVector>("small", "Small", Icons.Rounded.TextFields),
                        Triple(null, "Medium", Icons.Rounded.TextFields),
                        Triple("large", "Large", Icons.Rounded.TextFields),
                    ),
                    side.textSize,
                ) { set("${p}_textSize", it) }
            }
            Text("Weight", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(horizontal = 16.dp))
            Box(Modifier.padding(horizontal = 10.dp)) {
                Segmented(
                    listOf(
                        Triple<String?, String, ImageVector>("regular", "Regular", Icons.Rounded.FormatBold),
                        Triple("medium", "Medium", Icons.Rounded.FormatBold),
                        Triple(null, "Bold", Icons.Rounded.FormatBold),
                    ),
                    side.weight,
                ) { set("${p}_weight", it) }
            }
            Row(
                Modifier.fillMaxWidth().clickable { set("${p}_caps", if (side.caps == true) null else "true") }.padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("All caps", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                CheckSwitch(checked = side.caps == true, onCheckedChange = { set("${p}_caps", if (it) "true" else null) })
            }
            Row(
                Modifier.fillMaxWidth().clickable { set("${p}_stack", if (side.stack == true) null else "true") }.padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Stack words", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "Two or more words go one over the other",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                CheckSwitch(checked = side.stack == true, onCheckedChange = { set("${p}_stack", if (it) "true" else null) })
            }
            val ctx = LocalContext.current
            var custom by remember(side.text) { mutableStateOf(side.text ?: "") }
            androidx.compose.material3.OutlinedTextField(
                value = custom,
                onValueChange = {
                    custom = it.take(24)
                    ItemStyles.set(ctx, item.key, "${p}_text", custom.trim().ifEmpty { null })
                },
                label = { Text("Your own words") },
                placeholder = { Text(if (current == "label" || current == "iconlabel") item.label else item.value.ifEmpty { item.label }) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp),
            )
        }
    }
}
