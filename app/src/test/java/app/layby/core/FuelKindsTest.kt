package app.layby.core

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNull
import assertk.assertions.isTrue
import org.junit.jupiter.api.Test

class FuelKindsTest {
    @Test fun coarsePositionOnly() {
        assertThat(FuelKinds.coarse(42.30871)).isEqualTo(42.31)
        assertThat(FuelKinds.coarse(12.4149)).isEqualTo(12.41)
    }

    @Test fun kindsAndUnits() {
        assertThat(FuelKinds.perKilo("metano")).isTrue()
        assertThat(FuelKinds.perKilo("benzina")).isFalse()
        assertThat(FuelKinds.fromCar(diesel = true, lpg = false, cng = false, lng = false, petrol = false)).isEqualTo("gasolio")
        assertThat(FuelKinds.fromCar(diesel = false, lpg = true, cng = false, lng = false, petrol = true)).isEqualTo("gpl")
        assertThat(FuelKinds.fromCar(diesel = false, lpg = false, cng = false, lng = false, petrol = false)).isNull()
        assertThat(FuelKinds.inItaly(42.3, 12.4)).isTrue()
        assertThat(FuelKinds.inItaly(43.73, 7.42)).isTrue() // Monaco sits inside the box; the server then finds Ligurian stations
        assertThat(FuelKinds.inItaly(48.85, 2.35)).isFalse()
    }
}
