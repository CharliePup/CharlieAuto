package app.layby.core

/**
 * 5.0: the three screens while driving — the music bar ("music"), the cockpit's drive view ("cockpit") and the
 * calm clock ("clock"). Also the clock screen's choices: clock style, the small pieces shown, background.
 * Pure logic, written for Layby (MIT).
 */
object DriveModes {
    const val PREF = "drive_mode"
    /** "home" = Layby's own home (the tiles), also while driving: everything that isn't for driving stays locked there. */
    val MODES = listOf("home", "music", "cockpit", "clock")

    /** The modes this phone offers: the cockpit only when its section is on. */
    fun modes(cockpit: Boolean) = if (cockpit) MODES else MODES - "cockpit"
    fun valid(m: String?, cockpit: Boolean) = m?.takeIf { it in modes(cockpit) } ?: "music"
    fun next(m: String, cockpit: Boolean): String { val l = modes(cockpit); val i = l.indexOf(m); return l[(i + 1) % l.size] }

    // ---- the clock screen ----
    const val STYLE = "clock_style"
    val STYLES = listOf("thin", "bold", "mono", "serif")
    fun style(s: String?) = s?.takeIf { it in STYLES } ?: STYLES[0]

    /** The pieces under the clock, in the order they show. "battery" only does anything on cars that charge;
     *  "stops" (fuel and service areas ahead, Italy) asks Layby's server while driving, so it starts off. */
    val WIDGETS = listOf("date", "weather", "stops", "nav", "music", "battery")
    val DEFAULT_ON = setOf("date", "weather", "nav", "music", "battery")
    fun widgetKey(w: String) = "clock_w_$w"

    const val BG = "clock_bg"
    val BGS = listOf("animated", "color", "photo")
    fun bg(b: String?, hasPhoto: Boolean): String = when {
        b == "photo" && !hasPhoto -> "animated"
        b in BGS -> b!!
        else -> BGS[0]
    }
    const val COLOR = "clock_color"
    /** Calm flat colours: night blue, slate, deep green, plum, warm brown, black. */
    val COLORS = listOf(0xFF0E1A2E.toInt(), 0xFF1F2933.toInt(), 0xFF0F2A22.toInt(), 0xFF2A1630.toInt(), 0xFF2B1D14.toInt(), 0xFF000000.toInt())
    const val PHOTO = "clock_photo"

    /** A minimal weather picture for a WMO weather code (Open-Meteo). */
    enum class Sky { CLEAR, PARTLY, CLOUD, FOG, RAIN, SNOW, STORM }
    fun sky(code: Int): Sky = when (code) {
        0 -> Sky.CLEAR
        1, 2 -> Sky.PARTLY
        3 -> Sky.CLOUD
        45, 48 -> Sky.FOG
        in 51..67, in 80..82 -> Sky.RAIN
        in 71..77, 85, 86 -> Sky.SNOW
        in 95..99 -> Sky.STORM
        else -> Sky.CLOUD
    }
}
