@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.emill21.nesos

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.sin

// ================================================================ Home tab

@Composable
fun HomeTab(pad: PaddingValues, resumeTick: Int, open: (Page) -> Unit, goTab: (Tab) -> Unit) {
    val ctx = LocalContext.current
    val a11y = remember(resumeTick) { accessibilityOn(ctx) }
    val notif = remember(resumeTick) { notificationsOn(ctx) }
    val greeting = remember {
        when (java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)) {
            in 5..11 -> "Good morning"
            in 12..16 -> "Good afternoon"
            in 17..21 -> "Good evening"
            else -> "Hello, night owl"
        }
    }
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(pad)
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(top = 14.dp, start = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(greeting, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Nesos", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
            }
            Surface(onClick = { goTab(Tab.SETTINGS) }, shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.size(48.dp)) {
                Box(contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Search, contentDescription = "Search settings") }
            }
        }

        if (!a11y || !notif) SetupBanner(a11y, notif) { open(Page.ABOUT) }

        NowCard()

        ShowsList(open)

        TabLabel("Try it")
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TryChip("Notification", Icons.Rounded.Notifications, a11y) { IslandService.instance?.demoNotification() }
            TryChip("Charging", Icons.Rounded.BatteryChargingFull, a11y) { IslandService.instance?.demoCharging() }
            TryChip("Timer", Icons.Rounded.Timer, a11y) { IslandService.instance?.demoTimer() }
            TryChip("Silent", Icons.Rounded.NotificationsOff, a11y) { IslandService.instance?.demoSilent() }
            TryChip("Quick note", Icons.Rounded.Edit, true) {
                try {
                    ctx.startActivity(android.content.Intent(ctx, NoteActivity::class.java).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                } catch (_: Exception) {
                }
            }
        }

        Spacer(Modifier.height(16.dp))
    }
}

/** What's on the island right now: the song with its controls, or whatever else is showing, plus the main switch. */
@Composable
private fun NowCard() {
    val ctx = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    var on by remember { mutableStateOf(Prefs.bool(ctx, Prefs.ENABLED)) }
    var media by remember { mutableStateOf(IslandService.instance?.currentMedia()) }
    var snap by remember { mutableStateOf(IslandService.instance?.snapshot()) }
    var pos by remember { mutableStateOf(0L) }
    LaunchedEffect(Unit) {
        while (true) {
            media = IslandService.instance?.currentMedia()
            snap = IslandService.instance?.snapshot()
            pos = media?.currentPosition() ?: 0L
            delay(500)
        }
    }
    Surface(shape = RoundedCornerShape(34.dp), color = scheme.primaryContainer, contentColor = scheme.onPrimaryContainer, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            val m = media
            if (m != null) {
                val ctl = IslandService.instance?.mediaControls()
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    val cookie = remember { GlyphShape("cookie") }
                    Box(Modifier.size(78.dp).background(scheme.primary, cookie), contentAlignment = Alignment.Center) {
                        val art = m.art ?: m.appIcon
                        if (art != null) {
                            androidx.compose.foundation.Image(
                                art.asImageBitmap(), contentDescription = null,
                                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                                modifier = Modifier.size(70.dp).clip(cookie),
                            )
                        } else {
                            Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = scheme.onPrimary, modifier = Modifier.size(34.dp))
                        }
                    }
                    Column(Modifier.weight(1f)) {
                        Text(if (m.playing) "On your island now" else "Paused", style = MaterialTheme.typography.labelLarge, color = scheme.onPrimaryContainer.copy(alpha = 0.8f))
                        Text(m.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (m.artist.isNotBlank()) Text(m.artist, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (m.duration > 0) {
                    WavyProgress(
                        pos.toFloat() / m.duration, m.playing, scheme.primary, scheme.primary.copy(alpha = 0.3f),
                        onSeek = { f ->
                            pos = (m.duration * f).toLong()
                            ctl?.seekTo(pos)
                        },
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CardButton(Icons.Rounded.SkipPrevious, "Previous", false, Modifier.weight(1f)) { ctl?.previous() }
                    CardButton(if (m.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (m.playing) "Pause" else "Play", true, Modifier.weight(1.7f), m.playing) { ctl?.playPause() }
                    CardButton(Icons.Rounded.SkipNext, "Next", false, Modifier.weight(1f)) { ctl?.next() }
                }
            }
            // Anything else that's live, then the island's main switch.
            val s = snap
            val also = ArrayList<String>()
            s?.live?.let { also.addAll(it) }
            if (s != null && s.battery >= 0) also.add("Battery ${s.battery}%" + if (s.charging) ", charging" else "")
            s?.weather?.let { also.add(it) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(if (on) "Island is on" else "Island is off", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        when {
                            !on -> "Turn it on to bring it back"
                            s == null -> "It still needs its accessibility service"
                            also.isEmpty() -> "Nothing else is showing"
                            else -> also.joinToString(" · ")
                        },
                        style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                }
                CheckSwitch(checked = on, onCheckedChange = {
                    on = it
                    Prefs.setBool(ctx, Prefs.ENABLED, it)
                })
            }
        }
    }
}

/** A chunky player button. The main one squares off while music plays and rounds out when paused. */
@Composable
private fun CardButton(icon: ImageVector, label: String, main: Boolean, modifier: Modifier, square: Boolean = false, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val r by animateFloatAsState(if (square) 18f else 29f, spring(dampingRatio = 0.6f, stiffness = 500f), label = "corner")
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(r.dp),
        color = if (main) scheme.primary else scheme.primary.copy(alpha = 0.18f),
        contentColor = if (main) scheme.onPrimary else scheme.onPrimaryContainer,
        modifier = modifier.height(58.dp),
    ) {
        Box(contentAlignment = Alignment.Center) { Icon(icon, contentDescription = label, modifier = Modifier.size(if (main) 28.dp else 24.dp)) }
    }
}

private class ShowsItem(val title: String, val subtitle: String, val icon: ImageVector, val keys: List<String>, val page: Page)

/** The main things the island can show, each with its switch. Tap a row for its settings. */
@Composable
private fun ShowsList(open: (Page) -> Unit) {
    val ctx = LocalContext.current
    val rows = remember {
        val charge = when (Prefs.str(ctx, Prefs.CHARGE_ANIM)) {
            "glow" -> "edge glow animation"
            "rings" -> "rings animation"
            "sparks" -> "sparks animation"
            "fill" -> "fill up animation"
            else -> "sweep animation"
        }
        listOf(
            ShowsItem("Notifications", if (Prefs.bool(ctx, Prefs.APP_GLOW)) "Glow in app colors" else "Drop down from the camera", Icons.Rounded.Notifications, listOf(Prefs.NOTIFICATIONS), Page.NOTIFICATIONS),
            ShowsItem("Music", "Pill and player", Icons.Rounded.MusicNote, listOf(Prefs.MEDIA), Page.MUSIC),
            ShowsItem(Page.LIVE.title, Page.LIVE.subtitle, Page.LIVE.icon, emptyList(), Page.LIVE),
            ShowsItem(Page.ALERTS.title, Page.ALERTS.subtitle, Page.ALERTS.icon, emptyList(), Page.ALERTS),
            ShowsItem(Page.BATTERY.title, if (Prefs.bool(ctx, Prefs.CHARGE_SWEEP)) "Charging pill, $charge" else "Charging pill", Page.BATTERY.icon, listOf(Prefs.CHARGE_PILL), Page.BATTERY),
            ShowsItem(Page.WEATHER.title, Page.WEATHER.subtitle, Page.WEATHER.icon, listOf(Prefs.WEATHER_ON), Page.WEATHER),
        )
    }
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
            "What it shows", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 8.dp, bottom = 5.dp),
        )
        rows.forEachIndexed { i, r ->
            SegRow(i, rows.size, r.icon, r.title, r.subtitle, i, { open(r.page) }) {
                if (r.keys.isNotEmpty()) {
                    var checked by remember { mutableStateOf(r.keys.any { Prefs.bool(ctx, it) }) }
                    CheckSwitch(checked = checked, onCheckedChange = { v ->
                        checked = v
                        r.keys.forEach { Prefs.setBool(ctx, it, v) }
                    })
                } else {
                    Icon(
                        Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** The Customise tab: the island's look, player style and skin, then the detailed pages. */
@Composable
fun CustomiseTab(pad: PaddingValues, open: (Page) -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(pad)
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(Modifier.padding(top = 14.dp, start = 6.dp)) {
            Text("Customize", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
            Text(
                "The island stays OLED black so it melts into the camera. Everything around it is yours to change.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        TabLabel("Music player style")
        StylePicker()
        TabLabel("Island skin")
        SkinPicker()
        TabLabel("Fine-tune")
        FeatureGrid(islandPages, open)
        Spacer(Modifier.height(16.dp))
    }
}

/** Two columns of tonal tiles, one per page. [extra] adds one more tile at the end. */
@Composable
fun FeatureGrid(pages: List<Page>, open: (Page) -> Unit, extra: (@Composable androidx.compose.foundation.layout.RowScope.() -> Unit)? = null) {
    val items = ArrayList<Any>(pages)
    if (extra != null) items.add("extra")
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items.chunked(2).forEach { row ->
            Row(Modifier.height(androidx.compose.foundation.layout.IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { item ->
                    if (item is Page) {
                        FeatureTile(item.title, item.subtitle, item.icon, Modifier.weight(1f), pages.indexOf(item)) { open(item) }
                    } else {
                        extra?.invoke(this)
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
fun FeatureTile(title: String, subtitle: String, icon: ImageVector, modifier: Modifier, badge: Int = 0, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(26.dp),
        color = scheme.surfaceContainerHigh,
        modifier = modifier
            .fillMaxHeight()
            .heightIn(min = 128.dp),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(Modifier.padding(bottom = 10.dp)) { ShapedIcon(icon, badge) }
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
        }
    }
}

@Composable
fun TabLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(start = 4.dp, bottom = 0.dp),
    )
}

@Composable
private fun SetupBanner(a11y: Boolean, notif: Boolean, onFix: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.onErrorContainer)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Finish setting up", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onErrorContainer, fontWeight = FontWeight.Bold)
                Text(
                    if (!a11y) "The island needs its accessibility service." else "Notification access lets it show alerts and music.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
            Button(onClick = onFix) { Text("Fix") }
        }
    }
}

/** Pick one of the five music player designs, with little drawings of each. */
@Composable
private fun StylePicker() {
    val ctx = LocalContext.current
    var sel by remember { mutableStateOf(Prefs.str(ctx, Prefs.PLAYER_STYLE)) }
    val styles = listOf("classic" to "Classic", "lyrics" to "Lyrics", "waveform" to "Waveform", "glass" to "Glass", "carousel" to "Carousel")
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        styles.forEach { (id, name) ->
            val on = sel == id
            val border by animateColorAsState(if (on) MaterialTheme.colorScheme.primary else Color.Transparent, tween(200), label = "b")
            Column(
                Modifier
                    .width(118.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .border(BorderStroke(2.5.dp, border), RoundedCornerShape(22.dp))
                    .clickable {
                        sel = id
                        Prefs.setStr(ctx, Prefs.PLAYER_STYLE, id)
                    }
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Canvas(Modifier.fillMaxWidth().height(132.dp).clip(RoundedCornerShape(16.dp))) { drawStyleThumb(id) }
                Spacer(Modifier.height(8.dp))
                Text(name, style = MaterialTheme.typography.labelLarge, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium)
            }
        }
    }
}

private fun DrawScope.drawStyleThumb(id: String) {
    val w = size.width
    val h = size.height
    drawRect(Color.Black)
    val white = Color.White
    val dim = Color.White.copy(alpha = 0.25f)
    fun bar(y: Float, frac: Float, col: Color = white) {
        drawRoundRect(dim, Offset(w * 0.1f, y), Size(w * 0.8f, 4f), CornerRadius(2f))
        drawRoundRect(col, Offset(w * 0.1f, y), Size(w * 0.8f * frac, 4f), CornerRadius(2f))
    }
    fun play(cx: Float, cy: Float, r: Float, bg: Color = white) = drawCircle(bg, r, Offset(cx, cy))
    when (id) {
        "lyrics" -> {
            drawRect(Brush.linearGradient(listOf(Color(0xFF7E22CE), Color(0xFF1E3A8A)), Offset.Zero, Offset(w, h)))
            for (i in 0..3) {
                val lw = if (i == 1) 0.85f else 0.65f - i * 0.05f
                drawRoundRect(white.copy(alpha = if (i == 1) 1f else 0.45f), Offset(w * 0.1f, h * (0.22f + i * 0.13f)), Size(w * lw, if (i == 1) 9f else 6f), CornerRadius(4f))
            }
            bar(h * 0.76f, 0.55f)
            play(w / 2, h * 0.88f, 9f)
        }
        "waveform" -> {
            drawRoundRect(Color(0xFF22C55E), Offset(w * 0.1f, h * 0.1f), Size(w * 0.22f, w * 0.22f), CornerRadius(8f))
            for (i in 0 until 20) {
                val bh = (0.3f + 0.7f * kotlin.math.abs(sin(i * 1.7f))) * h * 0.2f
                val x = w * 0.1f + i * (w * 0.8f / 20)
                drawRoundRect(if (i < 10) Color(0xFFA3E635) else dim, Offset(x, h * 0.5f - bh / 2), Size(w * 0.8f / 20 - 2f, bh), CornerRadius(2f))
            }
            drawRoundRect(Color(0xFFA3E635), Offset(w / 2 - 12f, h * 0.72f), Size(24f, 24f), CornerRadius(8f))
        }
        "glass" -> {
            drawRect(Color(0xFF0F1A2E))
            drawRoundRect(white.copy(alpha = 0.1f), Offset(w * 0.08f, h * 0.08f), Size(w * 0.84f, h * 0.42f), CornerRadius(14f))
            drawRoundRect(white.copy(alpha = 0.1f), Offset(w * 0.08f, h * 0.55f), Size(w * 0.4f, h * 0.37f), CornerRadius(14f))
            drawRoundRect(Color(0xFFFBBF24), Offset(w * 0.52f, h * 0.55f), Size(w * 0.4f, h * 0.17f), CornerRadius(10f))
            drawRoundRect(white.copy(alpha = 0.1f), Offset(w * 0.52f, h * 0.75f), Size(w * 0.18f, h * 0.17f), CornerRadius(10f))
            drawRoundRect(white.copy(alpha = 0.1f), Offset(w * 0.74f, h * 0.75f), Size(w * 0.18f, h * 0.17f), CornerRadius(10f))
            play(w / 2, h * 0.37f, 8f)
        }
        "carousel" -> {
            drawRoundRect(Color(0xFF38BDF8), Offset(w * 0.08f, h * 0.3f), Size(w * 0.45f, w * 0.45f), CornerRadius(10f))
            drawRoundRect(Color(0xFFF472B6), Offset(w * 0.58f, h * 0.38f), Size(w * 0.3f, w * 0.3f), CornerRadius(8f))
            drawRoundRect(Color(0xFFFB923C).copy(alpha = 0.7f), Offset(w * 0.92f, h * 0.38f), Size(w * 0.3f, w * 0.3f), CornerRadius(8f))
            drawRoundRect(white, Offset(w * 0.08f, h * 0.1f), Size(w * 0.5f, 7f), CornerRadius(3f))
            play(w * 0.84f, h * 0.15f, 9f)
        }
        else -> {
            drawRoundRect(Color(0xFFF472B6), Offset(w * 0.1f, h * 0.1f), Size(w * 0.26f, w * 0.26f), CornerRadius(8f))
            drawRoundRect(white, Offset(w * 0.42f, h * 0.13f), Size(w * 0.4f, 6f), CornerRadius(3f))
            drawRoundRect(dim, Offset(w * 0.42f, h * 0.22f), Size(w * 0.3f, 5f), CornerRadius(3f))
            bar(h * 0.5f, 0.4f)
            play(w / 2, h * 0.7f, 10f)
            bar(h * 0.88f, 0.6f)
        }
    }
}

/** Little pills showing each island skin. */
@Composable
private fun SkinPicker() {
    val ctx = LocalContext.current
    var sel by remember { mutableStateOf(Prefs.str(ctx, Prefs.SKIN)) }
    val inf = rememberInfiniteTransition(label = "skin")
    val spin by inf.animateFloat(0f, 360f, infiniteRepeatable(tween(4000, easing = LinearEasing)), label = "s")
    val skins = listOf("classic" to "Classic", "neon" to "Neon", "glass" to "Glass", "rainbow" to "Rainbow")
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        skins.forEach { (id, name) ->
            val on = sel == id
            Column(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(20.dp))
                    .border(BorderStroke(2.dp, if (on) MaterialTheme.colorScheme.primary else Color.Transparent), RoundedCornerShape(20.dp))
                    .clickable {
                        sel = id
                        Prefs.setStr(ctx, Prefs.SKIN, id)
                    }
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Canvas(Modifier.size(width = 62.dp, height = 22.dp)) {
                    val r = CornerRadius(size.height / 2)
                    when (id) {
                        "glass" -> {
                            drawRoundRect(Color(0xFF2A2A34), cornerRadius = r)
                            drawRoundRect(Color.White.copy(alpha = 0.35f), cornerRadius = r, style = Stroke(1.5f))
                        }
                        "neon" -> {
                            drawRoundRect(Color.Black, cornerRadius = r)
                            drawRoundRect(Color(0xFFA78BFA), cornerRadius = r, style = Stroke(4f))
                        }
                        "rainbow" -> {
                            drawRoundRect(Color.Black, cornerRadius = r)
                            rotateBrush(spin) { brush -> drawRoundRect(brush, cornerRadius = r, style = Stroke(4f)) }
                        }
                        else -> drawRoundRect(Color.Black, cornerRadius = r)
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(name, style = MaterialTheme.typography.labelMedium, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium)
            }
        }
    }
}

private inline fun DrawScope.rotateBrush(angle: Float, block: (Brush) -> Unit) {
    val colors = listOf(Color(0xFFFF5E5E), Color(0xFFFFC75E), Color(0xFF5EFF8B), Color(0xFF5EC8FF), Color(0xFFB45EFF), Color(0xFFFF5E5E))
    val shift = angle / 360f
    val rolled = colors.indices.map { colors[(it + (shift * 5).toInt()) % colors.size] }
    block(Brush.sweepGradient(rolled, Offset(size.width / 2, size.height / 2)))
}

@Composable
private fun TryChip(label: String, icon: ImageVector, enabled: Boolean, onClick: () -> Unit) {
    AssistChip(
        onClick = onClick,
        enabled = enabled,
        label = { Text(label) },
        leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(AssistChipDefaults.IconSize)) },
        shape = RoundedCornerShape(14.dp),
    )
}

// ================================================================ Group tabs with search

data class SearchItem(val title: String, val words: String, val page: Page)

val searchIndex = listOf(
    SearchItem("Island color", "black graphite midnight", Page.APPEARANCE),
    SearchItem("Island skin", "neon glass rainbow classic theme", Page.APPEARANCE),
    SearchItem("Accent color", "purple blue green pink orange", Page.APPEARANCE),
    SearchItem("Outline", "edge border", Page.APPEARANCE),
    SearchItem("Glow", "light", Page.APPEARANCE),
    SearchItem("Two things at once", "split bubble timer music both", Page.LAYOUT),
    SearchItem("Drop below the status bar", "cards drop", Page.LAYOUT),
    SearchItem("Corners", "corner radius round square shape", Page.APPEARANCE),
    SearchItem("Resting island shows", "battery ring time weather idle", Page.RESTING),
    SearchItem("Island pet", "cat bunny blob ghost pet", Page.RESTING),
    SearchItem("Quick toggles", "swipe down drawer flashlight wifi", Page.RESTING),
    SearchItem("Hide when idle", "hide resting", Page.RESTING),
    SearchItem("Charging animation", "sweep glow rings sparks fill", Page.BATTERY),
    SearchItem("Music pill gestures", "tap long press swipe skip", Page.MUSIC),
    SearchItem("Screen time nudge", "screen time apps minutes", Page.BEHAVIOUR),
    SearchItem("Font and text size", "typeface text", Page.APPEARANCE),
    SearchItem("Card shadow", "shadow", Page.APPEARANCE),
    SearchItem("Width and height", "size bigger smaller", Page.LAYOUT),
    SearchItem("Move the island", "position offset camera align", Page.LAYOUT),
    SearchItem("Stay clear of status bar icons", "overlap icons gap", Page.LAYOUT),
    SearchItem("Music pill width", "music size", Page.LAYOUT),
    SearchItem("Animation style", "smooth bouncy jelly snappy gentle", Page.ANIMATION),
    SearchItem("Animation speed", "fast slow", Page.ANIMATION),
    SearchItem("Effects", "ripple squish wiggle sweep unlock", Page.ANIMATION),
    SearchItem("Music player style", "lyrics waveform glass carousel classic design", Page.MUSIC),
    SearchItem("Dance to the music", "waveform audio beat reactive", Page.MUSIC),
    SearchItem("Synced lyrics", "lyrics words", Page.MUSIC),
    SearchItem("Sleep timer", "music sleep", Page.MUSIC),
    SearchItem("Up next queue", "queue songs", Page.MUSIC),
    SearchItem("Output switcher", "earbuds speaker bluetooth", Page.MUSIC),
    SearchItem("Notifications", "pop up messages alerts", Page.NOTIFICATIONS),
    SearchItem("Hidden apps", "block exclude", Page.NOTIFICATIONS),
    SearchItem("Do Not Disturb", "dnd quiet", Page.NOTIFICATIONS),
    SearchItem("Hide content when locked", "privacy lock screen", Page.NOTIFICATIONS),
    SearchItem("Timers and stopwatches", "clock countdown", Page.LIVE),
    SearchItem("Maps directions", "navigation turn", Page.LIVE),
    SearchItem("Phone calls", "call answer hang up", Page.LIVE),
    SearchItem("Screen recording", "record", Page.LIVE),
    SearchItem("Custom countdown", "countdown shift trip date", Page.LIVE),
    SearchItem("Android's timer chip", "chip live updates", Page.LIVE),
    SearchItem("Charging details", "watts temperature voltage health", Page.BATTERY),
    SearchItem("Low battery warning", "battery low", Page.BATTERY),
    SearchItem("Weather", "rain temperature forecast", Page.WEATHER),
    SearchItem("Wi-Fi and hotspot", "wifi network tethering", Page.ALERTS),
    SearchItem("VPN", "vpn private network", Page.ALERTS),
    SearchItem("Headphones and Bluetooth", "earbuds bluetooth devices headset", Page.ALERTS),
    SearchItem("Airplane mode and location", "flight gps location", Page.ALERTS),
    SearchItem("Battery Saver", "power saving", Page.ALERTS),
    SearchItem("Dark theme, brightness, rotation", "display theme auto rotate adaptive", Page.ALERTS),
    SearchItem("USB device", "usb drive flash", Page.ALERTS),
    SearchItem("Unlock animation", "unlock padlock", Page.ALERTS),
    SearchItem("Ring mode", "silent vibrate sound", Page.ALERTS),
    SearchItem("Flashlight pill", "torch light", Page.LIVE),
    SearchItem("Volume pill", "volume loud", Page.LIVE),
    SearchItem("Network speed", "speed internet download upload data", Page.LIVE),
    SearchItem("Voice note recording", "voice record mic capsule notes", Page.LIVE),
    SearchItem("Camera and mic dots", "privacy indicator", Page.PHONE),
    SearchItem("When to hide", "landscape fullscreen lock shade apps", Page.BEHAVIOUR),
    SearchItem("Haptics", "vibration feel", Page.BEHAVIOUR),
    SearchItem("Gestures", "double tap long press swipe", Page.GESTURES),
    SearchItem("App theme", "dark light colors", Page.ABOUT),
    SearchItem("Permissions", "setup accessibility notification access", Page.ABOUT),
    SearchItem("Reset", "defaults", Page.ABOUT),
)

@Composable
fun GroupTab(pad: PaddingValues, title: String, subtitle: String, groups: List<Pair<String, List<Page>>>, open: (Page) -> Unit) {
    var query by remember { mutableStateOf("") }
    val q = query.trim().lowercase()
    val results = if (q.isEmpty()) emptyList() else searchIndex.filter {
        it.title.lowercase().contains(q) || it.words.contains(q) || it.page.title.lowercase().contains(q)
    }
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(pad)
            .padding(horizontal = 18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(Modifier.padding(top = 14.dp, start = 4.dp)) {
            Text(title, style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
            Text(subtitle, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Search every setting") },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            trailingIcon = {
                if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Rounded.Close, contentDescription = "Clear") }
            },
            singleLine = true,
            shape = RoundedCornerShape(28.dp),
            modifier = Modifier.fillMaxWidth(),
        )
        if (q.isNotEmpty()) {
            if (results.isEmpty()) {
                Text("Nothing matches \"$query\".", color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    results.forEachIndexed { i, r ->
                        SegRow(i, results.size, r.page.icon, r.title, "In ${r.page.title}", r.page.ordinal, { open(r.page) })
                    }
                }
            }
        } else {
            // Grouped list: one rounded block per group, a row per page.
            groups.forEach { (label, pages) ->
                TabLabel(label)
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    pages.forEachIndexed { i, p ->
                        SegRow(i, pages.size, p.icon, p.title, p.subtitle, p.ordinal, { open(p) })
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

// ================================================================ First-run welcome

@Composable
fun Onboarding(resumeTick: Int, onDone: () -> Unit) {
    val ctx = LocalContext.current
    var step by remember { mutableIntStateOf(0) }
    val a11y = remember(resumeTick) { accessibilityOn(ctx) }
    val notif = remember(resumeTick) { notificationsOn(ctx) }
    val scheme = MaterialTheme.colorScheme
    Column(
        Modifier
            .fillMaxSize()
            .background(scheme.surface)
            .statusBarsPadding()
            .padding(24.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            for (i in 0..3) {
                val w by animateFloatAsState(if (i == step) 28f else 8f, spring(dampingRatio = 0.7f), label = "dot")
                Box(
                    Modifier
                        .padding(end = 6.dp)
                        .size(width = w.dp, height = 8.dp)
                        .background(if (i <= step) scheme.primary else scheme.surfaceContainerHighest, RoundedCornerShape(4.dp))
                )
            }
            Spacer(Modifier.weight(1f))
            if (step < 3) TextButton(onClick = onDone) { Text("Skip") }
        }
        Spacer(Modifier.height(24.dp))
        Box(Modifier.weight(1f)) {
            when (step) {
                0 -> WelcomeStep("Meet Nesos", "A Dynamic Island for your phone. It wraps around your camera and comes alive with music, timers, calls, charging and notifications.")
                1 -> PermissionStep(
                    "Let it draw the island",
                    "Android only lets accessibility services draw over the status bar. Find Nesos under Accessibility → Downloaded apps and switch it on.",
                    a11y,
                ) {
                    ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                }
                2 -> PermissionStep(
                    "Show music and alerts",
                    "Notification access lets the island show what's playing, timers, calls and your notifications.",
                    notif,
                ) {
                    ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                }
                else -> Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                    Text("Make it yours", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
                    Text("Pick a music player and a skin. You can change everything later.", style = MaterialTheme.typography.bodyLarge, color = scheme.onSurfaceVariant)
                    StylePicker()
                    SkinPicker()
                }
            }
        }
        if (step in 1..2) {
            Text(
                "Switch greyed out? Open App info, tap ⋮, choose \"Allow restricted settings\", then try again.",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 12.dp),
            )
        }
        Button(
            onClick = { if (step < 3) step++ else onDone() },
            modifier = Modifier.fillMaxWidth().height(56.dp),
            shape = RoundedCornerShape(28.dp),
        ) { Text(if (step < 3) "Continue" else "Start using Nesos", style = MaterialTheme.typography.titleMedium) }
    }
}

@Composable
private fun WelcomeStep(title: String, body: String) {
    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        PhoneMock(250)
        Text(title, style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.Bold)
        Text(body, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun PermissionStep(title: String, body: String, granted: Boolean, open: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Text(title, style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
        Text(body, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                if (granted) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = Color(0xFF34C759), modifier = Modifier.size(28.dp))
                    Spacer(Modifier.width(12.dp))
                    Text("Done", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                } else {
                    Text("Not on yet", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    Button(onClick = open) { Text("Open settings") }
                }
            }
        }
    }
}

/** The top of a phone: a drifting wallpaper, a status bar and the island demo. */
@Composable
fun PhoneMock(height: Int = 190) {
    val scheme = MaterialTheme.colorScheme
    val inf = rememberInfiniteTransition(label = "wall")
    val drift by inf.animateFloat(0f, 1f, infiniteRepeatable(tween(9000, easing = LinearEasing), RepeatMode.Reverse), label = "d")
    val measurer = rememberTextMeasurer()
    val clock = remember {
        val cal = java.util.Calendar.getInstance()
        val h = cal.get(java.util.Calendar.HOUR).let { if (it == 0) 12 else it }
        "%d:%02d".format(h, cal.get(java.util.Calendar.MINUTE))
    }
    Box(
        Modifier
            .fillMaxWidth()
            .height(height.dp)
            .clip(RoundedCornerShape(24.dp)),
        contentAlignment = Alignment.TopCenter,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            drawRect(Color(0xFF0C0A14))
            val r = size.maxDimension * 0.7f
            drawCircle(
                Brush.radialGradient(listOf(scheme.primary.copy(alpha = 0.65f), Color.Transparent), Offset(size.width * (0.15f + 0.3f * drift), size.height * 1.0f), r),
                r, Offset(size.width * (0.15f + 0.3f * drift), size.height * 1.0f),
            )
            drawCircle(
                Brush.radialGradient(listOf(scheme.tertiary.copy(alpha = 0.55f), Color.Transparent), Offset(size.width * (0.95f - 0.3f * drift), size.height * 0.7f), r * 0.8f),
                r * 0.8f, Offset(size.width * (0.95f - 0.3f * drift), size.height * 0.7f),
            )
            // Status bar: clock on the left, Wi-Fi and battery on the right.
            val cy = 31.dp.toPx()
            val t = measurer.measure(clock, TextStyle(color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold))
            drawText(t, topLeft = Offset(18.dp.toPx(), cy - t.size.height / 2))
            val bw = 22.dp.toPx()
            val bh = 11.dp.toPx()
            val bx = size.width - 18.dp.toPx() - bw
            drawRoundRect(Color.White.copy(alpha = 0.5f), Offset(bx, cy - bh / 2), Size(bw, bh), CornerRadius(3.dp.toPx()), style = androidx.compose.ui.graphics.drawscope.Stroke(1.2.dp.toPx()))
            drawRoundRect(Color.White, Offset(bx + 2.dp.toPx(), cy - bh / 2 + 2.dp.toPx()), Size((bw - 4.dp.toPx()) * 0.8f, bh - 4.dp.toPx()), CornerRadius(1.5.dp.toPx()))
            val wx = bx - 14.dp.toPx()
            for (i in 1..3) {
                val rr = 3.5.dp.toPx() * i
                drawArc(
                    Color.White, 225f, 90f, false, Offset(wx - rr, cy + 4.dp.toPx() - rr), Size(rr * 2, rr * 2),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(1.6.dp.toPx()),
                )
            }
        }
        IslandPreview()
    }
}

/** A little looping demo of the island, drawn with Compose. */
@Composable
private fun IslandPreview() {
    var state by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(2300)
            state = (state + 1) % 5
        }
    }
    // 0 idle, 1 music, 2 charging, 3 notification, 4 timer
    val targetW = when (state) { 0 -> 104f; 1 -> 176f; 2 -> 200f; 3 -> 300f; else -> 176f }
    val targetH = when (state) { 3 -> 82f; else -> 34f }
    val springSpec = spring<Float>(dampingRatio = 0.78f, stiffness = Spring.StiffnessLow)
    val w by animateFloatAsState(targetW, springSpec, label = "w")
    val h by animateFloatAsState(targetH, springSpec, label = "h")
    val shown = remember { mutableIntStateOf(0) }
    val fadeAnim = remember { Animatable(1f) }
    LaunchedEffect(state) {
        fadeAnim.animateTo(0f, tween(140))
        shown.intValue = state
        delay(120)
        fadeAnim.animateTo(1f, tween(320))
    }
    val fade = fadeAnim.value

    val inf = rememberInfiniteTransition(label = "loop")
    val time by inf.animateFloat(0f, 1000f, infiniteRepeatable(tween(1_000_000, easing = LinearEasing), RepeatMode.Restart), label = "t")
    val measurer = rememberTextMeasurer()

    Box(Modifier.fillMaxWidth().height(110.dp), contentAlignment = Alignment.TopCenter) {
        Canvas(Modifier.fillMaxSize()) {
            val wPx = w.dp.toPx()
            val hPx = h.dp.toPx()
            val left = (size.width - wPx) / 2
            val top = 14.dp.toPx()
            val r = minOf(hPx / 2, 28.dp.toPx())
            drawRoundRect(Color.Black, Offset(left, top), Size(wPx, hPx), CornerRadius(r, r))
            // Camera dot.
            drawCircle(Color(0xFF1E1E28), 6.dp.toPx(), Offset(size.width / 2, top + 17.dp.toPx()))

            val a = fade
            val clip = Path().apply {
                addRoundRect(androidx.compose.ui.geometry.RoundRect(left, top, left + wPx, top + hPx, CornerRadius(r, r)))
            }
            clipPath(clip) {
                val s = shown.intValue
                val cy = top + 17.dp.toPx()
                when (s) {
                    1 -> {
                        drawRoundRect(
                            Brush.linearGradient(listOf(Color(0xFFFF8A65), Color(0xFF7C4DFF))),
                            Offset(left + 6.dp.toPx(), cy - 12.dp.toPx()), Size(24.dp.toPx(), 24.dp.toPx()),
                            CornerRadius(7.dp.toPx()), alpha = a,
                        )
                        bars(left + wPx - 10.dp.toPx(), cy, time, Color(0xFFB9A8FF), a)
                    }
                    2 -> {
                        bolt(left + 14.dp.toPx(), cy, Color(0xFF34C759), a)
                        val t = measurer.measure("82%", TextStyle(color = Color(0xFF34C759), fontSize = 13.sp, fontWeight = FontWeight.Bold))
                        drawText(t, topLeft = Offset(left + wPx - 14.dp.toPx() - t.size.width, cy - t.size.height / 2), alpha = a)
                    }
                    3 -> {
                        drawCircle(Color(0xFF4CAF50), 20.dp.toPx(), Offset(left + 34.dp.toPx(), top + 48.dp.toPx()), alpha = a)
                        val t1 = measurer.measure("Alex", TextStyle(color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold))
                        val t2 = measurer.measure("On my way, see you soon", TextStyle(color = Color(0xFFB8B8BE), fontSize = 13.sp))
                        drawText(t1, topLeft = Offset(left + 64.dp.toPx(), top + 34.dp.toPx()), alpha = a)
                        drawText(t2, topLeft = Offset(left + 64.dp.toPx(), top + 52.dp.toPx()), alpha = a)
                    }
                    4 -> {
                        drawCircle(Color(0xFFFF9F0A), 11.dp.toPx(), Offset(left + 18.dp.toPx(), cy), alpha = a)
                        val secs = 299 - (time.toInt() % 300)
                        val t = measurer.measure(
                            "%d:%02d".format(secs / 60, secs % 60),
                            TextStyle(color = Color(0xFFFF9F0A), fontSize = 13.sp, fontWeight = FontWeight.Bold),
                        )
                        drawText(t, topLeft = Offset(left + wPx - 14.dp.toPx() - t.size.width, cy - t.size.height / 2), alpha = a)
                    }
                }
            }
        }
    }
}

private fun DrawScope.bars(right: Float, cy: Float, time: Float, color: Color, a: Float) {
    val bw = 3.dp.toPx()
    val gap = 2.5.dp.toPx()
    for (i in 0 until 4) {
        val v = 0.5f + 0.25f * sin(time * (5.1f + i * 1.7f) + i) + 0.25f * sin(time * (8.3f - i) + i * 2f)
        val bh = maxOf(3.dp.toPx(), 18.dp.toPx() * v)
        val x = right - (4 - i) * (bw + gap)
        drawRoundRect(color, Offset(x, cy - bh / 2), Size(bw, bh), CornerRadius(bw / 2), alpha = a)
    }
}

private fun DrawScope.bolt(x: Float, cy: Float, color: Color, a: Float) {
    val s = 16.dp.toPx()
    val w = s * 0.7f
    val top = cy - s / 2
    val p = Path().apply {
        moveTo(x + w * 0.62f, top)
        lineTo(x, top + s * 0.58f)
        lineTo(x + w * 0.46f, top + s * 0.58f)
        lineTo(x + w * 0.36f, top + s)
        lineTo(x + w, top + s * 0.4f)
        lineTo(x + w * 0.54f, top + s * 0.4f)
        close()
    }
    drawPath(p, color, alpha = a)
}
