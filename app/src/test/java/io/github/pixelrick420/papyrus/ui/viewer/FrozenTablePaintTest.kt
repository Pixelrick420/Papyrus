package io.github.pixelrick420.papyrus.ui.viewer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FrozenTablePaintTest {

    private val first = MarkdownPaintKey(16f, 0xFF000000.toInt(), 0xFF0000FF.toInt())
    private val second = MarkdownPaintKey(20f, 0xFFFFFFFF.toInt(), 0xFFFF0000.toInt())

    @Test
    fun `the first key reuses the text parsed on load`() {
        val state = MarkdownViewState<String>()
        state.seed("initial", first)

        assertEquals("initial", state.request(first))
    }

    @Test
    fun `the same key reuses without another render`() {
        val state = MarkdownViewState<String>()
        state.seed("initial", first)

        assertEquals("initial", state.request(first))
        assertEquals("initial", state.request(first))
    }

    @Test
    fun `a new key renders before it is published`() {
        val state = MarkdownViewState<String>()
        state.seed("initial", first)

        assertNull(state.request(second))
        state.publish(second, "restyled")
        assertEquals("restyled", state.request(second))
    }

    @Test
    fun `returning to the first key reuses its frozen paint`() {
        val state = MarkdownViewState<String>()
        state.seed("initial", first)
        state.request(second)
        state.publish(second, "restyled")

        assertEquals("initial", state.request(first))
    }
}
