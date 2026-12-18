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
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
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
    return enabled.split(':').any {
        ComponentName.unflattenFromString(it) == me
    }
}

private fun notificationsOn(ctx: Context): Boolean =
    NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(resumeTick: Int) {
    val ctx = LocalContext.current
    // Re-read permission status every time the user comes back from Settings.
    val a11y = remember(resumeTick) { accessibilityOn(ctx) }
    val notif = remember(resumeTick) { notificationsOn(ctx) }
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                title = { Text("Nesos", fontWeight = FontWeight.SemiBold) },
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
            IslandPreview()

            Text(
                "A Dynamic Island for your phone. It wraps around your front camera and shows " +
                    "notifications, what's playing, charging and ring mode.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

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
                    Text(
                        "Switch greyed out? Android blocks these for apps installed outside the Play Store. " +
                            "Open App info, tap ⋮ in the top corner, choose \"Allow restricted settings\", then try again.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                Text(
                    "Use these to check the island lines up with your camera.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FilledTonalButton(
                        enabled = a11y,
                        onClick = { IslandService.instance?.demoNotification() },
                    ) { Text("Notification") }
                    FilledTonalButton(
                        enabled = a11y,
                        onClick = { IslandService.instance?.demoCharging() },
                    ) { Text("Charging") }
                }
            }

            SectionCard("Show on the island") {
                PrefSwitch("Island on", "Show the island at all", Prefs.ENABLED)
                PrefSwitch("Notifications", "Drop down new notifications", Prefs.NOTIFICATIONS)
                PrefSwitch("Now playing", "Album art and live waveform; tap to open the player", Prefs.MEDIA)
                PrefSwitch("Charging & ring mode", "Brief alerts when you plug in or switch to silent", Prefs.SYSTEM_ALERTS)
                PrefSwitch("Hide content when locked", "Show only the app name on the lock screen", Prefs.PRIVATE_LOCK)
                PrefSlider("Notification time", Prefs.NOTIF_SECONDS, 2f..8f, steps = 5) { "${it.roundToInt()} s" }
            }

            SectionCard("Behaviour") {
                PrefSwitch("Hide when idle", "Only appear when something's happening", Prefs.HIDE_IDLE)
                PrefSwitch("Hide in landscape", "Keep it out of games and videos turned sideways", Prefs.HIDE_LANDSCAPE)
                PrefSwitch("Hide in full screen (beta)", "Disappear when an app hides the status bar", Prefs.HIDE_FULLSCREEN)
                PrefSwitch("Haptics", "A light tap when the island opens", Prefs.HAPTICS)
            }

            var layoutKey by remember { mutableIntStateOf(0) }
            SectionCard("Size & position") {
                Text(
                    "The island centres on your front camera automatically. Fine-tune it here and watch it move live.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
                androidx.compose.runtime.key(layoutKey) {
                    PrefSlider("Width", Prefs.WIDTH, 60f..200f) { "${it.roundToInt()} dp" }
                    PrefSlider("Height", Prefs.HEIGHT, 20f..48f) { "${it.roundToInt()} dp" }
                    PrefSlider("Move up / down", Prefs.OFFSET_Y, -20f..40f) { "${it.roundToInt()} dp" }
                    PrefSlider("Move left / right", Prefs.OFFSET_X, -80f..80f) { "${it.roundToInt()} dp" }
                }
                OutlinedButton(onClick = {
                    Prefs.resetLayout(ctx)
                    layoutKey++
                }) { Text("Reset size & position") }
            }

            SectionCard("Using the island") {
                Tip("Tap", "the music island to open the full player")
                Tip("Swipe down", "on the music island to open the player too")
                Tip("Swipe up", "to tuck a notification or the player away")
                Tip("Tap a notification", "to open it")
                Tip("Long-press", "the music island to open the app playing; anywhere else opens these settings")
            }
            Spacer(Modifier.height(24.dp))
        }
    }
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
                .width(200.dp)
                .height(36.dp)
                .background(Color.Black, RoundedCornerShape(18.dp))
                .padding(horizontal = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(22.dp)
                    .background(Color(0xFF7C5CFF), RoundedCornerShape(6.dp))
            )
            Spacer(Modifier.weight(1f))
            Box(
                Modifier
                    .size(12.dp)
                    .background(Color(0xFF1E1E26), CircleShape)
            )
            Spacer(Modifier.weight(1f))
            Row(horizontalArrangement = Arrangement.spacedBy(2.5.dp), verticalAlignment = Alignment.CenterVertically) {
                listOf(10, 18, 13, 7).forEach { h ->
                    Box(
                        Modifier
                            .width(3.dp)
                            .height(h.dp)
                            .background(Color(0xFFB9A8FF), RoundedCornerShape(2.dp))
                    )
                }
            }
        }
    }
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
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun PermissionRow(title: String, desc: String, granted: Boolean, onClick: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                desc,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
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
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = on, onCheckedChange = {
            on = it
            Prefs.setBool(ctx, key, it)
        })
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
    var v by remember { mutableFloatStateOf(Prefs.float(ctx, key)) }
    Column(Modifier.padding(vertical = 2.dp)) {
        Row {
            Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Text(label(v), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
