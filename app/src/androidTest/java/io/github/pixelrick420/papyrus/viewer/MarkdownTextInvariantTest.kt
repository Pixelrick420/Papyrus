package io.github.pixelrick420.papyrus.viewer

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MarkdownTextInvariantTest {

    @Test
    fun renderedTextKeepsItsOffsets() {
        val context = InstrumentationRegistry.getInstrumentation().context
        val raw = context.assets.open("markdown/offsets.md").bufferedReader().use { it.readText() }
        val source = MarkdownFootnotes.transform(raw, "Footnotes")
        val actual = MarkdownRenderer.create(context, source).markwon.toMarkdown(source).toString()
        Log.i(
            "MARKDOWN_INVARIANT",
            actual.map {
                when (it) {
                    '\\' -> "\\\\"
                    '\n' -> "\\n"
                    '\t' -> "\\t"
                    '\'' -> "\\'"
                    '$' -> "\\$"
                    else -> if (it.code > 126) "\\u%04x".format(it.code) else it.toString()
                }
            }.joinToString(""),
        )
        assertEquals(CAPTURED, actual)
    }

    private companion object {
        val CAPTURED = "H1\n\nBody text with a link.\n\nH2\n\nUnderline style:\n\nunderline\n\nH3\n\nH4\n\nH5\n\nH6\n\nQuoted heading\n\nQuote text.\n\nHeading in list\nitem\n\n\u00a0\necho '\$\$not math\$\$'\n\u00a0\n\n\u00a0\ngraph TD\n  A --> B\n\u00a0\n\n\u00a0\n\u00a0\n\ndone\ntodo\n\nalt\n\n\ufffc\n\nBody formula \$\$E=mc^2\$\$.\n\nReference\u00b9.\n\nFootnotes\n\nFootnote text. \u2191"
    }
}
