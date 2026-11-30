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
import androidx.test.platform.app.InstrumentationRegistry
import io.github.pixelrick420.papyrus.viewer.MarkdownFootnotes
import io.github.pixelrick420.papyrus.viewer.MarkdownRenderer
import io.github.pixelrick420.papyrus.viewer.MermaidFence
import io.github.pixelrick420.papyrus.viewer.MermaidResult
import io.github.pixelrick420.papyrus.viewer.MermaidTextMeasurer
import io.github.pixelrick420.papyrus.viewer.findMermaidFences
import io.github.pixelrick420.papyrus.viewer.layoutMermaidFences
import io.noties.markwon.Markwon
import io.noties.markwon.core.spans.HeadingSpan
import io.noties.markwon.core.spans.LinkSpan
import io.noties.markwon.ext.tables.TableRowSpan
import io.noties.markwon.image.AsyncDrawableSpan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MarkdownEverythingTest {

    @get:Rule
    val rule = createComposeRule()

    @Test
    fun everyFeatureSurvivesFoldingFindAndDiagrams() {
        val fixture = fixture()
        val headings = fixture.original.spansOf<HeadingSpan>().map { fixture.original.rangeOf(it) }
        val links = fixture.original.spansOf<LinkSpan>()
        val details = fixture.section("Details")
        val before = fixture.original.toString()

        assertEquals(2, fixture.fences.size)
        assertEquals(1, fixture.results.count { it is MermaidResult.Ready })
        assertEquals(1, fixture.results.count { it is MermaidResult.Skipped })
        assertEquals(2, fixture.original.spansOf<AsyncDrawableSpan>().size)
        assertTrue(links.any { link -> headings.any { it.contains(fixture.original.getSpanStart(link)) } })
        assertTrue(fixture.original.spansOf<TableRowSpan>().isNotEmpty())
        assertTrue(fixture.source.contains("\$\$cellFormula\$\$"))

        val matches = findMatchRanges(fixture.original, "NestedNeedle")
        listOf(
            fixture.render(),
            fixture.render(setOf(details.id)),
            fixture.render(setOf(details.id), matches),
        ).forEach { display ->
            assertEquals(fixture.rendered.length, display.length)
            assertEquals(fixture.rendered.toString(), fixture.view.source?.toString())
        }
        assertEquals(before, fixture.original.toString())
    }

    @Test
    fun aClosedSectionKeepsTheOffsetsOnBothSides() {
        val fixture = fixture()
        val details = fixture.section("Details")
        val display = fixture.render(setOf(details.id))
        val after = details.content.last + 1

        assertEquals(
            fixture.original.subSequence(0, details.content.first).toString(),
            display.subSequence(0, details.content.first).toString(),
        )
        assertEquals(
            fixture.original.subSequence(after, fixture.original.length).toString(),
            display.subSequence(after, display.length).toString(),
        )
    }

    @Test
    fun findOpensOnlyMatchingSectionsAndClosingItRestoresTheFolds() {
        val fixture = fixture()
        val details = fixture.section("Details")
        val nested = fixture.section("Nested")
        val more = fixture.section("More")
        val stored = setOf(details.id, nested.id, more.id)

        val closed = fixture.render(stored).foldRanges<TestChipSpan>()
        val found = fixture.render(stored, findMatchRanges(fixture.original, "NestedNeedle"))
            .foldRanges<TestChipSpan>()
        val restored = fixture.render(stored).foldRanges<TestChipSpan>()

        assertTrue(closed.any { it.first == details.content.first })
        assertTrue(closed.any { it.first == more.content.first })
        assertFalse(found.any { it.first == details.content.first })
        assertTrue(found.any { it.first == more.content.first })
        assertEquals(closed, restored)
    }

    @Test
    fun aFootnoteTargetIsRevealedInsideAClosedSection() {
        val fixture = fixture()
        val footnotes = fixture.section("Footnotes")
        val links = fixture.original.spansOf<LinkSpan>().map { fixture.original.getSpanStart(it) to it.link }
        val target = MarkdownFootnotes.target(links, "#fn-note")
            ?: error("the footnote reference has no target")

        assertTrue(links.any { it.second == "#fn-note" })
        assertTrue(footnotes.content.contains(target))
        assertEquals(emptySet<Int>(), setOf(footnotes.id).revealing(listOf(target), fixture.sections))
    }

    @Test
    fun formulasReturnAfterAFoldAndAFindRebuild() {
        val fixture = fixture()
        val nested = fixture.section("Nested")
        val open = fixture.render().spansOf<LatexPlaceholderSpan>().size
        val closed = fixture.render(setOf(nested.id)).spansOf<LatexPlaceholderSpan>().size
        val found = fixture.render(setOf(nested.id), findMatchRanges(fixture.original, "NestedNeedle"))
            .spansOf<LatexPlaceholderSpan>().size

        assertEquals(2, open)
        assertTrue(closed < open)
        assertEquals(open, found)
    }

    @Test
    fun everyCollapsedRangeDrawsOnce() {
        val fixture = fixture()
        val more = fixture.section("More")
        val footnotes = fixture.section("Footnotes")
        val spans = mutableListOf<RecordingSpan>()

        val display = fixture.render(
            folded = setOf(more.id, footnotes.id),
            foldSpan = { RecordingSpan().also(spans::add) },
            diagramSpan = { RecordingSpan().also(spans::add) },
        )
        val applied = display.spansOf<RecordingSpan>()

        assertEquals(spans.size, applied.size)
        rule.runOnUiThread {
            val view = fixture.view
            assertTrue(view.width > 0 && view.height > 0)
            val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            spans.forEach { it.draws = 0 }
            view.draw(Canvas(bitmap))
            spans.forEach { span ->
                val range = display.rangeOf(span)
                assertTrue("range=$range has one metric run", display.hasOneMetricRun(range.first, range.last + 1))
                assertEquals("range=$range drew ${span.draws} times", 1, span.draws)
            }
        }
    }

    private fun fixture(): Fixture {
        lateinit var view: MarkdownTextView
        lateinit var markwon: Markwon
        lateinit var source: String
        lateinit var original: Spanned
        lateinit var rendered: Spanned
        lateinit var show: (
            Set<Int>,
            List<IntRange>,
            (FoldSection) -> CollapsedSpan,
            ((Collapse) -> CollapsedSpan)?,
        ) -> Spanned
        lateinit var fences: List<MermaidFence>
        lateinit var results: List<MermaidResult>
        lateinit var sections: List<FoldSection>
        var density = 1f
        var maxHeight = 0f

        val raw = InstrumentationRegistry.getInstrumentation().context.assets
            .open("markdown/everything.md").bufferedReader().use { it.readText() }
        source = MarkdownFootnotes.transform(raw, "Footnotes")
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

                    show = { folded, matches, foldFactory, diagramFactory ->
                        val shown = folded.openForFind(matches, sections)
                        val folds = sections.collapsesFor(shown, foldFactory)
                        val diagrams = sections.mermaidCollapsesFor(
                            fences = fences,
                            results = results,
                            folded = shown,
                            matches = matches,
                            availableWidthPx = view.width.toFloat(),
                            density = density,
                            maxHeightPx = maxHeight,
                            picture = state::mermaidPicture,
                        ).map { collapse ->
                            if (diagramFactory == null) collapse else collapse.copy(span = diagramFactory(collapse))
                        }
                        val display = rendered.collapsed(folds + diagrams)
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
        return Fixture(view, source, original, rendered, fences, results, sections, density, maxHeight, show)
    }

    private fun Fixture.render(
        folded: Set<Int> = emptySet(),
        matches: List<IntRange> = emptyList(),
        foldSpan: (FoldSection) -> CollapsedSpan = { TestChipSpan() },
        diagramSpan: ((Collapse) -> CollapsedSpan)? = null,
    ): Spanned {
        lateinit var display: Spanned
        rule.runOnUiThread { display = show(folded, matches, foldSpan, diagramSpan) }
        rule.waitForIdle()
        return display
    }

    private fun Fixture.section(label: String): FoldSection = sections.first { section ->
        original.subSequence(section.heading).contains(label)
    }

    private inline fun <reified T : Any> Spanned.spansOf(): List<T> =
        getSpans(0, length, T::class.java).toList()

    private fun Spanned.rangeOf(span: Any): IntRange = getSpanStart(span) until getSpanEnd(span)

    private inline fun <reified T : Any> Spanned.foldRanges(): List<IntRange> =
        spansOf<T>().map { span -> rangeOf(span) }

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

    private class RecordingSpan : CollapsedSpan() {
        var draws = 0

        override fun getSize(
            paint: Paint,
            text: CharSequence?,
            start: Int,
            end: Int,
            fm: Paint.FontMetricsInt?,
        ): Int {
            fm?.let {
                it.ascent = 0
                it.descent = 40
                it.top = 0
                it.bottom = 40
            }
            return 120
        }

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
        ) {
            draws++
        }
    }

    private class Fixture(
        val view: MarkdownTextView,
        val source: String,
        val original: Spanned,
        val rendered: Spanned,
        val fences: List<MermaidFence>,
        val results: List<MermaidResult>,
        val sections: List<FoldSection>,
        val density: Float,
        val maxHeight: Float,
        val show: (
            Set<Int>,
            List<IntRange>,
            (FoldSection) -> CollapsedSpan,
            ((Collapse) -> CollapsedSpan)?,
        ) -> Spanned,
    )

    private companion object {
        const val FIXTURE_WIDTH_DP = 600
    }
}
