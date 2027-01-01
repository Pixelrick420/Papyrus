package io.github.pixelrick420.papyrus.ui.viewer

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.text.Spannable
import android.text.SpannableString
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextPaint
import android.text.style.BackgroundColorSpan
import android.text.style.CharacterStyle
import android.text.style.ForegroundColorSpan
import android.text.style.UpdateAppearance
import android.util.Log
import android.util.TypedValue
import android.widget.TextView
import io.github.pixelrick420.papyrus.viewer.LATEX_RANGE_REGEX
import io.github.pixelrick420.papyrus.viewer.LatexRange
import io.github.pixelrick420.papyrus.viewer.LatexSpanFactory
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import io.github.pixelrick420.papyrus.R
import io.github.pixelrick420.papyrus.data.LocationKind
import io.github.pixelrick420.papyrus.ui.theme.LocalColorblindMode
import io.github.pixelrick420.papyrus.ui.theme.MarkdownColors
import io.github.pixelrick420.papyrus.viewer.BlockDirection
import io.github.pixelrick420.papyrus.viewer.CodeLanguage
import io.github.pixelrick420.papyrus.viewer.LexStates
import io.github.pixelrick420.papyrus.viewer.MARKDOWN_BASE_TEXT_SP
import io.github.pixelrick420.papyrus.viewer.MarkdownFootnotes
import io.github.pixelrick420.papyrus.viewer.MermaidResult
import io.github.pixelrick420.papyrus.viewer.MarkdownStylePlugin
import io.github.pixelrick420.papyrus.viewer.accessibilityLabel
import io.github.pixelrick420.papyrus.viewer.OfficeBlock
import io.github.pixelrick420.papyrus.viewer.OfficeCell
import io.github.pixelrick420.papyrus.viewer.SyntaxHighlighter
import io.github.pixelrick420.papyrus.viewer.TEXT_LINES_PER_CHUNK
import io.github.pixelrick420.papyrus.viewer.TextChunkView
import io.github.pixelrick420.papyrus.viewer.findMermaidFences
import io.github.pixelrick420.papyrus.viewer.loadOrNull
import io.github.pixelrick420.papyrus.viewer.numberedLines
import io.github.pixelrick420.papyrus.viewer.direction
import io.ratex.RaTeXSpan
import io.noties.markwon.Markwon
import io.noties.markwon.core.spans.CodeBlockSpan
import io.noties.markwon.core.spans.CodeSpan
import io.noties.markwon.core.spans.LinkSpan
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@Composable
private fun ZoomableScrollArea(
    geometry: State<ScrollGeometry>,
    onScrollBy: suspend (Float) -> Unit,
    zoom: ZoomState,
    modifier: Modifier = Modifier,
    scrubPreview: (@Composable BoxScope.(scrubbing: Boolean) -> Unit)? = null,
    content: @Composable (Modifier) -> Unit,
) {
    var scrubbing by remember { mutableStateOf(false) }
    // The preview is a graphicsLayer scale on the child, and a layer does not clip itself, so this
    // unscaled parent must clip or the page grows over the header above.
    Box(modifier.fillMaxSize().clipToBounds()) {
        // Zoom goes on the scrollable: on a wrapper, modifier order decides who wins the drag.
        content(Modifier.fillMaxSize().zoomable(zoom))
        Box(
            Modifier
                .align(Alignment.CenterEnd)
                .width(ScrollbarTouchTarget)
                .fillMaxSize()
                .autoHideScrollbar(
                    geometry,
                    // Higher than the default: lines are short, so the same flick covers more of the
                    // document and the estimated offset is noisier, and the knob showed too eagerly.
                    showVelocity = TEXT_SHOW_VELOCITY,
                    topClearance = ZoomBadgeTopClearance,
                    zoom = zoom,
                    onScrollBy = onScrollBy,
                    onGrab = { scrubbing = it },
                ),
        )
        scrubPreview?.invoke(this, scrubbing)
    }
}

@Composable
private fun ScaledTypography(scale: Float, content: @Composable () -> Unit) {
    if (scale == 1f) {
        content()
        return
    }
    val density = LocalDensity.current
    CompositionLocalProvider(
        LocalDensity provides Density(density = density.density, fontScale = density.fontScale * scale),
        content = content,
    )
}

@Composable
fun MarkdownViewer(
    markwon: Markwon,
    source: String,
    text: Spanned,
    viewState: MarkdownViewState<Spanned>,
    findQuery: String,
    zoom: ZoomState,
    modifier: Modifier = Modifier,
    position: PositionHooks = PositionHooks.None,
    speaking: TtsHighlight? = null,
    ttsLocked: Boolean = false,
    arrival: ArrivalHighlight? = null,
    highlightAlpha: Float = 1f,
    latexFactory: LatexSpanFactory? = null,
    truncationNotice: String? = null,
) {
    val scroll = rememberScrollState()
    val geometry = rememberScrollGeometry(scroll)
    val textColor = MaterialTheme.colorScheme.onSurface.toArgb()
    val linkColor = MaterialTheme.colorScheme.primary.toArgb()
    // The same palette as a source file, picked the same way, so a fenced block matches the code viewer.
    val surface = MaterialTheme.colorScheme.surface
    val codeStyles = remember(surface) { SyntaxPalette.forSurface(surface).codeStyles() }
    // Light/dark comes from the surface, exactly as for the code palette; colour-blind is a separate switch.
    val colorblind = LocalColorblindMode.current
    val headingPalette = remember(surface, colorblind) {
        MarkdownColors.headingPalette(dark = isDarkSurface(surface), colorblind = colorblind)
    }
    val baseTextPx = with(LocalDensity.current) { MARKDOWN_BASE_SP.toPx() }
    // Pixels, not sp: `TextView.textSize` reads sp, so handing it `toPx()` scaled the body by the
    // density twice.
    val textPx = baseTextPx * zoom.committedScale
    val paintKey = remember(textPx, textColor, linkColor) { MarkdownPaintKey(textPx, textColor, linkColor) }
    val decorate = remember(latexFactory) { { base: Spanned -> base.withLatexPlaceholders(latexFactory) } }
    var rendered by remember(text) {
        val initial = decorate(text)
        viewState.seed(initial, paintKey)
        mutableStateOf<Spanned>(initial)
    }
    LaunchedEffect(text, paintKey) {
        val cached = viewState.request(paintKey)
        if (cached != null) {
            rendered = cached
            return@LaunchedEffect
        }
        val fresh = withContext(MarkdownRenderDispatcher + NonCancellable) {
            decorate(markwon.toMarkdown(source))
        }
        viewState.publish(paintKey, fresh)
        if (viewState.isLatest(paintKey)) rendered = fresh
    }
    val settledQuery = rememberSettledQuery(findQuery)
    val matches by produceState(initialValue = emptyList<IntRange>(), text, settledQuery) {
        value = if (settledQuery.isBlank()) {
            emptyList()
        } else {
            withContext(MarkdownRenderDispatcher) { findMatchRanges(text, settledQuery) }
        }
    }
    val highlighted by produceState(initialValue = rendered, rendered, matches) {
        value = if (matches.isEmpty()) {
            rendered
        } else {
            withContext(MarkdownRenderDispatcher) { rendered.withHighlightRanges(matches) }
        }
    }
    val sections = remember(text, truncationNotice) {
        val tail = truncationNotice?.let { text.lastIndexOf(it) }?.takeIf { it >= 0 } ?: text.length
        foldSections(text, text.headingMarks(), tail)
    }
    val sectionsState = rememberUpdatedState(sections)
    val foldedState = rememberUpdatedState(viewState.folded)
    val toggleFold = remember(viewState) {
        { heading: IntRange ->
            val section = sectionsState.value.firstOrNull { it.heading == heading }
            if (section != null) {
                val next = if (section.id in foldedState.value) foldedState.value - section.id else foldedState.value + section.id
                viewState.setFolded(next)
            }
        }
    }
    val shownFolded = remember(viewState.folded, matches, sections) {
        viewState.folded.openForFind(matches, sections)
    }
    val fences = remember(text) { findMermaidFences(text) }
    val results = viewState.mermaidResults
    var appliedMermaid by remember(text) { mutableStateOf(emptyList<MermaidResult>()) }
    LaunchedEffect(results, fences.size) {
        if (results.isEmpty()) return@LaunchedEffect
        if (results.size >= fences.size) {
            appliedMermaid = results
        } else {
            delay(MERMAID_APPLY_DELAY_MS)
            appliedMermaid = results
        }
    }
    var diagramWidthPx by remember { mutableIntStateOf(0) }
    var openDiagramIndex by rememberSaveable(source) { mutableIntStateOf(-1) }
    val density = LocalDensity.current.density
    val foldPalette by rememberUpdatedState(
        FoldPalette(
            chip = MaterialTheme.colorScheme.surfaceVariant.toArgb(),
            ink = MaterialTheme.colorScheme.onSurfaceVariant.toArgb(),
        ),
    )
    val resources = LocalContext.current.resources
    val cardSurface = MaterialTheme.colorScheme.surfaceVariant.toArgb()
    val cardInk = MaterialTheme.colorScheme.onSurfaceVariant.toArgb()
    val cardPalette = remember(cardSurface, cardInk) { MermaidCardPalette(cardSurface, cardInk) }
    val labels = remember(shownFolded, sections, text, resources) {
        val result = mutableMapOf<Int, String>()
        for (section in sections) {
            if (section.id in shownFolded) {
                val count = section.hiddenLines(text)
                result[section.id] = resources.getQuantityString(R.plurals.viewer_lines_hidden, count, count)
            }
        }
        result
    }
    val diagrams = remember(
        appliedMermaid,
        fences,
        shownFolded,
        matches,
        diagramWidthPx,
        density,
        scroll.viewportSize,
        viewState,
        cardPalette,
        resources,
    ) {
        sections.mermaidCollapsesFor(
            fences = fences,
            results = appliedMermaid,
            folded = shownFolded,
            matches = matches,
            availableWidthPx = diagramWidthPx.toFloat(),
            density = density,
            maxHeightPx = scroll.viewportSize * 2f,
            picture = viewState::mermaidPicture,
            cardLabel = resources.getString(R.string.viewer_mermaid_card),
            cardPalette = { cardPalette },
        )
    }
    val collapses = remember(shownFolded, sections, labels, diagrams) {
        sections.collapsesFor(shownFolded) { section -> FoldChipSpan(labels.getValue(section.id)) { foldPalette } } + diagrams
    }
    val diagramSemantics = remember(diagrams, appliedMermaid, resources) {
        val fallback = resources.getString(R.string.viewer_mermaid_title)
        diagrams.mapNotNull { collapse ->
            val span = collapse.span as? MermaidTapSpan ?: return@mapNotNull null
            val scene = (appliedMermaid.getOrNull(span.fenceIndex) as? MermaidResult.Ready)?.scene
                ?: return@mapNotNull null
            DiagramSemantic(collapse.range, span.fenceIndex, scene.accessibilityLabel(fallback))
        }
    }
    val diagramSemanticsState = rememberUpdatedState(diagramSemantics)
    val openDiagram = remember(openDiagramIndex, fences, appliedMermaid, viewState, diagramSemantics) {
        val ready = appliedMermaid.getOrNull(openDiagramIndex) as? MermaidResult.Ready ?: return@remember null
        val picture = safePicture(ready.scene, viewState::mermaidPicture) ?: return@remember null
        val label = diagramSemantics.firstOrNull { it.fenceIndex == openDiagramIndex }?.label
        MermaidViewerDiagram(fences[openDiagramIndex].source, picture, label)
    }
    // Collapsing walks every span in the document, so it runs off the main thread. With no folds the
    // highlighted instance is already the display and needs no copy at all.
    val display by produceState(initialValue = highlighted, highlighted, collapses) {
        value = if (collapses.isEmpty()) highlighted else withContext(MarkdownRenderDispatcher + NonCancellable) {
            highlighted.collapsed(collapses)
        }
    }
    val revealOffset: suspend (Int) -> Unit = { offset ->
        val next = viewState.folded.revealing(listOf(offset), sections)
        if (next != viewState.folded) {
            viewState.setFolded(next)
            // The new display reaches the TextView a composition and a measure later.
            withFrameNanos { }
        }
    }
    val reveal by rememberUpdatedState(revealOffset)
    val arrivalRange = remember(text, arrival?.term) {
        arrival?.term?.let { findMatchRanges(text, it).firstOrNull() }
    }
    val arrivalSpans = remember { ArrivalSpans() }
    val textState = remember { MarkdownTextState() }
    val latexApplier = remember(latexFactory) { LatexApplier(RaTeXSpan::class.java) }
    // The column's own 16.dp padding sits above the text inside the scrolled content.
    val contentTopPx = with(LocalDensity.current) { 16.dp.toPx() }
    MarkdownPositionEffects(
        scroll = scroll,
        layout = { textState.view?.layout },
        textLength = text.length,
        zoom = zoom,
        position = position,
        target = rememberRestoredTarget(LocationKind.CHAR, text.length, position),
        contentTopPx = contentTopPx,
        reveal = revealOffset,
    )
    val spoken = rememberSpokenRange(speaking, text, ttsLocked) { scroll.viewportSize }
    val spokenSpans = remember { SpokenSpans() }
    val sentenceColor = spokenSentenceColor().toArgb()
    val wordColor = spokenWordColor().toArgb()
    // Scroll only when the voice reaches a new line so same-line words don't cancel active scrolls.
    val followScope = rememberCoroutineScope()
    val followMemo = remember { MarkdownFollowMemo() }
    val followMarginPx = with(LocalDensity.current) { FollowTopMargin.toPx() }
    val spokenOffset = spoken?.target
    LaunchedEffect(spokenOffset, ttsLocked) {
        if (spokenOffset == null || !ttsLocked) {
            // Unlocked, or nothing is being read: locking again starts from nothing and follows at once.
            followMemo.line = -1
            return@LaunchedEffect
        }
        reveal(spokenOffset)
        snapshotFlow { scroll.maxValue }.first { it != Int.MAX_VALUE }
        val layout = textState.view?.layout ?: return@LaunchedEffect
        val line = layout.getLineForOffset(spokenOffset.coerceIn(0, layout.text.length))
        if (line == followMemo.line) return@LaunchedEffect
        followMemo.line = line
        val lineTop = layout.getLineTop(line)
        val viewport = scroll.viewportSize.toFloat()
        val window = followWindow((layout.getLineBottom(line) - lineTop).toFloat(), viewport, followMarginPx)
        val delta = followScrollDelta(contentTopPx + lineTop - scroll.value, window, viewport)
        if (delta != 0f) {
            val target = (scroll.value + delta).roundToInt().coerceIn(0, scroll.maxValue)
            followScope.launch { scroll.animateScrollTo(target, spring(stiffness = Spring.StiffnessMediumLow)) }
        }
    }
    val opener = LocalLinkOpener.current
    // A commit re-wraps the text, so the anchor pins the paragraph at the commit; the text reaches its
    // new height a measure later, so the scroll follows and the bridge paints between.
    val anchor = remember(scroll) { ScrollZoomAnchor(scroll, horizontal = false) }
    ZoomAnchorEffect(zoom, anchor)
    val pinner = remember(scroll, anchor, contentTopPx) { MarkdownScrollPinner(anchor, scroll, contentTopPx) }
    var pinVersion by remember { mutableIntStateOf(0) }
    LaunchedEffect(zoom.lastCommit) {
        zoom.lastCommit?.let { anchor.settle(zoom) }
    }
    LaunchedEffect(pinVersion) {
        if (pinVersion == 0) return@LaunchedEffect
        withFrameNanos { }
        anchor.settle(zoom)
    }
    LaunchedEffect(scroll) {
        snapshotFlow { scroll.isScrollInProgress }.collect { if (it) pinner.cancel() }
    }

    val movement = remember(opener, scroll, contentTopPx, followMarginPx, toggleFold, reveal) {
        GuardedLinkMovementMethod(
            onLink = { url ->
                val offset = textState.text?.footnoteOffset(url)
                if (offset == null) {
                    opener(url)
                } else {
                    followScope.launch {
                        reveal(offset)
                        val layout = textState.view?.layout ?: return@launch
                        val line = layout.getLineForOffset(offset.coerceIn(0, layout.text.length))
                        val target =
                            (contentTopPx + layout.getLineTop(line) - followMarginPx).roundToInt().coerceIn(0, scroll.maxValue)
                        scroll.animateScrollTo(target, spring(stiffness = Spring.StiffnessMediumLow))
                    }
                }
            },
            onHeadingTap = toggleFold,
            onHeadingPin = { offset -> pinner.capture(textState.view?.layout, offset) },
            onDiagramTap = { index -> openDiagramIndex = index },
        )
    }

    ZoomableScrollArea(geometry, { if (!ttsLocked) scroll.scrollBy(it) }, zoom, modifier, scrubPreview = { _ ->
        openDiagram?.let { diagram -> MermaidViewer(diagram = diagram, onClose = { openDiagramIndex = -1 }) }
    }) { scrollModifier ->
        ScaledTypography(zoom.committedScale) {
            SelectionContainer {
                Column(
                    scrollModifier
                        .verticalScroll(scroll, enabled = !zoom.isScrollLocked && !ttsLocked)
                        .anchorBridge(anchor)
                        .padding(16.dp),
                ) {
                    AndroidView(
                        modifier = Modifier.fillMaxWidth().onSizeChanged { diagramWidthPx = it.width },
                        // Native TextView: outside the Compose type system, its size tracks that scale.
                        factory = { context ->
                            MarkdownTextView(context).apply {
                                setTextSize(TypedValue.COMPLEX_UNIT_PX, textPx)
                                setLineSpacing(0f, LINE_SPACING_MULTIPLIER)
                                // The setter, not `isTextSelectable = true`: that resolves to the
                                // read-only val.
                                setTextIsSelectable(true)
                                exposeMarkdownSemantics(
                                    sections = { sectionsState.value },
                                    folded = { foldedState.value },
                                    onFold = toggleFold,
                                    diagrams = { diagramSemanticsState.value },
                                    onDiagram = { index -> openDiagramIndex = index },
                                )
                            }
                        },
                        update = { view ->
                            view.setTextColor(textColor)
                            view.setLinkTextColor(linkColor)
                            view.movementMethod = movement
                            // Committed scale, not live: the preview layer paints the in-flight gesture, and
                            // resizing per frame relaid out the whole document.
                            view.setTextSize(TypedValue.COMPLEX_UNIT_PX, textPx)
                            // Code and heading colours follow the theme, which can change while the text stays.
                            markwon.getPlugin(MarkdownStylePlugin::class.java)?.applyTheme(view, codeStyles, headingPalette)
                            // Only on a change: setting text kills a copy in progress; the view too, since
                            // `ScaledTypography` composes differently at 1x.
                            if (textState.view !== view || textState.text !== display) {
                                pinner.captureIfIdle(view.layout)
                                textState.view = view
                                textState.text = display
                                // The display may be a collapsed copy with the same offsets; copy reads this.
                                view.source = highlighted
                                markwon.setParsedMarkdown(view, display)
                                view.refreshMarkdownSemantics()
                                if (pinner.apply { textState.view?.layout }) pinVersion++
                            }
                            // Restores cached formulas after a re-set, and after find rebuilds the text.
                            val spanText = view.text as? Spannable
                            if (spanText != null) latexApplier.apply(spanText)
                            // After any re-set of the text, which drops every span it had.
                            spokenSpans.show(view, spoken, sentenceColor, wordColor)
                            arrivalSpans.show(view, arrivalRange, highlightAlpha, textColor)
                        },
                    )
                }
            }
        }
    }

    LaunchedEffect(latexFactory, textPx, textColor) {
        val factory = latexFactory ?: return@LaunchedEffect
        if (factory.ranges.isEmpty()) return@LaunchedEffect

        coroutineScope {
            val deferreds = factory.createSpans(this, textPx, textColor)
            var from = 0
            while (from < deferreds.size) {
                val to = minOf(from + LATEX_APPLY_BATCH, deferreds.size)
                val rendered = (from until to).map { deferreds[it].await() }
                for ((range, span) in rendered) latexApplier.resolve(range, span)
                val text = textState.view?.text as? Spannable ?: continue
                latexApplier.apply(text)
                textState.view?.postInvalidate()
                from = to
            }
        }
    }
}

private fun Spanned.footnoteOffset(url: String): Int? =
    MarkdownFootnotes.target(getSpans(0, length, LinkSpan::class.java).map { getSpanStart(it) to it.link }, url)

// Plain fields, not Compose state: the update block runs during layout, and state would recompose
// on every set.
private class MarkdownTextState {
    var view: TextView? = null
    var text: Spanned? = null
}

private class MarkdownFollowMemo {
    var line = -1
}

private class FoldPalette(val chip: Int, val ink: Int)

/** Drawn where the hidden lines were; the palette is read on each draw, so a theme change needs no re-set. */
private class FoldChipSpan(
    private val label: String,
    private val palette: () -> FoldPalette,
) : CollapsedSpan() {

    override fun getSize(paint: Paint, text: CharSequence?, start: Int, end: Int, fm: Paint.FontMetricsInt?): Int =
        (paint.measureText(label) + paint.textSize * 0.6f).roundToInt()

    override fun draw(
        canvas: Canvas,
        text: CharSequence?,
        start: Int,
        end: Int,
        x: Float,
        top: Int,
        y: Int,
        bottom: Int,
        paint: Paint,
    ) {
        val colors = palette()
        val pad = paint.textSize * 0.3f
        val width = paint.measureText(label) + pad * 2
        val radius = paint.textSize * 0.2f
        val previous = paint.color
        paint.color = colors.chip
        canvas.drawRoundRect(RectF(x, top.toFloat(), x + width, bottom.toFloat()), radius, radius, paint)
        paint.color = colors.ink
        canvas.drawText(label, x + pad, y - (paint.descent() + paint.ascent()) / 2f, paint)
        paint.color = previous
    }
}

// Moved in place, so a new word costs a repaint and not the re-setting of the whole document, which would also drop a selection in progress.
private class SpokenSpans {
    private val sentence = SpokenSpan()
    private val word = SpokenSpan()
    private var shown = false

    fun show(view: TextView, range: SpokenRange?, sentenceColor: Int, wordColor: Int) {
        // Nothing read now and nothing drawn before: the common case costs nothing.
        if (range == null && !shown) return
        shown = range != null
        val text = view.text as? Spannable ?: return
        sentence.color = sentenceColor
        word.color = wordColor
        // Taken off and put back sentence first, so the word is always the span drawn on top.
        text.removeSpan(sentence)
        text.removeSpan(word)
        attach(text, sentence, range?.sentence)
        attach(text, word, range?.word)
        view.invalidate()
    }

    private fun attach(text: Spannable, span: SpokenSpan, range: IntRange?) {
        if (range == null) return
        val from = range.first.coerceIn(0, text.length)
        val to = (range.last + 1).coerceIn(from, text.length)
        if (to > from) text.setSpan(span, from, to, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }
}

private class SpokenSpan : CharacterStyle(), UpdateAppearance {
    var color = 0

    override fun updateDrawState(ds: TextPaint) {
        ds.bgColor = color
    }
}

private class FadingMatchSpan : CharacterStyle(), UpdateAppearance {
    var background = 0
    var foreground = 0

    override fun updateDrawState(ds: TextPaint) {
        ds.bgColor = background
        ds.color = foreground
    }
}

// Moved in place and only its paint changes, so a fade costs a repaint rather than re-setting the document, which would drop a selection in progress.
private class ArrivalSpans {
    private val span = FadingMatchSpan()
    private var attachedTo: Spannable? = null

    fun show(view: TextView, range: IntRange?, alpha: Float, baseTextColor: Int) {
        val text = view.text as? Spannable
        // A re-set text replaces the Spannable and takes the old span with it; otherwise the span is
        // moved to the new range, or taken off when there is nothing left to mark.
        val hadSpan = attachedTo != null
        attachedTo?.removeSpan(span)
        attachedTo = null
        if (text == null || range == null) {
            if (hadSpan) view.invalidate()
            return
        }
        val faded = alpha.coerceIn(0f, 1f)
        val from = range.first.coerceIn(0, text.length)
        val to = (range.last + 1).coerceIn(from, text.length)
        if (to <= from || faded <= 0f) {
            view.invalidate()
            return
        }
        span.background = ActiveMatchColor.copy(alpha = faded).toArgb()
        span.foreground = lerp(MatchTextColor, Color(baseTextColor), 1f - faded).toArgb()
        text.setSpan(span, from, to, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        attachedTo = text
        view.invalidate()
    }
}

internal class LatexPlaceholderSpan(val range: LatexRange)

internal fun Spanned.withLatexPlaceholders(latexFactory: LatexSpanFactory?): SpannableStringBuilder {
    val builder = SpannableStringBuilder(this)
    val factoryRanges = latexFactory?.ranges.orEmpty()
    if (factoryRanges.isNotEmpty()) {
        val codeRanges = buildList {
            addAll(builder.codeRanges(CodeSpan::class.java))
            addAll(builder.codeRanges(CodeBlockSpan::class.java))
        }
        val renderedRanges = renderedLatexRanges(builder.toString(), codeRanges)
        pairLatexRanges(builder.toString(), renderedRanges, factoryRanges).reversed().forEach { (rendered, factoryRange) ->
            builder.setSpan(
                LatexPlaceholderSpan(factoryRange),
                rendered.first,
                rendered.last + 1,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
            )
        }
    }
    return builder
}

private fun <T : Any> Spanned.codeRanges(type: Class<T>): List<IntRange> =
    getSpans(0, length, type).map { getSpanStart(it) until getSpanEnd(it) }

internal fun renderedLatexRanges(text: String, codeRanges: List<IntRange>): List<IntRange> {
    val chars = text.toCharArray()
    for (range in codeRanges) {
        for (i in range) if (i in chars.indices && chars[i] == '$') chars[i] = ' '
    }
    return LATEX_RANGE_REGEX.findAll(chars.concatToString()).map { it.range }.toList()
}

// CommonMark can consume emphasis markers and backslashes, so compare without them.
private const val LATEX_KEY_IGNORED = "*_~`\\ \t\r\n\u00A0"

private fun latexKey(latex: String) = latex.filterNot { it in LATEX_KEY_IGNORED }

// A table formula duplicated later in the body pairs with the table's source entry; the drawn math is identical.
internal fun pairLatexRanges(
    text: String,
    rendered: List<IntRange>,
    formulas: List<LatexRange>,
): List<Pair<IntRange, LatexRange>> {
    val keys = formulas.map { latexKey(it.latex) }
    var next = 0
    return rendered.mapNotNull { range ->
        val wanted = latexKey(text.substring(range.first + 2, range.last - 1))
        val found = (next until formulas.size).firstOrNull { keys[it] == wanted } ?: return@mapNotNull null
        next = found + 1
        range to formulas[found]
    }
}

/** One debounce for highlighting and for the folds find opens, so the two never disagree. */
@Composable
private fun rememberSettledQuery(query: String): String {
    var settled by remember { mutableStateOf(query) }
    LaunchedEffect(query) {
        if (query.isBlank()) {
            settled = query
            return@LaunchedEffect
        }
        kotlinx.coroutines.delay(HIGHLIGHT_DEBOUNCE_MS)
        settled = query
    }
    return settled
}

private fun Spanned.withHighlightRanges(ranges: List<IntRange>): Spanned {
    val result = SpannableString(this)
    for (range in ranges) {
        // One span object per match: `setSpan` moves an object attached elsewhere, so a shared
        // instance left only the last match highlighted.
        result.setSpan(
            BackgroundColorSpan(OtherMatchColor.toArgb()),
            range.first,
            range.last + 1,
            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
        )
        result.setSpan(
            ForegroundColorSpan(MatchTextColor.toArgb()),
            range.first,
            range.last + 1,
            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
        )
    }
    return result
}

// None of these change the chunk list, so a settings toggle redraws rows and re-measures nothing read from the file.
@Immutable
class PlainTextOptions(
    val wrapLines: Boolean = true,
    val hyphenate: Boolean = false,
    val showLineNumbers: Boolean = false,
    val language: CodeLanguage? = null,
    val lexStates: LexStates? = null,
    val lineCount: Int = 0,
    val maxLineColumns: Int = 0,
    val truncated: Boolean = false,
    val endsWithNewline: Boolean = false,
)

@Composable
fun PlainTextViewer(
    chunks: TextChunkView,
    findQuery: String,
    activeHit: Int?,
    activeOccurrence: Int?,
    zoom: ZoomState,
    modifier: Modifier = Modifier,
    options: PlainTextOptions = PlainTextOptions(),
    position: PositionHooks = PositionHooks.None,
    speaking: TtsHighlight? = null,
    ttsLocked: Boolean = false,
    highlightAlpha: Float = 1f,
    onlyActive: Boolean = false,
) {
    val restoreTarget = rememberRestoredTarget(LocationKind.CHUNK, chunks.size, position)
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = restoreTarget?.unit ?: 0)
    val geometry = rememberLazyScrollGeometry(listState)
    LazyPositionEffects(listState, LocationKind.CHUNK, chunks.size, zoom, position, restoreTarget)

    // A large file's chunks are decoded the first time they are asked for. Asking for the ones around the
    // screen here, off the main thread, means a scroll finds them already held.
    LaunchedEffect(chunks, listState) {
        snapshotFlow { listState.firstVisibleItemIndex }.collectLatest { first ->
            withContext(Dispatchers.IO) {
                for (i in (first - PREFETCH_BEHIND).coerceAtLeast(0)..(first + PREFETCH_AHEAD).coerceAtMost(chunks.size - 1)) {
                    // Best effort: a chunk that fails here shows its retry row when it scrolls into view.
                    chunks.loadOrNull(i) { Log.w(TAG, "Chunk $i prefetch failed: ${it.javaClass.simpleName}") }
                }
            }
        }
    }

    // A chunk is 40 lines, so it can be taller than the screen. This brings the chunk in; its own
    // `FindText` then scrolls to the current match inside it, once per step.
    val reveal = remember(activeHit, activeOccurrence, findQuery) { RevealTicket() }
    LaunchedEffect(reveal) {
        activeHit?.let { listState.scrollToItemUnlessVisible(it) }
    }

    // Read aloud, lock on: the chunk being read is brought in the way a find result is, and its own
    // text then scrolls to the line. Unlocked, the reader is left wherever they are.
    val spokenChunk = speaking?.anchor
    LaunchedEffect(spokenChunk, ttsLocked) {
        if (ttsLocked && spokenChunk != null && spokenChunk in 0 until chunks.size) {
            listState.scrollToItemUnlessVisible(spokenChunk)
        }
    }

    val anchor = remember(listState) { LazyZoomAnchor(listState) }
    ZoomAnchorEffect(zoom, anchor)
    LaunchedEffect(zoom.lastCommit) {
        zoom.lastCommit?.let { anchor.settle(zoom) }
    }

    // One sideways scroll for the whole list, so every chunk moves together; the vertical anchors only
    // know about rows, so this one keeps the column under a pinch where it was.
    val sideways = rememberScrollState()
    val sidewaysAnchor = remember(sideways) { SidewaysZoomAnchor(sideways) }
    ZoomAnchorEffect(zoom, sidewaysAnchor)
    LaunchedEffect(zoom.lastCommit) {
        zoom.lastCommit?.let { sidewaysAnchor.settle(zoom) }
    }

    val numbered = remember(options.lineCount, options.endsWithNewline) {
        numberedLines(options.lineCount, options.endsWithNewline)
    }
    val scrubPreview: @Composable BoxScope.(Boolean) -> Unit = { scrubbing ->
        LineScrubPreview(listState, chunks, numbered, scrubbing)
    }
    ZoomableScrollArea(geometry, { if (!ttsLocked) listState.scrollBy(it) }, zoom, modifier, scrubPreview) { scrollModifier ->
        ScaledTypography(zoom.committedScale) {
            PlainTextList(
                chunks = chunks,
                findQuery = findQuery,
                activeHit = activeHit,
                activeOccurrence = activeOccurrence,
                options = options,
                listState = listState,
                sideways = sideways,
                reveal = reveal,
                zoom = zoom,
                speaking = speaking,
                ttsLocked = ttsLocked,
                highlightAlpha = highlightAlpha,
                onlyActive = onlyActive,
                modifier = scrollModifier,
            )
        }
    }
}

@Composable
private fun PlainTextList(
    chunks: TextChunkView,
    findQuery: String,
    activeHit: Int?,
    activeOccurrence: Int?,
    options: PlainTextOptions,
    listState: LazyListState,
    sideways: ScrollState,
    reveal: RevealTicket,
    zoom: ZoomState,
    speaking: TtsHighlight?,
    ttsLocked: Boolean,
    highlightAlpha: Float,
    onlyActive: Boolean,
    modifier: Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace)
    // Hyphenation needs the paragraph break strategy. Only the text gets it: the gutter's numbers never wrap.
    val bodyStyle = remember(textStyle, options.hyphenate) {
        if (options.hyphenate) textStyle.copy(lineBreak = LineBreak.Paragraph, hyphens = Hyphens.Auto) else textStyle
    }
    val measurer = rememberTextMeasurer(cacheSize = NUMBER_LAYOUT_CACHE)
    // Monospace, so one measured run gives the width of every column, in the pixels of the
    // current zoom.
    val columnPx = remember(measurer, textStyle) { measurer.measure(COLUMN_PROBE, textStyle).size.width / COLUMN_PROBE.length.toFloat() }
    val linePx = remember(measurer, bodyStyle) { measurer.measure(LINE_PROBE, bodyStyle).size.height.toFloat() }
    val placeholderHeight = with(density) { linePx.toDp() } * TEXT_LINES_PER_CHUNK + ChunkVerticalPadding * 2

    val gutter = if (options.showLineNumbers) {
        val ruleGapPx = with(density) { GutterRuleGap.toPx() }
        val digits = gutterDigits(options.lineCount, options.endsWithNewline)
        val numberFieldPx = columnPx * digits
        val numberColor = colors.onSurfaceVariant.copy(alpha = GUTTER_ALPHA)
        val dividerColor = colors.outlineVariant
        // Remembered, so the chunks on screen are not all handed a new object, and recompose, on
        // every pass.
        remember(numberFieldPx, ruleGapPx, measurer, textStyle, numberColor, dividerColor) {
            Gutter(
                numberFieldPx = numberFieldPx,
                ruleGapPx = ruleGapPx,
                widthPx = numberFieldPx + ruleGapPx,
                measurer = measurer,
                style = textStyle.copy(color = numberColor),
                dividerColor = dividerColor,
            )
        }
    } else {
        null
    }
    val gutterWidth = with(density) { (gutter?.widthPx ?: 0f).toDp() }

    // The widest line sets the extent, not the composed lines: a width that followed the visible chunks would
    // drag the sideways position as the list scrolls. Capped under Compose's layout-dimension limit.
    val unwrappedWidth: Dp? = if (options.wrapLines) {
        null
    } else {
        with(density) { ((gutter?.widthPx ?: 0f) + (options.maxLineColumns + 2) * columnPx).coerceAtMost(MAX_UNWRAPPED_WIDTH_PX).toDp() }
    }

    val syntaxPalette = SyntaxPalette.forSurface(colors.surface)
    // Read when the line being read is placed, not while composing: the list's layout changes every frame.
    val viewportHeight = remember(listState) { { listState.layoutInfo.viewportSize.height } }

    SelectionContainer {
        LazyColumn(
            if (options.wrapLines) modifier else modifier.horizontalScroll(sideways, enabled = !zoom.isScrollLocked),
            // The state the scrollbar, zoom anchor and find all read; without it the list
            // scrolls its own private state and they see an empty one.
            state = listState,
            // Locked to the voice, the reader cannot scroll; the list still moves for the follow.
            userScrollEnabled = !zoom.isScrollLocked && !ttsLocked,
            // Trailing pad clears the scrollbar overlay.
            contentPadding = PaddingValues(start = 16.dp, end = 20.dp, top = 16.dp, bottom = 16.dp),
        ) {
            items(chunks.size) { index ->
                // Every match in the chunk, but only in composed chunks, so big files stay cheap.
                // Only the active chunk knows which of its matches is current; the rest are all yellow.
                val isActive = index == activeHit
                TextChunk(
                    chunks = chunks,
                    index = index,
                    isLast = index == chunks.size - 1,
                    placeholderHeight = placeholderHeight,
                    highlight = findHighlightFor(
                        findQuery,
                        activeOccurrence = activeOccurrence.takeIf { isActive },
                        alpha = highlightAlpha,
                        onlyActive = onlyActive,
                    ),
                    reveal = reveal.takeIf { isActive },
                    style = bodyStyle,
                    options = options,
                    syntaxPalette = syntaxPalette,
                    gutter = gutter,
                    gutterWidth = gutterWidth,
                    width = unwrappedWidth,
                    speaking = speaking?.takeIf { it.anchor == index },
                    followVoice = ttsLocked,
                    viewportHeight = viewportHeight,
                )
            }
            if (options.truncated) {
                item(key = TRUNCATED_ITEM_KEY) {
                    Text(
                        text = stringResource(R.string.viewer_truncated),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                        modifier = Modifier.padding(start = gutterWidth, top = 12.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun TextChunk(
    chunks: TextChunkView,
    index: Int,
    isLast: Boolean,
    placeholderHeight: Dp,
    highlight: FindHighlight?,
    reveal: RevealTicket?,
    style: TextStyle,
    options: PlainTextOptions,
    syntaxPalette: SyntaxPalette,
    gutter: Gutter?,
    gutterWidth: Dp,
    width: Dp?,
    speaking: TtsHighlight?,
    followVoice: Boolean,
    viewportHeight: () -> Int,
) {
    var reload by remember { mutableIntStateOf(0) }
    val initial = chunks.peek(index)
    val loaded by produceState<ChunkText>(
        initialValue = initial?.let(ChunkText::Ready) ?: ChunkText.Loading,
        chunks,
        index,
        reload,
    ) {
        if (initial == null) {
            value = chunks.loadOrNull(index)?.let(ChunkText::Ready) ?: ChunkText.Failed
        }
    }
    when (val result = loaded) {
        ChunkText.Loading -> Box(Modifier.fillMaxWidth().height(placeholderHeight))
        ChunkText.Failed -> Text(
            text = stringResource(R.string.viewer_chunk_error),
            style = style.copy(color = MaterialTheme.colorScheme.error),
            modifier = Modifier
                .fillMaxWidth()
                .height(placeholderHeight)
                .clickable { reload++ }
                .padding(start = gutterWidth, top = ChunkVerticalPadding),
        )
        is ChunkText.Ready -> ChunkTextContent(
            text = result.text,
            index = index,
            isLast = isLast,
            highlight = highlight,
            reveal = reveal,
            style = style,
            options = options,
            syntaxPalette = syntaxPalette,
            gutter = gutter,
            gutterWidth = gutterWidth,
            width = width,
            speaking = speaking,
            followVoice = followVoice,
            viewportHeight = viewportHeight,
        )
    }
}

private sealed interface ChunkText {
    data object Loading : ChunkText
    data object Failed : ChunkText
    data class Ready(val text: String) : ChunkText
}

@Composable
private fun ChunkTextContent(
    text: String,
    index: Int,
    isLast: Boolean,
    highlight: FindHighlight?,
    reveal: RevealTicket?,
    style: TextStyle,
    options: PlainTextOptions,
    syntaxPalette: SyntaxPalette,
    gutter: Gutter?,
    gutterWidth: Dp,
    width: Dp?,
    speaking: TtsHighlight?,
    followVoice: Boolean,
    viewportHeight: () -> Int,
) {
    val language = options.language
    val startState by produceState(options.lexStates?.get(index) ?: 0, options.lexStates, index) {
        val states = options.lexStates
        if (states != null) {
            states.ensure(index)
            value = states[index]
        }
    }
    // Per chunk and on demand, so a file only pays for the part on screen. A chunk over the cap is minified
    // code, which colour does not help and tens of thousands of spans would slow down.
    val syntax = remember(text, language, startState, syntaxPalette) {
        language?.takeIf { text.length <= SyntaxHighlighter.MAX_HIGHLIGHT_CHARS }?.let {
            SyntaxStyling(SyntaxHighlighter.tokenize(it, text, startState), syntaxPalette)
        }
    }

    // The numbers are drawn from the text's own layout, one per source line at the top of its first row, so a
    // wrapped line still has a single number. Drawn, not laid out, so they are never selected or copied.
    var layout by remember(text) { mutableStateOf<TextLayoutResult?>(null) }
    val lineStarts = remember(text, gutter != null, isLast) {
        if (gutter == null) NO_LINES else lineStartOffsets(text, dropEmptyTail = isLast)
    }
    val firstLine = index * TEXT_LINES_PER_CHUNK + 1
    // Precomputed once per layout to keep the draw pass free of text measurement allocations.
    val marks = remember(layout, lineStarts, firstLine, gutter) {
        val laidOut = layout
        if (laidOut == null || gutter == null) {
            emptyList<GutterMark>()
        } else {
            val textLength = laidOut.layoutInput.text.length
            lineStarts.indices.map { k ->
                GutterMark(
                    laidOut.getLineForOffset(lineStarts[k].coerceAtMost(textLength)),
                    gutter.measurer.measure((firstLine + k).toString(), gutter.style),
                )
            }
        }
    }

    val drawGutterBehind = if (gutter == null) {
        Modifier
    } else {
        Modifier.drawBehind {
            val laidOut = layout
            if (laidOut != null && marks.isNotEmpty()) drawGutter(marks, laidOut, gutter)
        }
    }
    Box(
        (if (width != null) Modifier.width(width) else Modifier.fillMaxWidth())
            .then(drawGutterBehind),
    ) {
        FindText(
            text = text,
            highlight = highlight,
            style = style,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = gutterWidth, top = ChunkVerticalPadding, bottom = ChunkVerticalPadding),
            reveal = reveal,
            syntax = syntax,
            softWrap = options.wrapLines,
            onLayout = if (gutter != null) ({ layout = it }) else null,
            // Only the chunk being read is handed the voice, so the others recompose for nothing.
            speaking = rememberSpokenRange(speaking, text, followVoice, viewportHeight),
        )
    }
}

@Immutable
private class Gutter(
    val numberFieldPx: Float,
    val ruleGapPx: Float,
    val widthPx: Float,
    val measurer: TextMeasurer,
    val style: TextStyle,
    val dividerColor: Color,
)

private class GutterMark(val row: Int, val number: TextLayoutResult)

private fun DrawScope.drawGutter(marks: List<GutterMark>, layout: TextLayoutResult, gutter: Gutter) {
    val top = ChunkVerticalPadding.toPx()
    for (mark in marks) {
        drawText(
            mark.number,
            topLeft = Offset(gutter.numberFieldPx - mark.number.size.width, top + layout.getLineTop(mark.row)),
        )
    }
    val dividerX = gutter.numberFieldPx + gutter.ruleGapPx / 2
    drawLine(gutter.dividerColor, Offset(dividerX, 0f), Offset(dividerX, size.height), strokeWidth = 1.dp.toPx())
}

private fun lineStartOffsets(text: String, dropEmptyTail: Boolean): IntArray {
    var count = 1
    for (c in text) if (c == '\n') count++
    val starts = IntArray(count)
    var next = 1
    for (i in text.indices) if (text[i] == '\n') starts[next++] = i + 1
    return if (dropEmptyTail && count > 1 && text.endsWith('\n')) starts.copyOf(count - 1) else starts
}

private class SidewaysZoomAnchor(private val scroll: ScrollState) : ZoomAnchor {

    private var target: Float? = null

    override fun onCommit(commit: ScaleCommit) {
        target = null
        val focal = commit.focal
        if (commit.ratio == 1f || focal == Offset.Unspecified) return
        target = anchoredScroll(scroll.value.toFloat(), focal.x, commit)
    }

    // The new width lands a measure after the commit, and `maxValue` lags it, so this chases it for
    // a few frames.
    suspend fun settle(zoom: ZoomState) {
        val wanted = target ?: return
        target = null
        repeat(SIDEWAYS_SETTLE_FRAMES) {
            withFrameNanos {}
            if (zoom.isZooming || scroll.isScrollInProgress) return
            val to = wanted.coerceIn(0f, scroll.maxValue.toFloat()).roundToInt()
            if (to != scroll.value) scroll.scrollTo(to)
        }
    }
}

@Composable
fun OfficeViewer(
    blocks: List<OfficeBlock>,
    findQuery: String,
    activeHit: Int?,
    activeOccurrence: Int?,
    zoom: ZoomState,
    modifier: Modifier = Modifier,
    position: PositionHooks = PositionHooks.None,
    speaking: TtsHighlight? = null,
    ttsLocked: Boolean = false,
    incomplete: Boolean = false,
    highlightAlpha: Float = 1f,
    onlyActive: Boolean = false,
    direction: BlockDirection = BlockDirection.LTR,
    pageStarts: Set<Int> = emptySet(),
) {
    val units = remember(blocks) { officeUnits(blocks) }
    // One sideways scroll per table, shared by every band of it, so dragging any band moves the
    // whole table; saved per block index, what the single per-item scroll was before the split.
    val tableScrolls = List(blocks.size) { index ->
        if (blocks[index] is OfficeBlock.Table) {
            rememberSaveable(index, saver = ScrollState.Saver) { ScrollState(0) }
        } else {
            null
        }
    }

    val restoreTarget = rememberRestoredTarget(LocationKind.BLOCK, blocks.size, position)
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = restoreTarget?.takeIf { blocks.isNotEmpty() }?.let { units.firstUnitOfBlock[it.unit] }
            ?: 0,
    )
    val geometry = rememberLazyScrollGeometry(listState)
    LazyPositionEffects(
        listState,
        LocationKind.BLOCK,
        blocks.size,
        zoom,
        position,
        restoreTarget,
        unitOfBlock = units::splitAcrossBands,
        blockOfUnit = units::joinBands,
    )

    // Read aloud, lock on: the block being read is brought in the same way, unless it is already on
    // screen, and its own text then scrolls to the line. Unlocked, the reader is left where they are.
    val spokenBlock = speaking?.anchor
    LaunchedEffect(spokenBlock, ttsLocked) {
        if (ttsLocked && spokenBlock != null && spokenBlock in blocks.indices) {
            listState.scrollToItemUnlessVisible(units.firstUnitOfBlock[spokenBlock])
        }
    }
    // Read when the line being read is placed, not while composing: the list's layout changes every frame.
    val viewportHeight = remember(listState) { { listState.layoutInfo.viewportSize.height } }

    // A hit names its block; a table is several units now, so it scrolls to the band holding the
    // active occurrence. The band's own text then scrolls to the occurrence, as every block did.
    val reveal = remember(activeHit, activeOccurrence, findQuery) { RevealTicket() }
    LaunchedEffect(reveal) {
        activeHit?.let { listState.scrollToItemUnlessVisible(units.unitOfMatch(blocks, it, findQuery, activeOccurrence)) }
    }

    val anchor = remember(listState) { LazyZoomAnchor(listState) }
    ZoomAnchorEffect(zoom, anchor)
    LaunchedEffect(zoom.lastCommit) {
        zoom.lastCommit?.let { anchor.settle(zoom) }
    }

    ZoomableScrollArea(geometry, { if (!ttsLocked) listState.scrollBy(it) }, zoom, modifier) { scrollModifier ->
        ScaledTypography(zoom.committedScale) {
            SelectionContainer {
                LazyColumn(
                    scrollModifier,
                    // The state the scrollbar, zoom anchor and find all read; without it the list
                    // scrolls its own private state and they see an empty one.
                    state = listState,
                    // Locked to the voice, the reader cannot scroll; the list still moves for the follow.
                    userScrollEnabled = !zoom.isScrollLocked && !ttsLocked,
                    contentPadding = PaddingValues(start = 16.dp, end = 20.dp, top = 16.dp, bottom = 16.dp),
                ) {
                    items(units.size, key = { it }) { unitIndex ->
                        val unit = units[unitIndex]
                        val block = blocks[unit.block]
                        val isActive = unit.block == activeHit
                        val highlight = findHighlightFor(
                            findQuery,
                            activeOccurrence = activeOccurrence.takeIf { isActive },
                            alpha = highlightAlpha,
                            onlyActive = onlyActive,
                        )
                        val band = unit.rows
                        // A page boundary is room above the page's first item, never an item of its own: the maps
                        // find, speech, bookmarks and a restore use to name blocks stay exactly as they were.
                        val pageBreak = if (unit.block in pageStarts && unitIndex == units.firstUnitOfBlock[unit.block]) {
                            Modifier.padding(top = PAGE_BREAK_SPACING)
                        } else {
                            Modifier
                        }
                        // The voice is in this block; a table's bands all belong to it, but only the first is followed.
                        val spokenHere = speaking?.takeIf { it.anchor == unit.block }
                        if (band != null && block is OfficeBlock.Table) {
                            SpokenBlock(
                                active = spokenHere != null,
                                follow = ttsLocked && unitIndex == units.firstUnitOfBlock[unit.block],
                                viewportHeight = viewportHeight,
                            ) {
                                OfficeTableView(
                                    block,
                                    firstRow = band.first,
                                    rowCount = band.last - band.first + 1,
                                    hScroll = tableScrolls[unit.block] ?: rememberScrollState(),
                                    modifier = pageBreak.fillMaxWidth().padding(vertical = 8.dp),
                                    highlight = highlight,
                                    reveal = reveal.takeIf { isActive },
                                )
                            }
                        } else if (block is OfficeBlock.Image) {
                            SpokenBlock(
                                active = spokenHere != null,
                                follow = ttsLocked,
                                viewportHeight = viewportHeight,
                            ) {
                                OfficeBlockView(
                                    block,
                                    pageBreak.fillMaxWidth(),
                                    highlight = highlight,
                                    reveal = reveal.takeIf { isActive },
                                )
                            }
                        } else {
                            val spokenText = rememberSpokenRange(
                                spokenHere,
                                block.spokenSource(),
                                ttsLocked,
                                viewportHeight,
                            )
                            OfficeBlockView(
                                block,
                                pageBreak.fillMaxWidth(),
                                highlight = highlight,
                                reveal = reveal.takeIf { isActive },
                                speaking = spokenText,
                                direction = block.direction ?: direction,
                            )
                        }
                    }
                    if (incomplete) {
                        item(key = INCOMPLETE_ITEM_KEY) {
                            Text(
                                text = stringResource(R.string.viewer_incomplete),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 12.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

internal class OfficeUnit(val block: Int, val rows: IntRange?)

internal class OfficeUnits(
    val units: List<OfficeUnit>,
    val firstUnitOfBlock: IntArray,
    val blockOfUnit: IntArray,
    val bandCounts: IntArray,
) {
    val size: Int get() = units.size

    operator fun get(index: Int): OfficeUnit = units[index]

    fun splitAcrossBands(block: Int, fraction: Float): Pair<Int, Float> {
        val first = firstUnitOfBlock.getOrNull(block) ?: return 0 to fraction
        val bands = bandCounts[block]
        if (bands <= 1) return first to fraction
        // The fraction rides the band index, so a save inside band b restores inside band b -
        // exact for any band sizes, because the divide-back undoes the multiply-forward.
        val position = fraction.coerceIn(0f, 1f) * bands
        val band = position.toInt().coerceAtMost(bands - 1)
        return (first + band) to (position - band)
    }

    fun joinBands(unit: Int, within: Float): Pair<Int, Float> {
        val block = blockOfUnit.getOrNull(unit) ?: return unit to within
        val bands = bandCounts[block]
        if (bands <= 1) return block to within
        return block to (unit - firstUnitOfBlock[block] + within) / bands
    }

    fun unitOfMatch(blocks: List<OfficeBlock>, block: Int, query: String, occurrence: Int?): Int {
        val first = firstUnitOfBlock.getOrNull(block) ?: return 0
        val table = blocks.getOrNull(block) as? OfficeBlock.Table
        if (table == null || occurrence == null) return first
        val row = rowOfOccurrence(table.rows, occurrence, query) ?: return first
        val band = bandBoundaries(table.rows, TABLE_BAND_ROWS).indexOfFirst { row in it }
        return first + band.coerceAtLeast(0)
    }
}

internal fun officeUnits(blocks: List<OfficeBlock>): OfficeUnits {
    val units = ArrayList<OfficeUnit>()
    val firstUnit = IntArray(blocks.size)
    val bandCounts = IntArray(blocks.size)
    blocks.forEachIndexed { blockIndex, block ->
        firstUnit[blockIndex] = units.size
        if (block is OfficeBlock.Table) {
            val bands = bandBoundaries(block.rows, TABLE_BAND_ROWS)
            bandCounts[blockIndex] = bands.size.coerceAtLeast(1)
            // An empty table draws nothing but still owns a unit, so every map stays total.
            if (bands.isEmpty()) {
                units += OfficeUnit(blockIndex, IntRange.EMPTY)
            } else {
                bands.forEach { units += OfficeUnit(blockIndex, it) }
            }
        } else {
            bandCounts[blockIndex] = 1
            units += OfficeUnit(blockIndex, null)
        }
    }
    return OfficeUnits(units, firstUnit, IntArray(units.size) { units[it].block }, bandCounts)
}

private fun rowOfOccurrence(rows: List<List<OfficeCell>>, occurrence: Int, query: String): Int? {
    var seen = 0
    rows.forEachIndexed { rowIndex, row ->
        for (cell in row) {
            val hits = countOccurrences(cell, query)
            if (occurrence < seen + hits) return rowIndex
            seen += hits
        }
    }
    return null
}

/** Scroll speed (dp/s) revealing the knob on text surfaces; the PDF viewer keeps its 880 default. */
private val TEXT_SHOW_VELOCITY = 1600.dp
private val PAGE_BREAK_SPACING = 24.dp
private const val HIGHLIGHT_DEBOUNCE_MS = 150L
private const val MERMAID_APPLY_DELAY_MS = 300L

private const val LATEX_APPLY_BATCH = 8
private val MARKDOWN_BASE_SP = MARKDOWN_BASE_TEXT_SP.sp
private const val LINE_SPACING_MULTIPLIER = 1.25f

private val NO_LINES = IntArray(0)
private val GutterRuleGap = 8.dp
private val ChunkVerticalPadding = 2.dp
private const val COLUMN_PROBE = "0000000000"
private const val LINE_PROBE = "Mg"
private const val GUTTER_ALPHA = 0.7f
private const val NUMBER_LAYOUT_CACHE = 64
private const val TAG = "TextViewers"
private const val PREFETCH_BEHIND = 2
private const val PREFETCH_AHEAD = 8
private const val TRUNCATED_ITEM_KEY = "truncated"
private const val INCOMPLETE_ITEM_KEY = "incomplete"
private const val SIDEWAYS_SETTLE_FRAMES = 3

/** Under the ~2^16 a layout dimension reaches once the other is tall; lines past it clip. */
private const val MAX_UNWRAPPED_WIDTH_PX = 60_000f
