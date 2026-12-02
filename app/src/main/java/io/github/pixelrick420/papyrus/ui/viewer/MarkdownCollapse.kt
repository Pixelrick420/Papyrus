package io.github.pixelrick420.papyrus.ui.viewer

import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.MetricAffectingSpan
import android.text.style.ReplacementSpan

internal abstract class CollapsedSpan : ReplacementSpan()

internal data class Collapse(val range: IntRange, val span: CollapsedSpan)

private const val HIDDEN_CHAR = '\u200B'

/** A display-only copy: hidden characters keep their offsets, and one replacement span covers each range. */
internal fun Spanned.collapsed(collapses: List<Collapse>): Spanned {
    if (collapses.isEmpty()) return this

    val ranges = ArrayList<Collapse>()
    for (collapse in collapses.sortedWith(compareBy<Collapse> { it.range.first }.thenByDescending { it.range.last })) {
        val end = collapse.range.last + 1
        val trimmed = collapse.range.first until trimNewlines(collapse.range.first, end)
        if (trimmed.isEmpty()) continue
        val previous = ranges.lastOrNull()
        if (previous != null) {
            if (trimmed.first <= previous.range.last) {
                require(trimmed.last <= previous.range.last) { "collapse ranges must not partly overlap" }
                continue
            }
        }
        ranges.add(Collapse(trimmed, collapse.span))
    }
    if (ranges.isEmpty()) return this

    val chars = CharArray(length) { this[it] }
    for (range in ranges) for (i in range.range) chars[i] = HIDDEN_CHAR
    val display = SpannableStringBuilder(String(chars))

    for (span in getSpans(0, length, Any::class.java)) {
        val mapped = mapSpan(span, ranges) ?: continue
        display.setSpan(span, mapped.first, mapped.second, getSpanFlags(span))
    }
    for (range in ranges) {
        display.setSpan(range.span, range.range.first, range.range.last + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }
    return display
}

private fun Spanned.trimNewlines(start: Int, end: Int): Int {
    var last = end
    while (last > start && this[last - 1] == '\n') last--
    return last
}

private fun Spanned.mapSpan(span: Any, ranges: List<Collapse>): Pair<Int, Int>? {
    var start = getSpanStart(span)
    var end = getSpanEnd(span)
    var trimmed = false
    for (range in ranges) {
        val from = range.range.first
        val to = range.range.last + 1
        if (start >= from && end <= to) return null
        if (start <= from && end >= to) continue
        if (start > from && start < to) {
            start = to
            trimmed = true
        } else if (end > from && end < to) {
            end = from
            trimmed = true
        }
    }
    if (start >= end) return null
    if (trimmed && (start until end).all { this[it] == '\n' }) return null
    return start to end
}

/** The proof the mechanism needs: no other metric-affecting span is split inside the replacement run. */
internal fun Spanned.hasOneMetricRun(start: Int, end: Int): Boolean =
    nextSpanTransition(start, end, MetricAffectingSpan::class.java) == end
