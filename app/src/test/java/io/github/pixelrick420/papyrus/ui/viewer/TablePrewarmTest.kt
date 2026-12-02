package io.github.pixelrick420.papyrus.ui.viewer

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TablePrewarmTest {

    private val prewarm = TablePrewarm()
    private val first = Any()
    private val second = Any()

    @Test
    fun `a usable width prewarms the first text`() {
        assertTrue(prewarm.claim(1080, first))
    }

    @Test
    fun `the same width and text prewarm only once`() {
        assertTrue(prewarm.claim(1080, first))
        assertFalse(prewarm.claim(1080, first))
    }

    @Test
    fun `a new width prewarms the same text again`() {
        assertTrue(prewarm.claim(1080, first))
        assertTrue(prewarm.claim(900, first))
    }

    @Test
    fun `a new text prewarms at the same width`() {
        assertTrue(prewarm.claim(1080, first))
        assertTrue(prewarm.claim(1080, second))
    }

    @Test
    fun `an unusable width never prewarms`() {
        assertFalse(prewarm.claim(0, first))
        assertFalse(prewarm.claim(-1, first))
    }

    @Test
    fun `a width that becomes usable still prewarms`() {
        assertFalse(prewarm.claim(0, first))
        assertTrue(prewarm.claim(1080, first))
    }
}
