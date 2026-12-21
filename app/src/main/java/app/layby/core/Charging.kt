package app.layby.core

import kotlin.math.ceil

/**
 * EV mode (5.0): turns real battery readings from the car into honest estimates. Nothing here is invented:
 * every number comes from at least two readings the car sent, or from values the user typed in, and anything older
 * than [FRESH_MS] counts as unknown (the screen then hides it instead of showing zero).
 */
object Charging {
    /** A battery level from the car, at a time from SystemClock.elapsedRealtime(). */
    data class Reading(val atMs: Long, val percent: Float)

    const val FRESH_MS = 2 * 60_000L
    /** A rate needs readings at least this far apart, so one rounding step doesn't look like fast charging. */
    const val MIN_SPAN_MS = 2 * 60_000L
    /** The rate looks at the last ten minutes, so it follows the slowdown near the top. */
    const val WINDOW_MS = 10 * 60_000L
    const val TARGET_DEFAULT = 80
    val TARGETS = listOf(80, 90, 100)

    /** Readings of one charging stop; keeps the first level so the energy added can be estimated. */
    class Session {
        private val list = ArrayList<Reading>()
        var start: Reading? = null; private set
        val readings: List<Reading> get() = list

        fun add(atMs: Long, percent: Float) {
            if (percent.isNaN() || percent < 0f || percent > 100f) return
            val last = list.lastOrNull()
            if (last != null && atMs < last.atMs) return
            if (last != null && last.percent == percent && atMs - last.atMs < 30_000) return // same value again
            if (start == null) start = Reading(atMs, percent)
            list.add(Reading(atMs, percent))
            while (list.size > 2 && list[1].atMs < atMs - WINDOW_MS * 2) list.removeAt(0)
        }

        fun clear() { list.clear(); start = null }
        fun latest(now: Long): Reading? = list.lastOrNull()?.takeIf { now - it.atMs <= FRESH_MS }
    }

    /** Percent per minute over the last ten minutes; null when unknown, not charging or too few readings. */
    fun ratePerMin(readings: List<Reading>, now: Long): Float? {
        val last = readings.lastOrNull() ?: return null
        if (now - last.atMs > FRESH_MS) return null
        val first = readings.firstOrNull { it.atMs >= last.atMs - WINDOW_MS } ?: return null
        val span = last.atMs - first.atMs
        if (span < MIN_SPAN_MS) return null
        val rate = (last.percent - first.percent) / (span / 60_000f)
        return rate.takeIf { it > 0.01f }
    }

    /** Whole minutes to [target] at [rate]; 0 once there, null when the rate is unknown. */
    fun minutesTo(percent: Float, target: Int, rate: Float?): Int? {
        if (percent >= target) return 0
        if (rate == null || rate <= 0f) return null
        return ceil((target - percent) / rate).toInt()
    }

    /** Energy added since the stop began, from the battery size the user typed in. */
    fun kwhAdded(start: Float, now: Float, capacityKwh: Float?): Float? {
        if (capacityKwh == null || capacityKwh <= 0f || now <= start) return null
        return (now - start) / 100f * capacityKwh
    }

    fun cost(kwh: Float?, pricePerKwh: Float?): Float? =
        if (kwh == null || pricePerKwh == null || pricePerKwh <= 0f) null else kwh * pricePerKwh

    /** Everything the charging card shows; each field null = hidden. */
    data class Card(val percent: Float?, val rangeKm: Float?, val rate: Float?, val minutesToTarget: Int?, val kwh: Float?, val cost: Float?)

    fun card(s: Session, rangeMeters: Float?, now: Long, target: Int, capacityKwh: Float?, price: Float?): Card {
        val latest = s.latest(now)
        val rate = ratePerMin(s.readings, now)
        val kwh = latest?.let { l -> s.start?.let { kwhAdded(it.percent, l.percent, capacityKwh) } }
        return Card(latest?.percent, if (latest != null) rangeMeters?.div(1000f) else null, rate,
            latest?.let { minutesTo(it.percent, target, rate) }, kwh, cost(kwh, price))
    }

    /** True once per stop: the level crossed the target while charging. */
    fun reached(previous: Float?, now: Float, target: Int) = previous != null && previous < target && now >= target
}
