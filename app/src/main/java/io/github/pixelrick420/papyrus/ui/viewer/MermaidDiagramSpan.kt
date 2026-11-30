package io.github.pixelrick420.papyrus.ui.viewer

import android.graphics.Canvas
import android.graphics.Paint
import io.github.pixelrick420.papyrus.viewer.MermaidCanvas
import io.github.pixelrick420.papyrus.viewer.MermaidPicture
import kotlin.math.ceil
import kotlin.math.floor

internal class MermaidDiagramSpan(
    private val picture: MermaidPicture,
    private val widthPx: Float,
    private val heightPx: Float,
) : CollapsedSpan() {

    val width: Int = floor(widthPx).toInt().coerceAtLeast(1)
    val height: Int = ceil(heightPx).toInt().coerceAtLeast(1)

    override fun getSize(
        paint: Paint,
        text: CharSequence?,
        start: Int,
        end: Int,
        fm: Paint.FontMetricsInt?,
    ): Int {
        if (fm != null) {
            fm.ascent = 0
            fm.descent = height
            fm.top = 0
            fm.bottom = height
        }
        return width
    }

    override fun draw(
        canvas: Canvas,
        text: CharSequence?,
        start: Int,
        end: Int,
        x: Float,
        top: Int,
        y: Int,
        bottom: Int,
        paint: Paint,
    ) {
        canvas.save()
        canvas.translate(x, top.toFloat())
        MermaidCanvas.draw(canvas, picture, width.toFloat(), height.toFloat())
        canvas.restore()
    }
}
