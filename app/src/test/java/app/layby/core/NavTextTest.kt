package app.layby.core

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNull
import assertk.assertions.isTrue
import org.junit.jupiter.api.Test

class NavTextTest {
    @Test fun mapsStyle() {
        val t = NavText.parse(listOf("250 m", "Turn left onto Via Roma", "18 min · 12 km · 19:30 ETA"))
        assertThat(t.nextDistance).isEqualTo("250 m")
        assertThat(t.instruction).isEqualTo("Turn left onto Via Roma")
        assertThat(t.timeLeft).isEqualTo("18 min")
        assertThat(t.distanceLeft).isEqualTo("12 km")
        assertThat(t.arrival).isEqualTo("19:30")
        assertThat(t.hasTrip).isTrue()
    }

    @Test fun italianAndHours() {
        val t = NavText.parse(listOf("Svolta a destra in Via Garibaldi", "1,2 km", null, "1 h 5 min · 84 km · arrivo 20:15"))
        assertThat(t.nextDistance).isEqualTo("1,2 km")
        assertThat(t.instruction).isEqualTo("Svolta a destra in Via Garibaldi")
        assertThat(t.timeLeft).isEqualTo("1 h 5 min")
        assertThat(t.distanceLeft).isEqualTo("84 km")
        assertThat(t.arrival).isEqualTo("20:15")
    }

    @Test fun distanceInsideInstruction() {
        val t = NavText.parse(listOf("In 300 m turn right", "", "7:42 PM"))
        assertThat(t.nextDistance).isEqualTo("300 m")
        assertThat(t.instruction).isEqualTo("In turn right")
        assertThat(t.arrival).isEqualTo("7:42 PM")
    }

    @Test fun onlyTheTurn() {
        val t = NavText.parse(listOf("0.3 mi", "Head north on Main St"))
        assertThat(t.nextDistance).isEqualTo("0.3 mi")
        assertThat(t.instruction).isEqualTo("Head north on Main St")
        assertThat(t.hasTrip).isFalse()
        assertThat(t.timeLeft).isNull()
    }

    @Test fun streetNumbersAreNotDistances() {
        val t = NavText.parse(listOf("Turn left onto A1", "500 m"))
        assertThat(t.nextDistance).isEqualTo("500 m")
        assertThat(t.instruction).isEqualTo("Turn left onto A1")
    }
}
