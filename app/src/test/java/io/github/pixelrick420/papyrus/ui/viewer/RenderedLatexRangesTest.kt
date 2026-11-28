package io.github.pixelrick420.papyrus.ui.viewer

import io.github.pixelrick420.papyrus.viewer.LatexRange
import org.junit.Assert.assertEquals
import org.junit.Test

class RenderedLatexRangesTest {

    private companion object {
        const val DD = "\$\$"

        fun source(latex: String) = LatexRange(0, 0, latex, false)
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

    @Test
    fun `a table formula is not paired with the body formula`() {
        val text = "${DD}A${DD} body ${DD}B${DD}"
        val rendered = renderedLatexRanges(text, emptyList())
        val paired = pairLatexRanges(text, listOf(rendered[1]), listOf(source("A"), source("B")))
        assertEquals(1, paired.size)
        assertEquals(rendered[1], paired[0].first)
        assertEquals("B", paired[0].second.latex)
    }

    @Test
    fun `pairs only the first source formulas when rendered outnumbers them`() {
        val text = buildString { repeat(129) { append("${DD}x${DD} ") } }
        val rendered = renderedLatexRanges(text, emptyList())
        assertEquals(129, rendered.size)
        val paired = pairLatexRanges(text, rendered, List(128) { source("x") })
        assertEquals(128, paired.size)
        assertEquals(rendered[127], paired.last().first)
    }

    @Test
    fun `emphasis and escapes do not break pairing`() {
        val text = "${DD}a b c {d}${DD}"
        val rendered = renderedLatexRanges(text, emptyList())
        val paired = pairLatexRanges(text, rendered, listOf(source("a *b* c \\{d\\}")))
        assertEquals(1, paired.size)
        assertEquals(rendered.single(), paired.single().first)
    }

    @Test
    fun `an unmatched rendered range does not consume a source entry`() {
        val text = "${DD}unknown${DD} ${DD}known${DD}"
        val rendered = renderedLatexRanges(text, emptyList())
        val paired = pairLatexRanges(text, rendered, listOf(source("known")))
        assertEquals(1, paired.size)
        assertEquals(rendered[1], paired.single().first)
        assertEquals("known", paired.single().second.latex)
    }

    @Test
    fun `mermaid code dollars do not affect a later formula`() {
        val text = "```mermaid\n${DD}x${DD}\n```\n${DD}y${DD}"
        val fenceEnd = text.indexOf("```", 3) + 3
        val rendered = renderedLatexRanges(text, listOf(0 until fenceEnd))
        assertEquals(1, rendered.size)
        val paired = pairLatexRanges(text, rendered, listOf(source("y")))
        assertEquals(1, paired.size)
        assertEquals("y", paired.single().second.latex)
    }
}
