package io.github.pixelrick420.papyrus.ui.viewer

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.text.Selection
import android.text.Spannable
import android.text.Spanned
import android.text.TextPaint
import android.view.View.MeasureSpec
import android.widget.TextView
import io.noties.markwon.core.spans.TextViewSpan
import io.noties.markwon.ext.tables.TableRowSpan

internal typealias ClipboardWriter = (CharSequence) -> Unit

/** Copies the source behind a collapsed display, so a selection never yields U+200B. */
internal class MarkdownTextView(context: Context) : TextView(context) {

    var source: Spanned? = null

    var clipboardWriter: ClipboardWriter = { text ->
        val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        manager.setPrimaryClip(ClipData.newPlainText(null, text))
    }

    private val prewarm = TablePrewarm()

    // A table row reports zero height until it is first drawn; building its layouts here keeps Markwon
    // from re-setting the whole text (a full relayout) after the first frame.
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val text = text
        if (text is Spanned && MeasureSpec.getMode(widthMeasureSpec) != MeasureSpec.UNSPECIFIED) {
            val width = MeasureSpec.getSize(widthMeasureSpec) - paddingLeft - paddingRight
            if (prewarm.claim(width, text)) text.prewarmTableRows(width, paint, currentTextColor)
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    override fun onTextContextMenuItem(id: Int): Boolean {
        if (id == android.R.id.copy) {
            val display = text as? Spanned
            val original = source
            val start = selectionStart
            val end = selectionEnd
            if (display != null && original != null && start < end &&
                display.getSpans(start, end, CollapsedSpan::class.java).isNotEmpty()
            ) {
                clipboardWriter(original.subSequence(start, end).toString())
                val buffer = text
                if (buffer is Spannable) Selection.removeSelection(buffer)
                return true
            }
        }
        return super.onTextContextMenuItem(id)
    }
}

/** Prewarms once per width and text, so a re-measure of the same text costs nothing. */
internal class TablePrewarm {
    private var width = -1
    private var text: Any? = null

    fun claim(width: Int, text: Any): Boolean {
        if (width <= 0) return false
        if (width == this.width && text === this.text) return false
        this.width = width
        this.text = text
        return true
    }
}

private fun Spanned.prewarmTableRows(width: Int, viewPaint: Paint, color: Int) {
    val rows = getSpans(0, length, TableRowSpan::class.java)
    if (rows.isEmpty()) return
    val canvas = Canvas(Bitmap.createBitmap(width, 1, Bitmap.Config.ARGB_8888))
    val withoutView = WithoutTextViewSpan(this)
    // TextView applies the resolved colour to its paint in onDraw only, after this has captured it.
    val paint = TextPaint(viewPaint).apply { this.color = color }
    for (row in rows) {
        row.draw(canvas, withoutView, getSpanStart(row), getSpanEnd(row), 0f, 0, 0, 0, paint)
    }
}

// SpanUtils.width prefers the TextViewSpan and reads view.width, which is still the old width here.
private class WithoutTextViewSpan(private val inner: Spanned) : Spanned by inner {
    @Suppress("UNCHECKED_CAST")
    override fun <T : Any> getSpans(start: Int, end: Int, type: Class<T>): Array<T> =
        if (type == TextViewSpan::class.java) {
            java.lang.reflect.Array.newInstance(type, 0) as Array<T>
        } else {
            inner.getSpans(start, end, type)
        }
}
