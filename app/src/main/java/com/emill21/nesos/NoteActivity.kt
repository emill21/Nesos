package com.emill21.nesos

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Capsule Notes: the island stretches open into a note card, just like the music player.
 * (This screen draws the card so the keyboard can type into it; the island hides meanwhile.)
 */
class NoteActivity : ComponentActivity() {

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

        if (Build.VERSION.SDK_INT >= 34) {
            overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, 0, 0)
        }
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
        val geo = IslandService.instance?.noteGeometry()
        // The island stays put until the card's first frame is on screen, then hands over,
        // so there's no blank moment between the two.
        setContent {
            NesosTheme {
                NoteCard(geo) { finish() }
            }
        }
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
        if (Build.VERSION.SDK_INT >= 34) {
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        }
        super.finish()
        // The card already shrank back into the island; no window animation on top.
        overridePendingTransition(0, 0)
    }
}

private fun mix(a: Float, b: Float, t: Float) = a + (b - a) * t

@Composable
private fun NoteCard(geo: FloatArray?, onClosed: () -> Unit) {
    val ctx = LocalContext.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    val screenW = ctx.resources.displayMetrics.widthPixels.toFloat()

    // Start = the island as it is now; end = a card where the music player would drop.
    val g = geo ?: with(density) {
        val w = 120.dp.toPx()
        val cw = screenW - 24.dp.toPx()
        floatArrayOf(
            screenW / 2 - w / 2, 10.dp.toPx(), screenW / 2 + w / 2, 44.dp.toPx(), 17.dp.toPx(),
            12.dp.toPx(), 56.dp.toPx(), cw, 36.dp.toPx(),
        )
    }
    val startL = g[0]
    val startT = g[1]
    val startW = g[2] - g[0]
    val startH = g[3] - g[1]
    val startR = g[4]
    val endL = g[5]
    val endT = g[6]
    val endW = g[7]
    val endR = g[8]

    var originX by remember { mutableFloatStateOf(0f) }
    var originY by remember { mutableFloatStateOf(0f) }
    var contentH by remember { mutableFloatStateOf(with(density) { 250.dp.toPx() }) }
    val progress = remember { Animatable(0f) }
    var closing by remember { mutableStateOf(false) }
    var gone by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf(false) }

    var text by remember { mutableStateOf("") }
    var listMode by remember { mutableStateOf(false) }
    var since by remember { mutableLongStateOf(VoiceNoteService.recordingSince()) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var problem by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    val recording = since > 0L

    val close: () -> Unit = {
        if (!closing) {
            closing = true
            keyboard?.hide()
            scope.launch {
                progress.animateTo(0f, spring(dampingRatio = 1f, stiffness = 420f))
                // Hand back to the island right where the card ended, and make this window
                // fully see-through before it closes, so no closing animation can be seen.
                gone = true
                IslandService.instance?.setNoteOpen(false)
                if (saved) {
                    val svc = IslandService.instance
                    android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ svc?.noteSaved() }, 160L)
                }
                androidx.compose.runtime.withFrameNanos { }
                androidx.compose.runtime.withFrameNanos { }
                onClosed()
            }
        }
    }

    LaunchedEffect(Unit) {
        androidx.compose.runtime.withFrameNanos { }
        androidx.compose.runtime.withFrameNanos { }
        IslandService.instance?.setNoteOpen(true)
        launch { progress.animateTo(1f, spring(dampingRatio = 0.8f, stiffness = 260f)) }
        delay(320)
        if (VoiceNoteService.recordingSince() == 0L) {
            runCatching { focus.requestFocus() }
            keyboard?.show()
        }
        while (true) {
            delay(250)
            now = System.currentTimeMillis()
            since = VoiceNoteService.recordingSince()
        }
    }
    BackHandler { close() }

    val startRecording: () -> Unit = {
        problem = ""
        VoiceNoteService.pendingText = text
        try {
            VoiceNoteService.start(ctx)
        } catch (_: Exception) {
            problem = "Couldn't start recording."
        }
        Unit
    }
    val mic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) {
            startRecording()
        } else {
            problem = "Nesos needs the microphone to record voice notes."
        }
    }
    val save: () -> Unit = {
        if (recording) {
            // The recording keeps whatever was typed.
            VoiceNoteService.pendingText = text
            VoiceNoteService.stopNow()
        } else if (text.isNotBlank() && text.lines().any { it.removePrefix(Checklist.OPEN).isNotBlank() }) {
            val t = System.currentTimeMillis()
            // Drop empty checklist items before saving.
            val clean = text.lines().filter { it.removePrefix(Checklist.OPEN).isNotBlank() }.joinToString("\n").trim()
            NotesStore.add(ctx, Note(id = t, created = t, text = clean))
            saved = true
        }
        close()
    }

    val p = progress.value
    val pc = p.coerceIn(0f, 1.2f)
    val x = mix(startL, endL, pc) - originX
    val y = mix(startT, endT, pc) - originY
    val w = mix(startW, endW, pc).coerceAtLeast(1f)
    val h = mix(startH, contentH, pc).coerceAtLeast(1f)
    val r = mix(startR, endR, p.coerceIn(0f, 1f))
    val contentAlpha = ((p - 0.45f) / 0.5f).coerceIn(0f, 1f)

    val dark = if (Build.VERSION.SDK_INT >= 31) dynamicDarkColorScheme(ctx) else darkColorScheme()
    val noRipple = remember { MutableInteractionSource() }

    if (gone) return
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
                CompositionLocalProvider(LocalContentColor provides Color.White) {
                    Column(
                        Modifier
                            .wrapContentSize(Alignment.TopCenter, unbounded = true)
                            .requiredWidth(with(density) { endW.toDp() })
                            .onSizeChanged { contentH = it.height.toFloat() }
                            .alpha(contentAlpha)
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "Quick note",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                                modifier = Modifier.weight(1f),
                            )
                            if (recording) {
                                Box(Modifier.size(8.dp).background(Color(0xFFFF453A), CircleShape))
                                Spacer(Modifier.width(6.dp))
                                Text(formatTime(now - since), style = MaterialTheme.typography.labelLarge, color = Color(0xFFFF453A))
                            }
                        }
                        OutlinedTextField(
                            value = text,
                            onValueChange = { new ->
                                // In checklist mode every new line starts as a new item.
                                text = if (listMode && new.length == text.length + 1 && new.endsWith("\n")) new + Checklist.OPEN
                                else new
                            },
                            placeholder = { Text(if (listMode) "Add items…" else "Write something…") },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 96.dp)
                                .focusRequester(focus),
                            shape = RoundedCornerShape(18.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedContainerColor = Color(0xFF16161A),
                                unfocusedContainerColor = Color(0xFF16161A),
                                unfocusedBorderColor = Color(0xFF3A3A40),
                                focusedPlaceholderColor = Color(0xFF8E8E96),
                                unfocusedPlaceholderColor = Color(0xFF8E8E96),
                            ),
                        )
                        if (problem.isNotEmpty()) {
                            Text(problem, style = MaterialTheme.typography.bodySmall, color = Color(0xFFFF8A80))
                        } else if (recording) {
                            Text(
                                "Recording. You can close this; tap the red pill on the island to stop and save.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFB0B0B8),
                            )
                        }
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            FilledTonalIconButton(
                                onClick = {
                                    if (recording) {
                                        VoiceNoteService.pendingText = text
                                        VoiceNoteService.stopNow()
                                        close()
                                    } else if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) ==
                                        PackageManager.PERMISSION_GRANTED
                                    ) {
                                        startRecording()
                                    } else {
                                        mic.launch(Manifest.permission.RECORD_AUDIO)
                                    }
                                },
                                colors = IconButtonDefaults.filledTonalIconButtonColors(
                                    containerColor = if (recording) Color(0xFFFF453A) else Color(0xFF2A2A30),
                                    contentColor = Color.White,
                                ),
                                modifier = Modifier.size(52.dp),
                            ) {
                                Icon(
                                    if (recording) Icons.Rounded.Stop else Icons.Rounded.Mic,
                                    contentDescription = if (recording) "Stop and save recording" else "Record a voice note",
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            FilledTonalIconButton(
                                onClick = {
                                    listMode = !listMode
                                    text = Checklist.convert(text, listMode)
                                },
                                colors = IconButtonDefaults.filledTonalIconButtonColors(
                                    containerColor = if (listMode) Color(0xFFFFD60A) else Color(0xFF2A2A30),
                                    contentColor = if (listMode) Color.Black else Color.White,
                                ),
                                modifier = Modifier.size(52.dp),
                            ) {
                                Icon(Icons.Rounded.Checklist, contentDescription = if (listMode) "Turn off checklist" else "Make a checklist")
                            }
                            Spacer(Modifier.weight(1f))
                            TextButton(onClick = { close() }) { Text(if (recording) "Hide" else "Cancel") }
                            Spacer(Modifier.width(8.dp))
                            Button(onClick = { save() }, enabled = recording || text.isNotBlank()) { Text("Save") }
                        }
                    }
                }
            }
        }
    }
}
