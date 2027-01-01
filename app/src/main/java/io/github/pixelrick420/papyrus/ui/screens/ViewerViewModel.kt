package io.github.pixelrick420.papyrus.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.text.Spanned
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import io.github.pixelrick420.papyrus.MainApplication
import io.github.pixelrick420.papyrus.R
import io.github.pixelrick420.papyrus.data.AppSettings
import io.github.pixelrick420.papyrus.data.Bookmark
import io.github.pixelrick420.papyrus.data.BookmarkAdd
import io.github.pixelrick420.papyrus.data.BookmarkEntity
import io.github.pixelrick420.papyrus.data.Highlight
import io.github.pixelrick420.papyrus.data.exportableRectsByPage
import io.github.pixelrick420.papyrus.data.toHighlight
import io.github.pixelrick420.papyrus.data.MAX_BOOKMARKS_PER_DOCUMENT
import io.github.pixelrick420.papyrus.data.cleanBookmarkLabel
import io.github.pixelrick420.papyrus.data.forFormat
import io.github.pixelrick420.papyrus.data.summary
import io.github.pixelrick420.papyrus.data.DocumentEntity
import io.github.pixelrick420.papyrus.data.DocumentFormat
import io.github.pixelrick420.papyrus.data.PositionSample
import io.github.pixelrick420.papyrus.data.PositionTracker
import io.github.pixelrick420.papyrus.data.ReadingLocation
import io.github.pixelrick420.papyrus.data.LocationKind
import io.github.pixelrick420.papyrus.data.RestoreRequest
import io.github.pixelrick420.papyrus.data.SafAccess
import io.github.pixelrick420.papyrus.data.TextIndexState
import io.github.pixelrick420.papyrus.data.shareIntent
import io.github.pixelrick420.papyrus.data.openRequired
import io.github.pixelrick420.papyrus.tts.PdfTtsUnits
import io.github.pixelrick420.papyrus.tts.TtsDocumentSource
import io.github.pixelrick420.papyrus.tts.TtsPlaybackService
import io.github.pixelrick420.papyrus.tts.TtsSession
import io.github.pixelrick420.papyrus.tts.TtsUnit
import io.github.pixelrick420.papyrus.ui.UiText
import io.github.pixelrick420.papyrus.ui.navigation.Routes
import io.github.pixelrick420.papyrus.viewer.BlockDirection
import io.github.pixelrick420.papyrus.viewer.BookLink
import io.github.pixelrick420.papyrus.viewer.ByteSource
import io.github.pixelrick420.papyrus.viewer.ChunkProvider
import io.github.pixelrick420.papyrus.viewer.CodeLanguage
import io.github.pixelrick420.papyrus.viewer.CodeLanguages
import io.github.pixelrick420.papyrus.viewer.DelimitedFile
import io.github.pixelrick420.papyrus.viewer.DEFAULT_ASPECT
import io.github.pixelrick420.papyrus.viewer.DocTextExtractor
import io.github.pixelrick420.papyrus.viewer.DocumentPasswordException
import io.github.pixelrick420.papyrus.viewer.DocumentTooLargeException
import io.github.pixelrick420.papyrus.viewer.EpubExtractor
import io.github.pixelrick420.papyrus.viewer.EpubProtectedException
import io.github.pixelrick420.papyrus.viewer.OutlineEntry
import io.github.pixelrick420.papyrus.viewer.StatisticalCharsetGuesser
import io.github.pixelrick420.papyrus.viewer.LanguageDetector
import io.github.pixelrick420.papyrus.viewer.LexStates
import io.github.pixelrick420.papyrus.viewer.OfficeBlock
import io.github.pixelrick420.papyrus.viewer.NormRect
import io.github.pixelrick420.papyrus.viewer.OfficeEncryption
import io.github.pixelrick420.papyrus.viewer.OfficeTextExtractor
import io.github.pixelrick420.papyrus.viewer.OFFICE_MEDIA_DIR
import io.github.pixelrick420.papyrus.viewer.OFFICE_UNLOCK_DIR
import io.github.pixelrick420.papyrus.viewer.PDF_UNLOCK_DIR
import io.github.pixelrick420.papyrus.viewer.PdfCopyWriter
import io.github.pixelrick420.papyrus.viewer.PdfEncryption
import io.github.pixelrick420.papyrus.viewer.PdfFormEdit
import io.github.pixelrick420.papyrus.viewer.PdfFormField
import io.github.pixelrick420.papyrus.viewer.PdfPageSource
import io.github.pixelrick420.papyrus.viewer.pptx.SlideDeck
import io.github.pixelrick420.papyrus.viewer.pptx.SlideDeckLoader
import io.github.pixelrick420.papyrus.viewer.pptx.SlidePageSource
import io.github.pixelrick420.papyrus.viewer.pptx.slideOutline
import io.github.pixelrick420.papyrus.viewer.PdfPageText
import io.github.pixelrick420.papyrus.viewer.PdfPageLink
import io.github.pixelrick420.papyrus.viewer.LatexSpanFactory
import io.github.pixelrick420.papyrus.viewer.MarkdownFootnotes
import io.github.pixelrick420.papyrus.viewer.MarkdownRenderer
import io.github.pixelrick420.papyrus.viewer.PdfPageTextSource
import io.github.pixelrick420.papyrus.viewer.PdfPasswordException
import io.github.pixelrick420.papyrus.viewer.PdfPlatformSelection
import io.github.pixelrick420.papyrus.viewer.PlatformBoundary
import io.github.pixelrick420.papyrus.viewer.PrettyPrint
import io.github.pixelrick420.papyrus.viewer.SyntaxHighlighter
import io.github.pixelrick420.papyrus.viewer.ListChunkView
import io.github.pixelrick420.papyrus.viewer.TextChunkView
import io.github.pixelrick420.papyrus.viewer.TextChunks
import io.github.pixelrick420.papyrus.viewer.TextEncoding
import io.github.pixelrick420.papyrus.viewer.TextEncodings
import io.github.pixelrick420.papyrus.viewer.TextSniffer
import io.github.pixelrick420.papyrus.viewer.UnlockedCopy
import io.github.pixelrick420.papyrus.viewer.chunkText
import io.github.pixelrick420.papyrus.viewer.isProse
import io.github.pixelrick420.papyrus.viewer.localSourceFile
import io.github.pixelrick420.papyrus.viewer.skipTo
import io.github.pixelrick420.papyrus.viewer.readTextString
import io.github.pixelrick420.papyrus.ui.viewer.ARRIVAL_FADE_MILLIS
import io.github.pixelrick420.papyrus.ui.viewer.ARRIVAL_HOLD_MILLIS
import io.github.pixelrick420.papyrus.ui.viewer.ArrivalHighlight
import io.github.pixelrick420.papyrus.ui.viewer.asText
import io.github.pixelrick420.papyrus.ui.viewer.clampScale
import io.github.pixelrick420.papyrus.ui.viewer.countOccurrences
import io.github.pixelrick420.papyrus.ui.viewer.findChunkHits
import io.github.pixelrick420.papyrus.ui.viewer.findMatchRanges
import io.github.pixelrick420.papyrus.ui.viewer.MarkdownRenderDispatcher
import io.github.pixelrick420.papyrus.ui.viewer.MarkdownViewState
import io.github.pixelrick420.papyrus.viewer.MermaidResult
import io.github.pixelrick420.papyrus.viewer.MermaidTextMeasurer
import io.github.pixelrick420.papyrus.viewer.findMermaidFences
import io.github.pixelrick420.papyrus.viewer.layoutMermaidFences
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import io.noties.markwon.Markwon
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import java.nio.charset.Charset
import java.util.UUID
import kotlin.coroutines.cancellation.CancellationException

sealed interface ViewerContent {
    data object Loading : ViewerContent
    data class Pdf(val source: PdfPageSource, val aspectRatios: StateFlow<List<Float>>) : ViewerContent
    data class Markdown(
        val markwon: Markwon,
        val source: String,
        val text: Spanned,
        val encoding: TextEncoding? = null,
        val latexFactory: LatexSpanFactory? = null,
        val viewState: MarkdownViewState<Spanned> = MarkdownViewState(),
        /** The notice appended to a cut file, so folds never hide it. */
        val truncationNotice: String? = null,
    ) : ViewerContent

    // [lexStates] say where each chunk's scan starts, so a block comment crossing a boundary still colours as one; [prose] marks running text, the only kind that hyphenates.
    data class PlainText(
        val chunks: List<String>,
        val encoding: TextEncoding? = null,
        val language: CodeLanguage? = null,
        val lexStates: LexStates? = null,
        val lineCount: Int = 0,
        val maxLineColumns: Int = 0,
        val truncated: Boolean = false,
        val prose: Boolean = false,
        val endsWithNewline: Boolean = false,
        val view: TextChunkView = ListChunkView(chunks),
    ) : ViewerContent
    // [outline] is a document's own table of contents (an EPUB's), or null to derive one from the headings.
    data class Office(
        val blocks: List<OfficeBlock>,
        val outline: List<OutlineEntry>? = null,
        val incomplete: Boolean = false,
        val encoding: TextEncoding? = null,
        val bookLinks: Map<BookLink, Int> = emptyMap(),
        val direction: BlockDirection = BlockDirection.LTR,
        val pageStarts: Set<Int> = emptySet(),
    ) : ViewerContent
    data class Slides(
        val source: io.github.pixelrick420.papyrus.viewer.PageBitmapSource,
        val aspectRatios: List<Float>,
        val outline: List<OutlineEntry>,
        val hidden: Set<Int>,
        val incomplete: Boolean,
        val titles: List<String> = emptyList(),
        val slideSize: String? = null,
        val fontSubstitutions: List<String> = emptyList(),
        val slidePages: List<PdfPageText> = emptyList(),
        val links: List<List<PdfPageLink>> = emptyList(),
        val semanticTexts: List<String> = emptyList(),
    ) : ViewerContent {

        private val texts by lazy { slidePages.map { it.text } }

        val slideTexts: List<String> get() = texts
    }
    data class NeedsPassword(val incorrect: Boolean = false, val checking: Boolean = false) : ViewerContent
    data class Failed(val message: UiText) : ViewerContent
}

val ViewerContent.hasEncoding: Boolean
    get() = when (this) {
        is ViewerContent.PlainText, is ViewerContent.Markdown -> true
        is ViewerContent.Office -> encoding != null
        else -> false
    }

/** Find-in-file state, owned by the ViewModel so the query survives a configuration change. */
data class FindState(
    val open: Boolean = false,
    val query: String = "",
    val hits: List<Int> = emptyList(),
    val position: Int = -1,
    /** Markdown is one `Spanned`, so matches highlight with no target to step between. */
    val occurrences: Int = 0,
    /** PDF only, by page index; a wrapping match is several rectangles but one entry, unless past
     * the box budget. */
    val pageMatches: Map<Int, List<List<NormRect>>> = emptyMap(),
    val searching: Boolean = false,
) {
    val count: Int get() = if (hits.isNotEmpty()) hits.size else occurrences

    val navigable: Boolean get() = hits.isNotEmpty()

    /** Derived, so the hit list and the highlight position cannot disagree. */
    val activeIndex: Int? get() = if (position in hits.indices) hits[position] else null

    val activeOccurrence: Int? get() {
        val container = activeIndex ?: return null
        return position - hits.firstIndexOf(container)
    }

    /** Applies the query synchronously; delaying it reverts the typed character. */
    fun withQueryEchoed(query: String): FindState = if (query == this.query) {
        this
    } else {
        copy(
            query = query,
            hits = emptyList(),
            position = -1,
            occurrences = 0,
            pageMatches = emptyMap(),
            searching = query.isNotBlank(),
        )
    }

    /** Ignored unless it still describes the query in the box. */
    fun withSearched(
        query: String,
        hits: List<Int>,
        occurrences: Int,
        pageMatches: Map<Int, List<List<NormRect>>> = emptyMap(),
    ): FindState {
        if (this.query != query) return this
        return copy(
            hits = hits,
            occurrences = occurrences,
            pageMatches = pageMatches,
            // Reset to the first hit; the old index can point past a shorter list.
            position = if (hits.isEmpty()) -1 else 0,
            searching = false,
        )
    }

    fun withPartialSearched(
        query: String,
        hits: List<Int>,
        occurrences: Int,
        pageMatches: Map<Int, List<List<NormRect>>> = emptyMap(),
    ): FindState {
        if (this.query != query) return this
        return copy(
            hits = hits,
            occurrences = occurrences,
            pageMatches = pageMatches,
            position = if (position in hits.indices) position else if (hits.isEmpty()) -1 else 0,
            searching = true,
        )
    }

    fun withSearchFailed(query: String): FindState =
        if (this.query != query) this else copy(searching = false)
}

private fun List<Int>.firstIndexOf(value: Int): Int {
    var low = 0
    var high = size
    while (low < high) {
        val mid = (low + high) ushr 1
        if (this[mid] < value) low = mid + 1 else high = mid
    }
    return low
}

data class ViewerUiState(
    val document: DocumentEntity? = null,
    val content: ViewerContent = ViewerContent.Loading,
    val find: FindState = FindState(),
    val arrival: ArrivalHighlight? = null,
    /** Raised instead of an error, so the content on screen survives the lost grant. */
    val needsRegrant: Boolean = false,
    /** True only for a handed-over document: library rows are already saved, and an encrypted file
     * copies the original. */
    val canSaveToLibrary: Boolean = false,
    val savingToLibrary: Boolean = false,
    val savedToLibrary: Boolean = false,
    val encodingOverride: String? = null,
    /** Where the viewer should open, from the stored reading position; null when nothing is stored.
     * Set with the document and before its content, so the first layout places it without flashing the top. */
    val restore: RestoreRequest? = null,
    val pdfOutline: List<OutlineEntry> = emptyList(),
    val formFields: List<PdfFormField> = emptyList(),
    // A PDF's answer comes from the search index, which may not have reached it yet.
    val speakableText: Boolean? = null,
    val isCrashReport: Boolean = false,
) {
    // Bookmarks hang from a library row, so a transient document has none until it is saved.
    val bookmarksAvailable: Boolean get() = !isCrashReport && ((document?.id ?: 0L) > 0L || savedToLibrary)

    // Highlights are PDF annotations; slides and other formats are not markable.
    val highlightsAvailable: Boolean get() = bookmarksAvailable && content is ViewerContent.Pdf
}

sealed interface BookmarkEvent {
    data class Added(val bookmark: BookmarkEntity) : BookmarkEvent

    data class Notice(val text: UiText) : BookmarkEvent
}

internal fun ViewerContent.unitCount(): Int = when (this) {
    is ViewerContent.Pdf -> source.pageCount
    is ViewerContent.Markdown -> text.length
    is ViewerContent.PlainText -> chunks.size
    is ViewerContent.Office -> blocks.size
    is ViewerContent.Slides -> source.pageCount
    else -> 0
}

// Null for a PDF: its text is read a page at a time and never whole, so the search index answers instead.
internal fun ViewerContent.hasSpeakableText(): Boolean? = when (this) {
    is ViewerContent.PlainText -> chunks.any { it.isNotBlank() }
    is ViewerContent.Markdown -> text.isNotBlank()
    // The same units the voice is made of, so a document of images with no alt text says no.
    is ViewerContent.Office -> TtsDocumentSource.unitsFromOffice(blocks).isNotEmpty()
    is ViewerContent.Slides -> slideTexts.withIndex().any { (i, text) -> i !in hidden && text.isNotBlank() }
    else -> null
}


private fun ViewerContent.closePageSource() {
    when (this) {
        is ViewerContent.Pdf -> source.close()
        is ViewerContent.Slides -> source.close()
        else -> Unit
    }
}

private fun ViewerContent.isSearchable(): Boolean = when (this) {
    is ViewerContent.PlainText,
    is ViewerContent.Office,
    is ViewerContent.Markdown,
    is ViewerContent.Pdf,
    is ViewerContent.Slides -> true
    else -> false
}

private fun SlideDeck.toContent(): ViewerContent.Slides = ViewerContent.Slides(
    source = source,
    aspectRatios = aspectRatios,
    outline = outline,
    hidden = hidden,
    incomplete = incomplete,
    titles = titles,
    slideSize = slideSize,
    fontSubstitutions = fontSubstitutions,
    slidePages = textIndex.pages,
    links = links,
    semanticTexts = semanticTexts,
)

internal fun officeMediaDir(cacheDir: File, documentId: Long, openId: String = UUID.randomUUID().toString()): File =
    File(cacheDir, OFFICE_MEDIA_DIR).resolve(documentId.toString()).resolve(openId)

class ViewerViewModel(
    private val app: MainApplication,
    private val savedState: SavedStateHandle,
) : ViewModel() {

    private val repository = app.repository

    // The row this viewer resolves. A handover starts at a negative in-memory id; saving moves it to the library row,
    // kept in the saved-state handle so a restore after process death finds the copy.
    private var documentId: Long =
        savedState[KEY_SAVED_DOCUMENT_ID] ?: savedState[Routes.ARG_DOCUMENT_ID] ?: -1L
    private val handoverUri: String? = savedState[Routes.ARG_HANDOVER_URI]

    private val isCrashReport: Boolean =
        savedState.get<Boolean>(Routes.ARG_CRASH_REPORT) == true || documentId <= -1000000L

    private val _state = MutableStateFlow(ViewerUiState())
    val state: StateFlow<ViewerUiState> = _state.asStateFlow()

    val settings: StateFlow<AppSettings> = app.settings.settings

    /** Kept in the saved-state handle so a hand-picked encoding survives process death. */
    private var encodingName: String? = savedState[KEY_ENCODING]

    private val _messages = MutableStateFlow<UiText?>(null)
    val messages: StateFlow<UiText?> = _messages.asStateFlow()

    private val writeFailures = WriteFailureReporter(
        report = app::reportSilent,
        notify = { res -> _messages.value = UiText(res) },
    )

    private var pdfPageText: List<PdfPageText>? = null

    /** The over-budget file is mentioned once per find session, not once per keystroke. */
    private var findBudgetWarned = false

    /** Cancelled per query; racing searches would let the older overwrite the newer. */
    private var findJob: Job? = null

    private var pendingArrivalTerm: String? = savedState[Routes.ARG_QUERY]

    /** Completed by [onRestored], so the arrival runs after the stored position, never before it. */
    private var restoreGate: CompletableDeferred<Unit>? = null

    private var arrivalJob: Job? = null

    private var speakableJob: Job? = null

    private var ttsPrefetchJob: Job? = null

    /** Cancelled per reload, so a quick encoding pick and a settings toggle leave the later one on screen. */
    private var reloadJob: Job? = null

    private var mermaidJob: Job? = null

    private val pageSources = PageSourceHolder { uri -> PdfPageTextSource(app, uri.toUri()) }

    /** The decrypted copy of a password-protected document; owned here so close deletes the plaintext. */
    private val unlocked = UnlockedCopy()

    /** Unique per open, so a delayed delete cannot remove another viewer's images. */
    private val mediaDir: File by lazy { officeMediaDir(app.cacheDir, documentId) }

    /** When the reading position may be saved. Declared above `init`: `load()` runs inline on the main
     * dispatcher and would otherwise reach it before it exists. */
    private val tracker = PositionTracker(now = { System.nanoTime() / NANOS_PER_MILLI })

    // 0 while there is none, so nothing is written for a document not in the library.
    private val persistedIdFlow = MutableStateFlow(documentId.coerceAtLeast(0L))
    private var persistedId: Long
        get() = persistedIdFlow.value
        set(value) {
            persistedIdFlow.value = value
        }

    // The newest position the viewer reported, whatever the "remember position" setting says: a bookmark
    // is asked for by the reader and needs the place on screen now, not a stored one.
    private var viewport: PositionSample? = null

    private val _bookmarkEvents = Channel<BookmarkEvent>(Channel.BUFFERED)
    val bookmarkEvents = _bookmarkEvents.receiveAsFlow()

    // Scoped to the one library row (following it if a handed-over document is saved), so other documents' changes never wake it.
    @OptIn(ExperimentalCoroutinesApi::class)
    val bookmarks: StateFlow<List<Bookmark>> = combine(
        persistedIdFlow.flatMapLatest { repository.observeBookmarks(it) },
        _state.map { it.document?.format }.distinctUntilChanged(),
    ) { rows, format -> if (format == null) emptyList() else rows.forFormat(format) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val highlights: StateFlow<List<Highlight>> = persistedIdFlow
        .flatMapLatest { repository.observeHighlights(it) }
        .map { rows -> rows.map { it.toHighlight() } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    private var saveJob: Job? = null

    private var slideIndexJob: Job? = null

    /** One writer, in order, that outlives this ViewModel: the last position is still written after
     * the viewer closes. Conflated, because only the newest position matters. */
    private val outbox = Channel<Pair<Long, PositionSample>>(Channel.CONFLATED)

    init {
        app.applicationScope.launch {
            for ((id, sample) in outbox) {
                try {
                    repository.saveReadingProgress(id, sample)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Best effort: a missed save only means the previous position is reopened.
                }
            }
        }
        viewModelScope.launch { load() }
        viewModelScope.launch {
            app.settings.settings
                .map { if (it.prettyPrint) it.tabSize else 0 }
                .distinctUntilChanged()
                .drop(1)
                .collect { reloadPrettyPrintedContent() }
        }
    }

    private suspend fun load() {
        // A re-load (after a re-grant) points at a new URI, so every URI-keyed cache from the
        // previous load is stale: drop the extracted find text and the decrypted copy.
        pdfPageText = null
        findBudgetWarned = false
        slideIndexJob?.cancel()
        val previous = _state.value.content
        var previousClosed = false
        fun closePrevious() {
            if (!previousClosed) {
                previousClosed = true
                previous.closePageSource()
            }
        }
        // The reader must stop seeing a source before it is closed, or a frame can draw into a closed bitmap cache.
        fun replaceContent(next: ViewerUiState) {
            _state.value = next
            closePrevious()
        }
        pageSources.reset()
        unlocked.discard()
        try {
            val doc = resolveDocument()?.let { withCurrentFormat(it) }
            if (doc == null) {
                replaceContent(ViewerUiState(content = ViewerContent.Failed(UiText(R.string.viewer_error_not_found))))
                return
            }
            val restore = restoreFor(doc)
            restoreGate = if (restore == null) null else CompletableDeferred()
            viewport = null
            tracker.beginLoad(restorePending = restore != null)
            replaceContent(
                ViewerUiState(
                    document = doc,
                    canSaveToLibrary = if (isCrashReport) false else doc.id < 0,
                    encodingOverride = encodingName,
                    restore = restore,
                    isCrashReport = isCrashReport,
                )
            )
            repository.markOpened(doc.id)
            val content = loadContentSafely(doc)
            _state.update { it.copy(content = content) }
            if (content is ViewerContent.Slides) collectSlideIndex(content)
            loadSpeakableText(content, doc)
            loadPdfOutline()
            loadPdfForm()
            autosaveIfEnabled()
            val term = pendingArrivalTerm
            val query = _state.value.find.query
            pendingArrivalTerm = null
            if (term != null) {
                if (restore != null) withTimeoutOrNull(ARRIVAL_RESTORE_TIMEOUT_MILLIS) { restoreGate?.await() }
                applyArrival(term, content)
            } else if (query.isNotBlank() && _state.value.find.searching) {
                if (content.isSearchable()) updateFindQuery(query) else _state.update { it.copy(find = it.find.withSearchFailed(query)) }
            }
        } finally {
            // A cancelled load that never swapped state must leave the still-visible source open.
            if (_state.value.content !== previous) closePrevious()
        }
    }

    private suspend fun resolveDocument(): DocumentEntity? {
        repository.getById(documentId)?.let { return it }
        val uri = handoverUri?.toUri() ?: return null
        if (!repository.isHandedOverId(documentId)) return null
        return try {
            repository.restoreHandedOver(documentId, uri)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    // A format find cannot search (a scanned PDF, one past the budget) stays at the restored position and says nothing: the reader asked to open a document, not to search it.
    private fun applyArrival(term: String, content: ViewerContent) {
        when (content) {
            is ViewerContent.Pdf, is ViewerContent.PlainText, is ViewerContent.Office, is ViewerContent.Markdown, is ViewerContent.Slides -> Unit
            else -> return
        }
        arrivalJob?.cancel()
        arrivalJob = viewModelScope.launch {
            // Undebounced: the reader is already looking at the page this lands on.
            val result = withContext(Dispatchers.IO) { computeHits(term, warnOverBudget = false) }
            if (result.hits.isEmpty() && result.occurrences == 0) return@launch
            val offset = (content as? ViewerContent.Markdown)?.let {
                findMatchRanges(it.text, term).firstOrNull()?.first
            }
            // The reader is going somewhere on purpose; a running voice must not drag them back.
            ttsReleaseScroll()
            _state.update {
                it.copy(
                    find = it.find
                        .withQueryEchoed(term)
                        .withSearched(term, result.hits, result.occurrences, result.pageMatches),
                    arrival = ArrivalHighlight(term, offset = offset),
                )
            }
            delay(ARRIVAL_HOLD_MILLIS)
            _state.update { it.copy(arrival = it.arrival?.copy(fading = true)) }
            delay(ARRIVAL_FADE_MILLIS)
            // Both cleared: the mark is gone and a later find starts from an empty box, not the search.
            _state.update { it.copy(arrival = null, find = FindState()) }
        }
    }

    // Launched after the first page is showing, off the main thread, so a large outline never delays the page.
    private fun loadPdfOutline() {
        val shown = (_state.value.content as? ViewerContent.Pdf)?.source ?: return
        val document = _state.value.document
        viewModelScope.launch {
            // The cache is asked first, so a file too large to parse still keeps the outline it had.
            val cached = document?.let { repository.cachedOutline(it) }
            if (cached != null) {
                if (cached.isNotEmpty()) showPdfOutline(shown, cached)
                return@launch
            }
            readPdfOutline(shown, document)
        }
    }

    // PdfBox parses the whole file into memory, a second copy beside the renderer's: a very large file gets no outline rather than risk the heap.
    private suspend fun readPdfOutline(shown: PdfPageSource, document: DocumentEntity?) {
        if ((document?.sizeBytes ?: 0L) > MAX_OUTLINE_FILE_BYTES) return
        val source = pageSource() ?: return
        val entries = source.outline { soFar -> showPdfOutline(shown, soFar) } ?: return
        // A title read from an unlocked copy came out of a password-protected file, so it is not kept.
        if (document != null && !unlocked.isHeld) runQuietly { repository.storeOutline(document, entries) }
    }

    /** Publishes an outline only for the document it was read for: a re-grant may have replaced it. */
    private fun showPdfOutline(shown: PdfPageSource, entries: List<OutlineEntry>) {
        _state.update { if ((it.content as? ViewerContent.Pdf)?.source === shown) it.copy(pdfOutline = entries) else it }
    }

    // Launched after the first page, off the main thread, so a large form never delays what is on screen.
    private fun loadPdfForm() {
        val shown = (_state.value.content as? ViewerContent.Pdf)?.source ?: return
        if (!shown.hasForm) return
        viewModelScope.launch {
            val fields = shown.formFields()
            // A re-grant may have replaced the document while this was reading.
            _state.update { if ((it.content as? ViewerContent.Pdf)?.source === shown) it.copy(formFields = fields) else it }
        }
    }

    // A PDF cannot answer from the content on screen (its text is read a page at a time), so this asks the search index and keeps watching.
    private fun loadSpeakableText(content: ViewerContent, document: DocumentEntity) {
        speakableJob?.cancel()
        _state.update { it.copy(speakableText = content.hasSpeakableText()) }
        if (content !is ViewerContent.Pdf) return
        speakableJob = viewModelScope.launch {
            repository.observeTextSummary(document).collect { summary ->
                // Only an index that read the text and found it empty says no; a skipped, failed or
                // too-large extraction said nothing about the document.
                val speakable = summary
                    ?.takeIf { it.state == TextIndexState.INDEXED }
                    ?.let { it.charCount > 0 }
                _state.update { if (it.document?.id == document.id) it.copy(speakableText = speakable) else it }
            }
        }
    }

    private fun collectSlideIndex(slides: ViewerContent.Slides) {
        val source = slides.source as SlidePageSource
        slideIndexJob?.cancel()
        slideIndexJob = viewModelScope.launch {
            source.textIndexFlow.collect { index ->
                if (index.pages.isEmpty()) return@collect
                _state.update { current ->
                    val shown = current.content as? ViewerContent.Slides ?: return@update current
                    if (shown.source !== source) return@update current
                    val updated = shown.copy(
                        slidePages = index.pages,
                        links = index.links,
                        semanticTexts = index.semanticTexts,
                        titles = index.titles,
                        hidden = source.hidden,
                        incomplete = source.isIncomplete(),
                        outline = slideOutline(source.presentationInfo, index.titles) { i ->
                            app.getString(R.string.viewer_outline_slide, i + 1)
                        },
                    )
                    val query = current.find.query.takeIf { it.isNotBlank() }
                    val find = if (query == null) current.find else {
                        val result = findSlidePages(updated.slidePages, query, updated.hidden)
                        current.find.withSearched(query, result.hits, result.occurrences, result.pageMatches)
                    }
                    current.copy(content = updated, find = find, speakableText = updated.hasSpeakableText())
                }
            }
        }
    }

    fun setFormText(field: PdfFormField, text: String) =
        applyFormEdit(field.page, PdfFormEdit.Text(field.widget, text))

    fun selectFormChoice(field: PdfFormField, selected: List<Int>) =
        applyFormEdit(field.page, PdfFormEdit.Choice(field.widget, selected))

    fun toggleFormField(field: PdfFormField) = applyFormEdit(field.page, PdfFormEdit.Tap(field.widget))

    // Applies one edit in memory and re-reads that page's widgets: the platform can adjust what it
    // reports after an edit, so the sheet shows what the document now holds, not what was typed.
    private fun applyFormEdit(page: Int, edit: PdfFormEdit) {
        val shown = (_state.value.content as? ViewerContent.Pdf)?.source ?: return
        viewModelScope.launch {
            if (!shown.applyFormEdit(page, edit)) {
                _messages.value = UiText(R.string.viewer_form_edit_failed)
                return@launch
            }
            _state.update { current ->
                if ((current.content as? ViewerContent.Pdf)?.source !== shown) {
                    current
                } else {
                    val fields = current.formFields.filterNot { it.page == page } + shown.formFields(page)
                    current.copy(formFields = fields.sortedWith(compareBy({ it.page }, { it.widget })))
                }
            }
        }
    }

    // The source is never written to; a failed write takes the half-written copy back.
    fun saveFormCopy(uri: Uri) = savePdfCopy(
        uri = uri,
        saved = UiText(R.string.viewer_form_saved),
        failed = UiText(R.string.viewer_form_save_failed),
    )

    fun saveHighlightCopy(uri: Uri) {
        val marks = highlights.value.exportableRectsByPage()
        if (marks.isEmpty()) return
        savePdfCopy(
            uri = uri,
            saved = UiText(R.string.viewer_highlight_saved),
            failed = UiText(R.string.viewer_highlight_save_failed),
            highlights = marks,
        )
    }

    private fun savePdfCopy(
        uri: Uri,
        saved: UiText,
        failed: UiText,
        highlights: Map<Int, List<List<NormRect>>> = emptyMap(),
    ) {
        val source = (_state.value.content as? ViewerContent.Pdf)?.source ?: return
        viewModelScope.launch {
            val resolver = app.contentResolver
            val writer = PdfCopyWriter<Uri, ParcelFileDescriptor>(
                open = { resolver.openFileDescriptor(it, "wt") },
                writeCopy = { destination, marks -> source.writeCopy(destination, marks) },
                delete = { runCatching { DocumentsContract.deleteDocument(resolver, it) } },
            )
            val written = writer.write(uri, highlights)
            _messages.value = if (written) saved else failed
        }
    }

    // Prefers the position last shown (a re-grant reload rebuilds at the top) over the stored one.
    private suspend fun restoreFor(doc: DocumentEntity): RestoreRequest? {
        if (!app.settings.current.rememberPosition) return null
        tracker.latest?.let { return RestoreRequest(it.location, clampScale(it.zoom)) }
        val stored = repository.restoreRequest(doc.id, doc.format) ?: return null
        return stored.copy(zoom = clampScale(stored.zoom))
    }

    // The latest reported position wins, so a rotation or reload comes back to the same place at the same zoom.
    fun restoreTarget(): RestoreRequest? =
        tracker.latest?.let { RestoreRequest(it.location, clampScale(it.zoom)) } ?: _state.value.restore

    val tts: TtsSession = app.ttsSession

    fun ttsDocumentId(): String = _state.value.document?.id?.toString().orEmpty()

    // A PDF grows its units as pages are read; every other format reuses the text path already loaded.
    @Suppress("TooGenericExceptionCaught")
    fun startReadAloud() {
        val document = _state.value.document ?: return
        val content = _state.value.content
        viewModelScope.launch {
            if (content is ViewerContent.Pdf) {
                val pageCount = content.source.pageCount
                if (pageCount <= 0) {
                    _messages.value = UiText(R.string.viewer_pdf_no_text)
                    return@launch
                }
                val kind = LocationKind.forFormat(document.format) ?: LocationKind.PAGE
                val location = restoreTarget()?.location?.takeIf { it.kind == kind }
                    ?: ReadingLocation(kind, 0)
                val units = withContext(Dispatchers.IO) {
                    val built = PdfTtsUnits(pageCount) { index -> pageText(index)?.text.orEmpty() }
                    built.publishThrough(location.unit.coerceIn(0, pageCount - 1))
                    built
                }
                if (units.isEmpty()) {
                    _messages.value = UiText(R.string.viewer_pdf_no_text)
                    return@launch
                }
                prepareReadAloud(document, units, location)
                ttsPrefetchJob?.cancel()
                ttsPrefetchJob = launch(Dispatchers.IO) {
                    try {
                        while (units.publishNext()) ensureActive()
                    } catch (error: CancellationException) {
                        throw error
                    } catch (error: Exception) {
                        app.reportSilent(error)
                    }
                }
                return@launch
            }
            // Counting the units reads every chunk, which for a large file is not for the main thread.
            val diagrams = (content as? ViewerContent.Markdown)?.let { mermaidJob }
            val units = withContext(Dispatchers.IO) {
                diagrams?.join()
                when (content) {
                    is ViewerContent.PlainText -> TtsDocumentSource.unitsFromChunks(content.chunks) { ensureActive() }
                    is ViewerContent.Markdown -> TtsDocumentSource.unitsFromMarkdown(
                        content.text.toString(),
                        skip = readyDiagramRanges(content),
                    )
                    is ViewerContent.Office -> TtsDocumentSource.units(document.format, officeBlocks = content.blocks)
                    is ViewerContent.Slides -> TtsDocumentSource.unitsFromSlides(
                        content.slideTexts.mapIndexed { index, text -> if (index in content.hidden) "" else text }
                    )
                    else -> emptyList()
                }
            }
            if (units.isEmpty()) {
                _messages.value = UiText(R.string.viewer_pdf_no_text)
                return@launch
            }
            val kind = LocationKind.forFormat(document.format) ?: LocationKind.CHUNK
            val location = restoreTarget()?.location?.takeIf { it.kind == kind }
                ?: ReadingLocation(kind, 0)
            prepareReadAloud(document, units, location)
        }
    }

    private fun ttsStartRefused() {
        tts.stop()
        _messages.value = UiText(R.string.tts_error_start)
    }

    private fun prepareReadAloud(document: DocumentEntity, units: List<TtsUnit>, location: ReadingLocation) {
        tts.prepare(
            documentId = document.id.toString(),
            title = document.title,
            format = document.format,
            units = units,
            startIndex = TtsDocumentSource.startIndexFor(units, location),
            speed = tts.state.value.speed.takeIf { it > 0f } ?: 1.0f,
        )
        try {
            TtsPlaybackService.start(app)
        } catch (_: IllegalStateException) {
            // Android 12+ refuses a foreground service start once the app has left the foreground.
            ttsStartRefused()
        } catch (_: SecurityException) {
            ttsStartRefused()
        }
    }

    fun stopReadAloud() = tts.stop()

    // A refusal is remembered like a grant, so the reader is not asked again.
    fun needsNotificationPrompt(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return false
        val granted = ContextCompat.checkSelfPermission(app, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        return !granted && !app.settings.notificationPromptShown()
    }

    fun markNotificationPromptShown() = app.settings.markNotificationPromptShown()

    fun ttsPlayPause() {
        when {
            tts.state.value.isPlaying -> tts.pause()
            // A failure let the service go, so it took the controller with it: nothing is listening
            // for play(), and the queue is gone. Rebuild it from where the reader now is.
            tts.state.value.hasError -> {
                stopReadAloud()
                startReadAloud()
            }
            else -> tts.play()
        }
    }

    fun ttsSkipBack() = tts.skipBack()

    fun ttsSkipForward() = tts.skipForward()

    fun ttsSetSpeed(rate: Float) = tts.setSpeed(rate)

    fun ttsToggleScrollLock() = tts.toggleScrollLock()

    // The voice must not drag a reader who went somewhere on purpose straight back, so the lock is let go.
    fun ttsReleaseScroll() {
        if (tts.state.value.documentId == ttsDocumentId()) tts.setScrollLocked(false)
    }

    fun onRestored(applied: PositionSample) {
        viewport = applied
        tracker.restoreApplied(applied)
        // An arrival waiting on the restore can land now instead of at the timeout.
        restoreGate?.complete(Unit)
    }

    fun onPosition(sample: PositionSample) {
        viewport = sample
        if (!app.settings.current.rememberPosition) return
        tracker.observe(sample)
        scheduleSave()
    }

    /** Writes the pending position now: the app is going to the background, where it may be killed. */
    fun flushPosition() = commitPosition(force = true)

    /** One coroutine for as long as a save is outstanding, so a stream of position changes costs a
     * field write each, not a coroutine each. Does nothing outside the library. */
    private fun scheduleSave() {
        if (persistedId <= 0 || saveJob?.isActive == true || tracker.nextDelay() == null) return
        saveJob = viewModelScope.launch {
            while (true) {
                val wait = tracker.nextDelay() ?: break
                if (wait > 0) delay(wait) else commitPosition(force = false)
            }
        }
    }

    private fun commitPosition(force: Boolean) {
        val id = persistedId
        if (id <= 0) return // not in the library (yet): the position stays pending
        val sample = tracker.take(force) ?: return
        outbox.trySend(id to sample)
    }

    @Suppress("TooGenericExceptionCaught", "SwallowedException")
    private suspend fun loadContentSafely(doc: DocumentEntity): ViewerContent = try {
        mermaidJob?.cancel()
        mermaidJob = null
        withContext(Dispatchers.IO) { loadContent(doc) }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        failureFor(e)
    } catch (_: OutOfMemoryError) {
        ViewerContent.Failed(UiText(R.string.viewer_error_too_large))
    } catch (_: StackOverflowError) {
        ViewerContent.Failed(UiText(R.string.viewer_error_too_large))
    }

    private fun failureFor(e: Exception): ViewerContent.Failed = when (e) {
        is PdfPasswordException, is DocumentPasswordException ->
            ViewerContent.Failed(UiText(R.string.viewer_error_password))
        is DocumentTooLargeException ->
            ViewerContent.Failed(UiText(R.string.viewer_error_too_large))
        // Dropped SAF grant: offer a re-pick rather than only reporting the failure.
        is SecurityException -> {
            _state.update { it.copy(needsRegrant = true) }
            ViewerContent.Failed(UiText(R.string.viewer_error_access))
        }
        is FileNotFoundException -> {
            _state.update { it.copy(needsRegrant = true) }
            ViewerContent.Failed(UiText(R.string.viewer_error_missing))
        }
        is IOException ->
            ViewerContent.Failed(UiText(R.string.viewer_error_corrupt))
        else -> ViewerContent.Failed(UiText(R.string.viewer_error_generic, e.javaClass.simpleName))
    }

    private fun autosaveIfEnabled() {
        if (isCrashReport) return
        val current = _state.value
        if (!current.canSaveToLibrary || current.savingToLibrary || current.savedToLibrary) return
        val opened = when (current.content) {
            is ViewerContent.Pdf, is ViewerContent.Markdown, is ViewerContent.PlainText, is ViewerContent.Office, is ViewerContent.Slides -> true
            else -> false
        }
        if (!opened) return
        val settings = app.settings.current
        // A decrypted copy exists exactly when the document was encrypted, with a password or owner-only.
        val wanted = if (unlocked.uri != null) settings.autosaveEncrypted else settings.autosaveExternal
        if (wanted) saveToLibrary(notify = false)
    }

    // A .csv or .tsv added before it had a format of its own was sniffed to CODE and stored so. Done before
    // anything reads the format, as the kind a position and a bookmark are stored in comes from it.
    private suspend fun withCurrentFormat(doc: DocumentEntity): DocumentEntity {
        if (doc.format != DocumentFormat.CODE || DocumentFormat.detect(doc.title, null) != DocumentFormat.CSV) return doc
        repository.updateFormat(doc.id, DocumentFormat.CSV)
        return doc.copy(format = DocumentFormat.CSV)
    }

    private fun readyDiagramRanges(content: ViewerContent.Markdown): List<IntRange> {
        val fences = findMermaidFences(content.text)
        val results = content.viewState.mermaidResults
        return fences.indices.mapNotNull { index ->
            if (results.getOrNull(index) is MermaidResult.Ready) fences[index].start until fences[index].end else null
        }
    }

    private fun startMermaidLayout(content: ViewerContent.Markdown) {
        val fences = findMermaidFences(content.text)
        if (fences.isEmpty()) return
        mermaidJob = viewModelScope.launch {
            val ctx = currentCoroutineContext()
            withContext(MarkdownRenderDispatcher) {
                layoutMermaidFences(
                    fences,
                    MermaidTextMeasurer(),
                    onProgress = { partial -> content.viewState.setMermaidResults(partial) },
                    ensureActive = { ctx.ensureActive() },
                )
            }
            ctx.ensureActive()
        }
    }

    private suspend fun loadContent(doc: DocumentEntity): ViewerContent {
        val uri = doc.uri.toUri()
        // Rows indexed before format sniffing may say UNKNOWN; a re-check beats a backfill.
        val format = if (doc.format == DocumentFormat.UNKNOWN && sniffsAsText(uri)) {
            repository.updateFormat(doc.id, DocumentFormat.CODE)
            DocumentFormat.CODE
        } else {
            doc.format
        }

        return when (format) {
            DocumentFormat.PDF -> when (repository.pdfEncryption(uri)) {
                PdfEncryption.NOT_ENCRYPTED -> openUnencryptedPdf(uri)
                // Owner-only (permissions) encryption opens on the empty user password, no prompt.
                PdfEncryption.OWNER_ONLY -> unlockPdf(uri, "")
                PdfEncryption.USER_PASSWORD -> ViewerContent.NeedsPassword()
            }
            DocumentFormat.MARKDOWN -> {
                // Markwon takes the whole text and builds one Spanned for one TextView, so it keeps the small limit.
                val decoded = openStream(uri).use { readTextString(it, MAX_MARKDOWN_BYTES, forcedCharset(), StatisticalCharsetGuesser) }
                // Footnotes move to a list at the end before anything else reads the text; the truncation notice goes after it.
                val footnoted = MarkdownFootnotes.transform(decoded.text, app.getString(R.string.viewer_footnotes))
                val notice = if (decoded.truncated) app.getString(R.string.viewer_truncated) else null
                val source = if (notice == null) footnoted else footnoted + "\n\n" + notice
                // Markwon renders synchronously; RaTeX spans are created asynchronously by LatexSpanFactory.
                val renderResult = MarkdownRenderer.create(app, source)
                val markdown = ViewerContent.Markdown(
                    markwon = renderResult.markwon,
                    source = source,
                    text = renderResult.markwon.toMarkdown(source),
                    encoding = decoded.encoding,
                    latexFactory = renderResult.latexFactory,
                    truncationNotice = notice,
                )
                startMermaidLayout(markdown)
                markdown
            }
            DocumentFormat.TEXT, DocumentFormat.CODE -> {
                val settings = app.settings.current
                val prettyKind = PrettyPrint.kindToApply(doc.title, doc.sizeBytes, settings.prettyPrint)
                val whole = if (prettyKind == null) {
                    null
                } else {
                    openStream(uri).use {
                        readTextString(it, PrettyPrint.MAX_FORMAT_BYTES.toInt(), forcedCharset(), StatisticalCharsetGuesser)
                    }
                }
                // Unformatted, or too big to format whatever size was recorded: indexed, and as stored.
                if (prettyKind == null || whole == null || whole.truncated) {
                    plainText(doc, readChunks(uri, doc), codeOnly = format == DocumentFormat.CODE)
                } else {
                    val opened = PrettyPrint.formatOnOpen(prettyKind, whole.text, settings.tabSize)
                    // Structural failure: the exact stored text always opens, with one snackbar.
                    if (opened.failed) _messages.value = UiText(R.string.viewer_pretty_failed)
                    plainText(doc, chunkText(opened.text, whole.encoding, truncated = false), codeOnly = format == DocumentFormat.CODE)
                }
            }
            // A table is held whole, so it reads far less than plain text; a file past that is cut and noted.
            DocumentFormat.CSV -> {
                val read = openStream(uri).use { readTextString(it, MAX_DELIMITED_BYTES, forcedCharset(), StatisticalCharsetGuesser) }
                val parsed = DelimitedFile.parse(read.text, DelimitedFile.delimiterFor(doc.title, read.text), cut = read.truncated)
                val blocks = DelimitedFile.toBlocks(parsed.rows)
                if (blocks.isEmpty()) {
                    ViewerContent.Failed(UiText(R.string.viewer_error_empty))
                } else {
                    ViewerContent.Office(blocks, incomplete = parsed.truncated, encoding = read.encoding)
                }
            }
            DocumentFormat.DOCX, DocumentFormat.ODT -> when (
                OfficeEncryption.status({ openStream(uri) }, sourceFile = localSourceFile(uri.toString()))
            ) {
                OfficeEncryption.Party.NOT_ENCRYPTED -> {
                    val blocks = extractOffice(uri, format)
                    if (blocks.isEmpty()) ViewerContent.Failed(UiText(R.string.viewer_error_empty)) else ViewerContent.Office(blocks)
                }
                OfficeEncryption.Party.PASSWORD -> ViewerContent.NeedsPassword()
                OfficeEncryption.Party.UNSUPPORTED -> ViewerContent.Failed(UiText(R.string.viewer_error_password))
                OfficeEncryption.Party.ERROR -> ViewerContent.Failed(UiText(R.string.viewer_error_generic))
            }
            DocumentFormat.EPUB -> try {
                val book = EpubExtractor(mediaDir = mediaDir).extract({ openStream(uri) })
                if (book.blocks.isEmpty()) {
                    ViewerContent.Failed(UiText(R.string.viewer_error_empty))
                } else {
                    ViewerContent.Office(
                        book.blocks,
                        book.outline,
                        book.incomplete,
                        bookLinks = book.anchors,
                        direction = book.direction,
                        pageStarts = book.pageStarts,
                    )
                }
            } catch (expected: EpubProtectedException) {
                ViewerContent.Failed(UiText(R.string.viewer_error_epub_protected))
            }
            DocumentFormat.DOC -> when (
                OfficeEncryption.status(
                    { openStream(uri) },
                    knownLength = doc.sizeBytes,
                    sourceFile = localSourceFile(uri.toString()),
                )
            ) {
                OfficeEncryption.Party.NOT_ENCRYPTED -> {
                    val blocks = DocTextExtractor.extract({ openStream(uri) }, knownLength = doc.sizeBytes)
                    if (blocks.isEmpty()) ViewerContent.Failed(UiText(R.string.viewer_error_empty)) else ViewerContent.Office(blocks)
                }
                OfficeEncryption.Party.ERROR -> ViewerContent.Failed(UiText(R.string.viewer_error_generic))
                else -> ViewerContent.Failed(UiText(R.string.viewer_error_password))
            }
            DocumentFormat.PPTX -> when (
                OfficeEncryption.status({ openStream(uri) }, sourceFile = localSourceFile(uri.toString()))
            ) {
                OfficeEncryption.Party.NOT_ENCRYPTED -> {
                    SlideDeckLoader.load(app, uri).toContent()
                }
                OfficeEncryption.Party.PASSWORD -> ViewerContent.NeedsPassword()
                OfficeEncryption.Party.UNSUPPORTED -> ViewerContent.Failed(UiText(R.string.viewer_error_password))
                OfficeEncryption.Party.ERROR -> ViewerContent.Failed(UiText(R.string.viewer_error_generic))
            }
            DocumentFormat.UNKNOWN -> ViewerContent.Failed(UiText(R.string.viewer_error_unsupported))
        }
    }

    private fun extractOffice(uri: Uri, format: DocumentFormat): List<OfficeBlock> =
        OfficeTextExtractor(mediaDir = mediaDir).extract({ openStream(uri) }, format)

    // Source only: a .log or .txt that happens to look like code stays plain.
    private fun plainText(doc: DocumentEntity, read: TextChunks, codeOnly: Boolean): ViewerContent.PlainText {
        val language = if (codeOnly) CodeLanguages.forContent(doc.title, LanguageDetector.headOf(read.chunks)) else null
        return ViewerContent.PlainText(
            chunks = read.chunks,
            encoding = read.encoding,
            language = language,
            lexStates = language?.let { SyntaxHighlighter.lazyChunkStartStates(it, read.view) },
            lineCount = read.lineCount,
            maxLineColumns = read.maxLineColumns,
            truncated = read.truncated,
            prose = isProse(doc.title, isCode = codeOnly),
            endsWithNewline = read.endsWithNewline,
            view = read.view,
        )
    }

    private suspend fun unlock(doc: DocumentEntity, password: String): ViewerContent =
        when (doc.format) {
            DocumentFormat.DOCX, DocumentFormat.ODT, DocumentFormat.DOC, DocumentFormat.PPTX ->
                unlockOffice(doc.uri.toUri(), doc.format, password)
            else -> unlockPdf(doc.uri.toUri(), password)
        }

    private fun pdfContent(source: PdfPageSource): ViewerContent.Pdf {
        val ratios = MutableStateFlow(List(source.pageCount) { DEFAULT_ASPECT })
        viewModelScope.launch {
            if (source.pageCount == 0) return@launch
            // Page one sets the initial layout; the rest arrive in chunks so a long PDF opens before every page is measured.
            val first = source.loadAspectRatio(0)
            ratios.value = List(source.pageCount) { first }
            val updated = ratios.value.toMutableList()
            var start = 1
            while (start < source.pageCount) {
                ensureActive()
                val end = minOf(start + ASPECT_CHUNK_PAGES, source.pageCount)
                for (index in start until end) updated[index] = source.loadAspectRatio(index)
                ratios.value = updated.toList()
                start = end
            }
        }
        return ViewerContent.Pdf(source, ratios.asStateFlow())
    }

    private suspend fun openUnencryptedPdf(uri: Uri): ViewerContent =
        pdfContent(PdfPageSource.open(app, uri))

    // The plaintext copy must be deleted before the failure, including cancellation, is rethrown.
    private suspend fun unlockPdf(uri: Uri, password: String): ViewerContent {
        app.awaitUnlockedSweep()
        val dir = File(app.cacheDir, PDF_UNLOCK_DIR).apply { mkdirs() }
        val target = File.createTempFile("unlock-", ".pdf", dir)
        var kept = false
        try {
            PdfEncryption.decrypt({ openStream(uri) }, password, target)
            val source = PdfPageSource.openFile(target)
            val content = pdfContent(source)
            // Kept only once it has opened, and the copy it replaces goes with it.
            unlocked.keep(target, target.toUri().toString())
            kept = true
            return content
        } catch (_: InvalidPasswordException) {
            return ViewerContent.NeedsPassword(incorrect = true)
        } finally {
            if (!kept) target.delete()
        }
    }

    /** Office decryption writes a plaintext copy, so it is only kept once extraction/loading has succeeded. */
    // The plaintext copy must be deleted before the failure, including cancellation, is rethrown.
    private suspend fun unlockOffice(uri: Uri, format: DocumentFormat, password: String): ViewerContent {
        val ctx = currentCoroutineContext()
        app.awaitUnlockedSweep()
        val dir = File(app.cacheDir, OFFICE_UNLOCK_DIR).apply { mkdirs() }
        val target = File.createTempFile("unlock-", ".${format.name.lowercase()}", dir)
        var kept = false
        try {
            if (format == DocumentFormat.PPTX) {
                val deck = try {
                    OfficeEncryption.decrypt(
                        { openStream(uri) },
                        password,
                        target,
                        ensureActive = { ctx.ensureActive() },
                        sourceFile = localSourceFile(uri.toString()),
                    )
                    SlideDeckLoader.loadFile(app, target)
                } catch (_: DocumentPasswordException) {
                    return ViewerContent.NeedsPassword(incorrect = true)
                }
                unlocked.keep(target, target.toUri().toString())
                kept = true
                return deck.toContent()
            }
            val blocks = try {
                OfficeEncryption.decrypt(
                    { openStream(uri) },
                    password,
                    target,
                    ensureActive = { ctx.ensureActive() },
                    sourceFile = localSourceFile(uri.toString()),
                )
                extractOffice(target.toUri(), format)
            } catch (_: DocumentPasswordException) {
                return ViewerContent.NeedsPassword(incorrect = true)
            }
            if (blocks.isEmpty()) return ViewerContent.Failed(UiText(R.string.viewer_error_empty))
            unlocked.keep(target, target.toUri().toString())
            kept = true
            return ViewerContent.Office(blocks)
        } finally {
            if (!kept) target.delete()
        }
    }

    private fun sniffsAsText(uri: Uri): Boolean = runCatching {
        openStream(uri).use(TextSniffer::looksLikeText)
    }.getOrDefault(false)

    /** Asked for by the info sheet when it opens, so an uninspected document never pays the provider call. */
    suspend fun mimeType(document: DocumentEntity): String? = repository.mimeTypeOf(document)

    /** Probed first: a chooser opened over a dead grant works, then fails inside the chosen app. */
    fun share(onShare: (Intent) -> Unit) {
        val doc = _state.value.document ?: return
        viewModelScope.launch {
            when (repository.probeShare(doc)) {
                SafAccess.Readable ->
                    onShare(shareIntent(repository.resolveShareUri(doc.uri.toUri()), repository.shareTypeFor(doc)))
                SafAccess.NoAccess -> _messages.value = UiText(R.string.home_share_no_access)
                SafAccess.Missing -> _messages.value = UiText(R.string.home_share_missing)
                SafAccess.Unreadable -> _messages.value = UiText(R.string.home_share_failed)
            }
        }
    }

    @Suppress("TooGenericExceptionCaught", "SwallowedException")
    fun saveToLibrary(notify: Boolean = true) {
        if (isCrashReport) return
        val doc = _state.value.document ?: return
        if (_state.value.savingToLibrary || _state.value.savedToLibrary) return
        _state.update { it.copy(savingToLibrary = true) }
        viewModelScope.launch {
            val savedId = try {
                repository.saveToLibrary(doc)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                app.reportSilent(e)
                null
            }
            val saved = savedId != null
            if (savedId != null) {
                // From here on the position (and later bookmarks) are kept under the library row, and a
                // position reached before the save is written now.
                persistedId = savedId
                scheduleSave()
                adoptSavedCopy(savedId)
            }
            _state.update { it.copy(savingToLibrary = false, savedToLibrary = saved) }
            if (notify) _messages.value = UiText(if (saved) R.string.viewer_save_done else R.string.viewer_save_failed)
        }
    }

    // Its in-memory id stays: read-aloud is keyed on it. The URI moves, so find, links, share and the info sheet stop depending on the external app's grant.
    // The library id goes into the saved-state handle for a restore after process death.
    private suspend fun adoptSavedCopy(savedId: Long) {
        val saved = repository.getById(savedId) ?: return
        documentId = savedId
        savedState[KEY_SAVED_DOCUMENT_ID] = savedId
        savedState.remove<String>(Routes.ARG_HANDOVER_URI)
        _state.update { current ->
            val shown = current.document ?: return@update current
            current.copy(document = saved.copy(id = shown.id), canSaveToLibrary = false)
        }
    }

    private fun positionalLabel(location: ReadingLocation, unitCount: Int): String =
        location.summary(unitCount).asText(app)

    // The label is positional, never a text excerpt: an unlocked document leaves no plaintext in the database.
    fun addBookmark() {
        val id = persistedId
        val sample = viewport
        if (id <= 0) {
            _bookmarkEvents.trySend(BookmarkEvent.Notice(UiText(R.string.bookmarks_unavailable)))
            return
        }
        if (sample == null) {
            _bookmarkEvents.trySend(BookmarkEvent.Notice(UiText(R.string.bookmark_failed)))
            return
        }
        val location = sample.location.clampedTo(sample.unitCount)
        val label = positionalLabel(location, sample.unitCount)
        // On the application scope: a bookmark asked for just before the viewer closes is still written.
        app.applicationScope.launch {
            val result = try {
                repository.addBookmark(id, location, label)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            val event = when (result) {
                is BookmarkAdd.Added -> BookmarkEvent.Added(result.bookmark)
                BookmarkAdd.AlreadyBookmarked -> BookmarkEvent.Notice(UiText(R.string.bookmark_exists))
                BookmarkAdd.LimitReached -> BookmarkEvent.Notice(UiText(R.string.bookmark_limit, MAX_BOOKMARKS_PER_DOCUMENT))
                BookmarkAdd.NotInLibrary -> BookmarkEvent.Notice(UiText(R.string.bookmarks_unavailable))
                null -> BookmarkEvent.Notice(UiText(R.string.bookmark_failed))
            }
            _bookmarkEvents.trySend(event)
        }
    }

    fun undoAddBookmark(bookmark: BookmarkEntity) = deleteBookmarkRow(bookmark.id)

    fun renameBookmark(bookmark: Bookmark, typed: String) {
        val unitCount = _state.value.content.unitCount()
        val label = cleanBookmarkLabel(typed, positionalLabel(bookmark.location, unitCount))
        app.applicationScope.launch {
            writeFailures.runReporting(R.string.viewer_write_failed) { repository.renameBookmark(bookmark.id, label) }
        }
    }

    fun deleteBookmark(bookmark: Bookmark) = deleteBookmarkRow(bookmark.id)

    fun restoreBookmark(bookmark: Bookmark) {
        val row = BookmarkEntity(
            id = bookmark.id,
            documentId = persistedId,
            locationKind = bookmark.location.kind.code,
            locationUnit = bookmark.location.unit,
            locationFraction = bookmark.location.fraction,
            label = bookmark.label,
            createdAt = bookmark.createdAt,
        )
        app.applicationScope.launch {
            writeFailures.runReporting(R.string.viewer_write_failed) { repository.restoreBookmark(row) }
        }
    }

    private fun deleteBookmarkRow(id: Long) {
        app.applicationScope.launch {
            writeFailures.runReporting(R.string.viewer_write_failed) { repository.deleteBookmark(id) }
        }
    }

    fun addHighlights(boxesByPage: Map<Int, List<NormRect>>) {
        if (_state.value.content !is ViewerContent.Pdf) return
        val id = persistedId
        if (id <= 0) return
        app.applicationScope.launch {
            writeFailures.runReporting(R.string.viewer_write_failed) { repository.addHighlights(id, boxesByPage) }
        }
    }

    fun removeHighlights(ids: List<Long>) {
        if (ids.isEmpty()) return
        app.applicationScope.launch {
            writeFailures.runReporting(R.string.viewer_write_failed) { repository.deleteHighlights(ids) }
        }
    }

    fun setHighlightNote(id: Long, note: String) {
        app.applicationScope.launch {
            writeFailures.runReporting(R.string.viewer_write_failed) { repository.setHighlightNote(id, note) }
        }
    }

    /** Only the outline cache stays silent: it is rebuilt from the file on the next open. */
    @Suppress("TooGenericExceptionCaught", "SwallowedException")
    private suspend fun runQuietly(block: suspend () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // A missing cached outline is invisible to the reader.
        }
    }

    /** The password stays a local: never state, saved state, or a log, and dropped when the attempt ends. */
    @Suppress("TooGenericExceptionCaught", "SwallowedException")
    fun submitPassword(password: String) {
        val doc = _state.value.document ?: return
        val current = _state.value.content
        if (current !is ViewerContent.NeedsPassword || current.checking) return
        _state.update { it.copy(content = ViewerContent.NeedsPassword(checking = true)) }
        viewModelScope.launch {
            val content = try {
                withContext(Dispatchers.IO) { unlock(doc, password) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failureFor(e)
            } catch (_: OutOfMemoryError) {
                ViewerContent.Failed(UiText(R.string.viewer_error_too_large))
            }
            _state.update { it.copy(content = content) }
            if (content is ViewerContent.Slides) collectSlideIndex(content)
            loadSpeakableText(content, doc)
            loadPdfOutline()
            loadPdfForm()
            autosaveIfEnabled()
        }
    }

    fun cancelPassword() {
        _state.update { it.copy(content = ViewerContent.Failed(UiText(R.string.viewer_password_cancelled))) }
    }

    // The old content stays until the new arrives, so the page does not flash and the scroll holds.
    fun setEncoding(charsetName: String?) {
        val doc = _state.value.document ?: return
        if (!_state.value.content.hasEncoding) return
        if (charsetName == encodingName) return
        encodingName = charsetName
        savedState[KEY_ENCODING] = charsetName
        _state.update { it.copy(encodingOverride = charsetName) }
        reloadContent()
    }

    private fun reloadPrettyPrintedContent() {
        val doc = _state.value.document ?: return
        if (_state.value.content !is ViewerContent.PlainText) return
        if (PrettyPrint.kindToApply(doc.title, doc.sizeBytes, enabled = true) == null) return
        reloadContent()
    }

    // The text changes under any search in progress, so its hits are recomputed.
    private fun reloadContent() {
        val doc = _state.value.document ?: return
        reloadJob?.cancel()
        reloadJob = viewModelScope.launch {
            val previous = _state.value.content
            val reloaded = loadContentSafely(doc)
            _state.update { it.copy(content = reloaded, speakableText = reloaded.hasSpeakableText() ?: it.speakableText) }
            if (reloaded is ViewerContent.Slides) collectSlideIndex(reloaded)
            if (reloaded !== previous) previous.closePageSource()
            val query = _state.value.find.query
            if (query.isNotBlank()) updateFindQuery(query)
        }
    }

    fun openFind() {
        findBudgetWarned = false
        arrivalJob?.cancel()
        arrivalJob = null
        _state.update { it.copy(find = it.find.copy(open = true), arrival = null) }
    }

    fun closeFind() {
        findJob?.cancel()
        pdfPageText = null
        _state.update { it.copy(find = FindState()) }
    }

    /** Query is stored synchronously; debounce the search, never the echo. */
    fun updateFindQuery(query: String) {
        _state.update { it.copy(find = it.find.withQueryEchoed(query)) }
        findJob?.cancel()
        if (query.isBlank()) return
        val requested = query
        findJob = viewModelScope.launch {
            try {
                delay(FIND_DEBOUNCE_MILLIS)
                val content = _state.value.content
                if (content is ViewerContent.Loading) return@launch
                if (!content.isSearchable()) {
                    _state.update { it.copy(find = it.find.withSearchFailed(requested)) }
                    return@launch
                }
                val result = withContext(Dispatchers.IO) {
                    computeHits(requested) { partial ->
                        _state.update { state ->
                            state.copy(
                                find = state.find.withPartialSearched(
                                    requested,
                                    partial.hits,
                                    partial.occurrences,
                                    partial.pageMatches,
                                ),
                            )
                        }
                    }
                }
                _state.update {
                    it.copy(
                        find = it.find.withSearched(
                            requested,
                            result.hits,
                            result.occurrences,
                            result.pageMatches,
                        ),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _state.update { it.copy(find = it.find.withSearchFailed(requested)) }
            }
        }
    }

    fun nextMatch() = stepMatch(1)

    fun previousMatch() = stepMatch(-1)

    private fun stepMatch(delta: Int) {
        _state.update { current ->
            val find = current.find
            if (find.hits.isEmpty()) return@update current
            val next = ((find.position + delta) % find.hits.size + find.hits.size) % find.hits.size
            current.copy(find = find.copy(position = next))
        }
    }

    private data class FindResult(
        val hits: List<Int> = emptyList(),
        val occurrences: Int = 0,
        val pageMatches: Map<Int, List<List<NormRect>>> = emptyMap(),
    )

    private suspend fun computeHits(
        query: String,
        warnOverBudget: Boolean = true,
        onProgress: (FindResult) -> Unit = {},
    ): FindResult {
        if (query.isBlank()) return FindResult()
        return when (val content = _state.value.content) {
            is ViewerContent.PlainText -> {
                val running = currentCoroutineContext()
                FindResult(
                    hits = findChunkHits(content.chunks, query, MAX_TEXT_FIND_HITS, { !running.isActive }) { hits ->
                        onProgress(FindResult(hits = hits))
                    },
                )
            }
            is ViewerContent.Office -> findOfficeHits(content.blocks, query, onProgress)
            is ViewerContent.Markdown -> FindResult(occurrences = countOccurrences(content.text, query))
            is ViewerContent.Pdf -> findPdfPages(query, warnOverBudget, onProgress)
            is ViewerContent.Slides -> findSlidePages(content.slidePages, query, content.hidden, onProgress)
            else -> FindResult()
        }
    }

    private suspend fun findSlidePages(
        pages: List<PdfPageText>,
        query: String,
        hidden: Set<Int> = emptySet(),
        onProgress: (FindResult) -> Unit = {},
    ): FindResult {
        val running = currentCoroutineContext()
        val hits = ArrayList<Int>()
        val pageMatches = HashMap<Int, List<List<NormRect>>>()
        var lastPublish = 0L
        var firstPublished = false
        for ((index, page) in pages.withIndex()) {
            running.ensureActive()
            if (index in hidden) continue
            val match = page.matches(query)
            if (match.count == 0) continue
            repeat(match.count) { hits += index }
            if (match.groups.any { it.isNotEmpty() }) pageMatches[index] = match.groups
            val now = System.nanoTime()
            val due = !firstPublished || now - lastPublish >= FIND_PROGRESS_NANOS
            if (due) {
                onProgress(FindResult(hits = hits.toList(), pageMatches = pageMatches.toMap()))
                lastPublish = now
                firstPublished = true
            }
        }
        return FindResult(hits = hits, pageMatches = pageMatches)
    }

    private suspend fun findOfficeHits(
        blocks: List<OfficeBlock>,
        query: String,
        onProgress: (FindResult) -> Unit = {},
    ): FindResult {
        if (query.isBlank()) return FindResult()
        val running = currentCoroutineContext()
        val hits = ArrayList<Int>()
        var lastPublish = 0L
        var firstPublished = false
        blocks.forEachIndexed { index, block ->
            running.ensureActive()
            val count = countOccurrences(block, query)
            if (count <= 0) return@forEachIndexed
            repeat(count) { hits += index }
            val now = System.nanoTime()
            val due = !firstPublished || now - lastPublish >= FIND_PROGRESS_NANOS
            if (due) {
                onProgress(FindResult(hits = hits.toList()))
                lastPublish = now
                firstPublished = true
            }
        }
        return FindResult(hits = hits)
    }

    // The platform engine's own search answers first: it reads the page it already renders, so even a file too large to parse again stays searchable.
    private suspend fun findPdfPages(
        query: String,
        warnOverBudget: Boolean,
        onProgress: (FindResult) -> Unit = {},
    ): FindResult {
        val source = (_state.value.content as? ViewerContent.Pdf)?.source
        val found = HashMap<Int, PdfPageText.PageMatches>()
        val missed = ArrayList<Int>()
        val running = currentCoroutineContext()
        if (source != null) {
            for (index in 0 until source.pageCount) {
                running.ensureActive()
                val match = source.platformSearch(index, query)
                if (match == null) missed += index else found[index] = match
            }
        }
        if (source == null || missed.isNotEmpty()) {
            if (overFindBudget(warnOverBudget)) {
                if (source == null) return FindResult()
            } else {
                val pages = pdfPageText ?: extractPageText().also { pdfPageText = it }
                for (index in if (source == null) pages.indices else missed) {
                    running.ensureActive()
                    val page = pages.getOrNull(index) ?: continue
                    found[index] = page.matches(query)
                }
            }
        }
        val hits = ArrayList<Int>()
        val pageMatches = HashMap<Int, List<List<NormRect>>>()
        var lastPublish = 0L
        var firstPublished = false
        for (index in found.keys.sorted()) {
            val match = found[index] ?: continue
            if (match.count == 0) continue
            repeat(match.count) { hits += index }
            if (match.groups.any { it.isNotEmpty() }) pageMatches[index] = match.groups
            val now = System.nanoTime()
            val due = !firstPublished || now - lastPublish >= FIND_PROGRESS_NANOS
            if (due) {
                onProgress(FindResult(hits = hits.toList(), pageMatches = pageMatches.toMap()))
                lastPublish = now
                firstPublished = true
            }
        }
        return FindResult(hits = hits, pageMatches = pageMatches)
    }

    // Past the budget find reports no matches and says why, once per find session: parsing the
    // whole file again to gather them risks the heap, the same tradeoff the outline reader makes.
    private fun overFindBudget(warn: Boolean = true): Boolean {
        if ((_state.value.document?.sizeBytes ?: 0L) <= MAX_PDF_FIND_BYTES) return false
        if (warn && !findBudgetWarned) {
            findBudgetWarned = true
            _messages.value = UiText(R.string.viewer_find_too_large)
        }
        return true
    }

    // Every page's text on the one document [pageText] and [pageLinks] share, so a second parse never sits on the heap beside the first.
    // Empty when unreadable; rethrows CancellationException, since catching it caches empty text and breaks find.
    private suspend fun extractPageText(): List<PdfPageText> = pageSource()?.allPages() ?: emptyList()

    // The open platform engine is asked first (it is what TalkBack, selection and read-aloud see), then PDFBox; either reading is kept under the document's bytes, so a page is read once until the file changes.
    suspend fun pageText(index: Int): PdfPageText? {
        val content = _state.value.content
        if (content is ViewerContent.Slides) return content.slidePages.getOrNull(index)
        pdfPageText?.getOrNull(index)?.takeIf { it.hasBoxes || it.text.isBlank() }?.let { return it }
        val texts = pageSource()
        texts?.cached(index, fromPlatform = true)?.let { return it }
        platformPageText(index)?.let { read ->
            texts?.remember(index, read)
            return read
        }
        return texts?.page(index)
    }

    private suspend fun platformPageText(index: Int): PdfPageText? =
        (_state.value.content as? ViewerContent.Pdf)?.source?.platformText(index)

    // The platform's start and stop are both inclusive, so the exclusive [to] is passed as the character before it.
    internal suspend fun platformSelection(page: Int, from: Int, to: Int): PdfPlatformSelection? =
        (_state.value.content as? ViewerContent.Pdf)?.source?.platformSelect(
            page,
            PlatformBoundary.Index(from),
            PlatformBoundary.Index((to - 1).coerceAtLeast(from)),
        )

    suspend fun pageLinks(index: Int): List<PdfPageLink>? = pageSource()?.links(index)

    private fun pageSource(): PdfPageTextSource? = contentUri.takeIf { it.isNotEmpty() }?.let(pageSources::get)

    /** [picked] is checked against the title, so a wrong pick cannot re-point the row. */
    fun regrant(picked: Uri) {
        val doc = _state.value.document ?: return
        viewModelScope.launch {
            val ok = try {
                repository.regrant(doc, picked)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                false
            }
            if (ok) {
                _state.update { it.copy(needsRegrant = false) }
                _state.update { it.copy(content = ViewerContent.Loading) }
                load()
            } else {
                _messages.value = UiText(R.string.viewer_regrant_mismatch)
            }
        }
    }

    fun consumeRegrantRequest() {
        _state.update { it.copy(needsRegrant = false) }
    }

    fun consumeMessage() {
        _messages.value = null
    }

    private val documentUri: String
        get() = _state.value.document?.uri.orEmpty()

    private val contentUri: String
        get() = unlocked.uri ?: documentUri

    private fun openStream(uri: Uri): InputStream = app.contentResolver.openRequired(uri)

    private fun byteSource(uri: Uri) = ByteSource { offset ->
        val stream = openStream(uri)
        try {
            stream.skipTo(offset)
            stream
        } catch (e: IOException) {
            stream.close()
            throw e
        }
    }

    private suspend fun readChunks(uri: Uri, doc: DocumentEntity): TextChunks =
        ChunkProvider.open(byteSource(uri), doc.sizeBytes, forcedCharset(), StatisticalCharsetGuesser)

    private fun forcedCharset(): Charset? = encodingName?.let(TextEncodings::charsetOrNull)

    override fun onCleared() {
        // Stops TTS on nav destruction (back/finish); backgrounding preserves the foreground service.
        tts.stopFor(ttsDocumentId())
        // viewModelScope is already cancelled here; the outbox writer is not, and drains this last position.
        commitPosition(force = true)
        outbox.close()
        _state.value.content.closePageSource()
        pageSources.release()
        // The application scope outlives this cancelled ViewModel.
        app.applicationScope.launch {
            unlocked.discard()
        }
        val openedMediaDir = mediaDir
        app.applicationScope.launch {
            openedMediaDir.deleteRecursively()
        }
    }

    private companion object {
        const val ASPECT_CHUNK_PAGES = 50

        // Bounds TextView memory: Markwon Spanned instances allocate heavily per byte for code/math styling.
        const val MAX_MARKDOWN_BYTES = 6 * 1024 * 1024

        // The cell limit (see `DelimitedFile`) is reached long before this in any file but one of very wide cells.
        const val MAX_DELIMITED_BYTES = 8 * 1024 * 1024

        // A hit is a boxed index; past this a counter says nothing more and the list only costs heap.
        const val MAX_TEXT_FIND_HITS = 100_000
        const val FIND_DEBOUNCE_MILLIS = 200L
        const val FIND_PROGRESS_NANOS = 100_000_000L
        const val KEY_ENCODING = "encoding"

        const val KEY_SAVED_DOCUMENT_ID = "savedDocumentId"
        const val NANOS_PER_MILLI = 1_000_000L
        const val STOP_TIMEOUT_MILLIS = 5_000L

        const val ARRIVAL_RESTORE_TIMEOUT_MILLIS = 1_500L

        const val MAX_PDF_FIND_BYTES = 64L * 1024 * 1024

        // Past this a PDF is not opened a second time just to read its bookmarks: a second copy of a huge file beside the renderer is one copy too many.
        const val MAX_OUTLINE_FILE_BYTES = 128L * 1024 * 1024
    }
}
