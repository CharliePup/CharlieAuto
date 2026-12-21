package app.layby.core

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isTrue
import org.junit.jupiter.api.Test

class BreakTimerTest {
    @Test fun remainingAndExtend() {
        assertThat(BreakTimer.remainingMs(0, 100)).isEqualTo(0L)
        assertThat(BreakTimer.remainingMs(1_000, 400)).isEqualTo(600L)
        assertThat(BreakTimer.running(1_000, 2_000)).isFalse()
        assertThat(BreakTimer.running(3_000, 2_000)).isTrue()
        assertThat(BreakTimer.extend(0, 1_000)).isEqualTo(301_000L)
        assertThat(BreakTimer.extend(10_000, 1_000, 1)).isEqualTo(70_000L)
        assertThat(BreakTimer.clock(61_000)).isEqualTo("1:01")
        assertThat(BreakTimer.clock(500)).isEqualTo("0:01")
    }

    @Test fun fitsTheBreak() {
        val items = listOf(BreakTimer.Fit("a", "A", 2), BreakTimer.Fit("b", "B", 18), BreakTimer.Fit("c", "C", 21),
            BreakTimer.Fit("d", "D", 22), BreakTimer.Fit("e", "E", 9), BreakTimer.Fit("b", "B again", 18))
        assertThat(BreakTimer.fits(items, 20).map { it.id }).isEqualTo(listOf("c", "b", "e"))
    }
}
