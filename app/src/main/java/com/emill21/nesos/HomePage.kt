package com.emill21.nesos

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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.sin

@Composable
fun HomePage(pad: PaddingValues, resumeTick: Int, open: (Page) -> Unit) {
    val ctx = LocalContext.current
    val a11y = remember(resumeTick) { accessibilityOn(ctx) }
    val notif = remember(resumeTick) { notificationsOn(ctx) }

    Column(
        Modifier
            .fillMaxSize()
            .padding(pad)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        HeroCard(a11y && notif)

        if (!a11y || !notif) {
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.onErrorContainer)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            "Finish setting up",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        buildString {
                            if (!a11y) append("Nesos needs its accessibility service to draw the island. ")
                            if (!notif) append("Notification access lets it show alerts and music.")
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = { open(Page.ABOUT) }) { Text("Set up now") }
                }
            }
        }

        // Quick "try it" chips.
        Column {
            Text(
                "Try it",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 20.dp, bottom = 8.dp),
            )
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TryChip("Notification", Icons.Rounded.Notifications, a11y) { IslandService.instance?.demoNotification() }
                TryChip("Charging", Icons.Rounded.BatteryChargingFull, a11y) { IslandService.instance?.demoCharging() }
                TryChip("Timer", Icons.Rounded.Timer, a11y) { IslandService.instance?.demoTimer() }
                TryChip("Silent", Icons.Rounded.NotificationsOff, a11y) { IslandService.instance?.demoSilent() }
            }
        }

        CategoryGroup("Look & feel", listOf(Page.APPEARANCE, Page.LAYOUT, Page.ANIMATION), open)
        CategoryGroup("What it shows", listOf(Page.MUSIC, Page.NOTIFICATIONS, Page.LIVE, Page.BATTERY, Page.ALERTS), open)
        CategoryGroup("Control", listOf(Page.BEHAVIOUR, Page.GESTURES, Page.ABOUT), open)
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun TryChip(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, enabled: Boolean, onClick: () -> Unit) {
    AssistChip(
        onClick = onClick,
        enabled = enabled,
        label = { Text(label) },
        leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(AssistChipDefaults.IconSize)) },
        shape = RoundedCornerShape(14.dp),
    )
}

@Composable
private fun CategoryGroup(title: String, pages: List<Page>, open: (Page) -> Unit) {
    Section(title) {
        pages.forEachIndexed { i, p ->
            NavRow(p.icon, p.color, p.title, p.subtitle) { open(p) }
            if (i < pages.size - 1) RowDivider()
        }
    }
}

@Composable
private fun HeroCard(ready: Boolean) {
    val ctx = LocalContext.current
    var on by remember { mutableStateOf(Prefs.bool(ctx, Prefs.ENABLED)) }
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(32.dp),
        color = Color.Transparent,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            Modifier
                .background(
                    Brush.linearGradient(listOf(scheme.primaryContainer, scheme.tertiaryContainer)),
                    RoundedCornerShape(32.dp),
                )
                .padding(20.dp)
        ) {
            IslandPreview()
            Spacer(Modifier.height(18.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        if (on) "Island is on" else "Island is off",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.onPrimaryContainer,
                    )
                    Text(
                        if (ready) "Everything's set up" else "A couple of permissions needed",
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onPrimaryContainer.copy(alpha = 0.75f),
                    )
                }
                Switch(checked = on, onCheckedChange = {
                    on = it
                    Prefs.setBool(ctx, Prefs.ENABLED, it)
                })
            }
        }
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
