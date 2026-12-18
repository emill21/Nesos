package com.emill21.nesos

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.media.AudioManager
import android.os.BatteryManager
import android.view.Gravity
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import androidx.core.content.ContextCompat

/**
 * Accessibility overlays are the only kind of window an app can place over the
 * status bar, so the island lives inside this service.
 */
class IslandService : AccessibilityService(), SharedPreferences.OnSharedPreferenceChangeListener {

    companion object {
        var instance: IslandService? = null
            private set
    }

    private var wm: WindowManager? = null
    private var view: IslandView? = null
    private var media: MediaWatcher? = null
    private val lp = WindowManager.LayoutParams()
    private var receiverRegistered = false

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
    }

    private var lastLevel = -1
    private var plugged = false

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
                    if (!isInitialStickyBroadcast && !plugged && prev > 0 && pct >= 0 &&
                        Prefs.bool(ctx, Prefs.LOW_BATTERY)
                    ) {
                        val crossed = listOf(20, 10, 5).firstOrNull { prev > it && pct <= it }
                        if (crossed != null) {
                            view?.showAlert(AlertInfo(AlertKind.LOW_BATTERY, "Low battery", "$pct%", 0xFFFF453A.toInt()))
                        }
                    }
                }
                Intent.ACTION_POWER_CONNECTED -> if (Prefs.bool(ctx, Prefs.CHARGE_ALERT)) {
                    val level = currentLevel()
                    view?.showAlert(
                        AlertInfo(AlertKind.CHARGING, "Charging", if (level >= 0) "$level%" else "", 0xFF34C759.toInt())
                    )
                }
                Intent.ACTION_POWER_DISCONNECTED -> if (Prefs.bool(ctx, Prefs.UNPLUG_ALERT)) {
                    val level = currentLevel()
                    view?.showAlert(
                        AlertInfo(AlertKind.UNPLUGGED, "Unplugged", if (level >= 0) "$level%" else "", 0xFFB0B0B8.toInt())
                    )
                }
                AudioManager.RINGER_MODE_CHANGED_ACTION -> {
                    if (isInitialStickyBroadcast || !Prefs.bool(ctx, Prefs.RINGER_ALERT)) return
                    val mode = intent.getIntExtra(AudioManager.EXTRA_RINGER_MODE, -1)
                    val info = when (mode) {
                        AudioManager.RINGER_MODE_SILENT -> AlertInfo(AlertKind.RINGER, "Silent", "On", 0xFFFF9F0A.toInt())
                        AudioManager.RINGER_MODE_VIBRATE -> AlertInfo(AlertKind.RINGER, "Vibrate", "On", 0xFFBF5AF2.toInt())
                        AudioManager.RINGER_MODE_NORMAL -> AlertInfo(AlertKind.RINGER, "Ring", "On", Color.WHITE)
                        else -> null
                    }
                    info?.let { view?.showAlert(it) }
                }
                Intent.ACTION_SCREEN_OFF, Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT -> updateLock()
            }
        }
    }

    private fun currentLevel(): Int {
        val bm = getSystemService(BatteryManager::class.java)
        return bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
    }

    private fun updateLock() {
        val km = getSystemService(KeyguardManager::class.java)
        view?.setLocked(km?.isKeyguardLocked == true)
    }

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

        media = MediaWatcher(this) { info -> view?.setMedia(info) }.also { it.start() }
        IslandBus.onNotification = { n -> view?.showNotification(n) }
        IslandBus.onListenerConnected = { media?.start() }

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(AudioManager.RINGER_MODE_CHANGED_ACTION)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        ContextCompat.registerReceiver(this, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        receiverRegistered = true

        Prefs.sp(this).registerOnSharedPreferenceChangeListener(this)
        updateGeometry()
        updateLock()
    }

    private fun updateGeometry() {
        val windowManager = wm ?: return
        val metrics = windowManager.currentWindowMetrics
        val bounds = metrics.bounds
        val cutout = metrics.windowInsets.displayCutout?.boundingRectTop
        view?.configure(bounds.width(), cutout, bounds.width() > bounds.height())
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        updateGeometry()
    }

    override fun onSharedPreferenceChanged(sp: SharedPreferences?, key: String?) {
        view?.prefsChanged()
    }

    /** Used by the settings screen's "Try it" buttons. */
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
        view?.showAlert(AlertInfo(AlertKind.CHARGING, "Charging", "$level%", 0xFF34C759.toInt()))
    }

    fun demoSilent() {
        view?.showAlert(AlertInfo(AlertKind.RINGER, "Silent", "On", 0xFFFF9F0A.toInt()))
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}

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
        Prefs.sp(this).unregisterOnSharedPreferenceChangeListener(this)
        if (receiverRegistered) {
            runCatching { unregisterReceiver(receiver) }
            receiverRegistered = false
        }
        IslandBus.onNotification = null
        IslandBus.onListenerConnected = null
        media?.stop()
        media = null
        view?.let { v -> runCatching { wm?.removeView(v) } }
        view = null
    }
}
