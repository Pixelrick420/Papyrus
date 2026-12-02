package io.github.pixelrick420.papyrus.ui.viewer

import android.text.Layout
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

const val REST_SCALE = 1f

const val MIN_SCALE = 0.5f

const val MAX_SCALE = 3f

private const val DOUBLE_TAP_SCALE = 2.5f
private const val EPSILON = 0.001f

private const val RUBBER_BAND = 0.35f

/** Frames per re-anchor: maxValue lags a re-measure, so one pass clamps wrong. */
private const val REANCHOR_FRAMES = 3

/** Residuals smaller than this are rounding; chasing them only makes the list shimmer. */
private const val SETTLE_TOLERANCE_PX = 1f

data class ScaleCommit(val from: Float, val to: Float, val focal: Offset) {
    val ratio: Float get() = if (from > 0f) to / from else 1f
}

fun anchoredScroll(scroll: Float, focal: Float, commit: ScaleCommit): Float =
    commit.ratio * (scroll + focal) - focal

/** A line's source offset and its distance from the viewport top, kept across a text rebuild. */
internal data class ScrollPin(val offset: Int, val distanceFromTop: Int)

/** Puts the pinned line back at the same distance from the top after the layout changes. */
internal fun pinnedScroll(pin: ScrollPin, lineTop: Int, contentTopPx: Int, maxValue: Int): Int =
    (contentTopPx + lineTop - pin.distanceFromTop).coerceIn(0, maxValue.coerceAtLeast(0))

interface ZoomAnchor {
    fun onCommit(commit: ScaleCommit)
}

/** Records the line to hold across a text rebuild, then pins it once the new layout is known. */
internal class MarkdownScrollPinner(
    private val anchor: ScrollZoomAnchor,
    private val scroll: ScrollState,
    private val contentTopPx: Float,
) {

    private var requested: ScrollPin? = null

    /** [offset] is the tapped heading, or null for the first visible line. */
    fun capture(layout: Layout?, offset: Int? = null) {
        if (layout == null || layout.lineCount == 0) return
        val at = offset?.coerceIn(0, layout.text.length)
            ?: layout.getLineStart(layout.getLineForVertical((scroll.value - contentTopPx).roundToInt().coerceAtLeast(0)))
        val line = layout.getLineForOffset(at)
        requested = ScrollPin(at, (contentTopPx + layout.getLineTop(line) - scroll.value).roundToInt())
    }

    /** A redraw holds the reader's line unless a tap already named one. */
    fun captureIfIdle(layout: Layout?) {
        if (requested == null) capture(layout)
    }

    /** Returns true when a pin was pending, so the caller knows to settle. */
    fun apply(layout: () -> Layout?): Boolean {
        val pin = requested ?: return false
        requested = null
        anchor.pin {
            val textLayout = layout() ?: return@pin scroll.value.toFloat()
            val line = textLayout.getLineForOffset(pin.offset.coerceIn(0, textLayout.text.length))
            pinnedScroll(pin, textLayout.getLineTop(line), contentTopPx.roundToInt(), scroll.maxValue).toFloat()
        }
        return true
    }

    fun cancel() {
        requested = null
        anchor.cancelPin()
    }
}

@Stable
class ZoomState(private val scope: CoroutineScope, initialScale: Float = REST_SCALE) {

    private val startScale = clampScale(initialScale)

    var committedScale by mutableFloatStateOf(startScale)
        private set

    var gestureScale by mutableFloatStateOf(startScale)
        private set

    var isZooming by mutableStateOf(false)
        private set

    /** Narrower than [isZooming]: one finger also reports a transform, which would freeze scroll. */
    var isPinching by mutableStateOf(false)
        private set

    /** True until every finger is up, so a trailing finger can't scroll out from under the commit. */
    var isScrollLocked by mutableStateOf(false)
        private set

    /** Pinned for the gesture; moving it shifts the pivot and slides content the wrong way. */
    var focalPoint by mutableStateOf(Offset.Unspecified)
        private set

    var lastCommit by mutableStateOf<ScaleCommit?>(null)
        private set

    private val anim = Animatable(REST_SCALE)
    private var settleJob: Job? = null
    private var snapping = false
    private val anchors = mutableListOf<ZoomAnchor>()

    val effectiveScale: Float get() = if (isZooming) gestureScale else committedScale

    /** Extra multiplier during a gesture, exactly 1 when not zooming so the two never compound. */
    val previewFactor: Float
        get() = if (isZooming && committedScale > 0f) gestureScale / committedScale else 1f

    val isZoomed: Boolean get() = committedScale > REST_SCALE + EPSILON

    fun onPointersChanged(count: Int, centroid: Offset) {
        val pinching = count >= 2
        isPinching = pinching
        if (pinching) isScrollLocked = true else if (count == 0) isScrollLocked = false
        if (!pinching) {
            if (isZooming && !snapping) endGesture()
            return
        }
        if (!isZooming) {
            if (centroid != Offset.Unspecified) focalPoint = centroid
            beginGesture()
        }
    }

    private fun beginGesture() {
        // Clear `snapping` first, so the cancelled snap-back's cleanup cannot commit over this gesture.
        snapping = false
        settleJob?.cancel()
        settleJob = null
        isZooming = true
        gestureScale = committedScale
    }

    private fun endGesture() {
        snapping = true
        settleJob = scope.launch { settle() }
    }

    fun applyGesture(zoomChange: Float) {
        if (!isZooming || snapping || zoomChange == 1f) return
        gestureScale = rubberBand(gestureScale * zoomChange)
    }

    private suspend fun settle() {
        val target = gestureScale.coerceIn(MIN_SCALE, MAX_SCALE)
        try {
            if (gestureScale != target) {
                anim.snapTo(gestureScale)
                anim.animateTo(
                    targetValue = target,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessLow,
                    ),
                ) {
                    gestureScale = value
                }
            }
        } finally {
            // Skipped when a new gesture took over, so the band is not yanked back under the fingers.
            if (snapping) {
                settleJob = null
                commit(target)
                snapping = false
            }
        }
    }

    private fun commit(target: Float) {
        val from = committedScale
        val change = if (from != target) ScaleCommit(from, target, focalPoint) else null
        // Anchors fire before the scale is published, so scroll writes land in the same frame.
        if (change != null) for (anchor in anchors.toList()) anchor.onCommit(change)
        committedScale = target
        gestureScale = target
        isZooming = false
        if (change != null) lastCommit = change
    }

    private fun rubberBand(desired: Float): Float = when {
        desired > MAX_SCALE -> MAX_SCALE + (desired - MAX_SCALE) * RUBBER_BAND
        desired < MIN_SCALE -> MIN_SCALE - (MIN_SCALE - desired) * RUBBER_BAND
        else -> desired
    }

    fun addAnchor(anchor: ZoomAnchor) {
        if (anchor !in anchors) anchors += anchor
    }

    fun removeAnchor(anchor: ZoomAnchor) {
        anchors -= anchor
    }

    fun reset() = set(REST_SCALE)

    fun toggleZoom(focal: Offset = Offset.Unspecified) =
        if (isZoomed) set(REST_SCALE, focal) else set(DOUBLE_TAP_SCALE, focal)

    fun set(value: Float, focal: Offset = Offset.Unspecified) {
        val target = clampScale(value)
        if (focal != Offset.Unspecified) focalPoint = focal
        snapping = false
        settleJob?.cancel()
        settleJob = null
        commit(target)
    }

    fun percentLabel(): String = "${(effectiveScale * 100).toInt()}%"
}

@Composable
fun rememberZoomState(initialScale: Float = REST_SCALE): ZoomState {
    val scope = rememberCoroutineScope()
    return remember { ZoomState(scope, initialScale) }
}

/** Held to [MIN_SCALE]..[MAX_SCALE]; NaN, which `coerceIn` passes through, rests. */
fun clampScale(value: Float): Float = if (value.isNaN()) REST_SCALE else value.coerceIn(MIN_SCALE, MAX_SCALE)

/** Same node as the scroll modifier: pinch claimed in the Initial pass, graphicsLayer last. */
fun Modifier.zoomable(state: ZoomState): Modifier = this
    .pointerInput(state) {
        awaitEachGesture {
            var pinched = false
            try {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                do {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val pressed = event.changes.filter { it.pressed }
                    if (pressed.size >= 2) {
                        // Averaged by hand: `calculateCentroid` skips a pointer that just went down.
                        val count = pressed.size
                        state.onPointersChanged(
                            count,
                            Offset(
                                x = pressed.sumOf { it.position.x.toDouble() }.toFloat() / count,
                                y = pressed.sumOf { it.position.y.toDouble() }.toFloat() / count,
                            ),
                        )
                        state.applyGesture(event.calculateZoom())
                        event.changes.forEach { it.consume() }
                        pinched = true
                    } else {
                        state.onPointersChanged(pressed.size, Offset.Unspecified)
                        // The finger left down after a pinch is not a drag, tap or scrollbar grab.
                        if (pinched) event.changes.forEach { it.consume() }
                    }
                } while (event.changes.any { it.pressed })
            } finally {
                // In a `finally` so a torn-down gesture clears the locks and scrolling comes back on.
                state.onPointersChanged(0, Offset.Unspecified)
            }
        }
    }
    .pointerInput(state) {
        detectTapGestures(onDoubleTap = { position -> state.toggleZoom(position) })
    }
    .graphicsLayer {
        val preview = state.previewFactor
        scaleX = preview
        scaleY = preview
        val focal = state.focalPoint
        if (preview != 1f && focal != Offset.Unspecified && size.width > 0f && size.height > 0f) {
            transformOrigin = TransformOrigin(
                pivotFractionX = (focal.x / size.width).coerceIn(0f, 1f),
                pivotFractionY = (focal.y / size.height).coerceIn(0f, 1f),
            )
        }
    }

fun lazyAnchorScrollOffset(focal: Float, fraction: Float, newItemSize: Float, before: Int): Int =
    (before - (focal - fraction * newItemSize)).roundToInt()

fun lazyAnchorDelta(focal: Float, fraction: Float, itemTop: Float, itemSize: Float): Float =
    itemTop - (focal - fraction * itemSize)

class LazyZoomAnchor(
    private val list: LazyListState,
    private val paddingScalesWithZoom: Boolean = false,
) : ZoomAnchor {

    private class Pin(val index: Int, val fraction: Float, val focalY: Float)

    private var pin: Pin? = null

    override fun onCommit(commit: ScaleCommit) {
        pin = null
        val focal = commit.focal
        if (commit.ratio == 1f || focal == Offset.Unspecified) return
        val info = list.layoutInfo
        // Item offsets start at the content origin, but the focal point is a viewport coordinate.
        val before = info.beforeContentPadding
        val items = info.visibleItemsInfo.filter { it.size > 0 }
        // A pinch can start in the gap between items, so fall back to the nearest one.
        val anchor = items.firstOrNull { focal.y >= it.offset + before && focal.y < it.offset + before + it.size }
            ?: items.minByOrNull {
                val top = (it.offset + before).toFloat()
                val bottom = top + it.size
                if (focal.y < top) top - focal.y else focal.y - bottom
            }
            ?: return
        val fraction = ((focal.y - (anchor.offset + before)) / anchor.size).coerceIn(0f, 1f)
        pin = Pin(anchor.index, fraction, focal.y)
        val beforeAfter = if (paddingScalesWithZoom) (before * commit.ratio).roundToInt() else before
        list.requestScrollToItem(
            anchor.index,
            lazyAnchorScrollOffset(focal.y, fraction, anchor.size * commit.ratio, beforeAfter),
        )
    }

    suspend fun settle(zoom: ZoomState) {
        val pinned = pin ?: return
        pin = null
        repeat(REANCHOR_FRAMES) {
            withFrameNanos {}
            if (zoom.isZooming || list.isScrollInProgress) return
            val info = list.layoutInfo
            val current = info.visibleItemsInfo.firstOrNull { it.index == pinned.index } ?: return
            val top = (current.offset + info.beforeContentPadding).toFloat()
            val delta = lazyAnchorDelta(pinned.focalY, pinned.fraction, top, current.size.toFloat())
            if (abs(delta) >= SETTLE_TOLERANCE_PX) list.scrollBy(delta)
        }
    }
}

class ScrollZoomAnchor(private val scroll: ScrollState, val horizontal: Boolean) : ZoomAnchor {

    private class Goal(val target: () -> Float)

    private var goal by mutableStateOf<Goal?>(null)

    /** Pin a supplied target; the bridge paints the shift before settle converges on the new layout. */
    fun pin(target: () -> Float) {
        goal = Goal(target)
    }

    /** A user's own scroll wins over a pending pin. */
    fun cancelPin() {
        goal = null
    }

    override fun onCommit(commit: ScaleCommit) {
        goal = null
        val focal = commit.focal
        if (commit.ratio == 1f || focal == Offset.Unspecified) return
        goal = if (horizontal) {
            // Focal is in content coordinates: screen x is `focal.x - value`. A page grows by exactly the ratio.
            val start = scroll.value
            val target = anchoredScroll(start.toFloat(), focal.x - start, commit)
            Goal { target }
        } else {
            // Held as a fraction, not an offset: text reflow grows the height by more than the ratio.
            val content = (scroll.maxValue.toFloat() + scroll.viewportSize).coerceAtLeast(1f)
            val fraction = (scroll.value + focal.y) / content
            Goal { fraction * (scroll.maxValue.toFloat() + scroll.viewportSize) - focal.y }
        }
    }

    private fun Goal.reachable(): Int = target().coerceIn(0f, scroll.maxValue.toFloat()).roundToInt()

    fun pendingShift(): Float {
        val g = goal ?: return 0f
        return (g.reachable() - scroll.value).toFloat()
    }

    suspend fun settle(zoom: ZoomState) {
        val mine = goal ?: return
        try {
            repeat(REANCHOR_FRAMES) {
                withFrameNanos {}
                if (zoom.isZooming || scroll.isScrollInProgress || goal !== mine) return
                val wanted = mine.reachable()
                if (wanted != scroll.value) scroll.scrollTo(wanted)
            }
        } finally {
            // Not when a newer commit replaced it: that one's bridge has not been paid yet.
            if (goal === mine) goal = null
        }
    }
}

fun Modifier.anchorBridge(anchor: ScrollZoomAnchor): Modifier = graphicsLayer {
    val shift = anchor.pendingShift()
    if (anchor.horizontal) translationX = -shift else translationY = -shift
}

@Composable
fun ZoomAnchorEffect(zoom: ZoomState, anchor: ZoomAnchor) {
    DisposableEffect(zoom, anchor) {
        zoom.addAnchor(anchor)
        onDispose { zoom.removeAnchor(anchor) }
    }
}
