package app.layby

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isTrue
import org.junit.jupiter.api.Test

/** Sections (4.0): a section turned off takes its tiles with it, and nothing else. */
class SectionsTest {
    @Test fun everythingOnByDefault() {
        val h = emptySet<String>()
        listOf("b:tv", "b:games", "s:https://example.com", "a:com.example", "b:remoteplay", "x:sport", "x:continue").forEach {
            assertThat(Tiles.on(h, it)).isTrue()
        }
    }

    @Test fun builtInSectionIsItsTile() {
        val h = setOf("b:tv")
        assertThat(Tiles.on(h, "b:tv")).isFalse()
        assertThat(Tiles.on(h, "b:games")).isTrue()
    }

    @Test fun streamingOffHidesEveryService() {
        val h = setOf("x:streaming")
        assertThat(Tiles.on(h, "s:https://a.example")).isFalse()
        assertThat(Tiles.on(h, "s:https://b.example")).isFalse()
        assertThat(Tiles.on(h, "b:tv")).isTrue()
    }

    @Test fun phoneOffHidesAppsAndScreen() {
        val h = setOf("x:phone")
        assertThat(Tiles.on(h, "a:com.example")).isFalse()
        assertThat(Tiles.on(h, "b:remoteplay")).isFalse()
        assertThat(Tiles.on(h, "b:videos")).isTrue()
    }

    @Test fun aHiddenTileStaysHiddenWithItsSectionOn() {
        assertThat(Tiles.on(setOf("b:remoteplay"), "b:remoteplay")).isFalse()
        assertThat(Tiles.on(setOf("b:remoteplay"), "a:com.example")).isTrue()
    }

    @Test fun everySectionHasAUniqueKey() {
        val keys = Tiles.SECTIONS.map { it.key }
        assertThat(keys.toSet().size).isEqualTo(keys.size)
    }
}
