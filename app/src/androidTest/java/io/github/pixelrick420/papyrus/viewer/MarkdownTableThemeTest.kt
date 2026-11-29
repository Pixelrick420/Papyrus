package io.github.pixelrick420.papyrus.viewer

import android.graphics.Paint
import android.text.Spanned
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.pixelrick420.papyrus.ui.theme.MarkdownColors
import io.noties.markwon.ext.tables.TablePlugin
import io.noties.markwon.ext.tables.TableRowSpan
import io.noties.markwon.ext.tables.TableTheme
import io.noties.markwon.utils.Dip
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MarkdownTableThemeTest {

    @Test
    fun paddingAndBorderMatchTheDeviceDensity() {
        val theme = theme()
        val dip = Dip.create(context())

        assertEquals(dip.toPx(8), theme.tableCellPadding())
        assertEquals(dip.toPx(1), theme.tableBorderWidth(Paint()))
    }

    @Test
    fun headerAndEvenRowsGetTheirFills() {
        val theme = theme()
        val paint = Paint()

        theme.applyTableHeaderRowStyle(paint)
        assertEquals(MarkdownColors.tableHeaderFill, paint.color)
        theme.applyTableEvenRowStyle(paint)
        assertEquals(MarkdownColors.tableEvenRowFill, paint.color)
    }

    @Test
    fun aTableStillRendersRowSpans() {
        val (text, _) = render(TABLE)

        assertEquals(3, text.getSpans(0, text.length, TableRowSpan::class.java).size)
    }

    private fun theme() = render(TABLE).second

    private fun render(source: String): Pair<Spanned, TableTheme> {
        val result = MarkdownRenderer.create(context(), source)
        val plugin = requireNotNull(result.markwon.getPlugin(TablePlugin::class.java))
        return result.markwon.toMarkdown(source) to plugin.theme()
    }

    private fun context() = InstrumentationRegistry.getInstrumentation().context

    private companion object {
        const val TABLE = "| A | B |\n|---|---|\n| 1 | 2 |\n| 3 | 4 |"
    }
}
