package com.emill21.nesos

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AirplanemodeActive
import androidx.compose.material.icons.rounded.AirplanemodeInactive
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryFull
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothConnected
import androidx.compose.material.icons.rounded.BluetoothDisabled
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DoNotDisturbOff
import androidx.compose.material.icons.rounded.DoNotDisturbOn
import androidx.compose.material.icons.rounded.Eject
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.HeadsetOff
import androidx.compose.material.icons.rounded.LocationOff
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.PlayCircleFilled
import androidx.compose.material.icons.rounded.PortableWifiOff
import androidx.compose.material.icons.rounded.PowerOff
import androidx.compose.material.icons.rounded.ScreenLockRotation
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material.icons.rounded.VpnLock
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material.icons.rounded.Event
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * Every thing the island can show that has its own switch, with what its settings page
 * needs: name, icon, default look, and a sample to preview.
 */
data class IslandItem(
    /** The switch's settings key; also the item's id. */
    val key: String,
    val title: String,
    val desc: String,
    val icon: ImageVector,
    val tile: Color,
    /** The icon the island draws by default (a [Glyphs] name). */
    val glyph: String,
    /** The island's default colour for it. */
    val color: Int,
    val label: String,
    val value: String,
    /** A short alert (true) or an ongoing pill (false). */
    val alert: Boolean,
    val kind: AlertKind? = null,
    val off: Boolean = false,
)

data class ItemGroup(val title: String, val items: List<IslandItem>)

object Items {
    private val GREEN = 0xFF34C759.toInt()
    private val PINK = EventWatcher.PINK
    private val TEAL = EventWatcher.TEAL
    private val AMBER = EventWatcher.AMBER
    private val GREY = EventWatcher.GREY
    private val SKY = EventWatcher.SKY
    private val VIOLET = EventWatcher.VIOLET
    private val WHITE = 0xFFFFFFFF.toInt()

    private fun ev(
        key: String, title: String, desc: String, icon: ImageVector, tile: Color, glyph: String,
        color: Int, label: String, value: String, kind: AlertKind, off: Boolean = false,
    ) = IslandItem(key, title, desc, icon, tile, glyph, if (off) GREY else color, label, value, true, kind, false)

    private fun pill(
        key: String, title: String, desc: String, icon: ImageVector, tile: Color, glyph: String,
        color: Int, label: String, value: String,
    ) = IslandItem(key, title, desc, icon, tile, glyph, color, label, value, false)

    val events: List<ItemGroup> = listOf(
        ItemGroup("Other", listOf(
            ev(Prefs.UNLOCK_ANIM, "Device unlock", "After you unlock your device", Icons.Rounded.LockOpen, Tiles.mint, "unlock", WHITE, "Unlocked", "", AlertKind.UNLOCK),
        )),
        ItemGroup("Battery", listOf(
            ev(Prefs.CHARGE_ALERT, "Charging started", "When you connect the charger", Icons.Rounded.BatteryChargingFull, Tiles.green, "bolt", GREEN, "Charging", "82%", AlertKind.CHARGING),
            ev(Prefs.UNPLUG_ALERT, "Charging stopped", "When you disconnect the charger", Icons.Rounded.PowerOff, Tiles.green, "power_off", GREY, "Unplugged", "82%", AlertKind.UNPLUGGED),
            ev(Prefs.LOW_BATTERY, "Low battery warning", "At the level you pick under Battery, then 10% and 5%", Icons.Rounded.BatteryAlert, Tiles.green, "battery_alert", 0xFFFF453A.toInt(), "Low battery", "15%", AlertKind.LOW_BATTERY),
            ev(Prefs.FULL_ALERT, "Battery charged", "When the battery is charged to 100 percent", Icons.Rounded.BatteryFull, Tiles.green, "battery", GREEN, "Fully charged", "100%", AlertKind.FULL),
        )),
        ItemGroup("Battery Saver", listOf(
            ev(Prefs.EV_SAVER_ON, "Battery Saver enabled", "When Battery Saver mode is enabled", Icons.Rounded.BatterySaver, Tiles.green, "saver", AMBER, "Battery Saver", "On", AlertKind.SAVER),
            ev(Prefs.EV_SAVER_OFF, "Battery Saver disabled", "When Battery Saver mode is disabled", Icons.Rounded.BatterySaver, Tiles.green, "saver", AMBER, "Battery Saver", "Off", AlertKind.SAVER, off = true),
        )),
        ItemGroup("Wi-Fi", listOf(
            ev(Prefs.EV_WIFI_ON, "Wi-Fi connected", "When a Wi-Fi network is connected", Icons.Rounded.Wifi, Tiles.pink, "wifi", PINK, "Wi-Fi", "Connected", AlertKind.WIFI),
            ev(Prefs.EV_WIFI_OFF, "Wi-Fi disconnected", "When a Wi-Fi network is disconnected", Icons.Rounded.WifiOff, Tiles.pink, "wifi_off", PINK, "Wi-Fi", "Disconnected", AlertKind.WIFI, off = true),
        )),
        ItemGroup("Hotspot", listOf(
            ev(Prefs.EV_HOTSPOT_ON, "Hotspot enabled", "When mobile hotspot is enabled", Icons.Rounded.WifiTethering, Tiles.pink, "hotspot", PINK, "Hotspot", "On", AlertKind.HOTSPOT),
            ev(Prefs.EV_HOTSPOT_OFF, "Hotspot disabled", "When mobile hotspot is disabled", Icons.Rounded.PortableWifiOff, Tiles.pink, "hotspot_off", PINK, "Hotspot", "Off", AlertKind.HOTSPOT, off = true),
        )),
        ItemGroup("VPN", listOf(
            ev(Prefs.EV_VPN_ON, "VPN enabled", "When VPN is enabled", Icons.Rounded.VpnKey, Tiles.pink, "vpn", PINK, "VPN", "Connected", AlertKind.VPN),
            ev(Prefs.EV_VPN_OFF, "VPN disabled", "When VPN is disabled", Icons.Rounded.VpnLock, Tiles.pink, "vpn_lock", PINK, "VPN", "Disconnected", AlertKind.VPN, off = true),
        )),
        ItemGroup("Headphones", listOf(
            ev(Prefs.EV_PHONES_ON, "Headphones connected", "When you connect them, wired or Bluetooth", Icons.Rounded.Headphones, Tiles.cyan, "headphones", WHITE, "Headphones", "Connected", AlertKind.HEADSET),
            ev(Prefs.EV_PHONES_OFF, "Headphones disconnected", "When you disconnect them", Icons.Rounded.HeadsetOff, Tiles.cyan, "headset_off", WHITE, "Headphones", "Disconnected", AlertKind.HEADSET, off = true),
        )),
        ItemGroup("Bluetooth", listOf(
            ev(Prefs.EV_BT_ON, "Bluetooth enabled", "When Bluetooth is enabled", Icons.Rounded.Bluetooth, Tiles.cyan, "bluetooth", SKY, "Bluetooth", "On", AlertKind.BLUETOOTH),
            ev(Prefs.EV_BT_OFF, "Bluetooth disabled", "When Bluetooth is disabled", Icons.Rounded.BluetoothDisabled, Tiles.cyan, "bluetooth_off", SKY, "Bluetooth", "Off", AlertKind.BLUETOOTH, off = true),
            ev(Prefs.BT_ALERT, "Other Bluetooth devices", "When a car, watch or speaker connects", Icons.Rounded.BluetoothConnected, Tiles.cyan, "bluetooth_on", 0xFF0A84FF.toInt(), "Car audio", "Connected", AlertKind.BLUETOOTH),
        )),
        ItemGroup("Airplane mode", listOf(
            ev(Prefs.EV_AIR_ON, "Airplane mode turned on", "Shown when Airplane mode is turned on", Icons.Rounded.AirplanemodeActive, Tiles.sky, "plane", SKY, "Airplane mode", "On", AlertKind.AIRPLANE),
            ev(Prefs.EV_AIR_OFF, "Airplane mode turned off", "Shown when Airplane mode is turned off", Icons.Rounded.AirplanemodeInactive, Tiles.sky, "plane_off", SKY, "Airplane mode", "Off", AlertKind.AIRPLANE, off = true),
        )),
        ItemGroup("Location", listOf(
            ev(Prefs.EV_LOC_ON, "Location enabled", "When device location is enabled", Icons.Rounded.LocationOn, Tiles.mint, "location", TEAL, "Location", "On", AlertKind.LOCATION),
            ev(Prefs.EV_LOC_OFF, "Location disabled", "When device location is disabled", Icons.Rounded.LocationOff, Tiles.mint, "location_off", TEAL, "Location", "Off", AlertKind.LOCATION, off = true),
        )),
        ItemGroup("Sound", listOf(
            ev(Prefs.RINGER_ALERT, "Sound mode", "When you switch between ring, vibrate and silent", Icons.Rounded.Vibration, Tiles.orange, "vibrate", 0xFFFF9F0A.toInt(), "Silent", "On", AlertKind.RINGER),
            ev(Prefs.EV_DND_ON, "Do Not Disturb enabled", "When Do Not Disturb mode is enabled", Icons.Rounded.DoNotDisturbOn, Tiles.orange, "dnd", 0xFF7D7AFF.toInt(), "Do Not Disturb", "On", AlertKind.DND),
            ev(Prefs.EV_DND_OFF, "Do Not Disturb disabled", "When Do Not Disturb mode is disabled", Icons.Rounded.DoNotDisturbOff, Tiles.orange, "dnd_off", 0xFF7D7AFF.toInt(), "Do Not Disturb", "Off", AlertKind.DND, off = true),
        )),
        ItemGroup("Display", listOf(
            ev(Prefs.EV_BRIGHTNESS, "Adaptive brightness", "When you turn adaptive brightness on or off", Icons.Rounded.BrightnessAuto, Tiles.orange, "brightness", AMBER, "Adaptive brightness", "On", AlertKind.BRIGHTNESS),
            ev(Prefs.EV_THEME, "Dark theme", "When you switch between light and dark theme", Icons.Rounded.DarkMode, Tiles.orange, "theme", VIOLET, "Dark theme", "On", AlertKind.THEME),
        )),
        ItemGroup("Display rotation", listOf(
            ev(Prefs.EV_ROTATE_ON, "Auto-rotate enabled", "When auto-rotate turns on", Icons.Rounded.ScreenRotation, Tiles.grey, "rotate", 0xFFE0E0E6.toInt(), "Auto-rotate", "On", AlertKind.ROTATE),
            ev(Prefs.EV_ROTATE_OFF, "Auto-rotate disabled", "When auto-rotate turns off", Icons.Rounded.ScreenLockRotation, Tiles.grey, "rotate_lock", 0xFFE0E0E6.toInt(), "Auto-rotate", "Off", AlertKind.ROTATE, off = true),
        )),
        ItemGroup("USB device", listOf(
            ev(Prefs.EV_USB_ON, "USB device mounted", "When you connect a USB device", Icons.Rounded.Usb, Tiles.grey, "usb", TEAL, "USB device", "Connected", AlertKind.USB),
            ev(Prefs.EV_USB_OFF, "USB device unmounted", "When you disconnect a USB device", Icons.Rounded.Eject, Tiles.grey, "eject", TEAL, "USB device", "Removed", AlertKind.USB, off = true),
        )),
        ItemGroup("More", listOf(
            ev(Prefs.NET_ALERT, "Internet connection", "When you go offline and come back", Icons.Rounded.SignalCellularAlt, Tiles.lilac, "signal", GREEN, "Wi-Fi", "Online", AlertKind.NETWORK),
            ev(Prefs.TORCH_ALERT, "Flashlight switched", "Only when the Flashlight live pill is off", Icons.Rounded.FlashOn, Tiles.yellow, "torch", 0xFFFFD60A.toInt(), "Flashlight", "On", AlertKind.TORCH),
            ev(Prefs.RAIN_ALERT, "Rain soon", "When rain is due within 45 minutes (needs Weather)", Icons.Rounded.Cloud, Tiles.sky, "umbrella", 0xFF0A84FF.toInt(), "Rain soon", "in 20 min", AlertKind.RAIN),
        )),
    )

    val live: List<ItemGroup> = listOf(
        ItemGroup("Activities", listOf(
            pill(Prefs.MEDIA, "Media player", "When media is playing and the player is collapsed", Icons.Rounded.PlayCircleFilled, Tiles.pink, "music", 0xFFFF8A65.toInt(), "Midnight Drive", "2:14"),
            pill(Prefs.LIVE_TORCH, "Flashlight", "When the flashlight is on. Tap the pill to turn it off", Icons.Rounded.FlashOn, Tiles.grey, "torch", 0xFFFFD60A.toInt(), "Flashlight", "0:42"),
            pill(Prefs.LIVE_VOLUME, "Volume", "When you change the volume while media is playing", Icons.AutoMirrored.Rounded.VolumeUp, Tiles.lilac, "speaker", 0xFFB99CFF.toInt(), "Volume", "60%"),
            pill(Prefs.LIVE_PROGRESS, "Live updates & progress", "When apps like Play Store or Telegram show progress", Icons.Rounded.FileDownload, Tiles.orange, "download", 0xFF0A84FF.toInt(), "Download", "45%"),
            pill(Prefs.LIVE_NAV, "Maps directions", "Next turn and distance while Google Maps navigates", Icons.Rounded.Navigation, Tiles.sky, "navigation", 0xFF0A84FF.toInt(), "400 ft", "Oak St"),
            pill(Prefs.LIVE_TIMERS, "Timer & stopwatch", "When a Clock timer or stopwatch is running", Icons.Rounded.Timer, Tiles.cyan, "timer", 0xFFFF9F0A.toInt(), "Timer", "4:59"),
            pill(Prefs.LIVE_CALLS, "Call", "During a phone or messenger call, with answer and hang up", Icons.Rounded.Call, Tiles.green, "phone", GREEN, "Call", "1:23"),
            pill(Prefs.LIVE_RECORD, "Screen recording", "A red dot and timer; tap to stop", Icons.Rounded.FiberManualRecord, Tiles.rose, "rec", 0xFFFF453A.toInt(), "Recording", "0:15"),
            pill(Prefs.LIVE_SPEED, "Network speed", "When data moves faster than the speed you set", Icons.Rounded.Speed, Tiles.mint, "speed", 0xFF5EEAD4.toInt(), "Speed", "2.4 MB/s"),
            pill(Prefs.LIVE_VOICE, "Capsule voice note", "While a voice note is being recorded", Icons.Rounded.Mic, Tiles.coral, "mic", 0xFFFF453A.toInt(), "Voice note", "0:07"),
            pill(Prefs.COUNTDOWN_ON, "Custom countdown", "Counts down to a time you pick (set it up below)", Icons.Rounded.Event, Tiles.yellow, "event", 0xFFFF9F0A.toInt(), "Countdown", "2d 4h"),
            pill(Prefs.CHARGE_PILL, "Charging", "Keep the charge level on the island while charging", Icons.Rounded.BatteryChargingFull, Tiles.green, "bolt", GREEN, "Charging", "82%"),
        )),
    )

    val all: List<IslandItem> by lazy { (events + live).flatMap { it.items } }

    fun byKey(key: String): IslandItem? = all.firstOrNull { it.key == key }
}
