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
import com.example.micronotes.model.MicroNotesConfig
import com.example.micronotes.model.MicroOutputMode
import com.example.micronotes.model.MicroPageEntry
import com.example.micronotes.model.MicroPreset
import com.example.micronotes.model.MicroScaleMode
import com.example.micronotes.model.MicroSheetPlan
import com.example.micronotes.model.MicroSourceDoc
import com.example.micronotes.model.MicroStats
import com.example.micronotes.model.NormalizedRect
import com.example.micronotes.model.PrinterCalibrationProfile
import com.example.service.PdfSecurityEngine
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
    val currentStep: Int = 0, // 0=Pages, 1=Layout, 2=Sides, 3=Output
    val sources: List<MicroSourceDoc> = emptyList(),
    val pages: List<MicroPageEntry> = emptyList(),
    val config: MicroNotesConfig = MicroNotesConfig(),
    val sheets: List<MicroSheetPlan> = emptyList(),
    val stats: MicroStats? = null,
    val selectedSheetIndex: Int = 0,
    val showBackSide: Boolean = false,
    val showGuides: Boolean = true,
    val actualSizePreview: Boolean = false,
    val previewBitmap: Bitmap? = null,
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
    private var previewJob: Job? = null
    private var exportJob: Job? = null
    private var cropJob: Job? = null

    private val _uiState = MutableStateFlow(
        MicroNotesUiState(
            config = storage.loadLastConfig(),
            userPresets = storage.loadUserPresets(),
            printerProfiles = storage.loadPrinterProfiles(),
            costPerSheet = storage.loadCostPerSheet()
        )
    )
    val uiState: StateFlow<MicroNotesUiState> = _uiState.asStateFlow()

    val allPresets: List<MicroPreset>
        get() = BuiltInMicroPresets.all + _uiState.value.userPresets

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
                val updatedPages = if (replaceExisting) newEntries else _uiState.value.pages + newEntries
                _uiState.update {
                    it.copy(
                        sources = updatedSources,
                        pages = updatedPages,
                        selectedSheetIndex = 0,
                        showBackSide = false,
                        isBusy = false,
                        progressText = "",
                        passwordPrompt = null
                    )
                }
                recomputePlanAndPreview()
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

    fun undo() {
        if (undoStack.isEmpty()) return
        val prev = undoStack.removeLast()
        redoStack.addLast(_uiState.value.pages)
        _uiState.update { it.copy(pages = prev, canUndo = undoStack.isNotEmpty(), canRedo = redoStack.isNotEmpty()) }
        recomputePlanAndPreview()
    }

    fun redo() {
        if (redoStack.isEmpty()) return
        val next = redoStack.removeLast()
        undoStack.addLast(_uiState.value.pages)
        _uiState.update { it.copy(pages = next, canUndo = undoStack.isNotEmpty(), canRedo = redoStack.isNotEmpty()) }
        recomputePlanAndPreview()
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
        val filtered = selected1Based.mapNotNull { basePages.getOrNull(it - 1) }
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
    }

    fun movePage(fromIndex: Int, toIndex: Int) {
        val cur = _uiState.value.pages.toMutableList()
        if (fromIndex !in cur.indices || toIndex !in cur.indices || fromIndex == toIndex) return
        pushUndo(_uiState.value.pages)
        val item = cur.removeAt(fromIndex)
        cur.add(toIndex, item)
        _uiState.update { it.copy(pages = cur) }
        recomputePlanAndPreview()
    }

    fun rotatePage(index: Int) {
        val cur = _uiState.value.pages.toMutableList()
        val target = cur.getOrNull(index) ?: return
        pushUndo(_uiState.value.pages)
        cur[index] = target.copy(extraRotationDeg = (target.extraRotationDeg + 90) % 360)
        _uiState.update { it.copy(pages = cur) }
        recomputePlanAndPreview()
    }

    fun duplicatePage(index: Int) {
        val cur = _uiState.value.pages.toMutableList()
        val target = cur.getOrNull(index) ?: return
        pushUndo(_uiState.value.pages)
        cur.add(index + 1, target.copy(id = "${target.id}_dup_${System.nanoTime()}", isDuplicate = true))
        _uiState.update { it.copy(pages = cur) }
        recomputePlanAndPreview()
    }

    fun insertBlankAfter(index: Int) {
        val cur = _uiState.value.pages.toMutableList()
        val insertPos = (index + 1).coerceIn(0, cur.size)
        pushUndo(_uiState.value.pages)
        cur.add(insertPos, MicroNotesImpositionEngine.blankEntry(System.nanoTime().toInt()))
        _uiState.update { it.copy(pages = cur) }
        recomputePlanAndPreview()
    }

    fun removePage(index: Int) {
        val cur = _uiState.value.pages.toMutableList()
        if (index !in cur.indices) return
        pushUndo(_uiState.value.pages)
        cur.removeAt(index)
        _uiState.update { it.copy(pages = cur) }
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
                _uiState.update { it.copy(pages = keep, isScanningCrops = false) }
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
        _uiState.update { it.copy(showGuides = !it.showGuides) }
        renderSelectedPreview()
    }

    fun toggleActualSize() {
        _uiState.update { it.copy(actualSizePreview = !it.actualSizePreview) }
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
        exportJob?.cancel()
        cropJob?.cancel()
        thumbCache.values.forEach { if (!it.isRecycled) it.recycle() }
        thumbCache.clear()
    }
}
