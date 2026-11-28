package io.github.pixelrick420.papyrus.ui.viewer

import android.graphics.Canvas
import android.graphics.Paint
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ReplacementSpan
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.pixelrick420.papyrus.viewer.LatexRange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LatexApplierTest {

    private class FakeSpan : ReplacementSpan() {
        override fun getSize(paint: Paint, text: CharSequence?, start: Int, end: Int, fm: Paint.FontMetricsInt?): Int = 10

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
}
