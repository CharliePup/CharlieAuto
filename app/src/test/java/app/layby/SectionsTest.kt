package app.layby

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isTrue
import org.junit.jupiter.api.Test

/** Sections (4.0): a section turned off takes its tiles with it, and nothing else. Hidden tiles are a separate list. */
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

    @Test fun tilesBelongToTheirSection() {
        assertThat(Tiles.sectionOf("s:https://a.example")).isEqualTo("x:streaming")
        assertThat(Tiles.sectionOf("a:com.example")).isEqualTo("x:phone")
        assertThat(Tiles.sectionOf("b:remoteplay")).isEqualTo("x:phone")
        assertThat(Tiles.sectionOf("b:tv")).isEqualTo("b:tv")
        assertThat(Tiles.sectionOf("x:sport")).isEqualTo("x:sport")
    }

    @Test fun everyTileSectionIsListed() {
        val keys = Tiles.SECTIONS.map { it.key }.toSet()
        listOf("b:tv", "b:radio", "b:spotify", "b:books", "b:remoteplay", "b:saver", "b:videos", "b:spaceship", "b:games", "b:retro", "b:media", "s:x", "a:y")
            .forEach { assertThat(keys.contains(Tiles.sectionOf(it))).isTrue() }
    }

    @Test fun everySectionHasAUniqueKey() {
        val keys = Tiles.SECTIONS.map { it.key }
        assertThat(keys.toSet().size).isEqualTo(keys.size)
    }
}
