package com.emill21.nesos

import android.content.Context

/**
 * Per-item looks: each alert or live pill (Wi-Fi connected, flashlight, timers…) can have its
 * own colour, icon, animation and timing. Anything left unset follows the global settings.
 */
data class ItemStyle(
    val color: Int? = null,
    val glyph: String? = null,
    /** Morph style: smooth | bouncy | jelly | snappy | gentle. */
    val anim: String? = null,
    /** How the content appears: fade | slide | pop. */
    val content: String? = null,
    /** How long an alert stays, in seconds. */
    val secs: Float? = null,
    val label: String? = null,
    val haptic: Boolean? = null,
) {
    val isDefault get() = this == ItemStyle()
}

object ItemStyles {
    private const val PREFIX = "item_"
    private val fields = listOf("color", "glyph", "anim", "content", "secs", "label", "haptic")

    private fun k(id: String, field: String) = "$PREFIX${id}_$field"

    fun get(c: Context, id: String): ItemStyle {
        if (id.isEmpty()) return ItemStyle()
        val sp = Prefs.sp(c)
        fun s(f: String) = sp.getString(k(id, f), null)?.takeIf { it.isNotEmpty() }
        return ItemStyle(
            color = s("color")?.toLongOrNull()?.toInt(),
            glyph = s("glyph"),
            anim = s("anim"),
            content = s("content"),
            secs = s("secs")?.toFloatOrNull(),
            label = s("label"),
            haptic = s("haptic")?.let { it == "true" },
        )
    }

    /** Sets one field; null or "" puts it back to the default. */
    fun set(c: Context, id: String, field: String, value: String?) {
        val e = Prefs.sp(c).edit()
        if (value.isNullOrEmpty()) e.remove(k(id, field)) else e.putString(k(id, field), value)
        e.apply()
    }

    fun reset(c: Context, id: String) {
        val e = Prefs.sp(c).edit()
        fields.forEach { e.remove(k(id, it)) }
        e.apply()
    }
}
