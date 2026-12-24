package com.emill21.nesos

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** One Capsule Note: typed text, a voice recording, or both. */
data class Note(
    val id: Long,
    val created: Long,
    val text: String,
    /** File name of the recording inside the app's voice folder, or "" for text only. */
    val audio: String = "",
    val durationMs: Long = 0L,
    val title: String = "",
    /** "" or one of [NoteColors.keys]. */
    val color: String = "",
    val pinned: Boolean = false,
    val updated: Long = created,
)

/** Checklist lines start with ☐ (to do) or ☑ (done). */
object Checklist {
    const val OPEN = "☐ "
    const val DONE = "☑ "

    fun isItem(line: String) = line.startsWith(OPEN) || line.startsWith(DONE)
    fun isChecklist(text: String) = text.lines().any { isItem(it) }

    /** Flips line [index] between to do and done. */
    fun toggle(text: String, index: Int): String = text.lines().mapIndexed { i, l ->
        when {
            i != index -> l
            l.startsWith(OPEN) -> DONE + l.removePrefix(OPEN)
            l.startsWith(DONE) -> OPEN + l.removePrefix(DONE)
            else -> l
        }
    }.joinToString("\n")

    /** Turns every line into a checklist item (or back into plain lines). */
    fun convert(text: String, on: Boolean): String {
        if (!on) return text.lines().joinToString("\n") { it.removePrefix(OPEN).removePrefix(DONE) }
        if (text.isBlank()) return OPEN
        return text.lines().joinToString("\n") { if (isItem(it) || it.isBlank()) it else OPEN + it }
    }
}

/** Notes are kept in a small file inside the app. Nothing leaves the phone. */
object NotesStore {
    /** Goes up every time the notes change, so open screens know to reload. */
    @Volatile
    var version = 0
        private set

    private fun file(c: Context) = File(c.filesDir, "notes.json")

    fun voiceDir(c: Context): File = File(c.filesDir, "voice").apply { mkdirs() }

    fun audioFile(c: Context, n: Note): File? = if (n.audio.isEmpty()) null else File(voiceDir(c), n.audio)

    @Synchronized
    fun all(c: Context): List<Note> {
        val f = file(c)
        if (!f.exists()) return emptyList()
        return try {
            val arr = JSONArray(f.readText())
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                Note(
                    id = o.optLong("id"),
                    created = o.optLong("created"),
                    text = o.optString("text"),
                    audio = o.optString("audio"),
                    durationMs = o.optLong("duration"),
                    title = o.optString("title"),
                    color = o.optString("color"),
                    pinned = o.optBoolean("pinned"),
                    updated = o.optLong("updated", o.optLong("created")),
                )
            }.sortedWith(compareByDescending<Note> { it.pinned }.thenByDescending { it.updated })
        } catch (_: Exception) {
            // Can't be read. Set a copy aside, so saving the next note doesn't wipe the old ones for good.
            runCatching { f.copyTo(File(f.parentFile, "notes-damaged-${System.currentTimeMillis()}.json"), true) }
            emptyList()
        }
    }

    @Synchronized
    private fun save(c: Context, notes: List<Note>) {
        val arr = JSONArray()
        notes.forEach { n ->
            arr.put(
                JSONObject()
                    .put("id", n.id)
                    .put("created", n.created)
                    .put("text", n.text)
                    .put("audio", n.audio)
                    .put("duration", n.durationMs)
                    .put("title", n.title)
                    .put("color", n.color)
                    .put("pinned", n.pinned)
                    .put("updated", n.updated)
            )
        }
        val f = file(c)
        val tmp = File(f.parentFile, f.name + ".tmp")
        tmp.writeText(arr.toString())
        if (!tmp.renameTo(f)) {
            f.writeText(arr.toString())
            tmp.delete()
        }
        version++
    }

    @Synchronized
    fun add(c: Context, note: Note) {
        save(c, listOf(note) + all(c))
    }

    @Synchronized
    fun update(c: Context, note: Note) {
        save(c, all(c).map { if (it.id == note.id) note else it })
    }

    @Synchronized
    fun get(c: Context, id: Long): Note? = all(c).firstOrNull { it.id == id }

    @Synchronized
    fun delete(c: Context, id: Long) {
        val notes = all(c)
        notes.firstOrNull { it.id == id }?.let { audioFile(c, it)?.delete() }
        save(c, notes.filter { it.id != id })
    }
}
