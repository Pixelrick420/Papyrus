package build.raft.mermaid

import build.raft.mermaid.core.MermaidDiagnosticCode
import build.raft.mermaid.core.MermaidParseResult
import build.raft.mermaid.core.MermaidParser
import build.raft.mermaid.layout.LayoutConfig
import build.raft.mermaid.layout.simple.FixedWidthTextMeasurer
import build.raft.mermaid.layout.simple.SimpleMermaidLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class EngineSmokeTest {

    @Test
    fun `supported samples parse and lay out`() {
        SAMPLES.forEach { (name, source) ->
            val result = MermaidParser.parse(source)
            check(result is MermaidParseResult.Success) { "$name: $result" }
            val scene = SimpleMermaidLayout.layout(result.diagram, FixedWidthTextMeasurer, LayoutConfig())

            assertTrue("$name width", scene.width > 0.0 && scene.width.isFinite())
            assertTrue("$name height", scene.height > 0.0 && scene.height.isFinite())
            assertTrue("$name commands", scene.commands.isNotEmpty())
        }
    }

    @Test
    fun `empty and unsupported sources return typed failures`() {
        val empty = MermaidParser.parse("")
        assertEquals(
            listOf(MermaidDiagnosticCode.EMPTY_SOURCE),
            (empty as? MermaidParseResult.Failure)?.diagnostics?.map { it.code },
        )

        val unsupported = MermaidParser.parse("not-a-diagram\nanything")
        val diagnostics = (unsupported as? MermaidParseResult.Failure)?.diagnostics.orEmpty()
        assertTrue("diagnostics", diagnostics.isNotEmpty())
        assertEquals(MermaidDiagnosticCode.UNSUPPORTED_DIAGRAM, diagnostics.first().code)
    }

    @Test
    fun `deeply nested block-beta input fails during layout`() {
        val source = buildString {
            appendLine("block-beta")
            repeat(DEEP_BLOCK_LEVELS) { appendLine("block") }
            appendLine("A[Leaf]")
            repeat(DEEP_BLOCK_LEVELS) { appendLine("end") }
        }
        val result = MermaidParser.parse(source)
        check(result is MermaidParseResult.Success) { result.toString() }

        assertThrows(IllegalArgumentException::class.java) {
            SimpleMermaidLayout.layout(result.diagram, FixedWidthTextMeasurer, LayoutConfig())
        }
    }

    private companion object {
        const val DEEP_BLOCK_LEVELS = 129

        val SAMPLES = linkedMapOf(
            "flowchart" to """
                graph TD
                  A[Start] --> B[Process]
                  B --> C[End]
            """.trimIndent(),
            "sequence" to """
                sequenceDiagram
                  Alice->>Bob: Hello Bob!
                  Bob-->>Alice: Hi Alice!
            """.trimIndent(),
            "class" to """
                classDiagram
                class Animal
                Animal : +String name
                Animal : +eat()
                Animal <|-- Duck
                class Duck
                Duck : +swim()
            """.trimIndent(),
            "state" to """
                stateDiagram-v2
                  direction LR
                  [*] --> Idle
                  state "Processing request" as Working
                  Idle --> Working: start
                  Working --> [*]: finish
            """.trimIndent(),
            "entity relationship" to """
                erDiagram
                  CUSTOMER {
                    int id PK
                    string name
                  }
                  ORDER {
                    int id PK
                    int customerId FK
                  }
                  CUSTOMER ||--o{ ORDER : places
            """.trimIndent(),
            "gantt" to """
                gantt
                  title Release plan
                  dateFormat YYYY-MM-DD
                  section Build
                  Parser :done, parse, 2026-08-19, 2d
                  Renderer :active, render, 2026-08-21, 3d
            """.trimIndent(),
            "pie" to """
                pie showData title Pets adopted
                  "Dogs" : 386
                  "Cats" : 85
                  "Rats" : 15
            """.trimIndent(),
            "mindmap" to """
                mindmap
                  root((Project plan))
                    Discovery
                      [Requirements]
                      Research
                    Delivery
                      ((Native SVG))
            """.trimIndent(),
            "git graph" to """
                gitGraph
                  commit id: "base" tag: "v1.0"
                  branch develop
                  commit id: "feature" type: HIGHLIGHT
                  checkout main
                  commit id: "release" type: REVERSE
                  merge develop id: "merge" tag: "v2 & stable"
            """.trimIndent(),
            "timeline" to """
                timeline
                  title Product history
                  2024 : Launch : First users
                  2025 : Scale
            """.trimIndent(),
        )
    }
}
