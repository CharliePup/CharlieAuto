package app.layby.core

import assertk.assertThat
import assertk.assertions.isEqualTo
import org.junit.jupiter.api.Test

class DriveModesTest {
    @Test fun cyclesModes() {
        assertThat(DriveModes.next("music", true)).isEqualTo("cockpit")
        assertThat(DriveModes.next("cockpit", true)).isEqualTo("clock")
        assertThat(DriveModes.next("clock", true)).isEqualTo("home")
        assertThat(DriveModes.next("home", true)).isEqualTo("music")
        assertThat(DriveModes.valid("home", false)).isEqualTo("home")
        assertThat(DriveModes.next("music", false)).isEqualTo("clock")
        assertThat(DriveModes.valid("cockpit", false)).isEqualTo("music")
        assertThat(DriveModes.valid(null, true)).isEqualTo("music")
        assertThat(DriveModes.valid("clock", false)).isEqualTo("clock")
    }

    @Test fun choices() {
        assertThat(DriveModes.style("nope")).isEqualTo("thin")
        assertThat(DriveModes.bg("photo", false)).isEqualTo("animated")
        assertThat(DriveModes.bg("photo", true)).isEqualTo("photo")
        assertThat(DriveModes.bg(null, true)).isEqualTo("animated")
    }

    @Test fun weatherCodes() {
        assertThat(DriveModes.sky(0)).isEqualTo(DriveModes.Sky.CLEAR)
        assertThat(DriveModes.sky(2)).isEqualTo(DriveModes.Sky.PARTLY)
        assertThat(DriveModes.sky(48)).isEqualTo(DriveModes.Sky.FOG)
        assertThat(DriveModes.sky(63)).isEqualTo(DriveModes.Sky.RAIN)
        assertThat(DriveModes.sky(81)).isEqualTo(DriveModes.Sky.RAIN)
        assertThat(DriveModes.sky(75)).isEqualTo(DriveModes.Sky.SNOW)
        assertThat(DriveModes.sky(96)).isEqualTo(DriveModes.Sky.STORM)
    }
}
