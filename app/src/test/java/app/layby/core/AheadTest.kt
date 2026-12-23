package app.layby.core

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isTrue
import org.junit.jupiter.api.Test

class AheadTest {
    // Driving north from Rome along a meridian.
    private val lat = 41.90; private val lon = 12.50
    private val north = Ahead.Stop("North station", "A", false, 1.8, 41.95, 12.50)        // ~5.6 km ahead
    private val farNorthMw = Ahead.Stop("Service area", "B", true, 1.9, 42.05, 12.51)    // ~17 km ahead, motorway
    private val south = Ahead.Stop("Behind", "C", false, 1.7, 41.85, 12.50)              // behind
    private val east = Ahead.Stop("Side road", "D", false, 1.6, 41.90, 12.60)            // 90° off

    @Test fun keepsOnlyWhatIsAhead() {
        val s = Ahead.shown(listOf(south, east, farNorthMw, north), lat, lon, 0.0)
        assertThat(s.map { it.stop.title }).isEqualTo(listOf("North station", "Service area"))
        assertThat(Math.round(s[0].km)).isEqualTo(6L)
    }

    @Test fun atMotorwaySpeedOnlyServiceAreas() {
        val s = Ahead.shown(listOf(north, farNorthMw), lat, lon, 0.0, fast = true)
        assertThat(s.map { it.stop.title }).isEqualTo(listOf("Service area"))
    }

    @Test fun aStopOnScreenSurvivesABend() {
        // Heading 60° off: a new stop there isn't shown, one already on screen stays.
        assertThat(Ahead.shown(listOf(north), lat, lon, 60.0).size).isEqualTo(0)
        assertThat(Ahead.shown(listOf(north), lat, lon, 60.0, onScreen = setOf(north)).size).isEqualTo(1)
        assertThat(Ahead.shown(listOf(north), lat, lon, 170.0, onScreen = setOf(north)).size).isEqualTo(0) // behind now
    }

    @Test fun motorwaySpeedHasSlack() {
        assertThat(Ahead.fast(false, 24f)).isFalse()
        assertThat(Ahead.fast(false, 26f)).isTrue()
        assertThat(Ahead.fast(true, 21f)).isTrue()
        assertThat(Ahead.fast(true, 18f)).isFalse()
    }

    @Test fun motorwayFirstIsShownOnce() {
        val s = Ahead.shown(listOf(farNorthMw), lat, lon, 0.0)
        assertThat(s.size).isEqualTo(1)
    }

    @Test fun headingWrapsAroundNorth() {
        assertThat(Ahead.turn(350.0, 10.0)).isEqualTo(20.0)
        assertThat(Ahead.turn(10.0, 190.0)).isEqualTo(180.0)
        assertThat(Ahead.shown(listOf(north), lat, lon, 355.0).size).isEqualTo(1)
    }

    @Test fun refetchRules() {
        val t = 1_000_000L
        assertThat(Ahead.refetch(null, null, null, 0, lat, lon, 0.0, t)).isTrue()
        assertThat(Ahead.refetch(lat, lon, 0.0, t, 41.95, lon, 0.0, t + 30_000)).isFalse() // too soon
        assertThat(Ahead.refetch(lat, lon, 0.0, t, 41.95, lon, 0.0, t + 61_000)).isTrue()  // 5 km on
        assertThat(Ahead.refetch(lat, lon, 0.0, t, 41.905, lon, 90.0, t + 61_000)).isTrue() // turned
        assertThat(Ahead.refetch(lat, lon, 0.0, t, 41.905, lon, 5.0, t + 61_000)).isFalse()
    }
}
