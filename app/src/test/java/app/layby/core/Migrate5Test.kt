package app.layby.core

import assertk.assertThat
import assertk.assertions.doesNotContain
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import org.junit.jupiter.api.Test

/** 4.x → 5.0: nothing deleted or overwritten, run twice = run once, new installs get the welcome steps. */
class Migrate5Test {
    @Test fun newInstall() {
        val p = Migrate5.plan(emptyMap<String, Any>())
        assertThat(p.keys.toList()).isEqualTo(listOf(CarKind.PREF, Migrate5.SCHEMA))
        assertThat(p.keys).doesNotContain("welcome_done")
    }

    @Test fun upgradeFrom4() {
        val old = mapOf("tile_order" to "b:tv,b:radio", "premium" to true, "section_off" to setOf("x:sport"))
        val p = Migrate5.plan(old)
        assertThat(p["welcome_done"]).isEqualTo(true)
        assertThat(p[Migrate5.WHATS_NEW]).isEqualTo(true)
        assertThat(p[Migrate5.SCHEMA]).isEqualTo(5)
        old.keys.forEach { assertThat(p.keys).doesNotContain(it) } // never touches a 4.x setting
    }

    @Test fun keepsAnswersAlreadyGiven() {
        val p = Migrate5.plan(mapOf("car_kind" to "ev", "welcome_done" to true, Migrate5.WHATS_NEW to false))
        assertThat(p.keys.toList()).isEqualTo(listOf(Migrate5.SCHEMA))
    }

    @Test fun runTwiceIsRunOnce() {
        val first = Migrate5.plan(mapOf("tile_order" to "b:tv"))
        val after = mapOf("tile_order" to "b:tv") + first
        assertThat(Migrate5.plan(after)).isEmpty()
    }
}
