package com.emill21.nesos

import android.content.Context
import org.json.JSONObject

/**
 * Keeps a quick note that was closed without saving (tapped outside by accident), so the next
 * quick note picks up where it left off instead of losing it.
 */
object NoteDrafts {
    private const val KEY = "note_draft"

    fun keep(c: Context, d: NoteDraft) {
        val o = JSONObject()
            .put("id", d.id)
            .put("title", d.title)
            .put("text", d.text())
            .put("color", d.color)
            .put("pinned", d.pinned)
        Prefs.sp(c).edit().putString(KEY, o.toString()).apply()
    }

    /** The kept draft (as a note), removing it from storage; null if there isn't one. */
    fun take(c: Context): Note? {
        val raw = Prefs.sp(c).getString(KEY, null) ?: return null
        Prefs.sp(c).edit().remove(KEY).apply()
        return runCatching {
            val o = JSONObject(raw)
            val id = o.optLong("id")
            val base = if (id != 0L) NotesStore.get(c, id) else null
            (base ?: Note(id = 0L, created = 0L, text = "")).copy(
                text = o.optString("text"),
                title = o.optString("title"),
                color = o.optString("color"),
                pinned = o.optBoolean("pinned"),
            )
        }.getOrNull()?.takeIf { it.text.isNotBlank() || it.title.isNotBlank() }
    }
}
