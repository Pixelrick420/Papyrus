package io.github.pixelrick420.papyrus.ui.viewer

import android.graphics.Canvas
import android.graphics.Paint
import android.os.SystemClock
import android.text.Spanned
import android.util.TypedValue.COMPLEX_UNIT_PX
import android.view.MotionEvent
import android.view.View.MeasureSpec
import android.view.ViewGroup
import android.widget.TextView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.pixelrick420.papyrus.viewer.MarkdownRenderer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
class MarkdownFoldingTest {

    @Test
    fun tappingAHeadingFoldsAndUnfoldsIt() {
        val view = view("# Heading\nbody\n")
        val folds = mutableListOf<IntRange>()
        val folded = CountDownLatch(2)
        view.movementMethod = GuardedLinkMovementMethod(
            onLink = {},
            onHeadingTap = { folds.add(it); folded.countDown() },
        )

        tap(view, headingOffset(view))
        SystemClock.sleep(LONG_PRESS_MS)
        tap(view, headingOffset(view))

        assertTrue(folded.await(2, TimeUnit.SECONDS))
        assertEquals(2, folds.size)
        assertEquals(folds[0], folds[1])
    }

    @Test
    fun aLinkInsideAHeadingStillOpensTheLink() {
        val view = view("# [Site](https://example.com)\nbody\n")
        val links = mutableListOf<String>()
        val folds = mutableListOf<IntRange>()
        view.movementMethod = GuardedLinkMovementMethod(onLink = links::add, onHeadingTap = folds::add)

        tap(view, view.text.toString().indexOf("Site"))

        assertEquals(listOf("https://example.com"), links)
        assertTrue(folds.isEmpty())
    }

    @Test
    fun aLongPressDoesNotFold() {
        val view = view("# Heading\nbody\n")
        val folds = mutableListOf<IntRange>()
        view.movementMethod = GuardedLinkMovementMethod(onLink = {}, onHeadingTap = folds::add)

        val now = SystemClock.uptimeMillis()
        val (x, y) = headingPoint(view)
        view.onTouchEvent(MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, x, y, 0))
        view.onTouchEvent(MotionEvent.obtain(now, now + LONG_PRESS_MS, MotionEvent.ACTION_UP, x, y, 0))

        assertTrue(folds.isEmpty())
    }

    @Test
    fun aSecondTapCancelsThePendingFoldForZoom() {
        val view = view("# Heading\nbody\n")
        val folds = mutableListOf<IntRange>()
        view.movementMethod = GuardedLinkMovementMethod(onLink = {}, onHeadingTap = folds::add)

        tap(view, headingOffset(view))
        tap(view, headingOffset(view))
        SystemClock.sleep(LONG_PRESS_MS)

        assertTrue(folds.isEmpty())
    }

    @Test
    fun collapsedSectionsKeepEverySourceOffset() {
        val view = view("# Top\nfirst\n\nsecond\n")
        val source = view.text as Spanned
        val section = foldSections(source, source.headingMarks()).single()
        val display = source.collapsed(listOf(Collapse(section.content, ChipSpan())))

        assertEquals(source.length, display.length)
        assertEquals(section.content.first, display.toString().indexOf("\u200B"))
        val after = source.subSequence(section.content.last + 1, source.length).toString()
        assertEquals(after, display.substring(section.content.last + 1))
    }

    private fun view(source: String): TextView {
        val context = InstrumentationRegistry.getInstrumentation().context
        val text = MarkdownRenderer.create(context, source).markwon.toMarkdown(source)
        return TextView(context).apply {
            layoutParams = ViewGroup.LayoutParams(WIDTH, ViewGroup.LayoutParams.WRAP_CONTENT)
            setTextSize(COMPLEX_UNIT_PX, 16f)
            setTextIsSelectable(true)
            setText(text)
            measure(
                MeasureSpec.makeMeasureSpec(WIDTH, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED),
            )
            layout(0, 0, measuredWidth, measuredHeight)
        }
    }

    private fun headingMarks(view: TextView): List<HeadingMark> =
        (view.text as Spanned).headingMarks()

    private fun headingOffset(view: TextView): Int = headingMarks(view).first().start

    private fun headingPoint(view: TextView): Pair<Float, Float> {
        val offset = headingOffset(view)
        val line = view.layout.getLineForOffset(offset)
        val x = (view.layout.getPrimaryHorizontal(offset) +
            view.layout.getPrimaryHorizontal(headingMarks(view).first().end)) / 2f
        val y = (view.layout.getLineTop(line) + view.layout.getLineBottom(line)) / 2f
        return x + view.totalPaddingLeft - view.scrollX to y + view.totalPaddingTop - view.scrollY
    }

    private fun tap(view: TextView, offset: Int) {
        val now = SystemClock.uptimeMillis()
        val line = view.layout.getLineForOffset(offset)
        val x = view.layout.getPrimaryHorizontal(offset) + view.totalPaddingLeft - view.scrollX
        val y = (view.layout.getLineTop(line) + view.layout.getLineBottom(line)) / 2f +
            view.totalPaddingTop - view.scrollY
        view.onTouchEvent(MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, x, y, 0))
        view.onTouchEvent(MotionEvent.obtain(now, now + 40, MotionEvent.ACTION_UP, x, y, 0))
    }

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

    private companion object {
        const val WIDTH = 320
        const val LONG_PRESS_MS = 600L
    }
}
