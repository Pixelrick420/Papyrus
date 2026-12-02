package io.github.pixelrick420.papyrus.ui.viewer

import android.graphics.Canvas
import android.graphics.Paint
import android.text.Selection
import android.text.Spannable
import android.widget.TextView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MarkdownCopyTest {

    @Test
    fun selectionAcrossACollapseCopiesTheOriginal() {
        val view = view(SOURCE, 7..12)
        select(view, 3, 16)
        view.onTextContextMenuItem(android.R.id.copy)

        assertEquals("ore hidden af", copied.toString())
        assertEquals(-1, view.selectionStart)
    }

    @Test
    fun selectionInsideACollapseCopiesTheOriginal() {
        val view = view(SOURCE, 7..12)
        select(view, 8, 11)
        view.onTextContextMenuItem(android.R.id.copy)

        assertEquals("idd", copied.toString())
    }

    @Test
    fun selectionOutsideACollapseFallsThrough() {
        val view = view(SOURCE, 7..12)
        copied = "unset"
        select(view, 0, 4)
        view.onTextContextMenuItem(android.R.id.copy)

        assertEquals("unset", copied)
    }

    private fun select(view: MarkdownTextView, start: Int, end: Int) {
        Selection.setSelection(view.text as Spannable, start, end)
    }

    private fun view(source: String, collapsedRange: IntRange): MarkdownTextView =
        MarkdownTextView(InstrumentationRegistry.getInstrumentation().context).apply {
            this.source = android.text.SpannableString(source)
            setText(
                this.source!!.collapsed(listOf(Collapse(collapsedRange, TestSpan()))),
                TextView.BufferType.SPANNABLE,
            )
            clipboardWriter = { copied = it.toString() }
        }

    private class TestSpan : CollapsedSpan() {
        override fun getSize(paint: Paint, text: CharSequence?, start: Int, end: Int, fm: Paint.FontMetricsInt?): Int = 0
        override fun draw(canvas: Canvas, text: CharSequence?, start: Int, end: Int, x: Float, top: Int, y: Int, bottom: Int, paint: Paint) = Unit
    }

    private companion object {
        const val SOURCE = "before hidden after"
        var copied: CharSequence? = null
    }
}
