package app.layby

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import org.junit.jupiter.api.Test

class LyricsParseTest {
    private fun times(s: String) = Lyrics.parseLrc(s).map { it.timeMs }

    @Test fun emptyGivesNoLines() { assertThat(Lyrics.parseLrc("")).isEmpty() }
    @Test fun linesWithoutTimesAreSkipped() { assertThat(Lyrics.parseLrc("just text\n[ar:Someone]")).isEmpty() }
    @Test fun hundredthsTenthsAndMillis() {
        assertThat(times("[00:01.5]a\n[00:02.25]b\n[00:03.125]c\n[00:04]d")).containsExactly(1500L, 2250L, 3125L, 4000L)
    }
    @Test fun colonAsFractionSeparator() { assertThat(times("[01:02:50]x")).containsExactly(62500L) }
    @Test fun severalTimesOnOneLineRepeatTheText() {
        val l = Lyrics.parseLrc("[00:10.00][00:20.00]Chorus")
        assertThat(l.map { it.text }).containsExactly("Chorus", "Chorus")
        assertThat(l.map { it.timeMs }).containsExactly(10_000L, 20_000L)
    }
    @Test fun outOfOrderIsSorted() { assertThat(times("[00:30.00]b\n[00:10.00]a")).containsExactly(10_000L, 30_000L) }
    @Test fun blankTextIsKept() { assertThat(Lyrics.parseLrc("[00:05.00]   ").single().text).isEqualTo("") }
    @Test fun longSongMinutes() { assertThat(times("[61:00.00]end")).containsExactly(3_660_000L) }
}
