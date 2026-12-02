package io.github.pixelrick420.papyrus.ui.viewer

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.text.SpannableString
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
import android.text.StaticLayout
import android.text.TextPaint
import android.text.Layout.Alignment.ALIGN_NORMAL
import android.text.style.StyleSpan
import android.text.style.URLSpan
import android.util.TypedValue.COMPLEX_UNIT_PX
import android.view.View.MeasureSpec
import android.widget.TextView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.noties.markwon.core.MarkwonTheme
import io.noties.markwon.core.spans.CodeBlockSpan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MarkdownCollapseTest {

    @Test
    fun twentyLinesBecomeOneDrawnLine() {
        val body = body()
        val span = RecordingSpan()
        val text = SpannableString("$body\nafter").collapsed(listOf(Collapse(0 until body.length, span)))

        assertOneRun(text, span, 2)
        assertTrue(text.hasOneMetricRun(0, body.length))
    }

    @Test
    fun metricSpansInsideTheRangeDoNotSplitIt() {
        val body = body()
        val raw = SpannableStringBuilder(body)
        raw.setSpan(StyleSpan(android.graphics.Typeface.BOLD), 0, 6, SPAN_EXCLUSIVE_EXCLUSIVE)
        raw.setSpan(URLSpan("https://example.com"), 7, 14, SPAN_EXCLUSIVE_EXCLUSIVE)
        val theme = MarkwonTheme.builderWithDefaults(context()).build()
        raw.setSpan(CodeBlockSpan(theme), 15, 30, SPAN_EXCLUSIVE_EXCLUSIVE)
        val span = RecordingSpan()
        val text = raw.append("\nafter").collapsed(listOf(Collapse(0 until body.length, span)))

        assertOneRun(text, span, 2)
        assertTrue(text.hasOneMetricRun(0, body.length))
    }

    @Test
    fun aSpanWiderThanTheLayoutStillDrawsOnce() {
        val body = body()
        val span = RecordingSpan(width = WIDTH * 3)
        val text = SpannableString("$body\nafter").collapsed(listOf(Collapse(0 until body.length, span)))

        assertOneRun(text, span, 2)
    }

    @Test
    fun offsetsAndLengthSurviveTheCopy() {
        val body = body()
        val source = "$body\nafter"
        val span = RecordingSpan()
        val text = SpannableString(source).collapsed(listOf(Collapse(0 until body.length, span)))

        assertEquals(source.length, text.length)
        assertEquals(source.indexOf("after"), text.indexOf("after"))
        assertEquals("after", text.substring(body.length + 1))
    }

    @Test
    fun aTallSpanAsTheFinalLineIsNotClipped() {
        val body = body()
        val span = RecordingSpan(height = 120)
        val text = SpannableString(body).collapsed(listOf(Collapse(0 until body.length, span)))

        assertOneRun(text, span, 1)
        assertTrue(staticLayout(text).height >= span.height)
    }

    @Test
    fun aTallSpanWithTextAfterItDoesNotOverlap() {
        val body = body()
        val span = RecordingSpan(height = 120)
        val text = SpannableString("$body\nafter").collapsed(listOf(Collapse(0 until body.length, span)))
        val layout = staticLayout(text)

        assertOneRun(text, span, 2)
        assertTrue(layout.getLineTop(1) >= span.height)
    }

    @Test
    fun anEmptyListReturnsTheSameInstance() {
        val body = body()
        val source = SpannableStringBuilder(body)

        assertEquals(source, source.collapsed(emptyList()))
        assertTrue(source === source.collapsed(emptyList()))
    }

    private fun assertOneRun(text: Spanned, span: RecordingSpan, lines: Int) {
        val layout = staticLayout(text)
        assertEquals(lines, layout.lineCount)
        layout.draw(canvas(layout.height))
        assertEquals(1, span.draws)

        span.draws = 0
        val view = measuredTextView(text)
        assertEquals(lines, view.layout.lineCount)
        view.draw(canvas(view.height))
        assertEquals(1, span.draws)
    }

    private fun staticLayout(text: Spanned): StaticLayout = StaticLayout.Builder
        .obtain(text, 0, text.length, TextPaint(), WIDTH)
        .setAlignment(ALIGN_NORMAL)
        .build()

    private fun measuredTextView(text: Spanned): TextView = TextView(context()).apply {
        setTextSize(COMPLEX_UNIT_PX, 16f)
        setTextIsSelectable(true)
        setText(text)
        measure(
            MeasureSpec.makeMeasureSpec(WIDTH, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED),
        )
        layout(0, 0, measuredWidth, measuredHeight)
    }

    private fun canvas(height: Int): Canvas =
        Canvas(Bitmap.createBitmap(WIDTH, maxOf(height, 1), Bitmap.Config.ARGB_8888))

    private fun body(lines: Int = 20) = (1..lines).joinToString("\n") { "line $it" }

    private fun context() = InstrumentationRegistry.getInstrumentation().context

    private class RecordingSpan(
        private val width: Int = 40,
        val height: Int = 16,
    ) : CollapsedSpan() {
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
                it.descent = height
                it.top = 0
                it.bottom = height
            }
            return width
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

    private companion object {
        const val WIDTH = 300
    }
}
