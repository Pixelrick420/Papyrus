package io.github.pixelrick420.papyrus.tts

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.pixelrick420.papyrus.data.LocationKind
import io.github.pixelrick420.papyrus.data.ReadingLocation
import io.github.pixelrick420.papyrus.viewer.MarkdownRenderer
import io.github.pixelrick420.papyrus.viewer.MermaidResult
import io.github.pixelrick420.papyrus.viewer.MermaidTextMeasurer
import io.github.pixelrick420.papyrus.viewer.findMermaidFences
import io.github.pixelrick420.papyrus.viewer.layoutMermaidFences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MarkdownTtsSkipTest {

    @Test
    fun readFromHereJustBeforeADiagramSkipsItsSource() {
        val source = "Intro\n\n```mermaid\ngraph TD\n  accTitle: Release flow\n  A --> B\n```\n\nAfter"
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val text = MarkdownRenderer.create(context, source).markwon.toMarkdown(source)
        val fences = findMermaidFences(text)
        val fence = fences.single()
        val results = layoutMermaidFences(fences, MermaidTextMeasurer())
        assertTrue(results.single() is MermaidResult.Ready)

        val units = TtsDocumentSource.unitsFromMarkdown(text.toString(), listOf(fence.start until fence.end))
        assertEquals(listOf("Intro", "After"), units.map { it.text })

        val here = TtsDocumentSource.startIndexFor(units, ReadingLocation(LocationKind.CHAR, fence.start - 1))
        assertEquals(0, here)
        assertEquals("After", units[here + 1].text)
    }
}
