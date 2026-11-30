package io.github.pixelrick420.papyrus.ui.viewer

import android.graphics.Canvas
import android.graphics.Paint
import android.text.Spanned
import android.view.accessibility.AccessibilityNodeProvider
import android.widget.TextView
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import build.raft.mermaid.layout.LayoutScene
import io.github.pixelrick420.papyrus.R
import io.github.pixelrick420.papyrus.viewer.MarkdownRenderer
import io.github.pixelrick420.papyrus.viewer.MermaidResult
import io.github.pixelrick420.papyrus.viewer.MermaidTextMeasurer
import io.github.pixelrick420.papyrus.viewer.accessibilityLabel
import io.github.pixelrick420.papyrus.viewer.findMermaidFences
import io.github.pixelrick420.papyrus.viewer.layoutMermaidFences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MermaidSemanticsTest {

    @get:Rule
    val rule = createComposeRule()

    @Test
    fun explicitAccessibilityTextBecomesTheDiagramLabel() {
        val fixture = fixture(
            """
            ```mermaid
            graph TD
              accTitle: Release flow
              accDescr: Start to finish
              A --> B
            ```
            """.trimIndent(),
        )

        rule.runOnUiThread {
            val provider = fixture.view.accessibilityNodeProvider
            assertEquals(1, provider.childCountOfHost())
            val diagram = provider.node(0)
            assertEquals("Release flow. Start to finish", diagram?.contentDescription?.toString())
            assertTrue(diagram?.isClickable == true)
        }
    }

    @Test
    fun aDiagramWithoutAccessibilityTextListsItsVisibleLabels() {
        val fixture = fixture("```mermaid\ngraph TD\n  A[Start] --> B[End]\n```")

        rule.runOnUiThread {
            val label = fixture.view.accessibilityNodeProvider.node(0)?.contentDescription?.toString().orEmpty()
            assertTrue(label.startsWith("Diagram:"))
            assertTrue(label.contains("Start"))
            assertTrue(label.contains("End"))
        }
    }

    @Test
    fun aLongDiagramLabelIsClipped() {
        val scene = LayoutScene(10.0, 10.0, emptyList(), accessibilityTitle = "x".repeat(400))

        val label = scene.accessibilityLabel("Diagram")

        assertEquals(240, label.length)
        assertTrue(label.endsWith("…"))
    }

    @Test
    fun headingsImagesAndDiagramsAppearInDocumentOrder() {
        val fixture = fixture(
            """
            # Map

            ![Logo](https://example.com/logo.png)

            ```mermaid
            graph TD
              accTitle: Release flow
              A --> B
            ```
            """.trimIndent(),
        )

        rule.runOnUiThread {
            val provider = fixture.view.accessibilityNodeProvider
            assertEquals(3, provider.childCountOfHost())
            assertEquals("Map", provider.node(0)?.text?.toString())
            assertEquals("Logo", provider.node(1)?.contentDescription?.toString())
            assertEquals("Release flow", provider.node(2)?.contentDescription?.toString())
        }
    }

    @Test
    fun clickingADiagramOpensItsFence() {
        val fixture = fixture(
            """
            ```mermaid
            graph TD
              accTitle: Release flow
              A --> B
            ```
            """.trimIndent(),
        )

        rule.runOnUiThread {
            assertTrue(
                fixture.view.accessibilityNodeProvider.performAction(
                    0,
                    AccessibilityNodeInfoCompat.ACTION_CLICK,
                    null,
                ),
            )
        }
        assertEquals(listOf(0), fixture.opened)
    }

    @Test
    fun aDiagramInsideAClosedSectionIsNotExposed() {
        val source = """
            # One

            ```mermaid
            graph TD
              accTitle: Release flow
              A --> B
            ```

            # Two
            tail
        """.trimIndent()
        val fixture = fixture(source, folded = setOf(0))

        rule.runOnUiThread {
            val provider = fixture.view.accessibilityNodeProvider
            assertEquals(2, provider.childCountOfHost())
            assertEquals("One", provider.node(0)?.text?.toString())
            assertEquals("Two", provider.node(1)?.text?.toString())
        }
    }

    private fun fixture(source: String, folded: Set<Int> = emptySet()): Fixture {
        val opened = mutableListOf<Int>()
        lateinit var view: TextView
        rule.setContent {
            AndroidView(
                factory = { context ->
                    val result = MarkdownRenderer.create(context, source)
                    val original = result.markwon.toMarkdown(source)
                    val fences = findMermaidFences(original)
                    val applied = layoutMermaidFences(fences, MermaidTextMeasurer())
                    val sections = foldSections(original, original.headingMarks())
                    val shown = folded.openForFind(emptyList(), sections)
                    val state = MarkdownViewState<Spanned>()
                    val metrics = context.resources.displayMetrics
                    val collapses = sections.collapsesFor(shown) { TestChipSpan() } +
                        sections.mermaidCollapsesFor(
                            fences = fences,
                            results = applied,
                            folded = shown,
                            matches = emptyList(),
                            availableWidthPx = metrics.widthPixels.toFloat(),
                            density = metrics.density,
                            maxHeightPx = metrics.heightPixels * 2f,
                            picture = state::mermaidPicture,
                        )
                    val fallback = context.getString(R.string.viewer_mermaid_title)
                    val semantics = collapses.mapNotNull { collapse ->
                        val span = collapse.span as? MermaidTapSpan ?: return@mapNotNull null
                        val scene = (applied.getOrNull(span.fenceIndex) as? MermaidResult.Ready)?.scene
                            ?: return@mapNotNull null
                        DiagramSemantic(collapse.range, span.fenceIndex, scene.accessibilityLabel(fallback))
                    }
                    val display = original.collapsed(collapses)
                    TextView(context).apply {
                        setTextIsSelectable(true)
                        text = display
                        exposeMarkdownSemantics(
                            sections = { sections },
                            folded = { folded },
                            diagrams = { semantics },
                            onDiagram = { index -> opened += index },
                        )
                        view = this
                    }
                },
            )
        }
        rule.waitForIdle()
        return Fixture(view, opened)
    }

    private fun AccessibilityNodeProvider?.childCountOfHost(): Int =
        this?.createAccessibilityNodeInfo(AccessibilityNodeProvider.HOST_VIEW_ID)
            ?.let { AccessibilityNodeInfoCompat.wrap(it).childCount } ?: -1

    private fun AccessibilityNodeProvider?.node(id: Int): AccessibilityNodeInfoCompat? =
        this?.createAccessibilityNodeInfo(id)?.let { AccessibilityNodeInfoCompat.wrap(it) }

    private class TestChipSpan : CollapsedSpan() {
        override fun getSize(
            paint: Paint,
            text: CharSequence?,
            start: Int,
            end: Int,
            fm: Paint.FontMetricsInt?,
        ) = 40

        override fun draw(
            canvas: Canvas,
            text: CharSequence?,
            start: Int,
            end: Int,
            x: Float,
            top: Int,
            y: Int,
            bottom: Int,
            paint: Paint,
        ) = Unit
    }

    private class Fixture(
        val view: TextView,
        val opened: MutableList<Int>,
    )
}
