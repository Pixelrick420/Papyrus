package io.github.pixelrick420.papyrus.ui.viewer

import android.text.Spanned
import build.raft.mermaid.layout.LayoutScene
import io.github.pixelrick420.papyrus.viewer.MermaidFence
import io.github.pixelrick420.papyrus.viewer.MermaidPicture
import io.github.pixelrick420.papyrus.viewer.MermaidResult
import io.noties.markwon.core.spans.BlockQuoteSpan
import io.noties.markwon.core.spans.BulletListItemSpan
import io.noties.markwon.core.spans.HeadingSpan
import io.noties.markwon.core.spans.OrderedListItemSpan
import io.noties.markwon.ext.tasklist.TaskListSpan
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.min

internal data class HeadingMark(val start: Int, val end: Int, val level: Int)

internal data class FoldSection(
    val id: Int,
    val heading: IntRange,
    val content: IntRange,
    val level: Int,
)

private val containerSpans = listOf(
    BlockQuoteSpan::class.java,
    BulletListItemSpan::class.java,
    OrderedListItemSpan::class.java,
    TaskListSpan::class.java,
)

/** Headings Markwon rendered outside a quote or list item. */
internal fun Spanned.headingMarks(): List<HeadingMark> {
    val containers = containerSpans.flatMap { type ->
        getSpans(0, length, type).map { getSpanStart(it) until getSpanEnd(it) }
    }
    return getSpans(0, length, HeadingSpan::class.java)
        .map { HeadingMark(getSpanStart(it), getSpanEnd(it), it.level) }
        .filter { mark -> containers.none { mark.start >= it.first && mark.end <= it.last + 1 } }
        .sortedBy { it.start }
}

internal fun foldSections(
    text: CharSequence,
    headings: List<HeadingMark>,
    protectedTail: Int = text.length,
): List<FoldSection> {
    val tail = protectedTail.coerceIn(0, text.length)
    val ordered = headings.sortedBy { it.start }
    val sections = ArrayList<FoldSection>()
    ordered.forEachIndexed { id, heading ->
        if (heading.start >= tail) return@forEachIndexed
        val newline = (heading.end until text.length).firstOrNull { text[it] == '\n' }
        val start = (if (newline == null) text.length else newline + 1).coerceAtMost(tail)
        val next = ordered.drop(id + 1).firstOrNull { it.level <= heading.level && it.start < tail }
        var end = if (next == null) tail else lineStart(text, next.start).coerceIn(start, tail)
        while (end > start && text[end - 1] == '\n') end--
        if (end <= start || (start until end).all { text[it] == '\n' }) return@forEachIndexed
        sections.add(FoldSection(id, heading.start until heading.end, start until end, heading.level))
    }
    return sections
}

private fun lineStart(text: CharSequence, offset: Int): Int {
    val newline = text.lastIndexOf('\n', (offset - 1).coerceAtLeast(0))
    return if (newline < 0) 0 else newline + 1
}

/** A jump into a closed section opens it and every ancestor that also covers the target. */
internal fun Set<Int>.revealing(targets: Collection<Int>, sections: List<FoldSection>): Set<Int> {
    if (isEmpty() || targets.isEmpty()) return this
    val opened = sections.filter { section ->
        section.id in this && targets.any { target -> target in section.content || target in section.heading }
    }
    return if (opened.isEmpty()) this else this - opened.map { it.id }.toSet()
}

/** Find opens matching sections for the time the query is active, without changing the stored folds. */
internal fun Set<Int>.openForFind(matches: Collection<IntRange>, sections: List<FoldSection>): Set<Int> {
    if (isEmpty() || matches.isEmpty()) return this
    val opened = sections.filter { section ->
        section.id in this && matches.any { match ->
            match.first <= section.content.last && match.last >= section.content.first
        }
    }
    return if (opened.isEmpty()) this else this - opened.map { it.id }.toSet()
}

internal fun FoldSection.hiddenLines(text: CharSequence): Int =
    text.subSequence(content).split('\n').count { it.isNotBlank() }

internal fun List<FoldSection>.collapsesFor(
    folded: Set<Int>,
    span: (FoldSection) -> CollapsedSpan,
): List<Collapse> = filter { it.id in folded }.map { Collapse(it.content, span(it)) }

internal fun List<FoldSection>.mermaidCollapsesFor(
    fences: List<MermaidFence>,
    results: List<MermaidResult>,
    folded: Set<Int>,
    matches: Collection<IntRange>,
    availableWidthPx: Float,
    density: Float,
    maxHeightPx: Float,
    picture: (LayoutScene) -> MermaidPicture?,
    cardLabel: String = MERMAID_CARD_LABEL,
    cardPalette: () -> MermaidCardPalette = { DEFAULT_MERMAID_CARD_PALETTE },
): List<Collapse> {
    if (fences.isEmpty() || results.isEmpty() || availableWidthPx <= 0f || density <= 0f || maxHeightPx <= 0f) {
        return emptyList()
    }
    val hidden = filter { it.id in folded }.map { it.content }
    return fences.mapIndexedNotNull { index, fence ->
        val scene = (results.getOrNull(index) as? MermaidResult.Ready)?.scene ?: return@mapIndexedNotNull null
        val range = fence.start until fence.end
        if (hidden.any { range.first >= it.first && range.last <= it.last }) return@mapIndexedNotNull null
        if (matches.any { it.first <= range.last && it.last >= range.first }) return@mapIndexedNotNull null

        val sceneWidthPx = scene.width.toFloat() * density
        if (sceneWidthPx <= 0f || !scene.width.isFinite() || !scene.height.isFinite()) return@mapIndexedNotNull null
        val scale = min(1f, availableWidthPx / sceneWidthPx)
        val heightPx = scene.height.toFloat() * density * scale
        if (scale < MIN_MERMAID_SCALE || heightPx <= 0f || heightPx > maxHeightPx) {
            return@mapIndexedNotNull Collapse(range, MermaidCardSpan(index, cardLabel, cardPalette))
        }

        val rendered = safePicture(scene, picture) ?: return@mapIndexedNotNull null
        val width = floor(sceneWidthPx * scale).toInt().coerceAtLeast(1)
        val height = ceil(heightPx).toInt().coerceAtLeast(1)
        Collapse(range, MermaidDiagramSpan(rendered, width.toFloat(), height.toFloat(), index))
    }
}

@Suppress("TooGenericExceptionCaught", "SwallowedException") // A hostile scene must leave the code block unchanged.
internal fun safePicture(
    scene: LayoutScene,
    picture: (LayoutScene) -> MermaidPicture?,
): MermaidPicture? = try {
    picture(scene)
} catch (cancellation: CancellationException) {
    throw cancellation
} catch (_: Exception) {
    null
} catch (_: StackOverflowError) {
    null
} catch (_: OutOfMemoryError) {
    null
}

private const val MIN_MERMAID_SCALE = 0.5f
