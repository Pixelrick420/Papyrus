package io.github.pixelrick420.papyrus.viewer

import java.io.IOException
import java.io.InputStream

object DocTextExtractor {

    /** Mirrors `OfficeTextExtractor.MAX_BLOCKS` so both paths cap identically. */
    const val MAX_BLOCKS = 20_000

    /** Mirrors `OfficeTextExtractor.MAX_TABLE_ROWS`; past it the table is dropped whole. */
    const val MAX_TABLE_ROWS = 2_000

    /** Characters decoded before extraction stops: a crafted file can claim a multi-gigabyte body,
     * and truncation beats an out-of-memory crash. */
    const val MAX_TOTAL_CHARS = 16_000_000

    private const val MAX_CLX_BYTES = 16 * 1024 * 1024
    private const val MAX_WORD_STREAM_BYTES = 64 * 1024 * 1024
    private const val MAX_TABLE_STREAM_BYTES = 16 * 1024 * 1024

    // [openStream] must return a fresh stream on every call. [maxBlocks] bounds the piece loop: the viewer keeps the full [MAX_BLOCKS], a thumbnail only its first lines.
    fun extract(
        openStream: () -> InputStream,
        maxBlocks: Int = MAX_BLOCKS,
        knownLength: Long? = null,
    ): List<OfficeBlock> {
        val cfb = CompoundFile(openStream, knownLength)
        cfb.cacheStream(DocFib.WORD_DOCUMENT, MAX_WORD_STREAM_BYTES)
        val fib = DocFibParser.parse(cfb)
        if (fib.ccpText == 0) return emptyList()
        cfb.cacheStream(fib.tableStream, MAX_TABLE_STREAM_BYTES)
        val pieces = DocPieceTable.parse(readClx(cfb, fib))
        val builder = DocBlockBuilder(maxBlocks, DocListTables.parse(cfb, fib))
        decodePieces(cfb, fib, pieces, DocFormattingParser.open(cfb, fib), builder)
        return builder.finish()
    }

    private fun readClx(cfb: CompoundFile, fib: DocFib): ByteArray {
        val lcbClx = fib.lcb(DocFib.PAIR_CLX)
        if (lcbClx == 0L) throw IOException("document has no piece table")
        if (lcbClx > MAX_CLX_BYTES) throw IOException("piece table is too large")
        return cfb.read(fib.tableStream, fib.fc(DocFib.PAIR_CLX), lcbClx.toInt())
    }

    private fun decodePieces(
        cfb: CompoundFile,
        fib: DocFib,
        pieces: DocPieceTable,
        formatting: DocFormattingParser,
        builder: DocBlockBuilder,
    ) {
        val ccp = fib.ccpText.toLong()
        var consumed = 0L
        for (i in 0 until pieces.count) {
            if (builder.full || consumed >= MAX_TOTAL_CHARS) return
            val cpStart = pieces.cpStart(i)
            val cpEnd = pieces.cpEnd(i)
            if (cpEnd < cpStart) throw IOException("invalid character positions")
            // Pieces past ccpText cover footnote/header ranges this extractor deliberately skips.
            if (cpStart >= ccp) return
            val count = minOf(cpEnd, ccp) - cpStart
            if (count <= 0) continue
            val use = minOf(count, MAX_TOTAL_CHARS - consumed)
            consumed += use
            val compressed = pieces.isCompressed(i)
            val byteLen = (if (compressed) use else use * 2).toInt()
            val offset = pieces.byteOffset(i)
            val raw = cfb.read(DocFib.WORD_DOCUMENT, offset, byteLen)
            val text = if (compressed) decodeCompressed(raw) else String(raw, Charsets.UTF_16LE)
            builder.feed(text, formatting.runs(offset, text.length, if (compressed) 1 else 2))
        }
    }
}

private fun decodeCompressed(bytes: ByteArray): String {
    val out = ByteArray(bytes.size * 2)
    for (i in bytes.indices) {
        val value = CP1252[bytes[i].toInt() and 0xFF].code
        out[i * 2] = value.toByte()
        out[i * 2 + 1] = (value ushr 8).toByte()
    }
    return String(out, Charsets.UTF_16LE)
}

private val CP1252: CharArray = charArrayOf(
    '\u0000', '\u0001', '\u0002', '\u0003', '\u0004', '\u0005', '\u0006', '\u0007',
    '\u0008', '\u0009', '\u000A', '\u000B', '\u000C', '\u000D', '\u000E', '\u000F',
    '\u0010', '\u0011', '\u0012', '\u0013', '\u0014', '\u0015', '\u0016', '\u0017',
    '\u0018', '\u0019', '\u001A', '\u001B', '\u001C', '\u001D', '\u001E', '\u001F',
    '\u0020', '\u0021', '\u0022', '\u0023', '\u0024', '\u0025', '\u0026', '\u0027',
    '\u0028', '\u0029', '\u002A', '\u002B', '\u002C', '\u002D', '\u002E', '\u002F',
    '\u0030', '\u0031', '\u0032', '\u0033', '\u0034', '\u0035', '\u0036', '\u0037',
    '\u0038', '\u0039', '\u003A', '\u003B', '\u003C', '\u003D', '\u003E', '\u003F',
    '\u0040', '\u0041', '\u0042', '\u0043', '\u0044', '\u0045', '\u0046', '\u0047',
    '\u0048', '\u0049', '\u004A', '\u004B', '\u004C', '\u004D', '\u004E', '\u004F',
    '\u0050', '\u0051', '\u0052', '\u0053', '\u0054', '\u0055', '\u0056', '\u0057',
    '\u0058', '\u0059', '\u005A', '\u005B', '\u005C', '\u005D', '\u005E', '\u005F',
    '\u0060', '\u0061', '\u0062', '\u0063', '\u0064', '\u0065', '\u0066', '\u0067',
    '\u0068', '\u0069', '\u006A', '\u006B', '\u006C', '\u006D', '\u006E', '\u006F',
    '\u0070', '\u0071', '\u0072', '\u0073', '\u0074', '\u0075', '\u0076', '\u0077',
    '\u0078', '\u0079', '\u007A', '\u007B', '\u007C', '\u007D', '\u007E', '\u007F',
    '\u20AC', '\uFFFD', '\u201A', '\u0192', '\u201E', '\u2026', '\u2020', '\u2021',
    '\u02C6', '\u2030', '\u0160', '\u2039', '\u0152', '\uFFFD', '\u017D', '\uFFFD',
    '\uFFFD', '\u2018', '\u2019', '\u201C', '\u201D', '\u2022', '\u2013', '\u2014',
    '\u02DC', '\u2122', '\u0161', '\u203A', '\u0153', '\uFFFD', '\u017E', '\u0178',
    '\u00A0', '\u00A1', '\u00A2', '\u00A3', '\u00A4', '\u00A5', '\u00A6', '\u00A7',
    '\u00A8', '\u00A9', '\u00AA', '\u00AB', '\u00AC', '\u00AD', '\u00AE', '\u00AF',
    '\u00B0', '\u00B1', '\u00B2', '\u00B3', '\u00B4', '\u00B5', '\u00B6', '\u00B7',
    '\u00B8', '\u00B9', '\u00BA', '\u00BB', '\u00BC', '\u00BD', '\u00BE', '\u00BF',
    '\u00C0', '\u00C1', '\u00C2', '\u00C3', '\u00C4', '\u00C5', '\u00C6', '\u00C7',
    '\u00C8', '\u00C9', '\u00CA', '\u00CB', '\u00CC', '\u00CD', '\u00CE', '\u00CF',
    '\u00D0', '\u00D1', '\u00D2', '\u00D3', '\u00D4', '\u00D5', '\u00D6', '\u00D7',
    '\u00D8', '\u00D9', '\u00DA', '\u00DB', '\u00DC', '\u00DD', '\u00DE', '\u00DF',
    '\u00E0', '\u00E1', '\u00E2', '\u00E3', '\u00E4', '\u00E5', '\u00E6', '\u00E7',
    '\u00E8', '\u00E9', '\u00EA', '\u00EB', '\u00EC', '\u00ED', '\u00EE', '\u00EF',
    '\u00F0', '\u00F1', '\u00F2', '\u00F3', '\u00F4', '\u00F5', '\u00F6', '\u00F7',
    '\u00F8', '\u00F9', '\u00FA', '\u00FB', '\u00FC', '\u00FD', '\u00FE', '\u00FF',
)
