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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.graphics.compositeOver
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PushPin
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

    // Anything left unsaved last time (closed by tapping outside) comes back.
    val restored = remember { NoteDrafts.take(ctx) }
    val draft = remember { NoteDraft(restored) }
    var showRestored by remember { mutableStateOf(restored != null) }
    // Leaving some other way (home button, screen off) keeps the unsaved note too.
    androidx.compose.runtime.DisposableEffect(Unit) {
        onDispose {
            if (!closing && !saved && !draft.isEmpty() && VoiceNoteService.recordingSince() == 0L) NoteDrafts.keep(ctx, draft)
        }
    }
    var showList by remember { mutableStateOf(false) }
    var showColors by remember { mutableStateOf(false) }
    var focusNow by remember { mutableStateOf(false) }
    var since by remember { mutableLongStateOf(VoiceNoteService.recordingSince()) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var problem by remember { mutableStateOf("") }
    var recent by remember { mutableStateOf(emptyList<Note>()) }
    val recording = since > 0L

    val close: () -> Unit = {
        if (!closing) {
            closing = true
            if (!saved && !draft.isEmpty() && VoiceNoteService.recordingSince() == 0L) NoteDrafts.keep(ctx, draft)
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
            focusNow = true
            keyboard?.show()
        }
        while (true) {
            delay(250)
            now = System.currentTimeMillis()
            since = VoiceNoteService.recordingSince()
        }
    }
    BackHandler { if (showList) showList = false else close() }

    val startRecording: () -> Unit = {
        problem = ""
        VoiceNoteService.pendingText = listOf(draft.title.trim(), draft.text()).filter { it.isNotBlank() }.joinToString("\n")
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
            VoiceNoteService.pendingText = listOf(draft.title.trim(), draft.text()).filter { it.isNotBlank() }.joinToString("\n")
            VoiceNoteService.stopNow()
        } else if (draft.save(ctx) != null) {
            saved = true
        }
        close()
    }

    if (gone) return
    val p = progress.value
    val pc = p.coerceIn(0f, 1.2f)
    val x = mix(startL, endL, pc) - originX
    val y = mix(startT, endT, pc) - originY
    val w = mix(startW, endW, pc).coerceAtLeast(1f)
    val h = mix(startH, contentH, pc).coerceAtLeast(1f)
    val r = mix(startR, endR, p.coerceIn(0f, 1f))
    val contentAlpha = ((p - 0.45f) / 0.5f).coerceIn(0f, 1f)

    val dark = if (Build.VERSION.SDK_INT >= 31) dynamicDarkColorScheme(ctx) else darkColorScheme()
    val cardBack = remember { cardBackdrop(ctx, dark.primary) }
    val noRipple = remember { MutableInteractionSource() }
    val accent = dark.primary
    val editorColors = EditorColors(Color.White, Color(0xFF8E8E96), accent, Color(0xFF16161A))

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
                .background(androidx.compose.ui.graphics.lerp(Color.Black, cardBack, p.coerceIn(0f, 1f)))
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
                        // Header: what this is, and whatever's on the island (music, a timer…) in the corner.
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                when {
                                    showList -> "Your notes"
                                    draft.id != 0L -> "Edit note"
                                    else -> "Quick note"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                            )
                            if (recording) {
                                Spacer(Modifier.width(10.dp))
                                Box(Modifier.size(8.dp).background(Color(0xFFFF453A), CircleShape))
                                Spacer(Modifier.width(6.dp))
                                Text(formatTime(now - since), style = MaterialTheme.typography.labelLarge, color = Color(0xFFFF453A))
                            }
                            Spacer(Modifier.weight(1f))
                            IslandPillChip()
                        }

                        if (showRestored && !showList) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "Your unsaved note is back",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFFB0B0B8),
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(onClick = {
                                    draft.loadNote(null)
                                    showRestored = false
                                }) { Text("Discard") }
                            }
                        }
                        if (showList) {
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 320.dp)
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(Color(0xFF16161A))
                                        .clickable {
                                            draft.loadNote(null)
                                            showList = false
                                        }
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, tint = accent)
                                    Spacer(Modifier.width(10.dp))
                                    Text("New note", color = accent, fontWeight = FontWeight.Medium)
                                }
                                if (recent.isEmpty()) {
                                    Text("No notes yet.", color = Color(0xFF8E8E96), modifier = Modifier.padding(4.dp))
                                }
                                recent.forEach { n ->
                                    Row(
                                        Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(Color(0xFF16161A))
                                            .clickable {
                                                draft.loadNote(n)
                                                showList = false
                                            }
                                            .padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Box(
                                            Modifier.size(10.dp).clip(CircleShape)
                                                .background(if (n.color.isEmpty()) Color(0xFF3A3A40) else NoteColors.of(n.color)),
                                        )
                                        Spacer(Modifier.width(12.dp))
                                        Column(Modifier.weight(1f)) {
                                            val first = n.text.lines().firstOrNull { it.isNotBlank() }
                                                ?.removePrefix(Checklist.OPEN)?.removePrefix(Checklist.DONE) ?: ""
                                            Text(
                                                n.title.ifBlank { first.ifBlank { if (n.audio.isNotEmpty()) "Voice note" else "Note" } },
                                                color = Color.White, fontWeight = FontWeight.Medium, maxLines = 1,
                                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                            )
                                            if (n.title.isNotBlank() && first.isNotBlank()) {
                                                Text(
                                                    first, color = Color(0xFF8E8E96), maxLines = 1,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                        if (n.pinned) Icon(Icons.Rounded.PushPin, contentDescription = "Pinned", tint = Color(0xFF8E8E96), modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                            TextButton(onClick = {
                                // Opens the full editor in the app, keeping anything already typed here.
                                val n = draft.save(ctx)
                                // It's in the notes now, so it isn't an unsaved one to bring back.
                                saved = true
                                IslandService.instance?.setNoteOpen(false)
                                openNoteEditor(ctx, n?.id ?: draft.id)
                                onClosed()
                            }) { Text(if (draft.isEmpty()) "Open the full editor" else "Continue in the full editor") }
                        } else {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(
                                        if (draft.color.isEmpty()) Color(0xFF16161A)
                                        else NoteColors.of(draft.color).copy(alpha = 0.18f).compositeOver(Color(0xFF16161A)),
                                    )
                                    .heightIn(max = 300.dp)
                                    .verticalScroll(rememberScrollState())
                                    .padding(14.dp),
                            ) {
                                NoteEditorFields(draft, editorColors, big = false, focusBody = focusNow)
                            }
                            if (showColors) NoteColorRow(draft.color, Color.White) { draft.color = it }
                        }

                        if (problem.isNotEmpty()) {
                            Text(problem, style = MaterialTheme.typography.bodySmall, color = Color(0xFFFF8A80))
                        } else if (recording) {
                            Text(
                                "Recording. You can close this; tap the red pill on the island to stop and save.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFB0B0B8),
                            )
                        }
                        if (!showList) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            val btn = Modifier.size(46.dp)
                            val off = IconButtonDefaults.filledTonalIconButtonColors(containerColor = Color(0xFF2A2A30), contentColor = Color.White)
                            FilledTonalIconButton(
                                onClick = {
                                    if (recording) {
                                        VoiceNoteService.pendingText = listOf(draft.title.trim(), draft.text()).filter { it.isNotBlank() }.joinToString("\n")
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
                                colors = if (recording) IconButtonDefaults.filledTonalIconButtonColors(
                                    containerColor = Color(0xFFFF453A), contentColor = Color.White,
                                ) else off,
                                modifier = btn,
                            ) {
                                Icon(
                                    if (recording) Icons.Rounded.Stop else Icons.Rounded.Mic,
                                    contentDescription = if (recording) "Stop and save recording" else "Record a voice note",
                                )
                            }
                            Spacer(Modifier.width(6.dp))
                            FilledTonalIconButton(
                                onClick = { draft.toggleList() },
                                colors = if (draft.isList) IconButtonDefaults.filledTonalIconButtonColors(
                                    containerColor = accent, contentColor = Color.Black,
                                ) else off,
                                modifier = btn,
                            ) {
                                Icon(Icons.Rounded.Checklist, contentDescription = if (draft.isList) "Turn into text" else "Make a checklist")
                            }
                            Spacer(Modifier.width(6.dp))
                            FilledTonalIconButton(onClick = { showColors = !showColors }, colors = off, modifier = btn) {
                                Icon(
                                    Icons.Rounded.Palette, contentDescription = "Note color",
                                    tint = if (draft.color.isEmpty()) Color.White else NoteColors.of(draft.color),
                                )
                            }
                            Spacer(Modifier.width(6.dp))
                            FilledTonalIconButton(
                                onClick = {
                                    recent = NotesStore.all(ctx).take(12)
                                    keyboard?.hide()
                                    showList = true
                                },
                                colors = off,
                                modifier = btn,
                            ) {
                                Icon(Icons.Rounded.FolderOpen, contentDescription = "Your notes")
                            }
                            Spacer(Modifier.weight(1f))
                            Button(onClick = { save() }, enabled = recording || !draft.isEmpty()) { Text("Save") }
                        }
                    }
                }
            }
        }
    }
}
