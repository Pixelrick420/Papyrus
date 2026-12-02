package io.github.pixelrick420.papyrus.viewer

import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathEffect
import android.graphics.Picture
import android.graphics.RectF
import android.graphics.Shader.TileMode.CLAMP
import android.graphics.Typeface
import build.raft.mermaid.layout.DiagramPalette
import build.raft.mermaid.layout.DrawCommand
import build.raft.mermaid.layout.DrawEllipse
import build.raft.mermaid.layout.DrawLine
import build.raft.mermaid.layout.DrawPath
import build.raft.mermaid.layout.DrawPolygon
import build.raft.mermaid.layout.DrawPolyline
import build.raft.mermaid.layout.DrawRect
import build.raft.mermaid.layout.DrawText
import build.raft.mermaid.layout.LayoutScene
import build.raft.mermaid.layout.PathArc
import build.raft.mermaid.layout.PathLine
import build.raft.mermaid.layout.PathMove
import build.raft.mermaid.layout.PathQuadratic
import build.raft.mermaid.layout.SceneColor
import build.raft.mermaid.layout.StrokePattern
import build.raft.mermaid.layout.TextAnchor
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.min

internal data class MermaidPicture(val picture: Picture, val width: Float, val height: Float)

internal fun mermaidTypefaceStyle(bold: Boolean, italic: Boolean): Int = when {
    bold && italic -> Typeface.BOLD_ITALIC
    bold -> Typeface.BOLD
    italic -> Typeface.ITALIC
    else -> Typeface.NORMAL
}

internal object MermaidCanvas {
    private const val MAX_RECORD_DIMENSION = 4096

    internal fun record(scene: LayoutScene): MermaidPicture {
        val recordScale = min(1.0, MAX_RECORD_DIMENSION / maxOf(scene.width, scene.height))
        val recordWidth = maxOf(1, ceil(scene.width * recordScale).toInt())
        val recordHeight = maxOf(1, ceil(scene.height * recordScale).toInt())
        val picture = Picture()
        val canvas = picture.beginRecording(recordWidth, recordHeight)
        try {
            canvas.scale(recordScale.toFloat(), recordScale.toFloat())
            val background = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = sceneColor(SceneColor(DiagramPalette.CANVAS)) ?: DEFAULT_SCENE_COLOR
            }
            canvas.drawRect(0f, 0f, scene.width.toFloat(), scene.height.toFloat(), background)

            val dashed = DashPathEffect(floatArrayOf(6f, 4f), 0f)
            val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
            val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
            val text = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG)
            scene.commands.forEach { command -> draw(canvas, command, fill, stroke, text, dashed) }
        } finally {
            picture.endRecording()
        }
        return MermaidPicture(picture, scene.width.toFloat(), scene.height.toFloat())
    }

    internal fun draw(canvas: Canvas, rendered: MermaidPicture, widthPx: Float, heightPx: Float) {
        if (widthPx <= 0f || heightPx <= 0f) return
        canvas.drawPicture(rendered.picture, RectF(0f, 0f, widthPx, heightPx))
    }

    private fun draw(
        canvas: Canvas,
        command: DrawCommand,
        fill: Paint,
        stroke: Paint,
        text: Paint,
        dashed: PathEffect,
    ) = when (command) {
        is DrawRect -> drawRect(canvas, command, fill, stroke, dashed)
        is DrawEllipse -> drawEllipse(canvas, command, fill, stroke, dashed)
        is DrawLine -> drawLine(canvas, command, stroke, dashed)
        is DrawPolyline -> drawPolyline(canvas, command, stroke, dashed)
        is DrawPath -> drawPath(canvas, command, stroke, dashed)
        is DrawPolygon -> drawPolygon(canvas, command, fill)
        is DrawText -> drawText(canvas, command, text)
    }

    private fun drawRect(canvas: Canvas, command: DrawRect, fill: Paint, stroke: Paint, dashed: PathEffect) {
        val rect = command.rect.rect()
        if (rect.width() <= 0f || rect.height() <= 0f) return
        parseSceneColor(command.fill.value)?.let { color ->
            fill.shader = null
            fill.color = color
            canvas.drawRect(rect, fill)
        }
        val color = parseSceneColor(command.stroke.value) ?: return
        if (command.strokeWidth <= 0.0) return
        configureStroke(stroke, color, command.strokeWidth, StrokePattern.SOLID, dashed)
        if (command.cornerRadius <= 0.0) {
            canvas.drawRect(rect, stroke)
        } else {
            val radius = minOf(command.cornerRadius.toFloat(), rect.width() / 2f, rect.height() / 2f)
            canvas.drawRoundRect(rect, radius, radius, stroke)
        }
    }

    private fun drawEllipse(canvas: Canvas, command: DrawEllipse, fill: Paint, stroke: Paint, dashed: PathEffect) {
        if (command.radiusX <= 0.0 || command.radiusY <= 0.0) return
        val rect = RectF(
            (command.center.x - command.radiusX).toFloat(),
            (command.center.y - command.radiusY).toFloat(),
            (command.center.x + command.radiusX).toFloat(),
            (command.center.y + command.radiusY).toFloat(),
        )
        parseSceneColor(command.fill.value, command.fillOpacity.toFloat())?.let { color ->
            fill.shader = null
            fill.color = color
            canvas.drawOval(rect, fill)
        }
        val color = parseSceneColor(command.stroke.value) ?: return
        if (command.strokeWidth <= 0.0) return
        configureStroke(stroke, color, command.strokeWidth, StrokePattern.SOLID, dashed)
        canvas.drawOval(rect, stroke)
    }

    private fun drawLine(canvas: Canvas, command: DrawLine, stroke: Paint, dashed: PathEffect) {
        if (command.strokeWidth <= 0.0) return
        val color = parseSceneColor(command.stroke.value) ?: return
        configureStroke(stroke, color, command.strokeWidth, command.pattern, dashed)
        canvas.drawLine(
            command.from.x.toFloat(), command.from.y.toFloat(),
            command.to.x.toFloat(), command.to.y.toFloat(), stroke,
        )
    }

    private fun drawPolyline(canvas: Canvas, command: DrawPolyline, stroke: Paint, dashed: PathEffect) {
        if (command.points.size < 2 || command.strokeWidth <= 0.0) return
        val color = parseSceneColor(command.stroke.value) ?: return
        val path = Path()
        command.points.forEachIndexed { index, point ->
            if (index == 0) path.moveTo(point.x.toFloat(), point.y.toFloat())
            else path.lineTo(point.x.toFloat(), point.y.toFloat())
        }
        configureStroke(stroke, color, command.strokeWidth, command.pattern, dashed)
        canvas.drawPath(path, stroke)
    }

    private fun drawPath(canvas: Canvas, command: DrawPath, stroke: Paint, dashed: PathEffect) {
        if (command.segments.isEmpty() || command.strokeWidth <= 0.0) return
        val color = parseSceneColor(command.stroke.value) ?: return
        val path = Path()
        command.segments.forEach { segment ->
            when (segment) {
                is PathMove -> path.moveTo(segment.to.x.toFloat(), segment.to.y.toFloat())
                is PathLine -> path.lineTo(segment.to.x.toFloat(), segment.to.y.toFloat())
                is PathQuadratic -> path.quadTo(
                    segment.control.x.toFloat(), segment.control.y.toFloat(),
                    segment.to.x.toFloat(), segment.to.y.toFloat(),
                )
                is PathArc -> {
                    path.lineTo(segment.start.x.toFloat(), segment.start.y.toFloat())
                    path.arcTo(
                        RectF(
                            (segment.center.x - segment.radius).toFloat(),
                            (segment.center.y - segment.radius).toFloat(),
                            (segment.center.x + segment.radius).toFloat(),
                            (segment.center.y + segment.radius).toFloat(),
                        ),
                        (segment.startAngle * 180.0 / PI).toFloat(),
                        (segment.sweepAngle * 180.0 / PI).toFloat(),
                        false,
                    )
                }
            }
        }
        configureStroke(stroke, color, command.strokeWidth, command.pattern, dashed)
        canvas.drawPath(path, stroke)
    }

    private fun drawPolygon(canvas: Canvas, command: DrawPolygon, fill: Paint) {
        if (command.points.size < 3) return
        val path = Path()
        command.points.forEachIndexed { index, point ->
            if (index == 0) path.moveTo(point.x.toFloat(), point.y.toFloat())
            else path.lineTo(point.x.toFloat(), point.y.toFloat())
        }
        path.close()

        val solid = parseSceneColor(command.fill.value)
        val gradient = command.gradient
        if (gradient == null) {
            if (solid == null) return
            fill.shader = null
            fill.color = solid
        } else {
            val fallback = solid ?: DEFAULT_SCENE_COLOR
            val start = parseSceneColor(gradient.startColor.value, gradient.opacity.toFloat()) ?: fallback
            val end = parseSceneColor(gradient.endColor.value, gradient.opacity.toFloat()) ?: fallback
            fill.shader = if (gradient.from == gradient.to) {
                null
            } else {
                LinearGradient(
                    gradient.from.x.toFloat(), gradient.from.y.toFloat(),
                    gradient.to.x.toFloat(), gradient.to.y.toFloat(),
                    start, end, CLAMP,
                )
            }
            fill.color = start
        }
        canvas.drawPath(path, fill)
    }

    private fun drawText(canvas: Canvas, command: DrawText, paint: Paint) {
        if (command.text.isEmpty() || command.style.fontSize <= 0.0) return
        val color = parseSceneColor(command.style.color.value) ?: return
        val face = mermaidTypefaceStyle(command.style.fontWeight >= BOLD_WEIGHT, command.style.italic)
        paint.apply {
            this.color = color
            textSize = command.style.fontSize.toFloat().coerceAtLeast(1f)
            typeface = Typeface.defaultFromStyle(face)
            textAlign = when (command.anchor) {
                TextAnchor.START -> Paint.Align.LEFT
                TextAnchor.MIDDLE -> Paint.Align.CENTER
                TextAnchor.END -> Paint.Align.RIGHT
            }
        }
        canvas.drawText(command.text, command.origin.x.toFloat(), command.origin.y.toFloat(), paint)
    }

    private fun configureStroke(
        paint: Paint,
        color: Int,
        width: Double,
        pattern: StrokePattern,
        dashed: PathEffect,
    ) {
        paint.color = color
        paint.strokeWidth = width.toFloat()
        paint.pathEffect = if (pattern == StrokePattern.DASHED) dashed else null
    }

    private const val BOLD_WEIGHT = 600
}

private fun build.raft.mermaid.layout.SceneRect.rect(): RectF = RectF(
    x.toFloat(), y.toFloat(), (x + width).toFloat(), (y + height).toFloat(),
)
