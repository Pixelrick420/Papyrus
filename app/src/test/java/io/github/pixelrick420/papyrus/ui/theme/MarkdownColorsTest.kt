package io.github.pixelrick420.papyrus.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

class MarkdownColorsTest {

    private data class Palette(val colors: IntArray, val page: Int)

    private val light = Palette(MarkdownColors.lightHeadings, 0xFFFCFCFC.toInt())
    private val dark = Palette(MarkdownColors.darkHeadings, 0xFF101010.toInt())
    private val colorblindLight = Palette(MarkdownColors.colorblindLightHeadings, 0xFFFCFCFC.toInt())
    private val colorblindDark = Palette(MarkdownColors.colorblindDarkHeadings, 0xFF101010.toInt())

    @Test
    fun `every heading colour clears 4 point 5 on its page`() {
        for (palette in listOf(light, dark, colorblindLight, colorblindDark)) {
            for (color in palette.colors) {
                assertTrue(
                    "contrast ${contrast(color, palette.page)} is too low",
                    contrast(color, palette.page) >= MIN_CONTRAST,
                )
            }
        }
    }

    @Test
    fun `each palette has six distinct values`() {
        for (palette in listOf(light, dark, colorblindLight, colorblindDark)) {
            assertEquals(6, palette.colors.size)
            assertEquals(6, palette.colors.toSet().size)
        }
    }

    @Test
    fun `the four flag pairs select the four palettes`() {
        assertSame(MarkdownColors.lightHeadings, MarkdownColors.headingPalette(false, false))
        assertSame(MarkdownColors.darkHeadings, MarkdownColors.headingPalette(true, false))
        assertSame(MarkdownColors.colorblindLightHeadings, MarkdownColors.headingPalette(false, true))
        assertSame(MarkdownColors.colorblindDarkHeadings, MarkdownColors.headingPalette(true, true))
    }

    @Test
    fun `body text clears 4 point 5 over each table fill`() {
        val cases = listOf(
            Triple(MarkdownColors.tableHeaderFill, 0xFFFCFCFC.toInt(), 0xFF1A1A1A.toInt()),
            Triple(MarkdownColors.tableEvenRowFill, 0xFFFCFCFC.toInt(), 0xFF1A1A1A.toInt()),
            Triple(MarkdownColors.tableHeaderFill, 0xFF101010.toInt(), 0xFFE6E6E6.toInt()),
            Triple(MarkdownColors.tableEvenRowFill, 0xFF101010.toInt(), 0xFFE6E6E6.toInt()),
        )
        for ((fill, page, body) in cases) {
            val ratio = contrast(composite(fill, page), body)
            assertTrue("contrast $ratio is too low", ratio >= MIN_CONTRAST)
        }
    }

    private fun composite(foreground: Int, background: Int): Int {
        val alpha = (foreground ushr 24) and 0xFF
        fun mix(f: Int, b: Int) = (f * alpha + b * (255 - alpha)) / 255
        return 0xFF000000.toInt() or
            (mix((foreground shr 16) and 0xFF, (background shr 16) and 0xFF) shl 16) or
            (mix((foreground shr 8) and 0xFF, (background shr 8) and 0xFF) shl 8) or
            mix(foreground and 0xFF, background and 0xFF)
    }

    private fun contrast(a: Int, b: Int): Double {
        val first = luminance(a)
        val second = luminance(b)
        return (max(first, second) + 0.05) / (min(first, second) + 0.05)
    }

    private fun luminance(argb: Int): Double {
        fun channel(value: Int): Double {
            val c = value / 255.0
            return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        }
        val r = channel((argb shr 16) and 0xFF)
        val g = channel((argb shr 8) and 0xFF)
        val b = channel(argb and 0xFF)
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    private companion object {
        const val MIN_CONTRAST = 4.5
    }
}
