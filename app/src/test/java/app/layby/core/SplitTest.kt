package app.layby.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SplitTest {
    @Test fun wideScreenFits() {
        val content = 1920 - (76 * 1.5f).toInt()
        assertTrue(Split.fits(1920, 720, content, 1.5f))
        assertEquals(content * 30 / 100, Split.sideWidth(content, 70, 1.5f))
        assertEquals(content / 2, Split.sideWidth(content, 50, 1.5f))
    }

    @Test fun smallScreenDoesNot() {
        assertFalse(Split.fits(800, 480, 724, 1f))
        assertNull(Split.sideWidth(724, 70, 1f))
        assertFalse(Split.fits(720, 720, 644, 1f)) // square
    }

    @Test fun sideNeverTooNarrow() {
        val content = 1280 - 114
        val side = Split.sideWidth(content, 70, 1.5f)!!
        assertEquals((260 * 1.5f).toInt(), side)
        assertTrue(content - side >= 480 * 1.5f)
    }

    @Test fun cycles() {
        assertEquals(60, Split.nextRatio(70)); assertEquals(50, Split.nextRatio(60)); assertEquals(70, Split.nextRatio(50))
        assertEquals(70, Split.nextRatio(33))
        assertEquals(listOf("now", "clock"), Split.panels(false))
        assertEquals("now", Split.nextPanel("clock", false))
        assertEquals("charge", Split.nextPanel("clock", true))
        assertEquals("now", Split.valid("charge", false))
        assertEquals("now", Split.valid(null, true))
    }
}
