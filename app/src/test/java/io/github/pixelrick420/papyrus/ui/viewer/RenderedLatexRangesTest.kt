package io.github.pixelrick420.papyrus.ui.viewer

import org.junit.Assert.assertEquals
import org.junit.Test

class RenderedLatexRangesTest {

    private companion object {
        const val DD = "\$\$"
    }

    @Test
    fun `finds rendered math`() {
        val text = "before ${DD}E=mc^2${DD} after"
        val ranges = renderedLatexRanges(text, emptyList())
        assertEquals(listOf(text.indexOf(DD)..(text.lastIndexOf(DD) + 1)), ranges)
    }

    @Test
    fun `skips math whose start falls inside a code span`() {
        val text = "`${DD}code${DD}` and ${DD}F=ma${DD}"
        val ranges = renderedLatexRanges(text, listOf(0 until text.indexOf(" and ")))
        assertEquals(1, ranges.size)
        assertEquals("F=ma", text.substring(ranges[0].first + 2, ranges[0].last - 1))
    }

    @Test
    fun `an unpaired code dollar does not consume a later formula`() {
        val text = "`${DD}code` and ${DD}F=ma${DD}"
        val ranges = renderedLatexRanges(text, listOf(0 until text.indexOf(" and ")))
        assertEquals(1, ranges.size)
        assertEquals("F=ma", text.substring(ranges[0].first + 2, ranges[0].last - 1))
    }

    @Test
    fun `a formula at the exclusive end of a code span is kept`() {
        val text = "`x`${DD}F=ma${DD}"
        val ranges = renderedLatexRanges(text, listOf(0 until 3))
        assertEquals(1, ranges.size)
        assertEquals("F=ma", text.substring(ranges[0].first + 2, ranges[0].last - 1))
    }
}
