package com.emill21.nesos

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay

/**
 * Capsule Notes: a small box that drops in under the island so you can jot a note or
 * record your voice without opening anything. Everything lands on the Notes page in Nesos.
 */
class NoteActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            NesosTheme {
                var text by remember { mutableStateOf("") }
                var since by remember { mutableLongStateOf(VoiceNoteService.recordingSince()) }
                var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
                var problem by remember { mutableStateOf("") }
                val focus = remember { FocusRequester() }
                LaunchedEffect(Unit) {
                    if (since == 0L) runCatching { focus.requestFocus() }
                    while (true) {
                        delay(250)
                        now = System.currentTimeMillis()
                        since = VoiceNoteService.recordingSince()
                    }
                }
                val recording = since > 0L

                val startRecording = {
                    problem = ""
                    VoiceNoteService.pendingText = text
                    try {
                        VoiceNoteService.start(this@NoteActivity)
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
                val save = {
                    if (recording) {
                        // The recording keeps whatever was typed.
                        VoiceNoteService.pendingText = text
                        VoiceNoteService.stopNow()
                    } else if (text.isNotBlank()) {
                        val t = System.currentTimeMillis()
                        NotesStore.add(this@NoteActivity, Note(id = t, created = t, text = text.trim()))
                        IslandService.instance?.noteSaved()
                    }
                    finish()
                }

                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.35f))
                        .clickable { finish() },
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Surface(
                        shape = RoundedCornerShape(30.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .statusBarsPadding()
                            .padding(12.dp)
                            .fillMaxWidth()
                            .imePadding()
                            .clickable(enabled = false) {},
                    ) {
                        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "Quick note",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f),
                                )
                                if (recording) {
                                    Box(Modifier.size(8.dp).background(Color(0xFFFF453A), CircleShape))
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        formatTime(now - since),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = Color(0xFFFF453A),
                                    )
                                }
                            }
                            OutlinedTextField(
                                value = text,
                                onValueChange = { text = it },
                                placeholder = { Text("Write something…") },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 96.dp)
                                    .focusRequester(focus),
                                shape = RoundedCornerShape(18.dp),
                            )
                            if (problem.isNotEmpty()) {
                                Text(problem, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                            } else if (recording) {
                                Text(
                                    "Recording. You can close this box; tap the red pill on the island to stop and save.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                FilledTonalIconButton(
                                    onClick = {
                                        if (recording) {
                                            VoiceNoteService.pendingText = text
                                            VoiceNoteService.stopNow()
                                            finish()
                                        } else if (ContextCompat.checkSelfPermission(this@NoteActivity, Manifest.permission.RECORD_AUDIO) ==
                                            PackageManager.PERMISSION_GRANTED
                                        ) startRecording() else mic.launch(Manifest.permission.RECORD_AUDIO)
                                    },
                                    colors = if (recording) IconButtonDefaults.filledTonalIconButtonColors(
                                        containerColor = Color(0xFFFF453A),
                                        contentColor = Color.White,
                                    ) else IconButtonDefaults.filledTonalIconButtonColors(),
                                    modifier = Modifier.size(52.dp),
                                ) {
                                    Icon(
                                        if (recording) Icons.Rounded.Stop else Icons.Rounded.Mic,
                                        contentDescription = if (recording) "Stop and save recording" else "Record a voice note",
                                    )
                                }
                                Spacer(Modifier.weight(1f))
                                TextButton(onClick = { finish() }) { Text(if (recording) "Hide" else "Cancel") }
                                Spacer(Modifier.width(8.dp))
                                Button(onClick = { save() }, enabled = recording || text.isNotBlank()) { Text("Save") }
                            }
                        }
                    }
                }
            }
        }
    }
}
