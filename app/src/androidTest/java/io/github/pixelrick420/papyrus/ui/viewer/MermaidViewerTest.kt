package io.github.pixelrick420.papyrus.ui.viewer

import android.os.SystemClock
import android.text.SpannableString
import android.text.Spanned
import android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
import android.util.TypedValue.COMPLEX_UNIT_PX
import android.view.MotionEvent
import android.view.View.MeasureSpec
import android.view.ViewGroup
import android.widget.TextView
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.pixelrick420.papyrus.R
import io.github.pixelrick420.papyrus.viewer.MermaidCanvas
import io.github.pixelrick420.papyrus.viewer.MermaidFence
import io.github.pixelrick420.papyrus.viewer.MermaidResult
import io.github.pixelrick420.papyrus.viewer.MermaidTextMeasurer
import io.github.pixelrick420.papyrus.viewer.layoutMermaidFences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MermaidViewerTest {

    @get:Rule
    val rule = createComposeRule()

    @Test
    fun theViewerShowsSelectableSourceAndCloses() {
        val source = "graph TD\n  A[Start] --> B[End]"
        var closed = 0
        rule.setContent { MermaidViewer(diagram(source), onClose = { closed++ }) }

        rule.onNodeWithText(text(R.string.viewer_mermaid_show_source)).performClick()
        rule.onNodeWithText(source).assertExists()
        rule.onNodeWithText(text(R.string.viewer_mermaid_hide_source)).performClick()
        rule.onNodeWithText(source).assertDoesNotExist()
        rule.onNodeWithContentDescription(text(R.string.viewer_mermaid_close)).performClick()

        assertEquals(1, closed)
    }

    @Test
    fun systemBackClosesTheViewer() {
        var closed = 0
        var dispatcher: OnBackPressedDispatcher? = null
        rule.setContent {
            dispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
            MermaidViewer(diagram("graph TD\n  A --> B"), onClose = { closed++ })
        }

        rule.runOnUiThread { dispatcher?.onBackPressed() }
        rule.waitUntil(timeoutMillis = 2_000) { closed == 1 }
    }

    @Test
    fun tappingADiagramOpensItsFence() {
        val opened = mutableListOf<Int>()
        val display = withSpan(MermaidDiagramSpan(diagram("graph TD\n  A --> B").picture, 160f, 96f, 7))
        tap(view(display, opened::add), STUB_OFFSET)

        assertEquals(listOf(7), opened)
    }

    @Test
    fun anOverWideDiagramBecomesATappableCard() {
        val source = "graph TD\n  A[\"" + "x".repeat(1_200) + "\"]"
        val fence = MermaidFence(0, source.length, source)
        val result = layoutMermaidFences(listOf(fence), MermaidTextMeasurer()).single()
        assertTrue(result is MermaidResult.Ready)
        val collapse = emptyList<FoldSection>().mermaidCollapsesFor(
            fences = listOf(fence),
            results = listOf(result),
            folded = emptySet(),
            matches = emptyList(),
            availableWidthPx = 300f,
            density = 1f,
            maxHeightPx = 1_200f,
            picture = { error("an over-wide diagram has no inline picture") },
        ).single()
        assertTrue(collapse.span is MermaidCardSpan)

        val opened = mutableListOf<Int>()
        tap(view(withSpan(collapse.span as MermaidTapSpan), opened::add), STUB_OFFSET)
        assertEquals(listOf(0), opened)
    }

    private fun diagram(source: String): MermaidViewerDiagram {
        val fence = MermaidFence(0, source.length, source)
        val result = layoutMermaidFences(listOf(fence), MermaidTextMeasurer()).single() as MermaidResult.Ready
        return MermaidViewerDiagram(source, MermaidCanvas.record(result.scene))
    }

    private fun withSpan(span: MermaidTapSpan): Spanned = SpannableString("before\u200Bafter").apply {
        setSpan(span, STUB_OFFSET, STUB_OFFSET + 1, SPAN_EXCLUSIVE_EXCLUSIVE)
    }

    private fun view(display: Spanned, onDiagramTap: (Int) -> Unit): TextView {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        return TextView(context).apply {
            layoutParams = ViewGroup.LayoutParams(WIDTH, ViewGroup.LayoutParams.WRAP_CONTENT)
            setTextSize(COMPLEX_UNIT_PX, 16f)
            setTextIsSelectable(true)
            movementMethod = GuardedLinkMovementMethod(onLink = {}, onDiagramTap = onDiagramTap)
            text = display
            measure(
                MeasureSpec.makeMeasureSpec(WIDTH, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED),
            )
            layout(0, 0, measuredWidth, measuredHeight)
        }
    }

    private fun tap(view: TextView, offset: Int) {
        val now = SystemClock.uptimeMillis()
        val line = view.layout.getLineForOffset(offset)
        val x = view.layout.getPrimaryHorizontal(offset) + view.totalPaddingLeft - view.scrollX
        val y = (view.layout.getLineTop(line) + view.layout.getLineBottom(line)) / 2f +
            view.totalPaddingTop - view.scrollY
        view.onTouchEvent(MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, x, y, 0))
        view.onTouchEvent(MotionEvent.obtain(now, now, MotionEvent.ACTION_UP, x, y, 0))
    }

    private fun text(id: Int): String = InstrumentationRegistry.getInstrumentation().targetContext.getString(id)

    private companion object {
        const val WIDTH = 600
        const val STUB_OFFSET = 6
    }
}
