package app.layby

import assertk.assertThat
import assertk.assertions.isEqualTo
import org.junit.jupiter.api.Test

/** Radio: the line under a station's name. */
class RadioTest {
    @Test fun detailsShowCountryQualityAndFirstGenres() {
        val s = Radio.Station("1", "Radio X", "https://x.example/stream", country = "Italy", tags = "pop, rock,news,jazz", codec = "MP3", bitrate = 128)
        assertThat(s.details).isEqualTo("Italy · 128 kbps MP3 · pop, rock, news")
    }

    @Test fun detailsSkipWhatIsMissing() {
        assertThat(Radio.Station("2", "Y", "https://y.example").details).isEqualTo("")
        assertThat(Radio.Station("3", "Z", "https://z.example", codec = "AAC").details).isEqualTo("AAC")
    }
}
