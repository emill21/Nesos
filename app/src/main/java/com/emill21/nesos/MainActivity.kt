@file:OptIn(ExperimentalMaterial3Api::class)

package com.emill21.nesos

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {

    private var resumeTick by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            NesosTheme {
                SettingsScreen(resumeTick)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        resumeTick++
    }
}

@Composable
fun NesosTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val ctx = LocalContext.current
    val scheme: ColorScheme = if (Build.VERSION.SDK_INT >= 31) {
        if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
    } else {
        if (dark) darkColorScheme() else lightColorScheme()
    }
    MaterialTheme(colorScheme = scheme, content = content)
}

private fun accessibilityOn(ctx: Context): Boolean {
    if (IslandService.instance != null) return true
    val enabled = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
        ?: return false
    val me = ComponentName(ctx, IslandService::class.java)
    return enabled.split(':').any { ComponentName.unflattenFromString(it) == me }
}

private fun notificationsOn(ctx: Context): Boolean =
    NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName)

@Composable
fun SettingsScreen(resumeTick: Int) {
    val ctx = LocalContext.current
    val a11y = remember(resumeTick) { accessibilityOn(ctx) }
    val notif = remember(resumeTick) { notificationsOn(ctx) }
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    // Bumped by "Reset" so every control re-reads its saved value.
    var resetKey by remember { mutableIntStateOf(0) }
    var confirmReset by remember { mutableStateOf(false) }
    var pickApps by remember { mutableStateOf(false) }

    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                title = { Text("Nesos", fontWeight = FontWeight.SemiBold) },
                scrollBehavior = scroll,
            )
        },
    ) { pad ->
        key(resetKey) {
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(pad)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                IslandPreview()

                SectionCard("Setup") {
                    PermissionRow(
                        title = "Draw the island",
                        desc = "Turn on Nesos under Accessibility → Downloaded apps. It's the only way an app can draw over the status bar.",
                        granted = a11y,
                    ) {
                        ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                    HorizontalDivider(Modifier.padding(vertical = 8.dp))
                    PermissionRow(
                        title = "Notifications & music",
                        desc = "Notification access lets the island show alerts and control what's playing.",
                        granted = notif,
                    ) {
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
                    if (!a11y || !notif) {
                        Spacer(Modifier.height(10.dp))
                        Hint(
                            "Switch greyed out? Android blocks these for apps installed outside the Play Store. " +
                                "Open App info, tap ⋮ in the top corner, choose \"Allow restricted settings\", then try again."
                        )
                        TextButton(onClick = {
                            ctx.startActivity(
                                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}"))
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }) { Text("Open App info") }
                    }
                }

                SectionCard("Try it") {
                    Hint("Show a sample on the island to check how it looks.")
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(enabled = a11y, onClick = { IslandService.instance?.demoNotification() }) { Text("Alert") }
                        FilledTonalButton(enabled = a11y, onClick = { IslandService.instance?.demoCharging() }) { Text("Charging") }
                        FilledTonalButton(enabled = a11y, onClick = { IslandService.instance?.demoSilent() }) { Text("Silent") }
                    }
                }

                SectionCard("Island") {
                    PrefSwitch("Island on", "Show the island at all", Prefs.ENABLED)
                    PrefSwitch("Hide when idle", "Only appear when something's happening", Prefs.HIDE_IDLE)
                    PrefChoice(
                        "Outline", Prefs.OUTLINE,
                        listOf("none" to "None", "subtle" to "Subtle", "album" to "Album colour"),
                    )
                    PrefSlider("Text size", Prefs.TEXT_SCALE, 0.8f..1.3f) { "${(it * 100).roundToInt()}%" }
                }

                SectionCard("Size & position") {
                    Hint("The island centres on your front camera automatically. Fine-tune it here and watch it move live.")
                    Spacer(Modifier.height(6.dp))
                    PrefSlider("Width", Prefs.WIDTH, 60f..200f) { "${it.roundToInt()} dp" }
                    PrefSlider("Height", Prefs.HEIGHT, 20f..48f) { "${it.roundToInt()} dp" }
                    PrefSlider("Move up / down", Prefs.OFFSET_Y, -20f..40f) { "${it.roundToInt()} dp" }
                    PrefSlider("Move left / right", Prefs.OFFSET_X, -80f..80f) { "${it.roundToInt()} dp" }
                    PrefSlider("Music pill width", Prefs.MUSIC_EXTRA, 10f..70f) { "+${it.roundToInt()} dp each side" }
                    PrefSlider("Card edge gap", Prefs.EDGE_MARGIN, 4f..40f) { "${it.roundToInt()} dp" }
                    OutlinedButton(onClick = {
                        Prefs.resetLayout(ctx)
                        resetKey++
                    }) { Text("Reset size & position") }
                }

                SectionCard("Animation") {
                    PrefSwitch("Bouncy", "A little spring when the island opens. Off is smoother.", Prefs.BOUNCY)
                    PrefSlider("Speed", Prefs.ANIM_SPEED, 0.5f..2f) {
                        when {
                            it < 0.8f -> "Relaxed"
                            it > 1.3f -> "Snappy"
                            else -> "Normal"
                        }
                    }
                }

                SectionCard("Music") {
                    PrefSwitch("Now playing", "Show what's playing on the island", Prefs.MEDIA)
                    PrefChoice("Pill shows", Prefs.ART_IN_PILL, listOf("true" to "Album art", "false" to "App icon"), isBool = true)
                    PrefSwitch("Waveform", "Moving bars while music plays", Prefs.WAVEFORM)
                    PrefChoice("Waveform colour", Prefs.WAVE_ALBUM_COLOR, listOf("true" to "Album", "false" to "White"), isBool = true)
                    PrefSwitch("Colour the player", "Tint the big player with the album's colour", Prefs.PLAYER_TINT)
                    PrefChoice(
                        "Tapping the music pill", Prefs.TAP_MUSIC,
                        listOf("player" to "Player", "playpause" to "Pause", "app" to "Open app"),
                    )
                    PrefSlider("Player closes after", Prefs.PLAYER_SECONDS, 4f..30f) { "${it.roundToInt()} s" }
                    PrefSlider("Keep after pausing", Prefs.PAUSE_LINGER, 0f..60f) {
                        if (it < 1f) "Hide at once" else "${it.roundToInt()} s"
                    }
                }

                SectionCard("Notifications") {
                    PrefSwitch("Notifications", "Drop new notifications down from the camera", Prefs.NOTIFICATIONS)
                    PrefSwitch("Show message", "Include the message, not just who it's from", Prefs.NOTIF_TEXT)
                    PrefSwitch("Show app name", "Small app name beside the camera", Prefs.NOTIF_APPNAME)
                    PrefSwitch("Hide content when locked", "Show only the app name on the lock screen", Prefs.PRIVATE_LOCK)
                    PrefSwitch("Follow Do Not Disturb", "Stay quiet for anything Do Not Disturb silences", Prefs.RESPECT_DND)
                    PrefSlider("Show for", Prefs.NOTIF_SECONDS, 2f..10f, steps = 7) { "${it.roundToInt()} s" }
                    val count = remember(pickApps) { Prefs.set(ctx, Prefs.EXCLUDED).size }
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { pickApps = true }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Hidden apps", style = MaterialTheme.typography.titleSmall)
                            Hint(if (count == 0) "Every app can pop up" else "$count app${if (count == 1) "" else "s"} won't pop up")
                        }
                        TextButton(onClick = { pickApps = true }) { Text("Choose") }
                    }
                }

                SectionCard("Battery & sound") {
                    PrefSwitch("Charging", "Show when you plug in", Prefs.CHARGE_ALERT)
                    PrefSwitch("Unplugged", "Show when you unplug", Prefs.UNPLUG_ALERT)
                    PrefSwitch("Low battery", "Warn at 20%, 10% and 5%", Prefs.LOW_BATTERY)
                    PrefSwitch("Battery while charging", "Keep the charge level on the island while plugged in", Prefs.CHARGE_PILL)
                    PrefSwitch("Ring mode", "Show when you switch to silent, vibrate or ring", Prefs.RINGER_ALERT)
                }

                SectionCard("Behaviour") {
                    PrefSwitch("Hide in landscape", "Keep it out of games and videos turned sideways", Prefs.HIDE_LANDSCAPE)
                    PrefSwitch("Hide in full screen (beta)", "Disappear when an app hides the status bar", Prefs.HIDE_FULLSCREEN)
                    PrefSwitch("Hide on lock screen", "No island until you unlock", Prefs.HIDE_LOCKED)
                    PrefSwitch("Haptics", "A tap you can feel when the island opens", Prefs.HAPTICS)
                    PrefChoice(
                        "Haptic strength", Prefs.HAPTIC_STRENGTH,
                        listOf("light" to "Light", "medium" to "Medium", "strong" to "Strong"),
                    )
                    PrefChoice(
                        "Long-press the island", Prefs.LONG_PRESS,
                        listOf("settings" to "Open Nesos", "none" to "Nothing"),
                    )
                }

                SectionCard("Using the island") {
                    Tip("Tap", "the music pill to open the player")
                    Tip("Swipe down", "on the island to open the player")
                    Tip("Drag", "the progress bar in the player to skip through a song")
                    Tip("Swipe up", "to tuck a notification or the player away")
                    Tip("Tap a notification", "to open it")
                    Tip("Long-press", "the music pill to open the app that's playing")
                }

                OutlinedButton(
                    onClick = { confirmReset = true },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Reset all settings") }

                Spacer(Modifier.height(24.dp))
            }
        }
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("Reset all settings?") },
            text = { Text("Everything goes back to how it was when you installed Nesos. Your hidden apps list is kept.") },
            confirmButton = {
                TextButton(onClick = {
                    Prefs.resetAll(ctx)
                    confirmReset = false
                    resetKey++
                }) { Text("Reset") }
            },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Cancel") } },
        )
    }

    if (pickApps) AppPicker(onDone = { pickApps = false })
}

private class AppEntry(val pkg: String, val label: String, val icon: ImageBitmap?)

private fun loadApps(ctx: Context): List<AppEntry> {
    val pm = ctx.packageManager
    val launch = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    val size = (ctx.resources.displayMetrics.density * 36).toInt()
    return pm.queryIntentActivities(launch, 0)
        .map { it.activityInfo.packageName }
        .distinct()
        .filter { it != ctx.packageName }
        .map { pkg ->
            val label = try {
                pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
            } catch (_: Exception) {
                pkg
            }
            val icon = try {
                pm.getApplicationIcon(pkg).toBitmap(size, size).asImageBitmap()
            } catch (_: Exception) {
                null
            }
            AppEntry(pkg, label, icon)
        }
        .sortedBy { it.label.lowercase() }
}

@Composable
private fun AppPicker(onDone: () -> Unit) {
    val ctx = LocalContext.current
    var chosen by remember { mutableStateOf(Prefs.set(ctx, Prefs.EXCLUDED)) }
    val apps by produceState<List<AppEntry>?>(initialValue = null) {
        value = withContext(Dispatchers.Default) { loadApps(ctx) }
    }
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text("Hidden apps") },
        text = {
            val list = apps
            if (list == null) {
                Box(Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else {
                LazyColumn(Modifier.heightIn(max = 460.dp)) {
                    items(list, key = { it.pkg }) { app ->
                        val on = app.pkg in chosen
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable {
                                    chosen = if (on) chosen - app.pkg else chosen + app.pkg
                                    Prefs.setSet(ctx, Prefs.EXCLUDED, chosen)
                                }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val icon = app.icon
                            if (icon != null) Image(icon, contentDescription = null, modifier = Modifier.size(32.dp))
                            else Spacer(Modifier.size(32.dp))
                            Spacer(Modifier.width(12.dp))
                            Text(app.label, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            Checkbox(checked = on, onCheckedChange = {
                                chosen = if (it) chosen + app.pkg else chosen - app.pkg
                                Prefs.setSet(ctx, Prefs.EXCLUDED, chosen)
                            })
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDone) { Text("Done") } },
    )
}

@Composable
private fun IslandPreview() {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(top = 4.dp)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(28.dp))
            .padding(vertical = 26.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier
                .width(150.dp)
                .height(34.dp)
                .background(Color.Black, RoundedCornerShape(17.dp))
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(24.dp)
                    .background(Color(0xFF7C5CFF), RoundedCornerShape(7.dp))
            )
            Spacer(Modifier.weight(1f))
            Box(
                Modifier
                    .size(12.dp)
                    .background(Color(0xFF1E1E26), CircleShape)
            )
            Spacer(Modifier.weight(1f))
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                listOf(9, 16, 12, 6).forEach { h ->
                    Box(
                        Modifier
                            .width(2.6.dp)
                            .height(h.dp)
                            .background(Color(0xFFB9A8FF), RoundedCornerShape(2.dp))
                    )
                }
            }
            Spacer(Modifier.width(3.dp))
        }
    }
}

@Composable
private fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun SectionCard(title: String, content: @Composable () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(18.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(8.dp))
            content()
        }
    }
}

@Composable
private fun PermissionRow(title: String, desc: String, granted: Boolean, onClick: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Hint(desc)
        }
        Spacer(Modifier.width(12.dp))
        if (granted) {
            Text(
                "On",
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 12.dp),
            )
        } else {
            Button(onClick = onClick) { Text("Turn on") }
        }
    }
}

@Composable
private fun PrefSwitch(title: String, desc: String, key: String) {
    val ctx = LocalContext.current
    var on by remember { mutableStateOf(Prefs.bool(ctx, key)) }
    Row(
        Modifier
            .fillMaxWidth()
            .clickable {
                on = !on
                Prefs.setBool(ctx, key, on)
            }
            .padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Hint(desc)
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = on, onCheckedChange = {
            on = it
            Prefs.setBool(ctx, key, it)
        })
    }
}

/** A row of segmented buttons. With isBool the options are "true"/"false" and saved as a switch. */
@Composable
private fun PrefChoice(title: String, key: String, options: List<Pair<String, String>>, isBool: Boolean = false) {
    val ctx = LocalContext.current
    var value by remember {
        mutableStateOf(if (isBool) Prefs.bool(ctx, key).toString() else Prefs.str(ctx, key))
    }
    Column(Modifier.padding(vertical = 7.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(6.dp))
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            options.forEachIndexed { i, (v, label) ->
                SegmentedButton(
                    selected = value == v,
                    onClick = {
                        value = v
                        if (isBool) Prefs.setBool(ctx, key, v == "true") else Prefs.setStr(ctx, key, v)
                    },
                    shape = SegmentedButtonDefaults.itemShape(index = i, count = options.size),
                    icon = {},
                ) { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
        }
    }
}

@Composable
private fun PrefSlider(
    title: String,
    key: String,
    range: ClosedFloatingPointRange<Float>,
    steps: Int = 0,
    label: (Float) -> String,
) {
    val ctx = LocalContext.current
    var v by remember { mutableFloatStateOf(Prefs.float(ctx, key).coerceIn(range.start, range.endInclusive)) }
    Column(Modifier.padding(vertical = 2.dp)) {
        Row(Modifier.padding(top = 4.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Hint(label(v))
        }
        Slider(
            value = v,
            onValueChange = {
                v = it
                Prefs.setFloat(ctx, key, it)
            },
            valueRange = range,
            steps = steps,
        )
    }
}

@Composable
private fun Tip(action: String, rest: String) {
    Row(Modifier.padding(vertical = 4.dp)) {
        Text("$action ", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
        Text(
            rest,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
    }
}
