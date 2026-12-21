package app.layby.core

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isTrue
import org.junit.jupiter.api.Test

class FeaturesTest {
    @Test fun everySectionHasAFamily() {
        val sections = listOf("b:tv", "b:radio", "x:streaming", "x:continue", "b:media", "b:spotify", "b:videos", "b:books",
            "b:games", "b:retro", "b:spaceship", "b:saver", "x:phone", "x:sport")
        sections.forEach { k -> assertThat(Features.ALL.any { it.key == k }).isTrue() }
    }
    @Test fun tilesFollowTheirSection() {
        assertThat(Features.familyOf("s:https://a.example")).isEqualTo(Family.WATCH)
        assertThat(Features.familyOf("a:com.example")).isEqualTo(Family.HOME)
        assertThat(Features.familyOf("b:radio")).isEqualTo(Family.LISTEN)
    }
    @Test fun sectionsOffAreLeftOut() {
        assertThat(Features.inFamily(Family.PLAY, setOf("b:retro")).map { it.key }).isEqualTo(listOf("b:games"))
    }
    @Test fun carKind() {
        assertThat(CarKind.from("ev").charging).isTrue()
        assertThat(CarKind.from("phev").fuelPrices).isTrue()
        assertThat(CarKind.from(null)).isEqualTo(CarKind.UNSET)
        assertThat(CarKind.suggest(electric = true, combustion = true)).isEqualTo(CarKind.PLUG_IN)
    }
}
