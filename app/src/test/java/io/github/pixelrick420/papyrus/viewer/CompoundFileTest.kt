package io.github.pixelrick420.papyrus.viewer

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream

class CompoundFileTest {

    private class Stalling(private val data: ByteArray, private val zeros: Int) : InputStream() {
        private var at = 0
        private var stalls = 0

        override fun read(): Int {
            val one = ByteArray(1)
            return if (read(one, 0, 1) < 0) -1 else one[0].toInt() and 0xFF
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (len == 0) return 0
            if (stalls++ < zeros) return 0
            if (at >= data.size) return -1
            b[off] = data[at++]
            return 1
        }
    }

    private fun directoryOffset(bytes: ByteArray): Int = (u32(bytes, 0x30).toInt() + 1) * 512

    private fun putU32(bytes: ByteArray, off: Int, value: Long) {
        DocFixtures.u32Bytes(value).copyInto(bytes, off)
    }

    private fun withFreeDirectorySlot(bytes: ByteArray): ByteArray {
        val at = directoryOffset(bytes)
        val slots = (0 until 4).map { i -> bytes.copyOfRange(at + i * 128, at + (i + 1) * 128) }
        val out = bytes.copyOf()
        (listOf(slots[0], ByteArray(128), slots[1], slots[2])).forEachIndexed { i, slot ->
            slot.copyInto(out, at + i * 128)
        }
        for (i in 0 until 4) {
            for (field in listOf(0x44, 0x48, 0x4C)) {
                val pos = at + i * 128 + field
                val id = u32(out, pos)
                if (id >= 1L && id <= Int.MAX_VALUE.toLong()) putU32(out, pos, id + 1)
            }
        }
        return out
    }

    @Test
    fun `readFully tolerates zero reads that make progress`() {
        val dest = ByteArray(4)

        readFully(Stalling(byteArrayOf(1, 2, 3, 4), zeros = 3), dest, 0, dest.size)

        assertArrayEquals(byteArrayOf(1, 2, 3, 4), dest)
    }

    @Test
    fun `readFully refuses a stream that never advances`() {
        assertThrows(IOException::class.java) { readFully(Stalling(ByteArray(4), zeros = Int.MAX_VALUE), ByteArray(4), 0, 4) }
    }

    @Test
    fun `probeLength refuses a stream that never advances`() {
        assertThrows(IOException::class.java) { probeLength { Stalling(ByteArray(0), zeros = Int.MAX_VALUE) } }
    }

    @Test
    fun `probeLength counts a stream that stalls briefly`() {
        assertEquals(3L, probeLength { Stalling(byteArrayOf(1, 2, 3), zeros = MAX_STALLED_READS - 1) })
    }

    @Test
    fun `a 4096 byte sector compound file reads its streams`() {
        val payload = "4096-sector payload".toByteArray()
        val bytes = DocFixtures.compound(mapOf("Payload" to payload), sectorSize = 4096)

        val cfb = CompoundFile(DocFixtures.streamFactory(bytes))

        assertEquals(payload.size.toLong(), cfb.streamSize("Payload"))
        assertArrayEquals(payload, cfb.read("Payload", 0, payload.size))
    }

    @Test
    fun `tolerates a truncated last sector`() {
        val payload = ByteArray(100) { (it * 7).toByte() }
        val bytes = DocFixtures.compound(mapOf("Payload" to payload))
        val truncated = bytes.copyOf(bytes.size - 13)

        val cfb = CompoundFile(DocFixtures.streamFactory(truncated), truncated.size.toLong())

        assertArrayEquals(payload, cfb.read("Payload", 0, payload.size))
    }

    @Test
    fun `reads a stream whose sector chain is fragmented`() {
        val a = ByteArray(5000) { (it + 1).toByte() }
        val b = ByteArray(5000) { (it + 50).toByte() }
        val bytes = DocFixtures.compound(linkedMapOf("A" to a, "B" to b))
        val sectorSize = 512
        val headerSize = 512
        val fatOff = DocFixtures.firstFatSectorOffset(bytes, sectorSize)
        fun sectorOff(id: Int) = headerSize + id * sectorSize
        fun readFat(i: Int): Int {
            val o = fatOff + i * 4
            return (bytes[o].toInt() and 0xFF) or ((bytes[o + 1].toInt() and 0xFF) shl 8) or
                ((bytes[o + 2].toInt() and 0xFF) shl 16) or ((bytes[o + 3].toInt() and 0xFF) shl 24)
        }
        fun writeFat(i: Int, v: Int) {
            val o = fatOff + i * 4
            bytes[o] = (v and 0xFF).toByte()
            bytes[o + 1] = ((v shr 8) and 0xFF).toByte()
            bytes[o + 2] = ((v shr 16) and 0xFF).toByte()
            bytes[o + 3] = ((v shr 24) and 0xFF).toByte()
        }
        val dirStart = u32(bytes, 0x30).toInt()
        val dirOff = sectorOff(dirStart)
        var aEntry = -1
        for (i in 0 until 32) {
            val e = dirOff + i * 128
            if (e + 128 > bytes.size) break
            val nameLen = ((bytes[e + 0x40].toInt() and 0xFF) or ((bytes[e + 0x41].toInt() and 0xFF) shl 8))
            if (nameLen == 4 && bytes[e].toInt() == 'A'.code && bytes[e + 2].toInt() == 0) {
                aEntry = e
                break
            }
        }
        assertTrue("A entry not found", aEntry >= 0)
        val aStart = u32(bytes, aEntry + 0x74).toInt()
        val second = readFat(aStart)
        val third = readFat(second)
        assertTrue("A should span sectors", second >= 0 && third >= 0)
        val secA = bytes.copyOfRange(sectorOff(aStart), sectorOff(aStart) + sectorSize)
        val secB = bytes.copyOfRange(sectorOff(second), sectorOff(second) + sectorSize)
        secB.copyInto(bytes, sectorOff(aStart))
        secA.copyInto(bytes, sectorOff(second))
        writeFat(second, aStart)
        writeFat(aStart, third)
        putU32(bytes, aEntry + 0x74, second.toLong())

        val cfb = CompoundFile(DocFixtures.streamFactory(bytes), bytes.size.toLong())

        assertArrayEquals(a, cfb.read("A", 0, a.size))
        assertArrayEquals(b, cfb.read("B", 0, b.size))
    }

    @Test
    fun `rejects a truncated file`() {
        val payload = ByteArray(100) { (it * 3).toByte() }
        val bytes = DocFixtures.compound(mapOf("Payload" to payload))
        val truncated = bytes.copyOf(600)

        assertThrows(IOException::class.java) {
            CompoundFile(DocFixtures.streamFactory(truncated), truncated.size.toLong()).read("Payload", 0, payload.size)
        }
    }

    private class CountingStreams(private val bytes: ByteArray) {
        var opens = 0
            private set

        val factory: () -> InputStream = {
            opens++
            ByteArrayInputStream(bytes)
        }
    }

    @Test
    fun `a bare name is root level and nested leaves are told apart by their storage`() {
        val root = "root payload".toByteArray()
        val left = "left payload".toByteArray()
        val right = "right payload".toByteArray()
        val bytes = DocFixtures.compound(
            mapOf("Payload" to root, "First\\Payload" to left, "Second/Payload" to right),
        )

        val cfb = CompoundFile(DocFixtures.streamFactory(bytes))

        assertArrayEquals(root, cfb.read("Payload", 0, root.size))
        assertArrayEquals(left, cfb.read("First\\Payload", 0, left.size))
        assertArrayEquals(left, cfb.read("First/Payload", 0, left.size))
        assertArrayEquals(right, cfb.read("Second/Payload", 0, right.size))
        assertFalse(cfb.hasStream("First"))
        assertNull(cfb.streamSize("Missing\\Payload"))
        assertThrows(IOException::class.java) { cfb.read("First", 0, 1) }
    }

    @Test
    fun `a known length skips the probing open`() {
        val bytes = DocFixtures.compound(mapOf("Payload" to "known length".toByteArray()))
        val probed = CountingStreams(bytes)
        val known = CountingStreams(bytes)

        CompoundFile(probed.factory)
        CompoundFile(known.factory, bytes.size.toLong())

        assertEquals(probed.opens, known.opens + 1)
    }

    @Test
    fun `one reader serves several forward reads from one open stream`() {
        val payload = ByteArray(300) { it.toByte() }
        val bytes = DocFixtures.compound(mapOf("Payload" to payload))
        val counting = CountingStreams(bytes)
        val cfb = CompoundFile(counting.factory, bytes.size.toLong())
        val opened = counting.opens

        cfb.openReader("Payload").use { reader ->
            assertArrayEquals(payload.copyOfRange(0, 100), reader.read(0, 100))
            assertArrayEquals(payload.copyOfRange(100, 200), reader.read(100, 100))
            assertArrayEquals(ByteArray(0), reader.read(200, 0))
        }

        // The mini-stream payload loads its mini FAT table through one extra open.
        assertEquals(opened + 2, counting.opens)
        assertThrows(IOException::class.java) { cfb.openReader("Payload").read(0, payload.size + 1) }
    }

    @Test
    fun freeDirectorySlotKeepsLaterStreamsReachable() {
        val alpha = "alpha payload".toByteArray()
        val beta = "beta payload".toByteArray()
        val bytes = withFreeDirectorySlot(DocFixtures.compound(mapOf("Alpha" to alpha, "Beta" to beta)))

        val cfb = CompoundFile(DocFixtures.streamFactory(bytes), bytes.size.toLong())

        assertArrayEquals(alpha, cfb.read("Alpha", 0, alpha.size))
        assertArrayEquals(beta, cfb.read("Beta", 0, beta.size))
    }

    @Test
    fun v3IgnoresGarbageInTheHighStreamSizeDword() {
        val payload = ByteArray(5_000) { it.toByte() }
        val bytes = DocFixtures.compound(mapOf("Payload" to payload))
        putU32(bytes, directoryOffset(bytes) + 128 + 0x7C, 0xDEADBEEF)

        val cfb = CompoundFile(DocFixtures.streamFactory(bytes), bytes.size.toLong())

        assertEquals(payload.size.toLong(), cfb.streamSize("Payload"))
        assertArrayEquals(payload, cfb.read("Payload", 0, payload.size))
    }
}
