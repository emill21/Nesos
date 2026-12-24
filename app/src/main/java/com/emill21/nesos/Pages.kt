package com.emill21.nesos

import android.Manifest
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AirplanemodeActive
import androidx.compose.material.icons.rounded.AirplanemodeInactive
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryFull
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothConnected
import androidx.compose.material.icons.rounded.BluetoothDisabled
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DoNotDisturbOff
import androidx.compose.material.icons.rounded.DoNotDisturbOn
import androidx.compose.material.icons.rounded.Eject
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.HeadsetOff
import androidx.compose.material.icons.rounded.LocationOff
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.PlayCircleFilled
import androidx.compose.material.icons.rounded.PowerOff
import androidx.compose.material.icons.rounded.ScreenLockRotation
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material.icons.rounded.VpnLock
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material.icons.rounded.PortableWifiOff
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun SettingsPage(page: Page, pad: PaddingValues, resumeTick: Int, onResetAll: () -> Unit) {
    var localReset by remember { mutableIntStateOf(0) }
    androidx.compose.runtime.key(localReset) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(pad)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            PageHeader(page)
            when (page) {
                Page.APPEARANCE -> AppearancePage { localReset++ }
                Page.RESTING -> RestingPage { localReset++ }
                Page.LAYOUT -> LayoutPage { localReset++ }
                Page.ANIMATION -> AnimationPage { localReset++ }
                Page.MUSIC -> MusicPage()
                Page.NOTIFICATIONS -> NotificationsPage()
                Page.LIVE -> LivePage()
                Page.BATTERY -> BatteryPage()
                Page.ALERTS -> AlertsPage()
                Page.BEHAVIOUR -> BehaviourPage()
                Page.WEATHER -> WeatherPage()
                Page.PHONE -> PhonePage()
                Page.GESTURES -> GesturesPage()
                Page.ABOUT -> AboutPage(resumeTick, onResetAll)
                Page.MODES -> ModesPage()
                Page.DOCK -> DockPage()
                Page.BUILDER -> BuilderPage()
                Page.HOME -> Unit
            }
            Spacer(Modifier.height(28.dp))
        }
    }
}

@Composable
private fun PageHeader(page: Page) {
    Surface(
        shape = RoundedCornerShape(26.dp),
        color = page.color.copy(alpha = 0.12f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
            IconBadge(page.icon, page.color, 52)
            Spacer(Modifier.width(16.dp))
            Text(page.subtitle, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
private fun ResetButton(label: String, keys: List<String>, onDone: () -> Unit) {
    val ctx = LocalContext.current
    OutlinedButton(
        onClick = {
            Prefs.reset(ctx, keys)
            onDone()
        },
        modifier = Modifier.fillMaxWidth(),
    ) { Text(label) }
}

// ---------------------------------------------------------------- Appearance

@Composable
private fun AppearancePage(onReset: () -> Unit) {
    Section("Island") {
        PrefSwitch("Island on", "Show the island at all", Prefs.ENABLED)
        RowDivider()
        PrefChoice(
            "Color", Prefs.ISLAND_COLOR,
            listOf("black" to "OLED black", "graphite" to "Graphite", "midnight" to "Midnight"),
            desc = "Black blends best with the camera",
        )
        RowDivider()
        PrefChoice(
            "Accent", Prefs.ACCENT,
            listOf("auto" to "Match content", "purple" to "Purple", "blue" to "Blue", "green" to "Green", "pink" to "Pink", "orange" to "Orange"),
            desc = "Used for ripples, outlines, the battery ring and glow",
        )
        RowDivider()
        PrefChoice(
            "Outline", Prefs.OUTLINE,
            listOf("none" to "None", "subtle" to "Subtle", "album" to "Matches content"),
            desc = "A thin edge so it stands out on dark wallpapers",
        )
        RowDivider()
        PrefSwitch("Glow", "A soft, breathing glow behind music and charging", Prefs.GLOW)
    }
    Section("Corners") {
        // Stops at half the island's height: that's already fully round.
        val ctx = LocalContext.current
        val maxR = (Prefs.float(ctx, Prefs.HEIGHT) / 2f).coerceAtLeast(6f)
        PrefSlider("Island corners", Prefs.ISLAND_RADIUS, 2f..maxR, desc = "The island and its pills. All the way right is fully round") {
            if (it >= maxR - 0.5f) "Round" else "${it.roundToInt()} dp"
        }
        RowDivider()
        PrefSlider("Card corners", Prefs.CARD_RADIUS, 4f..48f, desc = "Notifications, the player and the charging card") {
            "${it.roundToInt()} dp"
        }
    }
    Section("Skin") {
        PrefChoice(
            "Island skin", Prefs.SKIN,
            listOf(
                "classic" to "Classic", "neon" to "Neon edge", "glass" to "Frosted glass", "rainbow" to "Rainbow",
                "season" to "Season (changes by itself)", "snow" to "Snow", "leaves" to "Autumn leaves",
                "petals" to "Spring petals", "fireflies" to "Summer fireflies",
            ),
            desc = "Moving skins use a little more battery. Season picks snow, petals, fireflies or leaves for the time of year",
        )
    }
    Section("Text") {
        PrefChoice(
            "Font", Prefs.FONT,
            listOf("default" to "Default", "condensed" to "Condensed", "serif" to "Serif", "mono" to "Mono"),
        )
        RowDivider()
        PrefSlider("Text size", Prefs.TEXT_SCALE, 0.8f..1.3f) { "${(it * 100).roundToInt()}%" }
    }
    Section("Cards") {
        PrefChoice(
            "Style", Prefs.CARD_LOOK,
            listOf("classic" to "Classic", "tonal" to "Tonal", "glass" to "Glass"),
            desc = "For everything that drops down. Tonal is a flat color from the app or song; Glass lets the screen show through",
        )
        RowDivider()
        PrefSwitch("Compact cards", "Shorter cards with just the main things. The player becomes one row", Prefs.CARD_COMPACT)
        RowDivider()
        ActionRow("See it", "Drops a card down on the island", "Show") { IslandService.instance?.showSampleCard() }
        RowDivider()
        PrefSwitch("Card shadow", "A soft shadow under cards so they float above your apps", Prefs.CARD_SHADOW)
        RowDivider()
        PrefSwitch(
            "Liquid split",
            "Cards and the bubble stretch and pull away from the island like a droplet",
            Prefs.GOO,
        )
    }
    ResetButton(
        "Reset look",
        listOf(Prefs.ISLAND_COLOR, Prefs.OUTLINE, Prefs.GLOW, Prefs.FONT, Prefs.TEXT_SCALE, Prefs.CARD_RADIUS, Prefs.ISLAND_RADIUS,
            Prefs.GOO, Prefs.ACCENT, Prefs.CARD_SHADOW, Prefs.SKIN, Prefs.CARD_LOOK, Prefs.CARD_COMPACT),
        onReset,
    )
}

// ---------------------------------------------------------------- Resting island

@Composable
private fun RestingPage(onReset: () -> Unit) {
    Section("What it shows") {
        PrefChoice(
            "Beside the camera", Prefs.IDLE_SHOWS,
            listOf("nothing" to "Nothing", "ring" to "Battery ring", "battery" to "Battery %", "time" to "Time", "weather" to "Weather"),
            desc = "Battery ring draws a thin charge ring around the camera",
        )
        RowDivider()
        PrefSwitch("Hide when nothing's happening", "Only appear for music, alerts and the like. Gestures over the camera still work", Prefs.HIDE_IDLE)
    }
    Section("Island pet") {
        PrefSwitch("Island pet", "A tiny friend lives on the resting island. Tap it to say hi", Prefs.PET)
        RowDivider()
        PrefChoice("Pet", Prefs.PET_KIND, listOf("cat" to "Cat", "bunny" to "Bunny", "blob" to "Blob", "ghost" to "Ghost"))
        Hint(
            "It sleeps at night, cheers up while charging and gets tired when the battery is low. It keeps the resting island showing.",
            Modifier.padding(start = 20.dp, end = 20.dp, bottom = 10.dp),
        )
    }
    Section("Swipe down") {
        PrefSwitch("Swipe down", "On the resting island, for quick toggles, your apps and a calculator", Prefs.TOGGLES_DRAWER)
    }
    ResetButton("Reset resting island", listOf(Prefs.IDLE_SHOWS, Prefs.HIDE_IDLE, Prefs.PET, Prefs.PET_KIND, Prefs.TOGGLES_DRAWER), onReset)
}

// ---------------------------------------------------------------- Size & position

@Composable
private fun LayoutPage(onReset: () -> Unit) {
    Section("Resting island") {
        Hint(
            "It centers on your front camera automatically. Fine-tune it here and watch it move live.",
            Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
        )
        PrefSlider("Width", Prefs.WIDTH, 60f..200f) { "${it.roundToInt()} dp" }
        PrefSlider("Height", Prefs.HEIGHT, 20f..48f) { "${it.roundToInt()} dp" }
        PrefSlider("Move up / down", Prefs.OFFSET_Y, -20f..40f) { "${it.roundToInt()} dp" }
        PrefSlider("Move left / right", Prefs.OFFSET_X, -80f..80f) { "${it.roundToInt()} dp" }
    }
    Section("Status bar") {
        PrefSwitch(
            "Stay clear of status bar icons",
            "Pills never grow over your clock, notification icons, Bluetooth, ringer or battery icons",
            Prefs.AVOID_ICONS,
        )
        RowDivider()
        PrefSlider("Space around icons", Prefs.ICON_GAP, 0f..20f) { "${it.roundToInt()} dp" }
        RowDivider()
        ScanReadout()
    }
    Section("Pills") {
        PrefSlider("Space around the camera", Prefs.CAM_GAP, 0f..12f, desc = "How close icons and text sit to the camera") { "${it.roundToInt()} dp" }
    }
    Section("Cards") {
        PrefSwitch(
            "Drop below the status bar",
            "The player, charging card and notifications drop down so your status bar icons stay visible",
            Prefs.DROP_CARDS,
        )
        RowDivider()
        PrefSlider("Drop distance", Prefs.DROP_GAP, 0f..30f, desc = "Space between the status bar and the card") {
            "${it.roundToInt()} dp"
        }
        RowDivider()
        PrefSlider("Card edge gap", Prefs.EDGE_MARGIN, 4f..40f, desc = "Space between big cards and the screen edges") {
            "${it.roundToInt()} dp"
        }
    }
    Section("Two things at once") {
        PrefChoice(
            "Layout", Prefs.TWO_MODE,
            listOf("split" to "Either side of camera", "bubble" to "Bubble"),
            desc = "Music and a timer, say: one on each side of the camera, or the second in a bubble",
        )
        RowDivider()
        PrefSwitch("Bubble", "Allow the bubble when that layout is picked", Prefs.BUBBLE)
        RowDivider()
        PrefChoice(
            "Bubble side", Prefs.BUBBLE_SIDE,
            listOf("auto" to "Where it fits", "right" to "Right", "left" to "Left"),
            desc = "It only appears where there's room between your status bar icons",
        )
    }
    ResetButton(
        "Reset size & position",
        listOf(Prefs.WIDTH, Prefs.HEIGHT, Prefs.OFFSET_X, Prefs.OFFSET_Y, Prefs.MUSIC_EXTRA, Prefs.EDGE_MARGIN, Prefs.ICON_GAP, Prefs.CAM_GAP, Prefs.AVOID_ICONS,
            Prefs.DROP_CARDS, Prefs.DROP_GAP, Prefs.TWO_MODE, Prefs.BUBBLE, Prefs.BUBBLE_SIDE),
        onReset,
    )
}

// ---------------------------------------------------------------- Animations

@Composable
private fun AnimationPage(onReset: () -> Unit) {
    Section("Opening & closing") {
        PrefChoice(
            "Style", Prefs.ANIM_STYLE,
            listOf("smooth" to "Smooth", "bouncy" to "Bouncy", "jelly" to "Jelly", "snappy" to "Snappy", "gentle" to "Gentle"),
            desc = "How the island stretches when it opens and closes",
        )
        RowDivider()
        PrefSlider("Speed", Prefs.ANIM_SPEED, 0.5f..2f) {
            when {
                it < 0.8f -> "Relaxed"
                it > 1.3f -> "Quick"
                else -> "Normal"
            }
        }
        RowDivider()
        PrefChoice(
            "Content", Prefs.CONTENT_ANIM,
            listOf("fade" to "Fade", "slide" to "Slide", "pop" to "Pop"),
            desc = "How what's inside appears",
        )
    }
    Section("Effects") {
        PrefSwitch("Tap ripple", "A ring spreads out when you tap the island", Prefs.TAP_RIPPLE)
        RowDivider()
        PrefSwitch("Squish when pressed", "The island gives a little under your finger", Prefs.PRESS_SQUISH)
        RowDivider()
        PrefSwitch("Wiggle on arrival", "A quick shake when a notification or alert lands", Prefs.ARRIVAL_WIGGLE)
        RowDivider()
        PrefSwitch("Unlock animation", "A padlock pops open when you unlock", Prefs.UNLOCK_ANIM)
    }
    TryRow()
    ResetButton(
        "Reset animations",
        listOf(Prefs.ANIM_STYLE, Prefs.ANIM_SPEED, Prefs.CONTENT_ANIM, Prefs.TAP_RIPPLE, Prefs.PRESS_SQUISH,
            Prefs.ARRIVAL_WIGGLE, Prefs.UNLOCK_ANIM),
        onReset,
    )
}

/** Live readout of what the island sees in the status bar, refreshed every second. */
@Composable
private fun ScanReadout() {
    var info by remember { mutableStateOf(IslandService.instance?.scanInfo ?: "Turn on the island to see this") }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000)
            info = IslandService.instance?.scanInfo ?: "Turn on the island to see this"
        }
    }
    Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
        Text("What the island sees", style = MaterialTheme.typography.bodyLarge)
        Hint(info, Modifier.padding(top = 2.dp))
    }
}

@Composable
fun TryRow() {
    val ready = IslandService.instance != null
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(horizontal = 4.dp)) {
        FilledTonalButton(enabled = ready, onClick = { IslandService.instance?.demoNotification() }) { Text("Try notification") }
        FilledTonalButton(enabled = ready, onClick = { IslandService.instance?.demoCharging() }) { Text("Try charging") }
    }
}

// ---------------------------------------------------------------- Music

@Composable
private fun MusicPage() {
    val ctx = LocalContext.current
    var status by remember { mutableStateOf(IslandService.instance?.audioStatus() ?: "Turn on the island to use this") }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000)
            status = IslandService.instance?.audioStatus() ?: "Turn on the island to use this"
        }
    }
    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    Section("Music pill") {
        PrefSwitch("Now playing", "Show what's playing on the island", Prefs.MEDIA)
        RowDivider()
        PrefChoice("Left side", Prefs.ART_IN_PILL, listOf("true" to "Album art", "false" to "App icon"), isBool = true)
        RowDivider()
        PrefChoice(
            "Right side", Prefs.PILL_RIGHT,
            listOf("wave" to "Waveform", "time" to "Time left", "none" to "Nothing"),
        )
        RowDivider()
        PrefSwitch("Spinning record", "Album art turns like a vinyl record while playing", Prefs.SPIN_ART)
    }
    Section("Waveform") {
        PrefSwitch("Waveform", "Moving bars while music plays", Prefs.WAVEFORM)
        RowDivider()
        PrefSwitch(
            "Dance to the music",
            "Bars follow the real beat and loudness of what's playing",
            Prefs.AUDIO_REACTIVE,
            onChanged = { on ->
                if (on && ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                    micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            },
        )
        Row(Modifier.padding(horizontal = 20.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Hint(status, Modifier.weight(1f))
            if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                TextButton(onClick = { micLauncher.launch(Manifest.permission.RECORD_AUDIO) }) { Text("Allow") }
            }
        }
        Hint(
            "Android calls this the microphone permission. Nesos only measures how loud each part of the music is; it never records or saves anything.",
            Modifier.padding(start = 20.dp, end = 20.dp, bottom = 10.dp),
        )
        RowDivider()
        PrefChoice(
            "Style", Prefs.WAVE_STYLE,
            listOf("bars" to "Bars", "mirror" to "Mirror", "wave" to "Wave", "dots" to "Dots"),
        )
        RowDivider()
        PrefChoice("Color", Prefs.WAVE_ALBUM_COLOR, listOf("true" to "Album", "false" to "White"), isBool = true)
    }
    Section("Player buttons") {
        PrefSwitch("Synced lyrics", "A lyrics button that shows words in time with the song (from LRCLIB, a free lyrics library)", Prefs.LYRICS)
        RowDivider()
        PrefSwitch("App's own buttons", "Like, shuffle, repeat and more, when the music app offers them", Prefs.PLAYER_ACTIONS)
        RowDivider()
        PrefSwitch("Output switcher", "Shows where it's playing; tap to move it to earbuds or a speaker", Prefs.OUTPUT_CHIP)
        Hint(
            "The moon button is a sleep timer: tap it for 15, 30 or 60 minutes, and again to turn it off.",
            Modifier.padding(start = 20.dp, end = 20.dp, bottom = 10.dp),
        )
    }
    Section("Player") {
        PrefChoice(
            "Design", Prefs.PLAYER_STYLE,
            listOf("classic" to "Classic", "lyrics" to "Lyrics", "waveform" to "Waveform", "glass" to "Glass", "carousel" to "Carousel"),
            desc = "Lyrics shows words in time; Waveform turns the progress bar into the song; Glass is control-center tiles; Carousel puts up next first",
        )
        RowDivider()
        PrefChoice(
            "Background", Prefs.PLAYER_BG,
            listOf("blur" to "Blurred art", "tint" to "Album color", "plain" to "Plain"),
        )
        RowDivider()
        PrefSwitch("Up next", "Show the queue button when the app shares its queue", Prefs.PLAYER_QUEUE)
        RowDivider()
        PrefSwitch("Volume slider", "Change media volume right in the player", Prefs.PLAYER_VOLUME)
        RowDivider()
        PrefSlider("Player closes after", Prefs.PLAYER_SECONDS, 4f..30f) { "${it.roundToInt()} s" }
        RowDivider()
        PrefSlider("Keep pill after pausing", Prefs.PAUSE_LINGER, 0f..60f) {
            if (it < 1f) "Hide at once" else "${it.roundToInt()} s"
        }
    }
    Section("Touching the music pill") {
        PrefChoice(
            "Tap", Prefs.TAP_MUSIC,
            listOf("player" to "Open player", "playpause" to "Play / pause", "app" to "Open app"),
        )
        RowDivider()
        PrefChoice(
            "Long-press", Prefs.MEDIA_LONG_PRESS,
            listOf("app" to "Open music app", "note" to "Quick note"),
        )
        RowDivider()
        PrefSwitch("Swipe to skip", "Swipe left for the next song, right for the last one", Prefs.SWIPE_SKIP)
    }
}

// ---------------------------------------------------------------- Notifications

@Composable
private fun NotificationsPage() {
    var pick by remember { mutableStateOf(false) }
    val ctx = LocalContext.current
    Section("Pop-ups") {
        PrefSwitch("Notifications", "Drop new notifications down from the camera", Prefs.NOTIFICATIONS)
        RowDivider()
        PrefSwitch("Show message", "Include the message, not just who it's from", Prefs.NOTIF_TEXT)
        RowDivider()
        PrefSwitch("Show app name", "Small app name beside the camera", Prefs.NOTIF_APPNAME)
        RowDivider()
        PrefSwitch("App colors", "The island glows in each app's own color when its notification drops in", Prefs.APP_GLOW)
        RowDivider()
        PrefSwitch("Contact photos", "Show the sender's picture when there is one", Prefs.NOTIF_AVATARS)
        RowDivider()
        PrefSwitch("Include silent notifications", "Also pop up ones that don't make a sound", Prefs.NOTIF_SILENT)
        RowDivider()
        PrefSlider("Show for", Prefs.NOTIF_SECONDS, 2f..10f, steps = 7) { "${it.roundToInt()} s" }
    }
    Section("Privacy & quiet") {
        PrefSwitch("Hide content when locked", "Show only the app name on the lock screen", Prefs.PRIVATE_LOCK)
        RowDivider()
        PrefSwitch("Follow Do Not Disturb", "Stay quiet for anything Do Not Disturb silences", Prefs.RESPECT_DND)
        RowDivider()
        val count = remember(pick) { Prefs.set(ctx, Prefs.EXCLUDED).size }
        ActionRow(
            "Hidden apps",
            if (count == 0) "Every app can pop up" else "$count app${if (count == 1) "" else "s"} won't pop up",
            "Choose",
        ) { pick = true }
    }
    if (pick) AppPicker("Don't pop up for", Prefs.EXCLUDED) { pick = false }
}

// ---------------------------------------------------------------- Live activities

@Composable
fun LivePage() {
    Hint(
        "Ongoing things stay on the island until they end. Tap a row to change its color, icon and animation.",
        Modifier.padding(horizontal = 8.dp),
    )
    Items.live.forEach { group ->
        GroupLabel(group.title)
        group.items.forEach { item ->
            EventRow(item.icon, item.tile, item.title, item.desc, item.key)
            if (item.key == Prefs.LIVE_PROGRESS) {
                Section { PrefSwitch("Tap for details", "Tap the pill to see speed, time left and a graph. Turn off to open the app instead", Prefs.PROGRESS_DETAILS) }
            }
            if (item.key == Prefs.LIVE_TIMERS) {
                Section { PrefSwitch("Tap for details", "Tap the pill for a big countdown with the clock app's own buttons. Turn off to open the app instead", Prefs.TIMER_DETAILS) }
            }
            if (item.key == Prefs.LIVE_NAV) {
                Section { PrefSwitch("Tap for details", "Tap the pill for the next turn, time left and arrival. Turn off to open the app instead", Prefs.NAV_DETAILS) }
            }
            if (item.key == Prefs.LIVE_SPEED) {
                Section {
                    PrefSlider("Show network speed above", Prefs.SPEED_THRESHOLD, 100f..5000f, steps = 48) {
                        if (it >= 1024f) "%.1f MB/s".format(it / 1024f) else "${it.roundToInt()} KB/s"
                    }
                }
            }
        }
    }

    GroupLabel("Order")
    Section {
        PrefSwitch("Show before music", "When both are going, show the live activity first", Prefs.LIVE_FIRST)
    }
    CountdownSection()
    ChipSection()
    FilledTonalButton(
        enabled = IslandService.instance != null,
        onClick = { IslandService.instance?.demoTimer() },
        modifier = Modifier.padding(horizontal = 4.dp),
    ) { Text("Try a timer") }
}

@Composable
private fun CountdownSection() {
    val ctx = LocalContext.current
    var label by remember { mutableStateOf(Prefs.str(ctx, Prefs.COUNTDOWN_LABEL)) }
    var at by remember { mutableStateOf(Prefs.str(ctx, Prefs.COUNTDOWN_AT).toLongOrNull() ?: 0L) }
    val fmt = remember { java.text.SimpleDateFormat("EEE, MMM d · h:mm a", java.util.Locale.getDefault()) }
    Section("Custom countdown") {
        PrefSwitch("Countdown", "Counts down on the island to a time you pick, like a shift, a trip or a birthday", Prefs.COUNTDOWN_ON)
        RowDivider()
        androidx.compose.material3.OutlinedTextField(
            value = label,
            onValueChange = {
                label = it.take(24)
                Prefs.setStr(ctx, Prefs.COUNTDOWN_LABEL, label)
            },
            label = { Text("Name") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
        )
        ActionRow(
            "Counts down to",
            if (at > System.currentTimeMillis()) fmt.format(java.util.Date(at)) else "Pick a date and time",
            "Pick",
        ) {
            val cal = java.util.Calendar.getInstance()
            if (at > 0) cal.timeInMillis = at
            android.app.DatePickerDialog(ctx, { _, y, m, d ->
                android.app.TimePickerDialog(ctx, { _, hh, mm ->
                    val c2 = java.util.Calendar.getInstance()
                    c2.set(y, m, d, hh, mm, 0)
                    c2.set(java.util.Calendar.MILLISECOND, 0)
                    at = c2.timeInMillis
                    Prefs.setStr(ctx, Prefs.COUNTDOWN_AT, at.toString())
                    Prefs.setBool(ctx, Prefs.COUNTDOWN_ON, true)
                }, cal.get(java.util.Calendar.HOUR_OF_DAY), cal.get(java.util.Calendar.MINUTE), false).show()
            }, cal.get(java.util.Calendar.YEAR), cal.get(java.util.Calendar.MONTH), cal.get(java.util.Calendar.DAY_OF_MONTH)).show()
        }
    }
}

@Composable
private fun WeatherPage() {
    val ctx = LocalContext.current
    var place by remember { mutableStateOf(Prefs.str(ctx, Prefs.WEATHER_PLACE)) }
    var query by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val useLocation: () -> Unit = {
        status = "Finding you…"
        try {
            val lm = ctx.getSystemService(android.location.LocationManager::class.java)
            val save: (android.location.Location?) -> Unit = { loc ->
                if (loc == null) status = "Couldn't get your location. Try searching a city instead."
                else {
                    Prefs.setStr(ctx, Prefs.WEATHER_LAT, loc.latitude.toString())
                    Prefs.setStr(ctx, Prefs.WEATHER_LON, loc.longitude.toString())
                    Prefs.setStr(ctx, Prefs.WEATHER_PLACE, "Your location")
                    Prefs.setBool(ctx, Prefs.WEATHER_ON, true)
                    place = "Your location"
                    status = ""
                }
            }
            val last = lm.getLastKnownLocation(android.location.LocationManager.NETWORK_PROVIDER)
                ?: lm.getLastKnownLocation(android.location.LocationManager.PASSIVE_PROVIDER)
            if (last != null) save(last)
            else lm.getCurrentLocation(android.location.LocationManager.NETWORK_PROVIDER, null, ctx.mainExecutor) { save(it) }
        } catch (_: SecurityException) {
            status = "Location permission wasn't given."
        } catch (_: Exception) {
            status = "Couldn't get your location. Try searching a city instead."
        }
    }
    val locLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) useLocation() else status = "Location permission wasn't given. You can search a city instead."
    }
    Section("Weather") {
        PrefSwitch("Weather", "Checks the weather every 20 minutes", Prefs.WEATHER_ON)
        RowDivider()
        PrefSwitch("Tap for the forecast", "Tap the weather on the resting island, or a rain alert, to see the next hours and days", Prefs.WEATHER_DETAILS)
        RowDivider()
        PrefSwitch("Rain alerts", "A heads-up on the island when rain is due within 45 minutes", Prefs.RAIN_ALERT)
        RowDivider()
        PrefChoice("Temperature", Prefs.TEMP_UNIT, listOf("f" to "°F", "c" to "°C"))
        RowDivider()
        var onIdle by remember { mutableStateOf(Prefs.str(ctx, Prefs.IDLE_SHOWS) == "weather") }
        Row(
            Modifier
                .fillMaxWidth()
                .clickable {
                    onIdle = !onIdle
                    Prefs.setStr(ctx, Prefs.IDLE_SHOWS, if (onIdle) "weather" else "nothing")
                    if (onIdle) Prefs.setBool(ctx, Prefs.WEATHER_ON, true)
                }
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("On the resting island", style = MaterialTheme.typography.bodyLarge)
                Hint("The weather icon and temperature beside the camera", Modifier.padding(top = 2.dp))
            }
            Spacer(Modifier.width(14.dp))
            CheckSwitch(checked = onIdle, onCheckedChange = {
                onIdle = it
                Prefs.setStr(ctx, Prefs.IDLE_SHOWS, if (it) "weather" else "nothing")
                if (it) Prefs.setBool(ctx, Prefs.WEATHER_ON, true)
            })
        }
    }
    Section("Where") {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 10.dp)) {
            Text(if (place.isBlank()) "No place set yet" else place, style = MaterialTheme.typography.bodyLarge)
            if (status.isNotEmpty()) Hint(status, Modifier.padding(top = 2.dp))
            Spacer(Modifier.height(10.dp))
            FilledTonalButton(onClick = {
                if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED) useLocation()
                else locLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
            }) { Text("Use my location") }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.material3.OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("Or search a city") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                TextButton(onClick = {
                    val q = query.trim()
                    if (q.isEmpty()) return@TextButton
                    status = "Searching…"
                    scope.launch {
                        val found = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { Weather.findPlace(q) }
                        if (found == null) status = "Couldn't find that place."
                        else {
                            Prefs.setStr(ctx, Prefs.WEATHER_LAT, found.first.toString())
                            Prefs.setStr(ctx, Prefs.WEATHER_LON, found.second.toString())
                            Prefs.setStr(ctx, Prefs.WEATHER_PLACE, found.third)
                            Prefs.setBool(ctx, Prefs.WEATHER_ON, true)
                            place = found.third
                            status = ""
                        }
                    }
                }) { Text("Set") }
            }
            Hint(
                "Your area is used only to ask Open-Meteo (a free weather service) for the forecast. Nesos reads your location once, now, not in the background.",
                Modifier.padding(top = 10.dp),
            )
        }
    }
}

@Composable
private fun PhonePage() {
    Section("Privacy") {
        PrefSwitch("Camera & mic dots", "A green dot when an app uses the camera, orange for the microphone", Prefs.PRIVACY_DOTS)
    }
}

@Composable
private fun ChipSection() {
    val ctx = LocalContext.current
    var status by remember { mutableStateOf(NotifListener.chipStatus) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000)
            status = NotifListener.chipStatus
        }
    }
    Section("Android's timer chip") {
        PrefSwitch(
            "Only show timers on Nesos",
            "Hides Android's own timer chip in the status bar by tucking the timer notification away until it ends",
            Prefs.HIDE_SYSTEM_CHIP,
        )
        Hint(status, Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp))
        RowDivider()
        ActionRow(
            "Turn off the chip at the source",
            "If it still shows, open your Clock app's notification settings and switch off Live updates",
            "Open",
        ) {
            val clock = listOf("com.google.android.deskclock", "com.android.deskclock", "com.sec.android.app.clockpackage")
                .firstOrNull {
                    try {
                        ctx.packageManager.getApplicationInfo(it, 0)
                        true
                    } catch (_: Exception) {
                        false
                    }
                } ?: "com.google.android.deskclock"
            try {
                ctx.startActivity(
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, clock)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            } catch (_: Exception) {
            }
        }
    }
}

// ---------------------------------------------------------------- Battery

@Composable
private fun BatteryPage() {
    val ctx = LocalContext.current
    var details by remember { mutableStateOf(BatteryReader.read(ctx)) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(2000)
            details = BatteryReader.read(ctx)
        }
    }
    val f = Prefs.str(ctx, Prefs.TEMP_UNIT) != "c"
    Section("Right now") {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 10.dp)) {
            Text(
                "${details.level}%",
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Bold,
            )
            Hint(BatteryReader.speedLabel(details) + " · " + details.source)
            Spacer(Modifier.height(12.dp))
            val temp = details.tempC?.let { if (f) "${(it * 9f / 5f + 32f).roundToInt()}°F" else "%.1f°C".format(it) } ?: "—"
            StatGrid(
                listOf(
                    "Power" to (details.watts?.let { "%.1f W".format(it) } ?: "—"),
                    "Temperature" to temp,
                    "Voltage" to (details.voltage?.let { "%.2f V".format(it) } ?: "—"),
                    "Current" to (details.currentMa?.let { "$it mA" } ?: "—"),
                    "Health" to details.health,
                    "Cycles" to (if (details.cycles >= 0) details.cycles.toString() else "—"),
                )
            )
        }
    }
    Section("Charging") {
        PrefSwitch("Tap for details", "Tap the charging island to see speed, temperature and more", Prefs.BATTERY_DETAILS)
        RowDivider()
        PrefSwitch("Battery while charging", "Keep the charge level on the island while plugged in", Prefs.CHARGE_PILL)
        RowDivider()
        PrefChoice("Temperature", Prefs.TEMP_UNIT, listOf("f" to "°F", "c" to "°C"))
    }
    Section("Charging animation") {
        PrefSwitch("Charging animation", "Plays when you plug in", Prefs.CHARGE_SWEEP)
        RowDivider()
        PrefChoice(
            "Style", Prefs.CHARGE_ANIM,
            listOf("sweep" to "Sweep", "glow" to "Edge glow", "rings" to "Rings", "sparks" to "Sparks", "fill" to "Fill up"),
            desc = "Edge glow lights up the top of the screen",
        )
    }
    Section("Alerts") {
        PrefSwitch("Charging", "When you plug in", Prefs.CHARGE_ALERT)
        RowDivider()
        PrefSwitch("Unplugged", "When you unplug", Prefs.UNPLUG_ALERT)
        RowDivider()
        PrefSwitch("Fully charged", "When it reaches 100%", Prefs.FULL_ALERT)
        RowDivider()
        PrefSwitch("Low battery", "Warns at your level, then at 10% and 5%", Prefs.LOW_BATTERY)
        PrefSlider("Warn at", Prefs.LOW_LEVEL, 10f..50f, steps = 7) { "${it.roundToInt()}%" }
    }
}

@Composable
private fun StatGrid(items: List<Pair<String, String>>) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { (label, value) ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        modifier = Modifier.weight(1f),
                    ) {
                        Column(Modifier.padding(12.dp)) {
                            Hint(label)
                            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Events

@Composable
fun AlertsPage() {
    val ctx = LocalContext.current
    val btLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    Hint(
        "A short alert drops onto the island when one of these happens. Use the switch to turn one off, or tap the row to change its color, icon and animation.",
        Modifier.padding(horizontal = 8.dp),
    )
    val askBluetooth: (Boolean) -> Unit = { on ->
        if (on && Build.VERSION.SDK_INT >= 31 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
        ) btLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
    }
    Items.events.forEach { group ->
        GroupLabel(group.title)
        group.items.forEach { item ->
            EventRow(
                item.icon, item.tile, item.title, item.desc, item.key,
                onChanged = if (item.key == Prefs.BT_ALERT) askBluetooth else null,
            )
        }
    }

    Spacer(Modifier.height(4.dp))
    Section("Timing") {
        PrefSlider("Alerts stay for", Prefs.ALERT_SECONDS, 1.5f..6f) { "%.1f s".format(it) }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(horizontal = 4.dp)) {
        FilledTonalButton(enabled = IslandService.instance != null, onClick = { IslandService.instance?.demoSilent() }) {
            Text("Try an alert")
        }
    }
}

// ---------------------------------------------------------------- Behaviour

@Composable
private fun BehaviourPage() {
    val ctx = LocalContext.current
    var pick by remember { mutableStateOf(false) }
    Section("Battery use") {
        PrefChoice(
            "Save battery", Prefs.SAVER,
            listOf("auto" to "When it's low", "always" to "Always", "never" to "Never"),
            desc = "Effects, skins and GIFs hold still, and waves and graphs move less often. \"When it's low\" means Battery Saver is on or you're at 20% or less",
        )
    }
    Section("When to hide") {
        PrefSwitch("In landscape", "Keep it out of sideways games and videos", Prefs.HIDE_LANDSCAPE)
        RowDivider()
        PrefSwitch("In full screen", "Disappear when an app hides the status bar", Prefs.HIDE_FULLSCREEN)
        RowDivider()
        PrefSwitch("With the shade open", "Off keeps the island showing over quick settings and notifications", Prefs.HIDE_SHADE)
        RowDivider()
        PrefSwitch("On the lock screen", "No island until you unlock", Prefs.HIDE_LOCKED)
        RowDivider()
        val count = remember(pick) { Prefs.set(ctx, Prefs.HIDDEN_IN_APPS).size }
        ActionRow(
            "In these apps",
            if (count == 0) "Shows in every app" else "Hidden in $count app${if (count == 1) "" else "s"}",
            "Choose",
        ) { pick = true }
    }
    Section("Feel") {
        PrefSwitch("Haptics", "A tap you can feel when the island opens", Prefs.HAPTICS)
        RowDivider()
        PrefChoice("Strength", Prefs.HAPTIC_STRENGTH, listOf("light" to "Light", "medium" to "Medium", "strong" to "Strong"))
    }
    Section("Screen time nudge") {
        PrefSwitch("Screen time nudge", "A gentle pill when you've been in one app for a while", Prefs.SCREEN_TIME)
        RowDivider()
        PrefChoice(
            "Nudge after", Prefs.SCREEN_TIME_MIN,
            listOf("15" to "15 min", "30" to "30 min", "45" to "45 min", "60" to "1 hour", "90" to "1.5 hours", "120" to "2 hours"),
            desc = "Then again each time that much more time goes by. Your home screen doesn't count",
        )
    }
    if (pick) AppPicker("Hide the island in", Prefs.HIDDEN_IN_APPS) { pick = false }
}

// ---------------------------------------------------------------- Gestures

@Composable
private fun GesturesPage() {
    Section("Actions") {
        PrefChoice(
            "Double-tap", Prefs.DOUBLE_TAP,
            listOf("none" to "Nothing", "playpause" to "Play / pause", "torch" to "Flashlight", "note" to "Quick note", "dock" to "App dock", "calc" to "Calculator", "toggles" to "Quick toggles"),
            desc = "Works on the idle island and pills",
        )
        RowDivider()
        PrefChoice(
            "Long-press", Prefs.LONG_PRESS,
            listOf("note" to "Quick note", "dock" to "App dock", "calc" to "Calculator", "toggles" to "Quick toggles", "settings" to "Open Nesos", "none" to "Nothing"),
            desc = "On the idle island and other pills",
        )
        RowDivider()
        PrefSwitch("Swipe down", "On the resting island, for quick toggles, your apps and a calculator", Prefs.TOGGLES_DRAWER)
        Hint(
            "Music pill gestures (tap, long-press, swipe to skip) are on the Music page.",
            Modifier.padding(start = 20.dp, end = 20.dp, bottom = 10.dp),
        )
    }
    Section("Cheat sheet") {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Tip("Tap the music pill", "to open the player")
            Tip("Swipe down", "on the resting island for toggles, apps and a calculator, or on a pill to open the player or charging card")
            Tip("Swipe sideways", "on the music pill to skip songs")
            Tip("Drag the progress bar", "to skip through a song")
            Tip("Tap while charging", "to see speed, temperature and more")
            Tip("Swipe up", "to tuck a notification or card away")
            Tip("Long-press a live pill", "to hide it until it ends")
            Tip("Long-press the island", "to write a note or record your voice")
            Tip("Tap the red recording pill", "to stop and save a voice note")
        }
    }
}

@Composable
private fun Tip(action: String, rest: String) {
    Row {
        Text("$action ", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
        Text(
            rest,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
    }
}

// ---------------------------------------------------------------- About

@Composable
private fun AboutPage(resumeTick: Int, onResetAll: () -> Unit) {
    val ctx = LocalContext.current
    val a11y = remember(resumeTick) { accessibilityOn(ctx) }
    val notif = remember(resumeTick) { notificationsOn(ctx) }
    var confirm by remember { mutableStateOf(false) }

    Section("Permissions") {
        PermissionRow("Draw the island", "Accessibility → Downloaded apps → Nesos", a11y) {
            ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        RowDivider()
        PermissionRow("Notifications & music", "Lets the island show alerts, timers and music", notif) {
            val i = Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                .putExtra(
                    Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
                    ComponentName(ctx, NotifListener::class.java).flattenToString(),
                )
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                ctx.startActivity(i)
            } catch (_: Exception) {
                ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
        RowDivider()
        val canWrite = remember(resumeTick) { Settings.System.canWrite(ctx) }
        PermissionRow("Change system settings", "Optional: lets quick toggles switch auto-rotate", canWrite) {
            ctx.startActivity(
                Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${ctx.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
        RowDivider()
        val mic = remember(resumeTick) {
            androidx.core.content.ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.RECORD_AUDIO) ==
                android.content.pm.PackageManager.PERMISSION_GRANTED
        }
        PermissionRow("Microphone", "Optional: voice notes and the music waveform", mic) {
            ctx.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
        if (!a11y || !notif) {
            Hint(
                "Switch greyed out? Android blocks these for apps installed outside the Play Store. " +
                    "Open App info, tap ⋮ in the top corner, choose \"Allow restricted settings\", then try again.",
                Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            )
            TextButton(
                onClick = {
                    ctx.startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}"))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                },
                modifier = Modifier.padding(horizontal = 8.dp),
            ) { Text("Open App info") }
        }
    }
    Section("App look") {
        PrefChoice("Theme", Prefs.APP_THEME, listOf("system" to "System", "light" to "Light", "dark" to "Dark"))
        RowDivider()
        PrefChoice(
            "Colors", Prefs.APP_COLORS,
            listOf("wallpaper" to "From wallpaper", "nesos" to "Nesos purple"),
        )
    }
    Section("Privacy") {
        Row(Modifier.padding(20.dp), verticalAlignment = Alignment.Top) {
            Icon(Icons.Rounded.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(14.dp))
            Hint(
                "Nesos only looks at the status bar (to keep clear of its icons) and at which app is open " +
                    "(for \"Hide in these apps\"). With \"Dance to the music\" on it measures how loud the music is, " +
                    "without recording. Notifications are shown and forgotten. It only goes online for the weather (your rough area), " +
                    "lyrics (the song's name), album covers and looking for updates."
            )
        }
    }
    Section("App") {
        val version = try {
            ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: ""
        } catch (_: Exception) {
            ""
        }
        Row(Modifier.padding(20.dp)) {
            Text("Version", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Text(version, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    UpdateSection()
    OutlinedButton(onClick = { confirm = true }, modifier = Modifier.fillMaxWidth()) { Text("Reset all settings") }

    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Reset all settings?") },
            text = { Text("Everything goes back to how it was when you installed Nesos. Your app lists, dock, modes, notes and animations are kept.") },
            confirmButton = {
                TextButton(onClick = {
                    Prefs.resetAll(ctx)
                    confirm = false
                    onResetAll()
                }) { Text("Reset") }
            },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun PermissionRow(title: String, desc: String, granted: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Hint(desc, Modifier.padding(top = 2.dp))
        }
        Spacer(Modifier.width(12.dp))
        if (granted) {
            Icon(Icons.Rounded.CheckCircle, contentDescription = "On", tint = MaterialTheme.colorScheme.primary)
        } else {
            Button(onClick = onClick) { Text("Turn on") }
        }
    }
}
