package io.github.pixelrick420.papyrus.ui.viewer

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.text.Selection
import android.text.Spannable
import android.text.Spanned
import android.widget.TextView

internal typealias ClipboardWriter = (CharSequence) -> Unit

/** Copies the source behind a collapsed display, so a selection never yields U+200B. */
internal class MarkdownTextView(context: Context) : TextView(context) {

    var source: Spanned? = null

    var clipboardWriter: ClipboardWriter = { text ->
        val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        manager.setPrimaryClip(ClipData.newPlainText(null, text))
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
