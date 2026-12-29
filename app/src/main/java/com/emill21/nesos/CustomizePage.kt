@file:OptIn(
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
    androidx.compose.foundation.ExperimentalFoundationApi::class,
)

package com.emill21.nesos

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Title
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The tools along the bottom, each with its own few tabs. */
private enum class Tool(val label: String, val icon: ImageVector, val tabs: List<String>) {
    ICON("Icon", Icons.Rounded.Category, listOf("Icons", "Moving", "Custom")),
    WORDS("Words", Icons.Rounded.Title, listOf("Words", "Font", "Size", "Weight", "Layout")),
    STYLE("Style", Icons.Rounded.Contrast, listOf("Look", "Shape", "Effect")),
    COLOR("Color", Icons.Rounded.Palette, listOf("Day", "Night")),
    MOTION("Motion", Icons.Rounded.Animation, listOf("Move", "Speed")),
    ENTRY("Entry", Icons.Rounded.AutoAwesome, listOf("Animation", "Speed", "Saved")),
}

/** One thing to pick: words, or a small drawing. */
private class Choice(
    val key: String,
    val name: String,
    val on: Boolean,
    /** Show [name] under the drawing. */
    val caption: Boolean = false,
    /** Draw on black, like the island, because the drawing uses the island's own colors. */
    val black: Boolean = false,
    val face: FontFamily? = null,
    val art: (@Composable (Color) -> Unit)? = null,
    val pick: () -> Unit,
)

private val fonts = listOf("default" to "Default", "condensed" to "Condensed", "mono" to "Mono", "serif" to "Serif", "casual" to "Casual", "cursive" to "Cursive")

private val TILE = 62.dp
private val SMALL_STAGE = 136.dp

/**
 * One item's editor. The pill sits big in the middle; a toolbar at the bottom picks what to change,
 * and only that tool's choices show above it.
 */
@Composable
fun ItemScreen(key: String, onBack: () -> Unit) = ItemEditor(key, "ICON", 0, false, false, onBack)

/** [ItemScreen], opened at a certain tool, tab and side. */
@Composable
internal fun ItemEditor(key: String, startTool: String, startTab: Int, startRight: Boolean, startOpen: Boolean, onBack: () -> Unit) {
    val item = Items.byKey(key)
    if (item == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }
    val ctx = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val haptic = LocalHapticFeedback.current
    var tick by remember { mutableIntStateOf(0) }
    val style = remember(tick) { ItemStyles.get(ctx, key) }
    val history = remember { mutableStateListOf<Map<String, String?>>() }
    /** Changes a few settings at once; undo takes them back together. */
    fun change(vararg fields: Pair<String, String?>) {
        val before = ItemStyles.snapshot(ctx, key)
        if (fields.all { (f, v) -> before[f].orEmpty() == v.orEmpty() }) {
            tick++ // Tapping the same choice again just replays it.
            return
        }
        history.add(before)
        if (history.size > 50) history.removeAt(0)
        ItemStyles.setMany(ctx, listOf(key), fields.toList())
        tick++
    }

    var tool by remember { mutableStateOf(Tool.valueOf(startTool)) }
    val tabs = remember { mutableStateMapOf<Tool, String>().also { it[Tool.valueOf(startTool)] = Tool.valueOf(startTool).tabs[startTab] } }
    var right by remember { mutableStateOf(startRight) }
    var open by remember { mutableStateOf(startOpen) }
    var enabled by remember { mutableStateOf(Prefs.bool(ctx, key)) }
    val systemNight = remember {
        (ctx.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES
    }
    val tab = tabs[tool] ?: if (tool == Tool.COLOR && systemNight) "Night" else tool.tabs[0]
    val night = if (tool == Tool.COLOR) tab == "Night" else systemNight
    BackHandler(enabled = open) { open = false }

    Surface(modifier = Modifier.fillMaxSize(), color = scheme.surface, contentColor = scheme.onSurface) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding().padding(horizontal = 12.dp).padding(top = 8.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                HeadButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back") { if (open) open = false else onBack() }
                Text(
                    item.title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                )
                HeadButton(
                    Icons.AutoMirrored.Rounded.Undo, "Undo", dim = history.isEmpty(), holdLabel = "Reset everything",
                    onHold = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        if (style.isDefault) Toast.makeText(ctx, "Nothing to reset", Toast.LENGTH_SHORT).show()
                        else {
                            change(*ItemStyles.fields.map { it to null as String? }.toTypedArray())
                            Toast.makeText(ctx, "Everything reset. Tap undo to bring it back.", Toast.LENGTH_SHORT).show()
                        }
                    },
                ) {
                    val last = history.removeLastOrNull()
                    if (last != null) {
                        ItemStyles.restore(ctx, key, last)
                        tick++
                    } else Toast.makeText(ctx, "Nothing to undo. Hold to reset everything.", Toast.LENGTH_SHORT).show()
                }
                Spacer(Modifier.width(10.dp))
                CheckSwitch(enabled, {
                    enabled = it
                    Prefs.setBool(ctx, key, it)
                })
            }

            BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
                val captions = tab == "Move" || tab == "Effect" || tab == "Animation" || tab == "Saved"
                val closedH by animateDpAsState(if (captions) 176.dp + 8.dp * LocalDensity.current.fontScale else 150.dp, label = "panel")
                val p by animateFloatAsState(if (open) 1f else 0f, spring(0.9f, 380f), label = "open")
                val gap = 10.dp
                val panelH = lerp(closedH, (maxHeight - SMALL_STAGE - gap).coerceAtLeast(closedH), p)
                val stageH = (maxHeight - panelH - gap).coerceAtLeast(0.dp)
                Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                    Stage(
                        item, style, tick, night, right, enabled, !open && tool != Tool.ENTRY && stageH > 210.dp, !open && stageH > 210.dp,
                        Modifier.fillMaxWidth().height(stageH),
                    ) { right = it }
                    Surface(shape = RoundedCornerShape(36.dp), color = scheme.surfaceContainer, modifier = Modifier.fillMaxWidth().height(panelH)) {
                        val expands = tab !in setOf("Custom", "Words", "Font", "Size", "Weight", "Layout", "Look", "Speed", "Saved")
                        Column(Modifier.padding(top = 12.dp)) {
                            Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Row(Modifier.weight(1f).clip(CircleShape).horizontalScroll(rememberScrollState())) {
                                    tool.tabs.forEach { name ->
                                        val on = name == tab
                                        Surface(
                                            onClick = {
                                                tabs[tool] = name
                                                if (name == "Custom" || name == "Speed" || name == "Look" || name == "Saved") open = false
                                            },
                                            shape = CircleShape,
                                            color = if (on) scheme.surfaceContainerHighest else Color.Transparent,
                                            contentColor = if (on) scheme.onSurface else scheme.onSurfaceVariant,
                                            modifier = Modifier.semantics { selected = on },
                                        ) {
                                            Box(Modifier.height(44.dp).padding(horizontal = 15.dp), contentAlignment = Alignment.Center) {
                                                Text(name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1)
                                            }
                                        }
                                    }
                                }
                                if (expands || open) TextButton(onClick = { open = !open }) {
                                    Text(if (open) "Done" else "See all", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1)
                                }
                            }
                            // A fresh row for each tab, side and tool, so it opens at what's picked.
                            key(tool, tab, right) {
                                Choices(item, style.side(right), style, right, night, tool, tab, open, { tabs[tool] = it }) { change(*it.toTypedArray()) }
                            }
                        }
                    }
                }
            }

            Surface(shape = RoundedCornerShape(38.dp), color = scheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(horizontal = 6.dp, vertical = 8.dp)) {
                    Tool.entries.forEach { t ->
                        ToolButton(t, t == tool, Modifier.weight(1f)) {
                            tool = t
                            open = false
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HeadButton(icon: ImageVector, desc: String, dim: Boolean = false, holdLabel: String? = null, onHold: (() -> Unit)? = null, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Box(
        Modifier.size(48.dp).clip(CircleShape).background(scheme.surfaceContainer)
            .combinedClickable(onClick = onClick, onLongClick = onHold, onLongClickLabel = holdLabel),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = desc, tint = scheme.onSurface.copy(alpha = if (dim) 0.45f else 1f)) }
}

@Composable
private fun ToolButton(t: Tool, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val wide by animateDpAsState(if (on) 54.dp else 34.dp, spring(0.6f, 500f), label = "tool")
    Column(
        modifier.clip(RoundedCornerShape(26.dp)).combinedClickable(onClick = onClick).semantics { selected = on }.padding(vertical = 3.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.width(wide.coerceAtLeast(0.dp)).height(34.dp).background(if (on) scheme.primary else Color.Transparent, CircleShape),
            contentAlignment = Alignment.Center,
        ) { Icon(t.icon, contentDescription = null, tint = if (on) scheme.onPrimary else scheme.onSurfaceVariant, modifier = Modifier.size(22.dp)) }
        Text(
            t.label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, maxLines = 1,
            color = if (on) scheme.onSurface else scheme.onSurfaceVariant, modifier = Modifier.padding(top = 3.dp),
        )
    }
}

// ---------------------------------------------------------------- The stage

/** The background's colors: your wallpaper's (or the app's) hues, dark at night and light by day. */
private class Scenery(primary: Color, other: Color, night: Boolean) {
    private fun tone(c: Color, s: Float, v: Float): Color {
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(c.toArgb(), hsv)
        // A gray wallpaper stays gray.
        return Color.hsv(hsv[0].coerceIn(0f, 360f), s * (hsv[1] / 0.2f).coerceAtMost(1f), v)
    }

    val back = if (night) tone(primary, 0.54f, 0.32f) else tone(primary, 0.15f, 1f)
    val big = if (night) tone(primary, 0.53f, 0.40f) else tone(primary, 0.22f, 0.98f)
    val warm = if (night) tone(other, 0.37f, 0.32f) else tone(other, 0.13f, 0.95f)
    val star = if (night) tone(primary, 0.48f, 0.56f) else tone(primary, 0.31f, 0.96f)
}

/** A soft shape with [n] bumps, 1 across. */
private fun blob(n: Int, deep: Float) = Path().apply {
    for (i in 0 until 120) {
        val a = 2 * PI.toFloat() * i / 120
        val r = 0.5f * (1f - deep + deep * cos(n * a))
        if (i == 0) moveTo(r * cos(a), r * sin(a)) else lineTo(r * cos(a), r * sin(a))
    }
    close()
}

private val bigBlob = blob(8, 0.07f)
private val warmBlob = blob(4, 0.14f)
private val starBlob = blob(6, 0.11f)

private fun DrawScope.scenery(s: Scenery, turn: Float) {
    drawRect(s.back)
    fun put(path: Path, color: Color, across: Float, x: Float, y: Float, deg: Float) = withTransform({
        translate(x, y)
        rotate(deg, Offset.Zero)
        scale(across, across, Offset.Zero)
    }) { drawPath(path, color) }
    put(bigBlob, s.big, 300.dp.toPx(), 54.dp.toPx(), 70.dp.toPx(), 12f + turn)
    put(warmBlob, s.warm, 260.dp.toPx(), size.width - 46.dp.toPx(), size.height - 60.dp.toPx(), 20f - turn)
    put(starBlob, s.star, 88.dp.toPx(), size.width - 78.dp.toPx(), 74.dp.toPx(), turn * 2)
}

/**
 * The pill, big, on its background. Each change replays its content and entry animation;
 * the pill itself stays open.
 */
@Composable
private fun Stage(
    item: IslandItem, style: ItemStyle, tick: Int, night: Boolean, right: Boolean, enabled: Boolean, sides: Boolean, show: Boolean,
    modifier: Modifier, onSide: (Boolean) -> Unit,
) {
    val ctx = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val clock = rememberClock()
    val slideL = remember { Animatable(1f) }
    val slideR = remember { Animatable(1f) }
    val open = remember { Animatable(0f) }
    val entry = remember { Animatable(1f) }
    LaunchedEffect(tick) {
        // Opens with the same feel as the island's own animation style.
        val (damping, stiffness) = when (Prefs.str(ctx, Prefs.ANIM_STYLE)) {
            "bouncy" -> 0.5f to 260f
            "jelly" -> 0.34f to 200f
            "snappy" -> 0.9f to 700f
            "gentle" -> 1f to 120f
            else -> 0.75f to 260f
        }
        fun time(s: SideStyle) = (Motions.ms(s.motion ?: "motion") / (s.speed ?: 1f).coerceIn(0.2f, 4f)).toInt()
        slideL.snapTo(0f)
        slideR.snapTo(0f)
        entry.snapTo(0f)
        if (open.value < 1f) {
            launch { open.animateTo(1f, spring(dampingRatio = damping, stiffness = stiffness)) }
            delay(200)
        }
        launch { entry.animateTo(1f, tween((EntryArt.MS / (style.entrySpeed ?: 1f)).toInt(), easing = LinearEasing)) }
        launch { slideL.animateTo(1f, tween(time(style.left), easing = LinearEasing)) }
        launch { slideR.animateTo(1f, tween(time(style.right), easing = LinearEasing)) }
    }
    val colors = remember(scheme, night) { Scenery(scheme.primary, scheme.tertiary, night) }
    Box(modifier.clip(RoundedCornerShape(40.dp)), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) { scenery(colors, (clock.value % 240_000L) / 240_000f * 360f) }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            // Tapping a side of the pill picks that side.
            Box(
                Modifier.fillMaxWidth().padding(horizontal = 14.dp).alpha(if (enabled) 1f else 0.5f)
                    .pointerInput(Unit) { detectTapGestures { onSide(it.x > size.width / 2) } },
                contentAlignment = Alignment.Center,
            ) { IslandPreview(item, style, night, slideL.value, slideR.value, open.value, entry.value, clock.value, 2.3f, camera = true) }
            if (sides) Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf(false to "Left", true to "Right").forEach { (r, name) ->
                    val on = r == right
                    val inner by animateDpAsState(if (on) 24.dp else 10.dp, label = "side")
                    Surface(
                        onClick = { onSide(r) },
                        shape = if (r) RoundedCornerShape(inner, 24.dp, 24.dp, inner) else RoundedCornerShape(24.dp, inner, inner, 24.dp),
                        color = if (on) (if (night) Color(0xFFE9EAFF) else Color(0xFF1B1D2B)) else if (night) Color(0x8C0B0C14) else Color.White,
                        contentColor = if (on == night) Color(0xFF1B1D2B) else Color.White,
                        modifier = Modifier.width(104.dp).height(48.dp).semantics { selected = on },
                    ) { Box(contentAlignment = Alignment.Center) { Text(name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold) } }
                }
            }
        }
        if (show) Surface(
            onClick = {
                val s = IslandService.instance
                if (s != null) s.previewItem(item.key)
                else Toast.makeText(ctx, "Turn Nesos on first to see it at the top of your screen", Toast.LENGTH_SHORT).show()
            },
            shape = CircleShape,
            color = if (night) Color(0x8C0B0C14) else Color.White,
            contentColor = if (night) Color.White else Color(0xFF1B1D2B),
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 14.dp).height(44.dp),
        ) {
            Row(Modifier.padding(start = 14.dp, end = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Visibility, contentDescription = null, modifier = Modifier.size(20.dp))
                Text(if (item.alert) "Show event" else "Show pill", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(start = 8.dp))
            }
        }
    }
}

// ---------------------------------------------------------------- What each tool offers

@Composable
private fun Choices(
    item: IslandItem, side: SideStyle, style: ItemStyle, right: Boolean, night: Boolean, tool: Tool, tab: String, open: Boolean,
    go: (String) -> Unit, set: (List<Pair<String, String?>>) -> Unit,
) {
    val ctx = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val p = if (right) "R" else "L"
    val clock = rememberClock()
    val (icon, words) = ItemDefaults.parts(item, side, right)
    fun one(field: String, value: String?) = set(listOf("${p}_$field" to value))
    fun show(newIcon: String, newWords: String, vararg more: Pair<String, String?>) {
        val (v, w) = ItemDefaults.join(item, right, newIcon, newWords)
        set(listOf("${p}_variant" to v, "${p}_words" to w) + more)
    }
    /** Choices that are just their name. */
    fun names(field: String, all: List<Pair<String, String>>, now: String, default: String?) =
        all.map { (v, name) -> Choice(v, name, v == now) { one(field, v.takeIf { it != default }) } }

    when (tab) {
        "Icons" -> {
            val own = ItemDefaults.iconVariants(item, right).filter { it.first != "none" }
            // The item's usual icon is one tile, whether it was saved as the default or picked by name.
            val usual = own.any { it.first == "native" } && item.key != Prefs.MEDIA
            val plain = "glyph:${item.glyph}"
            val appIcon = usual && item.key in setOf(Prefs.LIVE_PROGRESS, Prefs.LIVE_NAV, Prefs.LIVE_TIMERS, Prefs.LIVE_CALLS)
            fun choice(v: String, name: String): Choice = when {
                v == "native" && appIcon -> Choice(v, "App icon", icon == v, art = { ink ->
                    Text("App\nicon", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = ink, textAlign = TextAlign.Center)
                }) { show(v, words) }
                v == plain && usual && !appIcon -> Choice(v, name, icon == v || icon == "native", art = { ink -> IconArt(item, v, ink, clock) }) { show("native", words) }
                else -> Choice(v, name, v == icon, art = { ink -> IconArt(item, v, ink, clock) }) { show(v, words) }
            }
            val none = Choice("none", "None", icon == "none") { show("none", words) }
            // Each look once: some outlined and sharp icons are the same as the rounded one.
            val glyphs = remember(item.key, right) {
                Glyphs.distinct(own.map { it.first }.filter { it.startsWith("glyph:") }.map { it.removePrefix("glyph:") } + RelatedIcons.own(item).map { it.first })
            }
            fun framed(frame: String) = glyphs.map { g -> choice("$frame:$g", Glyphs.label(g) ?: "Icon") }
            val framedKinds = listOf("glyph" to "Plain", "ring" to "Ring", "disc" to "Disc")
            val rest = own.filter { (v, _) -> framedKinds.none { v.startsWith("${it.first}:") } && !(v == "native" && usual && !appIcon) }
                .map { choice(it.first, it.second) }
            // One that isn't offered (anymore) stays in view while it's in use.
            val old = if (framedKinds.any { icon.startsWith("${it.first}:") } && glyphs.none { icon.endsWith(":$it") })
                listOf(choice(icon, Glyphs.label(icon.substringAfter(':')) ?: "Icon")) else emptyList()
            if (!open) {
                val inFrame = if (icon.startsWith("ring:") || icon.startsWith("disc:")) framed(icon.substringBefore(':')).filter { it.on } else emptyList()
                Strip(listOf(none) + old + inFrame + rest + framed("glyph"))
            } else {
                // Every icon plain, in a ring or on a disc.
                var frame by remember { mutableStateOf(icon.substringBefore(':').takeIf { k -> framedKinds.any { it.first == k } } ?: "glyph") }
                Column {
                    Row(Modifier.padding(start = 14.dp, end = 14.dp, top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        framedKinds.forEach { (k, name) -> Pill(name, k == frame) { frame = k } }
                    }
                    key(frame) { Options(listOf(none) + old + rest + framed(frame), true) }
                }
            }
        }
        "Moving" -> Options(
            listOf(Choice("none", "None", icon == "none") { show("none", words) }) + movingFor(item, icon).map { (k, name) ->
                val v = AnimIcons.PREFIX + k
                Choice(v, name, v == icon, art = { ink -> IconArt(item, v, ink, clock) }) { show(v, words) }
            },
            open,
            if (item.alert && icon.startsWith(AnimIcons.PREFIX) && icon.substringAfter(':') in AnimIcons.follows)
                "This one switches on when something turns on or connects, and off when it turns off or disconnects." else null,
        )
        "Custom" -> Pictures(icon) { show(it ?: ItemDefaults.parts(item, SideStyle(), right).first.let { d -> if (d == "none") "glyph:${item.glyph}" else d }, words) }
        "Words" -> {
            var writing by remember { mutableStateOf(false) }
            val all = ItemDefaults.textVariants(item, right).map { it.first to previewWords(item, it.first) }
                .filter { it.second.isNotBlank() }.distinctBy { it.second }
            val now = if (words == "none") null else previewWords(item, words)
            Strip(
                listOf(Choice("none", "None", words == "none") { show(icon, "none", "${p}_text" to null) }) +
                    all.map { (v, said) -> Choice(v, said, said == now && side.text == null) { show(icon, v, "${p}_text" to null) } } +
                    Choice("own", side.text ?: "Your own…", side.text != null && words != "none") { writing = true },
            )
            if (writing) OwnWords(side.text ?: "", { writing = false }) { said ->
                writing = false
                if (said.isEmpty()) one("text", null)
                else show(icon, if (words == "none") "label" else words, "${p}_text" to said)
            }
        }
        "Font", "Size", "Weight", "Layout" -> if (words == "none") Missing("This side has no words yet.", "Add words") { go("Words") } else when (tab) {
            "Font" -> Strip(fonts.map { (f, name) ->
                Choice(f, name, f == (side.font ?: "default"), face = FontFamily(Faces.get(f, "bold"))) { one("font", f.takeIf { it != "default" }) }
            })
            "Size" -> Strip(names("textSize", listOf("small" to "Small", "medium" to "Medium", "large" to "Large"), side.textSize ?: "medium", "medium"))
            "Weight" -> Strip(names("weight", listOf("regular" to "Regular", "medium" to "Medium", "bold" to "Bold"), side.weight ?: "bold", "bold"))
            else -> Strip(listOf(
                Choice("caps", "ALL CAPS", side.caps == true) { one("caps", if (side.caps == true) null else "true") },
                Choice("stack", "Two lines", side.stack == true) { one("stack", if (side.stack == true) null else "true") },
            ))
        }
        // Tonal is saved as its own choice, so words know it was picked and get their flat background.
        "Look" -> Strip(names("iconStyle", listOf("tonal" to "Tonal", "filled" to "Filled", "plain" to "Plain"), side.iconStyle ?: "tonal", null))
        "Shape" -> {
            val now = side.shape ?: "squircle"
            Options(
                Shapes.all.map { (sh, name) ->
                    Choice(sh, name, sh == now, art = { ink ->
                        Canvas(Modifier.size(34.dp)) {
                            val path = android.graphics.Path()
                            Shapes.path(sh, android.graphics.RectF(0f, 0f, size.width, size.height), path)
                            val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = ink.toArgb() }
                            drawIntoCanvas { it.nativeCanvas.drawPath(path, paint) }
                        }
                    }) { one("shape", sh.takeIf { it != "squircle" }) }
                },
                open, if (words != "none") "Shapes change a side that has only an icon. With words, both sit on one rounded block." else null,
            )
        }
        "Effect" -> {
            val now = side.effect ?: "none"
            Options(IconFx.all.map { (fx, name) ->
                Choice(fx, name, fx == now, caption = true, black = true, art = { LoopingArt(item, side, right, night, clock, fx) }) { one("effect", fx.takeIf { it != "none" }) }
            }, open, "The moving ones use a little more battery while the pill is showing.")
        }
        "Day", "Night" -> {
            val field = if (night) "colorNight" else "colorDay"
            val now = if (night) side.colorNight else side.colorDay
            fun dot(k: String, name: String, c: Int, on: Boolean, auto: Boolean = false, pick: () -> Unit) = Choice(k, name, on, art = { ink ->
                Box(
                    Modifier.size(if (on) 38.dp else 46.dp).background(Color(c), if (on) RoundedCornerShape(13.dp) else CircleShape),
                    contentAlignment = Alignment.Center,
                ) { if (auto) Text("Auto", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = Color(SideArt.onColor(c))) }
            }, pick = pick)
            Options(
                listOf(dot("auto", "Automatic color", item.color, now == null, true) { one(field, null) }) +
                    swatches.mapIndexed { i, c -> dot("c$i", "Color ${i + 1}", c, now == c) { one(field, ItemStyles.colorString(c)) } },
                open, if (night) "Used while your phone is in dark mode." else "Used while your phone is in light mode.",
            )
        }
        "Move" -> {
            val now = side.motion ?: "motion"
            // One from the animation builder comes first while it's in use.
            val all = if (CustomMotion.isCustom(now)) listOf(now to "Your own") + Motions.all else Motions.all
            Options(all.map { (m, name) ->
                Choice(m, name, m == now, caption = true, black = true, art = {
                    LoopingArt(item, side, right, night, clock) { nc, t, cx, cy, w, h, d ->
                        Motions.apply(nc, m, ((t % 2200L - 150f) / Motions.ms(m)).coerceIn(0f, 1f), right, cx, cy, w, h, d)
                    }
                }) { one("motion", m.takeIf { it != "motion" }) }
            }, open)
        }
        "Speed" -> if (tool == Tool.ENTRY) {
            if (style.entry == null) Missing("No entry animation picked yet.", "Pick one") { go("Animation") }
            else Speed(style.entrySpeed ?: 1f) { set(listOf("entrySpeed" to if (it == 1f) null else it.toString())) }
        } else Speed(side.speed ?: 1f) { one("speed", if (it == 1f) null else it.toString()) }
        "Animation" -> {
            val now = style.entry ?: "none"
            Options(EntryArt.all.map { (v, name) ->
                Choice(v, name, v == now, caption = true, art = { ink -> EntryDemo(v, ink, clock) }) { set(listOf("entry" to v.takeIf { it != "none" })) }
            }, open, "Plays around the island as it opens.")
        }
        "Saved" -> {
            val mixes = remember { Mixes.load(ctx) }
            if (mixes.isEmpty()) Note("Animations you save in the animation builder show up here.")
            else Strip(mixes.map { m ->
                val fields = m.fields()
                val on = m.on(style) == style
                Choice(m.id, m.name, on, caption = true, black = true, art = {
                    LoopingArt(item, SideStyle(), false, night, clock, m.effect) { nc, t, cx, cy, w, h, d ->
                        Motions.apply(nc, m.motion, ((t % 2200L - 150f) / (Motions.ms(m.motion) / m.speed)).coerceIn(0f, 1f), false, cx, cy, w, h, d)
                    }
                }) { set(fields) }
            })
        }
    }
}

/** Moving icons that go with [item]. One picked before stays in the list, so you can see what's chosen. */
private fun movingFor(item: IslandItem, icon: String): List<Pair<String, String>> {
    val all = RelatedIcons.moving(item)
    val now = icon.takeIf { it.startsWith(AnimIcons.PREFIX) }?.removePrefix(AnimIcons.PREFIX)
    return if (now == null || all.any { it.first == now }) all else listOf(now to (AnimIcons.label(now) ?: "Icon")) + all
}

/** An icon in the tile's own ink color. */
@Composable
private fun IconArt(item: IslandItem, variant: String, ink: Color, clock: State<Long>) {
    val moving = variant.startsWith(AnimIcons.PREFIX)
    val spec = remember(variant, ink) {
        previewSpec(item, SideStyle(iconStyle = "plain"), false, true, variant).also { it.color = ink.toArgb() }
    }
    Canvas(Modifier.size(40.dp)) {
        if (moving) clock.value // draws again each frame
        drawSpec(spec, size.width / 2, size.height / 2, 44.dp.toPx())
    }
}

/** A little island playing an entry animation on a loop. */
@Composable
private fun EntryDemo(kind: String, ink: Color, clock: State<Long>) {
    Canvas(Modifier.size(TILE)) {
        val d = density * 0.6f
        val t = clock.value
        val r = android.graphics.RectF(size.width / 2 - 21f * d, size.height / 2 - 9f * d, size.width / 2 + 21f * d, size.height / 2 + 9f * d)
        val q = (t % 1700L) / 1100f
        drawIntoCanvas { if (kind != "none" && q < 1f) EntryArt.draw(it.nativeCanvas, kind, r, 9f * d, ink.toArgb(), q, 1f, d, t) }
        drawRoundRect(Color.Black, Offset(r.left, r.top), Size(r.width(), r.height()), CornerRadius(9f * d))
    }
}

@Composable
private fun Speed(speed: Float, set: (Float) -> Unit) {
    val at = speedSteps.indexOfFirst { abs(it - speed) < 0.01f }.let { if (it < 0) speedSteps.indexOf(1f) else it }
    // Saved when you let go, so one drag is one undo.
    var drag by remember(speed) { mutableStateOf(at.toFloat()) }
    val shown = speedSteps[drag.roundToInt().coerceIn(speedSteps.indices)]
    fun step(by: Int) = set(speedSteps[(at + by).coerceIn(speedSteps.indices)])
    Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 14.dp).height(TILE), verticalAlignment = Alignment.CenterVertically) {
        RoundStep(Icons.Rounded.Remove, "Slower") { step(-1) }
        Slider(
            value = drag, onValueChange = { drag = it }, onValueChangeFinished = { set(shown) },
            valueRange = 0f..speedSteps.lastIndex.toFloat(), steps = speedSteps.size - 2,
            modifier = Modifier.weight(1f).padding(horizontal = 10.dp),
        )
        Text("${if (shown % 1f == 0f) shown.toInt() else shown}×", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.widthIn(min = 48.dp))
        RoundStep(Icons.Rounded.Add, "Faster") { step(1) }
    }
}

@Composable
private fun RoundStep(icon: ImageVector, desc: String, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHighest, modifier = Modifier.size(48.dp)) {
        Box(contentAlignment = Alignment.Center) { Icon(icon, contentDescription = desc) }
    }
}

/** Your own pictures and GIFs. [pick] gets a picture's variant, or null to go back to the usual icon. */
@Composable
private fun Pictures(current: String, pick: (String?) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var ids by remember { mutableStateOf(PicStore.ids()) }
    var adding by remember { mutableStateOf(false) }
    val clock = rememberClock()
    val launcher = rememberLauncherForActivityResult(PickVisualMedia()) { uri ->
        if (uri != null) {
            adding = true
            scope.launch {
                val id = withContext(Dispatchers.IO) { PicStore.add(ctx.applicationContext, uri) }
                ids = PicStore.ids()
                adding = false
                if (id != null) pick(PicStore.PREFIX + id)
                else Toast.makeText(ctx, "That one couldn't be used. Try a different picture, or a GIF under 25 MB.", Toast.LENGTH_LONG).show()
            }
        }
    }
    val add: () -> Unit = { if (!adding) launcher.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) }
    val chosen = current.startsWith(PicStore.PREFIX)
    Strip(
        listOf(
            if (ids.isEmpty()) Choice("add", if (adding) "Adding…" else "+  Add a picture or GIF", false, pick = add)
            else Choice("add", "Add a picture or GIF", false, art = { Icon(Icons.Rounded.Add, contentDescription = null, tint = it) }, pick = add),
        ) + ids.map { id ->
            val v = PicStore.PREFIX + id
            Choice(v, "Your picture", v == current, art = {
                Canvas(Modifier.size(44.dp)) {
                    val now = clock.value
                    PicStore.frame(id, now)?.let { b ->
                        drawIntoCanvas { it.nativeCanvas.drawBitmap(b, null, android.graphics.RectF(0f, 0f, size.width, size.height), null) }
                    }
                }
            }) { pick(v) }
        } + if (chosen) listOf(Choice("delete", "Delete this picture", false, art = { Icon(Icons.Rounded.Delete, contentDescription = null, tint = it) }) {
            pick(null)
            PicStore.delete(current.substringAfter(':'))
            ids = PicStore.ids()
        }) else emptyList(),
    )
}

@Composable
private fun OwnWords(start: String, onClose: () -> Unit, onSave: (String) -> Unit) {
    var said by remember { mutableStateOf(start) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Your own words") },
        text = {
            OutlinedTextField(
                value = said, onValueChange = { said = it.take(24) }, singleLine = true,
                supportingText = { Text("Short words fit best. ${said.length} of 24") }, modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = { TextButton(onClick = { onSave(said.trim()) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } },
    )
}

// ---------------------------------------------------------------- Pieces

@Composable
private fun Missing(what: String, fix: String, onFix: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 14.dp).height(TILE), verticalAlignment = Alignment.CenterVertically) {
        Text(what, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        TextButton(onClick = onFix) { Text(fix, fontWeight = FontWeight.Bold) }
    }
}

@Composable
private fun Pill(text: String, on: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (on) scheme.primary else scheme.surfaceContainerHighest,
        contentColor = if (on) scheme.onPrimary else scheme.onSurface,
        modifier = Modifier.semantics { selected = on },
    ) {
        Box(Modifier.height(40.dp).padding(horizontal = 18.dp), contentAlignment = Alignment.Center) {
            Text(text, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
    }
}

@Composable
private fun Note(text: String) {
    Box(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 14.dp).height(TILE), contentAlignment = Alignment.CenterStart) {
        Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** One row, or everything in a grid with an optional [note] under it. */
@Composable
private fun Options(all: List<Choice>, open: Boolean, note: String? = null) {
    if (!open) return Strip(all)
    LazyVerticalGrid(
        columns = GridCells.Adaptive(if (all.any { it.caption }) 72.dp else TILE),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        if (note != null) item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
            Text(note, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 6.dp))
        }
        items(all, key = { it.key }) { c -> Box(contentAlignment = Alignment.TopCenter) { Tile(c) } }
    }
}

@Composable
private fun Strip(all: List<Choice>) {
    // Opens with what's picked in view.
    val at = remember { (all.indexOfFirst { it.on } - 2).coerceAtLeast(0) }
    LazyRow(
        state = rememberLazyListState(at),
        contentPadding = PaddingValues(horizontal = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth().padding(top = 14.dp),
    ) { items(all, key = { it.key }) { Tile(it) } }
}

@Composable
private fun Tile(c: Choice) {
    val scheme = MaterialTheme.colorScheme
    val corner: Dp by animateDpAsState(if (c.on) 31.dp else 20.dp, spring(0.55f, 600f), label = "tile")
    val ink = if (c.black) Color.White else if (c.on) scheme.onPrimary else scheme.onSurface
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(
            onClick = c.pick,
            shape = RoundedCornerShape(corner.coerceAtLeast(0.dp)),
            color = if (c.black) Color.Black else if (c.on) scheme.primary else scheme.surfaceContainerHighest,
            contentColor = ink,
            border = if (c.black && c.on) BorderStroke(3.dp, scheme.primary) else null,
            modifier = Modifier.height(TILE).then(if (c.art != null) Modifier.width(TILE) else Modifier.widthIn(min = TILE))
                .semantics {
                    selected = c.on
                    if (c.art != null) contentDescription = c.name
                },
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (c.art != null) c.art.invoke(ink)
                else Text(
                    c.name, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, fontFamily = c.face, maxLines = 1,
                    modifier = Modifier.padding(horizontal = if (c.key == "none") 12.dp else 18.dp),
                )
            }
        }
        if (c.caption) Text(
            c.name, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
            color = if (c.on) scheme.primary else scheme.onSurfaceVariant, fontWeight = if (c.on) FontWeight.Bold else FontWeight.Medium,
            modifier = Modifier.padding(top = 6.dp).widthIn(max = 72.dp),
        )
    }
}
