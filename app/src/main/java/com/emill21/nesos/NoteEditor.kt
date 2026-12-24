package com.emill21.nesos

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/** The colors a note can be tagged with. */
object NoteColors {
    val keys = listOf("", "red", "orange", "yellow", "green", "blue", "purple")

    fun of(key: String): Color = when (key) {
        "red" -> Color(0xFFFF6B6B)
        "orange" -> Color(0xFFFF9F43)
        "yellow" -> Color(0xFFFFD43B)
        "green" -> Color(0xFF51CF66)
        "blue" -> Color(0xFF4DABF7)
        "purple" -> Color(0xFFB197FC)
        else -> Color(0xFF8E8E96)
    }
}

data class CheckItem(val key: Long, val text: String, val done: Boolean)

/** A note being edited: a title, then either free text or a checklist. */
class NoteDraft(note: Note?) {
    var id by mutableStateOf(note?.id ?: 0L)
    var created = note?.created ?: 0L
    var audio = note?.audio ?: ""
    var durationMs = note?.durationMs ?: 0L
    var title by mutableStateOf(note?.title ?: "")
    var body by mutableStateOf("")
    var isList by mutableStateOf(false)
    var color by mutableStateOf(note?.color ?: "")
    var pinned by mutableStateOf(note?.pinned ?: false)
    val items = mutableStateListOf<CheckItem>()
    private var nextKey = 1L

    init {
        load(note?.text ?: "")
    }

    fun newKey() = nextKey++

    private fun load(text: String) {
        items.clear()
        if (Checklist.isChecklist(text)) {
            isList = true
            text.lines().filter { it.isNotBlank() }.forEach { l ->
                items.add(CheckItem(newKey(), l.removePrefix(Checklist.OPEN).removePrefix(Checklist.DONE), l.startsWith(Checklist.DONE)))
            }
            body = ""
        } else {
            isList = false
            body = text
        }
    }

    fun loadNote(n: Note?) {
        id = n?.id ?: 0L
        created = n?.created ?: 0L
        audio = n?.audio ?: ""
        durationMs = n?.durationMs ?: 0L
        title = n?.title ?: ""
        color = n?.color ?: ""
        pinned = n?.pinned ?: false
        load(n?.text ?: "")
    }

    /** Switches between free text and a checklist, keeping what's written. */
    fun toggleList() {
        if (isList) {
            body = items.joinToString("\n") { it.text }.trim()
            items.clear()
            isList = false
        } else {
            items.clear()
            body.lines().filter { it.isNotBlank() }.forEach { items.add(CheckItem(newKey(), it, false)) }
            if (items.isEmpty()) items.add(CheckItem(newKey(), "", false))
            body = ""
            isList = true
        }
    }

    fun text(): String = if (isList) {
        items.filter { it.text.isNotBlank() }.joinToString("\n") { (if (it.done) Checklist.DONE else Checklist.OPEN) + it.text.trim() }
    } else body.trim()

    fun isEmpty() = title.isBlank() && text().isBlank() && audio.isEmpty()

    /** Saves (adds or updates) and returns the saved note, or null if there was nothing to save. */
    fun save(c: Context): Note? {
        if (isEmpty()) {
            // Everything was erased from a saved note: don't bring the old words back.
            if (id != 0L) NotesStore.delete(c, id)
            id = 0L
            return null
        }
        // Just looking at a note shouldn't move it to the top of the list.
        if (id != 0L) NotesStore.get(c, id)?.let { old ->
            if (old.text == text() && old.title == title.trim() && old.color == color && old.pinned == pinned && old.audio == audio) return old
        }
        val now = System.currentTimeMillis()
        val n = Note(
            id = if (id != 0L) id else now,
            created = if (created != 0L) created else now,
            text = text(),
            audio = audio,
            durationMs = durationMs,
            title = title.trim(),
            color = color,
            pinned = pinned,
            updated = now,
        )
        if (id != 0L) NotesStore.update(c, n) else NotesStore.add(c, n)
        id = n.id
        created = n.created
        return n
    }
}

/** Colors for the editor, so it works on the black island card and in the app. */
data class EditorColors(val text: Color, val hint: Color, val accent: Color, val field: Color)

/** Title + body or checklist. Shared by the island's note card and the app's editor. */
@Composable
fun NoteEditorFields(draft: NoteDraft, colors: EditorColors, big: Boolean, focusBody: Boolean) {
    val titleStyle = TextStyle(
        color = colors.text, fontSize = if (big) 26.sp else 19.sp, fontWeight = FontWeight.Bold,
    )
    val bodyStyle = TextStyle(color = colors.text, fontSize = if (big) 17.sp else 15.5.sp, lineHeight = if (big) 25.sp else 22.sp)
    val bodyFocus = remember { FocusRequester() }
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val reqs = remember { HashMap<Long, FocusRequester>() }
    var focusKey by remember { mutableStateOf(-1L) }
    var focusTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(focusBody) {
        if (focusBody) {
            delay(60)
            runCatching {
                if (draft.isList) draft.items.lastOrNull()?.let { reqs[it.key]?.requestFocus() } else bodyFocus.requestFocus()
            }
        }
    }
    LaunchedEffect(focusTick) {
        if (focusKey >= 0) {
            delay(30)
            runCatching { reqs[focusKey]?.requestFocus() }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(if (big) 10.dp else 6.dp)) {
        BasicTextField(
            value = draft.title,
            onValueChange = { draft.title = it.replace("\n", "") },
            textStyle = titleStyle,
            singleLine = true,
            cursorBrush = SolidColor(colors.accent),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.fillMaxWidth(),
            decorationBox = { inner ->
                if (draft.title.isEmpty()) Text("Title", style = titleStyle.copy(color = colors.hint))
                inner()
            },
        )
        if (!draft.isList) {
            BasicTextField(
                value = draft.body,
                onValueChange = { draft.body = it },
                textStyle = bodyStyle,
                cursorBrush = SolidColor(colors.accent),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = if (big) 240.dp else 72.dp)
                    .focusRequester(bodyFocus),
                decorationBox = { inner ->
                    if (draft.body.isEmpty()) Text("Write something…", style = bodyStyle.copy(color = colors.hint))
                    inner()
                },
            )
        } else {
            Column {
                draft.items.forEachIndexed { i, item ->
                    val req = reqs.getOrPut(item.key) { FocusRequester() }
                    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            if (item.done) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank,
                            contentDescription = if (item.done) "Mark not done" else "Mark done",
                            tint = if (item.done) colors.accent else colors.hint,
                            modifier = Modifier
                                .size(if (big) 26.dp else 22.dp)
                                .clip(CircleShape)
                                .clickable {
                                    haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                                    draft.items[i] = item.copy(done = !item.done)
                                },
                        )
                        Spacer(Modifier.width(10.dp))
                        BasicTextField(
                            value = item.text,
                            onValueChange = { v ->
                                if (v.contains('\n')) {
                                    // Enter: split into a new item below and jump to it.
                                    val before = v.substringBefore('\n')
                                    val after = v.substringAfter('\n').replace("\n", "")
                                    draft.items[i] = item.copy(text = before)
                                    val k = draft.newKey()
                                    draft.items.add(i + 1, CheckItem(k, after, false))
                                    focusKey = k
                                    focusTick++
                                } else {
                                    draft.items[i] = item.copy(text = v)
                                }
                            },
                            textStyle = bodyStyle.copy(
                                color = if (item.done) colors.hint else colors.text,
                                textDecoration = if (item.done) TextDecoration.LineThrough else null,
                            ),
                            cursorBrush = SolidColor(colors.accent),
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                            modifier = Modifier
                                .weight(1f)
                                .focusRequester(req)
                                .onPreviewKeyEvent { e ->
                                    // Backspace on an empty item removes it and goes back to the one above.
                                    if (e.type == KeyEventType.KeyDown && e.key == Key.Backspace && item.text.isEmpty() && draft.items.size > 1) {
                                        val prev = draft.items.getOrNull(i - 1) ?: draft.items.getOrNull(1)
                                        draft.items.removeAt(i)
                                        reqs.remove(item.key)
                                        if (prev != null) {
                                            focusKey = prev.key
                                            focusTick++
                                        }
                                        true
                                    } else false
                                },
                            decorationBox = { inner ->
                                if (item.text.isEmpty()) Text("Item", style = bodyStyle.copy(color = colors.hint))
                                inner()
                            },
                        )
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = "Remove item",
                            tint = colors.hint,
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .clickable {
                                    draft.items.removeAt(i)
                                    reqs.remove(item.key)
                                    if (draft.items.isEmpty()) draft.items.add(CheckItem(draft.newKey(), "", false))
                                }
                                .padding(5.dp),
                        )
                    }
                }
                Row(
                    Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            val k = draft.newKey()
                            draft.items.add(CheckItem(k, "", false))
                            focusKey = k
                            focusTick++
                        }
                        .padding(vertical = 6.dp, horizontal = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, tint = colors.accent, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(10.dp))
                    Text("Add item", style = bodyStyle.copy(color = colors.accent))
                }
            }
        }
    }
}

/** A row of color dots to tag a note. */
@Composable
fun NoteColorRow(selected: String, ring: Color, onPick: (String) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        NoteColors.keys.forEach { k ->
            val c = NoteColors.of(k)
            Box(
                Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(if (k.isEmpty()) Color.Transparent else c)
                    .border(if (k == selected) 2.5.dp else 1.dp, if (k == selected) ring else c.copy(alpha = 0.6f), CircleShape)
                    .clickable { onPick(k) },
                contentAlignment = Alignment.Center,
            ) {
                if (k.isEmpty()) Box(Modifier.size(12.dp, 1.5.dp).background(c))
            }
        }
    }
}

/** Opens the full note editor in the app (a new note when [id] is 0). */
fun openNoteEditor(c: Context, id: Long) {
    runCatching {
        c.startActivity(
            Intent(c, NoteEditorActivity::class.java)
                .putExtra("id", id)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}

/**
 * A small copy of what's on the island (music, a live activity or charging), shown in the
 * corner of the note card so it doesn't disappear while you write.
 */
@Composable
fun IslandPillChip() {
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(500)
            tick++
        }
    }
    val pill = remember(tick) { IslandService.instance?.pillNow() }
    val shape = RoundedCornerShape(50)
    val mod = Modifier
        .heightIn(min = 34.dp)
        .clip(shape)
        .background(Color(0xFF1C1C21))
    when (pill) {
        is MediaInfo -> Row(
            mod.clickable { IslandService.instance?.mediaControls()?.playPause() }.padding(start = 4.dp, end = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val art = pill.art ?: pill.appIcon
            if (art != null) {
                androidx.compose.foundation.Image(
                    art.asImageBitmap(), contentDescription = null,
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    modifier = Modifier.size(26.dp).clip(RoundedCornerShape(8.dp)),
                )
            } else {
                Box(Modifier.size(26.dp).clip(RoundedCornerShape(8.dp)).background(Color(pill.accent)))
            }
            Spacer(Modifier.width(8.dp))
            Text(
                pill.title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 120.dp),
            )
            Spacer(Modifier.width(6.dp))
            Icon(
                if (pill.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = if (pill.playing) "Pause" else "Play",
                tint = Color.White, modifier = Modifier.size(20.dp),
            )
        }
        is LiveActivity -> {
            val col = if (pill.color != 0) Color(pill.color) else Color(0xFFFF9F0A)
            val label = pill.timerText() ?: pill.title.ifBlank { pill.subtitle.ifBlank { pill.appName } }
            Row(
                mod.clickable {
                    val own = pill.onTap
                    if (own != null) own() else pill.intent?.let { runCatching { it.send() } }
                }.padding(start = 8.dp, end = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val icon = pill.icon
                if (icon != null) {
                    androidx.compose.foundation.Image(
                        icon.asImageBitmap(), contentDescription = null,
                        modifier = Modifier.size(20.dp).clip(CircleShape),
                    )
                } else {
                    GlyphIcon(pill.glyph.ifEmpty { if (pill.isTimer) "timer" else "bell" }, col, 20.dp)
                }
                Spacer(Modifier.width(7.dp))
                Text(
                    label, color = col, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 120.dp),
                )
            }
        }
        is Int -> Row(mod.padding(start = 8.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            GlyphIcon("bolt", Color(0xFF30D158), 18.dp)
            Spacer(Modifier.width(5.dp))
            Text("$pill%", color = Color(0xFF30D158), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
        else -> Unit
    }
}

/** One of Nesos's drawn icons, in Compose. */
@Composable
fun GlyphIcon(name: String, color: Color, size: androidx.compose.ui.unit.Dp) {
    Canvas(Modifier.size(size)) {
        drawIntoCanvas { Glyphs.draw(it.nativeCanvas, name, 0f, this.size.height / 2, this.size.width, color.toArgb()) }
    }
}
