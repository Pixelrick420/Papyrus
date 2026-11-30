package io.github.pixelrick420.papyrus.tts

import io.github.pixelrick420.papyrus.data.DocumentFormat
import io.github.pixelrick420.papyrus.data.LocationKind
import io.github.pixelrick420.papyrus.data.ReadingLocation
import io.github.pixelrick420.papyrus.viewer.OfficeBlock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Pure: builds the read-aloud queue and the resume mapping from plain values. */
class TtsDocumentSourceTest {

    @Test
    fun `blank lines split paragraphs and line breaks collapse`() {
        val text = "First line\nsecond line.\n\n\nThird paragraph\nover two lines."
        val paragraphs = TtsDocumentSource.paragraphs(text)
        assertEquals(2, paragraphs.size)
        assertEquals("First line second line.", paragraphs[0].text)
        assertEquals("Third paragraph over two lines.", paragraphs[1].text)
    }

    @Test
    fun `carriage returns end lines like newlines`() {
        val crlf = TtsDocumentSource.paragraphs("one\r\ntwo\r\n\r\nthree")
        assertEquals(listOf("one two", "three"), crlf.map { it.text })

        val cr = TtsDocumentSource.paragraphs("one\rtwo\r\rthree")
        assertEquals(listOf("one two", "three"), cr.map { it.text })
    }

    @Test
    fun `a paragraph carries the offset it started at`() {
        val text = "alpha\n\nbeta\n\ngamma"
        val paragraphs = TtsDocumentSource.paragraphs(text)
        assertEquals(text.indexOf("alpha"), paragraphs[0].start)
        assertEquals(text.indexOf("beta"), paragraphs[1].start)
        assertEquals(text.indexOf("gamma"), paragraphs[2].start)
        assertEquals("alpha", text.substring(paragraphs[0].start, paragraphs[0].end))
        assertEquals("beta", text.substring(paragraphs[1].start, paragraphs[1].end))
    }

    @Test
    fun `blank-only and empty text produce no paragraphs`() {
        assertTrue(TtsDocumentSource.paragraphs("").isEmpty())
        assertTrue(TtsDocumentSource.paragraphs("\n\n\r\n   \n").isEmpty())
    }

    @Test
    fun `trailing whitespace is trimmed off a paragraph`() {
        val paragraphs = TtsDocumentSource.paragraphs("  padded text   \n\nnext  ")
        assertEquals("padded text", paragraphs[0].text)
        assertEquals("next", paragraphs[1].text)
    }

    @Test
    fun `plain text anchors each unit to its chunk index`() {
        val chunks = listOf("first chunk line\n\nfirst chunk second", "second chunk")
        val units = TtsDocumentSource.unitsFromPlainText(chunks)
        assertEquals(listOf(0, 0, 1), units.map { it.anchor })
        assertEquals("first chunk line", units[0].text)
        assertEquals("second chunk", units[2].text)
    }

    @Test
    fun `markdown anchors each unit to its character offset`() {
        val text = "intro\n\nbody text"
        val units = TtsDocumentSource.unitsFromMarkdown(text)
        assertEquals(2, units.size)
        assertEquals(0, units[0].anchor)
        assertEquals(text.indexOf("body"), units[1].anchor)
    }

    @Test
    fun `a ready fence with blank lines is skipped as several paragraphs`() {
        val text = """
            Intro

            ```mermaid
            graph TD
              A --> B

              B --> C
            ```

            After
        """.trimIndent()
        val start = text.indexOf("```mermaid")
        val end = text.indexOf("```", start + 3) + 3

        val units = TtsDocumentSource.unitsFromMarkdown(text, listOf(start until end))

        assertEquals(listOf("Intro", "After"), units.map { it.text })
        assertEquals(listOf(0, text.indexOf("After")), units.map { it.anchor })
    }

    @Test
    fun `text around a skipped fence keeps its own offsets`() {
        val text = "Before text\n\n```mermaid\ngraph TD\n  A --> B\n```\n\nLater text"
        val start = text.indexOf("```mermaid")
        val end = text.indexOf("```", start + 3) + 3

        val units = TtsDocumentSource.unitsFromMarkdown(text, listOf(start until end))

        assertEquals(listOf("Before text", "Later text"), units.map { it.text })
        assertEquals(listOf(0, text.indexOf("Later")), units.map { it.start })
    }

    @Test
    fun `a failed fence stays in the speech units`() {
        val text = "```mermaid\ngraph TD\n  A --> B\n```"

        val unit = TtsDocumentSource.unitsFromMarkdown(text).single()

        assertTrue(unit.text.contains("graph TD"))
        assertTrue(unit.text.contains("A --> B"))
    }

    @Test
    fun `a merged list keeps the text outside the fence`() {
        val text = """
            - Intro
              ```mermaid
              graph TD
                A --> B
              ```
            - After
        """.trimIndent()
        val start = text.indexOf("```mermaid")
        val end = text.indexOf("```", start + 3) + 3

        val units = TtsDocumentSource.unitsFromMarkdown(text, listOf(start until end))

        assertEquals(listOf("- Intro", "- After"), units.map { it.text })
        assertEquals(listOf(text.indexOf("- Intro"), text.indexOf("- After")), units.map { it.start })
    }

    @Test
    fun `pdf pages anchor each unit to its page index`() {
        val pages = listOf("page zero\n\nsecond para", "", "page two")
        val units = TtsDocumentSource.unitsFromPdfPages(pages)
        assertEquals(listOf(0, 0, 2), units.map { it.anchor })
    }

    @Test
    fun `slides anchor each unit to the slide index`() {
        val slides = listOf("slide zero\n\nsecond para", "", "slide two")
        val units = TtsDocumentSource.unitsFromSlides(slides)
        assertEquals(listOf(0, 0, 2), units.map { it.anchor })
        assertEquals(listOf(0, 12, 0), units.map { it.start })
        assertEquals(2, TtsDocumentSource.startIndexFor(units, ReadingLocation(LocationKind.PAGE, 2)))
    }

    @Test
    fun `a unit remembers where it begins in the text it came from`() {
        val chunks = listOf("intro\n\n   indented body\nmore")
        val units = TtsDocumentSource.unitsFromPlainText(chunks)
        assertEquals(listOf(0, 7), units.map { it.start })

        val pages = TtsDocumentSource.unitsFromPdfPages(listOf("only page text"))
        assertEquals(0, pages.single().start)

        val markdown = "alpha\n\nbeta"
        val paragraphs = TtsDocumentSource.unitsFromMarkdown(markdown)
        assertEquals(paragraphs.map { it.anchor }, paragraphs.map { it.start })
    }

    @Test
    fun `office blocks read in order with the block index as the anchor`() {
        val blocks = listOf(
            OfficeBlock.Heading("Title", level = 1),
            OfficeBlock.Paragraph(""),
            OfficeBlock.ListItem("Point", marker = "•", level = 0),
            OfficeBlock.Divider,
            OfficeBlock.Image(File("pic.png"), mimeType = "image/png"),
            OfficeBlock.Paragraph("Last"),
        )
        val units = TtsDocumentSource.unitsFromOffice(blocks)
        assertEquals(listOf(0, 2, 5), units.map { it.anchor })
        assertEquals(listOf("Title", "Point", "Last"), units.map { it.text })
    }

    @Test
    fun `office tables read one unit per row and notes gain their byline`() {
        val blocks = listOf(
            OfficeBlock.Table(
                rows = listOf(
                    listOf(cell("a"), cell("b")),
                    listOf(cell("c"), cell("d")),
                ),
            ),
            OfficeBlock.Note(label = "1", text = "A remark", byline = "Ada"),
        )
        val units = TtsDocumentSource.unitsFromOffice(blocks)
        assertEquals(listOf("a b", "c d", "A remark Ada"), units.map { it.text })
        assertEquals(listOf(0, 0, 1), units.map { it.anchor })
    }

    @Test
    fun `the generic entry point dispatches on the format`() {
        assertEquals(
            listOf("hi"),
            TtsDocumentSource.units(DocumentFormat.TEXT, plainTextChunks = listOf("hi")).map { it.text },
        )
        assertTrue(TtsDocumentSource.units(DocumentFormat.UNKNOWN, plainTextChunks = listOf("hi")).isEmpty())
    }

    @Test
    fun `a page or chunk location lands on the first unit at or after it`() {
        val units = listOf(TtsUnit("a", 0), TtsUnit("b", 0), TtsUnit("c", 2), TtsUnit("d", 5))
        val chunk = LocationKind.CHUNK
        assertEquals(0, TtsDocumentSource.startIndexFor(units, ReadingLocation(chunk, 0)))
        assertEquals(2, TtsDocumentSource.startIndexFor(units, ReadingLocation(chunk, 2)))
        // Between known anchors, the next one wins.
        assertEquals(3, TtsDocumentSource.startIndexFor(units, ReadingLocation(chunk, 3)))
    }

    @Test
    fun `a location past the end clamps to the last unit`() {
        val units = listOf(TtsUnit("a", 0), TtsUnit("b", 1))
        assertEquals(1, TtsDocumentSource.startIndexFor(units, ReadingLocation(LocationKind.PAGE, 99)))
    }

    @Test
    fun `a markdown offset lands on the paragraph containing it`() {
        val text = "alpha paragraph\n\nbeta paragraph\n\ngamma paragraph"
        val units = TtsDocumentSource.unitsFromMarkdown(text)
        val mid = text.indexOf("paragraph", startIndex = text.indexOf("beta"))
        assertEquals(1, TtsDocumentSource.startIndexFor(units, ReadingLocation(LocationKind.CHAR, mid)))
        // Before the first paragraph start is the first paragraph.
        assertEquals(0, TtsDocumentSource.startIndexFor(units, ReadingLocation(LocationKind.CHAR, 0)))
    }

    @Test
    fun `an empty document starts at zero`() {
        assertEquals(0, TtsDocumentSource.startIndexFor(emptyList(), ReadingLocation(LocationKind.PAGE, 4)))
    }

    @Test
    fun `a table is not read aloud`() {
        val table = OfficeBlock.Table(listOf(listOf(cell("a"), cell("b"))))

        assertTrue(TtsDocumentSource.units(DocumentFormat.CSV, officeBlocks = listOf(table)).isEmpty())
        // The same blocks in a format that is read aloud are speech.
        assertEquals(listOf("a b"), TtsDocumentSource.units(DocumentFormat.DOCX, officeBlocks = listOf(table)).map { it.text })
    }

    private fun cell(text: String) = io.github.pixelrick420.papyrus.viewer.OfficeCell(text)
}
