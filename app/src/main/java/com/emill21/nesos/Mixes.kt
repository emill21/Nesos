package com.emill21.nesos

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** A saved animation: how the content arrives, what it does while it's showing, and what plays around the island. */
data class Mix(
    val id: String,
    val name: String,
    /** A [Motions] name, or one of your own (see [CustomMotion]). */
    val motion: String = "motion",
    val speed: Float = 1f,
    val effect: String = "none",
    val entry: String = "none",
) {
    /** [st] with this animation on both sides. */
    fun on(st: ItemStyle) = st.copy(
        left = st.left.copy(motion = motion, speed = speed, effect = effect),
        right = st.right.copy(motion = motion, speed = speed, effect = effect),
        entry = entry,
    )

    /** The settings that put this animation on an item. */
    fun fields(): List<Pair<String, String?>> = listOf("L", "R").flatMap { p ->
        listOf(
            "${p}_motion" to motion.takeIf { it != "motion" },
            "${p}_speed" to speed.toString().takeIf { speed != 1f },
            "${p}_effect" to effect.takeIf { it != "none" },
        )
    } + ("entry" to entry.takeIf { it != "none" })
}

object Mixes {
    fun load(c: Context): List<Mix> = try {
        val a = JSONArray(Prefs.sp(c).getString(Prefs.MIXES, "[]"))
        List(a.length()) { i ->
            val o = a.getJSONObject(i)
            Mix(
                o.getString("id"), o.getString("name"), o.optString("motion", "motion"), o.optDouble("speed", 1.0).toFloat(),
                o.optString("effect", "none"), o.optString("entry", "none"),
            )
        }
    } catch (_: Exception) {
        emptyList()
    }

    private fun save(c: Context, all: List<Mix>) {
        val a = JSONArray()
        all.forEach { m ->
            a.put(
                JSONObject().put("id", m.id).put("name", m.name).put("motion", m.motion).put("speed", m.speed.toDouble())
                    .put("effect", m.effect).put("entry", m.entry),
            )
        }
        Prefs.setStr(c, Prefs.MIXES, a.toString())
    }

    /** Adds [m], or replaces the one with the same id. */
    fun put(c: Context, m: Mix) {
        val all = load(c)
        save(c, if (all.any { it.id == m.id }) all.map { if (it.id == m.id) m else it } else all + m)
    }

    fun remove(c: Context, id: String) = save(c, load(c).filter { it.id != id })

    /** Puts [m] on both sides of each of [items]. */
    fun apply(c: Context, m: Mix, items: Collection<String>) {
        ItemStyles.setMany(c, items, m.fields())
    }
}
