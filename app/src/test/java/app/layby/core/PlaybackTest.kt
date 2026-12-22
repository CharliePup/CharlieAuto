package app.layby.core

import assertk.assertThat
import assertk.assertions.hasSize
import assertk.assertions.isEqualTo
import org.junit.jupiter.api.Test

class PlaybackTest {
    @Test fun claimPausesEveryoneElse() {
        assertThat(Playback.pausedBy("radio", listOf("radio", "car", "books"))).isEqualTo(listOf("car", "books"))
    }

    @Test fun sleepChoicesCycle() {
        assertThat(SleepTimer.next(0)).isEqualTo(15)
        assertThat(SleepTimer.next(60)).isEqualTo(0)
        assertThat(SleepTimer.next(7)).isEqualTo(15) // an odd value starts again from the first choice
    }

    @Test fun historyNewestFirstNoDuplicates() {
        val a = History.Entry("radio", "1", "One", 1)
        val b = History.Entry("radio", "2", "Two", 2)
        val list = History.merge(History.merge(listOf(a), b), a.copy(at = 3))
        assertThat(list.map { it.id }).isEqualTo(listOf("1", "2"))
        assertThat(History.merge(listOf(History.Entry("book", "1", "Book", 1)), a)).hasSize(2) // same id, other type
    }

    @Test fun historyIsCapped() {
        var l = emptyList<History.Entry>()
        repeat(150) { l = History.merge(l, History.Entry("radio", "$it", "S$it", it.toLong())) }
        assertThat(l).hasSize(History.MAX)
        assertThat(l.first().id).isEqualTo("149")
    }

    @Test fun sleepTimerFollowsThePlayerNotEachClaim() {
        SleepTimer.setOwnerForTest("radio")
        assertThat(SleepTimer.holds("radio")).isEqualTo(true)   // next station or resume: still the radio
        assertThat(SleepTimer.holds("listen")).isEqualTo(false) // a podcast started: timer no longer applies
        SleepTimer.setOwnerForTest(null)
    }
}
