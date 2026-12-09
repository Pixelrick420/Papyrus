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

private fun authorityOf(uri: String): String? =
    uri.substringAfter("://", missingDelimiterValue = "").substringBefore('/').ifEmpty { null }
