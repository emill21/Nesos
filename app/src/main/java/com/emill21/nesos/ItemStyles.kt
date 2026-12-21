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
) {
    val isDefault get() = this == ItemStyle()
    fun side(right: Boolean) = if (right) this.right else left
}

object ItemStyles {
    private const val PREFIX = "item_"
    private val sideFields = listOf("variant", "motion", "speed", "iconStyle", "shape", "effect", "colorDay", "colorNight")
    val fields: List<String> = sideFields.map { "L_$it" } + sideFields.map { "R_$it" } + listOf("entry")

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
        )
        return ItemStyle(left = side("L"), right = side("R"), entry = s("entry"))
    }

    /** Sets one field (like "L_shape" or "entry"); null or "" puts it back to the default. */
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

    /** Resets just one side's content settings (variant, motion, speed). */
    fun resetContent(c: Context, id: String, right: Boolean) {
        val p = if (right) "R" else "L"
        val e = Prefs.sp(c).edit()
        listOf("variant", "motion", "speed").forEach { e.remove(k(id, "${p}_$it")) }
        e.apply()
    }

    fun colorString(color: Int) = (color.toLong() and 0xFFFFFFFFL).toString()
}

/** Item defaults and the choices each side offers. */
object ItemDefaults {
    private val batteryKinds = setOf(AlertKind.CHARGING, AlertKind.UNPLUGGED, AlertKind.LOW_BATTERY, AlertKind.FULL)

    fun isBattery(item: IslandItem?) = item?.kind in batteryKinds || item?.key == Prefs.CHARGE_PILL

    fun variant(item: IslandItem?, right: Boolean): String = when {
        item == null -> if (right) "value" else "native"
        !item.alert -> if (right) "timer" else "native"
        right -> if (isBattery(item)) "battery" else "value"
        else -> "native"
    }

    /** Content variants offered for one side, as (variant, short name). */
    fun variants(item: IslandItem, right: Boolean): List<Pair<String, String>> {
        val g = item.glyph
        if (!item.alert) {
            return if (right) listOf("timer" to "Timer", "dot" to "Dot", "none" to "None")
            else listOf("native" to "App icon", "glyph:$g" to "Icon", "ring:$g" to "Ring", "disc:$g" to "Disc", "none" to "None")
        }
        if (right) {
            return if (isBattery(item)) listOf(
                "battery_v" to "Vertical", "battery_vo" to "Outline", "battery" to "Battery", "battery_o" to "Outline",
                "percent" to "50%", "number" to "50", "none" to "None",
            ) else listOf("value" to "Value", "glyph:$g" to "Icon", "label" to "Words", "dot" to "Dot", "none" to "None")
        }
        return listOf(
            "native" to "Auto", "glyph:$g" to "Icon", "ring:$g" to "Ring", "disc:$g" to "Disc",
            "iconlabel" to "Icon + words", "label" to "Words", "none" to "None",
        )
    }
}
