package io.github.pixelrick420.papyrus.viewer

import android.text.Spanned
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MermaidDetectionTest {

    @Test
    fun onlyMermaidFencesGetTheMarkerAndTheTextStaysTheSame() {
        val mermaid = render("```mermaid\ngraph TD\n  A --> B\n```")
        val code = render("```kotlin\ngraph TD\n  A --> B\n```")

        assertEquals(1, mermaid.getSpans(0, mermaid.length, MermaidFenceSpan::class.java).size)
        assertEquals(0, code.getSpans(0, code.length, MermaidFenceSpan::class.java).size)
        assertEquals(code.toString(), mermaid.toString())
        assertTrue(mermaid.toString().startsWith("\u00a0\ngraph TD\n  A --> B\n\u00a0"))
        assertEquals("graph TD\n  A --> B\n", findMermaidFences(mermaid).single().source)
    }

    @Test
    fun theInfoStringUsesOnlyItsFirstWord() {
        val accepted = render("```MERMAID flowchart\ngraph TD\n  A --> B\n```")
        val rejected = render("```mermaid-js\ngraph TD\n  A --> B\n```")

        assertEquals(1, accepted.getSpans(0, accepted.length, MermaidFenceSpan::class.java).size)
        assertEquals(0, rejected.getSpans(0, rejected.length, MermaidFenceSpan::class.java).size)
    }

    @Test
    fun quotedAndListFencesAreFound() {
        val quoted = render("> ```mermaid\n> graph TD\n>   A --> B\n> ```\n")
        val listed = render("- item\n  ```mermaid\n  graph TD\n    A --> B\n  ```\n")

        assertEquals("graph TD\nA --> B", normalize(findMermaidFences(quoted).single().source))
        assertEquals("graph TD\nA --> B", normalize(findMermaidFences(listed).single().source))
    }

    private fun render(source: String): Spanned {
        val context = InstrumentationRegistry.getInstrumentation().context
        return MarkdownRenderer.create(context, source).markwon.toMarkdown(source)
    }

    private fun normalize(source: String): String = source.trim().lines().joinToString("\n") { it.trim() }
}
