package app.layby.core

import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 5.0 Clock screen: fuel stations and motorway service areas ahead of the car. The list comes from Layby's server
 * (MIMIT stations, public.fuel_ahead); this keeps the distances live as the car moves and drops the ones it passed.
 * Pure logic, written for Layby (MIT).
 */
object Ahead {
    data class Stop(val title: String, val comune: String, val motorway: Boolean, val price: Double?, val lat: Double, val lon: Double)
    data class Shown(val stop: Stop, val km: Double)

    /** Within this angle of the heading counts as ahead; the server uses 35°, a little more here as the road bends. */
    const val CONE = 50.0
    /** A stop already on screen stays while it's within this angle, so a bend in the road doesn't make it flicker. */
    const val KEEP_CONE = 100.0

    fun km(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = Math::toRadians
        val a = sin(r(lat2 - lat1) / 2).pow(2) + cos(r(lat1)) * cos(r(lat2)) * sin(r(lon2 - lon1) / 2).pow(2)
        return 6371 * 2 * asin(sqrt(a))
    }

    fun bearing(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = Math::toRadians
        val y = sin(r(lon2 - lon1)) * cos(r(lat2))
        val x = cos(r(lat1)) * sin(r(lat2)) - sin(r(lat1)) * cos(r(lat2)) * cos(r(lon2 - lon1))
        return (Math.toDegrees(atan2(y, x)) + 360) % 360
    }

    /** 0…180: how far apart two compass directions are. */
    fun turn(a: Double, b: Double): Double = abs(((a - b) % 360 + 540) % 360 - 180)

    /**
     * The next fuel station and the next motorway service area still ahead, nearest first. [fast] (motorway speed):
     * only service areas, since a station in a town beside the motorway can't be reached without leaving it.
     */
    fun shown(stops: List<Stop>, lat: Double, lon: Double, heading: Double, fast: Boolean = false, onScreen: Set<Stop> = emptySet()): List<Shown> {
        val ahead = stops.map { Shown(it, km(lat, lon, it.lat, it.lon)) }
            .filter { it.km >= 0.2 && turn(bearing(lat, lon, it.stop.lat, it.stop.lon), heading) <= (if (it.stop in onScreen) KEEP_CONE else CONE) && (!fast || it.stop.motorway) }
            .sortedBy { it.km }
        val next = ahead.firstOrNull()
        val services = ahead.firstOrNull { it.stop.motorway }
        return listOfNotNull(next, services?.takeIf { it != next })
    }

    /** Motorway speed with some slack: on above ~90 km/h, off again only below ~70 km/h. */
    fun fast(wasFast: Boolean, speedMs: Float): Boolean = if (wasFast) speedMs > 19.5f else speedMs > 25f

    /** Ask the server again: first time, after 2 km, after a turn of more than 45°, or every 5 minutes. */
    fun refetch(lastLat: Double?, lastLon: Double?, lastHeading: Double?, lastAtMs: Long, lat: Double, lon: Double, heading: Double, nowMs: Long): Boolean {
        if (lastLat == null || lastLon == null || lastHeading == null) return true
        if (nowMs - lastAtMs < 60_000) return false
        return km(lastLat, lastLon, lat, lon) >= 2.0 || turn(lastHeading, heading) > 45 || nowMs - lastAtMs > 5 * 60_000
    }
}
