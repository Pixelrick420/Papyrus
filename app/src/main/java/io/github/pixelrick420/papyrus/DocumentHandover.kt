package io.github.pixelrick420.papyrus

import android.content.Intent

/** VIEW and SEND both carry a document as a content:// URI; any other source or action is ignored. */
fun intentToDocumentUri(
    action: String?,
    data: String?,
    extraStream: String?,
    blockedAuthority: String? = null,
): String? {
    val candidate = when (action) {
        Intent.ACTION_VIEW -> data
        Intent.ACTION_SEND -> extraStream
        else -> null
    } ?: return null
    if (!candidate.substringBefore(':').equals("content", ignoreCase = true)) return null
    if (blockedAuthority != null && authorityOf(candidate)?.equals(blockedAuthority, ignoreCase = true) == true) return null
    return candidate
}

private fun authorityOf(uri: String): String? {
    val afterScheme = uri.substringAfter(':', missingDelimiterValue = "")
    if (!afterScheme.startsWith("//")) return null
    val authority = afterScheme.substring(2)
        .substringBefore('/')
        .substringBefore('?')
        .substringBefore('#')
    // A raw '@' is the userinfo separator; drop it before decoding so an encoded '@' stays in the host.
    val host = authority.substringAfterLast('@')
    return percentDecode(host).ifEmpty { null }
}

// URLDecoder would turn '+' into a space, which an authority may legitimately contain.
private fun percentDecode(value: String): String {
    if ('%' !in value) return value
    val out = StringBuilder(value.length)
    var i = 0
    while (i < value.length) {
        if (value[i] == '%' && i + 2 < value.length) {
            val high = value[i + 1].digitToIntOrNull(16)
            val low = value[i + 2].digitToIntOrNull(16)
            if (high != null && low != null) {
                out.append(((high shl 4) or low).toChar())
                i += 3
                continue
            }
        }
        out.append(value[i])
        i++
    }
    return out.toString()
}
