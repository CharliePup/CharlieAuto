package app.layby.core

/** The break timer (5.0): a length the user picks, and what fits in it. Pure, so it is tested. */
object BreakTimer {
    val CHOICES = listOf(10, 20, 30, 45)
    const val EXTEND = 5

    fun remainingMs(endsAt: Long, now: Long) = if (endsAt <= 0) 0L else (endsAt - now).coerceAtLeast(0)
    fun running(endsAt: Long, now: Long) = endsAt > now
    fun extend(endsAt: Long, now: Long, minutes: Int = EXTEND) = maxOf(endsAt, now) + minutes * 60_000L

    /** Something to listen to, with how much of it is left. */
    data class Fit(val id: String, val title: String, val minutesLeft: Int)

    /**
     * What fits the time left: at least 3 minutes long, no longer than the break (a minute of slack), longest first,
     * so the break is filled rather than cut short.
     */
    fun fits(items: List<Fit>, remainingMin: Int, max: Int = 3): List<Fit> =
        items.filter { it.minutesLeft in 3..(remainingMin + 1) }.distinctBy { it.id }.sortedByDescending { it.minutesLeft }.take(max)

    /** "12:05" for the big timer. */
    fun clock(ms: Long): String { val s = (ms + 999) / 1000; return "%d:%02d".format(s / 60, s % 60) }
}
