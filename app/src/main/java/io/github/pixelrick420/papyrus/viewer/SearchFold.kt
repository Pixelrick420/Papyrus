package io.github.pixelrick420.papyrus.viewer

import java.text.BreakIterator
import java.text.Normalizer
import java.util.Locale

internal class FoldedText(
    val text: String,
    private val starts: IntArray = IntArray(0),
    private val ends: IntArray = IntArray(0),
    private val identity: Boolean = false,
) {
    fun originalStart(index: Int): Int =
        if (identity) index else if (index >= starts.size) (ends.lastOrNull() ?: 0) else starts[index]

    fun originalEnd(index: Int): Int =
        if (identity) index + 1 else ends[index]
}

internal fun foldForSearch(value: String): FoldedText {
    if (value.isEmpty()) return FoldedText("", identity = true)
    if (isAsciiNoCr(value)) return FoldedText(value, identity = true)
    val out = StringBuilder(value.length)
    val starts = IntArrayList(value.length)
    val ends = IntArrayList(value.length)
    val boundary = BreakIterator.getCharacterInstance()
    boundary.setText(value)
    var start = boundary.first()
    var end = boundary.next()
    while (end != BreakIterator.DONE) {
        val grapheme = value.substring(start, end)
        val normalized = if (grapheme.length == 1 && grapheme[0].code < 128) {
            grapheme.lowercase(Locale.ROOT)
        } else {
            Normalizer.normalize(grapheme, Normalizer.Form.NFC).lowercase(Locale.ROOT)
        }
        var j = 0
        while (j < normalized.length) {
            val cp = normalized.codePointAt(j)
            val chars = Character.toChars(cp)
            for (c in chars) {
                out.append(c)
                starts.add(start)
                ends.add(end)
            }
            j += Character.charCount(cp)
        }
        start = end
        end = boundary.next()
    }
    return FoldedText(out.toString(), starts.toArray(), ends.toArray())
}

internal fun isAsciiNoCr(value: String): Boolean {
    for (i in value.indices) {
        val c = value[i]
        if (c.code > 127 || c == '\r') return false
    }
    return true
}

private class IntArrayList(initial: Int) {
    private var data = IntArray(initial)
    var size: Int = 0
        private set

    fun add(value: Int) {
        if (size == data.size) data = data.copyOf(maxOf(8, data.size * 2))
        data[size++] = value
    }

    fun toArray(): IntArray = data.copyOf(size)
}
