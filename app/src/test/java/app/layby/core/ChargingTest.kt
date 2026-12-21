package app.layby.core

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNotNull
import assertk.assertions.isNull
import assertk.assertions.isTrue
import org.junit.jupiter.api.Test

class ChargingTest {
    private val min = 60_000L

    @Test fun noRateFromOneReadingOrAShortSpan() {
        val s = Charging.Session(); s.add(0, 40f)
        assertThat(Charging.ratePerMin(s.readings, 0)).isNull()
        s.add(min, 41f)
        assertThat(Charging.ratePerMin(s.readings, min)).isNull()
    }

    @Test fun rateEtaAndEnergy() {
        val s = Charging.Session()
        for (i in 0..10) s.add(i * min, 40f + i)
        val now = 10 * min
        assertThat(Charging.ratePerMin(s.readings, now)).isEqualTo(1f)
        val c = Charging.card(s, 200_000f, now, 80, 60f, 0.5f)
        assertThat(c.percent).isEqualTo(50f)
        assertThat(c.rangeKm).isEqualTo(200f)
        assertThat(c.minutesToTarget).isEqualTo(30)
        assertThat(c.kwh).isEqualTo(6f)
        assertThat(c.cost).isEqualTo(3f)
    }

    @Test fun staleReadingsHideEverything() {
        val s = Charging.Session(); s.add(0, 40f); s.add(5 * min, 45f)
        val c = Charging.card(s, 100_000f, 5 * min + Charging.FRESH_MS + 1, 80, 60f, 0.5f)
        assertThat(c.percent).isNull(); assertThat(c.rate).isNull(); assertThat(c.rangeKm).isNull(); assertThat(c.kwh).isNull()
    }

    @Test fun notChargingHasNoRate() {
        val s = Charging.Session(); s.add(0, 60f); s.add(5 * min, 60f); s.add(6 * min, 59f)
        assertThat(Charging.ratePerMin(s.readings, 6 * min)).isNull()
        assertThat(Charging.card(s, null, 6 * min, 80, null, null).minutesToTarget).isNull()
    }

    @Test fun targetAndBadValues() {
        assertThat(Charging.minutesTo(85f, 80, null)).isEqualTo(0)
        assertThat(Charging.reached(79f, 80f, 80)).isTrue()
        assertThat(Charging.reached(80f, 81f, 80)).isFalse()
        assertThat(Charging.reached(null, 81f, 80)).isFalse()
        val s = Charging.Session(); s.add(0, Float.NaN); s.add(0, 140f)
        assertThat(s.start).isNull()
        assertThat(Charging.cost(5f, null)).isNull()
        s.add(0, 50f); assertThat(s.start).isNotNull()
    }
}
