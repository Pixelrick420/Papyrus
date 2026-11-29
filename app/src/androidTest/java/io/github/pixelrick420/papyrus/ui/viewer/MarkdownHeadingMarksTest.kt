package io.github.pixelrick420.papyrus.ui.viewer

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.pixelrick420.papyrus.viewer.MarkdownRenderer
import io.noties.markwon.core.spans.HeadingSpan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MarkdownHeadingMarksTest {

    @Test
    fun headingsInsideQuotesAndListsAreSkipped() {
        val source = """
            # Top
            body
            ## Nested
            more
            > # Quoted
            - # Bulleted
            1. # Numbered
            - [ ] # Task
        """.trimIndent()
        val context = InstrumentationRegistry.getInstrumentation().context
        val text = MarkdownRenderer.create(context, source).markwon.toMarkdown(source)
        val labels = text.getSpans(0, text.length, HeadingSpan::class.java)
            .map { text.subSequence(text.getSpanStart(it), text.getSpanEnd(it)).toString().trim() }

        assertTrue(labels.contains("Quoted"))
        assertTrue(labels.contains("Bulleted"))
        assertTrue(labels.contains("Numbered"))
        assertEquals(
            listOf("Top", "Nested"),
            text.headingMarks().map { text.subSequence(it.start, it.end).toString().trim() },
        )
    }
}
