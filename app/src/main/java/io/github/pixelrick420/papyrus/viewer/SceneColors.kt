package io.github.pixelrick420.papyrus.viewer

import build.raft.mermaid.layout.SceneColor
import kotlin.math.roundToInt

internal val DEFAULT_SCENE_COLOR: Int = 0xFF000000.toInt()

internal fun sceneColor(color: SceneColor, alphaMultiplier: Float = 1f): Int? =
    parseSceneColor(color.value, alphaMultiplier)

internal fun parseSceneColor(value: String, alphaMultiplier: Float = 1f): Int? {
    val trimmed = value.trim()
    if (trimmed.equals("none", ignoreCase = true) || trimmed.equals("transparent", ignoreCase = true)) return null
    if (!trimmed.startsWith("#")) return DEFAULT_SCENE_COLOR

    val hex = trimmed.substring(1)
    if (hex.isEmpty() || hex.any { it !in '0'..'9' && it !in 'a'..'f' && it !in 'A'..'F' }) {
        return DEFAULT_SCENE_COLOR
    }

    fun digit(index: Int): Int = Character.digit(hex[index], 16)
    val red: Int
    val green: Int
    val blue: Int
    var alpha = 255
    when (hex.length) {
        3 -> {
            red = digit(0) * 17
            green = digit(1) * 17
            blue = digit(2) * 17
        }
        4 -> {
            red = digit(0) * 17
            green = digit(1) * 17
            blue = digit(2) * 17
            alpha = digit(3) * 17
        }
        6 -> {
            red = (digit(0) shl 4) or digit(1)
            green = (digit(2) shl 4) or digit(3)
            blue = (digit(4) shl 4) or digit(5)
        }
        8 -> {
            red = (digit(0) shl 4) or digit(1)
            green = (digit(2) shl 4) or digit(3)
            blue = (digit(4) shl 4) or digit(5)
            alpha = (digit(6) shl 4) or digit(7)
        }
        else -> return DEFAULT_SCENE_COLOR
    }

    val scaledAlpha = (alpha * alphaMultiplier.coerceIn(0f, 1f)).roundToInt().coerceIn(0, 255)
    return (scaledAlpha shl 24) or (red shl 16) or (green shl 8) or blue
}
