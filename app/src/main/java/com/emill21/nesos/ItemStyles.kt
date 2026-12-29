package com.emill21.nesos

import android.content.Context

/** One side of the camera: what it shows and how. Unset fields follow the item's defaults. */
data class SideStyle(
    /** Content variant, e.g. native, glyph:bolt, ring:bolt, disc:bolt, label, value, battery, percent. */
    val variant: String? = null,
    /** still | motion | cross: how the content comes in. */
    val motion: String? = null,
    val speed: Float? = null,
    /** filled | tonal | plain */
    val iconStyle: String? = null,
    val shape: String? = null,
    /** none | glass | softglass | colorshift | hologram | particles */
    val effect: String? = null,
    val colorDay: Int? = null,
    val colorNight: Int? = null,
    /** default | rounded | condensed | mono | serif */
    val font: String? = null,
    /** small | large */
    val textSize: String? = null,
    /** regular | medium | bold */
    val weight: String? = null,
    val caps: Boolean? = null,
    /** Your own words, shown instead of the item's words or value. */
    val text: String? = null,
    /** Two or more words go on two lines, one over the other. */
    val stack: Boolean? = null,
    /** Words shown together with the icon in [variant]: label, value, percent, number, time or timer. */
    val words: String? = null,
) {
    val isDefault get() = this == SideStyle()
}

/**
 * Per-item looks, set from an item's editor: the left and right side of the camera each have
 * their own content, icon style, shape, effect and day/night colors; the item has an entry animation.
 */
data class ItemStyle(
    val left: SideStyle = SideStyle(),
    val right: SideStyle = SideStyle(),
    /** none | sprinkles | radar | wavy | halo | pixels */
    val entry: String? = null,
    /** How fast [entry] plays; 1 is normal. */
    val entrySpeed: Float? = null,
) {
    val isDefault get() = this == ItemStyle()
    fun side(right: Boolean) = if (right) this.right else left
}

object ItemStyles {
    private const val PREFIX = "item_"
    private val sideFields = listOf(
        "variant", "motion", "speed", "iconStyle", "shape", "effect", "colorDay", "colorNight",
        "font", "textSize", "weight", "caps", "text", "stack", "words",
    )
    val fields: List<String> = sideFields.map { "L_$it" } + sideFields.map { "R_$it" } + listOf("entry", "entrySpeed")

    private fun k(id: String, field: String) = "$PREFIX${id}_$field"

    fun get(c: Context, id: String): ItemStyle {
        if (id.isEmpty()) return ItemStyle()
        val sp = Prefs.sp(c)
        fun s(f: String) = sp.getString(k(id, f), null)?.takeIf { it.isNotEmpty() }
        fun side(p: String) = SideStyle(
            variant = s("${p}_variant"),
            motion = s("${p}_motion"),
            speed = s("${p}_speed")?.toFloatOrNull(),
            iconStyle = s("${p}_iconStyle"),
            shape = s("${p}_shape"),
            effect = s("${p}_effect"),
            colorDay = s("${p}_colorDay")?.toLongOrNull()?.toInt(),
            colorNight = s("${p}_colorNight")?.toLongOrNull()?.toInt(),
            font = s("${p}_font"),
            textSize = s("${p}_textSize"),
            weight = s("${p}_weight"),
            caps = s("${p}_caps")?.let { it == "true" },
            text = s("${p}_text"),
            stack = s("${p}_stack")?.let { it == "true" },
            words = s("${p}_words"),
        )
        val st = ItemStyle(left = side("L"), right = side("R"), entry = s("entry"), entrySpeed = s("entrySpeed")?.toFloatOrNull())
        return if (c is android.app.Service) Prefs.overrideMix?.on(st) ?: st else st
    }

    /** Sets one field (like "L_shape" or "entry"); null or "" puts it back to the default. */
    fun set(c: Context, id: String, field: String, value: String?) {
        val e = Prefs.sp(c).edit()
        if (value.isNullOrEmpty()) e.remove(k(id, field)) else e.putString(k(id, field), value)
        e.apply()
    }

    /** Sets the same [fields] on many items, refreshing the island once at the end. */
    fun setMany(c: Context, ids: Collection<String>, fields: List<Pair<String, String?>>) {
        val e = Prefs.sp(c).edit()
        ids.forEach { id -> fields.forEach { (f, v) -> if (v.isNullOrEmpty()) e.remove(k(id, f)) else e.putString(k(id, f), v) } }
        Prefs.quiet = true
        e.apply()
        Prefs.quiet = false
        IslandService.instance?.refresh()
    }

    fun reset(c: Context, id: String) {
        val e = Prefs.sp(c).edit()
        fields.forEach { e.remove(k(id, it)) }
        e.apply()
    }

    /** Everything saved for an item, so a change can be undone. */
    fun snapshot(c: Context, id: String): Map<String, String?> = fields.associateWith { Prefs.sp(c).getString(k(id, it), null) }

    fun restore(c: Context, id: String, saved: Map<String, String?>) = setMany(c, listOf(id), saved.toList())

    fun colorString(color: Int) = (color.toLong() and 0xFFFFFFFFL).toString()
}

/** Item defaults and the choices each side offers. */
object ItemDefaults {
    private val batteryKinds = setOf(AlertKind.CHARGING, AlertKind.UNPLUGGED, AlertKind.LOW_BATTERY, AlertKind.FULL)

    fun isBattery(item: IslandItem?) = item?.kind in batteryKinds || item?.key == Prefs.CHARGE_PILL

    /** Variants that show words or numbers (they get the Text options). */
    val textVariants = setOf("label", "value", "percent", "number", "time", "iconlabel", "timer")

    /**
     * What a side shows, as its icon and its words. Either can be "none".
     * Sides saved before both could be picked keep looking the same.
     */
    fun parts(item: IslandItem, st: SideStyle, right: Boolean): Pair<String, String> {
        val v = st.variant ?: variant(item, right)
        return when (v) {
            "none" -> "none" to "none"
            "iconlabel" -> "glyph:${item.glyph}" to "label"
            in textVariants -> "none" to v
            else -> v to (st.words ?: "none")
        }
    }

    /** The reverse of [parts]: the variant and words settings to save. Null means the default. */
    fun join(item: IslandItem, right: Boolean, icon: String, words: String): Pair<String?, String?> {
        val v = if (icon != "none") icon else words
        return v.takeIf { it != variant(item, right) } to words.takeIf { icon != "none" && it != "none" }
    }

    /** The words for a words choice. [ticking] is a running time or percentage, if there is one. */
    fun words(kind: String, label: String, value: String, ticking: String? = null): String {
        val level = value.filter { it.isDigit() }.take(3).toIntOrNull()
        return when (kind) {
            "label" -> label
            "value" -> value
            "percent" -> level?.let { "$it%" } ?: value
            "number" -> level?.toString() ?: value
            "time", "timer" -> ticking ?: value
            else -> ""
        }
    }

    fun variant(item: IslandItem?, right: Boolean): String = when {
        item == null -> if (right) "value" else "native"
        item.key == Prefs.MEDIA -> "native"
        item.key == Prefs.CHARGE_PILL -> if (right) "percent" else "native"
        !item.alert -> if (right) "timer" else "native"
        right -> if (isBattery(item)) "battery" else "value"
        else -> "native"
    }

    /** Icon variants for one side, as (variant, short name). */
    fun iconVariants(item: IslandItem, right: Boolean): List<Pair<String, String>> {
        val g = item.glyph
        val glyphs = listOf("glyph:$g" to "Rounded", "glyph:$g@o" to "Outlined", "glyph:$g@s" to "Sharp", "ring:$g" to "Ring", "disc:$g" to "Disc")
        return when {
            item.key == Prefs.MEDIA -> if (right) listOf("native" to "Wave", "glyph:eq" to "Sound", "glyph:equalizer" to "Bars", "dot" to "Dot", "none" to "None")
                else listOf("native" to "Album art") + glyphs + listOf("glyph:album" to "Album", "glyph:headphones" to "Headphones", "none" to "None")
            item.key == Prefs.CHARGE_PILL -> if (right) listOf(
                "battery" to "Battery", "battery_o" to "Outline", "battery_v" to "Vertical", "battery_vo" to "Outline", "none" to "None",
            ) else listOf("native" to "Bolt") + glyphs + listOf("glyph:charging" to "Battery", "glyph:plug" to "Plug", "none" to "None")
            !item.alert -> if (right) listOf("dot" to "Dot", "glyph:$g" to "Icon", "none" to "None")
                else listOf("native" to "App icon") + glyphs + listOf("none" to "None")
            right && isBattery(item) -> listOf(
                "battery" to "Battery", "battery_o" to "Outline", "battery_v" to "Vertical", "battery_vo" to "Outline",
                "glyph:$g" to "Icon", "none" to "None",
            )
            right -> listOf("glyph:$g" to "Icon", "glyph:$g@o" to "Outlined", "dot" to "Dot", "none" to "None")
            else -> listOf("native" to "Auto") + glyphs + listOf("none" to "None")
        }
    }

    /** Text variants for one side. */
    fun textVariants(item: IslandItem, right: Boolean): List<Pair<String, String>> = when {
        item.key == Prefs.MEDIA -> if (right) listOf("time" to "Time left", "label" to "Song") else listOf("label" to "Song", "time" to "Time left")
        item.key == Prefs.CHARGE_PILL -> if (right) listOf("percent" to "50%", "number" to "50", "label" to "Words") else listOf("label" to "Words", "percent" to "50%", "number" to "50")
        !item.alert -> if (right) listOf("timer" to "Timer", "label" to "Words") else listOf("label" to "Words", "timer" to "Timer")
        right && isBattery(item) -> listOf("percent" to "50%", "number" to "50", "value" to "Value", "label" to "Words")
        right -> listOf("value" to "Value", "label" to "Words")
        else -> listOf("label" to "Words", "value" to "Value")
    }
}
