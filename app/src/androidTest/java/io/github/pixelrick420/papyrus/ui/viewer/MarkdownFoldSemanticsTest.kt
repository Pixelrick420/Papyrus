package io.github.pixelrick420.papyrus.ui.viewer

import android.graphics.Canvas
import android.graphics.Paint
import android.text.Spanned
import android.view.accessibility.AccessibilityNodeProvider
import android.widget.TextView
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.pixelrick420.papyrus.viewer.MarkdownRenderer
import io.noties.markwon.core.spans.LinkSpan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MarkdownFoldSemanticsTest {

    @get:Rule
    val rule = createComposeRule()

    private val source = """
        # One
        alpha
        ## Hidden
        beta
        # [Two](https://example.com)
        gamma
    """.trimIndent()

    @Test
    fun aCollapsedHeadingExposesExpandStateAndHiddenHeadingsAreGone() {
        val fixture = fixture()
        rule.runOnUiThread { fixture.setFolded(setOf(0)) }

        rule.runOnUiThread {
            val provider = fixture.view.accessibilityNodeProvider
            val heading = provider.node(0)

            assertEquals(2, provider.childCountOfHost())
            assertEquals("One", heading?.text?.toString())
            assertTrue(heading?.isHeading == true)
            assertTrue(heading?.stateDescription?.contains("collapsed") == true)
            assertTrue(heading?.stateDescription?.contains("hidden") == true)
            assertTrue(heading.hasAction(AccessibilityNodeInfoCompat.ACTION_EXPAND))
        }
    }

    @Test
    fun expandingRestoresHiddenHeadingsAndCollapsingHidesThemAgain() {
        val fixture = fixture()
        rule.runOnUiThread { fixture.setFolded(setOf(0)) }

        rule.runOnUiThread {
            assertTrue(
                fixture.view.accessibilityNodeProvider.performAction(
                    0,
                    AccessibilityNodeInfoCompat.ACTION_EXPAND,
                    null,
                ),
            )
        }
        assertEquals(emptySet<Int>(), fixture.folded.value)
        rule.waitForIdle()
        rule.runOnUiThread {
            val provider = fixture.view.accessibilityNodeProvider
            assertEquals(3, provider.childCountOfHost())
            assertTrue(provider.node(0).hasAction(AccessibilityNodeInfoCompat.ACTION_COLLAPSE))

            assertTrue(provider.performAction(0, AccessibilityNodeInfoCompat.ACTION_COLLAPSE, null))
        }
        assertEquals(setOf(0), fixture.folded.value)
        rule.waitForIdle()
        rule.runOnUiThread { assertEquals(2, fixture.view.accessibilityNodeProvider.childCountOfHost()) }
    }

    @Test
    fun aLinkInAFoldedHeadingIsStillInTheText() {
        val fixture = fixture()
        rule.runOnUiThread { fixture.setFolded(setOf(0)) }

        rule.runOnUiThread {
            val text = fixture.view.text as Spanned
            val links = text.getSpans(0, text.length, LinkSpan::class.java)
            assertTrue(links.isNotEmpty())
            assertEquals(
                "Two",
                text.subSequence(text.getSpanStart(links.first()), text.getSpanEnd(links.first())).toString(),
            )
        }
    }

    private fun fixture(): Fixture {
        val folded = mutableStateOf(emptySet<Int>())
        lateinit var view: TextView
        lateinit var original: Spanned
        lateinit var sections: List<FoldSection>
        lateinit var show: (Set<Int>) -> Unit
        rule.setContent {
            AndroidView(
                factory = { context ->
                    val result = MarkdownRenderer.create(context, source)
                    original = result.markwon.toMarkdown(source)
                    sections = foldSections(source, original.headingMarks())
                    show = { ids ->
                        folded.value = ids
                        view.text = original.collapsed(sections.collapsesFor(ids) { ChipSpan() })
                        view.refreshMarkdownSemantics()
                    }
                    TextView(context).apply {
                        setTextIsSelectable(true)
                        exposeMarkdownSemantics(
                            sections = { sections },
                            folded = { folded.value },
                            onFold = { heading ->
                                val section = sections.first { it.heading == heading }
                                val next = if (section.id in folded.value) {
                                    folded.value - section.id
                                } else {
                                    folded.value + section.id
                                }
                                show(next)
                            },
                        )
                        view = this
                    }
                },
            )
        }
        rule.waitForIdle()
        return Fixture(view, folded, show)
    }

    private fun AccessibilityNodeProvider?.childCountOfHost(): Int =
        this?.createAccessibilityNodeInfo(AccessibilityNodeProvider.HOST_VIEW_ID)
            ?.let { AccessibilityNodeInfoCompat.wrap(it).childCount } ?: -1

    private fun AccessibilityNodeProvider?.node(id: Int): AccessibilityNodeInfoCompat? =
        this?.createAccessibilityNodeInfo(id)?.let { AccessibilityNodeInfoCompat.wrap(it) }

    private fun AccessibilityNodeInfoCompat?.hasAction(action: Int): Boolean =
        this?.unwrap()?.actionList?.any { it.id == action } == true

    private class ChipSpan : CollapsedSpan() {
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
        val folded: MutableState<Set<Int>>,
        val setFolded: (Set<Int>) -> Unit,
    )
}
