package app.layby.core

import assertk.assertThat
import assertk.assertions.isEqualTo
import org.junit.jupiter.api.Test

class VideoAreaTest {
    private val none = intArrayOf(0, 0, 0, 0)

    @Test fun thinButtonBandGoesUnderTheVideo() {
        // 1920×720 at 1.5: a 60 px strip of buttons below the picture (40 dp): the video uses it
        assertThat(VideoArea.insets(1920, 720, 1.5f, intArrayOf(0, 0, 0, 60), none).toList()).isEqualTo(listOf(0, 0, 0, 0))
    }

    @Test fun railAndPanelsStayClear() {
        // Android Auto's 96 dp rail along the bottom of a near-square 720×720 screen at 1.0
        assertThat(VideoArea.insets(720, 720, 1f, intArrayOf(0, 0, 0, 96), none).toList()).isEqualTo(listOf(0, 0, 0, 96))
        // A media card on the right taking a third of a wide screen
        assertThat(VideoArea.insets(1920, 720, 1.5f, intArrayOf(0, 0, 640, 0), none).toList()).isEqualTo(listOf(0, 0, 640, 0))
    }

    @Test fun userMarginsAlwaysKept() {
        // 20 px set by hand on the left plus a thin band of 30 px from the car: only the user's 20 stay
        assertThat(VideoArea.insets(1280, 720, 1f, intArrayOf(50, 0, 0, 0), intArrayOf(20, 0, 0, 0)).toList()).isEqualTo(listOf(20, 0, 0, 0))
    }

    @Test fun tallBandIsNotAButtonStrip() {
        // A call panel along the bottom, a third of the height: kept clear
        assertThat(VideoArea.insets(1280, 720, 1f, intArrayOf(0, 0, 0, 240), none)[3]).isEqualTo(240)
    }
}
