package io.github.pixelrick420.papyrus.viewer

import android.graphics.Paint
import android.graphics.Typeface
import build.raft.mermaid.layout.SceneSize
import build.raft.mermaid.layout.TextMeasurer
import build.raft.mermaid.layout.TextStyle

internal class MermaidTextMeasurer : TextMeasurer {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { isSubpixelText = true }

    override fun measure(text: String, style: TextStyle): SceneSize {
        paint.textSize = style.fontSize.toFloat().coerceIn(MIN_FONT_PX, MAX_FONT_PX)
        val face = if (style.fontWeight >= BOLD_WEIGHT) Typeface.BOLD else Typeface.NORMAL
        paint.typeface = Typeface.defaultFromStyle(face or if (style.italic) Typeface.ITALIC else Typeface.NORMAL)
        return SceneSize(paint.measureText(text).toDouble(), style.fontSize * HEIGHT_RATIO)
    }

    private companion object {
        const val MIN_FONT_PX = 1f
        const val MAX_FONT_PX = 200f
        const val BOLD_WEIGHT = 600
        const val HEIGHT_RATIO = 1.2
    }
}
