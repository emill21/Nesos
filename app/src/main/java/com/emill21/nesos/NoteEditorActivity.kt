package com.emill21.nesos

import android.content.Intent
import android.media.MediaPlayer
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

/** The full note editor in the app: title, text or checklist, color, pin, share, delete. */
class NoteEditorActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val id = intent.getLongExtra("id", 0L)
        setContent {
            NesosTheme {
                NoteEditorScreen(id) { finish() }
            }
        }
    }
}

@Composable
private fun NoteEditorScreen(id: Long, onDone: () -> Unit) {
    val ctx = LocalContext.current
    val draft = remember { NoteDraft(if (id != 0L) NotesStore.get(ctx, id) else null) }
    var showColors by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val scheme = MaterialTheme.colorScheme
    val tint = if (draft.color.isEmpty()) scheme.surface else NoteColors.of(draft.color).copy(alpha = 0.16f).compositeOver(scheme.surface)

    val saveAndClose = {
        draft.save(ctx)
        onDone()
    }
    BackHandler { saveAndClose() }

    // Voice recording playback, for voice notes.
    val player = remember { arrayOfNulls<MediaPlayer>(1) }
    var playing by remember { mutableStateOf(false) }
    fun stop() {
        player[0]?.let { runCatching { it.stop() }; it.release() }
        player[0] = null
        playing = false
    }
    DisposableEffect(Unit) {
        onDispose {
            stop()
            // Keep changes even if the screen is closed some other way.
            draft.save(ctx)
        }
    }

    Surface(color = tint, modifier = Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { saveAndClose() }) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Save and go back")
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = { draft.pinned = !draft.pinned }) {
                    Icon(
                        if (draft.pinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin,
                        contentDescription = if (draft.pinned) "Unpin" else "Pin to the top",
                        tint = if (draft.pinned) scheme.primary else scheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = { showColors = !showColors }) {
                    Icon(Icons.Rounded.Palette, contentDescription = "Color", tint = if (draft.color.isEmpty()) scheme.onSurfaceVariant else NoteColors.of(draft.color))
                }
                IconButton(onClick = { draft.toggleList() }) {
                    Icon(
                        if (draft.isList) Icons.AutoMirrored.Rounded.Notes else Icons.Rounded.Checklist,
                        contentDescription = if (draft.isList) "Turn into text" else "Turn into a checklist",
                    )
                }
                IconButton(onClick = {
                    val body = listOf(draft.title.trim(), draft.text().replace(Checklist.OPEN, "• ").replace(Checklist.DONE, "✓ "))
                        .filter { it.isNotBlank() }.joinToString("\n\n")
                    if (body.isNotBlank()) {
                        runCatching {
                            ctx.startActivity(
                                Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, body), "Share note"),
                            )
                        }
                    }
                }) {
                    Icon(Icons.Rounded.Share, contentDescription = "Share")
                }
                if (draft.id != 0L) {
                    IconButton(onClick = { confirmDelete = true }) {
                        Icon(Icons.Rounded.Delete, contentDescription = "Delete")
                    }
                }
            }
            if (showColors) {
                Box(Modifier.padding(horizontal = 20.dp, vertical = 6.dp)) {
                    NoteColorRow(draft.color, scheme.onSurface) { draft.color = it }
                }
            }
            Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 22.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                if (draft.audio.isNotEmpty()) {
                    FilledTonalButton(
                        onClick = {
                            if (playing) stop() else {
                                val n = NotesStore.get(ctx, draft.id)
                                val f = n?.let { NotesStore.audioFile(ctx, it) }
                                if (f != null && f.exists()) runCatching {
                                    val mp = MediaPlayer()
                                    mp.setDataSource(f.absolutePath)
                                    mp.setOnCompletionListener { stop() }
                                    mp.prepare()
                                    mp.start()
                                    player[0] = mp
                                    playing = true
                                }
                            }
                        },
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Voice note · ${formatTime(draft.durationMs)}")
                    }
                }
                NoteEditorFields(
                    draft,
                    EditorColors(scheme.onSurface, scheme.onSurfaceVariant.copy(alpha = 0.7f), scheme.primary, Color.Transparent),
                    big = true,
                    focusBody = id == 0L,
                )
                Spacer(Modifier.height(80.dp))
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete this note?") },
            text = { Text("It's removed for good.") },
            confirmButton = {
                TextButton(onClick = {
                    stop()
                    NotesStore.delete(ctx, draft.id)
                    draft.loadNote(null)
                    draft.title = ""
                    onDone()
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}
