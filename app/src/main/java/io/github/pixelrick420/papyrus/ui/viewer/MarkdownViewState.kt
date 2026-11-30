package io.github.pixelrick420.papyrus.ui.viewer

import androidx.compose.runtime.mutableStateOf
import build.raft.mermaid.layout.LayoutScene
import io.github.pixelrick420.papyrus.viewer.MermaidCanvas
import io.github.pixelrick420.papyrus.viewer.MermaidPicture
import io.github.pixelrick420.papyrus.viewer.MermaidResult
import kotlinx.coroutines.Dispatchers
import java.util.IdentityHashMap

// TablePlugin shares one mutable TableVisitor between renders from the same Markwon instance.
internal val MarkdownRenderDispatcher = Dispatchers.Default.limitedParallelism(1)

data class MarkdownPaintKey(val textPx: Float, val textColor: Int, val linkColor: Int)

class MarkdownViewState<T> {
    private val rendered = mutableMapOf<MarkdownPaintKey, T>()
    private var latestKey: MarkdownPaintKey? = null

    fun seed(initial: T, key: MarkdownPaintKey) {
        if (rendered.isEmpty()) rendered[key] = initial
    }

    fun request(key: MarkdownPaintKey): T? {
        latestKey = key
        return rendered[key]
    }

    fun publish(key: MarkdownPaintKey, value: T) {
        rendered[key] = value
    }

    fun isLatest(key: MarkdownPaintKey): Boolean = latestKey == key

    private val foldState = mutableStateOf(emptySet<Int>())

    /** Folded section ids; a new state is created for each loaded document. */
    val folded: Set<Int> get() = foldState.value

    fun setFolded(ids: Set<Int>) {
        foldState.value = ids
    }

    private val mermaidState = mutableStateOf(emptyList<MermaidResult>())

    val mermaidResults: List<MermaidResult> get() = mermaidState.value

    fun setMermaidResults(results: List<MermaidResult>) {
        mermaidState.value = results
    }

    private val pictures = IdentityHashMap<LayoutScene, MermaidPicture>()

    // Recorded once; later widths and folds only change the scale and the display copy.
    internal fun mermaidPicture(scene: LayoutScene): MermaidPicture = pictures[scene]
        ?: MermaidCanvas.record(scene).also { pictures[scene] = it }
}
