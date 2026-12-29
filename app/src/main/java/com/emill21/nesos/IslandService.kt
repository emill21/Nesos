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
        private const val VOLUME_CHANGED = "android.media.VOLUME_CHANGED_ACTION"
        private const val EXTRA_STREAM = "android.media.EXTRA_VOLUME_STREAM_TYPE"
        private const val EXTRA_VOLUME = "android.media.EXTRA_VOLUME_STREAM_VALUE"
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
                    view?.showAlert(
                        AlertInfo(AlertKind.RAIN, "Rain soon", "in ${w.rainInMin} min", IslandView.BLUE, item = Prefs.RAIN_ALERT, onTap = { view?.openWeather() }),
                    )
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
                item = Prefs.COUNTDOWN_ON,
            )
        )
        main.postDelayed(countdownDone, at - now)
    }



    // ---- saving battery ----

    private var screenOn = true
    private var powerSave = false

    /** Slower drawing and still effects: always, never, or when Battery Saver is on or the battery is low. */
    private fun updateSaver() {
        val low = !plugged && lastLevel in 0..20
        view?.setSaving(
            when (Prefs.str(this, Prefs.SAVER)) {
                "always" -> true
                "never" -> false
                else -> powerSave || low
            },
        )
    }

    /** With the screen off there's nothing to draw or watch, so everything on a timer stops. */
    private fun screenChanged(on: Boolean) {
        screenOn = on
        view?.setAwake(on)
        listOf(periodicScan, modeLoop, screenTimeLoop, weatherLoop).forEach { main.removeCallbacks(it) }
        updateAudio()
        if (!on) return
        main.postDelayed(periodicScan, 300L)
        main.post(modeLoop)
        main.postDelayed(screenTimeLoop, 30_000L)
        val age = System.currentTimeMillis() - (weatherNow?.fetchedAt ?: 0L)
        main.postDelayed(weatherLoop, (20 * 60_000L - age).coerceIn(1500L, 20 * 60_000L))
        // A countdown that ended while the phone was asleep still gets its moment.
        val at = Prefs.str(this, Prefs.COUNTDOWN_AT).toLongOrNull() ?: 0L
        if (Prefs.bool(this, Prefs.COUNTDOWN_ON) && at > 0) {
            // This clock stops while the phone sleeps, so set it again from the real time.
            main.removeCallbacks(countdownDone)
            main.postDelayed(countdownDone, max(800L, at - System.currentTimeMillis()))
        }
        checkUpdate()
    }

    // ---- updates ----

    private var checkingUpdate = false

    private fun checkUpdate() {
        if (checkingUpdate || !Updater.due(this)) return
        checkingUpdate = true
        Thread {
            Updater.check(applicationContext)
            main.post {
                checkingUpdate = false
                tellUpdate()
            }
        }.start()
    }

    /** One pill per build, and only when you can act on it. After that it waits on the home screen. */
    private fun tellUpdate() {
        val v = view ?: return
        if (locked || !screenOn || !Prefs.bool(this, Prefs.UPDATE_AUTO)) return
        val f = Updater.waiting(this) ?: return
        if (Prefs.sp(this).getString(Prefs.UPDATE_SEEN, "") == f.build.toString()) return
        Prefs.setStr(this, Prefs.UPDATE_SEEN, f.build.toString())
        v.showAlert(
            AlertInfo(AlertKind.NOTE, "Nesos update", "Get", 0xFFB9B4FF.toInt(), glyph = "m-download", onTap = { Updater.download(this, f) }),
        )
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
        val want = screenOn && lastMedia?.playing == true &&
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

    private var dndOn: Boolean? = null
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

        override fun scanSoon() = this@IslandService.scanSoon()

        override fun cameraInUse(): Boolean = camerasInUse.isNotEmpty()

        override fun micInUse(): Boolean = micOn


        override fun toggleTorch() = this@IslandService.toggleTorch()

        override fun openToggles(tab: String) {
            try {
                startActivity(
                    Intent(this@IslandService, TogglesActivity::class.java)
                        .putExtra("tab", tab)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION),
                )
            } catch (_: Exception) {
            }
        }

        override fun openNote() {
            try {
                startActivity(
                    Intent(this@IslandService, NoteActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION),
                )
            } catch (_: Exception) {
            }
        }
    }

    val isTorchOn: Boolean get() = torchOn

    /** Music, a live activity or the charging level that the island is showing. */
    fun pillNow(): Any? = view?.pillNow()

    fun mediaControls(): MediaWatcher? = media

    fun currentMedia(): MediaInfo? = view?.currentMedia()

    // ---------------------------------------------------------------- screen time nudge

    private var fgPkg = ""
    private var fgSince = 0L
    private var nudges = 0
    private var homePkg: String? = null

    private fun onForegroundApp(pkg: String) {
        if (pkg == SYSTEM_UI) return
        if (pkg != fgPkg) {
            fgPkg = pkg
            fgSince = SystemClock.uptimeMillis()
            nudges = 0
        }
    }

    /** The screen came back on: the clock starts again for whatever app is open. */
    private fun restartScreenTime() {
        fgSince = SystemClock.uptimeMillis()
        nudges = 0
    }

    private val screenTimeLoop = object : Runnable {
        override fun run() {
            checkScreenTime()
            main.postDelayed(this, 30_000L)
        }
    }

    private fun checkScreenTime() {
        if (!Prefs.bool(this, Prefs.SCREEN_TIME) || fgSince == 0L || fgPkg.isEmpty() || locked) return
        if (homePkg == null) {
            homePkg = try {
                packageManager.resolveActivity(
                    Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0,
                )?.activityInfo?.packageName ?: ""
            } catch (_: Exception) {
                ""
            }
        }
        if (fgPkg == homePkg) return
        val limitMin = Prefs.str(this, Prefs.SCREEN_TIME_MIN).toIntOrNull() ?: 30
        val mins = ((SystemClock.uptimeMillis() - fgSince) / 60_000L).toInt()
        // First nudge at the limit, then again each time another stretch of that length goes by.
        if (mins >= limitMin * (nudges + 1)) {
            nudges++
            val label = try {
                packageManager.getApplicationLabel(packageManager.getApplicationInfo(fgPkg, 0)).toString()
            } catch (_: Exception) {
                "This app"
            }
            val shown = limitMin * nudges
            val time = if (shown >= 60) "${shown / 60} h${if (shown % 60 > 0) " ${shown % 60} min" else ""}" else "$shown min"
            view?.showAlert(AlertInfo(AlertKind.SCREEN_TIME, label, time, 0xFF64D2FF.toInt()))
        }
    }

    /** Screenshot, lock screen, quick settings… (accessibility global actions). */
    fun globalAction(action: Int, delayMs: Long = 0L) {
        main.postDelayed({ runCatching { performGlobalAction(action) } }, delayMs)
    }

    fun toggleTorch() {
        val id = torchId ?: return
        try {
            getSystemService(CameraManager::class.java)?.setTorchMode(id, !torchOn)
        } catch (_: Exception) {
        }
    }

    // ---------------------------------------------------------------- Nesos's own pills

    private var events: EventWatcher? = null
    private var torchSince = 0L

    private fun updateTorchPill() {
        if (torchOn && Prefs.bool(this, Prefs.LIVE_TORCH)) {
            if (torchSince == 0L) torchSince = System.currentTimeMillis()
            view?.updateLive(
                LiveActivity(
                    key = "nesos-torch", pkg = packageName, appName = "Flashlight", title = "Flashlight", icon = null,
                    base = torchSince, countDown = false, isTimer = true, isCall = false,
                    progress = 0, progressMax = 0, indeterminate = false, intent = null,
                    color = 0xFFFFD60A.toInt(), glyph = "torch", onTap = { toggleTorch() }, item = Prefs.LIVE_TORCH,
                )
            )
        } else {
            torchSince = 0L
            view?.removeLive("nesos-torch")
        }
    }

    private val hideVolume = Runnable { view?.removeLive("nesos-volume") }

    private fun volumeChanged(value: Int) {
        if (!Prefs.bool(this, Prefs.LIVE_VOLUME) || lastMedia?.playing != true) return
        val am = getSystemService(AudioManager::class.java) ?: return
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        view?.updateLive(
            LiveActivity(
                key = "nesos-volume", pkg = packageName, appName = "Volume", title = "Volume", icon = null,
                base = 0L, countDown = false, isTimer = false, isCall = false,
                progress = value.coerceIn(0, max), progressMax = max, indeterminate = false, intent = null,
                color = 0xFFB99CFF.toInt(), glyph = "speaker", item = Prefs.LIVE_VOLUME,
            )
        )
        main.removeCallbacks(hideVolume)
        main.postDelayed(hideVolume, 2200L)
    }

    // Network speed: how fast data is moving, checked once a second while the screen is on.
    private var lastBytes = -1L
    private var lastBytesAt = 0L
    private var slowTicks = 0
    private var speedShowing = false
    private val speedLoop = object : Runnable {
        override fun run() {
            tickSpeed()
            main.postDelayed(this, 1000L)
        }
    }

    private fun startSpeed() {
        main.removeCallbacks(speedLoop)
        lastBytes = -1L
        if (Prefs.bool(this, Prefs.LIVE_SPEED)) main.post(speedLoop) else hideSpeed()
    }

    private fun stopSpeed() {
        main.removeCallbacks(speedLoop)
        hideSpeed()
    }

    private fun hideSpeed() {
        if (speedShowing) view?.removeLive("nesos-speed")
        speedShowing = false
        slowTicks = 0
    }

    private fun tickSpeed() {
        val rx = android.net.TrafficStats.getTotalRxBytes()
        val tx = android.net.TrafficStats.getTotalTxBytes()
        if (rx < 0 || tx < 0) return
        val total = rx + tx
        val t = SystemClock.elapsedRealtime()
        val prev = lastBytes
        val prevAt = lastBytesAt
        lastBytes = total
        lastBytesAt = t
        if (prev < 0 || t <= prevAt) return
        val perSec = (total - prev) * 1000L / (t - prevAt)
        val kb = perSec / 1024f
        val threshold = Prefs.float(this, Prefs.SPEED_THRESHOLD)
        if (kb >= threshold) {
            slowTicks = 0
            speedShowing = true
            val label = if (kb >= 1024f) "%.1f MB/s".format(kb / 1024f) else "${kb.toInt()} KB/s"
            view?.updateLive(
                LiveActivity(
                    key = "nesos-speed", pkg = packageName, appName = "Network speed", title = label, icon = null,
                    base = 0L, countDown = false, isTimer = true, isCall = false,
                    progress = 0, progressMax = 0, indeterminate = false, intent = null,
                    timeUnknown = true, color = 0xFF5EEAD4.toInt(), glyph = "speed", item = Prefs.LIVE_SPEED,
                )
            )
        } else if (speedShowing && ++slowTicks >= 3) {
            hideSpeed()
        }
    }

    /** Called by the voice note recorder. */
    fun voiceStarted(since: Long) {
        if (!Prefs.bool(this, Prefs.LIVE_VOICE)) return
        view?.putLive(
            LiveActivity(
                key = "nesos-voice", pkg = packageName, appName = "Voice note", title = "Voice note", icon = null,
                base = since, countDown = false, isTimer = true, isCall = false,
                progress = 0, progressMax = 0, indeterminate = false, intent = null,
                isRecord = true, color = IslandView.RED, glyph = "mic",
                onTap = { VoiceNoteService.stopNow() }, item = Prefs.LIVE_VOICE,
            )
        )
    }

    fun voiceStopped(saved: Boolean) {
        view?.removeLive("nesos-voice")
        if (saved) view?.showAlert(AlertInfo(AlertKind.NOTE, "Voice note", "Saved", 0xFFFF8A65.toInt()))
    }

    fun noteSaved() {
        view?.showAlert(AlertInfo(AlertKind.NOTE, "Note", "Saved", 0xFFFF8A65.toInt()))
    }

    // ---------------------------------------------------------------- quick note box

    /** Where the quick note box grows from and to (see [IslandView.noteGeometry]). */
    fun noteGeometry(): FloatArray? = view?.noteGeometry()

    /** The note box stands in for the island while it's open. */
    /** For the settings: opens a card so its look can be seen. */
    fun showSampleCard() {
        view?.showSampleCard()
    }

    fun setNoteOpen(open: Boolean) {
        view?.setSuppressed(open)
    }

    // ---------------------------------------------------------------- per-item preview

    /** Shows one item on the island with its current style, for its settings page. Every tap plays it again. */
    fun previewItem(key: String) {
        val v = view ?: return
        v.collapseForReplay()
        main.removeCallbacks(endPreview)
        main.postDelayed({ showPreview(key) }, 420L)
    }

    private fun showPreview(key: String) {
        val def = Items.byKey(key) ?: return
        view?.prefsChanged()
        // Music and charging have their own pills: show those, with your styling.
        if (key == Prefs.MEDIA) {
            val real = view?.currentMedia()
            val now = System.currentTimeMillis()
            val m = real ?: MediaInfo(
                title = "Your song", artist = "Artist", art = null, accent = 0xFFB388FF.toInt(), playing = true,
                duration = 200_000L, position = 42_000L, positionTime = SystemClock.elapsedRealtime(), speed = 1f, pkg = packageName,
            )
            view?.showPreviewPill(IslandView.Kind.MEDIA, m, 5000L)
            return
        }
        if (key == Prefs.CHARGE_PILL) {
            view?.showPreviewPill(IslandView.Kind.BATTERY, 76, 5000L)
            return
        }
        if (def.alert) {
            val kind = def.kind ?: return
            view?.showAlert(AlertInfo(kind, def.label, def.value, def.color, item = key))
            return
        }
        val timer = key != Prefs.LIVE_VOLUME && key != Prefs.LIVE_PROGRESS && key != Prefs.CHARGE_PILL
        val title = when (key) {
            Prefs.LIVE_SPEED, Prefs.LIVE_NAV, Prefs.MEDIA, Prefs.CHARGE_PILL -> def.value
            else -> def.label
        }
        view?.putLive(
            LiveActivity(
                key = "nesos-preview", pkg = packageName, appName = def.title, title = title, icon = null,
                base = System.currentTimeMillis() - 42_000L, countDown = false, isTimer = timer, isCall = false,
                progress = 6, progressMax = 10, indeterminate = false, intent = null,
                timeUnknown = key == Prefs.LIVE_SPEED || key == Prefs.LIVE_NAV || key == Prefs.MEDIA,
                isRecord = key == Prefs.LIVE_RECORD || key == Prefs.LIVE_VOICE,
                color = def.color, glyph = def.glyph, item = key,
            )
        )
        main.removeCallbacks(endPreview)
        main.postDelayed(endPreview, 5000L)
    }

    private val endPreview = Runnable { view?.removeLive("nesos-preview") }

    private fun alert(kind: AlertKind, label: String, value: String, color: Int, item: String = "") {
        view?.showAlert(AlertInfo(kind, label, value, color, item = item))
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
                    updateSaver()
                    if (isInitialStickyBroadcast) {
                        // Already full when Nesos started: that's not news.
                        fullShown = plugged && pct >= 100
                        return
                    }
                    if (!plugged && prev > 0 && pct >= 0 && Prefs.bool(ctx, Prefs.LOW_BATTERY)) {
                        val threshold = Prefs.float(ctx, Prefs.LOW_LEVEL).toInt()
                        val crossed = listOf(threshold, 10, 5).firstOrNull { it in 1 until prev && pct <= it }
                        if (crossed != null) alert(AlertKind.LOW_BATTERY, "Low battery", "$pct%", IslandView.RED, Prefs.LOW_BATTERY)
                    }
                    if (plugged && pct >= 100 && !fullShown && Prefs.bool(ctx, Prefs.FULL_ALERT)) {
                        fullShown = true
                        alert(AlertKind.FULL, "Fully charged", "100%", IslandView.GREEN, Prefs.FULL_ALERT)
                    }
                    if (!plugged) fullShown = false
                }
                Intent.ACTION_POWER_CONNECTED -> if (Prefs.bool(ctx, Prefs.CHARGE_ALERT)) {
                    val level = currentLevel()
                    alert(AlertKind.CHARGING, "Charging", if (level >= 0) "$level%" else "", IslandView.GREEN, Prefs.CHARGE_ALERT)
                }
                Intent.ACTION_POWER_DISCONNECTED -> if (Prefs.bool(ctx, Prefs.UNPLUG_ALERT)) {
                    val level = currentLevel()
                    alert(AlertKind.UNPLUGGED, "Unplugged", if (level >= 0) "$level%" else "", 0xFFB0B0B8.toInt(), Prefs.UNPLUG_ALERT)
                }
                AudioManager.RINGER_MODE_CHANGED_ACTION -> {
                    if (isInitialStickyBroadcast || !Prefs.bool(ctx, Prefs.RINGER_ALERT)) return
                    when (intent.getIntExtra(AudioManager.EXTRA_RINGER_MODE, -1)) {
                        AudioManager.RINGER_MODE_SILENT -> alert(AlertKind.RINGER, "Silent", "On", IslandView.ORANGE, Prefs.RINGER_ALERT)
                        AudioManager.RINGER_MODE_VIBRATE -> alert(AlertKind.RINGER, "Vibrate", "On", 0xFFBF5AF2.toInt(), Prefs.RINGER_ALERT)
                        AudioManager.RINGER_MODE_NORMAL -> alert(AlertKind.RINGER, "Ring", "On", Color.WHITE, Prefs.RINGER_ALERT)
                    }
                }
                NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED -> {
                    val nm = getSystemService(NotificationManager::class.java)
                    val on = (nm?.currentInterruptionFilter ?: NotificationManager.INTERRUPTION_FILTER_ALL) >
                        NotificationManager.INTERRUPTION_FILTER_ALL
                    if (on == dndOn) return
                    dndOn = on
                    if (Prefs.bool(ctx, if (on) Prefs.EV_DND_ON else Prefs.EV_DND_OFF)) {
                        view?.showAlert(
                            AlertInfo(AlertKind.DND, "Do Not Disturb", if (on) "On" else "Off",
                                if (on) 0xFF7D7AFF.toInt() else 0xFFB0B0B8.toInt(), off = !on,
                                item = if (on) Prefs.EV_DND_ON else Prefs.EV_DND_OFF)
                        )
                    }
                }
                BluetoothDevice.ACTION_ACL_CONNECTED, BluetoothDevice.ACTION_ACL_DISCONNECTED -> {
                    if (!Prefs.bool(ctx, Prefs.BT_ALERT)) return
                    val on = intent.action == BluetoothDevice.ACTION_ACL_CONNECTED
                    val name = bluetoothName(intent)
                    // Headphones already get their own alert; wait a moment so this doesn't repeat it.
                    main.postDelayed({
                        if (events?.headphonesJustShown() != true) {
                            alert(AlertKind.BLUETOOTH, name, if (on) "Connected" else "Disconnected",
                                if (on) IslandView.BLUE else 0xFFB0B0B8.toInt(), Prefs.BT_ALERT)
                        }
                    }, 1500L)
                }
                VOLUME_CHANGED -> {
                    if (intent.getIntExtra(EXTRA_STREAM, -1) == AudioManager.STREAM_MUSIC) {
                        volumeChanged(intent.getIntExtra(EXTRA_VOLUME, 0))
                    }
                }
                Intent.ACTION_SCREEN_OFF -> {
                    fgSince = 0L
                    stopSpeed()
                    updateLock()
                    screenChanged(false)
                }
                Intent.ACTION_SCREEN_ON -> {
                    restartScreenTime()
                    startSpeed()
                    updateLock()
                    screenChanged(true)
                    modes?.wake()
                }
                Intent.ACTION_USER_PRESENT -> {
                    updateLock()
                    main.postDelayed({ tellUpdate() }, 2500L)
                }
                PowerManager.ACTION_POWER_SAVE_MODE_CHANGED -> {
                    powerSave = getSystemService(PowerManager::class.java)?.isPowerSaveMode == true
                    updateSaver()
                }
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
            updateTorchPill()
            if (!changed || SystemClock.uptimeMillis() - torchRegisteredAt < 1500) return
            // The live pill already shows it's on, so only alert when the pill is off.
            if (Prefs.bool(this@IslandService, Prefs.TORCH_ALERT) && !Prefs.bool(this@IslandService, Prefs.LIVE_TORCH)) {
                alert(AlertKind.TORCH, "Flashlight", if (enabled) "On" else "Off", if (enabled) 0xFFFFD60A.toInt() else 0xFFB0B0B8.toInt(), Prefs.TORCH_ALERT)
            }
        }
    }

    private val netCallback = object : ConnectivityManager.NetworkCallback() {
        private val offlineCheck = Runnable {
            val cm = getSystemService(ConnectivityManager::class.java)
            if (cm?.activeNetwork == null) {
                wasOffline = true
                if (Prefs.bool(this@IslandService, Prefs.NET_ALERT)) alert(AlertKind.NETWORK, "No connection", "Offline", IslandView.RED, Prefs.NET_ALERT)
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
                    alert(AlertKind.NETWORK, label, "Online", IslandView.GREEN, Prefs.NET_ALERT)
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
            // Status bar changes ask for a look by themselves; this is only a safety net.
            main.postDelayed(this, 5_000L)
        }
    }

    private val rightEdge = RightEdge()
    private val burst = Runnable { scanNow() }

    /** Something new is on the island. Often the status bar gets a new icon at the same moment, so look a few times. */
    private fun scanSoon() {
        main.removeCallbacks(burst)
        if (screenOn) for (d in longArrayOf(120L, 450L, 1000L, 2200L)) main.postDelayed(burst, d)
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
            s.scan(v.cameraCenterX(), v.holeHalf(), screenW, screenH, locked)
        } catch (_: Exception) {
            null
        }
        if (result == null) {
            scanInfo = "Can't read the status bar yet. Turn Nesos off and on again under Accessibility."
            return
        }
        // If the icons can't be read, the island uses the last place they were, or its safe fallback.
        val right = rightEdge.feed(result.right.takeIf { !result.shadeOpen }, result.statusBarVisible)
        if (rightEdge.unsure) {
            main.removeCallbacks(scanRunnable)
            main.postDelayed(scanRunnable, 450L)
        }
        v.setStatusBar(result.left, right, result.statusBarVisible, result.shadeOpen)
        v.setShadeFraction(result.shadeFraction)
        // While the shade is part-way down, keep checking quickly so the island follows it.
        if (result.shadeFraction > 0.01f && result.shadeFraction < 0.99f) {
            main.removeCallbacks(scanRunnable)
            main.postDelayed(scanRunnable, 70L)
        }
        val d = resources.displayMetrics.density
        val cx = v.cameraCenterX()
        scanInfo = if (!result.statusBarVisible) "Status bar hidden right now"
        else if (right == Int.MAX_VALUE) "Can't see the icons on the right side, so the island stays short there"
        else "Found ${result.icons} status bar items · free space: ${((cx - result.left) / d).toInt()} dp left, " +
            "${((right - cx) / d).toInt()} dp right of the camera"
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
            onForegroundApp(pkg)
            modes?.check()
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
            addAction(VOLUME_CHANGED)
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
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
        updateCountdown()
        events = EventWatcher(this, main) { a -> view?.showAlert(a) }.also { it.start() }
        dndOn = getSystemService(NotificationManager::class.java)?.let {
            it.currentInterruptionFilter > NotificationManager.INTERRUPTION_FILTER_ALL
        }
        if (getSystemService(PowerManager::class.java)?.isInteractive != false) startSpeed()
        VoiceNoteService.recordingSince().takeIf { it > 0 }?.let { voiceStarted(it) }

        Prefs.sp(this).registerOnSharedPreferenceChangeListener(this)
        updateGeometry()
        updateLock()
        modes = ModeEngine(this, { fgPkg }) { started -> modesChanged(started) }
        powerSave = getSystemService(PowerManager::class.java)?.isPowerSaveMode == true
        screenChanged(getSystemService(PowerManager::class.java)?.isInteractive != false)
        updateSaver()
    }

    private fun currentLevel(): Int {
        val bm = getSystemService(BatteryManager::class.java)
        return bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
    }

    private fun updateLock() {
        val km = getSystemService(KeyguardManager::class.java)
        val was = locked
        locked = km?.isKeyguardLocked == true
        if (locked != was) rightEdge.reset()
        view?.setLocked(locked)
        requestScan()
    }

    private fun updateGeometry() {
        val windowManager = wm ?: return
        val metrics = windowManager.currentWindowMetrics
        val bounds = metrics.bounds
        if (screenW != bounds.width()) rightEdge.reset()
        screenW = bounds.width()
        screenH = bounds.height()
        val cutout = metrics.windowInsets.displayCutout?.boundingRectTop
        view?.configure(bounds.width(), cutout, bounds.width() > bounds.height())
        requestScan()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        events?.configChanged(newConfig)
        updateGeometry()
    }

    private var modes: ModeEngine? = null
    private val modeLoop = object : Runnable {
        override fun run() {
            modes?.check()
            main.postDelayed(this, 20_000L)
        }
    }

    /** The automatic modes that are on right now. */
    fun activeModes(): Set<String> = modes?.active?.map { it.id }?.toSet() ?: emptySet()

    private fun modesChanged(started: List<Mode>) {
        refresh()
        val m = started.firstOrNull() ?: return
        if (!Prefs.bool(this, Prefs.MODE_PILL)) return
        val glyph = when (m.trigger) {
            "place" -> "m-map-marker"
            "app" -> "m-apps"
            else -> "m-clock"
        }
        view?.showAlert(AlertInfo(AlertKind.NOTE, m.name, "On", 0xFFB9B4FF.toInt(), glyph = glyph))
    }

    /** Settings changed in bulk: read them all again. */
    fun refresh() {
        view?.prefsChanged()
        updateSaver()
        updateAudio()
        requestScan()
    }

    fun redraw() {
        view?.invalidate()
    }

    override fun onSharedPreferenceChanged(sp: SharedPreferences?, key: String?) {
        if (Prefs.quiet) return
        if (key == Prefs.MODES || key == Prefs.MIXES) modes?.reload()
        if (key == Prefs.CALC_LAST || key == Prefs.DRAWER_LAST || key == Prefs.UPDATE_AT || key == Prefs.UPDATE_FOUND || key == Prefs.UPDATE_SEEN) return
        view?.prefsChanged()
        updateAudio()
        when (key) {
            Prefs.COUNTDOWN_ON, Prefs.COUNTDOWN_AT, Prefs.COUNTDOWN_LABEL -> updateCountdown()
            // Picking a place changes several of these at once; ask only once, after the last.
            Prefs.WEATHER_ON, Prefs.WEATHER_LAT, Prefs.WEATHER_LON, Prefs.WEATHER_PLACE, Prefs.TEMP_UNIT -> {
                main.removeCallbacks(weatherLoop)
                main.postDelayed(weatherLoop, 300L)
            }
            Prefs.LIVE_SPEED -> startSpeed()
            Prefs.SAVER -> updateSaver()
            Prefs.LIVE_TORCH -> updateTorchPill()
            Prefs.LIVE_VOLUME -> if (!Prefs.bool(this, Prefs.LIVE_VOLUME)) view?.removeLive("nesos-volume")
            Prefs.LIVE_VOICE -> if (!Prefs.bool(this, Prefs.LIVE_VOICE)) view?.removeLive("nesos-voice")
                else VoiceNoteService.recordingSince().takeIf { it > 0 }?.let { voiceStarted(it) }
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
        view?.showAlert(AlertInfo(AlertKind.CHARGING, "Charging", "$level%", IslandView.GREEN, item = Prefs.CHARGE_ALERT))
    }

    fun demoSilent() {
        view?.showAlert(AlertInfo(AlertKind.RINGER, "Silent", "On", IslandView.ORANGE, item = Prefs.RINGER_ALERT))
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
        modes?.stop()
        modes = null
        events?.stop()
        events = null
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
    }
}
