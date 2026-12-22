package com.emill21.nesos

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/** The things the island shows, as picked along the top of Home. */
private enum class Feature(val label: String, val page: Page, val shape: String, val key: String?) {
    MUSIC("Music", Page.MUSIC, "clover", Prefs.MEDIA),
    NOTIFICATIONS("Notifications", Page.NOTIFICATIONS, "cookie", Prefs.NOTIFICATIONS),
    BATTERY("Battery", Page.BATTERY, "flower", Prefs.CHARGE_PILL),
    LIVE("Live", Page.LIVE, "sunny", null),
    EVENTS("Events", Page.ALERTS, "circle", null),
    WEATHER("Weather", Page.WEATHER, "cookie", Prefs.WEATHER_ON),
}

/** Pick something along the top, and its pill and main settings show right below. */
@Composable
fun PickAndChange(ready: Boolean, pick: Int, onPick: (Int) -> Unit, open: (Page) -> Unit) {
    val ctx = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    // Kept by the app itself, so coming back from a settings page lands on the same one.
    val picked = Feature.entries[pick.coerceIn(0, Feature.entries.size - 1)]
    // Goes up when a switch in the panel changes, so the icons above can show what's off.
    var changed by remember { mutableIntStateOf(0) }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
            Feature.entries.forEach { f ->
                val sel = f == picked
                val on = remember(changed, f) { f.key == null || Prefs.bool(ctx, f.key) }
                val bg by animateColorAsState(
                    if (sel) scheme.primary else if (on) scheme.primaryContainer else scheme.surfaceContainerHighest, label = "badge",
                )
                Column(
                    Modifier
                        .clip(RoundedCornerShape(24.dp))
                        .clickable { onPick(f.ordinal) }
                        .semantics { selected = sel }
                        .width(86.dp)
                        .padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(Modifier.size(62.dp).background(bg, remember(f) { GlyphShape(f.shape) }), contentAlignment = Alignment.Center) {
                        Icon(
                            f.page.icon, contentDescription = null, modifier = Modifier.size(27.dp),
                            tint = if (sel) scheme.onPrimary else if (on) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        f.label, style = MaterialTheme.typography.labelMedium, maxLines = 1, softWrap = false,
                        fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                        color = if (sel) scheme.primary else scheme.onSurface,
                    )
                }
            }
        }

        Surface(shape = RoundedCornerShape(40.dp), color = scheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
            AnimatedContent(
                targetState = picked,
                transitionSpec = {
                    val dir = if (targetState.ordinal > initialState.ordinal) 1 else -1
                    (slideInHorizontally(tween(260)) { it / 8 * dir } + fadeIn(tween(220))) togetherWith fadeOut(tween(120))
                },
                label = "panel",
            ) { f ->
                Column(Modifier.fillMaxWidth().padding(vertical = 18.dp)) {
                    PillScene(f, ready)
                    val bump: (Boolean) -> Unit = { changed++ }
                    when (f) {
                        Feature.MUSIC -> {
                            MusicControls()
                            PrefSwitch("Now playing", "Show the song on the island", Prefs.MEDIA, bump)
                            PrefSwitch("Swipe to skip", "Swipe the pill left or right to change songs", Prefs.SWIPE_SKIP)
                            PrefSegments("Tapping the pill", Prefs.TAP_MUSIC, listOf("player" to "Player", "playpause" to "Pause", "app" to "Open app"))
                        }
                        Feature.NOTIFICATIONS -> {
                            PrefSwitch("Notifications", "Drop down from the camera", Prefs.NOTIFICATIONS, bump)
                            PrefSwitch("Show message", "Not just who it's from", Prefs.NOTIF_TEXT)
                            PrefSwitch("App colors", "Glow in each app's own color", Prefs.APP_GLOW)
                            PrefSwitch("Hide content when locked", "Only the app name on the lock screen", Prefs.PRIVATE_LOCK)
                        }
                        Feature.BATTERY -> {
                            PrefSwitch("Charging pill", "Level beside the camera", Prefs.CHARGE_PILL, bump)
                            PrefSwitch("Animation", "Plays when you plug in", Prefs.CHARGE_SWEEP)
                            PrefSegments(null, Prefs.CHARGE_ANIM, listOf("sweep" to "Sweep", "glow" to "Glow", "rings" to "Rings", "sparks" to "Sparks", "fill" to "Fill"))
                            PrefSwitch("Low battery alert", "At the level you pick, then 10% and 5%", Prefs.LOW_BATTERY)
                        }
                        Feature.LIVE -> {
                            PrefSwitch("Timers", "Timers and stopwatches", Prefs.LIVE_TIMERS)
                            PrefSwitch("Calls", "Answer and hang up from the island", Prefs.LIVE_CALLS)
                            PrefSwitch("Maps directions", "Next turn and distance", Prefs.LIVE_NAV)
                            PrefSwitch("Flashlight", "Tap the pill to turn it off", Prefs.LIVE_TORCH)
                        }
                        Feature.EVENTS -> {
                            PrefSwitch("Unlock", "A padlock opens when you unlock", Prefs.UNLOCK_ANIM)
                            PrefSwitch("Wi-Fi connected", "When you join a network", Prefs.EV_WIFI_ON)
                            PrefSwitch("Headphones connected", "Wired or Bluetooth", Prefs.EV_PHONES_ON)
                            PrefSwitch("Sound mode", "Ring, vibrate and silent", Prefs.RINGER_ALERT)
                        }
                        Feature.WEATHER -> {
                            val noPlace = Prefs.str(ctx, Prefs.WEATHER_PLACE).isBlank()
                            PrefSwitch("Weather", if (noPlace) "Pick your place in all weather settings first" else Prefs.str(ctx, Prefs.WEATHER_PLACE), Prefs.WEATHER_ON, bump)
                            PrefSwitch("Rain alerts", "When rain is due within 45 minutes", Prefs.RAIN_ALERT)
                            PrefSegments("Temperature", Prefs.TEMP_UNIT, listOf("f" to "°F", "c" to "°C"))
                        }
                    }
                    Surface(
                        onClick = { open(f.page) },
                        shape = CircleShape,
                        color = scheme.primaryContainer,
                        contentColor = scheme.onPrimaryContainer,
                        modifier = Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 12.dp),
                    ) {
                        Row(Modifier.heightIn(min = 56.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                when (f) {
                                    Feature.LIVE -> "All live activities"
                                    Feature.EVENTS -> "All events"
                                    Feature.NOTIFICATIONS -> "All notification settings"
                                    else -> "All ${f.label.lowercase()} settings"
                                },
                                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                            )
                            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null)
                        }
                    }
                }
            }
        }
    }
}

/** The feature's pill as you've styled it, on the wallpaper scene. Tap to customize, or play it for real. */
@Composable
private fun PillScene(f: Feature, ready: Boolean) {
    val ctx = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val night = scheme.background.luminance() < 0.5f
    val openItem = LocalOpenItem.current
    var media by remember { mutableStateOf(IslandService.instance?.currentMedia()) }
    var weather by remember { mutableStateOf(IslandService.instance?.snapshot()?.weather) }
    var level by remember { mutableIntStateOf(BatteryReader.read(ctx).level) }
    var left by remember { mutableStateOf("") }
    LaunchedEffect(f) {
        while (true) {
            when (f) {
                Feature.MUSIC -> {
                    media = IslandService.instance?.currentMedia()
                    left = media?.let { if (it.duration > 0) formatTime(it.duration - it.currentPosition()) else "" } ?: ""
                }
                Feature.BATTERY -> level = BatteryReader.read(ctx).level
                Feature.WEATHER -> weather = IslandService.instance?.snapshot()?.weather
                else -> Unit
            }
            delay(1000)
        }
    }
    // Which customizable pill stands for this feature (null: nothing to restyle).
    val styled = when (f) {
        Feature.MUSIC -> Prefs.MEDIA
        Feature.BATTERY -> Prefs.CHARGE_PILL
        Feature.LIVE -> Prefs.LIVE_TIMERS
        Feature.EVENTS -> Prefs.EV_WIFI_ON
        else -> null
    }
    val base = styled?.let { Items.byKey(it) }
    val item = when {
        f == Feature.MUSIC && base != null -> media?.let { base.copy(label = it.title, value = left.ifEmpty { base.value }) } ?: base
        f == Feature.BATTERY && base != null -> if (level in 0..100) base.copy(value = "$level%") else base
        base != null -> base
        f == Feature.WEATHER -> IslandItem("home_weather", "", "", Page.WEATHER.icon, Tiles.sky, "sun", 0xFFFFD60A.toInt(), "Weather", weather ?: "", true)
        else -> IslandItem("home_notification", "", "", Page.NOTIFICATIONS.icon, Tiles.pink, "bell", 0xFFFFADE4.toInt(), "Message", "Message", true)
    }
    val play: () -> Unit = {
        IslandService.instance?.let { s ->
            when (f) {
                Feature.NOTIFICATIONS -> s.demoNotification()
                Feature.BATTERY -> s.demoCharging()
                Feature.LIVE -> s.demoTimer()
                Feature.WEATHER -> s.previewItem(Prefs.RAIN_ALERT)
                else -> styled?.let { s.previewItem(it) }
            }
        }
    }
    Box(
        Modifier.fillMaxWidth().padding(horizontal = 18.dp).clip(RoundedCornerShape(28.dp))
            .clickable(onClickLabel = if (styled != null) "Customize this pill" else "Show it on the island") {
                if (styled != null && openItem != null) openItem(styled) else play()
            },
        contentAlignment = Alignment.Center,
    ) {
        WallpaperScene(night, Modifier.matchParentSize())
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            ItemPillPreview(item, night, if (f == Feature.MUSIC) media?.art else null)
            Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Surface(shape = CircleShape, color = scheme.surface, contentColor = scheme.onSurface) {
                    Text(
                        if (styled != null) "Tap the pill to customize" else "Tap to try it",
                        style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    )
                }
                Box(Modifier.weight(1f))
                Surface(onClick = play, enabled = ready, shape = CircleShape, color = scheme.primary, contentColor = scheme.onPrimary, modifier = Modifier.size(44.dp)) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Visibility, contentDescription = "Show it on the island", modifier = Modifier.size(22.dp))
                    }
                }
            }
        }
    }
}

/** The song that's playing, with its progress and buttons. Shows nothing when there's no music. */
@Composable
private fun MusicControls() {
    val scheme = MaterialTheme.colorScheme
    var media by remember { mutableStateOf(IslandService.instance?.currentMedia()) }
    var pos by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        while (true) {
            media = IslandService.instance?.currentMedia()
            pos = media?.currentPosition() ?: 0L
            delay(500)
        }
    }
    val m = media ?: return
    val ctl = IslandService.instance?.mediaControls()
    Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            if (m.artist.isBlank()) m.title else "${m.title} · ${m.artist}",
            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        if (m.duration > 0) {
            WavyProgress(
                pos.toFloat() / m.duration, m.playing, scheme.primary, scheme.primary.copy(alpha = 0.28f),
                onSeek = { f ->
                    pos = (m.duration * f).toLong()
                    ctl?.seekTo(pos)
                },
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            CardButton(Icons.Rounded.SkipPrevious, "Previous", false, Modifier.weight(1f)) { ctl?.previous() }
            CardButton(
                if (m.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (m.playing) "Pause" else "Play",
                true, Modifier.weight(1.7f), m.playing,
            ) { ctl?.playPause() }
            CardButton(Icons.Rounded.SkipNext, "Next", false, Modifier.weight(1f)) { ctl?.next() }
        }
    }
}

/** A chunky player button. The main one squares off while music plays and rounds out when paused. */
@Composable
private fun CardButton(icon: ImageVector, label: String, main: Boolean, modifier: Modifier, square: Boolean = false, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val r by animateFloatAsState(if (square) 18f else 27f, spring(dampingRatio = 0.6f, stiffness = 500f), label = "corner")
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(r.dp),
        color = if (main) scheme.primary else scheme.primaryContainer,
        contentColor = if (main) scheme.onPrimary else scheme.onPrimaryContainer,
        modifier = modifier.height(54.dp),
    ) {
        Box(contentAlignment = Alignment.Center) { Icon(icon, contentDescription = label, modifier = Modifier.size(if (main) 28.dp else 24.dp)) }
    }
}

/** A setting with a few choices, shown as joined buttons. */
@Composable
private fun PrefSegments(title: String?, key: String, options: List<Pair<String, String>>) {
    val ctx = LocalContext.current
    var value by remember { mutableStateOf(Prefs.str(ctx, key)) }
    Column(Modifier.padding(horizontal = 18.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (title != null) Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 2.dp))
        ConnectedButtons(options.map { it.second to null }, options.indexOfFirst { it.first == value }) { i ->
            value = options[i].first
            Prefs.setStr(ctx, key, value)
        }
    }
}

/** Re-reads something whenever a pill's styling changes. */
@Composable
fun rememberStyleTick(): Int {
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    DisposableEffect(Unit) {
        val l = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, k -> if (k == null || k.startsWith("item_")) tick++ }
        val sp = Prefs.sp(ctx)
        sp.registerOnSharedPreferenceChangeListener(l)
        onDispose { sp.unregisterOnSharedPreferenceChangeListener(l) }
    }
    return tick
}
