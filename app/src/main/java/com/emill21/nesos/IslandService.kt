package com.emill21.nesos

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.app.NotificationManager
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.inputmethod.InputMethodManager
import androidx.core.content.ContextCompat

/**
 * Accessibility overlays are the only kind of window an app can place over the
 * status bar, so the island lives inside this service.
 */
class IslandService : AccessibilityService(), SharedPreferences.OnSharedPreferenceChangeListener {

    companion object {
        var instance: IslandService? = null
            private set
        private const val SYSTEM_UI = "com.android.systemui"
    }

    private val main = Handler(Looper.getMainLooper())
    private var wm: WindowManager? = null
    private var view: IslandView? = null
    private var media: MediaWatcher? = null
    private var scanner: StatusBarScanner? = null
    private val lp = WindowManager.LayoutParams()
    private var receiverRegistered = false
    private var screenW = 0
    private var screenH = 0
    private var locked = false

    private var lastLevel = -1
    private var plugged = false
    private var fullShown = false

    private var torchId: String? = null
    private var torchOn = false
    private var torchRegisteredAt = 0L
    private var netRegisteredAt = 0L
    private var wasOffline = false
    private var imePackages: Set<String> = emptySet()

    private val host = object : IslandView.Host {
        override fun setWindow(width: Int, height: Int, centerX: Int, touchable: Boolean) {
            val v = view ?: return
            lp.width = width
            lp.height = height
            lp.x = centerX - width / 2
            lp.y = 0
            lp.flags = if (touchable) lp.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
            else lp.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            try {
                wm?.updateViewLayout(v, lp)
            } catch (_: Exception) {
            }
        }

        override fun openSettings() {
            startActivity(Intent(this@IslandService, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }

        override fun media(): MediaWatcher? = media

        override fun batteryDetails(): BatteryDetails = BatteryReader.read(this@IslandService)

        override fun toggleTorch() {
            val id = torchId ?: return
            try {
                getSystemService(CameraManager::class.java)?.setTorchMode(id, !torchOn)
            } catch (_: Exception) {
            }
        }
    }

    private fun alert(kind: AlertKind, label: String, value: String, color: Int) {
        view?.showAlert(AlertInfo(kind, label, value, color))
    }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val ctx = this@IslandService
            when (intent.action) {
                Intent.ACTION_BATTERY_CHANGED -> {
                    val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                    val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
                    val pct = if (level >= 0) level * 100 / scale else -1
                    plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
                    val prev = lastLevel
                    lastLevel = pct
                    view?.setBattery(plugged, pct)
                    if (isInitialStickyBroadcast) return
                    if (!plugged && prev > 0 && pct >= 0 && Prefs.bool(ctx, Prefs.LOW_BATTERY)) {
                        val threshold = Prefs.float(ctx, Prefs.LOW_LEVEL).toInt()
                        val crossed = listOf(threshold, 10, 5).firstOrNull { it in 1 until prev && pct <= it }
                        if (crossed != null) alert(AlertKind.LOW_BATTERY, "Low battery", "$pct%", IslandView.RED)
                    }
                    if (plugged && pct >= 100 && !fullShown && Prefs.bool(ctx, Prefs.FULL_ALERT)) {
                        fullShown = true
                        alert(AlertKind.FULL, "Fully charged", "100%", IslandView.GREEN)
                    }
                    if (!plugged) fullShown = false
                }
                Intent.ACTION_POWER_CONNECTED -> if (Prefs.bool(ctx, Prefs.CHARGE_ALERT)) {
                    val level = currentLevel()
                    alert(AlertKind.CHARGING, "Charging", if (level >= 0) "$level%" else "", IslandView.GREEN)
                }
                Intent.ACTION_POWER_DISCONNECTED -> if (Prefs.bool(ctx, Prefs.UNPLUG_ALERT)) {
                    val level = currentLevel()
                    alert(AlertKind.UNPLUGGED, "Unplugged", if (level >= 0) "$level%" else "", 0xFFB0B0B8.toInt())
                }
                AudioManager.RINGER_MODE_CHANGED_ACTION -> {
                    if (isInitialStickyBroadcast || !Prefs.bool(ctx, Prefs.RINGER_ALERT)) return
                    when (intent.getIntExtra(AudioManager.EXTRA_RINGER_MODE, -1)) {
                        AudioManager.RINGER_MODE_SILENT -> alert(AlertKind.RINGER, "Silent", "On", IslandView.ORANGE)
                        AudioManager.RINGER_MODE_VIBRATE -> alert(AlertKind.RINGER, "Vibrate", "On", 0xFFBF5AF2.toInt())
                        AudioManager.RINGER_MODE_NORMAL -> alert(AlertKind.RINGER, "Ring", "On", Color.WHITE)
                    }
                }
                NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED -> if (Prefs.bool(ctx, Prefs.DND_ALERT)) {
                    val nm = getSystemService(NotificationManager::class.java)
                    val on = (nm?.currentInterruptionFilter ?: NotificationManager.INTERRUPTION_FILTER_ALL) >
                        NotificationManager.INTERRUPTION_FILTER_ALL
                    alert(AlertKind.DND, "Do Not Disturb", if (on) "On" else "Off", if (on) 0xFF7D7AFF.toInt() else 0xFFB0B0B8.toInt())
                }
                Intent.ACTION_HEADSET_PLUG -> {
                    if (isInitialStickyBroadcast || !Prefs.bool(ctx, Prefs.HEADSET_ALERT)) return
                    val on = intent.getIntExtra("state", 0) == 1
                    alert(AlertKind.HEADSET, "Headphones", if (on) "Connected" else "Removed", if (on) Color.WHITE else 0xFFB0B0B8.toInt())
                }
                BluetoothDevice.ACTION_ACL_CONNECTED, BluetoothDevice.ACTION_ACL_DISCONNECTED -> {
                    if (!Prefs.bool(ctx, Prefs.BT_ALERT)) return
                    val on = intent.action == BluetoothDevice.ACTION_ACL_CONNECTED
                    alert(AlertKind.BLUETOOTH, bluetoothName(intent), if (on) "Connected" else "Disconnected",
                        if (on) IslandView.BLUE else 0xFFB0B0B8.toInt())
                }
                Intent.ACTION_SCREEN_OFF, Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT -> updateLock()
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun bluetoothName(intent: Intent): String {
        if (Build.VERSION.SDK_INT >= 31 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
        ) return "Bluetooth"
        return try {
            val dev: BluetoothDevice? = if (Build.VERSION.SDK_INT >= 33)
                intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
            else intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
            dev?.name ?: "Bluetooth"
        } catch (_: SecurityException) {
            "Bluetooth"
        }
    }

    private val torchCallback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            if (cameraId != torchId) return
            val changed = enabled != torchOn
            torchOn = enabled
            if (!changed || SystemClock.uptimeMillis() - torchRegisteredAt < 1500) return
            if (Prefs.bool(this@IslandService, Prefs.TORCH_ALERT)) {
                alert(AlertKind.TORCH, "Flashlight", if (enabled) "On" else "Off", if (enabled) 0xFFFFD60A.toInt() else 0xFFB0B0B8.toInt())
            }
        }
    }

    private val netCallback = object : ConnectivityManager.NetworkCallback() {
        private val offlineCheck = Runnable {
            val cm = getSystemService(ConnectivityManager::class.java)
            if (cm?.activeNetwork == null) {
                wasOffline = true
                if (Prefs.bool(this@IslandService, Prefs.NET_ALERT)) alert(AlertKind.NETWORK, "No connection", "Offline", IslandView.RED)
            }
        }

        override fun onAvailable(network: Network) {
            main.removeCallbacks(offlineCheck)
            if (SystemClock.uptimeMillis() - netRegisteredAt < 1500) return
            if (wasOffline) {
                wasOffline = false
                main.post {
                    if (!Prefs.bool(this@IslandService, Prefs.NET_ALERT)) return@post
                    val cm = getSystemService(ConnectivityManager::class.java)
                    val caps = cm?.getNetworkCapabilities(network)
                    val label = when {
                        caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true -> "Wi-Fi"
                        caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true -> "Mobile data"
                        else -> "Connected"
                    }
                    alert(AlertKind.NETWORK, label, "Online", IslandView.GREEN)
                }
            }
        }

        override fun onLost(network: Network) {
            main.removeCallbacks(offlineCheck)
            main.postDelayed(offlineCheck, 1800L)
        }
    }

    // ---------- status bar scanning ----------

    private var lastScan = 0L
    private val scanRunnable = Runnable { scanNow() }
    private val periodicScan = object : Runnable {
        override fun run() {
            scanNow()
            main.postDelayed(this, 4000L)
        }
    }

    private fun requestScan() {
        val since = SystemClock.uptimeMillis() - lastScan
        main.removeCallbacks(scanRunnable)
        main.postDelayed(scanRunnable, if (since > 350) 60L else 350L - since)
    }

    private fun scanNow() {
        lastScan = SystemClock.uptimeMillis()
        val v = view ?: return
        val s = scanner ?: return
        val result = try {
            s.scan(v.cameraCenterX(), screenW, screenH, locked)
        } catch (_: Exception) {
            null
        } ?: return
        v.setStatusBar(result.left, result.right, result.statusBarVisible, result.shadeOpen)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val e = event ?: return
        val pkg = e.packageName?.toString() ?: return
        if (pkg == SYSTEM_UI) {
            requestScan()
            return
        }
        if (e.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            if (pkg == packageName || pkg == "android" || pkg in imePackages) return
            view?.setForegroundHidden(pkg in Prefs.set(this, Prefs.HIDDEN_IN_APPS))
            requestScan()
        } else if (e.eventType == AccessibilityEvent.TYPE_WINDOWS_CHANGED) {
            requestScan()
        }
    }

    // ---------- lifecycle ----------

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        val windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        wm = windowManager

        lp.type = WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
        lp.format = PixelFormat.TRANSLUCENT
        lp.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
        lp.gravity = Gravity.TOP or Gravity.START
        lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        lp.fitInsetsTypes = 0
        lp.width = 1
        lp.height = 1
        lp.title = "Nesos island"

        val v = IslandView(this, host)
        try {
            windowManager.addView(v, lp)
        } catch (_: Exception) {
            return
        }
        view = v
        scanner = StatusBarScanner(this)
        imePackages = try {
            getSystemService(InputMethodManager::class.java)?.inputMethodList?.map { it.packageName }?.toSet() ?: emptySet()
        } catch (_: Exception) {
            emptySet()
        }

        media = MediaWatcher(this) { info -> view?.setMedia(info) }.also { it.start() }
        IslandBus.onNotification = { n -> view?.showNotification(n) }
        IslandBus.onListenerConnected = { media?.start() }
        IslandBus.onLive = { a -> view?.putLive(a) }
        IslandBus.onLiveRemoved = { k -> view?.removeLive(k) }

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(AudioManager.RINGER_MODE_CHANGED_ACTION)
            addAction(NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED)
            addAction(Intent.ACTION_HEADSET_PLUG)
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        ContextCompat.registerReceiver(this, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        receiverRegistered = true

        try {
            val cam = getSystemService(CameraManager::class.java)
            torchId = cam?.cameraIdList?.firstOrNull { id ->
                cam.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
            torchRegisteredAt = SystemClock.uptimeMillis()
            cam?.registerTorchCallback(torchCallback, main)
        } catch (_: Exception) {
        }
        try {
            netRegisteredAt = SystemClock.uptimeMillis()
            getSystemService(ConnectivityManager::class.java)?.registerDefaultNetworkCallback(netCallback, main)
        } catch (_: Exception) {
        }

        Prefs.sp(this).registerOnSharedPreferenceChangeListener(this)
        updateGeometry()
        updateLock()
        main.postDelayed(periodicScan, 500L)
    }

    private fun currentLevel(): Int {
        val bm = getSystemService(BatteryManager::class.java)
        return bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
    }

    private fun updateLock() {
        val km = getSystemService(KeyguardManager::class.java)
        locked = km?.isKeyguardLocked == true
        view?.setLocked(locked)
        requestScan()
    }

    private fun updateGeometry() {
        val windowManager = wm ?: return
        val metrics = windowManager.currentWindowMetrics
        val bounds = metrics.bounds
        screenW = bounds.width()
        screenH = bounds.height()
        val cutout = metrics.windowInsets.displayCutout?.boundingRectTop
        view?.configure(bounds.width(), cutout, bounds.width() > bounds.height())
        requestScan()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        updateGeometry()
    }

    override fun onSharedPreferenceChanged(sp: SharedPreferences?, key: String?) {
        view?.prefsChanged()
        requestScan()
    }

    // ---------- "Try it" buttons ----------

    fun demoNotification() {
        val icon = try {
            packageManager.getApplicationIcon(packageName).toSquareBitmap((resources.displayMetrics.density * 48).toInt())
        } catch (_: Exception) {
            null
        }
        view?.showNotification(
            NotifInfo(
                key = "demo", pkg = packageName, appName = "Nesos",
                title = "Your island is ready",
                text = "Notifications drop down from the camera like this.",
                icon = icon, appIcon = icon, iconIsAvatar = false, intent = null,
            )
        )
    }

    fun demoCharging() {
        val level = currentLevel().takeIf { it >= 0 } ?: 80
        view?.showAlert(AlertInfo(AlertKind.CHARGING, "Charging", "$level%", IslandView.GREEN))
    }

    fun demoSilent() {
        view?.showAlert(AlertInfo(AlertKind.RINGER, "Silent", "On", IslandView.ORANGE))
    }

    fun demoTimer() {
        view?.putLive(
            LiveActivity(
                key = "demo-timer", pkg = packageName, appName = "Nesos", title = "Timer", icon = null,
                base = System.currentTimeMillis() + 5 * 60_000L, countDown = true, isTimer = true, isCall = false,
                progress = 0, progressMax = 0, indeterminate = false, intent = null,
            )
        )
        main.postDelayed({ view?.removeLive("demo-timer") }, 8000L)
    }

    override fun onInterrupt() {}

    override fun onUnbind(intent: Intent?): Boolean {
        cleanup()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        cleanup()
        super.onDestroy()
    }

    private fun cleanup() {
        if (instance === this) instance = null
        main.removeCallbacksAndMessages(null)
        Prefs.sp(this).unregisterOnSharedPreferenceChangeListener(this)
        if (receiverRegistered) {
            runCatching { unregisterReceiver(receiver) }
            receiverRegistered = false
        }
        runCatching { getSystemService(CameraManager::class.java)?.unregisterTorchCallback(torchCallback) }
        runCatching { getSystemService(ConnectivityManager::class.java)?.unregisterNetworkCallback(netCallback) }
        IslandBus.onNotification = null
        IslandBus.onListenerConnected = null
        IslandBus.onLive = null
        IslandBus.onLiveRemoved = null
        media?.stop()
        media = null
        view?.let { v -> runCatching { wm?.removeView(v) } }
        view = null
    }
}
