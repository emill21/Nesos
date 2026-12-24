package com.emill21.nesos

import kotlin.math.max
import kotlin.math.roundToInt

/** Reads sizes, speeds and time left out of a progress notification's words. */
object ProgressText {
    private const val NUM = """(\d+(?:[.,]\d+)*)"""
    private const val UNIT = """([kmgt]i?b|bytes|b)\b"""
    private val pair = Regex("""$NUM\s*(?:$UNIT)?\s*(?:/|\bof\b|\bout of\b)\s*$NUM\s*$UNIT(?!\s*/\s*s|ps)""", RegexOption.IGNORE_CASE)
    private val ofTotal = Regex("""%\s*(?:/|\bof\b)\s*$NUM\s*$UNIT""", RegexOption.IGNORE_CASE)
    private val rate = Regex("""$NUM\s*([kmgt]i?b|b)(?:\s*/\s*s|ps)""", RegexOption.IGNORE_CASE)
    private val left = Regex(
        """(?:(\d+)\s*(?:h|hrs?|hours?)\s*(?:and\s*)?)?(?:(\d+)\s*(?:m|mins?|minutes?)\s*(?:and\s*)?)?(?:(\d+)\s*(?:s|secs?|seconds?)\s*)?(?:left|remaining)\b""",
        RegexOption.IGNORE_CASE,
    )

    /** "1,234" is a thousand and more; "12,5" is twelve and a half. */
    private fun number(s: String): Double? {
        val t = when {
            ',' in s && '.' in s -> if (s.lastIndexOf(',') > s.lastIndexOf('.')) s.replace(".", "").replace(',', '.') else s.replace(",", "")
            ',' in s -> if (Regex("""\d{1,3}(,\d{3})+""").matches(s)) s.replace(",", "") else s.replace(',', '.')
            else -> s
        }
        return t.toDoubleOrNull()
    }

    private fun scale(unit: String): Double = when (unit.lowercase().first()) {
        'k' -> 1e3
        'm' -> 1e6
        'g' -> 1e9
        't' -> 1e12
        else -> 1.0
    }

    /** Bytes finished (null if not said) and in total. */
    fun sizes(text: String): Pair<Double?, Double>? {
        // "45% of 80 MB" gives only the total.
        ofTotal.find(text)?.let { m ->
            val total = (number(m.groupValues[1]) ?: return null) * scale(m.groupValues[2])
            return if (total > 0) null to total else null
        }
        val m = pair.find(text) ?: return null
        val unit = m.groupValues[4]
        val done = (number(m.groupValues[1]) ?: return null) * scale(m.groupValues[2].ifEmpty { unit })
        val total = (number(m.groupValues[3]) ?: return null) * scale(unit)
        return if (total > 0 && done <= total * 1.01) done to total else null
    }

    /** Bytes a second, if the app says. */
    fun speed(text: String): Double? = rate.find(text)?.let { m -> number(m.groupValues[1])?.times(scale(m.groupValues[2])) }

    /** Milliseconds left, if the app says. */
    fun timeLeft(text: String): Long? = left.findAll(text).firstNotNullOfOrNull { m ->
        val (h, min, s) = m.destructured
        if (h.isEmpty() && min.isEmpty() && s.isEmpty()) null
        else ((h.toLongOrNull() ?: 0) * 3600 + (min.toLongOrNull() ?: 0) * 60 + (s.toLongOrNull() ?: 0)) * 1000
    }

    fun size(bytes: Double): String = when {
        bytes >= 1e9 -> "%.2f GB".format(bytes / 1e9)
        bytes >= 1e8 -> "%.0f MB".format(bytes / 1e6)
        bytes >= 1e6 -> "%.1f MB".format(bytes / 1e6)
        bytes >= 1e3 -> "%.0f KB".format(bytes / 1e3)
        else -> "${max(0.0, bytes).roundToInt()} B"
    }

    fun duration(ms: Long): String {
        val s = (ms + 500) / 1000
        return when {
            s < 1 -> "Almost done"
            s < 60 -> "$s sec"
            s < 3600 -> if (s < 600 && s % 60 >= 5) "${s / 60}m ${s % 60}s" else "${(s + 30) / 60} min"
            s < 86_400 -> "${s / 3600}h ${s % 3600 / 60}m"
            else -> "Over a day"
        }
    }
}

/**
 * Follows one download from the moment it appears, so its card has a history to show the first
 * time it's opened: how fast it's going, how long is left, and the phone's traffic each second.
 */
class DownloadTrack {
    private class Point(val at: Long, val frac: Double)

    private val points = ArrayDeque<Point>()
    private var title = ""

    /** Total size in bytes, or 0 if the app doesn't say. */
    var total = 0.0
        private set
    private var said: Double? = null
    private var saidSpeed: Double? = null
    private var saidLeft: Long? = null
    private var saidLeftAt = 0L
    var paused = false
        private set
    var upload = false
        private set

    /** Whole-phone bytes a second, one entry per second, newest last. */
    val down = ArrayDeque<Float>()
    val up = ArrayDeque<Float>()
    var netAt = 0L
        private set
    private var lastRx = -1L
    private var lastTx = -1L

    /** False if the app never says how far along it is. */
    private var measured = false

    /** How much is done, 0 to 1. */
    var frac = 0.0
        private set

    fun update(l: LiveActivity, now: Long) {
        val sizes = ProgressText.sizes(l.detail)
        val f = when {
            sizes?.first != null -> sizes.first!! / sizes.second
            l.progressMax > 0 && !l.indeterminate -> l.progress.toDouble() / l.progressMax
            else -> 0.0
        }.coerceIn(0.0, 1.0)
        // A new file, or a new stage (Play Store goes from downloading to installing): start over.
        if (l.title != title || f < frac - 0.02) points.clear()
        title = l.title
        frac = f
        measured = sizes?.first != null || l.progressMax > 0 && !l.indeterminate
        total = sizes?.second ?: 0.0
        said = sizes?.first
        saidSpeed = ProgressText.speed(l.detail)
        val t = ProgressText.timeLeft(l.detail)
        if (t != saidLeft) saidLeftAt = now
        saidLeft = t
        val words = (l.title + " " + l.detail).lowercase()
        val wasPaused = paused
        paused = "paused" in l.detail.lowercase() || l.actions.any { it.title.trim().lowercase() == "resume" }
        upload = "upload" in words || "sending" in words
        // Time spent paused shouldn't count as slow.
        if (wasPaused && !paused) points.clear()
        if (points.isEmpty() || f > points.last().frac) points.addLast(Point(now, f))
        while (points.size > 2 && now - points[1].at > WINDOW) points.removeFirst()
    }

    /** Called once a second with the phone's running totals. */
    fun traffic(rx: Long, tx: Long, now: Long) {
        val gone = now - netAt
        if (rx >= 0 && tx >= 0) {
            if (lastRx >= 0 && gone in 300..5000 && rx >= lastRx && tx >= lastTx) {
                down.addLast((rx - lastRx) * 1000f / gone)
                up.addLast((tx - lastTx) * 1000f / gone)
                while (down.size > SECONDS) down.removeFirst()
                while (up.size > SECONDS) up.removeFirst()
            }
            lastRx = rx
            lastTx = tx
            netAt = now
        }
    }

    /** Share of the whole job finished per second, or null if it's too soon to tell. */
    private fun pace(now: Long): Double? {
        if (points.size < 2) return null
        val a = points.first()
        val b = points.last()
        val span = b.at - a.at
        if (span < 1500) return null
        // Between updates nothing has gone wrong yet. Only a long silence counts as slowing down.
        val step = span / (points.size - 1)
        val quiet = now - b.at
        val time = if (quiet > step * 3 + 2000) span + quiet else span
        return (b.frac - a.frac) * 1000.0 / time
    }

    /** Nothing has moved for a while. */
    fun stalled(now: Long) = measured && !paused && points.isNotEmpty() && frac < 1.0 && now - points.last().at > 25_000L

    /** Bytes a second for this file. Null if there's no way to know. */
    fun speed(now: Long): Double? = when {
        paused || stalled(now) -> 0.0
        saidSpeed != null -> saidSpeed
        total > 0 -> pace(now)?.times(total)
        else -> null
    }

    /** The phone's speed over the last few seconds, for apps that never say how big the file is. */
    fun phoneSpeed(): Double? {
        val list = if (upload) up else down
        return if (list.isEmpty()) null else list.takeLast(4).average()
    }

    /** Milliseconds left, or null if it's too soon to tell. */
    fun left(now: Long): Long? {
        if (paused || stalled(now)) return null
        val p = pace(now)
        val from = points.lastOrNull()
        if (p != null && p > 0 && from != null) {
            // Counts down smoothly between updates.
            return max(0L, ((1 - frac) / p * 1000).toLong() - (now - from.at))
        }
        return saidLeft?.let { max(0L, it - (now - saidLeftAt)) }
    }

    /** "42.0 of 100 MB", or null if the size isn't known. */
    fun amount(): String? {
        if (total <= 0) return null
        val done = ProgressText.size(said ?: (frac * total))
        val all = ProgressText.size(total)
        return if (done.substringAfter(' ') == all.substringAfter(' ')) "${done.substringBefore(' ')} / $all" else "$done / $all"
    }

    companion object {
        const val SECONDS = 45
        private const val WINDOW = 20_000L
    }
}
