package io.github.pixelrick420.papyrus.ui.viewer

import android.graphics.Canvas
import android.graphics.Paint
import android.text.Spannable
import android.text.SpannableString
import android.text.Selection
import android.text.Spanned
import android.text.style.ReplacementSpan
import android.util.TypedValue
import android.view.View.MeasureSpec
import android.widget.TextView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.pixelrick420.papyrus.viewer.LatexRange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LatexApplierTest {

    private class FakeSpan(private val size: Int = 10) : ReplacementSpan() {
        override fun getSize(paint: Paint, text: CharSequence?, start: Int, end: Int, fm: Paint.FontMetricsInt?): Int {
            fm?.let {
                val extra = (size - 10) / 2
                it.ascent -= extra
                it.descent += extra
            }
            return size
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
        ) = Unit
    }

    private fun anchored(body: String = "x"): Pair<SpannableString, LatexRange> {
        val text = SpannableString("\$\$$body\$\$")
        val range = LatexRange(0, text.length, body, false)
        text.setSpan(LatexPlaceholderSpan(range), 0, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        return text to range
    }

    @Test
    fun applyingTwiceDoesNothing() {
        val (text, range) = anchored()
        val span = FakeSpan()
        val applier = LatexApplier(FakeSpan::class.java)
        applier.resolve(range, span)

        applier.apply(text)
        applier.apply(text)

        val spans = text.getSpans(0, text.length, FakeSpan::class.java)
        assertEquals(1, spans.size)
        assertSame(span, spans.single())
        assertEquals(1, text.getSpans(0, text.length, LatexPlaceholderSpan::class.java).size)
    }

    @Test
    fun aNewSpanReplacesTheOldOne() {
        val (text, range) = anchored()
        val applier = LatexApplier(FakeSpan::class.java)
        applier.resolve(range, FakeSpan())
        applier.apply(text)
        val replacement = FakeSpan()

        applier.resolve(range, replacement)
        applier.apply(text)

        val spans = text.getSpans(0, text.length, FakeSpan::class.java)
        assertEquals(1, spans.size)
        assertSame(replacement, spans.single())
    }

    @Test
    fun eachAnchorEndsWithOneFormulaSpan() {
        val text = SpannableString("\$\$x\$\$ \$\$y\$\$")
        val first = LatexRange(0, 4, "x", false)
        val second = LatexRange(5, 9, "y", false)
        text.setSpan(LatexPlaceholderSpan(first), 0, 4, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        text.setSpan(LatexPlaceholderSpan(second), 5, 9, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        val applier = LatexApplier(FakeSpan::class.java)
        applier.resolve(first, FakeSpan())
        applier.resolve(second, FakeSpan())

        applier.apply(text)

        val spans = text.getSpans(0, text.length, FakeSpan::class.java)
        assertEquals(2, spans.size)
        assertEquals(listOf(0 to 4, 5 to 9), spans.map { text.getSpanStart(it) to text.getSpanEnd(it) })
    }

    @Test
    fun aNullResultLeavesTheSourceText() {
        val (text, range) = anchored()
        val applier = LatexApplier(FakeSpan::class.java)
        applier.resolve(range, FakeSpan())
        applier.apply(text)

        applier.resolve(range, null)
        applier.apply(text)

        assertEquals(0, text.getSpans(0, text.length, FakeSpan::class.java).size)
        assertEquals("\$\$x\$\$", text.toString())
    }

    @Test
    fun applyingASpanKeepsTheSelection() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val view = TextView(context)
        val text = SpannableString("hello world \$\$x\$\$")
        val range = LatexRange(12, 17, "x", false)
        text.setSpan(LatexPlaceholderSpan(range), 12, 17, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        view.setText(text, TextView.BufferType.SPANNABLE)
        Selection.setSelection(view.text as Spannable, 0, 5)
        val applier = LatexApplier(FakeSpan::class.java)
        applier.resolve(range, FakeSpan())

        applier.apply(view.text as Spannable)

        assertEquals(0, view.selectionStart)
        assertEquals(5, view.selectionEnd)
    }

    @Test
    fun applyingASpanReflowsTheLine() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val applier = LatexApplier(FakeSpan::class.java)

        fun measured(applied: Boolean): Int {
            val text = SpannableString("\$\$x\$\$")
            val range = LatexRange(0, 5, "x", false)
            text.setSpan(LatexPlaceholderSpan(range), 0, 5, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            if (applied) {
                applier.resolve(range, FakeSpan(80))
                applier.apply(text)
            }
            val view = TextView(context)
            view.setTextSize(TypedValue.COMPLEX_UNIT_PX, 16f)
            view.setText(text, TextView.BufferType.SPANNABLE)
            view.measure(
                MeasureSpec.makeMeasureSpec(300, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED),
            )
            return view.layout.getLineBottom(0) - view.layout.getLineTop(0)
        }

        val before = measured(false)
        val after = measured(true)
        assert(after > before) { "line height stayed at $before" }
    }
}
