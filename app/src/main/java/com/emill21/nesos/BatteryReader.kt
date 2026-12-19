package com.emill21.nesos

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import kotlin.math.abs

/** Reads live battery stats for the charging card. */
object BatteryReader {

    fun read(ctx: Context): BatteryDetails {
        val bm = ctx.getSystemService(BatteryManager::class.java)
        val i: Intent? = try {
            ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        } catch (_: Exception) {
            null
        }

        val levelRaw = i?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = (i?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100).coerceAtLeast(1)
        val level = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)?.takeIf { it in 0..100 }
            ?: if (levelRaw >= 0) levelRaw * 100 / scale else -1

        val plugged = i?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val status = i?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = plugged != 0 || status == BatteryManager.BATTERY_STATUS_CHARGING
        val full = status == BatteryManager.BATTERY_STATUS_FULL || (plugged != 0 && level >= 100)
        val source = when (plugged) {
            BatteryManager.BATTERY_PLUGGED_AC -> "Wall charger"
            BatteryManager.BATTERY_PLUGGED_USB -> "USB"
            BatteryManager.BATTERY_PLUGGED_WIRELESS -> "Wireless"
            8 -> "Dock"
            else -> "Battery"
        }

        val mv = i?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0
        val voltage = when {
            mv <= 0 -> null
            mv < 100 -> mv.toFloat() // some phones report volts
            else -> mv / 1000f
        }
        val tempRaw = i?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE) ?: Int.MIN_VALUE
        val tempC = if (tempRaw == Int.MIN_VALUE) null else tempRaw / 10f

        val health = when (i?.getIntExtra(BatteryManager.EXTRA_HEALTH, 0) ?: 0) {
            BatteryManager.BATTERY_HEALTH_GOOD -> "Good"
            BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Too hot"
            BatteryManager.BATTERY_HEALTH_COLD -> "Too cold"
            BatteryManager.BATTERY_HEALTH_DEAD -> "Worn out"
            BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "Over voltage"
            BatteryManager.BATTERY_HEALTH_UNSPECIFIED_FAILURE -> "Problem"
            else -> "Unknown"
        }

        val rawCurrent = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW) ?: Int.MIN_VALUE
        val currentMa = if (rawCurrent == Int.MIN_VALUE || rawCurrent == 0) null
        else {
            // Most phones report microamps; a few report milliamps.
            val a = abs(rawCurrent)
            if (a > 20_000) a / 1000 else a
        }
        val watts = if (currentMa != null && voltage != null) currentMa * voltage / 1000f else null

        val ttf = try {
            bm?.computeChargeTimeRemaining() ?: -1L
        } catch (_: Exception) {
            -1L
        }
        val cycles = i?.getIntExtra("android.os.extra.CYCLE_COUNT", -1) ?: -1

        return BatteryDetails(level, charging, full, source, currentMa, watts, voltage, tempC, health, ttf, cycles)
    }

    fun speedLabel(d: BatteryDetails): String {
        if (d.full) return "Fully charged"
        if (!d.charging) return "On battery"
        val w = d.watts ?: return "Charging"
        return when {
            w >= 18f -> "Charging fast"
            w >= 7.5f -> "Charging"
            w > 0.5f -> "Charging slowly"
            else -> "Charging"
        }
    }

    fun formatDuration(ms: Long): String {
        val mins = (ms / 60_000).toInt()
        return if (mins >= 60) "${mins / 60} h ${mins % 60} min" else "$mins min"
    }
}
