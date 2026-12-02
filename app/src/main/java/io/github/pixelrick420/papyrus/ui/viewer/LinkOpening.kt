package io.github.pixelrick420.papyrus.ui.viewer

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.text.Spannable
import android.text.method.LinkMovementMethod
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.widget.TextView
import androidx.compose.runtime.staticCompositionLocalOf
import io.github.pixelrick420.papyrus.viewer.BookLink
import io.github.pixelrick420.papyrus.viewer.resolvedLink
import io.noties.markwon.core.spans.HeadingSpan
import io.noties.markwon.core.spans.LinkSpan
import kotlin.math.hypot

internal val LocalLinkOpener = staticCompositionLocalOf<(String) -> Unit> { { _ -> } }

internal val LocalBookLinkOpener = staticCompositionLocalOf<(BookLink) -> Unit> { { _ -> } }

// Filtered through [resolvedLink] so a document can never send the reader to a dangerous scheme or a bare file name.
internal fun openLink(context: Context, url: String): Boolean {
    val resolved = resolvedLink(url) ?: return false
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(resolved))
    // An application context needs its own task to start an Activity; an Activity itself does not.
    if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    return try {
        context.startActivity(intent)
        true
    } catch (ignored: Exception) {
        false
    }
}

// The span's own resolver catches only ActivityNotFoundException and would crash on a `file://` tap.
internal class GuardedLinkMovementMethod(
    private val onLink: (String) -> Unit,
    private val onHeadingTap: ((IntRange) -> Unit)? = null,
    private val onHeadingPin: ((Int) -> Unit)? = null,
    private val onDiagramTap: ((Int) -> Unit)? = null,
) : LinkMovementMethod() {

    private val handler = Handler(Looper.getMainLooper())

    private var downX = 0f
    private var downY = 0f
    private var lastTap = 0L
    private var pendingFold: Runnable? = null

    override fun onTouchEvent(widget: TextView, buffer: Spannable, event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
            }
            MotionEvent.ACTION_CANCEL -> cancelPending()
            MotionEvent.ACTION_UP -> {
                val link = linkUnder(widget, buffer, event.x, event.y)
                if (link != null) {
                    cancelPending()
                    lastTap = 0L
                    onLink(link)
                    return true
                }
                if (onDiagramTap != null && isTap(widget, event) && widget.selectionStart == widget.selectionEnd) {
                    val diagram = diagramUnder(widget, buffer, event.x, event.y)
                    if (diagram != null) {
                        cancelPending()
                        lastTap = 0L
                        onDiagramTap(diagram.fenceIndex)
                        return true
                    }
                }
                if (onHeadingTap != null && isTap(widget, event) && widget.selectionStart == widget.selectionEnd) {
                    val heading = headingUnder(widget, buffer, event.x, event.y)
                    if (heading != null) {
                        if (event.eventTime - lastTap <= ViewConfiguration.getDoubleTapTimeout()) {
                            // The second tap belongs to a zoom gesture, not to two folds.
                            cancelPending()
                            lastTap = 0L
                            return true
                        }
                        lastTap = event.eventTime
                        onHeadingPin?.invoke(heading.first)
                        val toggle = Runnable {
                            pendingFold = null
                            onHeadingTap(heading)
                        }
                        pendingFold = toggle
                        handler.postDelayed(toggle, ViewConfiguration.getDoubleTapTimeout().toLong())
                        return true
                    }
                }
                cancelPending()
                lastTap = 0L
            }
        }
        return super.onTouchEvent(widget, buffer, event)
    }

    private fun cancelPending() {
        pendingFold?.let {
            handler.removeCallbacks(it)
            pendingFold = null
        }
    }

    private fun isTap(widget: TextView, event: MotionEvent): Boolean =
        event.eventTime - event.downTime < ViewConfiguration.getLongPressTimeout() &&
            hypot(event.x - downX, event.y - downY) <= ViewConfiguration.get(widget.context).scaledTouchSlop

    private fun headingUnder(widget: TextView, buffer: Spannable, x: Float, y: Float): IntRange? {
        val layout = widget.layout ?: return null
        val column = x.toInt() - widget.totalPaddingLeft + widget.scrollX
        val row = y.toInt() - widget.totalPaddingTop + widget.scrollY
        val line = layout.getLineForVertical(row)
        if (column < layout.getLineLeft(line) || column > layout.getLineRight(line)) return null
        val offset = layout.getOffsetForHorizontal(line, column.toFloat()).coerceIn(0, buffer.length)
        return buffer.getSpans(offset, offset, HeadingSpan::class.java)
            .map { buffer.getSpanStart(it) until buffer.getSpanEnd(it) }
            .firstOrNull { it.first <= offset && it.last >= offset }
    }

    private fun diagramUnder(widget: TextView, buffer: Spannable, x: Float, y: Float): MermaidTapSpan? {
        val layout = widget.layout ?: return null
        val column = x.toInt() - widget.totalPaddingLeft + widget.scrollX
        val row = y.toInt() - widget.totalPaddingTop + widget.scrollY
        val line = layout.getLineForVertical(row)
        if (column < layout.getLineLeft(line) || column > layout.getLineRight(line)) return null
        val offset = layout.getOffsetForHorizontal(line, column.toFloat()).coerceIn(0, buffer.length)
        return diagramAt(buffer, offset) ?: diagramAt(buffer, (offset - 1).coerceAtLeast(0))
    }

    private fun diagramAt(buffer: Spannable, offset: Int): MermaidTapSpan? =
        buffer.getSpans(offset, offset, MermaidTapSpan::class.java).firstOrNull { span ->
            offset in buffer.getSpanStart(span) until buffer.getSpanEnd(span)
        }

    private fun linkUnder(widget: TextView, buffer: Spannable, x: Float, y: Float): String? {
        val layout = widget.layout ?: return null
        val column = x.toInt() - widget.totalPaddingLeft + widget.scrollX
        val row = y.toInt() - widget.totalPaddingTop + widget.scrollY
        val line = layout.getLineForVertical(row)
        // Outside the line's extent, so a touch on blank space beside it is not a link tap.
        if (column < layout.getLineLeft(line) || column > layout.getLineRight(line)) return null
        val offset = layout.getOffsetForHorizontal(line, column.toFloat())
        // A touch at the right edge of a link resolves to the offset just past it.
        return linkAt(buffer, offset) ?: linkAt(buffer, (offset - 1).coerceAtLeast(0))
    }

    private fun linkAt(buffer: Spannable, offset: Int): String? =
        buffer.getSpans(offset, offset, LinkSpan::class.java).firstOrNull()?.link
}
