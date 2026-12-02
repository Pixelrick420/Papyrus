package io.github.pixelrick420.papyrus.ui.viewer

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.text.Spanned
import android.util.TypedValue
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.pixelrick420.papyrus.viewer.MarkdownRenderer
import io.github.pixelrick420.papyrus.viewer.MermaidFence
import io.github.pixelrick420.papyrus.viewer.MermaidResult
import io.github.pixelrick420.papyrus.viewer.MermaidTextMeasurer
import io.github.pixelrick420.papyrus.viewer.findMermaidFences
import io.github.pixelrick420.papyrus.viewer.layoutMermaidFences
import io.noties.markwon.Markwon
import io.noties.markwon.core.spans.CodeBlockSpan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MarkdownMermaidTest {

    @get:Rule
    val rule = createComposeRule()

    @Test
    fun aReadyFenceCollapsesOnceAndStillDrawsAtANarrowerWidth() {
        val fixture = fixture("before\n\n```mermaid\ngraph TD\n  A[Start] --> B[End]\n```\n\nafter")
        val wide = fixture.render(emptySet(), emptyList(), fixture.results, fixture.view.width.toFloat(), fixture.maxHeight)
        val diagram = wide.getSpans(0, wide.length, MermaidDiagramSpan::class.java).single()

        assertEquals(fixture.rendered.length, wide.length)
        assertTrue(wide.getSpans(0, wide.length, CodeBlockSpan::class.java).isEmpty())
        assertTrue(diagram.width <= fixture.view.width)
        assertInk(fixture.view, wide)

        val scene = (fixture.results.single() as MermaidResult.Ready).scene
        val narrow = fixture.render(
            emptySet(),
            emptyList(),
            fixture.results,
            scene.width.toFloat() * fixture.density * 0.75f,
            fixture.maxHeight,
        )
        val scaled = narrow.getSpans(0, narrow.length, MermaidDiagramSpan::class.java).single()
        assertTrue(scaled.width < diagram.width)
        assertEquals(1, narrow.getSpans(0, narrow.length, MermaidDiagramSpan::class.java).size)
    }

    @Test
    fun skippedFencesRemainCodeBlocks() {
        val huge = "graph TD\n" + "A --> B\n".repeat(600)
        val fixture = fixture("```mermaid\nnot a diagram at all\n```\n\n```mermaid\n$huge\n```")
        val display = fixture.render(emptySet(), emptyList(), fixture.results, fixture.view.width.toFloat(), fixture.maxHeight)

        assertEquals(2, fixture.results.size)
        assertTrue(fixture.results.all { it is MermaidResult.Skipped })
        assertTrue(display.getSpans(0, display.length, MermaidDiagramSpan::class.java).isEmpty())
        assertEquals(2, display.getSpans(0, display.length, CodeBlockSpan::class.java).size)
        assertEquals(fixture.rendered.length, display.length)
    }

    @Test
    fun aDiagramInsideAClosedFoldAppearsAfterOpening() {
        val fixture = fixture(
            "# One\n\n```mermaid\ngraph TD\n  A --> B\n```\n\n# Two\ntail",
        )
        val closed = fixture.render(setOf(0), emptyList(), fixture.results, fixture.view.width.toFloat(), fixture.maxHeight)
        assertTrue(closed.getSpans(0, closed.length, MermaidDiagramSpan::class.java).isEmpty())
        assertTrue(closed.getSpans(0, closed.length, CollapsedSpan::class.java).isNotEmpty())

        val open = fixture.render(emptySet(), emptyList(), fixture.results, fixture.view.width.toFloat(), fixture.maxHeight)
        assertEquals(1, open.getSpans(0, open.length, MermaidDiagramSpan::class.java).size)
        assertEquals(1, open.getSpans(0, open.length, CollapsedSpan::class.java).size)
    }

    @Test
    fun aFormulaOutsideTheDiagramStillKeepsItsPlaceholder() {
        val fixture = fixture(
            "before \$\$x+1\$\$\n\n```mermaid\ngraph TD\n  A[\"Cost \$\$y\$\$\"] --> B\n```",
        )
        val display = fixture.render(emptySet(), emptyList(), fixture.results, fixture.view.width.toFloat(), fixture.maxHeight)
        val fence = fixture.fences.single()
        val placeholders = display.getSpans(0, display.length, LatexPlaceholderSpan::class.java)

        assertEquals(1, placeholders.size)
        assertTrue(display.getSpanStart(placeholders.first()) < fence.start)
        assertEquals(1, display.getSpans(0, display.length, MermaidDiagramSpan::class.java).size)
    }

    @Test
    fun aFindMatchKeepsItsDiagramExpanded() {
        val fixture = fixture("```mermaid\ngraph TD\n  A[FindMe] --> B\n```")
        val matches = findMatchRanges(fixture.original, "FindMe")
        assertTrue(matches.isNotEmpty())

        val found = fixture.render(emptySet(), matches, fixture.results, fixture.view.width.toFloat(), fixture.maxHeight)
        assertTrue(found.getSpans(0, found.length, MermaidDiagramSpan::class.java).isEmpty())
        assertTrue(found.getSpans(0, found.length, CodeBlockSpan::class.java).isNotEmpty())

        val idle = fixture.render(emptySet(), emptyList(), fixture.results, fixture.view.width.toFloat(), fixture.maxHeight)
        assertEquals(1, idle.getSpans(0, idle.length, MermaidDiagramSpan::class.java).size)
    }

    private fun fixture(source: String): Fixture {
        lateinit var view: MarkdownTextView
        lateinit var markwon: Markwon
        lateinit var original: Spanned
        lateinit var rendered: Spanned
        lateinit var show: (Set<Int>, List<IntRange>, List<MermaidResult>, Float, Float) -> Spanned
        lateinit var fences: List<MermaidFence>
        lateinit var results: List<MermaidResult>
        lateinit var sections: List<FoldSection>
        var density = 1f
        var maxHeight = 0f

        rule.setContent {
            AndroidView(
                modifier = Modifier.width(FIXTURE_WIDTH_DP.dp),
                factory = { context ->
                    val result = MarkdownRenderer.create(context, source)
                    markwon = result.markwon
                    original = markwon.toMarkdown(source)
                    rendered = original.withLatexPlaceholders(result.latexFactory)
                    fences = findMermaidFences(original)
                    results = layoutMermaidFences(fences, MermaidTextMeasurer())
                    sections = foldSections(original, original.headingMarks())
                    val metrics = context.resources.displayMetrics
                    density = metrics.density
                    maxHeight = metrics.heightPixels * 2f
                    val state = MarkdownViewState<Spanned>()

                    show = { folded, matches, applied, widthPx, maxHeightPx ->
                        val shown = folded.openForFind(matches, sections)
                        val collapses = sections.collapsesFor(shown) { TestChipSpan() } +
                            sections.mermaidCollapsesFor(
                                fences = fences,
                                results = applied,
                                folded = shown,
                                matches = matches,
                                availableWidthPx = widthPx,
                                density = density,
                                maxHeightPx = maxHeightPx,
                                picture = state::mermaidPicture,
                            )
                        val display = rendered.collapsed(collapses)
                        view.source = rendered
                        markwon.setParsedMarkdown(view, display)
                        display
                    }

                    MarkdownTextView(context).apply {
                        setTextSize(TypedValue.COMPLEX_UNIT_PX, 16f * density)
                        setTextIsSelectable(true)
                        view = this
                    }
                },
            )
        }
        rule.waitForIdle()
        return Fixture(view, original, rendered, fences, results, show, density, maxHeight)
    }

    private fun Fixture.render(
        folded: Set<Int>,
        matches: List<IntRange>,
        results: List<MermaidResult>,
        widthPx: Float,
        maxHeightPx: Float,
    ): Spanned {
        lateinit var display: Spanned
        rule.runOnUiThread { display = show(folded, matches, results, widthPx, maxHeightPx) }
        rule.waitForIdle()
        return display
    }

    private fun assertInk(view: MarkdownTextView, display: Spanned) {
        assertTrue(view.width > 0 && view.height > 0)
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        rule.runOnUiThread { view.draw(canvas) }
        val diagram = display.getSpans(0, display.length, MermaidDiagramSpan::class.java).single()
        val line = view.layout.getLineForOffset(display.getSpanStart(diagram))
        val top = view.layout.getLineTop(line).coerceAtLeast(0)
        val bottom = (top + diagram.height).coerceAtMost(view.height)
        val width = diagram.width.coerceAtMost(view.width)
        assertTrue("the diagram has no room to draw", bottom > top && width > 0)
        val pixels = IntArray(width * (bottom - top))
        bitmap.getPixels(pixels, 0, width, 0, top, width, bottom - top)
        assertTrue("the diagram drew only one colour", pixels.toSet().size > 1)
    }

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
        val view: MarkdownTextView,
        val original: Spanned,
        val rendered: Spanned,
        val fences: List<MermaidFence>,
        val results: List<MermaidResult>,
        val show: (Set<Int>, List<IntRange>, List<MermaidResult>, Float, Float) -> Spanned,
        val density: Float,
        val maxHeight: Float,
    )

    private companion object {
        const val FIXTURE_WIDTH_DP = 600
    }
}
