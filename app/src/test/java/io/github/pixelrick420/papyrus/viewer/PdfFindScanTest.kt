package io.github.pixelrick420.papyrus.viewer

import java.text.Normalizer
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlin.coroutines.coroutineContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PdfFindScanTest {

    @Test
    fun `pages are scanned in order and the platform answer needs no fallback`() = runBlocking {
        val visited = ArrayList<Int>()
        val fallback = ArrayList<Int>()
        val result = scanPdfPages(
            pageCount = 4,
            query = "alpha",
            overBudget = false,
            platformSearch = { index ->
                visited += index
                if (index == 1 || index == 3) {
                    PdfPageText.PageMatches(1, listOf(listOf(NormRect(0f, 0f, 1f, 0.1f))))
                } else {
                    PdfPageText.PageMatches(0, emptyList())
                }
            },
            pageText = { index ->
                fallback += index
                error("no fallback expected on page $index")
            },
        )

        assertEquals(listOf(0, 1, 2, 3), visited)
        assertTrue(fallback.isEmpty())
        assertEquals(listOf(1, 3), result.hits)
        assertEquals(listOf(1, 3), result.pageMatches.keys.sorted())
    }

    @Test
    fun `fallback reads only the page whose platform search missed`() = runBlocking {
        val fallback = ArrayList<Int>()
        val result = scanPdfPages(
            pageCount = 3,
            query = "alpha",
            overBudget = false,
            platformSearch = { index ->
                if (index == 1) null else PdfPageText.PageMatches(0, emptyList())
            },
            pageText = { index ->
                fallback += index
                PdfPageText.fromLines("alpha", emptyList())
            },
        )

        assertEquals(listOf(1), fallback)
        assertEquals(listOf(1), result.hits)
    }

    @Test
    fun `over budget keeps platform matches and skips the fallback`() = runBlocking {
        var fallbackCalls = 0
        val result = scanPdfPages(
            pageCount = 3,
            query = "Alpha",
            overBudget = true,
            platformSearch = { index ->
                if (index == 0) PdfPageText.PageMatches(2, emptyList()) else null
            },
            pageText = {
                fallbackCalls++
                PdfPageText.fromLines("Alpha Alpha", emptyList())
            },
        )

        assertEquals(0, fallbackCalls)
        assertEquals(listOf(0, 0), result.hits)
    }

    @Test
    fun `cancellation between pages ends the scan`() = runBlocking {
        var seen = 0
        val job = launch {
            scanPdfPages(
                pageCount = 100,
                query = "alpha",
                overBudget = false,
                platformSearch = { index ->
                    seen = index
                    if (index == 2) coroutineContext[Job]?.cancel()
                    PdfPageText.PageMatches(0, emptyList())
                },
                pageText = { null },
            )
        }
        job.join()

        assertEquals(2, seen)
        assertTrue(job.isCancelled)
    }

    @Test
    fun `progress publishes the first hit immediately, then the final immutable result`() = runBlocking {
        val published = ArrayList<PdfFindResult>()
        val result = scanPdfPages(
            pageCount = 3,
            query = "alpha",
            overBudget = false,
            platformSearch = { index ->
                if (index == 0) PdfPageText.PageMatches(1, emptyList())
                else PdfPageText.PageMatches(0, emptyList())
            },
            pageText = { null },
            onProgress = { published += it },
        )

        assertEquals(2, published.size)
        assertEquals(listOf(0), published.first().hits)
        assertEquals(result.hits, published.last().hits)
        assertFalse(published.first() === published.last())
    }

    @Test
    fun `a ligature page falls back instead of trusting raw platform text`() = runBlocking {
        // Platform text keeps the ligature, PDFBox's extractor applies NFKC; trusting the raw
        // platform string would silently drop the match for a mixed-case "Fi".
        val platformText = "ﬁ"
        val needle = PdfPageText.normalizeQuery("Fi")
        assertFalse(platformText.contains(needle, ignoreCase = true))
        val pdfBoxText = PdfPageText.fromLines(
            Normalizer.normalize(platformText, Normalizer.Form.NFKC),
            emptyList(),
        )
        assertEquals(1, pdfBoxText.matches("Fi").count)

        val result = scanPdfPages(
            pageCount = 1,
            query = "Fi",
            overBudget = false,
            platformSearch = { null },
            pageText = { pdfBoxText },
        )

        assertEquals(listOf(0), result.hits)
    }
}
