package com.emill21.nesos

import android.content.Context

/**
 * Per-item looks: each alert or live pill (Wi-Fi connected, flashlight, timers…) can have its
 * own colours, icon, layout, edge, animation and timing. Anything unset follows the defaults.
 */
data class ItemStyle(
    /** Accent: the value text, timer, progress and edge. */
    val color: Int? = null,
    /** The icon's own colour (defaults to the accent). */
    val iconColor: Int? = null,
    /** The words' colour (defaults to white). */
    val textColor: Int? = null,
    val glyph: String? = null,
    /** none | circle | square: a tinted shape behind the icon. */
    val iconBg: String? = null,
    /** small | medium | large */
    val iconSize: String? = null,
    /** Icon on the right of the camera, words on the left. */
    val swap: Boolean? = null,
    val showIcon: Boolean? = null,
    val showLabel: Boolean? = null,
    val showValue: Boolean? = null,
    val label: String? = null,
    /** Replaces the value on the right (alerts only), like "On". */
    val value: String? = null,
    /** small | medium | large */
    val textSize: String? = null,
    val bold: Boolean? = null,
    /** none | line | glow: an edge around the island in the accent colour. */
    val edge: String? = null,
    /** A soft wash of the accent colour inside the island. */
    val tint: Boolean? = null,
    /** ring | bar | percent: how progress is drawn (live pills). */
    val progress: String? = null,
    /** Morph style: smooth | bouncy | jelly | snappy | gentle. */
    val anim: String? = null,
    /** How the content appears: fade | slide | pop. */
    val content: String? = null,
    /** Animation speed multiplier. */
    val speed: Float? = null,
    /** none | wiggle | pulse | bounce | ripple: a flourish when it arrives. */
    val effect: String? = null,
    /** How long an alert stays, in seconds. */
    val secs: Float? = null,
    val haptic: Boolean? = null,
) {
    val isDefault get() = this == ItemStyle()

    fun iconScale() = when (iconSize) {
        "small" -> 0.8f
        "large" -> 1.25f
        else -> 1f
    }

    fun textScale() = when (textSize) {
        "small" -> 0.88f
        "large" -> 1.14f
        else -> 1f
    }
}

object ItemStyles {
    private const val PREFIX = "item_"
    val fields = listOf(
        "color", "iconColor", "textColor", "glyph", "iconBg", "iconSize", "swap", "showIcon", "showLabel", "showValue",
        "label", "value", "textSize", "bold", "edge", "tint", "progress", "anim", "content", "speed", "effect", "secs", "haptic",
    )

    private fun k(id: String, field: String) = "$PREFIX${id}_$field"

    fun get(c: Context, id: String): ItemStyle {
        if (id.isEmpty()) return ItemStyle()
        val sp = Prefs.sp(c)
        fun s(f: String) = sp.getString(k(id, f), null)?.takeIf { it.isNotEmpty() }
        fun col(f: String) = s(f)?.toLongOrNull()?.toInt()
        fun bool(f: String) = s(f)?.let { it == "true" }
        return ItemStyle(
            color = col("color"),
            iconColor = col("iconColor"),
            textColor = col("textColor"),
            glyph = s("glyph"),
            iconBg = s("iconBg"),
            iconSize = s("iconSize"),
            swap = bool("swap"),
            showIcon = bool("showIcon"),
            showLabel = bool("showLabel"),
            showValue = bool("showValue"),
            label = s("label"),
            value = s("value"),
            textSize = s("textSize"),
            bold = bool("bold"),
            edge = s("edge"),
            tint = bool("tint"),
            progress = s("progress"),
            anim = s("anim"),
            content = s("content"),
            speed = s("speed")?.toFloatOrNull(),
            effect = s("effect"),
            secs = s("secs")?.toFloatOrNull(),
            haptic = bool("haptic"),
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

    /** Copies one item's look onto others. */
    fun copy(c: Context, from: String, to: List<String>) {
        val sp = Prefs.sp(c)
        val e = sp.edit()
        for (t in to) {
            if (t == from) continue
            fields.forEach { f ->
                val v = sp.getString(k(from, f), null)
                if (v.isNullOrEmpty()) e.remove(k(t, f)) else e.putString(k(t, f), v)
            }
        }
        e.apply()
    }
}
