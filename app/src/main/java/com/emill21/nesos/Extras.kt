package com.emill21.nesos

import android.content.Context
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Small helper for the two free web services Nesos uses (weather and lyrics). No accounts, no keys. */
object Net {
    fun getJson(url: String): JSONObject? {
        var conn: HttpURLConnection? = null
        return try {
            conn = URL(url).openConnection() as HttpURLConnection
            conn.connectTimeout = 6000
            conn.readTimeout = 8000
            conn.setRequestProperty("User-Agent", "Nesos/1.8 (Android island app)")
            if (conn.responseCode !in 200..299) return null
            val text = conn.inputStream.bufferedReader().use { it.readText() }
            JSONObject(text)
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")
}

// ---------------------------------------------------------------- Weather

data class WeatherNow(
    val temp: Int,
    val unit: String,
    /** sun | moon | cloud | rain | snow | storm | fog */
    val icon: String,
    /** Minutes until rain starts, or -1 if none is coming in the next two hours. */
    val rainInMin: Int,
    val raining: Boolean,
    val fetchedAt: Long,
)

object Weather {
    fun iconFor(code: Int, day: Boolean): String = when (code) {
        0, 1 -> if (day) "sun" else "moon"
        2, 3 -> "cloud"
        45, 48 -> "fog"
        in 51..67, in 80..82 -> "rain"
        in 71..77, 85, 86 -> "snow"
        in 95..99 -> "storm"
        else -> "cloud"
    }

    /** Looks a place name up and returns (lat, lon, display name). */
    fun findPlace(name: String): Triple<Double, Double, String>? {
        val j = Net.getJson("https://geocoding-api.open-meteo.com/v1/search?count=1&name=" + Net.enc(name)) ?: return null
        val r = j.optJSONArray("results")?.optJSONObject(0) ?: return null
        val label = listOf(r.optString("name"), r.optString("admin1")).filter { it.isNotBlank() }.joinToString(", ")
        return Triple(r.getDouble("latitude"), r.getDouble("longitude"), label)
    }

    fun fetch(ctx: Context): WeatherNow? {
        val lat = Prefs.str(ctx, Prefs.WEATHER_LAT).toDoubleOrNull() ?: return null
        val lon = Prefs.str(ctx, Prefs.WEATHER_LON).toDoubleOrNull() ?: return null
        val f = Prefs.str(ctx, Prefs.TEMP_UNIT) != "c"
        val url = "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
            "&current=temperature_2m,weather_code,is_day,precipitation" +
            "&minutely_15=precipitation&forecast_minutely_15=9&timezone=auto" +
            (if (f) "&temperature_unit=fahrenheit" else "")
        val j = Net.getJson(url) ?: return null
        val cur = j.optJSONObject("current") ?: return null
        val temp = Math.round(cur.optDouble("temperature_2m", Double.NaN)).toInt()
        val code = cur.optInt("weather_code", 3)
        val day = cur.optInt("is_day", 1) == 1
        val nowRain = cur.optDouble("precipitation", 0.0) >= 0.1
        var rainIn = -1
        val precip = j.optJSONObject("minutely_15")?.optJSONArray("precipitation")
        if (precip != null && !nowRain) {
            for (i in 1 until precip.length()) {
                if (precip.optDouble(i, 0.0) >= 0.1) {
                    rainIn = i * 15
                    break
                }
            }
        }
        return WeatherNow(temp, if (f) "°" else "°", iconFor(code, day), rainIn, nowRain, System.currentTimeMillis())
    }
}

// ---------------------------------------------------------------- Lyrics

data class LyricLine(val timeMs: Long, val text: String)

/** Synced lyrics from LRCLIB (a free, open lyrics library), cached per song. */
object Lyrics {
    private val cache = HashMap<String, List<LyricLine>>()
    private val missing = HashSet<String>()
    private val loading = HashSet<String>()
    private val pool = java.util.concurrent.Executors.newSingleThreadExecutor()

    private fun key(title: String, artist: String) = "$title\u0000$artist".lowercase()

    /** Lyrics if we have them; otherwise starts a lookup and returns null. [onReady] runs on the main thread. */
    fun get(title: String, artist: String, durationMs: Long, onReady: () -> Unit): List<LyricLine>? {
        val k = key(title, artist)
        cache[k]?.let { return it }
        if (k in missing || k in loading || title.isBlank()) return null
        loading.add(k)
        val main = android.os.Handler(android.os.Looper.getMainLooper())
        pool.execute {
            val lines = lookup(title, artist, durationMs)
            main.post {
                loading.remove(k)
                if (lines.isNullOrEmpty()) missing.add(k) else cache[k] = lines
                onReady()
            }
        }
        return null
    }

    fun isMissing(title: String, artist: String) = key(title, artist) in missing

    private fun lookup(title: String, artist: String, durationMs: Long): List<LyricLine>? {
        val secs = if (durationMs > 0) "&duration=" + (durationMs / 1000) else ""
        val direct = Net.getJson(
            "https://lrclib.net/api/get?track_name=" + Net.enc(title) + "&artist_name=" + Net.enc(artist) + secs
        )
        direct?.optString("syncedLyrics")?.takeIf { it.isNotBlank() && it != "null" }?.let { return parse(it) }
        return null
    }

    fun parse(lrc: String): List<LyricLine> {
        val out = ArrayList<LyricLine>()
        val tag = Regex("""\[(\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?]""")
        for (raw in lrc.lines()) {
            val tags = tag.findAll(raw).toList()
            if (tags.isEmpty()) continue
            val text = raw.substring(tags.last().range.last + 1).trim()
            for (m in tags) {
                val min = m.groupValues[1].toLong()
                val sec = m.groupValues[2].toLong()
                val frac = m.groupValues[3]
                val ms = when (frac.length) {
                    1 -> frac.toLong() * 100
                    2 -> frac.toLong() * 10
                    3 -> frac.toLong()
                    else -> 0L
                }
                out.add(LyricLine(min * 60_000 + sec * 1000 + ms, text))
            }
        }
        return out.sortedBy { it.timeMs }
    }
}

// ---------------------------------------------------------------- Brightness

/**
 * Android's brightness slider isn't linear: it uses a curve so each step looks even
 * to your eye. These are the same formulas, so Nesos's slider matches the system one.
 */
object Bright {
    private const val R = 0.5f
    private const val A = 0.17883277f
    private const val B = 0.28466892f
    private const val C = 0.55991073f

    /** 0..255 setting value -> 0..1 slider position. */
    fun linearToPerceived(linear: Int): Float {
        val n = (linear.coerceIn(1, 255) - 1) / 254f * 12f
        val g = if (n <= 1f) kotlin.math.sqrt(n) * R else A * kotlin.math.ln(n - B) + C
        return g.coerceIn(0f, 1f)
    }

    /** 0..1 slider position -> 0..255 setting value. */
    fun perceivedToLinear(p: Float): Int {
        val v = p.coerceIn(0f, 1f)
        val ret = if (v <= R) (v / R) * (v / R) else kotlin.math.exp((v - C) / A) + B
        return (1 + (ret / 12f).coerceIn(0f, 1f) * 254f).toInt().coerceIn(1, 255)
    }
}
