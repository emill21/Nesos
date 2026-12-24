package com.emill21.nesos

import android.bluetooth.BluetoothAdapter
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.database.ContentObserver
import android.hardware.usb.UsbManager
import android.location.LocationManager
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Handler
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import androidx.core.content.ContextCompat

/**
 * Watches for the phone's own events (Wi-Fi, hotspot, VPN, airplane mode, theme…) and turns
 * each one into a short alert on the island, if its switch is on.
 */
class EventWatcher(
    private val ctx: Context,
    private val main: Handler,
    private val alert: (AlertInfo) -> Unit,
) {
    companion object {
        private const val ACTION_AP = "android.net.wifi.WIFI_AP_STATE_CHANGED"
        private const val AP_ENABLED = 13
        private const val AP_DISABLED = 11

        val PINK = 0xFFFF7EB6.toInt()
        val TEAL = 0xFF5EEAD4.toInt()
        val AMBER = 0xFFFFC145.toInt()
        val LIME = 0xFF9BE15D.toInt()
        val GREY = 0xFFB0B0B8.toInt()
        val SKY = 0xFF64B5FF.toInt()
        val VIOLET = 0xFFB99CFF.toInt()
    }

    private val startedAt = SystemClock.uptimeMillis()

    /** Registering a watcher reports the current state at once; that's not news. */
    private fun settled() = SystemClock.uptimeMillis() - startedAt > 2500

    private fun on(key: String) = Prefs.bool(ctx, key)

    /** The last on/off state we announced for each kind, so repeats of the same state stay quiet. */
    private val lastState = HashMap<AlertKind, Boolean>()

    private fun say(key: String, kind: AlertKind, label: String, turnedOn: Boolean, color: Int, value: String? = null) {
        // Switches (Battery Saver, airplane mode, location…) only speak when they really flip.
        // Connections like Wi-Fi or headphones can change device without turning off, so they always speak.
        if (kind != AlertKind.WIFI && kind != AlertKind.USB && kind.name !in setOf("HEADSET", "BLUETOOTH")) {
            if (lastState[kind] == turnedOn) return
            lastState[kind] = turnedOn
        }
        // The state is remembered even when this alert is switched off, so the next real change
        // (say, Battery Saver turning off) isn't mistaken for a repeat.
        if (!on(key)) return
        alert(AlertInfo(kind, label, value ?: if (turnedOn) "On" else "Off", if (turnedOn) color else GREY, off = !turnedOn, item = key))
    }

    // ---------------------------------------------------------------- broadcasts

    private var lastLocation: Boolean? = null
    private var lastUsbAt = 0L
    private var lastUsbState: Boolean? = null

    private fun usb(attached: Boolean) {
        val now = SystemClock.uptimeMillis()
        // A drive sends both "attached" and "mounted"; show it once.
        if (lastUsbState == attached && now - lastUsbAt < 4000) return
        lastUsbState = attached
        lastUsbAt = now
        val key = if (attached) Prefs.EV_USB_ON else Prefs.EV_USB_OFF
        if (on(key)) {
            say(key, AlertKind.USB, "USB device", attached, TEAL, if (attached) "Connected" else "Removed")
        }
    }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            if (isInitialStickyBroadcast) return
            when (i.action) {
                PowerManager.ACTION_POWER_SAVE_MODE_CHANGED -> {
                    val now = ctx.getSystemService(PowerManager::class.java)?.isPowerSaveMode == true
                    val key = if (now) Prefs.EV_SAVER_ON else Prefs.EV_SAVER_OFF
                    say(key, AlertKind.SAVER, "Battery Saver", now, AMBER)
                }
                ACTION_AP -> when (i.getIntExtra("wifi_state", -1)) {
                    AP_ENABLED -> say(Prefs.EV_HOTSPOT_ON, AlertKind.HOTSPOT, "Hotspot", true, PINK)
                    AP_DISABLED -> say(Prefs.EV_HOTSPOT_OFF, AlertKind.HOTSPOT, "Hotspot", false, PINK)
                }
                BluetoothAdapter.ACTION_STATE_CHANGED -> when (i.getIntExtra(BluetoothAdapter.EXTRA_STATE, -1)) {
                    BluetoothAdapter.STATE_ON -> say(Prefs.EV_BT_ON, AlertKind.BLUETOOTH, "Bluetooth", true, SKY)
                    BluetoothAdapter.STATE_OFF -> say(Prefs.EV_BT_OFF, AlertKind.BLUETOOTH, "Bluetooth", false, SKY)
                }
                Intent.ACTION_AIRPLANE_MODE_CHANGED -> {
                    val now = i.getBooleanExtra("state", false)
                    val key = if (now) Prefs.EV_AIR_ON else Prefs.EV_AIR_OFF
                    say(key, AlertKind.AIRPLANE, "Airplane mode", now, SKY)
                }
                LocationManager.MODE_CHANGED_ACTION -> {
                    val now = ctx.getSystemService(LocationManager::class.java)?.isLocationEnabled == true
                    if (now == lastLocation) return
                    lastLocation = now
                    val key = if (now) Prefs.EV_LOC_ON else Prefs.EV_LOC_OFF
                    say(key, AlertKind.LOCATION, "Location", now, TEAL)
                }
                UsbManager.ACTION_USB_DEVICE_ATTACHED, Intent.ACTION_MEDIA_MOUNTED -> usb(true)
                UsbManager.ACTION_USB_DEVICE_DETACHED, Intent.ACTION_MEDIA_UNMOUNTED, Intent.ACTION_MEDIA_EJECT -> usb(false)
            }
        }
    }

    // ---------------------------------------------------------------- Wi-Fi and VPN

    /** Tracks networks of one kind and reports when the first appears or the last goes. */
    private inner class Tracker(
        private val onKey: String,
        private val offKey: String,
        private val report: (Boolean) -> Unit,
    ) : ConnectivityManager.NetworkCallback() {
        private val nets = HashSet<Network>()
        private val lostCheck = Runnable {
            if (nets.isEmpty() && settled()) report(false)
        }

        override fun onAvailable(network: Network) {
            main.post {
                val first = nets.isEmpty()
                nets.add(network)
                main.removeCallbacks(lostCheck)
                if (first && settled()) report(true)
            }
        }

        override fun onLost(network: Network) {
            main.post {
                nets.remove(network)
                if (nets.isEmpty()) {
                    // Wait a moment: switching between two Wi-Fi networks isn't a disconnect.
                    main.removeCallbacks(lostCheck)
                    main.postDelayed(lostCheck, 1800L)
                }
            }
        }
    }

    private val wifi = Tracker(Prefs.EV_WIFI_ON, Prefs.EV_WIFI_OFF) { now ->
        say(if (now) Prefs.EV_WIFI_ON else Prefs.EV_WIFI_OFF, AlertKind.WIFI, "Wi-Fi", now, PINK, if (now) "Connected" else "Disconnected")
    }
    private val vpn = Tracker(Prefs.EV_VPN_ON, Prefs.EV_VPN_OFF) { now ->
        say(if (now) Prefs.EV_VPN_ON else Prefs.EV_VPN_OFF, AlertKind.VPN, "VPN", now, PINK, if (now) "Connected" else "Disconnected")
    }

    // ---------------------------------------------------------------- headphones

    @Volatile
    private var lastHeadphonesAt = 0L

    private var lastHeadphones: Pair<String, Boolean>? = null

    /** True right after a headphones alert, so the Bluetooth device alert doesn't repeat it. */
    fun headphonesJustShown() = SystemClock.uptimeMillis() - lastHeadphonesAt < 4000

    private val headphoneTypes = setOf(
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET,
        AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_HEARING_AID, 26 /* BLE headset */,
    )

    private fun headphones(devices: Array<out AudioDeviceInfo>?, added: Boolean) {
        val d = devices?.firstOrNull { it.isSink && it.type in headphoneTypes } ?: return
        if (!settled() || !on(if (added) Prefs.EV_PHONES_ON else Prefs.EV_PHONES_OFF)) return
        val name = d.productName?.toString()?.trim()?.takeIf { it.isNotEmpty() && it != android.os.Build.MODEL } ?: "Headphones"
        // One pair can show up as two devices (calls and music): that's still one connection.
        val same = lastHeadphones == name to added && headphonesJustShown()
        lastHeadphones = name to added
        lastHeadphonesAt = SystemClock.uptimeMillis()
        if (same) return
        say(if (added) Prefs.EV_PHONES_ON else Prefs.EV_PHONES_OFF, AlertKind.HEADSET, name, added, 0xFFFFFFFF.toInt(), if (added) "Connected" else "Disconnected")
    }

    private val audioCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) = headphones(addedDevices, true)
        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) = headphones(removedDevices, false)
    }

    // ---------------------------------------------------------------- settings switches

    private fun system(name: String): Int = try {
        Settings.System.getInt(ctx.contentResolver, name)
    } catch (_: Exception) {
        -1
    }

    private var brightnessMode = system(Settings.System.SCREEN_BRIGHTNESS_MODE)
    private var rotation = system(Settings.System.ACCELEROMETER_ROTATION)

    private val settingsObserver = object : ContentObserver(main) {
        override fun onChange(selfChange: Boolean) {
            val b = system(Settings.System.SCREEN_BRIGHTNESS_MODE)
            if (b != brightnessMode && b >= 0) {
                brightnessMode = b
                say(Prefs.EV_BRIGHTNESS, AlertKind.BRIGHTNESS, "Adaptive brightness", b == 1, AMBER)
            }
            val r = system(Settings.System.ACCELEROMETER_ROTATION)
            if (r != rotation && r >= 0) {
                rotation = r
                val key = if (r == 1) Prefs.EV_ROTATE_ON else Prefs.EV_ROTATE_OFF
                say(key, AlertKind.ROTATE, "Auto-rotate", r == 1, 0xFFE0E0E6.toInt())
            }
        }
    }

    private var night = ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK

    /** Called by the service when the configuration changes. */
    fun configChanged(c: Configuration) {
        val n = c.uiMode and Configuration.UI_MODE_NIGHT_MASK
        if (n == night) return
        night = n
        if (!on(Prefs.EV_THEME)) return
        val dark = n == Configuration.UI_MODE_NIGHT_YES
        alert(AlertInfo(AlertKind.THEME, if (dark) "Dark theme" else "Light theme", "On", if (dark) VIOLET else AMBER, item = Prefs.EV_THEME))
    }

    // ---------------------------------------------------------------- start / stop

    private var registered = false

    fun start() {
        if (registered) return
        registered = true
        lastLocation = try {
            ctx.getSystemService(LocationManager::class.java)?.isLocationEnabled
        } catch (_: Exception) {
            null
        }
        val f = IntentFilter().apply {
            addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
            // Start from Battery Saver's current state, so only a real switch shows a pill.
            lastState[AlertKind.SAVER] = ctx.getSystemService(PowerManager::class.java)?.isPowerSaveMode == true
            addAction(ACTION_AP)
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
            addAction(Intent.ACTION_AIRPLANE_MODE_CHANGED)
            addAction(LocationManager.MODE_CHANGED_ACTION)
            addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
            addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
        }
        runCatching { ContextCompat.registerReceiver(ctx, receiver, f, ContextCompat.RECEIVER_NOT_EXPORTED) }
        // Storage needs its own filter: those broadcasts carry a file:// address.
        val storage = IntentFilter().apply {
            addAction(Intent.ACTION_MEDIA_MOUNTED)
            addAction(Intent.ACTION_MEDIA_UNMOUNTED)
            addAction(Intent.ACTION_MEDIA_EJECT)
            addDataScheme("file")
        }
        runCatching { ContextCompat.registerReceiver(ctx, storageReceiver, storage, ContextCompat.RECEIVER_NOT_EXPORTED) }

        val cm = ctx.getSystemService(ConnectivityManager::class.java)
        runCatching {
            cm?.registerNetworkCallback(
                NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build(), wifi, main,
            )
        }
        runCatching {
            cm?.registerNetworkCallback(
                NetworkRequest.Builder()
                    .addTransportType(NetworkCapabilities.TRANSPORT_VPN)
                    .removeCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
                    .build(),
                vpn, main,
            )
        }
        runCatching { ctx.getSystemService(AudioManager::class.java)?.registerAudioDeviceCallback(audioCallback, main) }
        runCatching {
            ctx.contentResolver.registerContentObserver(Settings.System.getUriFor(Settings.System.SCREEN_BRIGHTNESS_MODE), false, settingsObserver)
            ctx.contentResolver.registerContentObserver(Settings.System.getUriFor(Settings.System.ACCELEROMETER_ROTATION), false, settingsObserver)
        }
    }

    /** Same receiver logic, registered separately because of the file:// filter. */
    private val storageReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            if (isInitialStickyBroadcast) return
            when (i.action) {
                Intent.ACTION_MEDIA_MOUNTED -> usb(true)
                Intent.ACTION_MEDIA_UNMOUNTED, Intent.ACTION_MEDIA_EJECT -> usb(false)
            }
        }
    }

    fun stop() {
        if (!registered) return
        registered = false
        runCatching { ctx.unregisterReceiver(receiver) }
        runCatching { ctx.unregisterReceiver(storageReceiver) }
        val cm = ctx.getSystemService(ConnectivityManager::class.java)
        runCatching { cm?.unregisterNetworkCallback(wifi) }
        runCatching { cm?.unregisterNetworkCallback(vpn) }
        runCatching { ctx.getSystemService(AudioManager::class.java)?.unregisterAudioDeviceCallback(audioCallback) }
        runCatching { ctx.contentResolver.unregisterContentObserver(settingsObserver) }
    }
}
