package app.layby.core

/**
 * What the user drives (5.0 EV mode). Asked in the welcome steps, changed any time in Settings › Your car.
 * Electric and plug-in hybrids get the charging tools; plug-in hybrids and fuel cars get fuel prices.
 */
enum class CarKind(val id: String) {
    UNSET("unset"), ELECTRIC("ev"), PLUG_IN("phev"), FUEL("fuel");

    val charging get() = this == ELECTRIC || this == PLUG_IN
    val fuelPrices get() = this == PLUG_IN || this == FUEL

    companion object {
        const val PREF = "car_kind"
        /** What the car itself reported to Android Auto (EnergyProfile), saved when it connects. */
        const val HINT = "car_kind_hint"
        fun from(id: String?): CarKind = entries.firstOrNull { it.id == id } ?: UNSET

        /**
         * A suggestion from the fuel types the car reports to Android Auto (EnergyProfile). Only a suggestion: the
         * user's own answer always wins, and nothing is suggested when the car reports nothing.
         */
        fun suggest(electric: Boolean, combustion: Boolean): CarKind? = when {
            electric && combustion -> PLUG_IN
            electric -> ELECTRIC
            combustion -> FUEL
            else -> null
        }
    }
}
