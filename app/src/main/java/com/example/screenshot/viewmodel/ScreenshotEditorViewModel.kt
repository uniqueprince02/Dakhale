package com.example.screenshot.viewmodel

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.scanner.perspective.PerspectiveTransformEngine
import com.example.screenshot.engine.MultiScriptOcrEngine
import com.example.screenshot.engine.RecentScreenshotsRepository
import com.example.screenshot.engine.ScreenshotExportEngine
import com.example.screenshot.engine.ScreenshotStitchEngine
import com.example.screenshot.engine.TextCleanupAction
import com.example.screenshot.engine.TextInpaintAndRenderEngine
import com.example.screenshot.model.AddedTextLayer
import com.example.screenshot.model.BlurRedactLayer
import com.example.screenshot.model.DetectedTextBlock
import com.example.screenshot.model.FreehandStrokeLayer
import com.example.screenshot.model.HighlightLayer
import com.example.screenshot.model.MagnifierLayer
import com.example.screenshot.model.NumberStepLayer
import com.example.screenshot.model.RecentScreenshotItem
import com.example.screenshot.model.ReplacedTextLayer
import com.example.screenshot.model.ScreenshotCropRect
import com.example.screenshot.model.ScreenshotEditorSnapshot
import com.example.screenshot.model.ScreenshotExportFormat
import com.example.screenshot.model.ScreenshotExportOptions
import com.example.screenshot.model.ScreenshotFrameSpec
import com.example.screenshot.model.ScreenshotDraftStorage
import com.example.screenshot.model.ScreenshotLayer
import com.example.screenshot.model.ScreenshotMarkupShapeType
import com.example.screenshot.model.ScreenshotPageState
import com.example.screenshot.model.ScreenshotProjectDraft
import com.example.screenshot.model.ScreenshotRedactMode
import com.example.screenshot.model.ScreenshotScriptLanguage
import com.example.screenshot.model.ScreenshotStrokeStyle
import com.example.screenshot.model.ScreenshotTextAlign
import com.example.screenshot.model.ScreenshotToolbarTool
import com.example.screenshot.model.SensitiveMatch
import com.example.screenshot.model.ShapeLayer
import com.example.screenshot.model.SpotlightLayer
import com.example.screenshot.model.StickerLayer
import com.example.screenshot.model.StrokePoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.max
import kotlin.math.min

data class ScreenshotEditorUiState(
    val pages: List<ScreenshotPageState> = emptyList(),
    val activePageIndex: Int = 0,
    val activeTool: ScreenshotToolbarTool = ScreenshotToolbarTool.TEXT_BOXES,
    val multiSelectMode: Boolean = false,
    val selectedBlockIds: Set<String> = emptySet(),
    val selectedLayerIds: Set<String> = emptySet(),
    val editingBlockId: String? = null,
    val editingLayerId: String? = null,
    val inlineEditText: String = "",
    val showTextBoxes: Boolean = true,
    val findReplaceVisible: Boolean = false,
    val findQuery: String = "",
    val replaceQuery: String = "",
    val matchCase: Boolean = false,
    val wholeWord: Boolean = false,
    val matchingBlockIds: List<String> = emptyList(),
    val currentMatchIndex: Int = 0,
    val isProcessingOcr: Boolean = false,
    val ocrProgress: Float = 0f,
    val ocrNote: String? = null,
    val isBusy: Boolean = false,
    val busyMessage: String = "",
    val hasDraftToResume: Boolean = false,
    val plainBgHintDismissed: Boolean = false,
    val highlightedBlockIdsFromExtract: Set<String> = emptySet(),
    val sensitiveMatches: List<SensitiveMatch> = emptyList(),
    val recentScreenshots: List<RecentScreenshotItem> = emptyList(),
    val recentScreenshotsLoading: Boolean = false,
    val drawColorArgb: Long = 0xFFC4501BL,
    val drawStrokeWidthPx: Float = 8f,
    val drawStyle: ScreenshotStrokeStyle = ScreenshotStrokeStyle.PEN,
    val shapeType: ScreenshotMarkupShapeType = ScreenshotMarkupShapeType.ROUNDED_RECT,
    val shapeFillColorArgb: Long? = null,
    val redactMode: ScreenshotRedactMode = ScreenshotRedactMode.BLUR,
    val highlightColorArgb: Long = 0xFFFDE047L,
    val selectedStickerEmoji: String = "✅",
    val isDirty: Boolean = false,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val statusNotice: String? = null
) {
    val activePage: ScreenshotPageState?
        get() = pages.getOrNull(activePageIndex)
}

class ScreenshotEditorViewModel(application: Application) : AndroidViewModel(application) {

    val perspectiveEngine = PerspectiveTransformEngine()
    val renderEngine = TextInpaintAndRenderEngine(application)
    val ocrEngine = MultiScriptOcrEngine(renderEngine)
    val stitchEngine = ScreenshotStitchEngine()
    val exportEngine = ScreenshotExportEngine(application, renderEngine, perspectiveEngine)
    private val recentRepo = RecentScreenshotsRepository(application)

    private val _uiState = MutableStateFlow(ScreenshotEditorUiState())
    val uiState: StateFlow<ScreenshotEditorUiState> = _uiState.asStateFlow()

    private val _previewBitmap = MutableStateFlow<Bitmap?>(null)
    val previewBitmap: StateFlow<Bitmap?> = _previewBitmap.asStateFlow()

    private val undoStack = ArrayDeque<ScreenshotEditorSnapshot>()
    private val redoStack = ArrayDeque<ScreenshotEditorSnapshot>()
    private var ocrJob: Job? = null
    private var renderJob: Job? = null
    private var autoSaveJob: Job? = null
    private var cachedSourcePageId: String? = null
    private var cachedSourceBitmap: Bitmap? = null

    init {
        viewModelScope.launch {
            val hasDraft = ScreenshotDraftStorage.hasSavedDraftSync(getApplication())
            _uiState.update { it.copy(hasDraftToResume = hasDraft) }
        }
    }

    fun loadFromUris(
        uris: List<Uri>,
        sourceWasProtectedPdf: Boolean = false,
        autoRunOcr: Boolean = true
    ) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyMessage = "Loading screenshots...") }
            val loaded = withContext(Dispatchers.IO) {
                uris.mapIndexedNotNull { idx, uri ->
                    copyUriToWorkingPage(uri, idx, sourceWasProtectedPdf)
                }
            }
            if (loaded.isEmpty()) {
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        busyMessage = "",
                        statusNotice = "Could not load selected image."
                    )
                }
                return@launch
            }
            undoStack.clear()
            redoStack.clear()
            _uiState.update {
                it.copy(
                    pages = loaded,
                    activePageIndex = 0,
                    selectedBlockIds = emptySet(),
                    selectedLayerIds = emptySet(),
                    editingBlockId = null,
                    editingLayerId = null,
                    isBusy = false,
                    busyMessage = "",
                    isDirty = false,
                    canUndo = false,
                    canRedo = false,
                    hasDraftToResume = false
                )
            }
            refreshPreview(scheduleDraftSave = true)
            if (autoRunOcr) {
                runOcrOnActivePage()
            }
        }
    }

    fun appendUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyMessage = "Adding screenshots...") }
            val startIdx = _uiState.value.pages.size
            val added = withContext(Dispatchers.IO) {
                uris.mapIndexedNotNull { idx, uri ->
                    copyUriToWorkingPage(uri, startIdx + idx, false)
                }
            }
            if (added.isNotEmpty()) {
                pushUndoSnapshot()
                _uiState.update { s ->
                    val merged = s.pages + added
                    s.copy(
                        pages = merged,
                        activePageIndex = merged.lastIndex,
                        selectedBlockIds = emptySet(),
                        selectedLayerIds = emptySet(),
                        editingBlockId = null,
                        editingLayerId = null,
                        isBusy = false,
                        busyMessage = "",
                        isDirty = true
                    )
                }
                refreshPreview(scheduleDraftSave = true)
                runOcrOnActivePage()
            } else {
                _uiState.update { it.copy(isBusy = false, busyMessage = "") }
            }
        }
    }

    fun pasteFromClipboard(): Boolean {
        val ctx = getApplication<Application>()
        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = cm.primaryClip ?: return false
        for (i in 0 until clip.itemCount) {
            val item = clip.getItemAt(i)
            val uri = item.uri
            if (uri != null) {
                val type = runCatching { ctx.contentResolver.getType(uri) }.getOrNull().orEmpty()
                if (type.startsWith("image/") || uri.toString().contains("image", ignoreCase = true)) {
                    loadFromUris(listOf(uri))
                    return true
                }
            }
        }
        return false
    }

    fun resumeDraft() {
        viewModelScope.launch {
            val draft = ScreenshotDraftStorage.loadDraft(getApplication()) ?: return@launch
            val existingPages = draft.pages.filter { File(it.sourceFilePath).exists() }
            if (existingPages.isEmpty()) {
                ScreenshotDraftStorage.clearDraft(getApplication())
                _uiState.update { it.copy(hasDraftToResume = false) }
                return@launch
            }
            undoStack.clear()
            redoStack.clear()
            _uiState.update {
                it.copy(
                    pages = existingPages,
                    activePageIndex = draft.activePageIndex.coerceIn(0, existingPages.lastIndex),
                    hasDraftToResume = false,
                    isDirty = true,
                    canUndo = false,
                    canRedo = false
                )
            }
            refreshPreview(scheduleDraftSave = false)
        }
    }

    fun discardDraft() {
        viewModelScope.launch {
            ScreenshotDraftStorage.clearDraft(getApplication())
            _uiState.update { it.copy(hasDraftToResume = false) }
        }
    }

    fun clearSessionAndDraft() {
        ocrJob?.cancel()
        renderJob?.cancel()
        autoSaveJob?.cancel()
        undoStack.clear()
        redoStack.clear()
        cachedSourceBitmap?.recycle()
        cachedSourceBitmap = null
        cachedSourcePageId = null
        _previewBitmap.value = null
        viewModelScope.launch {
            ScreenshotDraftStorage.clearDraft(getApplication())
        }
        _uiState.value = ScreenshotEditorUiState(hasDraftToResume = false)
    }

    fun loadRecentScreenshots() {
        viewModelScope.launch {
            _uiState.update { it.copy(recentScreenshotsLoading = true) }
            val list = recentRepo.loadRecentScreenshots(limit = 12)
            _uiState.update { it.copy(recentScreenshots = list, recentScreenshotsLoading = false) }
        }
    }

    fun switchPage(index: Int) {
        val pages = _uiState.value.pages
        if (index !in pages.indices || index == _uiState.value.activePageIndex) return
        ocrJob?.cancel()
        _uiState.update {
            it.copy(
                activePageIndex = index,
                selectedBlockIds = emptySet(),
                selectedLayerIds = emptySet(),
                editingBlockId = null,
                editingLayerId = null,
                highlightedBlockIdsFromExtract = emptySet(),
                isProcessingOcr = false
            )
        }
        refreshPreview(scheduleDraftSave = true)
    }

    fun movePage(fromIndex: Int, toIndex: Int) {
        val pages = _uiState.value.pages.toMutableList()
        if (fromIndex !in pages.indices || toIndex !in pages.indices || fromIndex == toIndex) return
        pushUndoSnapshot()
        val item = pages.removeAt(fromIndex)
        pages.add(toIndex, item)
        _uiState.update {
            it.copy(
                pages = pages,
                activePageIndex = toIndex,
                isDirty = true
            )
        }
        refreshPreview(scheduleDraftSave = true)
    }

    fun removePage(index: Int) {
        val pages = _uiState.value.pages.toMutableList()
        if (index !in pages.indices || pages.size <= 1) return
        pushUndoSnapshot()
        pages.removeAt(index)
        val nextIdx = index.coerceAtMost(pages.lastIndex)
        _uiState.update {
            it.copy(
                pages = pages,
                activePageIndex = nextIdx,
                selectedBlockIds = emptySet(),
                selectedLayerIds = emptySet(),
                editingBlockId = null,
                editingLayerId = null,
                isDirty = true
            )
        }
        refreshPreview(scheduleDraftSave = true)
    }

    fun setOcrLanguage(language: ScreenshotScriptLanguage, runImmediately: Boolean = true) {
        updateActivePage(pushUndo = false) { it.copy(ocrLanguage = language) }
        if (runImmediately) {
            runOcrOnActivePage()
        }
    }

    fun cancelOcr() {
        ocrJob?.cancel()
        _uiState.update { it.copy(isProcessingOcr = false, ocrProgress = 0f) }
    }

    fun runOcrOnActivePage() {
        val page = _uiState.value.activePage ?: return
        ocrJob?.cancel()
        ocrJob = viewModelScope.launch {
            _uiState.update {
                it.copy(isProcessingOcr = true, ocrProgress = 0.08f, ocrNote = null)
            }
            try {
                val src = loadOrReuseSourceBitmap(page)
                val out = ocrEngine.detectTextAndLayout(
                    bitmap = src,
                    language = page.ocrLanguage,
                    onProgress = { progress, partial ->
                        updateActivePage(pushUndo = false) { cur ->
                            if (cur.id != page.id) cur
                            else cur.copy(detectedBlocks = preserveReplacementLinks(partial, cur))
                        }
                        _uiState.update { it.copy(ocrProgress = progress) }
                    }
                )
                updateActivePage(pushUndo = false) { cur ->
                    if (cur.id != page.id) cur
                    else cur.copy(
                        detectedBlocks = preserveReplacementLinks(out.blocks, cur),
                        extractedParagraphs = out.paragraphs,
                        detectedTables = out.tables
                    )
                }
                _uiState.update {
                    it.copy(
                        isProcessingOcr = false,
                        ocrProgress = 1f,
                        ocrNote = out.note
                    )
                }
                scheduleDraftSave()
            } catch (_: CancellationException) {
                _uiState.update { it.copy(isProcessingOcr = false, ocrProgress = 0f) }
            } catch (_: Exception) {
                _uiState.update {
                    it.copy(
                        isProcessingOcr = false,
                        ocrProgress = 0f,
                        statusNotice = "Text detection could not read this image."
                    )
                }
            }
        }
    }

    private fun preserveReplacementLinks(
        freshBlocks: List<DetectedTextBlock>,
        page: ScreenshotPageState
    ): List<DetectedTextBlock> {
        val byOriginalRect = page.layers.filterIsInstance<ReplacedTextLayer>()
        return freshBlocks.map { blk ->
            val match = byOriginalRect.firstOrNull { rep ->
                val cx = blk.centerX
                val cy = blk.centerY
                cx in (rep.inpaintLeftPx - 14f)..(rep.inpaintRightPx + 14f) &&
                    cy in (rep.inpaintTopPx - 14f)..(rep.inpaintBottomPx + 14f)
            }
            if (match != null) {
                blk.copy(replacementLayerId = match.id)
            } else if (blk.id in page.deletedBlockIds) {
                blk.copy(isDeleted = true)
            } else {
                blk
            }
        }
    }

    fun selectTool(tool: ScreenshotToolbarTool) {
        _uiState.update { s ->
            s.copy(
                activeTool = tool,
                editingBlockId = if (tool == ScreenshotToolbarTool.SELECT || tool == ScreenshotToolbarTool.TEXT_BOXES) s.editingBlockId else null,
                editingLayerId = if (tool == ScreenshotToolbarTool.SELECT || tool == ScreenshotToolbarTool.ADD_TEXT) s.editingLayerId else null
            )
        }
    }

    fun toggleShowTextBoxes() {
        _uiState.update { it.copy(showTextBoxes = !it.showTextBoxes) }
    }

    fun toggleMultiSelectMode() {
        _uiState.update { it.copy(multiSelectMode = !it.multiSelectMode) }
    }

    fun dismissPlainBgHint() {
        _uiState.update { it.copy(plainBgHintDismissed = true) }
    }

    fun beginEditDetectedBlock(blockId: String) {
        val page = _uiState.value.activePage ?: return
        val block = page.detectedBlocks.firstOrNull { it.id == blockId } ?: return
        val existingRep = page.layers.filterIsInstance<ReplacedTextLayer>()
            .firstOrNull { it.blockId == blockId || it.id == block.replacementLayerId }
        _uiState.update {
            it.copy(
                editingBlockId = blockId,
                editingLayerId = existingRep?.id,
                inlineEditText = existingRep?.text ?: block.originalText,
                selectedBlockIds = setOf(blockId),
                selectedLayerIds = existingRep?.let { l -> setOf(l.id) } ?: emptySet()
            )
        }
    }

    fun beginEditTextLayer(layerId: String) {
        val page = _uiState.value.activePage ?: return
        val layer = page.layers.firstOrNull { it.id == layerId } ?: return
        val txt = when (layer) {
            is ReplacedTextLayer -> layer.text
            is AddedTextLayer -> layer.text
            is ShapeLayer -> layer.calloutText
            else -> return
        }
        _uiState.update {
            it.copy(
                editingLayerId = layerId,
                editingBlockId = (layer as? ReplacedTextLayer)?.blockId,
                inlineEditText = txt,
                selectedLayerIds = setOf(layerId)
            )
        }
    }

    fun updateInlineEditText(value: String) {
        _uiState.update { it.copy(inlineEditText = value) }
    }

    fun cancelInlineEdit() {
        _uiState.update { it.copy(editingBlockId = null, editingLayerId = null, inlineEditText = "") }
    }

    fun confirmInlineEdit() {
        val state = _uiState.value
        val page = state.activePage ?: return
        val text = state.inlineEditText
        val blkId = state.editingBlockId
        val layerId = state.editingLayerId

        if (blkId != null) {
            replaceDetectedBlock(blkId, text)
            _uiState.update { it.copy(editingBlockId = null, editingLayerId = null, inlineEditText = "") }
            return
        }
        if (layerId != null) {
            val target = page.layers.firstOrNull { it.id == layerId } ?: return
            pushUndoSnapshot()
            updateActivePage(pushUndo = false) { cur ->
                cur.copy(
                    layers = cur.layers.map { l ->
                        when {
                            l.id != layerId -> l
                            l is AddedTextLayer -> l.copy(text = text, name = text.take(24).ifBlank { "Text" })
                            l is ReplacedTextLayer -> l.copy(text = text, name = text.take(24).ifBlank { "Edited text" })
                            l is ShapeLayer -> l.copy(calloutText = text)
                            else -> l
                        }
                    }
                )
            }
            _uiState.update { it.copy(editingLayerId = null, editingBlockId = null, inlineEditText = "", isDirty = true) }
            refreshPreview(scheduleDraftSave = true)
        }
    }

    fun replaceDetectedBlock(blockId: String, newText: String) {
        val page = _uiState.value.activePage ?: return
        val block = page.detectedBlocks.firstOrNull { it.id == blockId } ?: return
        val existingRep = page.layers.filterIsInstance<ReplacedTextLayer>()
            .firstOrNull { it.blockId == blockId || it.id == block.replacementLayerId }

        pushUndoSnapshot()
        val nextZ = (page.layers.maxOfOrNull { it.zIndex } ?: 0) + 1
        val repLayer = if (existingRep != null) {
            existingRep.copy(
                text = newText,
                name = newText.take(24).ifBlank { "Edited text" }
            )
        } else {
            ReplacedTextLayer(
                name = newText.take(24).ifBlank { "Edited text" },
                zIndex = nextZ,
                blockId = block.id,
                originalText = block.originalText,
                text = newText,
                xPx = block.left,
                yPx = block.top,
                widthPx = max(block.width + 18f, 80f),
                heightPx = max(block.height + 6f, 24f),
                rotationDeg = block.angleDeg,
                fontId = block.estimatedFontId,
                fontSizePx = block.estimatedFontSizePx,
                textColorArgb = block.estimatedTextColorArgb,
                bold = block.estimatedBold,
                italic = block.estimatedItalic,
                align = block.estimatedAlign,
                inpaintSample = block.inpaintSample,
                inpaintLeftPx = block.left,
                inpaintTopPx = block.top,
                inpaintRightPx = block.right,
                inpaintBottomPx = block.bottom
            )
        }

        updateActivePage(pushUndo = false) { cur ->
            val updatedLayers = if (existingRep != null) {
                cur.layers.map { if (it.id == existingRep.id) repLayer else it }
            } else {
                cur.layers + repLayer
            }
            val updatedBlocks = cur.detectedBlocks.map {
                if (it.id == blockId) it.copy(replacementLayerId = repLayer.id, isDeleted = false) else it
            }
            cur.copy(
                layers = updatedLayers,
                detectedBlocks = updatedBlocks,
                deletedBlockIds = cur.deletedBlockIds - blockId
            )
        }
        _uiState.update {
            it.copy(
                selectedLayerIds = setOf(repLayer.id),
                selectedBlockIds = setOf(blockId),
                isDirty = true
            )
        }
        refreshPreview(scheduleDraftSave = true)
    }

    fun deleteDetectedBlock(blockId: String) {
        val page = _uiState.value.activePage ?: return
        val block = page.detectedBlocks.firstOrNull { it.id == blockId } ?: return
        pushUndoSnapshot()
        updateActivePage(pushUndo = false) { cur ->
            val removedRepIds = cur.layers
                .filterIsInstance<ReplacedTextLayer>()
                .filter { it.blockId == blockId }
                .map { it.id }
                .toSet()
            cur.copy(
                detectedBlocks = cur.detectedBlocks.map {
                    if (it.id == blockId) it.copy(isDeleted = true, replacementLayerId = null) else it
                },
                deletedBlockIds = cur.deletedBlockIds + blockId,
                deletedBlockSamples = cur.deletedBlockSamples + (blockId to block.inpaintSample),
                layers = cur.layers.filterNot { it.id in removedRepIds }
            )
        }
        _uiState.update {
            it.copy(
                editingBlockId = if (it.editingBlockId == blockId) null else it.editingBlockId,
                selectedBlockIds = it.selectedBlockIds - blockId,
                isDirty = true
            )
        }
        refreshPreview(scheduleDraftSave = true)
    }

    fun duplicateDetectedBlock(blockId: String) {
        val page = _uiState.value.activePage ?: return
        val block = page.detectedBlocks.firstOrNull { it.id == blockId } ?: return
        val existingRep = page.layers.filterIsInstance<ReplacedTextLayer>()
            .firstOrNull { it.blockId == blockId }
        pushUndoSnapshot()
        val nextZ = (page.layers.maxOfOrNull { it.zIndex } ?: 0) + 1
        val dup = AddedTextLayer(
            name = (existingRep?.text ?: block.originalText).take(20),
            zIndex = nextZ,
            text = existingRep?.text ?: block.originalText,
            xPx = (existingRep?.xPx ?: block.left) + 28f,
            yPx = (existingRep?.yPx ?: block.top) + 34f,
            widthPx = existingRep?.widthPx ?: max(block.width + 18f, 90f),
            heightPx = existingRep?.heightPx ?: max(block.height + 6f, 28f),
            fontId = existingRep?.fontId ?: block.estimatedFontId,
            fontSizePx = existingRep?.fontSizePx ?: block.estimatedFontSizePx,
            textColorArgb = existingRep?.textColorArgb ?: block.estimatedTextColorArgb,
            bold = existingRep?.bold ?: block.estimatedBold,
            italic = existingRep?.italic ?: block.estimatedItalic,
            align = existingRep?.align ?: block.estimatedAlign
        )
        updateActivePage(pushUndo = false) { it.copy(layers = it.layers + dup) }
        _uiState.update { it.copy(selectedLayerIds = setOf(dup.id), isDirty = true) }
        refreshPreview(scheduleDraftSave = true)
    }

    fun addNewText(
        text: String = "Tap to edit",
        xPx: Float? = null,
        yPx: Float? = null
    ) {
        val page = _uiState.value.activePage ?: return
        pushUndoSnapshot()
        val w = page.sourceWidthPx.toFloat().coerceAtLeast(300f)
        val h = page.sourceHeightPx.toFloat().coerceAtLeast(300f)
        val boxW = (w * 0.56f).coerceIn(180f, 640f)
        val boxH = (h * 0.08f).coerceIn(56f, 180f)
        val cx = xPx ?: (w * 0.5f - boxW * 0.5f)
        val cy = yPx ?: (h * 0.44f - boxH * 0.5f)
        val nextZ = (page.layers.maxOfOrNull { it.zIndex } ?: 0) + 1
        val layer = AddedTextLayer(
            name = text.take(24).ifBlank { "Text" },
            zIndex = nextZ,
            text = text,
            xPx = cx.coerceIn(8f, (w - boxW).coerceAtLeast(8f)),
            yPx = cy.coerceIn(8f, (h - boxH).coerceAtLeast(8f)),
            widthPx = boxW,
            heightPx = boxH,
            fontSizePx = (h * 0.026f).coerceIn(24f, 64f),
            textColorArgb = 0xFF1F1A17L,
            backgroundFillArgb = 0xE6FFFFFFL
        )
        updateActivePage(pushUndo = false) { it.copy(layers = it.layers + layer) }
        _uiState.update {
            it.copy(
                selectedLayerIds = setOf(layer.id),
                editingLayerId = layer.id,
                editingBlockId = null,
                inlineEditText = layer.text,
                isDirty = true
            )
        }
        refreshPreview(scheduleDraftSave = true)
    }

    fun addHighlight(left: Float, top: Float, right: Float, bottom: Float) {
        val page = _uiState.value.activePage ?: return
        pushUndoSnapshot()
        val nextZ = (page.layers.maxOfOrNull { it.zIndex } ?: 0) + 1
        val layer = HighlightLayer(
            zIndex = nextZ,
            leftPx = min(left, right),
            topPx = min(top, bottom),
            rightPx = max(left, right),
            bottomPx = max(top, bottom),
            colorArgb = _uiState.value.highlightColorArgb
        )
        updateActivePage(pushUndo = false) { it.copy(layers = it.layers + layer) }
        _uiState.update { it.copy(selectedLayerIds = setOf(layer.id), isDirty = true) }
        refreshPreview(scheduleDraftSave = true)
    }

    fun addFreehandStroke(points: List<StrokePoint>) {
        if (points.size < 2) return
        val page = _uiState.value.activePage ?: return
        pushUndoSnapshot()
        val state = _uiState.value
        val nextZ = (page.layers.maxOfOrNull { it.zIndex } ?: 0) + 1
        val layer = FreehandStrokeLayer(
            name = if (state.drawStyle == ScreenshotStrokeStyle.MARKER) "Marker" else "Pen",
            zIndex = nextZ,
            style = state.drawStyle,
            colorArgb = state.drawColorArgb,
            strokeWidthPx = state.drawStrokeWidthPx,
            points = points
        )
        updateActivePage(pushUndo = false) { it.copy(layers = it.layers + layer) }
        _uiState.update { it.copy(selectedLayerIds = setOf(layer.id), isDirty = true) }
        refreshPreview(scheduleDraftSave = true)
    }

    fun addShape(
        shapeType: ScreenshotMarkupShapeType,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        calloutText: String = if (shapeType == ScreenshotMarkupShapeType.CALLOUT) "Note" else ""
    ) {
        val page = _uiState.value.activePage ?: return
        pushUndoSnapshot()
        val state = _uiState.value
        val nextZ = (page.layers.maxOfOrNull { it.zIndex } ?: 0) + 1
        val keepDirectional = shapeType == ScreenshotMarkupShapeType.ARROW || shapeType == ScreenshotMarkupShapeType.LINE
        val layer = ShapeLayer(
            name = shapeType.label,
            zIndex = nextZ,
            shapeType = shapeType,
            leftPx = if (keepDirectional) left else min(left, right),
            topPx = if (keepDirectional) top else min(top, bottom),
            rightPx = if (keepDirectional) right else max(left, right),
            bottomPx = if (keepDirectional) bottom else max(top, bottom),
            strokeColorArgb = state.drawColorArgb,
            fillColorArgb = state.shapeFillColorArgb,
            strokeWidthPx = max(4f, state.drawStrokeWidthPx * 0.8f),
            calloutText = calloutText
        )
        updateActivePage(pushUndo = false) { it.copy(layers = it.layers + layer) }
        _uiState.update { it.copy(selectedLayerIds = setOf(layer.id), isDirty = true) }
        refreshPreview(scheduleDraftSave = true)
    }

    fun addNumberStep(centerX: Float, centerY: Float) {
        val page = _uiState.value.activePage ?: return
        pushUndoSnapshot()
        val existingMax = page.layers.filterIsInstance<NumberStepLayer>().maxOfOrNull { it.number } ?: 0
        val nextNum = existingMax + 1
        val nextZ = (page.layers.maxOfOrNull { it.zIndex } ?: 0) + 1
        val radius = (min(page.sourceWidthPx, page.sourceHeightPx) * 0.028f).coerceIn(20f, 48f)
        val layer = NumberStepLayer(
            name = "Step $nextNum",
            zIndex = nextZ,
            number = nextNum,
            centerXPx = centerX,
            centerYPx = centerY,
            radiusPx = radius,
            badgeColorArgb = _uiState.value.drawColorArgb
        )
        updateActivePage(pushUndo = false) { it.copy(layers = it.layers + layer) }
        _uiState.update { it.copy(selectedLayerIds = setOf(layer.id), isDirty = true) }
        refreshPreview(scheduleDraftSave = true)
    }

    fun addSticker(emoji: String, centerX: Float, centerY: Float) {
        val page = _uiState.value.activePage ?: return
        pushUndoSnapshot()
        val nextZ = (page.layers.maxOfOrNull { it.zIndex } ?: 0) + 1
        val sizePx = (min(page.sourceWidthPx, page.sourceHeightPx) * 0.07f).coerceIn(52f, 140f)
        val layer = StickerLayer(
            name = "Sticker $emoji",
            zIndex = nextZ,
            emoji = emoji,
            centerXPx = centerX,
            centerYPx = centerY,
            sizePx = sizePx
        )
        updateActivePage(pushUndo = false) { it.copy(layers = it.layers + layer) }
        _uiState.update { it.copy(selectedLayerIds = setOf(layer.id), isDirty = true) }
        refreshPreview(scheduleDraftSave = true)
    }

    fun addBlurRedact(left: Float, top: Float, right: Float, bottom: Float, mode: ScreenshotRedactMode = _uiState.value.redactMode) {
        val page = _uiState.value.activePage ?: return
        pushUndoSnapshot()
        val nextZ = (page.layers.maxOfOrNull { it.zIndex } ?: 0) + 1
        val layer = BlurRedactLayer(
            name = "${mode.label} mask",
            zIndex = nextZ,
            mode = mode,
            leftPx = min(left, right),
            topPx = min(top, bottom),
            rightPx = max(left, right),
            bottomPx = max(top, bottom)
        )
        updateActivePage(pushUndo = false) { it.copy(layers = it.layers + layer) }
        _uiState.update { it.copy(selectedLayerIds = setOf(layer.id), isDirty = true) }
        refreshPreview(scheduleDraftSave = true)
    }

    fun addSpotlight(left: Float, top: Float, right: Float, bottom: Float) {
        val page = _uiState.value.activePage ?: return
        pushUndoSnapshot()
        val nextZ = (page.layers.maxOfOrNull { it.zIndex } ?: 0) + 1
        val layer = SpotlightLayer(
            zIndex = nextZ,
            leftPx = min(left, right),
            topPx = min(top, bottom),
            rightPx = max(left, right),
            bottomPx = max(top, bottom)
        )
        updateActivePage(pushUndo = false) { it.copy(layers = it.layers + layer) }
        _uiState.update { it.copy(selectedLayerIds = setOf(layer.id), isDirty = true) }
        refreshPreview(scheduleDraftSave = true)
    }

    fun addMagnifier(sourceX: Float, sourceY: Float) {
        val page = _uiState.value.activePage ?: return
        pushUndoSnapshot()
        val nextZ = (page.layers.maxOfOrNull { it.zIndex } ?: 0) + 1
        val rad = (min(page.sourceWidthPx, page.sourceHeightPx) * 0.10f).coerceIn(64f, 180f)
        val dispY = if (sourceY > rad * 2.4f) sourceY - rad * 1.4f else sourceY + rad * 1.4f
        val layer = MagnifierLayer(
            zIndex = nextZ,
            sourceCenterXPx = sourceX,
            sourceCenterYPx = sourceY,
            displayCenterXPx = sourceX.coerceIn(rad, page.sourceWidthPx - rad),
            displayCenterYPx = dispY.coerceIn(rad, page.sourceHeightPx - rad),
            radiusPx = rad
        )
        updateActivePage(pushUndo = false) { it.copy(layers = it.layers + layer) }
        _uiState.update { it.copy(selectedLayerIds = setOf(layer.id), isDirty = true) }
        refreshPreview(scheduleDraftSave = true)
    }

    fun updateTextLayerStyling(
        layerId: String,
        fontId: String? = null,
        fontSizeDelta: Float? = null,
        textColorArgb: Long? = null,
        toggleBold: Boolean = false,
        toggleItalic: Boolean = false,
        toggleUnderline: Boolean = false,
        highlightColorArgb: Long? = null,
        clearHighlight: Boolean = false,
        backgroundFillArgb: Long? = null,
        clearBackgroundFill: Boolean = false,
        align: ScreenshotTextAlign? = null,
        opacity: Float? = null,
        rotationDeg: Float? = null
    ) {
        pushUndoSnapshot()
        updateActivePage(pushUndo = false) { page ->
            page.copy(
                layers = page.layers.map { l ->
                    when {
                        l.id != layerId -> l
                        l is ReplacedTextLayer -> l.copy(
                            fontId = fontId ?: l.fontId,
                            fontSizePx = if (fontSizeDelta != null) (l.fontSizePx + fontSizeDelta).coerceIn(12f, 220f) else l.fontSizePx,
                            textColorArgb = textColorArgb ?: l.textColorArgb,
                            bold = if (toggleBold) !l.bold else l.bold,
                            italic = if (toggleItalic) !l.italic else l.italic,
                            underline = if (toggleUnderline) !l.underline else l.underline,
                            highlightColorArgb = if (clearHighlight) null else (highlightColorArgb ?: l.highlightColorArgb),
                            backgroundFillArgb = if (clearBackgroundFill) null else (backgroundFillArgb ?: l.backgroundFillArgb),
                            align = align ?: l.align,
                            opacity = opacity?.coerceIn(0.15f, 1f) ?: l.opacity,
                            rotationDeg = rotationDeg ?: l.rotationDeg
                        )
                        l is AddedTextLayer -> l.copy(
                            fontId = fontId ?: l.fontId,
                            fontSizePx = if (fontSizeDelta != null) (l.fontSizePx + fontSizeDelta).coerceIn(12f, 220f) else l.fontSizePx,
                            textColorArgb = textColorArgb ?: l.textColorArgb,
                            bold = if (toggleBold) !l.bold else l.bold,
                            italic = if (toggleItalic) !l.italic else l.italic,
                            underline = if (toggleUnderline) !l.underline else l.underline,
                            highlightColorArgb = if (clearHighlight) null else (highlightColorArgb ?: l.highlightColorArgb),
                            backgroundFillArgb = if (clearBackgroundFill) null else (backgroundFillArgb ?: l.backgroundFillArgb),
                            align = align ?: l.align,
                            opacity = opacity?.coerceIn(0.15f, 1f) ?: l.opacity,
                            rotationDeg = rotationDeg ?: l.rotationDeg
                        )
                        else -> l
                    }
                }
            )
        }
        _uiState.update { it.copy(isDirty = true) }
        refreshPreview(scheduleDraftSave = true)
    }

    fun moveSelectedLayer(layerId: String, dxPx: Float, dyPx: Float, pushUndo: Boolean) {
        val page = _uiState.value.activePage ?: return
        val target = page.layers.firstOrNull { it.id == layerId } ?: return
        if (target.isLocked) return
        if (pushUndo) pushUndoSnapshot()

        val groupIds = if (target.groupId != null) {
            page.layers.filter { it.groupId == target.groupId && !it.isLocked }.map { it.id }.toSet()
        } else {
            setOf(layerId)
        }
        updateActivePage(pushUndo = false) { cur ->
            cur.copy(
                layers = cur.layers.map { l ->
                    if (l.id !in groupIds) l else shiftLayer(l, dxPx, dyPx)
                }
            )
        }
        _uiState.update { it.copy(isDirty = true) }
        refreshPreview(scheduleDraftSave = true)
    }

    private fun shiftLayer(l: ScreenshotLayer, dx: Float, dy: Float): ScreenshotLayer = when (l) {
        is ReplacedTextLayer -> l.copy(xPx = l.xPx + dx, yPx = l.yPx + dy)
        is AddedTextLayer -> l.copy(xPx = l.xPx + dx, yPx = l.yPx + dy)
        is ShapeLayer -> l.copy(leftPx = l.leftPx + dx, topPx = l.topPx + dy, rightPx = l.rightPx + dx, bottomPx = l.bottomPx + dy)
        is NumberStepLayer -> l.copy(centerXPx = l.centerXPx + dx, centerYPx = l.centerYPx + dy)
        is StickerLayer -> l.copy(centerXPx = l.centerXPx + dx, centerYPx = l.centerYPx + dy)
        is HighlightLayer -> l.copy(leftPx = l.leftPx + dx, topPx = l.topPx + dy, rightPx = l.rightPx + dx, bottomPx = l.bottomPx + dy)
        is FreehandStrokeLayer -> l.copy(points = l.points.map { StrokePoint(it.x + dx, it.y + dy) })
        is BlurRedactLayer -> l.copy(leftPx = l.leftPx + dx, topPx = l.topPx + dy, rightPx = l.rightPx + dx, bottomPx = l.bottomPx + dy)
        is SpotlightLayer -> l.copy(leftPx = l.leftPx + dx, topPx = l.topPx + dy, rightPx = l.rightPx + dx, bottomPx = l.bottomPx + dy)
        is MagnifierLayer -> l.copy(
            sourceCenterXPx = l.sourceCenterXPx + dx,
            sourceCenterYPx = l.sourceCenterYPx + dy,
            displayCenterXPx = l.displayCenterXPx + dx,
            displayCenterYPx = l.displayCenterYPx + dy
        )
    }

    fun selectBlockOrLayerAt(xPx: Float, yPx: Float): Boolean {
        val page = _uiState.value.activePage ?: return false
        val hitLayer = page.layers.sortedByDescending { it.zIndex }.firstOrNull { l ->
            l.isVisible && layerContainsPoint(l, xPx, yPx)
        }
        if (hitLayer != null) {
            _uiState.update { s ->
                val nextLayers = if (s.multiSelectMode) {
                    if (hitLayer.id in s.selectedLayerIds) s.selectedLayerIds - hitLayer.id else s.selectedLayerIds + hitLayer.id
                } else {
                    setOf(hitLayer.id)
                }
                s.copy(selectedLayerIds = nextLayers)
            }
            return true
        }
        val hitBlock = page.detectedBlocks.firstOrNull { b ->
            !b.isDeleted && xPx in (b.left - 12f)..(b.right + 12f) && yPx in (b.top - 12f)..(b.bottom + 12f)
        }
        if (hitBlock != null) {
            if (_uiState.value.multiSelectMode) {
                _uiState.update { s ->
                    val next = if (hitBlock.id in s.selectedBlockIds) s.selectedBlockIds - hitBlock.id else s.selectedBlockIds + hitBlock.id
                    s.copy(selectedBlockIds = next)
                }
            } else {
                beginEditDetectedBlock(hitBlock.id)
            }
            return true
        }
        _uiState.update { it.copy(selectedBlockIds = emptySet(), selectedLayerIds = emptySet()) }
        return false
    }

    fun lassoSelect(left: Float, top: Float, right: Float, bottom: Float) {
        val page = _uiState.value.activePage ?: return
        val l = min(left, right)
        val r = max(left, right)
        val t = min(top, bottom)
        val b = max(top, bottom)
        val blkIds = page.detectedBlocks
            .filter { !it.isDeleted && it.right >= l && it.left <= r && it.bottom >= t && it.top <= b }
            .map { it.id }
            .toSet()
        _uiState.update { it.copy(selectedBlockIds = blkIds) }
    }

    fun selectAllTextBlocks() {
        val page = _uiState.value.activePage ?: return
        val ids = page.detectedBlocks.filter { !it.isDeleted }.map { it.id }.toSet()
        _uiState.update { it.copy(selectedBlockIds = ids) }
    }

    fun deleteSelectedItems() {
        val state = _uiState.value
        val page = state.activePage ?: return
        if (state.selectedLayerIds.isEmpty() && state.selectedBlockIds.isEmpty()) return
        pushUndoSnapshot()
        updateActivePage(pushUndo = false) { cur ->
            val remBlocks = cur.detectedBlocks.filter { it.id in state.selectedBlockIds }
            val extraSamples = remBlocks.associate { it.id to it.inpaintSample }
            cur.copy(
                layers = cur.layers.filterNot { it.id in state.selectedLayerIds && !it.isLocked },
                detectedBlocks = cur.detectedBlocks.map {
                    if (it.id in state.selectedBlockIds) it.copy(isDeleted = true, replacementLayerId = null) else it
                },
                deletedBlockIds = cur.deletedBlockIds + state.selectedBlockIds,
                deletedBlockSamples = cur.deletedBlockSamples + extraSamples
            )
        }
        _uiState.update {
            it.copy(
                selectedLayerIds = emptySet(),
                selectedBlockIds = emptySet(),
                editingBlockId = null,
                editingLayerId = null,
                isDirty = true
            )
        }
        refreshPreview(scheduleDraftSave = true)
    }

    fun eraseAt(xPx: Float, yPx: Float): Boolean {
        val page = _uiState.value.activePage ?: return false
        val hit = page.layers.sortedByDescending { it.zIndex }.firstOrNull { l ->
            !l.isLocked && layerContainsPoint(l, xPx, yPx)
        } ?: return false
        pushUndoSnapshot()
        updateActivePage(pushUndo = false) { cur ->
            cur.copy(layers = cur.layers.filterNot { it.id == hit.id })
        }
        _uiState.update { it.copy(selectedLayerIds = it.selectedLayerIds - hit.id, isDirty = true) }
        refreshPreview(scheduleDraftSave = true)
        return true
    }

    fun toggleFindReplaceVisible() {
        _uiState.update { it.copy(findReplaceVisible = !it.findReplaceVisible) }
        recomputeFindMatches()
    }

    fun updateFindReplace(
        findQuery: String = _uiState.value.findQuery,
        replaceQuery: String = _uiState.value.replaceQuery,
        matchCase: Boolean = _uiState.value.matchCase,
        wholeWord: Boolean = _uiState.value.wholeWord
    ) {
        _uiState.update {
            it.copy(
                findQuery = findQuery,
                replaceQuery = replaceQuery,
                matchCase = matchCase,
                wholeWord = wholeWord
            )
        }
        recomputeFindMatches()
    }

    fun stepFindMatch(delta: Int) {
        val ids = _uiState.value.matchingBlockIds
        if (ids.isEmpty()) return
        val next = ((_uiState.value.currentMatchIndex + delta) % ids.size + ids.size) % ids.size
        _uiState.update {
            it.copy(currentMatchIndex = next, selectedBlockIds = setOf(ids[next]))
        }
    }

    private fun recomputeFindMatches() {
        val state = _uiState.value
        val page = state.activePage ?: return
        val matches = ocrEngine.findMatchingBlockIds(
            blocks = page.detectedBlocks.filter { !it.isDeleted },
            query = state.findQuery,
            matchCase = state.matchCase,
            wholeWord = state.wholeWord
        )
        _uiState.update {
            it.copy(
                matchingBlockIds = matches,
                currentMatchIndex = if (matches.isEmpty()) 0 else it.currentMatchIndex.coerceIn(0, matches.lastIndex)
            )
        }
    }

    fun replaceCurrentFindMatch() {
        val state = _uiState.value
        val page = state.activePage ?: return
        val targetId = state.matchingBlockIds.getOrNull(state.currentMatchIndex) ?: return
        val blk = page.detectedBlocks.firstOrNull { it.id == targetId } ?: return
        val existingText = page.layers.filterIsInstance<ReplacedTextLayer>()
            .firstOrNull { it.blockId == blk.id }?.text ?: blk.originalText
        val replaced = ocrEngine.replaceTextInString(
            input = existingText,
            find = state.findQuery,
            replacement = state.replaceQuery,
            matchCase = state.matchCase,
            wholeWord = state.wholeWord
        )
        replaceDetectedBlock(blk.id, replaced)
        recomputeFindMatches()
    }

    fun replaceAllFindMatches() {
        val state = _uiState.value
        val page = state.activePage ?: return
        if (state.matchingBlockIds.isEmpty()) return
        pushUndoSnapshot()
        val matchSet = state.matchingBlockIds.toSet()
        var nextZ = (page.layers.maxOfOrNull { it.zIndex } ?: 0) + 1
        val currentLayers = page.layers.toMutableList()
        val updatedBlocks = page.detectedBlocks.map { blk ->
            if (blk.id !in matchSet) blk
            else {
                val existingRepIdx = currentLayers.indexOfFirst { it is ReplacedTextLayer && it.blockId == blk.id }
                val baseText = (currentLayers.getOrNull(existingRepIdx) as? ReplacedTextLayer)?.text ?: blk.originalText
                val newText = ocrEngine.replaceTextInString(
                    input = baseText,
                    find = state.findQuery,
                    replacement = state.replaceQuery,
                    matchCase = state.matchCase,
                    wholeWord = state.wholeWord
                )
                val rep = if (existingRepIdx >= 0) {
                    (currentLayers[existingRepIdx] as ReplacedTextLayer).copy(text = newText, name = newText.take(24))
                } else {
                    ReplacedTextLayer(
                        name = newText.take(24),
                        zIndex = nextZ++,
                        blockId = blk.id,
                        originalText = blk.originalText,
                        text = newText,
                        xPx = blk.left,
                        yPx = blk.top,
                        widthPx = max(blk.width + 18f, 80f),
                        heightPx = max(blk.height + 6f, 24f),
                        fontId = blk.estimatedFontId,
                        fontSizePx = blk.estimatedFontSizePx,
                        textColorArgb = blk.estimatedTextColorArgb,
                        bold = blk.estimatedBold,
                        italic = blk.estimatedItalic,
                        align = blk.estimatedAlign,
                        inpaintSample = blk.inpaintSample,
                        inpaintLeftPx = blk.left,
                        inpaintTopPx = blk.top,
                        inpaintRightPx = blk.right,
                        inpaintBottomPx = blk.bottom
                    )
                }
                if (existingRepIdx >= 0) currentLayers[existingRepIdx] = rep else currentLayers.add(rep)
                blk.copy(replacementLayerId = rep.id)
            }
        }
        updateActivePage(pushUndo = false) {
            it.copy(layers = currentLayers, detectedBlocks = updatedBlocks)
        }
        _uiState.update { it.copy(isDirty = true) }
        recomputeFindMatches()
        refreshPreview(scheduleDraftSave = true)
    }

    fun scanSensitiveInfo(): List<SensitiveMatch> {
        val page = _uiState.value.activePage ?: return emptyList()
        val found = ocrEngine.detectSensitiveMatches(page.detectedBlocks.filter { !it.isDeleted })
        _uiState.update { it.copy(sensitiveMatches = found) }
        return found
    }

    fun confirmAutoHideSensitive(matches: List<SensitiveMatch>, mode: ScreenshotRedactMode) {
        if (matches.isEmpty()) return
        val page = _uiState.value.activePage ?: return
        pushUndoSnapshot()
        var nextZ = (page.layers.maxOfOrNull { it.zIndex } ?: 0) + 1
        val newMasks = matches.map { m ->
            BlurRedactLayer(
                name = "Hide ${m.kind.label}",
                zIndex = nextZ++,
                mode = mode,
                leftPx = (m.leftPx - 6f).coerceAtLeast(0f),
                topPx = (m.topPx - 4f).coerceAtLeast(0f),
                rightPx = m.rightPx + 6f,
                bottomPx = m.bottomPx + 4f
            )
        }
        updateActivePage(pushUndo = false) { it.copy(layers = it.layers + newMasks) }
        _uiState.update { it.copy(sensitiveMatches = emptyList(), isDirty = true) }
        refreshPreview(scheduleDraftSave = true)
    }

    fun highlightBlocksFromExtract(blockIds: List<String>) {
        _uiState.update { it.copy(highlightedBlockIdsFromExtract = blockIds.toSet(), showTextBoxes = true) }
    }

    fun updateStyleToolSettings(
        drawColorArgb: Long? = null,
        drawStrokeWidthPx: Float? = null,
        drawStyle: ScreenshotStrokeStyle? = null,
        shapeType: ScreenshotMarkupShapeType? = null,
        shapeFillColorArgb: Long? = null,
        clearShapeFill: Boolean = false,
        redactMode: ScreenshotRedactMode? = null,
        highlightColorArgb: Long? = null,
        selectedStickerEmoji: String? = null
    ) {
        _uiState.update { s ->
            s.copy(
                drawColorArgb = drawColorArgb ?: s.drawColorArgb,
                drawStrokeWidthPx = drawStrokeWidthPx ?: s.drawStrokeWidthPx,
                drawStyle = drawStyle ?: s.drawStyle,
                shapeType = shapeType ?: s.shapeType,
                shapeFillColorArgb = if (clearShapeFill) null else (shapeFillColorArgb ?: s.shapeFillColorArgb),
                redactMode = redactMode ?: s.redactMode,
                highlightColorArgb = highlightColorArgb ?: s.highlightColorArgb,
                selectedStickerEmoji = selectedStickerEmoji ?: s.selectedStickerEmoji
            )
        }
    }

    fun updateCropSpec(transform: (ScreenshotCropRect) -> ScreenshotCropRect) {
        pushUndoSnapshot()
        updateActivePage(pushUndo = false) { it.copy(cropSpec = transform(it.cropSpec)) }
        _uiState.update { it.copy(isDirty = true) }
        refreshPreview(scheduleDraftSave = true)
    }

    fun updateFrameSpec(transform: (ScreenshotFrameSpec) -> ScreenshotFrameSpec) {
        pushUndoSnapshot()
        updateActivePage(pushUndo = false) { it.copy(frameSpec = transform(it.frameSpec)) }
        _uiState.update { it.copy(isDirty = true) }
        refreshPreview(scheduleDraftSave = true)
    }

    fun toggleLayerVisibility(layerId: String) {
        pushUndoSnapshot()
        updateActivePage(pushUndo = false) { page ->
            page.copy(layers = page.layers.map { if (it.id == layerId) it.withBase(isVisible = !it.isVisible) else it })
        }
        _uiState.update { it.copy(isDirty = true) }
        refreshPreview(scheduleDraftSave = true)
    }

    fun toggleLayerLock(layerId: String) {
        pushUndoSnapshot()
        updateActivePage(pushUndo = false) { page ->
            page.copy(layers = page.layers.map { if (it.id == layerId) it.withBase(isLocked = !it.isLocked) else it })
        }
        scheduleDraftSave()
    }

    fun deleteLayer(layerId: String) {
        pushUndoSnapshot()
        updateActivePage(pushUndo = false) { page ->
            page.copy(layers = page.layers.filterNot { it.id == layerId })
        }
        _uiState.update { it.copy(selectedLayerIds = it.selectedLayerIds - layerId, isDirty = true) }
        refreshPreview(scheduleDraftSave = true)
    }

    fun reorderLayer(layerId: String, moveUp: Boolean) {
        val page = _uiState.value.activePage ?: return
        val sorted = page.layers.sortedBy { it.zIndex }.toMutableList()
        val idx = sorted.indexOfFirst { it.id == layerId }
        if (idx < 0) return
        val swapIdx = if (moveUp) idx + 1 else idx - 1
        if (swapIdx !in sorted.indices) return
        pushUndoSnapshot()
        val tmp = sorted[idx]
        sorted[idx] = sorted[swapIdx]
        sorted[swapIdx] = tmp
        val reindexed = sorted.mapIndexed { i, l -> l.withBase(zIndex = i) }
        updateActivePage(pushUndo = false) { it.copy(layers = reindexed) }
        _uiState.update { it.copy(isDirty = true) }
        refreshPreview(scheduleDraftSave = true)
    }

    fun groupSelectedLayers() {
        val selected = _uiState.value.selectedLayerIds
        if (selected.size < 2) return
        pushUndoSnapshot()
        val gid = UUID.randomUUID().toString()
        updateActivePage(pushUndo = false) { page ->
            page.copy(layers = page.layers.map { if (it.id in selected) it.withBase(groupId = gid) else it })
        }
        scheduleDraftSave()
    }

    suspend fun detectAutoStitchOverlaps(vertical: Boolean): List<Int> {
        val pages = _uiState.value.pages
        if (pages.size < 2) return emptyList()
        return withContext(Dispatchers.Default) {
            val bmps = pages.map { perspectiveEngine.loadOrientedBitmap(File(it.sourceFilePath), 0, 1400) }
            try {
                (0 until bmps.lastIndex).map { i ->
                    stitchEngine.detectBestOverlap(bmps[i], bmps[i + 1], vertical).overlapPx
                }
            } finally {
                bmps.forEach { if (!it.isRecycled) it.recycle() }
            }
        }
    }

    fun applyStitch(vertical: Boolean, overlapsPx: List<Int>, onDone: () -> Unit = {}) {
        val pages = _uiState.value.pages
        if (pages.size < 2) return
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, busyMessage = "Stitching ${pages.size} screenshots...") }
            val resultPage = withContext(Dispatchers.IO) {
                val bmps = pages.map { page ->
                    val src = perspectiveEngine.loadOrientedBitmap(File(page.sourceFilePath), 0, 2400)
                    try {
                        renderEngine.renderCompositeBitmap(src, page, maxLongSide = 2400)
                    } finally {
                        if (!src.isRecycled) src.recycle()
                    }
                }
                val stitched = try {
                    stitchEngine.composeStitchedBitmap(bmps, overlapsPx, vertical = vertical)
                } finally {
                    bmps.forEach { if (!it.isRecycled) it.recycle() }
                }
                val dir = File(getApplication<Application>().filesDir, "screenshot_work").apply { mkdirs() }
                val file = File(dir, "stitched_${System.currentTimeMillis()}.png")
                FileOutputStream(file).use { fos ->
                    stitched.compress(Bitmap.CompressFormat.PNG, 100, fos)
                }
                val pageState = ScreenshotPageState(
                    sourceDisplayName = pages.first().sourceDisplayName,
                    sourceFilePath = file.absolutePath,
                    sourceWidthPx = stitched.width,
                    sourceHeightPx = stitched.height,
                    sourceWasProtectedPdf = pages.any { it.sourceWasProtectedPdf },
                    ocrLanguage = pages.first().ocrLanguage
                )
                stitched.recycle()
                pageState
            }
            pushUndoSnapshot()
            _uiState.update {
                it.copy(
                    pages = listOf(resultPage),
                    activePageIndex = 0,
                    selectedBlockIds = emptySet(),
                    selectedLayerIds = emptySet(),
                    editingBlockId = null,
                    editingLayerId = null,
                    isBusy = false,
                    busyMessage = "",
                    isDirty = true
                )
            }
            refreshPreview(scheduleDraftSave = true)
            onDone()
            runOcrOnActivePage()
        }
    }

    suspend fun exportPagesNow(
        options: ScreenshotExportOptions,
        baseName: String
    ): com.example.screenshot.engine.ExportedScreenshotArtifact {
        val pages = _uiState.value.pages
        val outDir = File(getApplication<Application>().cacheDir, "screenshot_export").apply { mkdirs() }
        return exportEngine.exportPages(pages, options, baseName, outDir) { prog, msg ->
            _uiState.update { it.copy(isBusy = true, busyMessage = "$msg ${(prog * 100).toInt()}%") }
        }.also {
            _uiState.update { it.copy(isBusy = false, busyMessage = "") }
            ScreenshotDraftStorage.cleanupTempFiles(getApplication())
        }
    }

    suspend fun renderFlattenedPagesForHandoff(): List<Pair<String, File>> = withContext(Dispatchers.IO) {
        val pages = _uiState.value.pages
        val outDir = File(getApplication<Application>().cacheDir, "screenshot_handoff").apply { mkdirs() }
        pages.mapIndexed { idx, page ->
            val src = perspectiveEngine.loadOrientedBitmap(File(page.sourceFilePath), 0, 2600)
            val rendered = try {
                renderEngine.renderCompositeBitmap(src, page, maxLongSide = 2600)
            } finally {
                if (!src.isRecycled) src.recycle()
            }
            val file = File(outDir, "page_${idx + 1}_${System.currentTimeMillis()}.png")
            FileOutputStream(file).use { fos -> rendered.compress(Bitmap.CompressFormat.PNG, 100, fos) }
            rendered.recycle()
            (page.sourceDisplayName.ifBlank { "Screenshot_${idx + 1}.png" }) to file
        }
    }

    fun cleanText(input: String, action: TextCleanupAction): String =
        ocrEngine.cleanExtractedText(input, action)

    fun formatTableAsCsv(rows: List<List<String>>): String =
        exportEngine.formatAsCsv(rows)

    fun undo() {
        val prev = undoStack.removeLastOrNull() ?: return
        redoStack.addLast(captureSnapshot())
        if (redoStack.size > MAX_UNDO_STEPS) redoStack.removeFirst()
        applySnapshot(prev)
    }

    fun redo() {
        val next = redoStack.removeLastOrNull() ?: return
        undoStack.addLast(captureSnapshot())
        if (undoStack.size > MAX_UNDO_STEPS) undoStack.removeFirst()
        applySnapshot(next)
    }

    fun clearStatusNotice() {
        _uiState.update { it.copy(statusNotice = null) }
    }

    private fun pushUndoSnapshot() {
        undoStack.addLast(captureSnapshot())
        if (undoStack.size > MAX_UNDO_STEPS) undoStack.removeFirst()
        redoStack.clear()
        _uiState.update { it.copy(canUndo = undoStack.isNotEmpty(), canRedo = false) }
    }

    private fun captureSnapshot(): ScreenshotEditorSnapshot = ScreenshotEditorSnapshot(
        pages = _uiState.value.pages,
        activePageIndex = _uiState.value.activePageIndex,
        selectedLayerIds = _uiState.value.selectedLayerIds,
        selectedBlockIds = _uiState.value.selectedBlockIds
    )

    private fun applySnapshot(snapshot: ScreenshotEditorSnapshot) {
        _uiState.update {
            it.copy(
                pages = snapshot.pages,
                activePageIndex = snapshot.activePageIndex.coerceIn(0, (snapshot.pages.size - 1).coerceAtLeast(0)),
                selectedLayerIds = snapshot.selectedLayerIds,
                selectedBlockIds = snapshot.selectedBlockIds,
                editingBlockId = null,
                editingLayerId = null,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
        refreshPreview(scheduleDraftSave = true)
    }

    private fun updateActivePage(pushUndo: Boolean, transform: (ScreenshotPageState) -> ScreenshotPageState) {
        if (pushUndo) pushUndoSnapshot()
        _uiState.update { state ->
            val idx = state.activePageIndex
            val cur = state.pages.getOrNull(idx) ?: return@update state
            val updated = state.pages.toMutableList()
            updated[idx] = transform(cur)
            state.copy(
                pages = updated,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
    }

    private fun refreshPreview(scheduleDraftSave: Boolean) {
        val page = _uiState.value.activePage ?: run {
            _previewBitmap.value = null
            return
        }
        renderJob?.cancel()
        renderJob = viewModelScope.launch {
            runCatching {
                val src = loadOrReuseSourceBitmap(page)
                renderEngine.renderCompositeBitmap(src, page, maxLongSide = 1600)
            }.onSuccess { rendered ->
                _previewBitmap.value = rendered
            }
        }
        if (scheduleDraftSave) {
            scheduleDraftSave()
        }
    }

    private fun scheduleDraftSave() {
        autoSaveJob?.cancel()
        autoSaveJob = viewModelScope.launch {
            delay(350L)
            val s = _uiState.value
            if (s.pages.isNotEmpty()) {
                ScreenshotDraftStorage.saveDraft(
                    getApplication(),
                    ScreenshotProjectDraft(
                        updatedAtMs = System.currentTimeMillis(),
                        activePageIndex = s.activePageIndex,
                        pages = s.pages
                    )
                )
            }
        }
    }

    private suspend fun loadOrReuseSourceBitmap(page: ScreenshotPageState): Bitmap =
        withContext(Dispatchers.IO) {
            val cached = cachedSourceBitmap
            if (cachedSourcePageId == page.id && cached != null && !cached.isRecycled) {
                return@withContext cached
            }
            val loaded = perspectiveEngine.loadOrientedBitmap(File(page.sourceFilePath), 0, 2200)
            cachedSourceBitmap?.let { if (!it.isRecycled) it.recycle() }
            cachedSourceBitmap = loaded
            cachedSourcePageId = page.id
            loaded
        }

    private fun copyUriToWorkingPage(
        uri: Uri,
        idx: Int,
        sourceWasProtectedPdf: Boolean
    ): ScreenshotPageState? {
        val ctx = getApplication<Application>()
        val dir = File(ctx.filesDir, "screenshot_work").apply { mkdirs() }
        val ext = ctx.contentResolver.getType(uri)
            ?.substringAfterLast('/')
            ?.lowercase()
            ?.takeIf { it in setOf("png", "jpg", "jpeg", "webp") }
            ?: "png"
        val destFile = File(dir, "src_${idx}_${System.currentTimeMillis()}.$ext")
        runCatching {
            if (uri.scheme == "file" && uri.path != null) {
                File(uri.path!!).copyTo(destFile, overwrite = true)
            } else {
                ctx.contentResolver.openInputStream(uri)?.use { inp ->
                    FileOutputStream(destFile).use { out -> inp.copyTo(out) }
                }
            }
        }.onFailure { return null }
        if (!destFile.exists() || destFile.length() <= 0L) return null

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(destFile.absolutePath, bounds)
        val displayName = resolveUriDisplayName(ctx, uri) ?: destFile.name

        return ScreenshotPageState(
            sourceUriString = uri.toString(),
            sourceDisplayName = displayName,
            sourceFilePath = destFile.absolutePath,
            sourceWidthPx = bounds.outWidth.coerceAtLeast(100),
            sourceHeightPx = bounds.outHeight.coerceAtLeast(100),
            sourceWasProtectedPdf = sourceWasProtectedPdf
        )
    }

    private fun resolveUriDisplayName(context: Context, uri: Uri): String? {
        if (uri.scheme == "file") return uri.lastPathSegment
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                val i = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (i >= 0 && c.moveToFirst()) c.getString(i) else null
            }
        }.getOrNull()
    }

    private fun layerContainsPoint(l: ScreenshotLayer, x: Float, y: Float): Boolean {
        val pad = 18f
        return when (l) {
            is ReplacedTextLayer -> x in (l.xPx - pad)..(l.xPx + l.widthPx + pad) && y in (l.yPx - pad)..(l.yPx + l.heightPx + pad)
            is AddedTextLayer -> x in (l.xPx - pad)..(l.xPx + l.widthPx + pad) && y in (l.yPx - pad)..(l.yPx + l.heightPx + pad)
            is ShapeLayer -> {
                val minX = min(l.leftPx, l.rightPx) - pad
                val maxX = max(l.leftPx, l.rightPx) + pad
                val minY = min(l.topPx, l.bottomPx) - pad
                val maxY = max(l.topPx, l.bottomPx) + pad
                x in minX..maxX && y in minY..maxY
            }
            is NumberStepLayer -> kotlin.math.hypot(x - l.centerXPx, y - l.centerYPx) <= l.radiusPx + pad
            is StickerLayer -> kotlin.math.hypot(x - l.centerXPx, y - l.centerYPx) <= l.sizePx * 0.65f + pad
            is HighlightLayer -> x in (min(l.leftPx, l.rightPx) - pad)..(max(l.leftPx, l.rightPx) + pad) &&
                y in (min(l.topPx, l.bottomPx) - pad)..(max(l.topPx, l.bottomPx) + pad)
            is BlurRedactLayer -> x in (min(l.leftPx, l.rightPx) - pad)..(max(l.leftPx, l.rightPx) + pad) &&
                y in (min(l.topPx, l.bottomPx) - pad)..(max(l.topPx, l.bottomPx) + pad)
            is SpotlightLayer -> x in (min(l.leftPx, l.rightPx) - pad)..(max(l.leftPx, l.rightPx) + pad) &&
                y in (min(l.topPx, l.bottomPx) - pad)..(max(l.topPx, l.bottomPx) + pad)
            is MagnifierLayer -> kotlin.math.hypot(x - l.displayCenterXPx, y - l.displayCenterYPx) <= l.radiusPx + pad
            is FreehandStrokeLayer -> l.points.any { p -> kotlin.math.hypot(x - p.x, y - p.y) <= l.strokeWidthPx + pad * 1.4f }
        }
    }

    override fun onCleared() {
        ocrJob?.cancel()
        renderJob?.cancel()
        autoSaveJob?.cancel()
        cachedSourceBitmap?.recycle()
        cachedSourceBitmap = null
        super.onCleared()
    }

    companion object {
        private const val MAX_UNDO_STEPS = 25
    }
}
