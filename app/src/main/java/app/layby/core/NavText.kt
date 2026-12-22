package app.layby.core

/**
 * 5.0: reads the lines of a navigation app's notification (Google Maps, Waze…) into the pieces the car screen shows:
 * distance to the next turn, the instruction, time and distance left, arrival time. The apps word these lines
 * differently by language and version, so this looks for the shapes (a distance, a duration, a clock time) rather
 * than for fixed words. Pure logic, written for Layby (MIT).
 */
object NavText {
    data class Trip(
        val nextDistance: String?, // "250 m"
        val instruction: String?,  // "Turn left onto Via Roma"
        val timeLeft: String?,     // "18 min"
        val distanceLeft: String?, // "12 km"
        val arrival: String?,      // "19:30"
    ) { val hasTrip get() = timeLeft != null || distanceLeft != null || arrival != null }

    private val DIST = Regex("""(?<![\w.,])(\d+(?:[.,]\d+)?)\s?(km|m|mi|ft|yd)(?![\w])""", RegexOption.IGNORE_CASE)
    private val DUR = Regex("""(?<![\w.,])(?:(\d+)\s?(?:h|hr|hrs|hour|hours|ora|ore|std|Std\.?|godz\.?|sa|saat)\s?)?(\d+)\s?(?:min|mins|minutes|minuti|Min\.?|dk|dakika)(?![\w])""", RegexOption.IGNORE_CASE)
    private val HOURS = Regex("""(?<![\w.,])(\d+)\s?(?:h|hr|hrs|hour|hours|ora|ore|std|godz|sa|saat)(?![\w])""", RegexOption.IGNORE_CASE)
    private val CLOCK = Regex("""(?<![\d:])([01]?\d|2[0-3])[:.]([0-5]\d)(?:\s?([AaPp]\.?[Mm]\.?))?(?![\d:])""")

    /** [lines]: title, text, sub-text, info text and any extra lines, in that order; blanks are skipped. */
    fun parse(lines: List<String?>): Trip {
        val ls = lines.mapNotNull { it?.trim()?.takeIf { s -> s.isNotEmpty() } }
        var next: String? = null; var instr: String? = null
        var tLeft: String? = null; var dLeft: String? = null; var eta: String? = null
        for (l in ls) {
            val dur = DUR.find(l) ?: HOURS.find(l)
            val clock = CLOCK.find(l)
            val dists = DIST.findAll(l).toList()
            if (dur != null || (clock != null && dists.isNotEmpty() && l.length < 60) || (clock != null && tLeft == null && l.length < 30 && next != null)) {
                // A trip line: "18 min · 12 km · 19:30", "Arrival 19:30", "12 km · 18 min".
                if (tLeft == null && dur != null) tLeft = dur.value.trim()
                if (dLeft == null && dists.isNotEmpty()) dLeft = dists.last().value.trim()
                if (eta == null && clock != null) eta = clock.value.trim()
                continue
            }
            if (next == null && dists.isNotEmpty()) {
                val d = dists.first()
                next = d.value.trim()
                val rest = l.removeRange(d.range).replace(Regex("\\s+"), " ").trim(' ', '·', '-', '–', ',', ':')
                if (instr == null && rest.length > 2) instr = rest
                continue
            }
            if (instr == null && l.length > 2) instr = l
        }
        return Trip(next, instr, tLeft, dLeft, eta)
    }
}
