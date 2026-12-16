package io.github.pixelrick420.papyrus.ui.viewer

import android.text.Spanned
import android.text.style.URLSpan
import io.github.pixelrick420.papyrus.viewer.LineText
import io.github.pixelrick420.papyrus.viewer.MarkdownFootnotes
import io.github.pixelrick420.papyrus.viewer.OfficeBlock
import io.github.pixelrick420.papyrus.viewer.OfficeCell
import io.github.pixelrick420.papyrus.viewer.TextSpan
import io.github.pixelrick420.papyrus.viewer.searchChunks
import io.github.pixelrick420.papyrus.viewer.splitLines
import io.noties.markwon.core.spans.LinkSpan
import io.noties.markwon.image.AsyncDrawableSpan

// Match with indexOf(ignoreCase = true), never lowercase() both sides: lower-casing can
// change a string's length and shift every later match offset.

// Advances past the whole match, so "aa" in "aaaa" is two hits: the only convention where the visible highlights match the count the bar shows.
// For a [Spanned], spans whose unrendered text matches (link targets, image sources) are included when no direct match covers them.
fun findMatchRanges(text: CharSequence, query: String): List<IntRange> {
    if (query.isEmpty()) return emptyList()
    val str = text.toString()
    val direct = findNormalizedRanges(str, query)
    if (text !is Spanned) return direct

    val spanRanges = findHiddenSpanMatches(text, query, direct)
    if (spanRanges.isEmpty()) return direct

    return (direct + spanRanges).sortedWith(compareBy<IntRange> { it.first }.thenBy { it.last })
}

fun findMatchRanges(text: String, spans: List<TextSpan>, query: String): List<IntRange> {
    val direct = findMatchRanges(text, query)
    if (spans.isEmpty() || query.isEmpty()) return direct
    val sortedDirect = direct.sortedWith(compareBy<IntRange> { it.first }.thenBy { it.last })
    val spanMatches = ArrayList<IntRange>()
    for (span in spans) {
        val link = span.format.link ?: continue
        if (findNormalizedRanges(link, query).isEmpty()) continue
        val start = span.start.coerceIn(0, text.length)
        val end = span.end.coerceIn(start, text.length)
        if (end <= start) continue
        val range = start until end
        if (overlaps(sortedDirect, range) || spanMatches.any { it.first == range.first && it.last == range.last }) continue
        spanMatches += range
    }
    if (spanMatches.isEmpty()) return direct
    return mergeRanges(sortedDirect, spanMatches)
}

private fun findNormalizedRanges(text: String, query: String): List<IntRange> {
    val folded = foldForSearch(text)
    val needle = foldForSearch(query).text
    if (needle.isEmpty() || folded.text.length < needle.length) return emptyList()
    val ranges = ArrayList<IntRange>()
    var from = 0
    while (true) {
        val at = folded.text.indexOf(needle, from, ignoreCase = true)
        if (at < 0) break
        val end = at + needle.length
        ranges += folded.originalStart(at) until folded.originalEnd(end - 1)
        from = end
    }
    return ranges
}

private class FoldedText(val text: String, private val starts: IntArray, private val ends: IntArray) {
    fun originalStart(index: Int): Int = starts[index]
    fun originalEnd(index: Int): Int = ends[index]
}

private fun foldForSearch(value: String): FoldedText {
    val out = StringBuilder(value.length)
    val starts = ArrayList<Int>(value.length)
    val ends = ArrayList<Int>(value.length)
    val boundary = java.text.BreakIterator.getCharacterInstance()
    boundary.setText(value)
    var start = boundary.first()
    var end = boundary.next()
    while (end != java.text.BreakIterator.DONE) {
        val normalized = java.text.Normalizer.normalize(value.substring(start, end), java.text.Normalizer.Form.NFC).lowercase(java.util.Locale.ROOT)
        var j = 0
        while (j < normalized.length) {
            val cp = normalized.codePointAt(j)
            for (c in Character.toChars(cp)) {
                out.append(c)
                starts += start
                ends += end
            }
            j += Character.charCount(cp)
        }
        start = end
        end = boundary.next()
    }
    return FoldedText(out.toString(), starts.toIntArray(), ends.toIntArray())
}

private fun findHiddenSpanMatches(
    spanned: Spanned,
    query: String,
    directMatches: List<IntRange>,
): List<IntRange> {
    val sortedDirect = directMatches.sortedWith(compareBy<IntRange> { it.first }.thenBy { it.last })
    val results = ArrayList<IntRange>()
    val spans = spanned.getSpans(0, spanned.length, Any::class.java)
    for (span in spans) {
        val hiddenText = extractSpanHiddenText(span) ?: continue
        if (findNormalizedRanges(hiddenText, query).isEmpty()) continue
        val start = spanned.getSpanStart(span)
        val end = spanned.getSpanEnd(span)
        if (end <= start) continue
        val range = start until end
        if (overlaps(sortedDirect, range) || results.any { it.first == range.first && it.last == range.last }) continue
        results += range
    }
    return results
}

private fun overlaps(sortedRanges: List<IntRange>, range: IntRange): Boolean {
    var low = 0
    var high = sortedRanges.size - 1
    while (low <= high) {
        val mid = (low + high) ushr 1
        val candidate = sortedRanges[mid]
        when {
            candidate.last < range.first -> low = mid + 1
            candidate.first > range.last -> high = mid - 1
            else -> return true
        }
    }
    return false
}

private fun mergeRanges(sortedDirect: List<IntRange>, extras: List<IntRange>): List<IntRange> {
    val merged = ArrayList<IntRange>(sortedDirect.size + extras.size)
    merged.addAll(sortedDirect)
    merged.addAll(extras.sortedWith(compareBy<IntRange> { it.first }.thenBy { it.last }))
    return merged.sortedWith(compareBy<IntRange> { it.first }.thenBy { it.last })
}

internal fun extractSpanHiddenText(span: Any): String? {
    // A footnote's anchor is made up by the preprocessor, not written by the author: searching for "note" must not
    // light up every marker whose label was `[^note]`.
    if (span is LinkSpan) return span.link.takeUnless { MarkdownFootnotes.isAnchor(it) }
    if (span is AsyncDrawableSpan) return span.drawable.destination
    if (span is URLSpan) {
        return try {
            span.url
        } catch (_: RuntimeException) {
            null
        }
    }
    return null
}

fun countOccurrences(text: CharSequence, query: String): Int {
    if (query.isEmpty()) return 0
    if (text is Spanned) return findMatchRanges(text, query).size
    var count = 0
    var from = 0
    val str = text.toString()
    while (true) {
        val at = str.indexOf(query, from, ignoreCase = true)
        if (at < 0) return count
        count++
        from = at + query.length
    }
}

internal fun countOccurrences(text: String, spans: List<TextSpan>, query: String): Int =
    findMatchRanges(text, spans, query).size

// One hit per match, not per chunk; a hit is the chunk the match starts in. [limit] caps the list (a short query in a large file matches millions of times).
fun findChunkHits(
    chunks: List<String>,
    query: String,
    limit: Int = Int.MAX_VALUE,
    shouldStop: () -> Boolean = { false },
): List<Int> = searchChunks(chunks, query, limit, shouldStop).map { it.chunk }

fun findBlockHits(blocks: List<OfficeBlock>, query: String): List<Int> {
    if (query.isBlank()) return emptyList()
    val hits = ArrayList<Int>()
    blocks.forEachIndexed { index, block -> repeat(countOccurrences(block, query)) { hits += index } }
    return hits
}

// Matches are found inside one piece, never across two, because that is how they are painted.
internal fun officeBlockLines(block: OfficeBlock): List<String> = when (block) {
    is OfficeBlock.Heading -> listOf(block.text)
    is OfficeBlock.Paragraph -> listOf(block.text)
    // The marker is drawn beside the text, not in it, so it is not searchable.
    is OfficeBlock.ListItem -> listOf(block.text)
    is OfficeBlock.Note -> listOf(block.text)
    is OfficeBlock.Table -> block.rows.flatMap { row -> row.flatMap(::officeCellLines) }
    is OfficeBlock.Image -> emptyList()
    OfficeBlock.Divider -> emptyList()
}

/** The extractor joins a cell's paragraphs with newlines; each one is drawn as its own `Text`. */
internal fun officeCellLines(cell: OfficeCell): List<String> = cell.text.split('\n').filter { it.isNotEmpty() }

internal fun officeCellRichLines(cell: OfficeCell): List<LineText> = splitLines(cell.text, cell.spans)

internal fun countOccurrences(block: OfficeBlock, query: String): Int = when (block) {
    is OfficeBlock.Heading -> countOccurrences(block.text, block.spans, query)
    is OfficeBlock.Paragraph -> countOccurrences(block.text, block.spans, query)
    is OfficeBlock.ListItem -> countOccurrences(block.text, block.spans, query)
    is OfficeBlock.Note -> countOccurrences(block.text, block.spans, query)
    is OfficeBlock.Table -> block.rows.sumOf { row -> row.sumOf { cell -> countOccurrences(cell, query) } }
    is OfficeBlock.Image -> 0
    OfficeBlock.Divider -> 0
}

internal fun countOccurrences(cell: OfficeCell, query: String): Int =
    cell.text.split('\n').filter { it.isNotEmpty() }.sumOf { countOccurrences(it, cell.spans, query) }
