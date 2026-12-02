package io.github.pixelrick420.papyrus.viewer

import android.text.Spanned
import android.text.style.CharacterStyle
import android.text.TextPaint
import build.raft.mermaid.core.ClassDiagram
import build.raft.mermaid.core.EntityRelationshipDiagram
import build.raft.mermaid.core.FlowchartDiagram
import build.raft.mermaid.core.GanttDiagram
import build.raft.mermaid.core.GitGraphDiagram
import build.raft.mermaid.core.MermaidDiagram
import build.raft.mermaid.core.MermaidParseResult
import build.raft.mermaid.core.MermaidParser
import build.raft.mermaid.core.MindmapDiagram
import build.raft.mermaid.core.PieDiagram
import build.raft.mermaid.core.SequenceDiagram
import build.raft.mermaid.core.StateDiagram
import build.raft.mermaid.core.SwimlaneDiagram
import build.raft.mermaid.core.TimelineDiagram
import build.raft.mermaid.layout.DiagramLayout
import build.raft.mermaid.layout.DrawText
import build.raft.mermaid.layout.LayoutConfig
import build.raft.mermaid.layout.LayoutScene
import build.raft.mermaid.layout.TextMeasurer
import build.raft.mermaid.layout.simple.SimpleMermaidLayout
import kotlin.coroutines.cancellation.CancellationException

internal const val MERMAID_MAX_SOURCE_CHARS = 4_000
internal const val MERMAID_MAX_DIAGRAMS = 16
internal const val MERMAID_MAX_FLOW_NODES = 300
internal const val MERMAID_MAX_FLOW_EDGES = 500
internal const val MERMAID_MAX_COMMANDS = 5_000

internal class MermaidFenceSpan : CharacterStyle() {
    override fun updateDrawState(textPaint: TextPaint) = Unit
}

internal data class MermaidFence(val start: Int, val end: Int, val source: String)

public sealed interface MermaidResult {
    data class Ready(val scene: LayoutScene) : MermaidResult
    data class Skipped(val reason: String) : MermaidResult
}

internal fun isMermaid(info: String?): Boolean =
    info?.trim()?.takeWhile { !it.isWhitespace() }?.equals("mermaid", ignoreCase = true) == true

internal fun findMermaidFences(text: Spanned): List<MermaidFence> =
    text.getSpans(0, text.length, MermaidFenceSpan::class.java)
        .sortedBy { text.getSpanStart(it) }
        .map { span ->
            val start = text.getSpanStart(span)
            val end = text.getSpanEnd(span)
            val from = (start + 2).coerceIn(0, text.length)
            val until = (end - 1).coerceIn(from, text.length)
            MermaidFence(start, end, text.subSequence(from, until).toString())
        }

internal fun layoutMermaidFences(
    fences: List<MermaidFence>,
    measurer: TextMeasurer,
    parse: (String) -> MermaidParseResult = { MermaidParser.parse(it) },
    layout: DiagramLayout = SimpleMermaidLayout,
    onProgress: (List<MermaidResult>) -> Unit = {},
    ensureActive: () -> Unit = {},
): List<MermaidResult> {
    val results = ArrayList<MermaidResult>(fences.size)
    fences.forEachIndexed { index, fence ->
        ensureActive()
        results += when {
            index >= MERMAID_MAX_DIAGRAMS -> MermaidResult.Skipped("diagram limit")
            fence.source.length > MERMAID_MAX_SOURCE_CHARS -> MermaidResult.Skipped("source limit")
            else -> layoutMermaidFence(fence.source, measurer, parse, layout)
        }
        onProgress(results.toList())
    }
    return results
}

@Suppress("TooGenericExceptionCaught", "SwallowedException") // A hostile fence must leave the code block unchanged.
private fun layoutMermaidFence(
    source: String,
    measurer: TextMeasurer,
    parse: (String) -> MermaidParseResult,
    layout: DiagramLayout,
): MermaidResult = try {
    when (val parsed = parse(source)) {
        is MermaidParseResult.Failure -> MermaidResult.Skipped("parse failure")
        is MermaidParseResult.Success -> when {
            !isAllowedDiagram(parsed.diagram) -> MermaidResult.Skipped("unsupported diagram")
            exceedsGraphLimits(parsed.diagram) -> MermaidResult.Skipped("graph limit")
            else -> checkScene(layout.layout(parsed.diagram, measurer, LayoutConfig()))
        }
    }
} catch (cancellation: CancellationException) {
    throw cancellation
} catch (error: Exception) {
    MermaidResult.Skipped(error.javaClass.simpleName)
} catch (error: StackOverflowError) {
    MermaidResult.Skipped(error.javaClass.simpleName)
} catch (error: OutOfMemoryError) {
    MermaidResult.Skipped(error.javaClass.simpleName)
}

private fun isAllowedDiagram(diagram: MermaidDiagram): Boolean = when (diagram) {
    is FlowchartDiagram,
    is SequenceDiagram,
    is ClassDiagram,
    is StateDiagram,
    is EntityRelationshipDiagram,
    is GanttDiagram,
    is PieDiagram,
    is MindmapDiagram,
    is GitGraphDiagram,
    is TimelineDiagram,
    -> true
    else -> false
}

private fun exceedsGraphLimits(diagram: MermaidDiagram): Boolean = when (diagram) {
    is FlowchartDiagram ->
        diagram.nodes.size > MERMAID_MAX_FLOW_NODES || diagram.edges.size > MERMAID_MAX_FLOW_EDGES
    is SwimlaneDiagram ->
        diagram.lanes.sumOf { it.nodes.size } > MERMAID_MAX_FLOW_NODES ||
            diagram.edges.size > MERMAID_MAX_FLOW_EDGES ||
            diagram.flowchart?.let { exceedsGraphLimits(it) } == true
    else -> false
}

private fun checkScene(scene: LayoutScene): MermaidResult = when {
    scene.commands.size > MERMAID_MAX_COMMANDS -> MermaidResult.Skipped("command limit")
    scene.width.isFinite() && scene.width > 0.0 && scene.height.isFinite() && scene.height > 0.0 ->
        MermaidResult.Ready(scene)
    else -> MermaidResult.Skipped("scene size")
}

internal fun LayoutScene.accessibilityLabel(fallback: String, limit: Int = 240): String {
    val explicit = listOfNotNull(accessibilityTitle, accessibilityDescription)
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .joinToString(". ")
    val labels = commands.filterIsInstance<DrawText>().map { it.text.trim() }
        .filter { it.isNotEmpty() }
        .distinct()
        .take(12)
    val summary = when {
        explicit.isNotEmpty() -> explicit
        labels.isEmpty() -> fallback
        else -> "$fallback: ${labels.joinToString(", ")}"
    }
    return if (summary.length <= limit) summary else "${summary.take(limit - 1).trimEnd()}…"
}
