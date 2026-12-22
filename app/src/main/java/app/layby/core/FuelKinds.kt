package app.layby.core

import kotlin.math.round

/** Fuel prices (5.0): the standard fuels MIMIT publishes, compared only with the same fuel and the same service. */
object FuelKinds {
    val ALL = listOf("benzina", "gasolio", "gpl", "metano", "gnl")
    const val PREF = "fuel_kind"
    const val SELF = "fuel_self"

    /** Methane and LNG are sold by the kilo, the rest by the litre. */
    fun perKilo(kind: String) = kind == "metano" || kind == "gnl"

    /** The car's own fuel list (EnergyProfile) suggests one; null when it doesn't say. */
    fun fromCar(diesel: Boolean, lpg: Boolean, cng: Boolean, lng: Boolean, petrol: Boolean): String? = when {
        diesel -> "gasolio"
        lpg -> "gpl"   // bi-fuel cars usually fill up with the cheaper gas
        cng -> "metano"
        lng -> "gnl"
        petrol -> "benzina"
        else -> null
    }

    /** About 1 km: the server never gets the exact position. */
    fun coarse(v: Double) = round(v * 100.0) / 100.0

    /** Mostly Italy: MIMIT covers only Italian stations. */
    fun inItaly(lat: Double, lon: Double) = lat in 35.4..47.2 && lon in 6.5..18.6
}
