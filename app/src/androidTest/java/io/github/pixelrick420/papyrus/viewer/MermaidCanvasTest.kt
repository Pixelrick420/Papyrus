package io.github.pixelrick420.papyrus.viewer

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import build.raft.mermaid.core.MermaidParseResult
import build.raft.mermaid.core.MermaidParser
import build.raft.mermaid.layout.DrawEllipse
import build.raft.mermaid.layout.DrawLine
import build.raft.mermaid.layout.DrawPath
import build.raft.mermaid.layout.DrawPolygon
import build.raft.mermaid.layout.DrawPolyline
import build.raft.mermaid.layout.DrawRect
import build.raft.mermaid.layout.DrawText
import build.raft.mermaid.layout.LayoutConfig
import build.raft.mermaid.layout.LayoutScene
import build.raft.mermaid.layout.PathArc
import build.raft.mermaid.layout.PathLine
import build.raft.mermaid.layout.PathMove
import build.raft.mermaid.layout.PathQuadratic
import build.raft.mermaid.layout.SceneColor
import build.raft.mermaid.layout.SceneLinearGradient
import build.raft.mermaid.layout.ScenePoint
import build.raft.mermaid.layout.SceneRect
import build.raft.mermaid.layout.StrokePattern
import build.raft.mermaid.layout.TextStyle
import build.raft.mermaid.layout.simple.SimpleMermaidLayout
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.min

@RunWith(AndroidJUnit4::class)
class MermaidCanvasTest {

    @Test
    fun everyCommandLeavesInkInAScaledBitmap() {
        val rendered = MermaidCanvas.record(allCommandsScene())

        assertInk(rendered)
    }

    @Test
    fun everyAllowedDiagramLeavesInkInAScaledBitmap() {
        ALLOWED_SOURCES.forEach { source ->
            val parsed = MermaidParser.parse(source)
            check(parsed is MermaidParseResult.Success) { "$source: $parsed" }
            val scene = SimpleMermaidLayout.layout(parsed.diagram, MermaidTextMeasurer(), LayoutConfig())

            assertInk(MermaidCanvas.record(scene))
        }
    }

    private fun assertInk(rendered: MermaidPicture) {
        val scale = min(1f, MAX_BITMAP_PX / maxOf(rendered.width, rendered.height))
        val width = maxOf(1, ceil(rendered.width * scale).toInt())
        val height = maxOf(1, ceil(rendered.height * scale).toInt())
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        MermaidCanvas.draw(canvas, rendered, width.toFloat(), height.toFloat())

        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
        assertTrue("diagram drew only the canvas colour", pixels.any { it != WHITE })
    }

    private fun allCommandsScene(): LayoutScene = LayoutScene(
        width = 240.0,
        height = 240.0,
        commands = listOf(
            DrawRect(
                rect = SceneRect(4.0, 4.0, 80.0, 40.0),
                cornerRadius = 8.0,
                fill = SceneColor("#dce6f5"),
                stroke = SceneColor("#526f9f"),
            ),
            DrawEllipse(
                center = ScenePoint(160.0, 28.0),
                radiusX = 24.0,
                radiusY = 16.0,
                fill = SceneColor("#537966"),
                fillOpacity = 0.5,
                stroke = SceneColor("#141111"),
            ),
            DrawLine(
                from = ScenePoint(8.0, 72.0),
                to = ScenePoint(104.0, 72.0),
                stroke = SceneColor("#a66069"),
                pattern = StrokePattern.DASHED,
            ),
            DrawPolyline(
                points = listOf(ScenePoint(8.0, 88.0), ScenePoint(52.0, 100.0), ScenePoint(104.0, 88.0)),
                stroke = SceneColor("#806c9a"),
                pattern = StrokePattern.DASHED,
            ),
            DrawPath(
                segments = listOf(
                    PathMove(ScenePoint(8.0, 128.0)),
                    PathLine(ScenePoint(48.0, 128.0)),
                    PathQuadratic(ScenePoint(64.0, 108.0), ScenePoint(80.0, 128.0)),
                    PathArc(ScenePoint(96.0, 128.0), 16.0, PI, PI / 2),
                ),
                stroke = SceneColor("#46777e"),
                pattern = StrokePattern.DASHED,
            ),
            DrawPolygon(
                points = listOf(ScenePoint(8.0, 168.0), ScenePoint(72.0, 168.0), ScenePoint(40.0, 208.0)),
                gradient = SceneLinearGradient(
                    from = ScenePoint(8.0, 168.0),
                    to = ScenePoint(72.0, 208.0),
                    startColor = SceneColor("#f00"),
                    endColor = SceneColor("#00f"),
                    opacity = 0.75,
                ),
            ),
            DrawPolygon(
                points = listOf(ScenePoint(104.0, 168.0), ScenePoint(168.0, 168.0), ScenePoint(136.0, 208.0)),
                fill = SceneColor("#f2e8d6"),
            ),
            DrawText(
                text = "canvas",
                origin = ScenePoint(188.0, 220.0),
                style = TextStyle(fontSize = 18.0, fontWeight = 600, color = SceneColor("#141111")),
            ),
        ),
    )

    private companion object {
        const val MAX_BITMAP_PX = 512f
        val WHITE = 0xffffffff.toInt()

        val ALLOWED_SOURCES = listOf(
            "graph TD\n  A[Start] --> B[End]",
            "sequenceDiagram\n  Alice->>Bob: Hello\n  Bob-->>Alice: Hi",
            "classDiagram\n  class Animal\n  Animal : +eat()\n  Animal <|-- Duck\n  class Duck",
            "stateDiagram-v2\n  [*] --> Idle\n  Idle --> Working: start\n  Working --> [*]: finish",
            "erDiagram\n  CUSTOMER ||--o{ ORDER : places",
            "gantt\n  title Release plan\n  dateFormat YYYY-MM-DD\n  section Build\n  Parser :done, 2026-08-19, 2d",
            "pie showData title Pets\n  \"Dogs\" : 3\n  \"Cats\" : 1",
            "mindmap\n  root((Plan))\n    Discovery\n    Delivery",
            "gitGraph\n  commit id: \"base\"\n  branch develop\n  commit id: \"feature\"\n  checkout main\n  merge develop",
            "timeline\n  title History\n  2024 : Launch\n  2025 : Scale",
        )
    }
}
