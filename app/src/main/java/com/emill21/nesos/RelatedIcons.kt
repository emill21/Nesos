package com.emill21.nesos

/** Which icons belong to each item, so Wi-Fi only offers Wi-Fi icons, music only music ones, and so on. */
object RelatedIcons {
    /**
     * [library]: how the names of its library icons start, whole words only ("wifi" is wifi and wifi-check).
     * "=name" is only that one, "!word" leaves out names with that word.
     * [own]: built-in icons. [moving]: moving icons.
     */
    private class Topic(library: String, own: String, moving: String) {
        private val words = library.split(' ')
        val starts = words.filter { it[0] != '=' && it[0] != '!' }
        val exact = words.filter { it[0] == '=' }.map { it.drop(1) }.toSet()
        val not = words.filter { it[0] == '!' }.map { it.drop(1) }
        val own = own.split(' ').filter { it.isNotEmpty() }
        val moving = moving.split(' ').filter { it.isNotEmpty() }

        fun fits(name: String) = name in exact ||
            starts.any { name == it || name.startsWith("$it-") } && not.none { "-$name-".contains("-$it-") }
    }

    /** Checks, alerts and switches say what happened (on, off, connected), so every event keeps them. */
    private const val STATUS = "check check_circle check_badge cross cross_circle check_cross exclaim exclaim_two exclaim_circle exclaim_badge warning info switch switch_check checkbox radio"

    private val unlock = Topic("lock key fingerprint face-recognition shield-lock shield-key shield-check =shield =shield-outline !percent", "unlock lock fingerprint face security vpn", "unlock lock check check_circle check_badge")
    private val power = Topic("battery power-plug power-socket lightning-bolt ev-plug ev-station =bolt =flash =flash-outline =home-battery !bluetooth", "bolt charging battery battery_alert battery_std plug power power_off ev", "battery bolt power $STATUS")
    private val saver = Topic("battery leaf recycle =sprout =sprout-outline =power-sleep !bluetooth", "saver battery battery_std battery_alert charging", "battery $STATUS")
    private val wifi = Topic("wifi router router-wireless access-point signal network ethernet lan", "wifi wifi_off signal", "wifi $STATUS")
    private val hotspot = Topic("access-point wifi broadcast router-wireless antenna signal =radio-tower =cellphone-wireless", "hotspot hotspot_off wifi signal", "wifi $STATUS")
    private val vpn = Topic("vpn key shield lock incognito tunnel security !percent !airplane !car !sun !moon !sword !cross !bug", "vpn vpn_lock security lock language", "lock unlock $STATUS")
    private val phones = Topic("headphones headset earbuds =music-note-bluetooth", "headphones headset headset_off bluetooth music", "sound $STATUS")
    private val bluetooth = Topic("bluetooth =headphones-bluetooth =speaker-bluetooth =phone-bluetooth =phone-bluetooth-outline =mouse-bluetooth =music-note-bluetooth", "bluetooth bluetooth_off bluetooth_on", STATUS)
    private val devices = Topic("bluetooth headphones speaker watch earbuds =car =car-side =car-connected =headphones-bluetooth =mouse-bluetooth =keyboard =gamepad-variant =laptop !export !import", "bluetooth_on bluetooth car watch speaker headphones headset keyboard laptop", STATUS)
    private val plane = Topic("airplane airport =shield-airplane =shield-airplane-outline", "plane plane_off", STATUS)
    private val location = Topic("map-marker crosshairs compass navigation pin =map =map-outline =map-search =marker", "location location_off near_me navigation map", STATUS)
    private val sound = Topic("volume bell vibrate speaker =alarm-bell", "vibrate bell bell_off bell_ring speaker speaker_low mute", "bell sound $STATUS")
    private val dnd = Topic("bell-off bell-cancel bell-sleep bell-minus moon sleep =minus-circle =minus-circle-outline =weather-night =cancel =volume-off =volume-mute", "dnd dnd_off moon bell_off mute", "bell minus $STATUS")
    private val brightness = Topic("brightness lightbulb =weather-sunny =white-balance-sunny =theme-light-dark", "brightness bright sun light", "slider $STATUS")
    private val theme = Topic("theme-light-dark moon brightness =weather-night =weather-sunny =white-balance-sunny =lightbulb-night =lightbulb-night-outline", "theme moon sun brightness", STATUS)
    private val rotate = Topic("screen-rotation phone-rotate rotate =crop-rotate", "rotate rotate_lock smartphone sync", "refresh lock unlock $STATUS")
    private val usb = Topic("usb cable-data harddisk sd =eject =eject-outline =mouse =keyboard =gamepad-variant =printer", "usb eject sd storage keyboard", STATUS)
    private val internet = Topic("signal wifi network web earth access-point router =cellphone-wireless !box !plus !minus", "signal wifi wifi_off data language", "wifi $STATUS")
    private val torch = Topic("flashlight torch spotlight lightbulb flash !eye", "torch flash_off light bolt", "bolt switch switch_check power")
    private val rain = Topic("umbrella weather-rainy weather-pouring weather-partly-rainy weather-lightning weather-snowy-rainy weather-hail weather-cloudy =water =water-outline =cloud =cloud-outline", "umbrella cloud snow", "exclaim exclaim_two exclaim_circle exclaim_badge warning info")
    private val music = Topic("music playlist headphones album guitar piano disc equalizer radio speaker play pause microphone =record-player =waveform =image-album !box !message !question", "music eq equalizer album headphones play play_circle pause speaker mic", "sound pulse heart star")
    private val volume = Topic("volume speaker surround-sound equalizer =waveform =tune =tune-vertical", "speaker speaker_low mute eq equalizer", "sound slider up down plus minus")
    private val progress = Topic("download upload progress sync loading update tray inbox cloud-download cloud-upload cloud-sync file-download file-upload folder-download folder-upload", "download cloud_download upload sync data", "down up loading refresh hourglass check check_circle")
    private val directions = Topic("navigation map directions sign-direction arrow-up arrow-left arrow-right arrow-top arrow-u compass crosshairs road highway routes =car =car-side =walk =bus =train =bike =motorbike =ferry =flag-checkered", "navigation directions near_me map location car", "up")
    private val timer = Topic("timer clock alarm watch !light !panel !bell !export !import", "timer alarm hourglass watch", "clock hourglass bell")
    private val call = Topic("phone voicemail !rotate !bluetooth", "phone phone_talk call_end smartphone mic mic_off", "bell pulse sound")
    private val recording = Topic("record video movie-open camera monitor projector-screen !party !timer", "rec record videocam camera smartphone", "pulse eye")
    private val speed = Topic("speedometer gauge network download upload signal swap-vertical transfer", "speed data signal download upload wifi", "down up pulse")
    private val voice = Topic("microphone waveform record account-voice !player", "mic mic_off record rec eq", "sound pulse")
    private val countdown = Topic("calendar clock timer party-popper cake gift star =airplane =heart =palm-tree =pine-tree =firework =school =ring", "event timer alarm hourglass gift star heart trophy", "clock hourglass star heart sparkle bell")

    private val topics = mapOf(
        Prefs.UNLOCK_ANIM to unlock,
        Prefs.CHARGE_ALERT to power, Prefs.UNPLUG_ALERT to power, Prefs.LOW_BATTERY to power, Prefs.FULL_ALERT to power, Prefs.CHARGE_PILL to power,
        Prefs.EV_SAVER_ON to saver, Prefs.EV_SAVER_OFF to saver,
        Prefs.EV_WIFI_ON to wifi, Prefs.EV_WIFI_OFF to wifi,
        Prefs.EV_HOTSPOT_ON to hotspot, Prefs.EV_HOTSPOT_OFF to hotspot,
        Prefs.EV_VPN_ON to vpn, Prefs.EV_VPN_OFF to vpn,
        Prefs.EV_PHONES_ON to phones, Prefs.EV_PHONES_OFF to phones,
        Prefs.EV_BT_ON to bluetooth, Prefs.EV_BT_OFF to bluetooth, Prefs.BT_ALERT to devices,
        Prefs.EV_AIR_ON to plane, Prefs.EV_AIR_OFF to plane,
        Prefs.EV_LOC_ON to location, Prefs.EV_LOC_OFF to location,
        Prefs.RINGER_ALERT to sound, Prefs.EV_DND_ON to dnd, Prefs.EV_DND_OFF to dnd,
        Prefs.EV_BRIGHTNESS to brightness, Prefs.EV_THEME to theme,
        Prefs.EV_ROTATE_ON to rotate, Prefs.EV_ROTATE_OFF to rotate,
        Prefs.EV_USB_ON to usb, Prefs.EV_USB_OFF to usb,
        Prefs.NET_ALERT to internet, Prefs.TORCH_ALERT to torch, Prefs.RAIN_ALERT to rain,
        Prefs.MEDIA to music, Prefs.LIVE_TORCH to torch, Prefs.LIVE_VOLUME to volume, Prefs.LIVE_PROGRESS to progress,
        Prefs.LIVE_NAV to directions, Prefs.LIVE_TIMERS to timer, Prefs.LIVE_CALLS to call, Prefs.LIVE_RECORD to recording,
        Prefs.LIVE_SPEED to speed, Prefs.LIVE_VOICE to voice, Prefs.COUNTDOWN_ON to countdown,
    )

    fun has(item: IslandItem) = item.key in topics

    /** Built-in icons for [item], as (name, label). */
    fun own(item: IslandItem): List<Pair<String, String>> =
        topics[item.key]?.own?.mapNotNull { g -> Glyphs.label(g)?.let { g to it } } ?: listOf(item.glyph to item.title)

    /** Moving icons for [item], as (name, label). */
    fun moving(item: IslandItem): List<Pair<String, String>> =
        topics[item.key]?.moving?.mapNotNull { m -> AnimIcons.label(m)?.let { m to it } } ?: emptyList()

    /** Library icons for [item], the closest matches first. Reads the library, so not on the main thread. */
    fun library(item: IslandItem): List<IconLibrary.Entry> {
        val t = topics[item.key] ?: return emptyList()
        fun rank(name: String) = t.starts.indexOfFirst { name == it || name.startsWith("$it-") }.let { if (it < 0) t.starts.size else it }
        return IconLibrary.entries.filter { t.fits(it.key.removePrefix(IconLibrary.PREFIX)) }
            .sortedBy { rank(it.key.removePrefix(IconLibrary.PREFIX)) }
    }
}
