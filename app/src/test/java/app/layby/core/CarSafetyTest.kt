package app.layby.core

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isTrue
import org.junit.jupiter.api.Test

/** The parked / driving rule (same as 4.x), now in one place. */
class CarSafetyTest {
    private fun eval(car: Float?, gps: Float?, shares: Boolean = car != null, warming: Boolean = false, was: Boolean = false) =
        CarSafety.evaluate(CarSafety.Reading(car, gps, shares, warming), was)

    @Test fun carMovingIsDriving() = assertThat(eval(5f, null).driving).isTrue()
    @Test fun reversingCountsAsMoving() = assertThat(eval(-3f, null).driving).isTrue()
    @Test fun carStoppedIsParked() = assertThat(eval(0f, null, was = true).driving).isFalse()
    @Test fun gpsDisagreeingKeepsDriving() = assertThat(eval(0f, 1.5f, was = true).driving).isTrue()
    @Test fun inBetweenKeepsLastState() {
        assertThat(eval(1f, null, was = true).driving).isTrue()
        assertThat(eval(1f, null, was = false).driving).isFalse()
    }
    @Test fun gpsOnlyForCarsThatDontShare() {
        assertThat(eval(null, 0.2f, shares = false, was = true).driving).isFalse()
        assertThat(eval(null, 0.2f, shares = true, was = true).driving).isTrue() // a sharing car whose reading is just late
    }
    @Test fun gpsMovingIsDriving() = assertThat(eval(null, 3f, shares = false).driving).isTrue()
    @Test fun noSpeedAtAllIsUnknown() {
        assertThat(eval(null, null, shares = false).speedUnknown).isTrue()
        assertThat(eval(null, null, shares = false, warming = true).speedUnknown).isFalse()
        assertThat(eval(0f, null).speedUnknown).isFalse()
    }
    @Test fun states() {
        assertThat(CarSafety.state(false, true, false)).isEqualTo(ParkState.DISCONNECTED)
        assertThat(CarSafety.state(true, true, true)).isEqualTo(ParkState.DRIVING)
        assertThat(CarSafety.state(true, false, true)).isEqualTo(ParkState.UNKNOWN)
        assertThat(CarSafety.state(true, false, false)).isEqualTo(ParkState.PARKED)
    }
}
