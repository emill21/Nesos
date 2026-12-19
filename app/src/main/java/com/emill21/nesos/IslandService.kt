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
import android.os.PowerManager
import android.provider.Settings
import android.os.SystemClock
import android.annotation.SuppressLint
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.inputmethod.InputMethodManager
import androidx.core.content.ContextCompat
import kotlin.math.max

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
    private val touchLp = WindowManager.LayoutParams()
    private var touchView: View? = null
    var scanInfo: String = "Waiting for the status bar…"
        private set
    private val reactor = AudioReactor()

    // ---- music sleep timer ----
    private var sleepAt = 0L
    private val sleepRunnable = Runnable {
        sleepAt = 0
        media?.let { m -> if (lastMedia?.playing == true) m.playPause() }
        view?.invalidate()
    }

    // ---- camera / mic in use ----
    private val camerasInUse = HashSet<String>()
    private var micOn = false
    private val cameraAvailability = object : CameraManager.AvailabilityCallback() {
        override fun onCameraAvailable(cameraId: String) {
            if (camerasInUse.remove(cameraId)) view?.privacyChanged()
        }

        override fun onCameraUnavailable(cameraId: String) {
            if (camerasInUse.add(cameraId)) view?.privacyChanged()
        }
    }
    private val recordingCallback = object : AudioManager.AudioRecordingCallback() {
        override fun onRecordingConfigChanged(configs: MutableList<android.media.AudioRecordingConfiguration>?) {
            val on = configs?.any { !it.isClientSilenced } == true
            if (on != micOn) {
                micOn = on
                view?.privacyChanged()
            }
        }
    }

    private fun currentOutputName(): String {
        val am = getSystemService(AudioManager::class.java) ?: return "This phone"
        val outs = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        val pick = outs.firstOrNull {
            it.type == android.media.AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || it.type == 26 /* BLE headset */
        } ?: outs.firstOrNull {
            it.type == android.media.AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                it.type == android.media.AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                it.type == android.media.AudioDeviceInfo.TYPE_USB_HEADSET
        }
        return pick?.productName?.toString()?.takeIf { it.isNotBlank() } ?: "This phone"
    }

    // ---- weather ----
    @Volatile
    private var weatherNow: WeatherNow? = null
    private var lastRainAlert = 0L
    private val weatherLoop = object : Runnable {
        override fun run() {
            refreshWeather()
            main.postDelayed(this, 20 * 60_000L)
        }
    }

    fun refreshWeather() {
        if (!Prefs.bool(this, Prefs.WEATHER_ON)) return
        Thread {
            val w = Weather.fetch(this) ?: return@Thread
            main.post {
                weatherNow = w
                view?.weatherChanged()
                val soon = w.rainInMin in 1..45
                if (soon && Prefs.bool(this, Prefs.RAIN_ALERT) &&
                    System.currentTimeMillis() - lastRainAlert > 2 * 3600_000L
                ) {
                    lastRainAlert = System.currentTimeMillis()
                    alert(AlertKind.RAIN, "Rain soon", "in ${w.rainInMin} min", IslandView.BLUE)
                }
            }
        }.start()
    }

    // ---- custom countdown ----
    private val countdownDone = Runnable {
        view?.removeLive("countdown")
        if (Prefs.bool(this, Prefs.COUNTDOWN_ON)) {
            alert(AlertKind.UNLOCK, Prefs.str(this, Prefs.COUNTDOWN_LABEL).ifBlank { "Countdown" }, "Now", IslandView.ORANGE)
            Prefs.setBool(this, Prefs.COUNTDOWN_ON, false)
        }
    }

    private fun updateCountdown() {
        main.removeCallbacks(countdownDone)
        val at = Prefs.str(this, Prefs.COUNTDOWN_AT).toLongOrNull() ?: 0L
        val now = System.currentTimeMillis()
        if (!Prefs.bool(this, Prefs.COUNTDOWN_ON) || at <= now) {
            view?.removeLive("countdown")
            return
        }
        view?.putLive(
            LiveActivity(
                key = "countdown", pkg = packageName, appName = "Nesos",
                title = Prefs.str(this, Prefs.COUNTDOWN_LABEL).ifBlank { "Countdown" }, icon = null,
                base = at, countDown = true, isTimer = true, isCall = false,
                progress = 0, progressMax = 0, indeterminate = false, intent = null, longCountdown = true,
            )
        )
        main.postDelayed(countdownDone, at - now)
    }

    // ---- volume slider beside the buttons ----
    private var volView: VolumeView? = null
    private val volLp = WindowManager.LayoutParams()
    private var repeatDir = 0
    private var repeatGap = 110L
    private val repeater = object : Runnable {
        override fun run() {
            if (repeatDir == 0) return
            stepVolume(repeatDir)
            repeatGap = max(28L, (repeatGap * 0.8f).toLong())
            main.postDelayed(this, repeatGap)
        }
    }

    private fun addVolumeWindow() {
        val windowManager = wm ?: return
        val vv = VolumeView(this) { touchable ->
            volLp.flags = if (touchable) volLp.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
            else volLp.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            volView?.let { runCatching { wm?.updateViewLayout(it, volLp) } }
        }
        volLp.type = WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
        volLp.format = PixelFormat.TRANSLUCENT
        volLp.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
        volLp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        volLp.fitInsetsTypes = 0
        volLp.title = "Nesos volume"
        try {
            windowManager.addView(vv, volLp)
            volView = vv
        } catch (_: Exception) {
        }
        placeVolumeWindow()
    }

    private fun placeVolumeWindow() {
        val vv = volView ?: return
        val dens = resources.displayMetrics.density
        val right = Prefs.str(this, Prefs.VOL_SIDE) != "left"
        vv.side = if (right) 1 else -1
        volLp.gravity = Gravity.TOP or (if (right) Gravity.END else Gravity.START)
        volLp.width = (270 * dens).toInt()
        volLp.height = (400 * dens).toInt()
        volLp.x = 0
        val centerY = (screenH * Prefs.float(this, Prefs.VOL_POS)).toInt()
        volLp.y = max(0, centerY - volLp.height / 2 + (24 * dens).toInt())
        runCatching { wm?.updateViewLayout(vv, volLp) }
    }

    private fun stepVolume(dir: Int) {
        val am = getSystemService(AudioManager::class.java) ?: return
        val stream = when {
            am.mode == AudioManager.MODE_IN_CALL || am.mode == AudioManager.MODE_IN_COMMUNICATION -> AudioManager.STREAM_VOICE_CALL
            am.isMusicActive -> AudioManager.STREAM_MUSIC
            else -> AudioManager.STREAM_RING
        }
        val before = am.getStreamVolume(stream)
        try {
            am.adjustStreamVolume(stream, if (dir > 0) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER, 0)
        } catch (_: SecurityException) {
            // Turning the ringer all the way down needs Do Not Disturb access; stay at the lowest step.
        }
        val after = am.getStreamVolume(stream)
        if (after != before && Prefs.bool(this, Prefs.HAPTICS)) {
            try {
                getSystemService(android.os.Vibrator::class.java)?.vibrate(
                    android.os.VibrationEffect.createPredefined(android.os.VibrationEffect.EFFECT_TICK)
                )
            } catch (_: Exception) {
            }
        }
        val label = when (stream) {
            AudioManager.STREAM_MUSIC -> "Media"
            AudioManager.STREAM_VOICE_CALL -> "Call"
            else -> "Ring"
        }
        volView?.show(stream, after, am.getStreamMaxVolume(stream), label, dir, after != before)
    }

    // ---- volume buttons ----
    override fun onKeyEvent(event: KeyEvent): Boolean {
        val code = event.keyCode
        if (code != KeyEvent.KEYCODE_VOLUME_UP && code != KeyEvent.KEYCODE_VOLUME_DOWN) return false
        if (!Prefs.bool(this, Prefs.VOLUME_PANEL) || !Prefs.bool(this, Prefs.ENABLED)) return false
        val pm = getSystemService(PowerManager::class.java)
        if (pm?.isInteractive != true) return false
        val dir = if (code == KeyEvent.KEYCODE_VOLUME_UP) 1 else -1
        when (event.action) {
            KeyEvent.ACTION_DOWN -> {
                if (event.repeatCount > 0) return true // we run our own, faster repeat
                stepVolume(dir)
                repeatDir = dir
                repeatGap = 110L
                main.removeCallbacks(repeater)
                main.postDelayed(repeater, 380L) // hold to keep going, speeding up
            }
            KeyEvent.ACTION_UP -> {
                repeatDir = 0
                main.removeCallbacks(repeater)
            }
        }
        return true
    }


    private var lastMedia: MediaInfo? = null
    private var audioFailed = false

    /** What the settings screen shows about the music-reactive waveform. */
    fun audioStatus(): String = when {
        !Prefs.bool(this, Prefs.AUDIO_REACTIVE) -> "Off: the waveform imitates music"
        ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED ->
            "Needs permission to hear what's playing"
        audioFailed -> "This phone didn't allow it; using the imitation instead"
        reactor.isLive() -> "Live: moving with your music"
        lastMedia?.playing == true -> "Listening… (some apps block this)"
        else -> "Ready: play some music"
    }

    private fun updateAudio() {
        val want = lastMedia?.playing == true &&
            Prefs.bool(this, Prefs.AUDIO_REACTIVE) &&
            Prefs.bool(this, Prefs.WAVEFORM) &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (want && !reactor.running) {
            audioFailed = !reactor.start()
        } else if (!want && reactor.running) {
            reactor.stop()
        }
    }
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
        override fun setDrawWindow(width: Int, height: Int) {
            val v = view ?: return
            lp.width = width
            lp.height = height
            lp.x = 0
            lp.y = 0
            try {
                wm?.updateViewLayout(v, lp)
            } catch (_: Exception) {
            }
        }

        override fun setTouchRect(left: Int, top: Int, right: Int, bottom: Int, touchable: Boolean) {
            val t = touchView ?: return
            touchLp.x = left
            touchLp.y = top
            touchLp.width = max(1, right - left)
            touchLp.height = max(1, bottom - top)
            touchLp.flags = if (touchable) touchLp.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
            else touchLp.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            try {
                wm?.updateViewLayout(t, touchLp)
            } catch (_: Exception) {
            }
        }

        override fun openSettings() {
            startActivity(Intent(this@IslandService, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }

        override fun media(): MediaWatcher? = media

        override fun batteryDetails(): BatteryDetails = BatteryReader.read(this@IslandService)

        override fun audioLevels(): FloatArray? = if (reactor.isLive()) reactor.levels else null

        override fun openReply(n: NotifInfo, action: NotifAction) {
            ReplyActivity.pending = n to action
            try {
                startActivity(Intent(this@IslandService, ReplyActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (_: Exception) {
            }
        }

        override fun outputName(): String = currentOutputName()

        override fun openOutputSwitcher() {
            val pkg = lastMedia?.pkg ?: ""
            val panel = Intent("com.android.settings.panel.action.MEDIA_OUTPUT")
                .putExtra("com.android.settings.panel.extra.PACKAGE_NAME", pkg)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                startActivity(panel)
            } catch (_: Exception) {
                try {
                    sendBroadcast(
                        Intent("com.android.systemui.action.LAUNCH_MEDIA_OUTPUT_DIALOG")
                            .setPackage("com.android.systemui")
                            .putExtra("package_name", pkg)
                    )
                } catch (_: Exception) {
                }
            }
        }

        override fun sleepLeft(): Long = if (sleepAt > 0) max(0L, sleepAt - SystemClock.elapsedRealtime()) else 0L

        override fun cycleSleepTimer() {
            val left = sleepLeft()
            val next = when {
                left <= 0 -> 15
                left <= 15 * 60_000L -> 30
                left <= 30 * 60_000L -> 60
                else -> 0
            }
            main.removeCallbacks(sleepRunnable)
            if (next == 0) {
                sleepAt = 0
            } else {
                sleepAt = SystemClock.elapsedRealtime() + next * 60_000L
                main.postDelayed(sleepRunnable, next * 60_000L)
            }
            view?.invalidate()
        }

        override fun weather(): WeatherNow? = if (Prefs.bool(this@IslandService, Prefs.WEATHER_ON)) weatherNow else null

        override fun cameraInUse(): Boolean = camerasInUse.isNotEmpty()

        override fun micInUse(): Boolean = micOn

        override fun nudgeBrightness(delta: Float): Float {
            if (!Settings.System.canWrite(this@IslandService)) return -1f
            return try {
                val cr = contentResolver
                Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
                // Work in the same "feels even" scale as Android's own brightness slider,
                // so half way looks like half brightness instead of nearly full.
                val linear = Settings.System.getInt(cr, Settings.System.SCREEN_BRIGHTNESS, 128)
                val cur = Bright.linearToPerceived(linear)
                val next = (cur + delta).coerceIn(0f, 1f)
                Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS, Bright.perceivedToLinear(next))
                next
            } catch (_: Exception) {
                -1f
            }
        }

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
        }
        if (result == null) {
            scanInfo = "Can't read the status bar yet. Turn Nesos off and on again under Accessibility."
            return
        }
        v.setStatusBar(result.left, result.right, result.statusBarVisible, result.shadeOpen)
        val d = resources.displayMetrics.density
        val cx = v.cameraCenterX()
        scanInfo = if (!result.statusBarVisible) "Status bar hidden right now"
        else "Found ${result.icons} status bar items · free space: ${((cx - result.left) / d).toInt()} dp left, " +
            "${((result.right - cx) / d).toInt()} dp right of the camera"
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val e = event ?: return
        val pkg = e.packageName?.toString() ?: return
        if (pkg == SYSTEM_UI) {
            requestScan()
            return
        }
        if (e.eventType == AccessibilityEvent.TYPE_VIEW_CLICKED) {
            // Only clock apps, only to keep island timers in sync with Stop / Pause / +1:00.
            if (pkg in NotifListener.CLOCK_APPS) {
                val label = buildString {
                    e.text?.forEach { append(it).append(' ') }
                    e.contentDescription?.let { append(it).append(' ') }
                    try {
                        e.source?.let { n ->
                            n.text?.let { append(it).append(' ') }
                            n.contentDescription?.let { append(it).append(' ') }
                        }
                    } catch (_: Exception) {
                    }
                }.lowercase().trim()
                if (label.isNotEmpty()) view?.clockButton(pkg, label)
            }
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
        // Drawing window: never touchable, never moves.
        lp.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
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

        // Touch window: invisible, sized to the island, passes touches to the island.
        touchLp.type = WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
        touchLp.format = PixelFormat.TRANSLUCENT
        touchLp.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
        touchLp.gravity = Gravity.TOP or Gravity.START
        touchLp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        touchLp.fitInsetsTypes = 0
        touchLp.width = 1
        touchLp.height = 1
        touchLp.title = "Nesos touch"
        val tv = object : View(this) {
            @SuppressLint("ClickableViewAccessibility")
            override fun onTouchEvent(event: MotionEvent): Boolean {
                val island = view ?: return false
                val ev = MotionEvent.obtain(event)
                // The drawing window sits at the top-left of the screen, so screen = island coordinates.
                ev.setLocation(event.rawX, event.rawY)
                val handled = island.handleTouch(ev)
                ev.recycle()
                return handled
            }
        }
        try {
            windowManager.addView(tv, touchLp)
            touchView = tv
        } catch (_: Exception) {
        }
        scanner = StatusBarScanner(this)
        imePackages = try {
            getSystemService(InputMethodManager::class.java)?.inputMethodList?.map { it.packageName }?.toSet() ?: emptySet()
        } catch (_: Exception) {
            emptySet()
        }

        media = MediaWatcher(this) { info ->
            lastMedia = info
            view?.setMedia(info)
            updateAudio()
        }.also { it.start() }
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

        try {
            getSystemService(CameraManager::class.java)?.registerAvailabilityCallback(cameraAvailability, main)
        } catch (_: Exception) {
        }
        try {
            val am = getSystemService(AudioManager::class.java)
            am?.registerAudioRecordingCallback(recordingCallback, main)
            micOn = am?.activeRecordingConfigurations?.any { !it.isClientSilenced } == true
        } catch (_: Exception) {
        }
        main.postDelayed(weatherLoop, 1500L)
        addVolumeWindow()
        updateCountdown()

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
        placeVolumeWindow()
        requestScan()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        updateGeometry()
    }

    override fun onSharedPreferenceChanged(sp: SharedPreferences?, key: String?) {
        view?.prefsChanged()
        updateAudio()
        when (key) {
            Prefs.VOL_POS, Prefs.VOL_SIDE -> placeVolumeWindow()
            Prefs.COUNTDOWN_ON, Prefs.COUNTDOWN_AT, Prefs.COUNTDOWN_LABEL -> updateCountdown()
            Prefs.WEATHER_ON, Prefs.WEATHER_LAT, Prefs.WEATHER_LON, Prefs.TEMP_UNIT -> refreshWeather()
        }
        requestScan()
    }

    data class Snapshot(
        val musicTitle: String?,
        val musicArtist: String?,
        val playing: Boolean,
        val live: List<String>,
        val battery: Int,
        val charging: Boolean,
        val weather: String?,
    )

    /** What's on the island right now, for the app's home screen. */
    fun snapshot(): Snapshot {
        val m = lastMedia
        val (lvl, chg) = view?.batteryNow() ?: (-1 to false)
        val w = if (Prefs.bool(this, Prefs.WEATHER_ON)) weatherNow?.let { "${it.temp}°" } else null
        return Snapshot(m?.title, m?.artist, m?.playing == true, view?.liveSummary() ?: emptyList(), lvl, chg, w)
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
                accent = 0xFFA78BFA.toInt(),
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
        runCatching { getSystemService(CameraManager::class.java)?.unregisterAvailabilityCallback(cameraAvailability) }
        runCatching { getSystemService(AudioManager::class.java)?.unregisterAudioRecordingCallback(recordingCallback) }
        runCatching { getSystemService(ConnectivityManager::class.java)?.unregisterNetworkCallback(netCallback) }
        IslandBus.onNotification = null
        IslandBus.onListenerConnected = null
        IslandBus.onLive = null
        IslandBus.onLiveRemoved = null
        media?.shutdown()
        media = null
        reactor.stop()
        view?.let { v -> runCatching { wm?.removeView(v) } }
        view = null
        touchView?.let { t -> runCatching { wm?.removeView(t) } }
        touchView = null
        volView?.let { v -> runCatching { wm?.removeView(v) } }
        volView = null
    }
}
