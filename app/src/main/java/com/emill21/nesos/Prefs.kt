package com.emill21.nesos

import android.content.Context
import android.content.SharedPreferences

/** All user settings live in one SharedPreferences file so the island can react to changes live. */
object Prefs {
    const val FILE = "nesos"

    // ---- Island & appearance ----
    const val ENABLED = "enabled"
    const val OUTLINE = "outline"                 // none | subtle | album
    const val ISLAND_COLOR = "island_color"       // black | graphite | midnight
    const val FONT = "font"                       // default | rounded | condensed | serif | mono
    const val TEXT_SCALE = "text_scale"
    const val CARD_RADIUS = "card_radius"
    const val ISLAND_RADIUS = "island_radius"     // dp; 48 = fully round
    const val GLOW = "glow"
    const val BUBBLE = "bubble"
    const val BUBBLE_SIDE = "bubble_side"         // auto | right | left
    const val DROP_CARDS = "drop_cards"
    const val DROP_GAP = "drop_gap"
    const val GOO = "goo"
    const val TWO_MODE = "two_mode"               // split | bubble
    const val ACCENT = "accent"                   // auto | purple | blue | green | pink | orange
    const val CARD_SHADOW = "card_shadow"
    const val IDLE_SHOWS = "idle_shows"           // nothing | ring | battery | time
    const val ONBOARDED = "onboarded"
    const val APP_THEME = "app_theme"             // system | light | dark
    const val APP_COLORS = "app_colors"           // wallpaper | nesos

    // ---- Size & position ----
    const val WIDTH = "width"
    const val HEIGHT = "height"
    const val OFFSET_X = "offset_x"
    const val OFFSET_Y = "offset_y"
    const val MUSIC_EXTRA = "music_extra"
    const val EDGE_MARGIN = "edge_margin"
    const val AVOID_ICONS = "avoid_icons"
    const val ICON_GAP = "icon_gap"
    const val CAM_GAP = "cam_gap"                 // dp between the camera and what is beside it

    // ---- Animation ----
    const val ANIM_STYLE = "anim_style"           // smooth | bouncy | jelly | snappy | gentle
    const val ANIM_SPEED = "anim_speed"
    const val CONTENT_ANIM = "content_anim"       // fade | slide | pop
    const val TAP_RIPPLE = "tap_ripple"
    const val PRESS_SQUISH = "press_squish"
    const val ARRIVAL_WIGGLE = "arrival_wiggle"
    const val CHARGE_SWEEP = "charge_sweep"
    const val CHARGE_ANIM = "charge_anim"
    const val APP_GLOW = "app_glow"
    const val EDITOR_LAYOUT = "editor_layout"     // tabs | both
    const val PET = "pet"
    const val PET_KIND = "pet_kind"               // cat | bunny | blob | ghost
    const val SCREEN_TIME = "screen_time"
    const val SCREEN_TIME_MIN = "screen_time_min"         // sweep | glow | rings | sparks | fill
    const val UNLOCK_ANIM = "unlock_anim"

    // ---- Music ----
    const val MEDIA = "media"
    const val ART_IN_PILL = "art_in_pill"
    const val SPIN_ART = "spin_art"
    const val WAVEFORM = "waveform"
    const val WAVE_STYLE = "wave_style"           // bars | mirror | wave | dots
    const val WAVE_ALBUM_COLOR = "wave_album_color"
    const val PLAYER_TINT = "player_tint"
    const val PLAYER_BG = "player_bg"             // blur | tint | plain
    const val PLAYER_STYLE = "player_style"       // classic | lyrics | waveform | glass | carousel
    const val PLAYER_VOLUME = "player_volume"
    const val PLAYER_QUEUE = "player_queue"
    const val PILL_RIGHT = "pill_right"           // wave | time | none
    const val AUDIO_REACTIVE = "audio_reactive"
    const val TAP_MUSIC = "tap_music"             // player | playpause | app
    const val PLAYER_SECONDS = "player_seconds"
    const val PAUSE_LINGER = "pause_linger"

    // ---- Notifications ----
    const val NOTIFICATIONS = "notifications"
    const val NOTIF_TEXT = "notif_text"
    const val NOTIF_APPNAME = "notif_appname"
    const val NOTIF_AVATARS = "notif_avatars"
    const val NOTIF_SILENT = "notif_silent"
    const val RESPECT_DND = "respect_dnd"
    const val PRIVATE_LOCK = "private_lock"
    const val NOTIF_SECONDS = "notif_seconds"
    const val EXCLUDED = "excluded_apps"

    // ---- Live activities ----
    const val LIVE_TIMERS = "live_timers"
    const val LIVE_PROGRESS = "live_progress"
    const val LIVE_FIRST = "live_first"
    const val HIDE_SYSTEM_CHIP = "hide_system_chip"
    const val LIVE_NAV = "live_nav"
    const val LIVE_CALLS = "live_calls"
    const val LIVE_RECORD = "live_record"
    const val COUNTDOWN_ON = "countdown_on"
    const val COUNTDOWN_AT = "countdown_at"       // wall clock ms, stored as string
    const val COUNTDOWN_LABEL = "countdown_label"
    const val WEATHER_ON = "weather_on"
    const val RAIN_ALERT = "rain_alert"
    const val WEATHER_LAT = "weather_lat"
    const val WEATHER_LON = "weather_lon"
    const val WEATHER_PLACE = "weather_place"
    const val PRIVACY_DOTS = "privacy_dots"
    const val SKIN = "skin"                       // classic | neon | glass | rainbow
    const val LYRICS = "lyrics"
    const val PLAYER_ACTIONS = "player_actions"
    const val OUTPUT_CHIP = "output_chip"

    // ---- Battery ----
    const val CHARGE_ALERT = "charge_alert"
    const val UNPLUG_ALERT = "unplug_alert"
    const val FULL_ALERT = "full_alert"
    const val LOW_BATTERY = "low_battery"
    const val LOW_LEVEL = "low_level"
    const val CHARGE_PILL = "charge_pill"
    const val BATTERY_DETAILS = "battery_details"
    const val TEMP_UNIT = "temp_unit"             // f | c

    // ---- Other alerts ----
    const val RINGER_ALERT = "ringer_alert"
    const val DND_ALERT = "dnd_alert"
    const val TORCH_ALERT = "torch_alert"
    const val NET_ALERT = "net_alert"
    const val HEADSET_ALERT = "headset_alert"
    const val BT_ALERT = "bt_alert"
    const val ALERT_SECONDS = "alert_seconds"

    // ---- Events (each on/off is its own switch) ----
    const val EV_SAVER_ON = "ev_saver_on"
    const val EV_SAVER_OFF = "ev_saver_off"
    const val EV_WIFI_ON = "ev_wifi_on"
    const val EV_WIFI_OFF = "ev_wifi_off"
    const val EV_HOTSPOT_ON = "ev_hotspot_on"
    const val EV_HOTSPOT_OFF = "ev_hotspot_off"
    const val EV_VPN_ON = "ev_vpn_on"
    const val EV_VPN_OFF = "ev_vpn_off"
    const val EV_PHONES_ON = "ev_phones_on"
    const val EV_PHONES_OFF = "ev_phones_off"
    const val EV_BT_ON = "ev_bt_on"
    const val EV_BT_OFF = "ev_bt_off"
    const val EV_AIR_ON = "ev_air_on"
    const val EV_AIR_OFF = "ev_air_off"
    const val EV_LOC_ON = "ev_loc_on"
    const val EV_LOC_OFF = "ev_loc_off"
    const val EV_DND_ON = "ev_dnd_on"
    const val EV_DND_OFF = "ev_dnd_off"
    const val EV_BRIGHTNESS = "ev_brightness"
    const val EV_THEME = "ev_theme"
    const val EV_ROTATE_ON = "ev_rotate_on"
    const val EV_ROTATE_OFF = "ev_rotate_off"
    const val EV_USB_ON = "ev_usb_on"
    const val EV_USB_OFF = "ev_usb_off"

    // ---- More live activities ----
    const val LIVE_TORCH = "live_torch"
    const val LIVE_VOLUME = "live_volume"
    const val LIVE_SPEED = "live_speed"
    const val SPEED_THRESHOLD = "speed_threshold" // KB/s
    const val LIVE_VOICE = "live_voice"

    // ---- Behaviour ----
    const val HIDE_IDLE = "hide_idle"
    const val HIDE_LANDSCAPE = "hide_landscape"
    const val HIDE_FULLSCREEN = "hide_fullscreen"
    const val HIDE_LOCKED = "hide_locked"
    const val HIDE_SHADE = "hide_shade"
    const val HIDDEN_IN_APPS = "hidden_in_apps"
    const val HAPTICS = "haptics"
    const val HAPTIC_STRENGTH = "haptic_strength" // light | medium | strong
    const val LONG_PRESS = "long_press"           // note | settings | none
    const val MEDIA_LONG_PRESS = "media_long_press" // app | note
    const val SWIPE_SKIP = "swipe_skip"
    const val TOGGLES_DRAWER = "toggles_drawer"
    const val DOUBLE_TAP = "double_tap"           // none | playpause | torch | note

    const val DRAWER_FIRST = "drawer_first"       // toggles | dock | calc | last
    const val DRAWER_LAST = "drawer_last"
    const val DOCK_APPS = "dock_apps"             // package names in order, one per line
    const val CALC_LAST = "calc_last"
    const val MIXES = "mixes"                     // saved animations, see Mixes
    const val MODES = "modes"                     // automatic modes, see Modes
    const val MODE_PILL = "mode_pill"

    const val PROGRESS_DETAILS = "progress_details"
    const val TIMER_DETAILS = "timer_details"
    const val NAV_DETAILS = "nav_details"
    const val WEATHER_DETAILS = "weather_details"
    const val CARD_LOOK = "card_look"             // classic | tonal | glass
    const val CARD_COMPACT = "card_compact"
    const val SAVER = "saver"                     // auto | always | never
    const val UPDATE_AUTO = "update_auto"
    const val UPDATE_BETA = "update_beta"
    const val UPDATE_AT = "update_at"
    const val UPDATE_FOUND = "update_found"
    const val UPDATE_SEEN = "update_seen"

    val boolDefaults = mapOf(
        PROGRESS_DETAILS to true, TIMER_DETAILS to true, NAV_DETAILS to true, WEATHER_DETAILS to true, UPDATE_AUTO to true,
        MODE_PILL to true,
        ENABLED to true, GLOW to false, BUBBLE to true, DROP_CARDS to true, GOO to true, CARD_SHADOW to true,
        PLAYER_VOLUME to true, PLAYER_QUEUE to true, AUDIO_REACTIVE to true,
        AVOID_ICONS to true,
        TAP_RIPPLE to true, PRESS_SQUISH to true, ARRIVAL_WIGGLE to false, CHARGE_SWEEP to true, UNLOCK_ANIM to true,
        MEDIA to true, ART_IN_PILL to true, SPIN_ART to false, WAVEFORM to true, WAVE_ALBUM_COLOR to true, PLAYER_TINT to true,
        NOTIFICATIONS to true, NOTIF_TEXT to true, NOTIF_APPNAME to true, NOTIF_AVATARS to true, NOTIF_SILENT to false,
        RESPECT_DND to true, PRIVATE_LOCK to true,
        LIVE_TIMERS to true, LIVE_PROGRESS to true, LIVE_FIRST to true, HIDE_SYSTEM_CHIP to true,
        LIVE_NAV to true, PET to false, SCREEN_TIME to false, APP_GLOW to true, SWIPE_SKIP to true, TOGGLES_DRAWER to true, LIVE_CALLS to true, LIVE_RECORD to true, COUNTDOWN_ON to false, WEATHER_ON to false, RAIN_ALERT to true,
        PRIVACY_DOTS to true, LYRICS to true, PLAYER_ACTIONS to true, OUTPUT_CHIP to true,
        CHARGE_ALERT to true, UNPLUG_ALERT to false, FULL_ALERT to true, LOW_BATTERY to true, CHARGE_PILL to false,
        BATTERY_DETAILS to true,
        RINGER_ALERT to true, DND_ALERT to true, TORCH_ALERT to true, NET_ALERT to false, HEADSET_ALERT to true, BT_ALERT to false,
        HIDE_IDLE to false, HIDE_LANDSCAPE to true, HIDE_FULLSCREEN to true, HIDE_LOCKED to false, HIDE_SHADE to false,
        HAPTICS to true,
        EV_SAVER_ON to false, EV_SAVER_OFF to false, EV_WIFI_ON to true, EV_WIFI_OFF to true,
        EV_HOTSPOT_ON to true, EV_HOTSPOT_OFF to true, EV_VPN_ON to true, EV_VPN_OFF to true,
        EV_PHONES_ON to true, EV_PHONES_OFF to true, EV_BT_ON to true, EV_BT_OFF to true,
        EV_AIR_ON to true, EV_AIR_OFF to true, EV_LOC_ON to false, EV_LOC_OFF to false,
        EV_DND_ON to true, EV_DND_OFF to true, EV_BRIGHTNESS to true, EV_THEME to true,
        EV_ROTATE_ON to true, EV_ROTATE_OFF to true, EV_USB_ON to true, EV_USB_OFF to true,
        LIVE_TORCH to true, LIVE_VOLUME to true, LIVE_SPEED to true, LIVE_VOICE to true,
    )

    val floatDefaults = mapOf(
        TEXT_SCALE to 1f, CARD_RADIUS to 40f, ISLAND_RADIUS to 48f, DROP_GAP to 8f,
        WIDTH to 80f, HEIGHT to 30f, OFFSET_X to 0f, OFFSET_Y to 0f, MUSIC_EXTRA to 14f, EDGE_MARGIN to 10f, ICON_GAP to 6f, CAM_GAP to 2f,
        ANIM_SPEED to 1f,
        PLAYER_SECONDS to 10f, PAUSE_LINGER to 20f,
        NOTIF_SECONDS to 4f,
        LOW_LEVEL to 20f,
        ALERT_SECONDS to 2.6f,
        SPEED_THRESHOLD to 500f,
    )

    val stringDefaults = mapOf(
        CARD_LOOK to "classic", SAVER to "auto",
        DRAWER_FIRST to "toggles", DRAWER_LAST to "toggles",
        OUTLINE to "none", ISLAND_COLOR to "black", FONT to "default", BUBBLE_SIDE to "auto", TWO_MODE to "split", ACCENT to "auto", IDLE_SHOWS to "nothing",
        APP_THEME to "system", SKIN to "classic", COUNTDOWN_LABEL to "Countdown", COUNTDOWN_AT to "0", WEATHER_LAT to "", WEATHER_LON to "", WEATHER_PLACE to "", APP_COLORS to "wallpaper", PLAYER_BG to "blur", PLAYER_STYLE to "classic", PILL_RIGHT to "wave",
        ANIM_STYLE to "smooth", CONTENT_ANIM to "fade",
        WAVE_STYLE to "bars", TAP_MUSIC to "player",
        TEMP_UNIT to "f",
        HAPTIC_STRENGTH to "light", LONG_PRESS to "note", MEDIA_LONG_PRESS to "app", CHARGE_ANIM to "sweep", EDITOR_LAYOUT to "tabs", PET_KIND to "cat", SCREEN_TIME_MIN to "30", DOUBLE_TAP to "none",
    )

    fun sp(c: Context): SharedPreferences = c.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    /**
     * What the active modes change right now. Only the running services see these; the settings
     * screens keep showing what you saved.
     */
    @Volatile var overrides: Map<String, Any> = emptyMap()
    @Volatile var overrideMix: Mix? = null

    /** Set while many settings are saved at once, so the island refreshes once and not for each. */
    @Volatile var quiet = false

    private inline fun <reified T> over(c: Context, key: String): T? =
        if (c is android.app.Service && overrides.isNotEmpty()) overrides[key] as? T else null

    fun bool(c: Context, key: String): Boolean = over<Boolean>(c, key) ?: sp(c).getBoolean(key, boolDefaults[key] ?: false)
    fun float(c: Context, key: String): Float = sp(c).getFloat(key, floatDefaults[key] ?: 0f)
    fun str(c: Context, key: String): String = over<String>(c, key) ?: sp(c).getString(key, stringDefaults[key] ?: "") ?: ""
    fun set(c: Context, key: String): Set<String> = sp(c).getStringSet(key, emptySet())?.toSet() ?: emptySet()

    fun setBool(c: Context, key: String, v: Boolean) = sp(c).edit().putBoolean(key, v).apply()
    fun setFloat(c: Context, key: String, v: Float) = sp(c).edit().putFloat(key, v).apply()
    fun setStr(c: Context, key: String, v: String) = sp(c).edit().putString(key, v).apply()
    fun setSet(c: Context, key: String, v: Set<String>) = sp(c).edit().putStringSet(key, HashSet(v)).apply()

    fun reset(c: Context, keys: Collection<String>) {
        val e = sp(c).edit()
        keys.forEach { e.remove(it) }
        e.apply()
    }

    fun resetAll(c: Context) {
        val keepA = set(c, EXCLUDED)
        val keepB = set(c, HIDDEN_IN_APPS)
        // Things you made are kept too: losing them to a settings reset would hurt.
        val made = listOf("note_draft", MIXES, MODES, DOCK_APPS, WEATHER_LAT, WEATHER_LON, WEATHER_PLACE).associateWith { sp(c).getString(it, null) }
        val done = bool(c, ONBOARDED)
        val e = sp(c).edit().clear().putBoolean(ONBOARDED, done)
        made.forEach { (k, v) -> if (v != null) e.putString(k, v) }
        e.apply()
        setSet(c, EXCLUDED, keepA)
        setSet(c, HIDDEN_IN_APPS, keepB)
    }
}
