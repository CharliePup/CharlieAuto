package app.layby.core

/**
 * Full-screen video on big car screens (5.0). Layby's pages stay clear of everything Android Auto draws (a side panel,
 * its bar along the bottom), but a full-screen video doesn't have to: a thin band of Android Auto's buttons can go over
 * the picture, like over a phone app's video, and the picture uses the whole screen, centred. What stays clear: a real
 * side panel (a fifth of the width or more), Android Auto's own rail (about 96 dp), a band bigger than a button
 * strip, and the margins the user set by hand. Pure, so the screen-size tests check the same sums.
 */
object VideoArea {
    /** Android Auto's rail (the column or bar with its buttons and the clock) is 96 dp; bands this thick are kept. */
    const val RAIL_DP = 96
    /** A button band is at most this share of the width (at the side) or of the height (above or below). */
    const val SIDE_BAND = 0.15f
    const val EDGE_BAND = 0.20f

    /** Insets [left, top, right, bottom] in px for a full-screen video, from the page's [padding] and the user's [user] margins (px). */
    fun insets(w: Int, h: Int, density: Float, padding: IntArray, user: IntArray): IntArray {
        if (w <= 0 || h <= 0) return padding.copyOf()
        val rail = (RAIL_DP - 4) * density // a few dp of slack for rounding at the car's dpi
        fun keep(i: Int, band: Float): Int {
            val fromCar = (padding[i] - user[i]).coerceAtLeast(0)
            val thin = fromCar <= band && fromCar < rail
            return user[i] + if (thin) 0 else fromCar
        }
        return intArrayOf(keep(0, w * SIDE_BAND), keep(1, h * EDGE_BAND), keep(2, w * SIDE_BAND), keep(3, h * EDGE_BAND))
    }
}
