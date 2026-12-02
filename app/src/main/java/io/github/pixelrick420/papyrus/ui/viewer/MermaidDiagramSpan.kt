package io.github.pixelrick420.papyrus.ui.viewer

import android.graphics.Canvas
import android.graphics.Paint
import io.github.pixelrick420.papyrus.viewer.MermaidCanvas
import io.github.pixelrick420.papyrus.viewer.MermaidPicture
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.min

internal const val MERMAID_CARD_LABEL = "Diagram: tap to open"

internal data class MermaidCardPalette(val background: Int, val ink: Int)

internal val DEFAULT_MERMAID_CARD_PALETTE = MermaidCardPalette(0xFFE8EAF6.toInt(), 0xFF1A237E.toInt())

internal sealed class MermaidTapSpan : CollapsedSpan() {
    abstract val fenceIndex: Int
}

internal class MermaidDiagramSpan(
    private val picture: MermaidPicture,
    private val widthPx: Float,
    private val heightPx: Float,
    override val fenceIndex: Int,
) : MermaidTapSpan() {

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

internal class MermaidCardSpan(
    override val fenceIndex: Int,
    private val label: String = MERMAID_CARD_LABEL,
    private val palette: () -> MermaidCardPalette = { DEFAULT_MERMAID_CARD_PALETTE },
) : MermaidTapSpan() {

    override fun getSize(
        paint: Paint,
        text: CharSequence?,
        start: Int,
        end: Int,
        fm: Paint.FontMetricsInt?,
    ): Int {
        val height = ceil(paint.textSize * 2f).toInt()
        if (fm != null) {
            fm.ascent = 0
            fm.descent = height
            fm.top = 0
            fm.bottom = height
        }
        return ceil(paint.measureText(label) + paint.textSize).toInt()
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
        val colors = palette()
        val pad = paint.textSize * 0.4f
        val width = paint.measureText(label) + pad * 2f
        val height = (bottom - top).toFloat()
        val radius = min(height, paint.textSize) * 0.25f
        val previous = paint.color
        paint.color = colors.background
        canvas.drawRoundRect(x, top.toFloat(), x + width, top + height, radius, radius, paint)
        paint.color = colors.ink
        canvas.drawText(label, x + pad, y - (paint.descent() + paint.ascent()) / 2f, paint)
        paint.color = previous
    }
}
