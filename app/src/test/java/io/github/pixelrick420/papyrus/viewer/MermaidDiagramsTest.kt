package io.github.pixelrick420.papyrus.viewer

import build.raft.mermaid.core.FlowDirection
import build.raft.mermaid.core.FlowEdge
import build.raft.mermaid.core.FlowNode
import build.raft.mermaid.core.FlowchartDiagram
import build.raft.mermaid.core.InfoDiagram
import build.raft.mermaid.core.MermaidDiagram
import build.raft.mermaid.core.MermaidParseResult
import build.raft.mermaid.layout.DiagramLayout
import build.raft.mermaid.layout.DrawRect
import build.raft.mermaid.layout.LayoutScene
import build.raft.mermaid.layout.SceneRect
import build.raft.mermaid.layout.simple.FixedWidthTextMeasurer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.coroutines.cancellation.CancellationException

class MermaidDiagramsTest {

    @Test
    fun `the info string must start with the mermaid word`() {
        assertTrue(isMermaid("mermaid"))
        assertTrue(isMermaid(" MERMAID flowchart"))
        assertTrue(isMermaid("mermaid\tflowchart"))
        assertEquals(false, isMermaid("mermaid-js"))
        assertEquals(false, isMermaid(null))
        assertEquals(false, isMermaid("not-mermaid"))
        assertEquals(false, isMermaid("mermaidjs"))
    }

    @Test
    fun `source length is checked before parsing`() {
        val atLimit = fence("x".repeat(MERMAID_MAX_SOURCE_CHARS))
        val overLimit = fence("x".repeat(MERMAID_MAX_SOURCE_CHARS + 1))
        val parse = { _: String -> success(flow(1, 0)) }
        val results = layoutMermaidFences(listOf(atLimit, overLimit), FixedWidthTextMeasurer, parse = parse)

        assertTrue(results[0] is MermaidResult.Ready)
        assertEquals("source limit", (results[1] as MermaidResult.Skipped).reason)
    }

    @Test
    fun `only the first sixteen diagrams are parsed`() {
        val fences = List(MERMAID_MAX_DIAGRAMS + 1) { fence("graph TD") }
        var parsed = 0
        val results = layoutMermaidFences(
            fences,
            FixedWidthTextMeasurer,
            parse = { parsed++; success(flow(1, 0)) },
        )

        assertEquals(MERMAID_MAX_DIAGRAMS, parsed)
        assertEquals(MERMAID_MAX_DIAGRAMS, results.count { it is MermaidResult.Ready })
        assertEquals("diagram limit", (results.last() as MermaidResult.Skipped).reason)
    }

    @Test
    fun `flowchart node and edge limits are checked before layout`() {
        var layoutCalls = 0
        val layout = DiagramLayout { _, _, _ -> layoutCalls++; scene() }
        val diagrams = ArrayDeque(
            listOf(
                flow(MERMAID_MAX_FLOW_NODES, MERMAID_MAX_FLOW_EDGES),
                flow(MERMAID_MAX_FLOW_NODES + 1, 0),
                flow(0, MERMAID_MAX_FLOW_EDGES + 1),
                flow(MERMAID_MAX_FLOW_NODES, MERMAID_MAX_FLOW_EDGES + 1),
            ),
        )
        val results = layoutMermaidFences(
            List(4) { fence("graph TD") },
            FixedWidthTextMeasurer,
            parse = { success(diagrams.removeFirst()) },
            layout = layout,
        )

        assertEquals(1, layoutCalls)
        assertTrue(results[0] is MermaidResult.Ready)
        assertEquals("graph limit", (results[1] as MermaidResult.Skipped).reason)
        assertEquals("graph limit", (results[2] as MermaidResult.Skipped).reason)
        assertEquals("graph limit", (results[3] as MermaidResult.Skipped).reason)
    }

    @Test
    fun `draw command count is checked after layout`() {
        val atLimit = LayoutScene(100.0, 50.0, List(MERMAID_MAX_COMMANDS) { rect() })
        val overLimit = LayoutScene(100.0, 50.0, List(MERMAID_MAX_COMMANDS + 1) { rect() })
        var call = 0
        val results = layoutMermaidFences(
            listOf(fence("graph TD"), fence("graph TD")),
            FixedWidthTextMeasurer,
            parse = { success(flow(1, 0)) },
            layout = { _, _, _ -> if (call++ == 0) atLimit else overLimit },
        )

        assertTrue(results[0] is MermaidResult.Ready)
        assertEquals("command limit", (results[1] as MermaidResult.Skipped).reason)
    }

    @Test
    fun `scene size must be finite and positive`() {
        val results = layoutMermaidFences(
            listOf(fence("graph TD"), fence("graph TD")),
            FixedWidthTextMeasurer,
            parse = { success(flow(1, 0)) },
            layout = { _, _, _ -> LayoutScene(0.0, 50.0, listOf(rect())) },
        )

        assertEquals("scene size", (results[0] as MermaidResult.Skipped).reason)
        assertEquals("scene size", (results[1] as MermaidResult.Skipped).reason)
    }

    @Test
    fun `unsupported diagram models are skipped before layout`() {
        var layoutCalls = 0
        val results = layoutMermaidFences(
            listOf(fence("graph TD")),
            FixedWidthTextMeasurer,
            parse = { success(InfoDiagram()) },
            layout = { _, _, _ -> layoutCalls++; scene() },
        )

        assertEquals(0, layoutCalls)
        assertEquals("unsupported diagram", (results.single() as MermaidResult.Skipped).reason)
    }

    @Test
    fun `parse and layout failures become skips but cancellation propagates`() {
        val parseFailure = layoutMermaidFences(
            listOf(fence("graph TD")),
            FixedWidthTextMeasurer,
            parse = { throw IllegalArgumentException("bad input") },
        )
        val stackOverflow = layoutMermaidFences(
            listOf(fence("graph TD")),
            FixedWidthTextMeasurer,
            parse = { success(flow(1, 0)) },
            layout = { _, _, _ -> throw StackOverflowError() },
        )
        val outOfMemory = layoutMermaidFences(
            listOf(fence("graph TD")),
            FixedWidthTextMeasurer,
            parse = { success(flow(1, 0)) },
            layout = { _, _, _ -> throw OutOfMemoryError() },
        )

        assertEquals("IllegalArgumentException", (parseFailure.single() as MermaidResult.Skipped).reason)
        assertEquals("StackOverflowError", (stackOverflow.single() as MermaidResult.Skipped).reason)
        assertEquals("OutOfMemoryError", (outOfMemory.single() as MermaidResult.Skipped).reason)

        val cancellation = assertThrows(CancellationException::class.java) {
            layoutMermaidFences(
                listOf(fence("graph TD")),
                FixedWidthTextMeasurer,
                parse = { throw CancellationException() },
            )
        }
        assertTrue(cancellation.message == null || cancellation.message!!.isEmpty())
    }

    @Test
    fun `cancellation is checked between diagrams`() {
        var layoutCalls = 0
        assertThrows(CancellationException::class.java) {
            layoutMermaidFences(
                listOf(fence("graph TD"), fence("graph TD")),
                FixedWidthTextMeasurer,
                parse = { success(flow(1, 0)) },
                layout = { _, _, _ -> layoutCalls++; scene() },
                ensureActive = { throw CancellationException() },
            )
        }
        assertEquals(0, layoutCalls)
    }

    @Test(timeout = 10_000)
    fun `the real guard skips a fan out before its layout runs`() {
        val sources = (0 until 510).joinToString(" & ") { it.toString(36) }
        val source = "graph TD\n$sources --> z"
        assertTrue(source.length <= MERMAID_MAX_SOURCE_CHARS)

        val result = layoutMermaidFences(
            listOf(fence(source)),
            FixedWidthTextMeasurer,
            layout = { _, _, _ -> error("layout must not run") },
        )

        assertEquals("graph limit", (result.single() as MermaidResult.Skipped).reason)
    }

    private fun fence(source: String) = MermaidFence(0, source.length + 3, source)

    private fun flow(nodes: Int, edges: Int): MermaidDiagram = FlowchartDiagram(
        direction = FlowDirection.TD,
        nodes = List(nodes) { FlowNode("n$it", "Node $it") },
        edges = List(edges) { FlowEdge("n${it % nodes.coerceAtLeast(1)}", "n0") },
    )

    private fun success(diagram: MermaidDiagram) = MermaidParseResult.Success(diagram)

    private fun rect() = DrawRect(SceneRect(0.0, 0.0, 10.0, 10.0))

    private fun scene() = LayoutScene(100.0, 50.0, listOf(rect()))
}
