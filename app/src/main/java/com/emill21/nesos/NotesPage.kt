@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.emill21.nesos

import android.content.Intent
import android.media.MediaPlayer
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/** The Notes tab: everything written or recorded from the island. */
@Composable
fun NotesTab(pad: PaddingValues, resumeTick: Int) {
    val ctx = LocalContext.current
    var version by remember { mutableIntStateOf(NotesStore.version) }
    var notes by remember { mutableStateOf(NotesStore.all(ctx)) }
    LaunchedEffect(resumeTick) { notes = NotesStore.all(ctx) }
    LaunchedEffect(Unit) {
        // Pick up notes saved from the island while this screen is open.
        while (true) {
            delay(800)
            if (NotesStore.version != version) {
                version = NotesStore.version
                notes = NotesStore.all(ctx)
            }
        }
    }
    var confirmDelete by remember { mutableStateOf<Note?>(null) }

    // One player for the whole list; only one note plays at a time.
    val player = remember { arrayOfNulls<MediaPlayer>(1) }
    var playingId by remember { mutableLongStateOf(0L) }
    var playPos by remember { mutableFloatStateOf(0f) }
    fun stopPlaying() {
        player[0]?.let { runCatching { it.stop() }; it.release() }
        player[0] = null
        playingId = 0L
        playPos = 0f
    }
    DisposableEffect(Unit) { onDispose { stopPlaying() } }
    LaunchedEffect(playingId) {
        while (playingId != 0L) {
            val p = player[0]
            if (p != null) playPos = runCatching { p.currentPosition.toFloat() / p.duration.coerceAtLeast(1) }.getOrDefault(0f)
            delay(200)
        }
    }
    fun play(n: Note) {
        if (playingId == n.id) {
            stopPlaying()
            return
        }
        stopPlaying()
        val f = NotesStore.audioFile(ctx, n) ?: return
        if (!f.exists()) return
        try {
            val mp = MediaPlayer()
            mp.setDataSource(f.absolutePath)
            mp.setOnCompletionListener { stopPlaying() }
            mp.prepare()
            mp.start()
            player[0] = mp
            playingId = n.id
        } catch (_: Exception) {
            stopPlaying()
        }
    }

    val openBox = { openNoteEditor(ctx, 0L) }
    var query by remember { mutableStateOf("") }
    val shown = if (query.isBlank()) notes else notes.filter {
        it.title.contains(query, ignoreCase = true) || it.text.contains(query, ignoreCase = true)
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(pad)
            .padding(horizontal = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.padding(top = 14.dp, start = 4.dp)) {
            Text("Capsule Notes", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
            Text(
                "Write a note or record your voice right from the island. Everything is saved here, on your phone.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "Long-press the island to open a quick note",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Text(
                    "Type, or tap the mic to record. While you record, a red pill sits on the island: tap it to stop and save.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                var longPressNote by remember { mutableStateOf(Prefs.str(ctx, Prefs.LONG_PRESS) == "note") }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Long-press for a note",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.weight(1f),
                    )
                    CheckSwitch(checked = longPressNote, onCheckedChange = {
                        longPressNote = it
                        Prefs.setStr(ctx, Prefs.LONG_PRESS, if (it) "note" else "settings")
                    })
                }
                Button(onClick = { openBox() }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("New note")
                }
            }
        }

        if (notes.isEmpty()) {
            Text(
                "No notes yet.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp, top = 8.dp),
            )
        } else {
            androidx.compose.material3.OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search notes") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(28.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            TabLabel(if (query.isBlank()) "${notes.size} note${if (notes.size == 1) "" else "s"}" else "${shown.size} found")
            shown.forEach { n ->
                NoteCard(
                    n,
                    playing = playingId == n.id,
                    progress = if (playingId == n.id) playPos else 0f,
                    onPlay = { play(n) },
                    onDelete = { confirmDelete = n },
                    onOpen = { openNoteEditor(ctx, n.id) },
                    onToggle = { line ->
                        NotesStore.update(ctx, n.copy(text = Checklist.toggle(n.text, line)))
                        notes = NotesStore.all(ctx)
                    },
                )
            }
        }
        Spacer(Modifier.height(16.dp))
    }

    confirmDelete?.let { n ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("Delete this note?") },
            text = { Text(if (n.audio.isNotEmpty()) "The note and its recording are removed for good." else "The note is removed for good.") },
            confirmButton = {
                TextButton(onClick = {
                    if (playingId == n.id) stopPlaying()
                    NotesStore.delete(ctx, n.id)
                    notes = NotesStore.all(ctx)
                    version = NotesStore.version
                    confirmDelete = null
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun NoteCard(n: Note, playing: Boolean, progress: Float, onPlay: () -> Unit, onDelete: () -> Unit, onOpen: () -> Unit, onToggle: (Int) -> Unit) {
    val isList = Checklist.isChecklist(n.text)
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val fmt = remember { java.text.SimpleDateFormat("EEE, MMM d · h:mm a", java.util.Locale.getDefault()) }
    val scheme = MaterialTheme.colorScheme
    val bg = if (n.color.isEmpty()) scheme.surfaceContainer
    else NoteColors.of(n.color).copy(alpha = 0.2f).compositeOver(scheme.surfaceContainer)
    Surface(shape = RoundedCornerShape(26.dp), color = bg, onClick = onOpen, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(start = 16.dp, end = 6.dp, top = 12.dp, bottom = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(40.dp)
                        .background(if (n.audio.isNotEmpty()) Tiles.coral else Tiles.yellow, RoundedCornerShape(14.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        if (n.audio.isNotEmpty()) Icons.Rounded.Mic else if (isList) Icons.Rounded.Checklist else Icons.Rounded.Edit,
                        contentDescription = null,
                        tint = Color(0xFF1C1B22),
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        if (n.audio.isNotEmpty()) "Voice note · ${formatTime(n.durationMs)}"
                        else if (isList) {
                            val items = n.text.lines().filter { Checklist.isItem(it) }
                            "Checklist · ${items.count { it.startsWith(Checklist.DONE) }} of ${items.size} done"
                        } else "Note",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(fmt.format(java.util.Date(n.updated)), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                }
                if (n.audio.isNotEmpty()) {
                    FilledTonalIconButton(onClick = onPlay) {
                        Icon(
                            if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (playing) "Stop" else "Play",
                        )
                    }
                }
                if (n.pinned) Icon(Icons.Rounded.PushPin, contentDescription = "Pinned", tint = scheme.primary, modifier = Modifier.size(18.dp))
                IconButton(onClick = onDelete) {
                    Icon(Icons.Rounded.Delete, contentDescription = "Delete note", tint = scheme.onSurfaceVariant)
                }
            }
            if (n.title.isNotBlank()) {
                Text(
                    n.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 10.dp, end = 10.dp),
                )
            }
            if (n.text.isNotEmpty() && isList) {
                Column(Modifier.padding(top = 6.dp, end = 10.dp)) {
                    n.text.lines().forEachIndexed { i, line ->
                        if (Checklist.isItem(line)) {
                            val done = line.startsWith(Checklist.DONE)
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                                        onToggle(i)
                                    }
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    if (done) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank,
                                    contentDescription = if (done) "Done" else "To do",
                                    tint = if (done) scheme.primary else scheme.onSurfaceVariant,
                                    modifier = Modifier.size(22.dp),
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    line.drop(2),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = if (done) scheme.onSurfaceVariant else scheme.onSurface,
                                    textDecoration = if (done) androidx.compose.ui.text.style.TextDecoration.LineThrough else null,
                                )
                            }
                        } else if (line.isNotBlank()) {
                            Text(line, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(vertical = 4.dp))
                        }
                    }
                }
            } else if (n.text.isNotEmpty()) {
                Text(
                    n.text,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(top = 10.dp, end = 10.dp),
                )
            }
            if (playing) {
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp, end = 10.dp),
                )
            }
        }
    }
}
