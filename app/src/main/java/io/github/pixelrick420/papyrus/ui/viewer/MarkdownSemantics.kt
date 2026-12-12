package io.github.pixelrick420.papyrus.ui.viewer

import android.graphics.Rect
import android.os.Bundle
import android.text.Spanned
import android.widget.ImageView
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.customview.widget.ExploreByTouchHelper
import io.github.pixelrick420.papyrus.R
import io.noties.markwon.core.spans.HeadingSpan
import io.noties.markwon.image.AsyncDrawableSpan

internal data class DiagramSemantic(val range: IntRange, val fenceIndex: Int, val label: String)

// Markdown is one TextView, so TalkBack cannot see its heading and image spans: each heading gets a virtual child marked as a heading, and each image with alt text one that reads it.
internal fun TextView.exposeMarkdownSemantics(
    sections: () -> List<FoldSection> = { emptyList() },
    folded: () -> Set<Int> = { emptySet() },
    onFold: (IntRange) -> Unit = {},
    diagrams: () -> List<DiagramSemantic> = { emptyList() },
    onDiagram: (Int) -> Unit = {},
): ExploreByTouchHelper =
    MarkdownSemantics(this, sections, folded, onFold, diagrams, onDiagram).also {
        ViewCompat.setAccessibilityDelegate(this, it)
    }

internal fun TextView.refreshMarkdownSemantics() {
    (ViewCompat.getAccessibilityDelegate(this) as? ExploreByTouchHelper)?.invalidateRoot()
}

/** What Markwon leaves in the text for an image that names no alt text, so that the span has a character to cover. */
private const val OBJECT_REPLACEMENT = "\uFFFC"

private class MarkdownSemantics(
    private val host: TextView,
    private val sections: () -> List<FoldSection>,
    private val folded: () -> Set<Int>,
    private val onFold: (IntRange) -> Unit,
    private val diagrams: () -> List<DiagramSemantic>,
    private val onDiagram: (Int) -> Unit,
) : ExploreByTouchHelper(host) {

    private enum class Kind { HEADING, IMAGE, DIAGRAM }

    private class Item(
        val range: IntRange,
        val label: String,
        val kind: Kind,
        val fold: FoldSection?,
        val diagramIndex: Int?,
    )

    // Accessibility asks for the items repeatedly per gesture; the spans and labels only change when the text or lists do.
    private var cachedText: Spanned? = null
    private var cachedSections: List<FoldSection>? = null
    private var cachedDiagrams: List<DiagramSemantic>? = null
    private var cachedItems: List<Item> = emptyList()

    private fun items(): List<Item> {
        val text = host.text as? Spanned ?: return emptyList()
        val foldables = sections()
        val shownDiagrams = diagrams()
        if (text === cachedText && foldables === cachedSections && shownDiagrams === cachedDiagrams) return cachedItems
        val headings = text.getSpans(0, text.length, HeadingSpan::class.java)
            .map { text.getSpanStart(it) until text.getSpanEnd(it) }
            .filter { !it.isEmpty() && text.subSequence(it.first, it.last + 1).isNotBlank() }
            .map { range ->
                Item(
                    range,
                    text.subSequence(range.first, range.last + 1).toString().trim(),
                    Kind.HEADING,
                    foldables.firstOrNull { it.heading == range },
                    null,
                )
            }
        // Markwon renders an image over its alt text, which stays in the text under the span.
        val images = text.getSpans(0, text.length, AsyncDrawableSpan::class.java).mapNotNull { span ->
            val range = text.getSpanStart(span) until text.getSpanEnd(span)
            if (range.isEmpty()) return@mapNotNull null
            val alt = text.subSequence(range.first, range.last + 1).toString().replace(OBJECT_REPLACEMENT, "").trim()
            if (alt.isEmpty()) null else Item(range, alt, Kind.IMAGE, null, null)
        }
        val diagramItems = shownDiagrams
            .filter { !it.range.isEmpty() }
            .map { Item(it.range, it.label, Kind.DIAGRAM, null, it.fenceIndex) }
        cachedText = text
        cachedSections = foldables
        cachedDiagrams = shownDiagrams
        cachedItems = (headings + images + diagramItems).sortedBy { it.range.first }
        return cachedItems
    }

    private fun bounds(range: IntRange): Rect? {
        val layout = host.layout ?: return null
        val last = layout.text.length - 1
        if (last < 0) return null
        val first = layout.getLineForOffset(range.first.coerceIn(0, last))
        val end = layout.getLineForOffset(range.last.coerceIn(0, last))
        val top = host.totalPaddingTop
        return Rect(
            host.totalPaddingLeft,
            top + layout.getLineTop(first),
            host.width - host.totalPaddingRight,
            top + layout.getLineBottom(end),
        )
    }

    override fun getVirtualViewAt(x: Float, y: Float): Int {
        // The narrowest item wins, so an image inside a heading is found before the heading around it.
        var hit = INVALID_ID
        var hitLength = Int.MAX_VALUE
        items().forEachIndexed { index, item ->
            val length = item.range.last - item.range.first
            if (length < hitLength && bounds(item.range)?.contains(x.toInt(), y.toInt()) == true) {
                hit = index
                hitLength = length
            }
        }
        return hit
    }

    override fun getVisibleVirtualViews(virtualViewIds: MutableList<Int>) {
        items().indices.forEach { virtualViewIds.add(it) }
    }

    override fun onPopulateNodeForVirtualView(virtualViewId: Int, node: AccessibilityNodeInfoCompat) {
        val item = items().getOrNull(virtualViewId)
        val rect = item?.let { bounds(it.range) }
        if (item == null || rect == null) {
            // A stale id still needs text and bounds, or the helper throws.
            node.text = " "
            setBoundsInScreenFromBoundsInParent(node, Rect(0, 0, 1, 1))
            return
        }
        when (item.kind) {
            Kind.DIAGRAM -> {
                node.className = ImageView::class.java.name
                node.contentDescription = item.label
                node.isClickable = true
                node.addAction(AccessibilityNodeInfoCompat.ACTION_CLICK)
            }
            Kind.IMAGE -> {
                // An image is described rather than read: TalkBack announces it as an image with this text.
                node.className = ImageView::class.java.name
                node.contentDescription = item.label
            }
            Kind.HEADING -> {
                node.text = item.label
                node.isHeading = true
                val fold = item.fold
                if (fold != null) {
                    val collapsed = fold.id in folded()
                    node.isClickable = true
                    node.addAction(AccessibilityNodeInfoCompat.ACTION_CLICK)
                    node.addAction(
                        if (collapsed) AccessibilityNodeInfoCompat.ACTION_EXPAND else AccessibilityNodeInfoCompat.ACTION_COLLAPSE,
                    )
                    val state = host.context.getString(
                        if (collapsed) R.string.viewer_fold_collapsed else R.string.viewer_fold_expanded,
                    )
                    val hidden = fold.hiddenLines(host.text ?: "")
                    node.stateDescription = if (collapsed) {
                        val count = host.resources.getQuantityString(R.plurals.viewer_lines_hidden, hidden, hidden)
                        "$state, $count"
                    } else {
                        state
                    }
                }
            }
        }
        setBoundsInScreenFromBoundsInParent(node, rect)
    }

    override fun onPerformActionForVirtualView(virtualViewId: Int, action: Int, arguments: Bundle?): Boolean {
        val item = items().getOrNull(virtualViewId) ?: return false
        val fold = item.fold
        when (action) {
            AccessibilityNodeInfoCompat.ACTION_CLICK -> {
                if (item.diagramIndex != null) {
                    onDiagram(item.diagramIndex)
                    invalidateVirtualView(virtualViewId)
                    return true
                }
                if (fold == null) return false
            }
            AccessibilityNodeInfoCompat.ACTION_EXPAND -> if (fold == null || fold.id !in folded()) return false
            AccessibilityNodeInfoCompat.ACTION_COLLAPSE -> if (fold == null || fold.id in folded()) return false
            else -> return false
        }
        onFold(fold.heading)
        invalidateVirtualView(virtualViewId)
        return true
    }
}
