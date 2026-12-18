package com.emill21.nesos

import android.content.Context
import android.content.SharedPreferences

/** All user settings live in one SharedPreferences file so the island can react to changes live. */
object Prefs {
    const val FILE = "nesos"

    const val ENABLED = "enabled"
    const val NOTIFICATIONS = "notifications"
    const val MEDIA = "media"
    const val SYSTEM_ALERTS = "system_alerts"
    const val HIDE_IDLE = "hide_idle"
    const val HIDE_LANDSCAPE = "hide_landscape"
    const val HIDE_FULLSCREEN = "hide_fullscreen"
    const val HAPTICS = "haptics"
    const val PRIVATE_LOCK = "private_lock"
    const val WIDTH = "width"
    const val HEIGHT = "height"
    const val OFFSET_X = "offset_x"
    const val OFFSET_Y = "offset_y"
    const val NOTIF_SECONDS = "notif_seconds"

    val boolDefaults = mapOf(
        ENABLED to true,
        NOTIFICATIONS to true,
        MEDIA to true,
        SYSTEM_ALERTS to true,
        HIDE_IDLE to false,
        HIDE_LANDSCAPE to true,
        HIDE_FULLSCREEN to false,
        HAPTICS to true,
        PRIVATE_LOCK to true,
    )

    val floatDefaults = mapOf(
        WIDTH to 96f,
        HEIGHT to 32f,
        OFFSET_X to 0f,
        OFFSET_Y to 0f,
        NOTIF_SECONDS to 4f,
    )

    fun sp(c: Context): SharedPreferences = c.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun bool(c: Context, key: String): Boolean = sp(c).getBoolean(key, boolDefaults[key] ?: false)

    fun float(c: Context, key: String): Float = sp(c).getFloat(key, floatDefaults[key] ?: 0f)

    fun setBool(c: Context, key: String, v: Boolean) = sp(c).edit().putBoolean(key, v).apply()

    fun setFloat(c: Context, key: String, v: Float) = sp(c).edit().putFloat(key, v).apply()

    fun resetLayout(c: Context) {
        sp(c).edit()
            .remove(WIDTH).remove(HEIGHT).remove(OFFSET_X).remove(OFFSET_Y)
            .apply()
    }
}
