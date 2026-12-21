package app.layby.core

/** Where the car is, as far as Layby can tell. One place answers this for every car screen (5.0). */
enum class ParkState { DISCONNECTED, UNKNOWN, DRIVING, PARKED }

/**
 * The parked / driving rule, as a pure function so it can be tested without a car.
 * Same rule as 4.x (Matteo, 21 Dec 2026: "come oggi"): the car's own speed first, the phone's GPS only for a car
 * that doesn't share its speed, and the last state kept while the readings are in between.
 */
object CarSafety {
    /** Speeds in m/s; null = no fresh reading. */
    data class Reading(val carSpeed: Float?, val gpsSpeed: Float?, val carSharesSpeed: Boolean, val gpsWarmingUp: Boolean)
    data class Verdict(val driving: Boolean, val speedUnknown: Boolean)

    const val CAR_MOVING = 2.0f      // ~7 km/h
    const val GPS_MOVING = 2.5f      // ~9 km/h (GPS is noisier)
    const val CAR_STOPPED = 0.3f
    const val GPS_AGREES_STOPPED = 1.0f
    const val GPS_STOPPED = 0.5f

    fun evaluate(r: Reading, wasDriving: Boolean): Verdict {
        // Reversing gives a negative speed: only how fast counts, not which way.
        val car = r.carSpeed?.let { kotlin.math.abs(it) }
        val gps = r.gpsSpeed
        val moving = (car != null && car > CAR_MOVING) || (gps != null && gps > GPS_MOVING)
        val stopped = when {
            car != null -> car < CAR_STOPPED && (gps == null || gps < GPS_AGREES_STOPPED) // the car says stopped, GPS doesn't disagree
            else -> gps != null && gps < GPS_STOPPED && !r.carSharesSpeed                  // GPS only for cars that don't share speed
        }
        val driving = if (moving) true else if (stopped) false else wasDriving             // otherwise: keep the last state
        // Unknown whenever there is no fresh speed at all: a car that never shares it and no GPS reading.
        val unknown = !r.carSharesSpeed && gps == null && !r.gpsWarmingUp
        return Verdict(driving, unknown)
    }

    fun state(connected: Boolean, driving: Boolean, speedUnknown: Boolean): ParkState = when {
        !connected -> ParkState.DISCONNECTED
        driving -> ParkState.DRIVING
        speedUnknown -> ParkState.UNKNOWN
        else -> ParkState.PARKED
    }
}
