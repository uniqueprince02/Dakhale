package com.example.micronotes.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.micronotes.data.MicroNotesStorage
import com.example.micronotes.engine.MicroNotesImpositionEngine
import com.example.micronotes.engine.MicroNotesPdfEngine
import com.example.micronotes.engine.MicroNotesPrintHelper
import com.example.micronotes.model.BuiltInMicroPresets
import com.example.micronotes.model.MicroDuplexMode
import com.example.micronotes.model.MicroLayoutMode
import com.example.micronotes.model.MicroNotesConfig
import com.example.micronotes.model.MicroOutputMode
import com.example.micronotes.model.MicroPageEntry
import com.example.micronotes.model.MicroPreset
import com.example.micronotes.model.MicroScaleMode
import com.example.micronotes.model.MicroScreenStage
import com.example.micronotes.model.MicroSheetPlan
import com.example.micronotes.model.MicroSourceDoc
import com.example.micronotes.model.MicroStats
import com.example.micronotes.model.NormalizedRect
import com.example.micronotes.model.PrinterCalibrationProfile
import com.example.model.PdfPageSize
import com.example.service.PdfSecurityEngine
import com.example.service.PdfService
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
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

data class MicroPasswordPrompt(
    val docId: String,
    val displayName: String,
    val filePath: String,
    val uriString: String?,
    val errorText: String? = null
)

data class MicroNotesUiState(
    val stage: MicroScreenStage = MicroScreenStage.ENTRY,
    val currentStep: Int = 0, // kept for backward compatibility
    val sources: List<MicroSourceDoc> = emptyList(),
    val pages: List<MicroPageEntry> = emptyList(),
    val totalSourcePages: Int = 0,
    val pageThumbnails: Map<String, Bitmap> = emptyMap(),
    val thumbsLoadedCount: Int = 0,
    val thumbsTotalCount: Int = 0,
    val config: MicroNotesConfig = MicroNotesConfig(),
    val sheets: List<MicroSheetPlan> = emptyList(),
    val stats: MicroStats? = null,
    val selectedSheetIndex: Int = 0,
    val showBackSide: Boolean = false,
    val showGuides: Boolean = true,
    val actualSizePreview: Boolean = false,
    val previewBitmap: Bitmap? = null,
    val highResPreviewBitmap: Bitmap? = null,
    val isHighResLoading: Boolean = false,
    val isPreviewLoading: Boolean = false,
    val pageRangeInput: String = "all",
    val excludeRangeInput: String = "",
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val userPresets: List<MicroPreset> = emptyList(),
    val printerProfiles: List<PrinterCalibrationProfile> = emptyList(),
    val costPerSheet: Double = 0.0,
    val isBusy: Boolean = false,
    val progressDone: Int = 0,
    val progressTotal: Int = 0,
    val progressText: String = "",
    val passwordPrompt: MicroPasswordPrompt? = null,
    val lastError: String? = null,
    val isScanningCrops: Boolean = false
)

class MicroNotesViewModel(application: Application) : AndroidViewModel(application) {

    private val storage = MicroNotesStorage(application)
    private val undoStack = ArrayDeque<List<MicroPageEntry>>()
    private val redoStack = ArrayDeque<List<MicroPageEntry>>()
    private val thumbCache = object : LinkedHashMap<String, Bitmap>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Bitmap>?): Boolean {
            if (size > 40) {
                eldest?.value?.let { if (!it.isRecycled) it.recycle() }
                return true
            }
            return false
        }
    }
    private val unionCropByDoc = mutableMapOf<String, NormalizedRect>()
    private val smartCropDoneKeys = mutableSetOf<String>()
    private val pdfService = PdfService(com.example.service.OcrService())
    private val gridThumbCache = object : LinkedHashMap<String, Bitmap>(48, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Bitmap>?): Boolean {
            if (size > 90) {
                eldest?.value?.let { if (!it.isRecycled) it.recycle() }
                return true
            }
            return false
        }
    }
    private val highResThumbCache = object : LinkedHashMap<String, Bitmap>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Bitmap>?): Boolean {
            if (size > 16) {
                eldest?.value?.let { if (!it.isRecycled) it.recycle() }
                return true
            }
            return false
        }
    }
    private var previewJob: Job? = null
    private var highResJob: Job? = null
    private var wantsHighRes: Boolean = false
    private var exportJob: Job? = null
    private var cropJob: Job? = null
    private var gridThumbJob: Job? = null

    private val _uiState = MutableStateFlow(
        storage.loadLastConfig().let { savedCfg ->
            MicroNotesUiState(
                config = savedCfg,
                showGuides = savedCfg.showGuideBlocks,
                userPresets = storage.loadUserPresets(),
                printerProfiles = storage.loadPrinterProfiles(),
                costPerSheet = storage.loadCostPerSheet()
            )
        }
    )
    val uiState: StateFlow<MicroNotesUiState> = _uiState.asStateFlow()

    val allPresets: List<MicroPreset>
        get() = BuiltInMicroPresets.all + _uiState.value.userPresets

    fun setStage(stage: MicroScreenStage) {
        _uiState.update { it.copy(stage = stage) }
        if (stage == MicroScreenStage.PAGES) {
            ensureGridThumbnailsLoaded()
        } else if (stage == MicroScreenStage.STUDIO) {
            renderSelectedPreview()
        }
    }

    fun setStep(step: Int) {
        _uiState.update { it.copy(currentStep = step.coerceIn(0, 3)) }
    }

    fun clearError() {
        _uiState.update { it.copy(lastError = null) }
    }

    fun addSourceFromPath(
        filePath: String,
        displayName: String,
        uriString: String? = null,
        password: String? = null,
        replaceExisting: Boolean = false
    ) {
        viewModelScope.launch {
            val file = File(filePath)
            if (!file.exists()) {
                _uiState.update { it.copy(lastError = "File not found on device: $displayName") }
                return@launch
            }
            _uiState.update { it.copy(isBusy = true, progressText = "Opening $displayName…", lastError = null) }
            val inspectResult = runCatching {
                MicroNotesPdfEngine.inspectPdf(file, password)
            }
            inspectResult.onSuccess { sizes ->
                val docId = UUID.randomUUID().toString()
                val doc = MicroSourceDoc(
                    id = docId,
                    displayName = displayName,
                    filePath = file.absolutePath,
                    uriString = uriString,
                    pageCount = sizes.size,
                    isPasswordProtected = !password.isNullOrEmpty(),
                    unlockedPassword = password,
                    pageSizesPt = sizes
                )
                val newEntries = sizes.indices.map { idx ->
                    MicroPageEntry(
                        id = "${docId}_p_$idx",
                        sourceDocId = docId,
                        sourceDocName = displayName,
                        originalPageIndex0 = idx,
                        displayPageNumber1 = idx + 1
                    )
                }
                pushUndo(_uiState.value.pages)
                val updatedSources = if (replaceExisting) listOf(doc) else _uiState.value.sources + doc
                val updatedPages = MicroNotesImpositionEngine.renumberPagesSequentially(
                    if (replaceExisting) newEntries else _uiState.value.pages + newEntries
                )
                val totalSourceCount = updatedSources.sumOf { it.pageCount }
                val nextStage = if (replaceExisting && _uiState.value.stage == MicroScreenStage.ENTRY) {
                    MicroScreenStage.STUDIO
                } else if (_uiState.value.stage == MicroScreenStage.ENTRY) {
                    MicroScreenStage.PAGES
                } else {
                    _uiState.value.stage
                }
                _uiState.update {
                    it.copy(
                        stage = nextStage,
                        sources = updatedSources,
                        pages = updatedPages,
                        totalSourcePages = totalSourceCount,
                        selectedSheetIndex = 0,
                        showBackSide = false,
                        isBusy = false,
                        progressText = "",
                        passwordPrompt = null
                    )
                }
                recomputePlanAndPreview()
                if (nextStage == MicroScreenStage.PAGES) {
                    ensureGridThumbnailsLoaded()
                }
                if (_uiState.value.config.scaleMode == MicroScaleMode.SMART_CROP || _uiState.value.config.removeBlankPagesAuto) {
                    runSmartCropAndBlankScan()
                }
            }.onFailure { err ->
                val isPwd = err is InvalidPasswordException ||
                    err.message?.contains("password", ignoreCase = true) == true ||
                    err.message?.contains("encrypted", ignoreCase = true) == true
                if (isPwd) {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            progressText = "",
                            passwordPrompt = MicroPasswordPrompt(
                                docId = UUID.randomUUID().toString(),
                                displayName = displayName,
                                filePath = file.absolutePath,
                                uriString = uriString,
                                errorText = if (password != null) "Incorrect password. Please try again." else null
                            )
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            isBusy = false,
                            progressText = "",
                            lastError = err.message ?: "Unable to open PDF."
                        )
                    }
                }
            }
        }
    }

    fun addSourceFromUri(uri: Uri, displayName: String, replaceExisting: Boolean = false) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, progressText = "Preparing $displayName…") }
            val copied = withContext(Dispatchers.IO) {
                runCatching {
                    val dir = File(getApplication<Application>().cacheDir, "micro_notes_imports").apply { mkdirs() }
                    val safeName = displayName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
                    val out = File(dir, "${System.currentTimeMillis()}_$safeName")
                    getApplication<Application>().contentResolver.openInputStream(uri)?.use { input ->
                        FileOutputStream(out).use { output -> input.copyTo(output) }
                    } ?: error("Cannot read selected file.")
                    out
                }
            }
            copied.onSuccess { f ->
                addSourceFromPath(f.absolutePath, displayName, uri.toString(), replaceExisting = replaceExisting)
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isBusy = false, progressText = "", lastError = err.message ?: "Could not copy file.")
                }
            }
        }
    }

    fun addImagesAsPdf(uris: List<Uri>, replaceExisting: Boolean = false) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isBusy = true,
                    progressDone = 0,
                    progressTotal = uris.size,
                    progressText = "Preparing ${uris.size} photo${if (uris.size == 1) "" else "s"}…"
                )
            }
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    val app = getApplication<Application>()
                    val imgDir = File(app.cacheDir, "micro_notes_images").apply { mkdirs() }
                    val tempImages = uris.mapIndexed { idx, uri ->
                        val f = File(imgDir, "img_${System.currentTimeMillis()}_$idx.jpg")
                        app.contentResolver.openInputStream(uri)?.use { input ->
                            FileOutputStream(f).use { output -> input.copyTo(output) }
                        } ?: error("Cannot read photo ${idx + 1}.")
                        f
                    }
                    val pdfDir = File(app.cacheDir, "micro_notes_imports").apply { mkdirs() }
                    val outPdf = File(pdfDir, "Photos_${System.currentTimeMillis()}.pdf")
                    pdfService.imagesToPdf(
                        imageFiles = tempImages,
                        outputFile = outPdf,
                        pageSize = PdfPageSize.A4,
                        marginPt = 18f,
                        landscape = false,
                        applyPaperlyWatermark = false,
                        onProgress = { done, total ->
                            _uiState.update { it.copy(progressDone = done, progressTotal = total, progressText = "Converting photo $done of $total…") }
                        }
                    )
                    tempImages.forEach { runCatching { it.delete() } }
                    outPdf
                }
            }
            res.onSuccess { pdfFile ->
                addSourceFromPath(
                    filePath = pdfFile.absolutePath,
                    displayName = "Imported Photos (${uris.size})",
                    replaceExisting = replaceExisting
                )
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isBusy = false, progressText = "", lastError = err.message ?: "Could not import photos.")
                }
            }
        }
    }

    fun ensureGridThumbnailsLoaded() {
        val state = _uiState.value
        if (state.pages.isEmpty()) return
        val byId = state.sources.associateBy { it.id }
        val toLoad = state.pages.filter { !it.isBlank && gridThumbCache["${it.sourceDocId}:${it.originalPageIndex0}:${it.extraRotationDeg}"] == null }
        val total = state.pages.count { !it.isBlank }
        if (toLoad.isEmpty()) {
            _uiState.update {
                it.copy(
                    pageThumbnails = gridThumbCache.toMap(),
                    thumbsLoadedCount = total,
                    thumbsTotalCount = total
                )
            }
            return
        }
        gridThumbJob?.cancel()
        gridThumbJob = viewModelScope.launch {
            var loaded = total - toLoad.size
            _uiState.update { it.copy(thumbsLoadedCount = loaded, thumbsTotalCount = total, pageThumbnails = gridThumbCache.toMap()) }
            for (entry in toLoad) {
                val src = byId[entry.sourceDocId] ?: continue
                val key = "${entry.sourceDocId}:${entry.originalPageIndex0}:${entry.extraRotationDeg}"
                val bmp = withContext(Dispatchers.IO) {
                    MicroNotesPdfEngine.renderPageThumbnail(
                        File(src.filePath),
                        entry.originalPageIndex0,
                        entry.extraRotationDeg,
                        maxDim = 360
                    )
                }
                if (bmp != null) {
                    gridThumbCache[key] = bmp
                }
                loaded++
                if (loaded % 2 == 0 || loaded == total) {
                    _uiState.update {
                        it.copy(
                            pageThumbnails = gridThumbCache.toMap(),
                            thumbsLoadedCount = loaded,
                            thumbsTotalCount = total
                        )
                    }
                }
            }
        }
    }

    fun updateStageAfterImport(stage: MicroScreenStage) {
        _uiState.update { it.copy(stage = stage) }
    }

    fun submitPassword(password: String) {
        val prompt = _uiState.value.passwordPrompt ?: return
        addSourceFromPath(
            filePath = prompt.filePath,
            displayName = prompt.displayName,
            uriString = prompt.uriString,
            password = password
        )
    }

    fun dismissPasswordPrompt() {
        _uiState.update { it.copy(passwordPrompt = null) }
    }

    // ── Step 1: Page edits with Undo / Redo ──

    private fun pushUndo(snapshot: List<MicroPageEntry>) {
        if (undoStack.size >= 30) undoStack.removeFirst()
        undoStack.addLast(snapshot)
        redoStack.clear()
        _uiState.update { it.copy(canUndo = undoStack.isNotEmpty(), canRedo = false) }
    }

    private var dragSnapshot: List<MicroPageEntry>? = null

    fun beginDragReorder() {
        dragSnapshot = _uiState.value.pages
    }

    fun movePageDuringDrag(fromIndex: Int, toIndex: Int) {
        val cur = _uiState.value.pages.toMutableList()
        if (fromIndex !in cur.indices || toIndex !in cur.indices || fromIndex == toIndex) return
        val item = cur.removeAt(fromIndex)
        cur.add(toIndex, item)
        val renumbered = MicroNotesImpositionEngine.renumberPagesSequentially(cur)
        _uiState.update { it.copy(pages = renumbered) }
    }

    fun endDragReorder() {
        val snapshot = dragSnapshot
        dragSnapshot = null
        if (snapshot != null && snapshot.map { it.id } != _uiState.value.pages.map { it.id }) {
            pushUndo(snapshot)
            recomputePlanAndPreview()
        }
    }

    fun undo() {
        if (undoStack.isEmpty()) return
        val prev = MicroNotesImpositionEngine.renumberPagesSequentially(undoStack.removeLast())
        redoStack.addLast(_uiState.value.pages)
        _uiState.update { it.copy(pages = prev, canUndo = undoStack.isNotEmpty(), canRedo = redoStack.isNotEmpty()) }
        recomputePlanAndPreview()
        ensureGridThumbnailsLoaded()
    }

    fun redo() {
        if (redoStack.isEmpty()) return
        val next = MicroNotesImpositionEngine.renumberPagesSequentially(redoStack.removeLast())
        undoStack.addLast(_uiState.value.pages)
        _uiState.update { it.copy(pages = next, canUndo = undoStack.isNotEmpty(), canRedo = redoStack.isNotEmpty()) }
        recomputePlanAndPreview()
        ensureGridThumbnailsLoaded()
    }

    fun applyPageRanges(includeSpec: String, excludeSpec: String) {
        val state = _uiState.value
        if (state.sources.isEmpty()) return
        val basePages = state.sources.flatMap { src ->
            (0 until src.pageCount).map { idx ->
                MicroPageEntry(
                    id = "${src.id}_p_$idx",
                    sourceDocId = src.id,
                    sourceDocName = src.displayName,
                    originalPageIndex0 = idx,
                    displayPageNumber1 = idx + 1
                )
            }
        }
        val selected1Based = MicroNotesImpositionEngine.parsePageSelection(
            includeSpec = includeSpec,
            excludeSpec = excludeSpec,
            totalPages = basePages.size
        )
        val filtered = MicroNotesImpositionEngine.renumberPagesSequentially(
            selected1Based.mapNotNull { basePages.getOrNull(it - 1) }
        )
        pushUndo(state.pages)
        _uiState.update {
            it.copy(
                pageRangeInput = includeSpec,
                excludeRangeInput = excludeSpec,
                pages = filtered,
                selectedSheetIndex = 0,
                showBackSide = false
            )
        }
        recomputePlanAndPreview()
        ensureGridThumbnailsLoaded()
    }

    fun movePage(fromIndex: Int, toIndex: Int) {
        val cur = _uiState.value.pages.toMutableList()
        if (fromIndex !in cur.indices || toIndex !in cur.indices || fromIndex == toIndex) return
        pushUndo(_uiState.value.pages)
        val item = cur.removeAt(fromIndex)
        cur.add(toIndex, item)
        val renumbered = MicroNotesImpositionEngine.renumberPagesSequentially(cur)
        _uiState.update { it.copy(pages = renumbered) }
        recomputePlanAndPreview()
    }

    fun rotatePage(index: Int) {
        val cur = _uiState.value.pages.toMutableList()
        val target = cur.getOrNull(index) ?: return
        pushUndo(_uiState.value.pages)
        cur[index] = target.copy(extraRotationDeg = (target.extraRotationDeg + 90) % 360)
        _uiState.update { it.copy(pages = cur) }
        recomputePlanAndPreview()
        ensureGridThumbnailsLoaded()
    }

    fun duplicatePage(index: Int) {
        val cur = _uiState.value.pages.toMutableList()
        val target = cur.getOrNull(index) ?: return
        pushUndo(_uiState.value.pages)
        cur.add(index + 1, target.copy(id = "${target.id}_dup_${System.nanoTime()}", isDuplicate = true))
        val renumbered = MicroNotesImpositionEngine.renumberPagesSequentially(cur)
        _uiState.update { it.copy(pages = renumbered) }
        recomputePlanAndPreview()
    }

    fun insertBlankAfter(index: Int) {
        val cur = _uiState.value.pages.toMutableList()
        val insertPos = (index + 1).coerceIn(0, cur.size)
        pushUndo(_uiState.value.pages)
        cur.add(insertPos, MicroNotesImpositionEngine.blankEntry(System.nanoTime().toInt()))
        val renumbered = MicroNotesImpositionEngine.renumberPagesSequentially(cur)
        _uiState.update { it.copy(pages = renumbered) }
        recomputePlanAndPreview()
    }

    fun removePage(index: Int) {
        val cur = _uiState.value.pages.toMutableList()
        if (index !in cur.indices) return
        pushUndo(_uiState.value.pages)
        cur.removeAt(index)
        val renumbered = MicroNotesImpositionEngine.renumberPagesSequentially(cur)
        _uiState.update { it.copy(pages = renumbered) }
        recomputePlanAndPreview()
    }

    fun removePages(idsToRemove: Set<String>) {
        if (idsToRemove.isEmpty()) return
        val state = _uiState.value
        val kept = state.pages.filterNot { it.id in idsToRemove }
        if (kept.size == state.pages.size) return
        pushUndo(state.pages)
        val renumbered = MicroNotesImpositionEngine.renumberPagesSequentially(kept)
        _uiState.update { it.copy(pages = renumbered) }
        recomputePlanAndPreview()
    }

    fun removeBlankPagesAutomatically() {
        val state = _uiState.value
        if (state.sources.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isScanningCrops = true) }
            val byId = state.sources.associateBy { it.id }
            val keep = withContext(Dispatchers.IO) {
                state.pages.filter { entry ->
                    if (entry.isBlank) return@filter false
                    val src = byId[entry.sourceDocId] ?: return@filter true
                    val size = src.pageSizesPt.getOrNull(entry.originalPageIndex0) ?: Pair(595.28f, 841.89f)
                    val (_, isBlank) = MicroNotesPdfEngine.detectSmartCropAndBlank(
                        File(src.filePath), entry.originalPageIndex0, size.first, size.second
                    )
                    !isBlank
                }
            }
            if (keep.size != state.pages.size) {
                pushUndo(state.pages)
                val renumbered = MicroNotesImpositionEngine.renumberPagesSequentially(keep)
                _uiState.update { it.copy(pages = renumbered, isScanningCrops = false) }
                recomputePlanAndPreview()
            } else {
                _uiState.update { it.copy(isScanningCrops = false) }
            }
        }
    }

    // ── Config, presets & calibration ──

    fun updateConfig(transform: (MicroNotesConfig) -> MicroNotesConfig) {
        val prev = _uiState.value.config
        val next = transform(prev)
        storage.saveLastConfig(next)
        _uiState.update { it.copy(config = next) }
        recomputePlanAndPreview()
        if (next.scaleMode == MicroScaleMode.SMART_CROP && prev.scaleMode != MicroScaleMode.SMART_CROP) {
            runSmartCropAndBlankScan()
        }
    }

    fun applyPreset(preset: MicroPreset) {
        val next = preset.config.copy(activePresetId = preset.id)
        storage.saveLastConfig(next)
        _uiState.update { it.copy(config = next, selectedSheetIndex = 0, showBackSide = false) }
        recomputePlanAndPreview()
        if (next.scaleMode == MicroScaleMode.SMART_CROP) {
            runSmartCropAndBlankScan()
        }
    }

    fun resetToActivePreset() {
        val id = _uiState.value.config.activePresetId
        val preset = allPresets.find { it.id == id } ?: BuiltInMicroPresets.all.first()
        applyPreset(preset)
    }

    fun saveUserPreset(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        val id = "user_${System.currentTimeMillis()}"
        val cfg = _uiState.value.config.copy(activePresetId = id)
        val preset = MicroPreset(
            id = id,
            name = trimmed,
            subtitle = if (cfg.outputMode == MicroOutputMode.BOOKLET) "Custom booklet" else "Custom ${cfg.effectivePagesPerSide}-up",
            config = cfg,
            isBuiltIn = false
        )
        val updated = _uiState.value.userPresets + preset
        storage.saveUserPresets(updated)
        _uiState.update { it.copy(userPresets = updated, config = cfg) }
    }

    fun savePrinterProfile(name: String) {
        val trimmed = name.trim().ifEmpty { return }
        val cfg = _uiState.value.config
        val flip = if (cfg.duplexMode == MicroDuplexMode.MANUAL_DUPLEX) cfg.manualFlipEdge else cfg.duplexMode
        val profile = PrinterCalibrationProfile(
            id = "printer_${System.currentTimeMillis()}",
            name = trimmed,
            flipEdge = if (flip == MicroDuplexMode.SHORT_EDGE) MicroDuplexMode.SHORT_EDGE else MicroDuplexMode.LONG_EDGE,
            frontOffsetXmm = cfg.frontOffsetXmm,
            frontOffsetYmm = cfg.frontOffsetYmm,
            backOffsetXmm = cfg.backOffsetXmm,
            backOffsetYmm = cfg.backOffsetYmm,
            faceUpFeed = cfg.manualFaceUpFeed
        )
        val updated = _uiState.value.printerProfiles.filterNot { it.name.equals(trimmed, ignoreCase = true) } + profile
        storage.savePrinterProfiles(updated)
        storage.saveLastConfig(cfg.copy(activePrinterProfileName = trimmed))
        _uiState.update { it.copy(printerProfiles = updated, config = cfg.copy(activePrinterProfileName = trimmed)) }
    }

    fun applyPrinterProfile(profile: PrinterCalibrationProfile) {
        updateConfig {
            it.copy(
                activePrinterProfileName = profile.name,
                frontOffsetXmm = profile.frontOffsetXmm,
                frontOffsetYmm = profile.frontOffsetYmm,
                backOffsetXmm = profile.backOffsetXmm,
                backOffsetYmm = profile.backOffsetYmm,
                manualFlipEdge = profile.flipEdge,
                manualFaceUpFeed = profile.faceUpFeed
            )
        }
    }

    fun setCostPerSheet(cost: Double) {
        val clean = cost.coerceAtLeast(0.0)
        storage.saveCostPerSheet(clean)
        _uiState.update { it.copy(costPerSheet = clean) }
        recomputePlanAndPreview()
    }

    // ── Preview controls ──

    fun selectSheet(index: Int, showBack: Boolean = false) {
        val maxIdx = (_uiState.value.sheets.size - 1).coerceAtLeast(0)
        _uiState.update {
            it.copy(
                selectedSheetIndex = index.coerceIn(0, maxIdx),
                showBackSide = showBack && (it.sheets.getOrNull(index)?.back != null)
            )
        }
        renderSelectedPreview()
    }

    fun toggleFrontBack() {
        val sheet = _uiState.value.sheets.getOrNull(_uiState.value.selectedSheetIndex) ?: return
        if (sheet.back == null) return
        _uiState.update { it.copy(showBackSide = !it.showBackSide) }
        renderSelectedPreview()
    }

    fun toggleGuides() {
        val next = !_uiState.value.showGuides
        val cfg = _uiState.value.config.copy(showGuideBlocks = next)
        storage.saveLastConfig(cfg)
        _uiState.update { it.copy(showGuides = next, config = cfg) }
        renderSelectedPreview()
    }

    fun toggleMeasuringRuler() {
        updateConfig { it.copy(showMeasuringRuler = !it.showMeasuringRuler) }
    }

    fun setLayoutMode(mode: MicroLayoutMode) {
        updateConfig {
            it.copy(
                layoutMode = mode,
                outputMode = if (mode == MicroLayoutMode.BOOKLET) MicroOutputMode.BOOKLET else MicroOutputMode.N_UP
            )
        }
        _uiState.update { it.copy(selectedSheetIndex = 0, showBackSide = false) }
    }

    fun setSizeAdjustPercent(percent: Int) {
        updateConfig { it.copy(sizeAdjustPercent = percent.coerceIn(50, 100)) }
    }

    fun setMaxCompatibilityFile(enabled: Boolean) {
        updateConfig { it.copy(maxCompatibilityFile = enabled) }
    }

    fun setPreviewSide(showBack: Boolean) {
        val sheet = _uiState.value.sheets.getOrNull(_uiState.value.selectedSheetIndex) ?: return
        if (showBack && sheet.back == null) return
        if (_uiState.value.showBackSide == showBack) return
        _uiState.update { it.copy(showBackSide = showBack) }
        renderSelectedPreview()
    }

    fun toggleActualSize() {
        _uiState.update { it.copy(actualSizePreview = !it.actualSizePreview) }
    }

    fun setHighResPreviewWanted(wanted: Boolean) {
        if (wantsHighRes == wanted) return
        wantsHighRes = wanted
        if (wanted) {
            renderHighResPreview()
        } else {
            highResJob?.cancel()
            highResJob = null
            _uiState.update { it.copy(highResPreviewBitmap = null, isHighResLoading = false) }
        }
    }

    private fun renderHighResPreview() {
        highResJob?.cancel()
        val state = _uiState.value
        val sheet = state.sheets.getOrNull(state.selectedSheetIndex)
        if (sheet == null || !wantsHighRes) {
            _uiState.update { it.copy(highResPreviewBitmap = null, isHighResLoading = false) }
            return
        }
        val side = if (state.showBackSide && sheet.back != null) sheet.back else sheet.front
        val srcMap = state.sources.associateBy { it.id }
        val cfg = state.config
        val guides = state.showGuides
        val perPageMaxDim = when {
            side.cells.size <= 2 -> 920
            side.cells.size <= 6 -> 680
            else -> 480
        }
        highResJob = viewModelScope.launch {
            _uiState.update { it.copy(isHighResLoading = true) }
            val crisp = withContext(Dispatchers.IO) {
                runCatching {
                    MicroNotesPdfEngine.renderSidePreviewBitmap(
                        side = side,
                        sources = srcMap,
                        config = cfg,
                        targetLongEdgePx = 1800,
                        showGuides = guides,
                        pageBitmapCache = highResThumbCache,
                        sourceThumbMaxDim = perPageMaxDim
                    )
                }.getOrNull()
            }
            _uiState.update {
                it.copy(
                    highResPreviewBitmap = crisp ?: it.highResPreviewBitmap,
                    isHighResLoading = false
                )
            }
        }
    }

    private fun runSmartCropAndBlankScan() {
        cropJob?.cancel()
        cropJob = viewModelScope.launch {
            val state = _uiState.value
            if (state.sources.isEmpty()) return@launch
            _uiState.update { it.copy(isScanningCrops = true) }
            val byId = state.sources.associateBy { it.id }
            val updated = withContext(Dispatchers.IO) {
                state.pages.map { entry ->
                    if (entry.isBlank) return@map entry
                    val key = "${entry.sourceDocId}:${entry.originalPageIndex0}"
                    if (key in smartCropDoneKeys && entry.detectedCrop != null) return@map entry
                    val src = byId[entry.sourceDocId] ?: return@map entry
                    val size = src.pageSizesPt.getOrNull(entry.originalPageIndex0) ?: Pair(595.28f, 841.89f)
                    val (crop, _) = runCatching {
                        MicroNotesPdfEngine.detectSmartCropAndBlank(
                            File(src.filePath), entry.originalPageIndex0, size.first, size.second
                        )
                    }.getOrDefault(Pair(NormalizedRect(), false))
                    smartCropDoneKeys.add(key)
                    entry.copy(detectedCrop = crop)
                }
            }
            // Update union boxes per document
            updated.filter { !it.isBlank && it.detectedCrop != null }
                .groupBy { it.sourceDocId }
                .forEach { (docId, list) ->
                    unionCropByDoc[docId] = MicroNotesImpositionEngine.unionCrop(list.mapNotNull { it.detectedCrop })
                }
            _uiState.update { it.copy(pages = updated, isScanningCrops = false) }
            recomputePlanAndPreview()
        }
    }

    private fun recomputePlanAndPreview() {
        val state = _uiState.value
        val byId = state.sources.associateBy { it.id }
        val (sheets, stats) = MicroNotesImpositionEngine.buildSheetPlan(
            pages = state.pages,
            config = state.config,
            pageSizeLookup = { entry ->
                byId[entry.sourceDocId]?.pageSizesPt?.getOrNull(entry.originalPageIndex0)
                    ?: Pair(595.28f, 841.89f)
            },
            unionCropByDoc = unionCropByDoc,
            costPerSheet = state.costPerSheet
        )
        val clampedIdx = state.selectedSheetIndex.coerceIn(0, (sheets.size - 1).coerceAtLeast(0))
        val clampedBack = state.showBackSide && (sheets.getOrNull(clampedIdx)?.back != null)
        _uiState.update {
            it.copy(
                sheets = sheets,
                stats = stats,
                selectedSheetIndex = clampedIdx,
                showBackSide = clampedBack
            )
        }
        renderSelectedPreview()
    }

    private fun renderSelectedPreview() {
        previewJob?.cancel()
        val state = _uiState.value
        val sheet = state.sheets.getOrNull(state.selectedSheetIndex)
        if (sheet == null) {
            _uiState.update { it.copy(previewBitmap = null, isPreviewLoading = false) }
            return
        }
        val side = if (state.showBackSide && sheet.back != null) sheet.back else sheet.front
        val srcMap = state.sources.associateBy { it.id }
        val cfg = state.config
        val guides = state.showGuides
        previewJob = viewModelScope.launch {
            _uiState.update { it.copy(isPreviewLoading = true) }
            // Fast low-res draft first, then crisp refine
            val draft = withContext(Dispatchers.IO) {
                runCatching {
                    MicroNotesPdfEngine.renderSidePreviewBitmap(
                        side = side,
                        sources = srcMap,
                        config = cfg,
                        targetLongEdgePx = 420,
                        showGuides = guides,
                        pageBitmapCache = thumbCache
                    )
                }.getOrNull()
            }
            if (draft != null) {
                _uiState.update { it.copy(previewBitmap = draft, isPreviewLoading = true) }
            }
            delay(120)
            val sharp = withContext(Dispatchers.IO) {
                runCatching {
                    MicroNotesPdfEngine.renderSidePreviewBitmap(
                        side = side,
                        sources = srcMap,
                        config = cfg,
                        targetLongEdgePx = 920,
                        showGuides = guides,
                        pageBitmapCache = thumbCache
                    )
                }.getOrNull()
            }
            _uiState.update {
                it.copy(
                    previewBitmap = sharp ?: draft,
                    isPreviewLoading = false
                )
            }
            if (wantsHighRes) {
                renderHighResPreview()
            }
        }
    }

    // ── Export, Print & Calibration ──

    fun defaultOutputName(): String =
        MicroNotesImpositionEngine.buildDefaultOutputName(_uiState.value.sources.firstOrNull()?.displayName, _uiState.value.config)

    fun exportPdf(onReady: (File, String) -> Unit) {
        val state = _uiState.value
        if (state.sheets.isEmpty()) {
            _uiState.update { it.copy(lastError = "Add a PDF first.") }
            return
        }
        exportJob?.cancel()
        exportJob = viewModelScope.launch {
            val fileName = defaultOutputName()
            val outDir = File(getApplication<Application>().cacheDir, "micro_notes_exports").apply { mkdirs() }
            val outFile = File(outDir, "${System.currentTimeMillis()}_$fileName")
            _uiState.update { it.copy(isBusy = true, progressDone = 0, progressTotal = state.stats?.sideCount ?: 1, progressText = "Preparing PDF…") }
            val res = MicroNotesPdfEngine.generateImposedPdf(
                sources = state.sources,
                sheets = state.sheets,
                config = state.config,
                outputFile = outFile,
                onProgress = { done, total, msg ->
                    _uiState.update { it.copy(progressDone = done, progressTotal = total, progressText = msg) }
                }
            )
            _uiState.update { it.copy(isBusy = false, progressText = "") }
            res.onSuccess { onReady(it, fileName) }
                .onFailure { err ->
                    if (err !is CancellationException) {
                        _uiState.update { it.copy(lastError = err.message ?: "Export failed.") }
                    }
                }
        }
    }

    fun exportFrontBackSplitPart(
        frontsPart: Boolean,
        onReady: (File, String) -> Unit
    ) {
        val state = _uiState.value
        if (state.sheets.isEmpty()) {
            _uiState.update { it.copy(lastError = "Add a PDF first.") }
            return
        }
        val sides = if (frontsPart) {
            state.sheets.map { it.front }
        } else {
            state.sheets.mapNotNull { it.back }.filter { side ->
                side.cells.any { it.page != null && !it.page.isBlank }
            }
        }
        if (sides.isEmpty()) {
            _uiState.update { it.copy(lastError = "No back-side pages to export.") }
            return
        }
        val partLabel = if (frontsPart) "FRONT" else "BACK"
        val fileName = MicroNotesImpositionEngine.buildDefaultOutputName(
            state.sources.firstOrNull()?.displayName,
            state.config,
            partSuffix = partLabel
        )
        exportJob?.cancel()
        exportJob = viewModelScope.launch {
            val outDir = File(getApplication<Application>().cacheDir, "micro_notes_exports").apply { mkdirs() }
            val outFile = File(outDir, "${System.currentTimeMillis()}_$fileName")
            _uiState.update {
                it.copy(
                    isBusy = true,
                    progressDone = 0,
                    progressTotal = sides.size,
                    progressText = "Exporting ${partLabel.lowercase()} sheets…"
                )
            }
            val res = MicroNotesPdfEngine.generateImposedPdf(
                sources = state.sources,
                sheets = state.sheets,
                config = state.config,
                outputFile = outFile,
                sidesSubset = sides,
                onProgress = { done, total, msg ->
                    _uiState.update { it.copy(progressDone = done, progressTotal = total, progressText = msg) }
                }
            )
            _uiState.update { it.copy(isBusy = false, progressText = "") }
            res.onSuccess { onReady(it, fileName) }
                .onFailure { err ->
                    if (err !is CancellationException) {
                        _uiState.update { it.copy(lastError = err.message ?: "Export failed.") }
                    }
                }
        }
    }

    fun exportManualDuplexPart(
        frontsPart: Boolean,
        onReady: (File, String) -> Unit
    ) {
        val state = _uiState.value
        if (state.sheets.isEmpty()) return
        val (fronts, backs) = MicroNotesImpositionEngine.buildManualDuplexOrder(
            sheets = state.sheets,
            faceUpFeed = state.config.manualFaceUpFeed
        )
        val sides = if (frontsPart) fronts else backs
        val base = state.sources.firstOrNull()?.displayName?.substringBeforeLast('.') ?: "Dakhale"
        val fileName = if (frontsPart) "$base - Print 1 front sides.pdf" else "$base - Print 2 back sides.pdf"
        val edge = if (state.config.manualFlipEdge == MicroDuplexMode.SHORT_EDGE) "short edge" else "long edge"
        val instructions = if (frontsPart) {
            "1. Print this file (Front sides).\n2. Take the stack out WITHOUT reordering.\n3. Flip the entire stack along the $edge.\n4. Put it back in the tray and print Part 2."
        } else {
            "Part 2: Back sides (${if (state.config.manualFaceUpFeed) "normal order (face-up feed)" else "reverse order"}).\nPrint onto the blank backs of the Part 1 stack."
        }
        exportJob?.cancel()
        exportJob = viewModelScope.launch {
            val outDir = File(getApplication<Application>().cacheDir, "micro_notes_exports").apply { mkdirs() }
            val outFile = File(outDir, "${System.currentTimeMillis()}_$fileName")
            _uiState.update { it.copy(isBusy = true, progressDone = 0, progressTotal = sides.size, progressText = "Building manual duplex PDF…") }
            val res = MicroNotesPdfEngine.generateImposedPdf(
                sources = state.sources,
                sheets = state.sheets,
                config = state.config,
                outputFile = outFile,
                sidesSubset = sides,
                includeInstructionPage = instructions,
                onProgress = { done, total, msg ->
                    _uiState.update { it.copy(progressDone = done, progressTotal = total, progressText = msg) }
                }
            )
            _uiState.update { it.copy(isBusy = false, progressText = "") }
            res.onSuccess { onReady(it, fileName) }
                .onFailure { err ->
                    if (err !is CancellationException) {
                        _uiState.update { it.copy(lastError = err.message ?: "Manual duplex export failed.") }
                    }
                }
        }
    }

    fun printCurrent(onError: (String) -> Unit) {
        exportPdf { file, name ->
            val state = _uiState.value
            val sheet = state.sheets.firstOrNull()?.front
            val isLandscape = (sheet?.sheetWidthPt ?: 0f) > (sheet?.sheetHeightPt ?: 1f)
            val printRes = MicroNotesPrintHelper.printImposedPdf(
                context = getApplication(),
                pdfFile = file,
                jobName = name,
                config = state.config,
                isLandscapeSheet = isLandscape,
                pageCount = state.stats?.sideCount ?: 1
            )
            printRes.onFailure { onError(it.message ?: "Unable to start printing.") }
        }
    }

    fun generateCalibrationTest(onReady: (File, String) -> Unit) {
        viewModelScope.launch {
            val state = _uiState.value
            val sheet = state.sheets.firstOrNull()?.front
            val wMm = if (sheet != null) sheet.sheetWidthPt * 25.4f / 72f else 210f
            val hMm = if (sheet != null) sheet.sheetHeightPt * 25.4f / 72f else 297f
            val outDir = File(getApplication<Application>().cacheDir, "micro_notes_exports").apply { mkdirs() }
            val outFile = File(outDir, "Dakhale_Duplex_Calibration_Test.pdf")
            val res = MicroNotesPdfEngine.generateDuplexCalibrationPdf(outFile, wMm, hMm)
            res.onSuccess { onReady(it, "Dakhale Duplex Calibration Test.pdf") }
                .onFailure { _uiState.update { s -> s.copy(lastError = it.message ?: "Could not create test page.") } }
        }
    }

    fun cancelActiveExport() {
        exportJob?.cancel()
        exportJob = null
        _uiState.update { it.copy(isBusy = false, progressText = "") }
    }

    override fun onCleared() {
        super.onCleared()
        previewJob?.cancel()
        highResJob?.cancel()
        exportJob?.cancel()
        cropJob?.cancel()
        gridThumbJob?.cancel()
        thumbCache.values.forEach { if (!it.isRecycled) it.recycle() }
        thumbCache.clear()
        highResThumbCache.values.forEach { if (!it.isRecycled) it.recycle() }
        highResThumbCache.clear()
        gridThumbCache.values.forEach { if (!it.isRecycled) it.recycle() }
        gridThumbCache.clear()
    }
}
