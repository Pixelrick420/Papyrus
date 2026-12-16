package io.github.pixelrick420.papyrus.viewer

class ChunkMatch(val chunk: Int, val offset: Int, val globalOffset: Long)

// A match may run over a chunk's end: the last `query.length - 1` characters are carried into the next search.
// Chunks end at a line break that is not in them, so that is how a query holding a line break matches.
fun searchChunks(
    chunks: List<String>,
    query: String,
    limit: Int = Int.MAX_VALUE,
    shouldStop: () -> Boolean = { false },
): List<ChunkMatch> {
    if (query.isEmpty() || limit <= 0) return emptyList()
    val needle = foldForSearch(query)
    if (needle.text.isEmpty()) return emptyList()
    val matches = ArrayList<ChunkMatch>()
    val carries = '\n' in needle.text
    val keep = needle.text.length - 1
    var carry = ""
    var carryStart = 0L
    val recent = RecentChunks()
    var documentStart = 0L

    for (index in chunks.indices) {
        if (matches.size >= limit || shouldStop()) break
        val chunk = chunks[index]
        if (!carries) {
            val folded = foldForSearch(chunk)
            var from = 0
            while (matches.size < limit) {
                val at = folded.text.indexOf(needle.text, from, ignoreCase = true)
                if (at < 0) break
                val originalAt = folded.originalStart(at)
                matches += ChunkMatch(index, originalAt, documentStart + originalAt)
                from = at + needle.text.length
            }
            documentStart += chunk.length + 1
            continue
        }

        recent.add(index, documentStart)
        // The `\n` between two chunks is a character of the document, so a query can hold it.
        val combined = if (index == 0) chunk else "$carry\n$chunk"
        val combinedStart = if (index == 0) 0L else carryStart
        val folded = foldForSearch(combined)
        var from = 0
        while (matches.size < limit) {
            val at = folded.text.indexOf(needle.text, from, ignoreCase = true)
            if (at < 0) break
            val global = combinedStart + folded.originalStart(at)
            val owner = recent.chunkAt(global)
            matches += ChunkMatch(owner.first, (global - owner.second).toInt(), global)
            from = at + needle.text.length
        }
        val tailFromFolded = maxOf(from, folded.text.length - keep).coerceAtMost(folded.text.length)
        val tailFromOriginal = if (tailFromFolded >= folded.text.length) combined.length else folded.originalStart(tailFromFolded)
        carry = combined.substring(tailFromOriginal)
        carryStart = combinedStart + tailFromOriginal
        recent.dropBefore(carryStart)
        documentStart += chunk.length + 1
    }
    return matches
}

private data class FoldedText(val text: String, val starts: IntArray, val ends: IntArray) {
    fun originalStart(index: Int): Int = if (index >= starts.size) (ends.lastOrNull() ?: 0) else starts[index]
}

private fun foldForSearch(value: String): FoldedText {
    val out = StringBuilder(value.length)
    val starts = ArrayList<Int>(value.length)
    val ends = ArrayList<Int>(value.length)
    val boundary = java.text.BreakIterator.getCharacterInstance()
    boundary.setText(value)
    var start = boundary.first()
    var end = boundary.next()
    while (end != java.text.BreakIterator.DONE) {
        val normalized = java.text.Normalizer.normalize(value.substring(start, end), java.text.Normalizer.Form.NFC).lowercase(java.util.Locale.ROOT)
        var j = 0
        while (j < normalized.length) {
            val cp = normalized.codePointAt(j)
            for (c in Character.toChars(cp)) {
                out.append(c)
                starts += start
                ends += end
            }
            j += Character.charCount(cp)
        }
        start = end
        end = boundary.next()
    }
    return FoldedText(out.toString(), starts.toIntArray(), ends.toIntArray())
}

private class RecentChunks {
    private val indexes = ArrayList<Int>()
    private val starts = ArrayList<Long>()

    fun add(index: Int, start: Long) {
        indexes += index
        starts += start
    }

    fun chunkAt(position: Long): Pair<Int, Long> {
        var i = starts.lastIndex
        while (i > 0 && starts[i] > position) i--
        return indexes[i] to starts[i]
    }

    fun dropBefore(position: Long) {
        var drop = 0
        while (drop < starts.size - 1 && starts[drop + 1] <= position) drop++
        if (drop == 0) return
        indexes.subList(0, drop).clear()
        starts.subList(0, drop).clear()
    }
}
