package app.layby.core

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNull
import assertk.assertions.isTrue
import org.junit.jupiter.api.Test

class SplitTest {
    @Test fun wideScreenFits() {
        val content = 1920 - (76 * 1.5f).toInt()
        assertThat(Split.fits(1920, 720, content, 1.5f)).isTrue()
        assertThat(Split.sideWidth(content, 70, 1.5f)).isEqualTo(content * 30 / 100)
        assertThat(Split.sideWidth(content, 50, 1.5f)).isEqualTo(content / 2)
    }

    @Test fun smallScreenDoesNot() {
        assertThat(Split.fits(800, 480, 724, 1f)).isFalse()
        assertThat(Split.sideWidth(724, 70, 1f)).isNull()
        assertThat(Split.fits(720, 720, 644, 1f)).isFalse() // square
    }

    @Test fun sideNeverTooNarrow() {
        val content = 1280 - 114
        val side = Split.sideWidth(content, 70, 1.5f)!!
        assertThat(side).isEqualTo((260 * 1.5f).toInt())
        assertThat(content - side >= 480 * 1.5f).isTrue()
    }

    @Test fun cycles() {
        assertThat(Split.nextRatio(70)).isEqualTo(60); assertThat(Split.nextRatio(60)).isEqualTo(50); assertThat(Split.nextRatio(50)).isEqualTo(70)
        assertThat(Split.nextRatio(33)).isEqualTo(70)
        assertThat(Split.panels(false)).isEqualTo(listOf("now", "clock"))
        assertThat(Split.nextPanel("clock", false)).isEqualTo("now")
        assertThat(Split.nextPanel("clock", true)).isEqualTo("charge")
        assertThat(Split.valid("charge", false)).isEqualTo("now")
        assertThat(Split.valid(null, true)).isEqualTo("now")
    }
}
