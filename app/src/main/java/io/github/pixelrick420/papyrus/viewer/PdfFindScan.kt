package io.github.pixelrick420.papyrus.viewer

import kotlinx.coroutines.ensureActive
import kotlin.coroutines.coroutineContext

internal const val FIND_PROGRESS_NANOS = 100_000_000L

internal data class PdfFindResult(
    val hits: List<Int> = emptyList(),
    val pageMatches: Map<Int, List<List<NormRect>>> = emptyMap(),
)

// A mixed-case platform miss always falls back to PDFBox: platform text can keep ligatures or
// hyphenation, so a raw substring check there would lose matches PDFBox's NFKC text finds.
internal suspend fun scanPdfPages(
    pageCount: Int,
    query: String,
    overBudget: Boolean,
    platformSearch: suspend (Int) -> PdfPageText.PageMatches?,
    pageText: suspend (Int) -> PdfPageText?,
    onProgress: (PdfFindResult) -> Unit = {},
): PdfFindResult {
    val hits = ArrayList<Int>()
    val pageMatches = HashMap<Int, List<List<NormRect>>>()
    var lastPublish = 0L
    var firstPublished = false

    fun publish(force: Boolean = false) {
        val now = System.nanoTime()
        val due = force || !firstPublished || now - lastPublish >= FIND_PROGRESS_NANOS
        if (!due) return
        onProgress(PdfFindResult(hits.toList(), pageMatches.toMap()))
        lastPublish = now
        firstPublished = true
    }

    for (index in 0 until pageCount) {
        coroutineContext.ensureActive()
        val match = platformSearch(index)
            ?: if (overBudget) PdfPageText.PageMatches(0, emptyList())
            else pageText(index)?.matches(query) ?: PdfPageText.PageMatches(0, emptyList())
        if (match.count > 0) {
            repeat(match.count) { hits += index }
            if (match.groups.any { it.isNotEmpty() }) pageMatches[index] = match.groups
            publish()
        }
    }
    publish(force = true)
    return PdfFindResult(hits, pageMatches)
}
