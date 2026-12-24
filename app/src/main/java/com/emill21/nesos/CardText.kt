package com.emill21.nesos

/** Picks the useful parts out of a directions notification. */
object NavText {
    class Info(val left: String?, val distance: String?, val arrival: String?)

    private val clock = Regex("""\b(\d{1,2}:\d{2}(?:\s?[ap]\.?m\.?)?)(?![\d:])""", RegexOption.IGNORE_CASE)
    // On its own, "800 m" is meters; after hours, "5h 20m" is minutes.
    private val time = Regex("""^(?:(?:\d+\s*(?:d|days?)\s*)?\d+\s*(?:h|hrs?|hours?)(?:\s*\d+\s*(?:min|mins|minutes?|m))?|\d+\s*(?:d|days?)|\d+\s*(?:min|mins|minutes?))$""", RegexOption.IGNORE_CASE)
    private val dist = Regex("""^\d+(?:[.,]\d+)?\s*(?:mi|miles?|km|kilometers?|ft|feet|yd|yards?|m|meters?|metres?)$""", RegexOption.IGNORE_CASE)

    /** [text] is like "12 min · 3.4 mi · 1:05 PM ETA", in any order. */
    fun parse(text: String): Info {
        var left: String? = null
        var distance: String? = null
        var arrival: String? = null
        for (raw in text.split('·', '•', '|', '\n', '–')) {
            val p = raw.trim().trim('(', ')').trim()
            if (p.isEmpty()) continue
            val c = clock.find(p)
            when {
                c != null -> if (arrival == null) arrival = c.groupValues[1]
                left == null && p.any { it.isDigit() } && time.matches(p) -> left = p
                distance == null && dist.matches(p) -> distance = p
            }
        }
        return Info(left, distance, arrival)
    }
}
