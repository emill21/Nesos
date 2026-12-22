package com.emill21.nesos

import android.accessibilityservice.AccessibilityService
import android.app.NotificationManager
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.graphics.drawable.ColorDrawable
import android.media.AudioManager
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.DoNotDisturbOn
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.material.icons.rounded.NetworkCell
import androidx.compose.material.icons.rounded.Screenshot
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Quick toggles: swipe down on the resting island and it stretches open into a drawer of switches. */
class TogglesActivity : ComponentActivity() {

    @Suppress("DEPRECATION")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setBackgroundDrawable(ColorDrawable(android.graphics.Color.TRANSPARENT))
        window.attributes = window.attributes.apply {
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
        if (Build.VERSION.SDK_INT >= 34) overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, 0, 0)
        overridePendingTransition(0, 0)
        val geo = IslandService.instance?.noteGeometry()
        setContent { NesosTheme { TogglesCard(geo) { finish() } } }
    }

    override fun onStop() {
        super.onStop()
        IslandService.instance?.setNoteOpen(false)
        if (!isChangingConfigurations) finish()
    }

    override fun onDestroy() {
        IslandService.instance?.setNoteOpen(false)
        super.onDestroy()
    }

    @Suppress("DEPRECATION")
    override fun finish() {
        if (Build.VERSION.SDK_INT >= 34) overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        super.finish()
        overridePendingTransition(0, 0)
    }
}

private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t

private class Toggle(
    val label: String,
    val icon: ImageVector,
    val color: Color,
    /** Settings screen a long-press opens, like Android's own quick settings tiles. */
    val settings: String?,
    /** On/off right now, or null for a button that just does something. */
    val state: (Context) -> Boolean?,
    /** What a tap does. Return true to close the drawer afterwards. */
    val tap: (Context) -> Boolean,
)

private fun openPanel(ctx: Context, action: String) {
    runCatching { ctx.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

private val toggles = listOf(
    Toggle("Flashlight", Icons.Rounded.FlashlightOn, Color(0xFFFFD60A), null, { IslandService.instance?.isTorchOn }) {
        IslandService.instance?.toggleTorch(); false
    },
    Toggle("Wi-Fi", Icons.Rounded.Wifi, Color(0xFF0A84FF), Settings.ACTION_WIFI_SETTINGS, { it.getSystemService(WifiManager::class.java)?.isWifiEnabled }) {
        openPanel(it, if (Build.VERSION.SDK_INT >= 29) Settings.Panel.ACTION_WIFI else Settings.ACTION_WIFI_SETTINGS); true
    },
    Toggle("Internet", Icons.Rounded.NetworkCell, Color(0xFF30D158), Settings.ACTION_WIRELESS_SETTINGS, { null }) {
        openPanel(it, if (Build.VERSION.SDK_INT >= 29) Settings.Panel.ACTION_INTERNET_CONNECTIVITY else Settings.ACTION_WIRELESS_SETTINGS); true
    },
    Toggle("Bluetooth", Icons.Rounded.Bluetooth, Color(0xFF0A84FF), Settings.ACTION_BLUETOOTH_SETTINGS, {
        runCatching { it.getSystemService(BluetoothManager::class.java)?.adapter?.isEnabled }.getOrNull()
    }) {
        openPanel(it, Settings.ACTION_BLUETOOTH_SETTINGS); true
    },
    Toggle("Do not disturb", Icons.Rounded.DoNotDisturbOn, Color(0xFF5E5CE6), "android.settings.ZEN_MODE_SETTINGS", {
        it.getSystemService(NotificationManager::class.java)?.currentInterruptionFilter.let { f ->
            f != null && f != NotificationManager.INTERRUPTION_FILTER_ALL && f != NotificationManager.INTERRUPTION_FILTER_UNKNOWN
        }
    }) { ctx ->
        val nm = ctx.getSystemService(NotificationManager::class.java)
        val on = nm?.currentInterruptionFilter.let { it != null && it != NotificationManager.INTERRUPTION_FILTER_ALL }
        val want = if (on) NotificationManager.INTERRUPTION_FILTER_ALL else NotificationManager.INTERRUPTION_FILTER_PRIORITY
        val listener = NotifListener.instance
        if (listener != null) {
            runCatching { listener.requestInterruptionFilter(if (on) android.service.notification.NotificationListenerService.INTERRUPTION_FILTER_ALL else android.service.notification.NotificationListenerService.INTERRUPTION_FILTER_PRIORITY) }
            false
        } else if (nm?.isNotificationPolicyAccessGranted == true) {
            nm.setInterruptionFilter(want); false
        } else {
            openPanel(ctx, Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS); true
        }
    },
    Toggle("Sound", Icons.AutoMirrored.Rounded.VolumeUp, Color(0xFFFF9F0A), Settings.ACTION_SOUND_SETTINGS, {
        it.getSystemService(AudioManager::class.java)?.ringerMode == AudioManager.RINGER_MODE_NORMAL
    }) { ctx ->
        val am = ctx.getSystemService(AudioManager::class.java)
        if (am != null) runCatching {
            am.ringerMode = if (am.ringerMode == AudioManager.RINGER_MODE_NORMAL) AudioManager.RINGER_MODE_VIBRATE else AudioManager.RINGER_MODE_NORMAL
        }
        false
    },
    Toggle("Auto-rotate", Icons.Rounded.ScreenRotation, Color(0xFF64D2FF), Settings.ACTION_DISPLAY_SETTINGS, {
        runCatching { Settings.System.getInt(it.contentResolver, Settings.System.ACCELEROMETER_ROTATION) == 1 }.getOrNull()
    }) { ctx ->
        if (Settings.System.canWrite(ctx)) {
            val on = Settings.System.getInt(ctx.contentResolver, Settings.System.ACCELEROMETER_ROTATION, 0) == 1
            runCatching { Settings.System.putInt(ctx.contentResolver, Settings.System.ACCELEROMETER_ROTATION, if (on) 0 else 1) }
            false
        } else {
            runCatching {
                ctx.startActivity(
                    Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${ctx.packageName}"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
            true
        }
    },
    Toggle("Battery Saver", Icons.Rounded.BatterySaver, Color(0xFFFFCC00), Settings.ACTION_BATTERY_SAVER_SETTINGS, { it.getSystemService(PowerManager::class.java)?.isPowerSaveMode }) {
        openPanel(it, Settings.ACTION_BATTERY_SAVER_SETTINGS); true
    },
    Toggle("Screenshot", Icons.Rounded.Screenshot, Color(0xFFBF5AF2), null, { null }) {
        IslandService.instance?.globalAction(AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT, 650L); true
    },
    Toggle("Quick note", Icons.Rounded.EditNote, Color(0xFFFF8A65), null, { null }) { ctx ->
        IslandService.instance?.let { s ->
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                runCatching {
                    s.startActivity(Intent(s, NoteActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION))
                }
            }, 450L)
        }
        true
    },
    Toggle("Lock", Icons.Rounded.Lock, Color(0xFF8E8E93), null, { null }) {
        IslandService.instance?.globalAction(AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN, 450L); true
    },
    Toggle("Quick settings", Icons.Rounded.Settings, Color(0xFF8E8E93), Settings.ACTION_SETTINGS, { null }) {
        IslandService.instance?.globalAction(AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS, 400L); true
    },
)

@Composable
private fun TogglesCard(geo: FloatArray?, onClosed: () -> Unit) {
    val ctx = LocalContext.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val screenW = ctx.resources.displayMetrics.widthPixels.toFloat()
    val g = geo ?: with(density) {
        val w = 120.dp.toPx()
        floatArrayOf(
            screenW / 2 - w / 2, 10.dp.toPx(), screenW / 2 + w / 2, 44.dp.toPx(), 17.dp.toPx(),
            12.dp.toPx(), 56.dp.toPx(), screenW - 24.dp.toPx(), 36.dp.toPx(),
        )
    }
    val endW = g[7]

    var originX by remember { mutableFloatStateOf(0f) }
    var originY by remember { mutableFloatStateOf(0f) }
    var contentH by remember { mutableFloatStateOf(with(density) { 260.dp.toPx() }) }
    val progress = remember { Animatable(0f) }
    var closing by remember { mutableStateOf(false) }
    var gone by remember { mutableStateOf(false) }
    var tick by remember { mutableIntStateOf(0) }

    val close: () -> Unit = {
        if (!closing) {
            closing = true
            scope.launch {
                progress.animateTo(0f, spring(dampingRatio = 1f, stiffness = 420f))
                gone = true
                IslandService.instance?.setNoteOpen(false)
                withFrameNanos { }
                withFrameNanos { }
                onClosed()
            }
        }
    }

    LaunchedEffect(Unit) {
        withFrameNanos { }
        withFrameNanos { }
        IslandService.instance?.setNoteOpen(true)
        launch { progress.animateTo(1f, spring(dampingRatio = 0.8f, stiffness = 260f)) }
        while (true) {
            delay(400)
            tick++
        }
    }
    BackHandler { close() }

    if (gone) return
    val p = progress.value
    val pc = p.coerceIn(0f, 1.2f)
    val x = lerp(g[0], g[5], pc) - originX
    val y = lerp(g[1], g[6], pc) - originY
    val w = lerp(g[2] - g[0], endW, pc).coerceAtLeast(1f)
    val h = lerp(g[3] - g[1], contentH, pc).coerceAtLeast(1f)
    val r = lerp(g[4], g[8], p.coerceIn(0f, 1f))
    val contentAlpha = ((p - 0.45f) / 0.5f).coerceIn(0f, 1f)
    val noRipple = remember { MutableInteractionSource() }
    val dark = if (Build.VERSION.SDK_INT >= 31) dynamicDarkColorScheme(ctx) else darkColorScheme()

    Box(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned {
                val o = it.positionOnScreen()
                originX = o.x
                originY = o.y
            }
            .background(Color.Black.copy(alpha = 0.32f * p.coerceIn(0f, 1f)))
            .clickable(interactionSource = noRipple, indication = null) { close() },
    ) {
        Box(
            Modifier
                .offset { IntOffset(x.roundToInt(), y.roundToInt()) }
                .size(with(density) { w.toDp() }, with(density) { h.toDp() })
                .clip(RoundedCornerShape(with(density) { r.toDp() }))
                .background(Color.Black)
                .clickable(interactionSource = noRipple, indication = null) {},
        ) {
            MaterialTheme(colorScheme = dark.copy(surface = Color.Black, background = Color.Black)) {
                Column(
                    Modifier
                        .wrapContentSize(Alignment.TopCenter, unbounded = true)
                        .requiredWidth(with(density) { endW.toDp() })
                        .onSizeChanged { contentH = it.height.toFloat() }
                        .alpha(contentAlpha)
                        .padding(horizontal = 12.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    NowPlayingRow(tick)
                    toggles.chunked(4).forEach { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                            row.forEach { t ->
                                ToggleTile(
                                    t, tick,
                                    onTap = { if (t.tap(ctx)) close() else tick++ },
                                    onLong = t.settings?.let { act ->
                                        {
                                            openPanel(ctx, act)
                                            close()
                                        }
                                    },
                                )
                            }
                        }
                    }
                    Text(
                        "Long-press a tile for its settings",
                        color = Color.White.copy(alpha = 0.4f), fontSize = 11.sp,
                        modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

/** Music controls at the top of the drawer, when something's playing or paused. */
@Composable
private fun NowPlayingRow(tick: Int) {
    val m = remember(tick) { IslandService.instance?.currentMedia() } ?: return
    val mw = IslandService.instance?.mediaControls()
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Color(0xFF16161A))
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val art = m.art ?: m.appIcon
        if (art != null) {
            androidx.compose.foundation.Image(
                art.asImageBitmap(), contentDescription = null,
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = Modifier.size(42.dp).clip(RoundedCornerShape(10.dp)),
            )
        } else {
            Box(Modifier.size(42.dp).clip(RoundedCornerShape(10.dp)).background(Color(m.accent)))
        }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(m.title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (m.artist.isNotBlank()) {
                Text(m.artist, color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        val btn = Modifier.size(40.dp).clip(CircleShape)
        Box(btn.clickable { mw?.previous() }, contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous", tint = Color.White)
        }
        Box(btn.clickable { mw?.playPause() }, contentAlignment = Alignment.Center) {
            Icon(if (m.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, contentDescription = if (m.playing) "Pause" else "Play", tint = Color.White)
        }
        Box(btn.clickable { mw?.next() }, contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.SkipNext, contentDescription = "Next", tint = Color.White)
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun ToggleTile(t: Toggle, tick: Int, onTap: () -> Unit, onLong: (() -> Unit)?) {
    val ctx = LocalContext.current
    val on = remember(tick) { runCatching { t.state(ctx) }.getOrNull() }
    val bg by animateColorAsState(
        when (on) {
            true -> t.color
            false -> Color(0xFF26262B)
            null -> Color(0xFF26262B)
        },
        label = "tile",
    )
    val fg = if (on == true) Color.Black else if (on == null) t.color else Color.White
    Column(
        Modifier
            .size(width = 76.dp, height = 82.dp)
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(onClick = onTap, onLongClick = onLong),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(Modifier.size(52.dp).clip(CircleShape).background(bg), contentAlignment = Alignment.Center) {
            Icon(t.icon, contentDescription = t.label, tint = fg, modifier = Modifier.size(24.dp))
        }
        Text(
            t.label,
            color = Color.White.copy(alpha = 0.85f),
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
}
