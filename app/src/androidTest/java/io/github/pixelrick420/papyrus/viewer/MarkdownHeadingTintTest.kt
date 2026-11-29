package io.github.pixelrick420.papyrus.viewer

import android.text.Spanned
import android.text.TextPaint
import android.text.style.CharacterStyle
import android.widget.TextView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.pixelrick420.papyrus.ui.theme.MarkdownColors
import io.noties.markwon.core.spans.LinkSpan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MarkdownHeadingTintTest {

    @Test
    fun levelsOneThroughSixEachGetOneTintSpan() {
        val (text, _) = render((1..6).joinToString("\n") { "${"#".repeat(it)} Heading $it" })

        val spans = text.getSpans(0, text.length, HeadingTintSpan::class.java)

        assertEquals(6, spans.size)
        assertEquals((1..6).toList(), spans.map { it.level }.sorted())
    }

    @Test
    fun aTintSpanPaintsThePaletteColourForItsLevel() {
        val (text, plugin) = render("## Heading")
        plugin.applyTheme(TextView(context()), STYLES, SENTINEL_PALETTE)

        val paint = TextPaint()
        text.getSpans(0, text.length, HeadingTintSpan::class.java).single().updateDrawState(paint)

        assertEquals(SENTINEL_PALETTE[1], paint.color)
    }

    @Test
    fun aChildLinkKeepsItsColourInsideAHeading() {
        val (text, plugin) = render("# [link](https://example.com)")
        plugin.applyTheme(TextView(context()), STYLES, SENTINEL_PALETTE)
        val link = text.getSpans(0, text.length, LinkSpan::class.java).single()
        val start = text.getSpanStart(link)
        val end = text.getSpanEnd(link)

        val paint = TextPaint().apply { color = BODY }
        for (span in text.getSpans(start, end, CharacterStyle::class.java)) span.updateDrawState(paint)

        val linkOnly = TextPaint().apply { color = BODY }
        link.updateDrawState(linkOnly)
        assertEquals(linkOnly.color, paint.color)
        assertTrue(paint.color != SENTINEL_PALETTE[0])
    }

    @Test
    fun changingOnlyColourBlindModeChangesTheHeadingColour() {
        val (text, plugin) = render("# Heading")
        val view = TextView(context())
        plugin.applyTheme(view, STYLES, MarkdownColors.lightHeadings)
        val before = paintOf(text).color

        plugin.applyTheme(view, STYLES, MarkdownColors.colorblindLightHeadings)
        val after = paintOf(text).color

        assertTrue(before != after)
    }

    private fun paintOf(text: Spanned): TextPaint {
        val paint = TextPaint()
        text.getSpans(0, text.length, HeadingTintSpan::class.java).single().updateDrawState(paint)
        return paint
    }

    private fun render(source: String): Pair<Spanned, MarkdownStylePlugin> {
        val result = MarkdownRenderer.create(context(), source)
        val plugin = requireNotNull(result.markwon.getPlugin(MarkdownStylePlugin::class.java))
        return result.markwon.toMarkdown(source) to plugin
    }

    private fun context() = InstrumentationRegistry.getInstrumentation().context

    private companion object {
        val STYLES = CodeTokenStyles(intArrayOf(0xFF000000.toInt()), BooleanArray(1))
        val SENTINEL_PALETTE = IntArray(6) { 0xFFFF00FF.toInt() }
        const val BODY = 0xFF000000.toInt()
    }
}
