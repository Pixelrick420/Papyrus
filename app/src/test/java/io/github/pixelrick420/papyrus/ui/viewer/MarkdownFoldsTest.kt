package io.github.pixelrick420.papyrus.ui.viewer

import org.junit.Assert.assertEquals
import org.junit.Test

class MarkdownFoldsTest {

    @Test
    fun `h2 inside h1 does not end it`() {
        val text = "# Alpha\nintro\n## Beta\nsub\n"
        val sections = foldSections(text, listOf(mark(text, "Alpha", 1), mark(text, "Beta", 2)))

        assertEquals(2, sections.size)
        assertEquals("intro\n## Beta\nsub", text.substring(sections[0].content))
        assertEquals("sub", text.substring(sections[1].content))
        assertEquals(0, sections[0].id)
        assertEquals(1, sections[1].id)
    }

    @Test
    fun `sibling h2 sections end at the next sibling`() {
        val text = "## One\na\n## Two\nb\n"
        val sections = foldSections(text, listOf(mark(text, "One", 2), mark(text, "Two", 2)))

        assertEquals("a", text.substring(sections[0].content))
        assertEquals("b", text.substring(sections[1].content))
    }

    @Test
    fun `a higher heading ends a lower one`() {
        val text = "### Deep\nmore\n# Next\nend\n"
        val sections = foldSections(text, listOf(mark(text, "Deep", 3), mark(text, "Next", 1)))

        assertEquals("more", text.substring(sections[0].content))
        assertEquals("end", text.substring(sections[1].content))
    }

    @Test
    fun `the last section ends at the end of the text`() {
        val text = "# Only\nbody\n"
        val sections = foldSections(text, listOf(mark(text, "Only", 1)))

        assertEquals("body", text.substring(sections.single().content))
    }

    @Test
    fun `protected notice stays outside the sections`() {
        val notice = "… (file truncated for display)"
        val text = "# Top\nbody\n\n$notice"
        val sections = foldSections(text, listOf(mark(text, "Top", 1)), text.indexOf(notice))

        assertEquals("body", text.substring(sections.single().content))
    }

    @Test
    fun `a section with no content is skipped`() {
        val text = "# One\n# Two\nbody\n"
        val sections = foldSections(text, listOf(mark(text, "One", 1), mark(text, "Two", 1)))

        assertEquals(1, sections.size)
        assertEquals("body", text.substring(sections.single().content))
    }

    @Test
    fun `folding does not change the source`() {
        val text = "# Top\nbody\n"
        foldSections(text, listOf(mark(text, "Top", 1)))

        assertEquals("# Top\nbody\n", text)
    }

    private fun mark(text: String, label: String, level: Int): HeadingMark {
        val start = text.indexOf(label)
        check(start >= 0)
        return HeadingMark(start, start + label.length, level)
    }
}
