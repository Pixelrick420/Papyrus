package io.github.pixelrick420.papyrus.viewer

import java.io.InputStream

// Any run of bytes with no NUL and few control characters counts, so UTF-16 needs its mark to get past that.
object TextSniffer {

    const val MAX_SNIFF_BYTES = 8 * 1024

    private const val MAX_CONTROL_RATIO = 0.02

    private val PRINTABLE_PREFIX_MAGICS = setOf("gif", "riff", "dex", "bzip2")

    // Checked before UTF-8 decoding: some binaries decode as valid UTF-8, a ZIP of ASCII names among them.
    private val BINARY_MAGIC: List<Pair<String, ByteArray>> = listOf(
        "zip" to byteArrayOf(0x50, 0x4B, 0x03, 0x04), // PK.. also docx/odt/apk/jar
        "zip-empty" to byteArrayOf(0x50, 0x4B, 0x05, 0x06),
        "zip-spanned" to byteArrayOf(0x50, 0x4B, 0x07, 0x08),
        "pdf" to "%PDF".toByteArray(Charsets.US_ASCII),
        "png" to byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A),
        "gif" to "GIF8".toByteArray(Charsets.US_ASCII),
        "jpeg" to byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte()),
        "riff" to "RIFF".toByteArray(Charsets.US_ASCII),
        "gzip" to byteArrayOf(0x1F, 0x8B.toByte()),
        "elf" to byteArrayOf(0x7F, 'E'.code.toByte(), 'L'.code.toByte(), 'F'.code.toByte()),
        "class" to byteArrayOf(0xCA.toByte(), 0xFE.toByte(), 0xBA.toByte(), 0xBE.toByte()),
        "dex" to "dex\n".toByteArray(Charsets.US_ASCII),
        "sqlite" to "SQLite format 3".toByteArray(Charsets.US_ASCII),
        "wasm" to byteArrayOf(0x00, 0x61, 0x73, 0x6D),
        "rar" to byteArrayOf(0x52, 0x61, 0x72, 0x21),
        "7z" to byteArrayOf(0x37, 0x7A, 0xBC.toByte(), 0xAF.toByte()),
        "bzip2" to "BZh".toByteArray(Charsets.US_ASCII),
        "xz" to byteArrayOf(0xFD.toByte(), '7'.code.toByte(), 'z'.code.toByte(), 'X'.code.toByte(), 'Z'.code.toByte(), 0x00),
    )

    fun looksLikeText(input: InputStream): Boolean {
        val head = ByteArray(MAX_SNIFF_BYTES)
        var total = 0
        var stalled = 0
        while (total < head.size) {
            val n = input.read(head, total, head.size - total)
            if (n < 0) break
            if (n == 0 && ++stalled >= MAX_STALLED_READS) return false
            if (n > 0) stalled = 0
            total += n
        }
        return looksLikeText(head, total)
    }

    fun looksLikeText(head: ByteArray, length: Int = head.size): Boolean {
        if (length <= 0) return false
        val bytes = if (length == head.size) head else head.copyOf(length)
        if (hasBinaryMagic(bytes)) return false

        val mark = TextEncodings.byteOrderMark(bytes, length)
        val text = if (mark != null) {
            String(bytes, mark.bomLength, length - mark.bomLength, mark.charset)
        } else {
            if (bytes.any { it == 0.toByte() }) return false
            // A full window may end inside a character, which is the window's doing and not the file's.
            val utf8 = TextEncodings.isValidUtf8(bytes, length, truncated = length >= MAX_SNIFF_BYTES)
            String(bytes, 0, length, if (utf8) Charsets.UTF_8 else TextEncodings.WINDOWS_1252)
        }

        if (text.isEmpty()) return false
        val unexpected = text.count { it.isDisqualifyingControl() }
        return unexpected.toDouble() / text.length <= MAX_CONTROL_RATIO
    }

    private fun hasBinaryMagic(bytes: ByteArray): Boolean = BINARY_MAGIC.any { (name, magic) ->
        if (bytes.size < magic.size || !magic.indices.all { bytes[it] == magic[it] }) return@any false
        if (name !in PRINTABLE_PREFIX_MAGICS) return@any true
        if (bytes.size == magic.size) return@any false
        val next = bytes[magic.size].toInt() and 0xFF
        next in 0x30..0x39 || next < 0x20 || next > 0x7E
    }

    private fun Char.isDisqualifyingControl(): Boolean =
        isISOControl() && this != '\n' && this != '\r' && this != '\t' && this != '\u001B' && this != '\b' && this != '\u000C'
}
