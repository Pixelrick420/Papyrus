package io.github.pixelrick420.papyrus.data

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class DocumentRepositoryTest {

    @Test
    fun pptxIsEncryptable() {
        assertTrue(DocumentRepository.ENCRYPTABLE.contains(DocumentFormat.PPTX))
    }

    @Test
    fun `an opened document with a newer modified time is requeued at the same size`() = runBlocking {
        val dao = FakeSearchDao()
        dao.textModified[1] = 1_000

        requeueTextIfModified(dao, id = 1, currentModified = 2_000)

        assertEquals(listOf(1L), dao.staleTextIds)
    }

    @Test
    fun `an unchanged or unrecorded modified time leaves the text alone`() = runBlocking {
        val dao = FakeSearchDao()
        dao.textModified[1] = 1_000
        dao.textModified[2] = 0

        requeueTextIfModified(dao, id = 1, currentModified = 1_000)
        requeueTextIfModified(dao, id = 2, currentModified = 2_000)
        requeueTextIfModified(dao, id = 3, currentModified = 2_000)
        requeueTextIfModified(dao, id = 4, currentModified = 0)

        assertTrue(dao.staleTextIds.isEmpty())
    }

    @Test
    fun releaseFailureKeepsCopyMarkedIndexed() {
        val order = mutableListOf<String>()

        assertThrows(IllegalStateException::class.java) {
            completeIndexedRepoint(
                markIndexed = { order += "indexed" },
                release = {
                    order += "release"
                    throw IllegalStateException("grant lost")
                },
            )
        }

        assertEquals(listOf("indexed", "release"), order)
    }
}
