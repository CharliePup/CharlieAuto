package app.layby.core

import app.layby.core.db.Episode
import app.layby.core.db.Feed
import app.layby.core.db.PodcastBackup
import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isTrue
import org.junit.jupiter.api.Test

class PodcastBackupTest {
    @Test fun roundTripKeepsFollowsAndProgress() {
        val f = Feed("abc", "https://example.com/feed.xml", "Slow Travel", subscribed = true)
        val e = Episode("abc|g1", "abc", "g1", "Ep 1", "https://example.com/1.mp3", durationMs = 3_600_000, positionMs = 1_234_000)
        val (feeds, eps) = PodcastBackup.fromJson(PodcastBackup.toJson(listOf(f), listOf(e)))
        assertThat(feeds.single().url).isEqualTo(f.url)
        assertThat(feeds.single().subscribed).isTrue()
        assertThat(eps.single().positionMs).isEqualTo(1_234_000L)
        assertThat(eps.single().durationMs).isEqualTo(3_600_000L)
    }

    @Test fun oddEntriesAreSkipped() {
        val json = """{"feeds":[{"id":"a","url":"file:///sdcard/x"},{"id":"b","url":"https://ok.example/f"}],
            "episodes":[{"id":"a|1","feedId":"a","audioUrl":"https://x/1.mp3"},{"id":"b|1","feedId":"b","audioUrl":"javascript:x"},{"id":"b|2","feedId":"b","audioUrl":"https://x/2.mp3","positionMs":-5}]}"""
        val (feeds, eps) = PodcastBackup.fromJson(json)
        assertThat(feeds.map { it.id }).isEqualTo(listOf("b"))
        assertThat(eps.map { it.id }).isEqualTo(listOf("b|2"))
        assertThat(eps.single().positionMs).isEqualTo(0L)
    }
}
