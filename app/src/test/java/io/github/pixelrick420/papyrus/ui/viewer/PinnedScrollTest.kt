package io.github.pixelrick420.papyrus.ui.viewer

import org.junit.Assert.assertEquals
import org.junit.Test

class PinnedScrollTest {

    private val pin = ScrollPin(offset = 42, distanceFromTop = 100)

    @Test
    fun `content above grows`() {
        assertEquals(916, pinnedScroll(pin, lineTop = 1000, contentTopPx = 16, maxValue = 4000))
    }

    @Test
    fun `content above shrinks`() {
        assertEquals(116, pinnedScroll(pin, lineTop = 200, contentTopPx = 16, maxValue = 4000))
    }

    @Test
    fun `target at the start`() {
        assertEquals(16, pinnedScroll(ScrollPin(0, 0), lineTop = 0, contentTopPx = 16, maxValue = 4000))
    }

    @Test
    fun `target at the end`() {
        assertEquals(16, pinnedScroll(ScrollPin(900, 500), lineTop = 500, contentTopPx = 16, maxValue = 4000))
    }

    @Test
    fun `result is clamped`() {
        assertEquals(50, pinnedScroll(pin, lineTop = 1000, contentTopPx = 16, maxValue = 50))
        assertEquals(0, pinnedScroll(pin, lineTop = 0, contentTopPx = 16, maxValue = 50))
    }
}
