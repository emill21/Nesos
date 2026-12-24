package com.emill21.nesos

import android.content.Context
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Small helper for the free web services Nesos uses (weather, lyrics and its own updates). No accounts, no keys. */
object Net {
    fun getJson(url: String): JSONObject? = try {
        getText(url)?.let { JSONObject(it) }
    } catch (_: Exception) {
        null
    }

    fun getText(url: String): String? {
        var conn: HttpURLConnection? = null
        return try {
            conn = URL(url).openConnection() as HttpURLConnection
            conn.connectTimeout = 6000
            conn.readTimeout = 8000
            conn.setRequestProperty("User-Agent", "Nesos/1.8 (Android island app)")
            if (conn.responseCode !in 200..299) return null
            conn.inputStream.bufferedReader().use { it.readText() }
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
    val words: String = "",
    val feels: Int = temp,
    val humidity: Int = -1,
    /** Already with its unit, like "8 mph". */
    val wind: String = "",
    val place: String = "",
    val hours: List<WeatherHour> = emptyList(),
    val days: List<WeatherDay> = emptyList(),
)

class WeatherHour(val label: String, val temp: Int, val icon: String, val rain: Int)
class WeatherDay(val label: String, val low: Int, val high: Int, val icon: String, val rain: Int)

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

    fun wordsFor(code: Int): String = when (code) {
        0 -> "Clear"
        1 -> "Mostly clear"
        2 -> "Partly cloudy"
        3 -> "Cloudy"
        45, 48 -> "Fog"
        in 51..57 -> "Drizzle"
        in 61..67 -> "Rain"
        in 71..77 -> "Snow"
        in 80..82 -> "Showers"
        85, 86 -> "Snow showers"
        in 95..99 -> "Thunderstorm"
        else -> ""
    }

    /** "2026-12-24T13:00" → "1 PM". */
    fun hourLabel(iso: String): String {
        val h = iso.substringAfter('T', "").substringBefore(':').toIntOrNull() ?: return ""
        return "${if (h % 12 == 0) 12 else h % 12} ${if (h < 12) "AM" else "PM"}"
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
            "&current=temperature_2m,weather_code,is_day,precipitation,apparent_temperature,relative_humidity_2m,wind_speed_10m" +
            "&hourly=temperature_2m,weather_code,is_day,precipitation_probability&forecast_hours=13" +
            "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max&forecast_days=6" +
            "&minutely_15=precipitation&forecast_minutely_15=9&timezone=auto" +
            (if (f) "&temperature_unit=fahrenheit&wind_speed_unit=mph" else "")
        return read(Net.getJson(url) ?: return null, f, Prefs.str(ctx, Prefs.WEATHER_PLACE))
    }

    /** Turns Open-Meteo's answer into what the island shows. */
    fun read(j: JSONObject, f: Boolean, place: String): WeatherNow? {
        val cur = j.optJSONObject("current") ?: return null
        // No temperature means a broken answer; showing 0° would be worse than keeping the old one.
        val t = cur.optDouble("temperature_2m", Double.NaN)
        if (t.isNaN()) return null
        val temp = Math.round(t).toInt()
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
        val hours = j.optJSONObject("hourly")?.let { h ->
            val at = h.optJSONArray("time")
            val ts = h.optJSONArray("temperature_2m")
            if (at == null || ts == null) null
            // The first hour is the one we're in, which the top of the card already covers.
            else (1 until at.length()).mapNotNull { i ->
                val v = ts.optDouble(i, Double.NaN)
                if (v.isNaN()) null
                else WeatherHour(
                    hourLabel(at.optString(i)), Math.round(v).toInt(),
                    iconFor(h.optJSONArray("weather_code")?.optInt(i, 3) ?: 3, (h.optJSONArray("is_day")?.optInt(i, 1) ?: 1) == 1),
                    h.optJSONArray("precipitation_probability")?.optInt(i, 0) ?: 0,
                )
            }
        } ?: emptyList()
        val days = j.optJSONObject("daily")?.let { d ->
            val at = d.optJSONArray("time")
            val hi = d.optJSONArray("temperature_2m_max")
            val lo = d.optJSONArray("temperature_2m_min")
            if (at == null || hi == null || lo == null) null
            else (0 until at.length()).mapNotNull { i ->
                val a = lo.optDouble(i, Double.NaN)
                val b = hi.optDouble(i, Double.NaN)
                val name = if (i == 0) "Today" else try {
                    java.time.LocalDate.parse(at.optString(i)).dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.US)
                } catch (_: Exception) {
                    ""
                }
                if (a.isNaN() || b.isNaN()) null
                else WeatherDay(
                    name, Math.round(a).toInt(), Math.round(b).toInt(), iconFor(d.optJSONArray("weather_code")?.optInt(i, 3) ?: 3, true),
                    d.optJSONArray("precipitation_probability_max")?.optInt(i, 0) ?: 0,
                )
            }
        } ?: emptyList()
        val feels = cur.optDouble("apparent_temperature", t)
        val wind = cur.optDouble("wind_speed_10m", Double.NaN)
        return WeatherNow(
            temp, "°", iconFor(code, day), rainIn, nowRain, System.currentTimeMillis(),
            words = wordsFor(code), feels = Math.round(feels).toInt(), humidity = cur.optInt("relative_humidity_2m", -1),
            wind = if (wind.isNaN()) "" else "${Math.round(wind)} ${if (f) "mph" else "km/h"}", place = place, hours = hours, days = days,
        )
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

