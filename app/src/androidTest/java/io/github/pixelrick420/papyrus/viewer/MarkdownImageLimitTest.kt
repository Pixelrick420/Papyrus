package io.github.pixelrick420.papyrus.viewer

import android.text.Spanned
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.noties.markwon.image.AsyncDrawableSpan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MarkdownImageLimitTest {

    @Test
    fun onlyFirstFortyImagesGetADrawable() {
        val text = render(41)

        assertEquals(40, text.getSpans(0, text.length, AsyncDrawableSpan::class.java).size)
    }

    @Test
    fun altTextOfDroppedImageStaysVisible() {
        val text = render(41, alt = true)

        assertEquals(40, text.getSpans(0, text.length, AsyncDrawableSpan::class.java).size)
        assertTrue(text.toString().contains("alt41"))
    }

    @Test
    fun droppingImagesWithAltTextKeepsRenderedLength() {
        assertEquals(render(41, alt = true, maxImages = Int.MAX_VALUE).length, render(41, alt = true).length)
    }

    @Test
    fun droppingImagesWithoutAltTextKeepsRenderedLength() {
        assertEquals(render(41, maxImages = Int.MAX_VALUE).length, render(41).length)
    }

    private fun render(count: Int, alt: Boolean = false, maxImages: Int? = null): Spanned {
        val source = (1..count).joinToString("\n\n") { i ->
            if (alt) "![alt$i]($PNG)" else "![]($PNG)"
        }
        val context = InstrumentationRegistry.getInstrumentation().context
        val markwon = if (maxImages == null) {
            MarkdownRenderer.create(context, source).markwon
        } else {
            MarkdownRenderer.create(context, source, maxImages).markwon
        }
        return markwon.toMarkdown(source)
    }

    private companion object {
        const val PNG = "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8DwHwAFAAH/q842iQAAAABJRU5ErkJggg=="
    }
}
