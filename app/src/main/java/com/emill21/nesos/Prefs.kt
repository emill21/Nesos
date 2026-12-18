package com.emill21.nesos

import android.content.Context
import android.content.SharedPreferences

/** All user settings live in one SharedPreferences file so the island can react to changes live. */
object Prefs {
    const val FILE = "nesos"

    // ---- on / off ----
    const val ENABLED = "enabled"
    const val NOTIFICATIONS = "notifications"
    const val NOTIF_TEXT = "notif_text"
    const val NOTIF_APPNAME = "notif_appname"
    const val RESPECT_DND = "respect_dnd"
    const val PRIVATE_LOCK = "private_lock"
    const val MEDIA = "media"
    const val ART_IN_PILL = "art_in_pill"
    const val WAVEFORM = "waveform"
    const val WAVE_ALBUM_COLOR = "wave_album_color"
    const val PLAYER_TINT = "player_tint"
    const val CHARGE_ALERT = "charge_alert"
    const val UNPLUG_ALERT = "unplug_alert"
    const val LOW_BATTERY = "low_battery"
    const val RINGER_ALERT = "ringer_alert"
    const val CHARGE_PILL = "charge_pill"
    const val HIDE_IDLE = "hide_idle"
    const val HIDE_LANDSCAPE = "hide_landscape"
    const val HIDE_FULLSCREEN = "hide_fullscreen"
    const val HIDE_LOCKED = "hide_locked"
    const val HAPTICS = "haptics"
    const val BOUNCY = "bouncy"

    // ---- numbers ----
    const val WIDTH = "width"
    const val HEIGHT = "height"
    const val OFFSET_X = "offset_x"
    const val OFFSET_Y = "offset_y"
    const val MUSIC_EXTRA = "music_extra"
    const val EDGE_MARGIN = "edge_margin"
    const val NOTIF_SECONDS = "notif_seconds"
    const val PLAYER_SECONDS = "player_seconds"
    const val PAUSE_LINGER = "pause_linger"
    const val ANIM_SPEED = "anim_speed"
    const val TEXT_SCALE = "text_scale"

    // ---- choices ----
    const val TAP_MUSIC = "tap_music"          // player | playpause | app
    const val LONG_PRESS = "long_press"        // settings | none
    const val HAPTIC_STRENGTH = "haptic_strength" // light | medium | strong
    const val OUTLINE = "outline"              // none | subtle | album

    // ---- sets ----
    const val EXCLUDED = "excluded_apps"

    val boolDefaults = mapOf(
        ENABLED to true,
        NOTIFICATIONS to true,
        NOTIF_TEXT to true,
        NOTIF_APPNAME to true,
        RESPECT_DND to true,
        PRIVATE_LOCK to true,
        MEDIA to true,
        ART_IN_PILL to true,
        WAVEFORM to true,
        WAVE_ALBUM_COLOR to true,
        PLAYER_TINT to true,
        CHARGE_ALERT to true,
        UNPLUG_ALERT to false,
        LOW_BATTERY to true,
        RINGER_ALERT to true,
        CHARGE_PILL to false,
        HIDE_IDLE to false,
        HIDE_LANDSCAPE to true,
        HIDE_FULLSCREEN to false,
        HIDE_LOCKED to false,
        HAPTICS to true,
        BOUNCY to false,
    )

    val floatDefaults = mapOf(
        WIDTH to 96f,
        HEIGHT to 32f,
        OFFSET_X to 0f,
        OFFSET_Y to 0f,
        MUSIC_EXTRA to 24f,
        EDGE_MARGIN to 10f,
        NOTIF_SECONDS to 4f,
        PLAYER_SECONDS to 10f,
        PAUSE_LINGER to 20f,
        ANIM_SPEED to 1f,
        TEXT_SCALE to 1f,
    )

    val stringDefaults = mapOf(
        TAP_MUSIC to "player",
        LONG_PRESS to "settings",
        HAPTIC_STRENGTH to "light",
        OUTLINE to "none",
    )

    fun sp(c: Context): SharedPreferences = c.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun bool(c: Context, key: String): Boolean = sp(c).getBoolean(key, boolDefaults[key] ?: false)
    fun float(c: Context, key: String): Float = sp(c).getFloat(key, floatDefaults[key] ?: 0f)
    fun str(c: Context, key: String): String = sp(c).getString(key, stringDefaults[key] ?: "") ?: ""
    fun set(c: Context, key: String): Set<String> = sp(c).getStringSet(key, emptySet())?.toSet() ?: emptySet()

    fun setBool(c: Context, key: String, v: Boolean) = sp(c).edit().putBoolean(key, v).apply()
    fun setFloat(c: Context, key: String, v: Float) = sp(c).edit().putFloat(key, v).apply()
    fun setStr(c: Context, key: String, v: String) = sp(c).edit().putString(key, v).apply()
    fun setSet(c: Context, key: String, v: Set<String>) = sp(c).edit().putStringSet(key, HashSet(v)).apply()

    fun resetLayout(c: Context) {
        sp(c).edit()
            .remove(WIDTH).remove(HEIGHT).remove(OFFSET_X).remove(OFFSET_Y)
            .remove(MUSIC_EXTRA).remove(EDGE_MARGIN)
            .apply()
    }

    fun resetAll(c: Context) {
        val keep = set(c, EXCLUDED)
        sp(c).edit().clear().apply()
        setSet(c, EXCLUDED, keep)
    }
}
