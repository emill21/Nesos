package com.emill21.nesos

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.content.ContextCompat
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDateTime

/** Changes the island by itself at a time, in a place, or while an app is open. */
data class Mode(
    val id: String,
    val name: String,
    val on: Boolean = true,
    /** time | place | app */
    val trigger: String = "time",
    /** Minutes after midnight. */
    val from: Int = 22 * 60,
    val to: Int = 7 * 60,
    /** 1 = Monday … 7 = Sunday; the day it starts on. */
    val days: Set<Int> = (1..7).toSet(),
    val lat: Double? = null,
    val lon: Double? = null,
    /** Meters. */
    val radius: Int = 250,
    val place: String = "",
    val apps: Set<String> = emptySet(),
    /** [ModeChange.id] to the chosen value. */
    val changes: Map<String, String> = emptyMap(),
)

/** Something a mode can change, and the choices for it. */
class ModeChange(val id: String, val title: String, val options: List<Pair<String, String>>, val prefs: (String) -> Map<String, Any>)

object Modes {
    private fun flag(id: String, title: String, key: String, on: String = "On", off: String = "Off") =
        ModeChange(id, title, listOf("on" to on, "off" to off)) { mapOf(key to (it == "on")) }

    private fun pick(id: String, title: String, key: String, vararg o: Pair<String, String>) =
        ModeChange(id, title, o.toList()) { mapOf(key to it) }

    val alerts = listOf(
        ModeChange("island", "The island", listOf("off" to "Hide it")) { mapOf(Prefs.ENABLED to false) },
        flag("notifs", "Notification pop-ups", Prefs.NOTIFICATIONS),
        ModeChange("words", "Message text", listOf("on" to "Show", "off" to "Hide")) { mapOf(Prefs.NOTIF_TEXT to (it == "on")) },
        ModeChange("events", "Event alerts", listOf("off" to "Quiet")) {
            // Every short alert (Wi-Fi, charging, rotation…), but not live pills like timers.
            Items.all.filter { it.alert }.associate { it.key to false as Any } + (Prefs.NET_ALERT to false)
        },
        flag("haptics", "Haptics", Prefs.HAPTICS),
    )

    val looks = listOf(
        pick("skin", "Skin", Prefs.SKIN, "classic" to "Classic", "neon" to "Neon", "glass" to "Glass", "rainbow" to "Rainbow"),
        pick("accent", "Accent", Prefs.ACCENT, "auto" to "Auto", "purple" to "Purple", "blue" to "Blue", "green" to "Green", "pink" to "Pink", "orange" to "Orange"),
        pick("outline", "Outline", Prefs.OUTLINE, "none" to "None", "subtle" to "Subtle", "album" to "Album colors"),
        pick("player", "Music player", Prefs.PLAYER_STYLE, "classic" to "Classic", "lyrics" to "Lyrics", "waveform" to "Waveform", "glass" to "Glass", "carousel" to "Carousel"),
        pick("idle", "Beside the camera", Prefs.IDLE_SHOWS, "nothing" to "Nothing", "ring" to "Battery ring", "battery" to "Battery %", "time" to "Time", "weather" to "Weather"),
        flag("pet", "Island pet", Prefs.PET),
    )

    private val byId = (alerts + looks).associateBy { it.id }

    fun load(c: Context): List<Mode> = parse(Prefs.sp(c).getString(Prefs.MODES, "[]") ?: "[]")

    fun save(c: Context, all: List<Mode>) = Prefs.setStr(c, Prefs.MODES, write(all))

    fun parse(s: String): List<Mode> = try {
        val a = JSONArray(s)
        List(a.length()) { i ->
            val o = a.getJSONObject(i)
            fun list(k: String) = o.optJSONArray(k)?.let { l -> List(l.length()) { l.get(it) } } ?: emptyList()
            val ch = o.optJSONObject("changes") ?: JSONObject()
            Mode(
                id = o.getString("id"), name = o.getString("name"), on = o.optBoolean("on", true), trigger = o.optString("trigger", "time"),
                from = o.optInt("from"), to = o.optInt("to"), days = list("days").map { (it as Number).toInt() }.toSet(),
                lat = if (o.has("lat")) o.getDouble("lat") else null, lon = if (o.has("lon")) o.getDouble("lon") else null,
                radius = o.optInt("radius", 250), place = o.optString("place"), apps = list("apps").map { it.toString() }.toSet(),
                changes = ch.keys().asSequence().associateWith { ch.getString(it) },
            )
        }
    } catch (_: Exception) {
        emptyList()
    }

    fun write(all: List<Mode>): String {
        val a = JSONArray()
        all.forEach { m ->
            val o = JSONObject().put("id", m.id).put("name", m.name).put("on", m.on).put("trigger", m.trigger)
                .put("from", m.from).put("to", m.to).put("days", JSONArray(m.days.sorted())).put("radius", m.radius)
                .put("place", m.place).put("apps", JSONArray(m.apps.sorted())).put("changes", JSONObject(m.changes as Map<*, *>))
            m.lat?.let { o.put("lat", it) }
            m.lon?.let { o.put("lon", it) }
            a.put(o)
        }
        return a.toString()
    }

    /** Is [min] on weekday [day] inside this stretch? Past midnight, it still belongs to the day it began. */
    fun timeFits(from: Int, to: Int, days: Set<Int>, day: Int, min: Int): Boolean {
        val before = if (day == 1) 7 else day - 1
        return when {
            from == to -> day in days
            from < to -> day in days && min >= from && min < to
            else -> (day in days && min >= from) || (before in days && min < to)
        }
    }

    /** Settings to use in place of the saved ones. The mode nearest the top of the list wins a clash. */
    fun overrides(active: List<Mode>): Map<String, Any> {
        val out = HashMap<String, Any>()
        active.asReversed().forEach { m ->
            m.changes.forEach { (id, v) -> byId[id]?.let { out.putAll(it.prefs(v)) } }
        }
        return out
    }

    fun clock(min: Int): String {
        val h = min / 60 % 24
        val h12 = if (h % 12 == 0) 12 else h % 12
        return "$h12:${(min % 60).toString().padStart(2, '0')} ${if (h < 12) "AM" else "PM"}"
    }
}

fun canLocate(c: Context) =
    ContextCompat.checkSelfPermission(c, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

fun canLocateAlways(c: Context) =
    ContextCompat.checkSelfPermission(c, Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED

/** The phone's best way to find itself. */
fun locationProvider(lm: LocationManager): String =
    if (Build.VERSION.SDK_INT >= 31 && lm.hasProvider(LocationManager.FUSED_PROVIDER)) LocationManager.FUSED_PROVIDER
    else LocationManager.NETWORK_PROVIDER

/** Watches for modes to start and end while the island is running. */
class ModeEngine(private val ctx: Context, private val app: () -> String, private val changed: (started: List<Mode>) -> Unit) {
    private var modes = Modes.load(ctx)
    private var here: Location? = null
    private var askedAt = 0L

    var active: List<Mode> = emptyList()
        private set

    /** What the current overrides were built from, so an edited mode takes hold at once. */
    private var applied: Map<String, Any> = emptyMap()
    private var appliedMix: Mix? = null

    fun reload() {
        modes = Modes.load(ctx)
        check()
    }

    fun check() {
        val on = modes.filter { it.on }
        if (on.any { it.trigger == "place" && it.lat != null }) locate()
        val t = LocalDateTime.now()
        val fits = on.filter { m ->
            when (m.trigger) {
                "time" -> Modes.timeFits(m.from, m.to, m.days, t.dayOfWeek.value, t.hour * 60 + t.minute)
                "place" -> near(m)
                else -> app() in m.apps
            }
        }
        val started = fits.filter { f -> active.none { it.id == f.id } }
        val over = Modes.overrides(fits)
        val mix = fits.firstNotNullOfOrNull { it.changes["mix"] }?.let { id -> Mixes.load(ctx).firstOrNull { it.id == id } }
        active = fits
        if (over == applied && mix == appliedMix) {
            if (started.isNotEmpty()) changed(started)
            return
        }
        applied = over
        appliedMix = mix
        Prefs.overrides = over
        Prefs.overrideMix = mix
        changed(started)
    }

    fun stop() {
        Prefs.overrides = emptyMap()
        Prefs.overrideMix = null
    }

    private fun near(m: Mode): Boolean {
        val lat = m.lat ?: return false
        val lon = m.lon ?: return false
        val loc = here ?: return false
        val out = FloatArray(1)
        Location.distanceBetween(lat, lon, loc.latitude, loc.longitude, out)
        // A bit of slack once you're in, so it doesn't flicker at the edge.
        val slack = if (active.any { it.id == m.id }) m.radius * 0.25f + 60f else 0f
        return out[0] <= m.radius + slack
    }

    /** Looks up where the phone is, at most every four minutes and only with the screen on. */
    private fun locate() {
        val t = SystemClock.elapsedRealtime()
        if (askedAt != 0L && t - askedAt < 240_000L) return
        if (!canLocate(ctx) || ctx.getSystemService(PowerManager::class.java)?.isInteractive == false) return
        askedAt = t
        try {
            val lm = ctx.getSystemService(LocationManager::class.java) ?: return
            val how = locationProvider(lm)
            if (here == null) here = lm.getLastKnownLocation(how)?.takeIf { t - it.elapsedRealtimeNanos / 1_000_000L < 900_000L }
            lm.getCurrentLocation(how, null, ctx.mainExecutor) { loc ->
                if (loc != null) {
                    here = loc
                    check()
                }
            }
        } catch (_: Exception) {
        }
    }

    /** The screen came on: you may have moved. */
    fun wake() {
        if (SystemClock.elapsedRealtime() - askedAt > 60_000L) askedAt = 0L
        check()
    }
}
