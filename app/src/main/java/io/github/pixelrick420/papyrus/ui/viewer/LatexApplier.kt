package io.github.pixelrick420.papyrus.ui.viewer

import android.text.Spannable
import android.text.Spanned
import android.text.style.ReplacementSpan
import io.github.pixelrick420.papyrus.viewer.LatexRange

internal class LatexApplier<S : ReplacementSpan>(private val type: Class<S>) {

    private val resolved = mutableMapOf<LatexRange, S>()

    fun resolve(range: LatexRange, span: S?) {
        if (span == null) resolved.remove(range) else resolved[range] = span
    }

    fun apply(text: Spannable) {
        for (placeholder in text.getSpans(0, text.length, LatexPlaceholderSpan::class.java)) {
            val start = text.getSpanStart(placeholder)
            val end = text.getSpanEnd(placeholder)
            val existing = text.getSpans(start, end, type).filter {
                text.getSpanStart(it) == start && text.getSpanEnd(it) == end
            }
            val wanted = resolved[placeholder.range]
            if (wanted == null) {
                existing.forEach(text::removeSpan)
                continue
            }
            if (existing.singleOrNull() === wanted) continue
            existing.forEach(text::removeSpan)
            text.setSpan(wanted, start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }
}
