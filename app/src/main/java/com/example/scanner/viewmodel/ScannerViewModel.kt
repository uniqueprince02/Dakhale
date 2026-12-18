package com.example.scanner.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.media.AudioManager
import android.media.ToneGenerator
import android.net.Uri
import android.os.SystemClock
import androidx.camera.core.ImageProxy
import androidx.exifinterface.media.ExifInterface
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.model.OcrLanguage
import com.example.scanner.detection.DocumentEdgeDetector
import com.example.scanner.export.ScanExportEngine
import com.example.scanner.filters.DocumentFilterEngine
import com.example.scanner.model.AspectPreset
import com.example.scanner.model.CameraAccessState
import com.example.scanner.model.CameraGuidance
import com.example.scanner.model.CropState
import com.example.scanner.model.ExportedScanResult
import com.example.scanner.model.PreviewCropDraft
import com.example.scanner.model.ScanCategoryMode
import com.example.scanner.model.ScanExportFormat
import com.example.scanner.model.ScanExportOptions
import com.example.scanner.model.ScanFilterParams
import com.example.scanner.model.ScanFilterType
import com.example.scanner.model.ScanFlashMode
import com.example.scanner.model.ScanObjectType
import com.example.scanner.model.ScanPipelineDebugData
import com.example.scanner.model.ScanQuad
import com.example.scanner.model.ScanQualityPreset
import com.example.scanner.model.ScannedPage
import com.example.scanner.model.ScannerSessionStorage
import com.example.scanner.model.ScannerStep
import com.example.scanner.perspective.PerspectiveTransformEngine
import com.example.service.FileHelperService
import com.example.service.OcrService
import com.example.ui.components.MessageType
import com.example.watermark.PaperlyWatermarkRenderer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.roundToInt

data class ScannerUiState(
    val step: ScannerStep = ScannerStep.PRE_PERMISSION,
    val cameraAccessState: CameraAccessState = CameraAccessState.CHECKING,
    val cameraErrorDetail: String? = null,
    val isDetectorReady: Boolean = false,
    val showFirstTimeTip: Boolean = true,

    // Live Camera Controls
    val flashMode: ScanFlashMode = ScanFlashMode.OFF,
    val flashEnabled: Boolean = false,
    val hasFlashUnit: Boolean = false,
    val isFrontCamera: Boolean = false,
    val hasFrontCamera: Boolean = false,
    val showGrid: Boolean = true,
    val smartScanEnabled: Boolean = true,
    val scanCategoryMode: ScanCategoryMode = ScanCategoryMode.AUTO,
    val autoCaptureEnabled: Boolean = false,
    val autoCapturePausedByUser: Boolean = false,
    val batchModeEnabled: Boolean = false,
    val batchLastAddedBanner: String? = null,
    val zoomRatio: Float = 1f,
    val minZoomRatio: Float = 1f,
    val maxZoomRatio: Float = 4f,
    val exposureIndex: Int = 0,
    val exposureMinIndex: Int = 0,
    val exposureMaxIndex: Int = 0,
    val defaultFilterType: ScanFilterType = ScanFilterType.AUTO_ENHANCE,

    // Live Detection Overlay
    val liveQuad: ScanQuad? = null,
    val detectedObjectType: ScanObjectType = ScanObjectType.UNKNOWN,
    val analysisAspectRatio: Float? = null,
    val autoCaptureProgress: Float = 0f,
    val guidance: CameraGuidance = CameraGuidance.PLACE_DOC,

    // Multi-page Stack
    val pages: List<ScannedPage> = emptyList(),
    val selectedPageIndex: Int = 0,
    val restoredSessionNotice: Boolean = false,

    // Crop Review
    val cropDraft: PreviewCropDraft? = null,
    val showWarpedPreviewInCrop: Boolean = false,
    val cropLiveWarpedBitmap: Bitmap? = null,

    // Enhance Screen
    val enhanceBeforeBitmap: Bitmap? = null,
    val enhanceAfterBitmap: Bitmap? = null,
    val filterThumbnails: Map<ScanFilterType, Bitmap> = emptyMap(),
    val isApplyingFilter: Boolean = false,
    val extractedOcrPreviewText: String = "",
    val isExtractingOcrText: Boolean = false,

    // Export Screen
    val exportOptions: ScanExportOptions = ScanExportOptions(fileName = "Scan"),
    val exportedResult: ExportedScanResult? = null,

    // Shared Busy / Progress Overlay
    val isBusy: Boolean = false,
    val busyTitle: String = "",
    val busyDetail: String = "",
    val busyProgress: Float? = null,
    val showUnsavedDiscardDialog: Boolean = false
) {
    val hasUnsavedScans: Boolean
        get() = pages.isNotEmpty() || cropDraft != null
}

data class ScannerToastEvent(
    val message: String,
    val type: MessageType = MessageType.INFO
)

class ScannerViewModel(application: Application) : AndroidViewModel(application) {

    private val fileHelper = FileHelperService(application)
    val edgeDetector = DocumentEdgeDetector()
    private val perspectiveEngine = PerspectiveTransformEngine()
    private val filterEngine = DocumentFilterEngine()
    private val ocrService = OcrService()
    private val exportEngine = ScanExportEngine(perspectiveEngine, filterEngine, ocrService)

    private val sessionDir: File by lazy {
        ScannerSessionStorage.getSessionDir(application)
    }

    private val _state = MutableStateFlow(
        ScannerUiState(
            exportOptions = ScanExportOptions(fileName = exportEngine.defaultScanTitle())
        )
    )
    val state: StateFlow<ScannerUiState> = _state.asStateFlow()

    private val _cropState = MutableStateFlow<CropState?>(null)
    val cropState: StateFlow<CropState?> = _cropState.asStateFlow()

    private val _autoCaptureTrigger = Channel<Unit>(Channel.CONFLATED)
    val autoCaptureTrigger = _autoCaptureTrigger.receiveAsFlow()

    private val _toast = Channel<ScannerToastEvent>(Channel.BUFFERED)
    val toast = _toast.receiveAsFlow()

    private val isAnalyzingFrame = AtomicBoolean(false)
    private var lastAnalysisMs = 0L
    private var lastAutoCaptureMs = 0L
    private var lastAutoCapturedQuad: ScanQuad? = null
    private var requirePageChangeBeforeAutoCapture = false

    private var activeTaskJob: Job? = null
    private var filterPreviewJob: Job? = null
    private var filterThumbsJob: Job? = null
    private var cropPreviewJob: Job? = null
    private val fullResUpgradeJobs = LinkedHashMap<String, Job>()
    private var prefsInitialized = false
    private val recentDetectedTypes = ArrayDeque<ScanObjectType>(5)

    init {
        viewModelScope.launch(Dispatchers.Default) {
            DocumentEdgeDetector.ensureOpenCvLoaded()
            val restored = ScannerSessionStorage.loadSnapshot(sessionDir)
            if (restored != null) {
                val (snapshot, restoredPages) = restored
                val restoredAllGoogle = restoredPages.all { it.fromGoogleScanner }
                _state.value = _state.value.copy(
                    isDetectorReady = true,
                    pages = restoredPages,
                    selectedPageIndex = snapshot.selectedPageIndex.coerceIn(0, restoredPages.lastIndex),
                    scanCategoryMode = snapshot.scanCategoryMode,
                    exportOptions = _state.value.exportOptions.copy(
                        format = snapshot.exportFormat,
                        fileName = snapshot.fileName.ifBlank { exportEngine.defaultScanTitle() }
                    ),
                    step = if (restoredAllGoogle) ScannerStep.EXPORT else ScannerStep.ENHANCE,
                    restoredSessionNotice = true
                )
                if (!restoredAllGoogle) {
                    loadEnhancePreviewsForSelectedPage()
                }
            } else {
                _state.value = _state.value.copy(isDetectorReady = true)
            }
        }
    }

    fun applyInitialPreferences(
        categoryModeName: String,
        filterTypeName: String,
        flashModeName: String,
        autoCapture: Boolean
    ) {
        if (prefsInitialized) return
        prefsInitialized = true
        val mode = ScanCategoryMode.entries.firstOrNull { it.name == categoryModeName } ?: ScanCategoryMode.AUTO
        val filter = ScanFilterType.entries.firstOrNull { it.name == filterTypeName } ?: ScanFilterType.AUTO_ENHANCE
        val flash = ScanFlashMode.entries.firstOrNull { it.name == flashModeName } ?: ScanFlashMode.OFF
        _state.value = _state.value.copy(
            scanCategoryMode = mode,
            defaultFilterType = filter,
            flashMode = flash,
            flashEnabled = flash == ScanFlashMode.TORCH || flash == ScanFlashMode.ON,
            autoCaptureEnabled = autoCapture
        )
    }

    fun dismissFirstTimeTip() {
        _state.value = _state.value.copy(showFirstTimeTip = false)
    }

    fun dismissRestoredSessionNotice() {
        _state.value = _state.value.copy(restoredSessionNotice = false)
    }

    fun setCameraAccessState(accessState: CameraAccessState, detail: String? = null) {
        val nextStep = if (accessState == CameraAccessState.READY && _state.value.step == ScannerStep.PRE_PERMISSION) {
            if (_state.value.pages.isNotEmpty() && _state.value.restoredSessionNotice) {
                if (_state.value.pages.all { it.fromGoogleScanner }) ScannerStep.EXPORT else ScannerStep.ENHANCE
            } else {
                ScannerStep.CAMERA
            }
        } else if (accessState == CameraAccessState.PRE_PERMISSION) {
            ScannerStep.PRE_PERMISSION
        } else {
            _state.value.step
        }
        _state.value = _state.value.copy(
            cameraAccessState = accessState,
            cameraErrorDetail = detail,
            step = nextStep
        )
    }

    fun updateHardwareCapabilities(
        hasFlash: Boolean,
        hasFront: Boolean,
        minZoom: Float,
        maxZoom: Float,
        exposureMin: Int = 0,
        exposureMax: Int = 0
    ) {
        val safeMin = minZoom.coerceAtLeast(0.5f)
        val safeMax = maxZoom.coerceAtLeast(safeMin)
        _state.value = _state.value.copy(
            hasFlashUnit = hasFlash,
            hasFrontCamera = hasFront,
            minZoomRatio = safeMin,
            maxZoomRatio = safeMax,
            zoomRatio = _state.value.zoomRatio.coerceIn(safeMin, safeMax),
            exposureMinIndex = exposureMin,
            exposureMaxIndex = exposureMax,
            exposureIndex = _state.value.exposureIndex.coerceIn(exposureMin, exposureMax)
        )
    }

    fun cycleFlashMode(): ScanFlashMode {
        if (!_state.value.hasFlashUnit) return ScanFlashMode.OFF
        val order = ScanFlashMode.entries
        val next = order[(_state.value.flashMode.ordinal + 1) % order.size]
        _state.value = _state.value.copy(
            flashMode = next,
            flashEnabled = next == ScanFlashMode.TORCH || next == ScanFlashMode.ON
        )
        return next
    }

    fun toggleFlash() {
        cycleFlashMode()
    }

    fun setExposureIndex(index: Int) {
        val minE = _state.value.exposureMinIndex
        val maxE = _state.value.exposureMaxIndex
        if (maxE <= minE) return
        _state.value = _state.value.copy(exposureIndex = index.coerceIn(minE, maxE))
    }

    fun toggleFrontBackCamera() {
        if (!_state.value.hasFrontCamera) return
        edgeDetector.resetTracking()
        _state.value = _state.value.copy(
            isFrontCamera = !_state.value.isFrontCamera,
            flashMode = ScanFlashMode.OFF,
            flashEnabled = false,
            liveQuad = null,
            autoCaptureProgress = 0f
        )
    }

    fun toggleGrid() {
        _state.value = _state.value.copy(showGrid = !_state.value.showGrid)
    }

    fun toggleSmartScan() {
        setSmartScanEnabled(!_state.value.smartScanEnabled)
    }

    fun setSmartScanEnabled(enabled: Boolean) {
        edgeDetector.resetTracking()
        recentDetectedTypes.clear()
        requirePageChangeBeforeAutoCapture = false
        val curMode = _state.value.scanCategoryMode
        _state.value = _state.value.copy(
            smartScanEnabled = enabled,
            liveQuad = null,
            autoCaptureProgress = 0f,
            detectedObjectType = if (enabled) (curMode.forcedType ?: ScanObjectType.UNKNOWN) else ScanObjectType.UNKNOWN,
            guidance = if (enabled) CameraGuidance.PLACE_DOC else CameraGuidance.PRO_SCAN_OFF
        )
    }

    fun setScanCategoryMode(mode: ScanCategoryMode) {
        edgeDetector.resetTracking()
        recentDetectedTypes.clear()
        requirePageChangeBeforeAutoCapture = false
        _state.value = _state.value.copy(
            scanCategoryMode = mode,
            detectedObjectType = mode.forcedType ?: ScanObjectType.UNKNOWN,
            autoCaptureProgress = 0f
        )
        persistSnapshotAsync()
    }

    fun toggleAutoCapture(): Boolean {
        val next = !_state.value.autoCaptureEnabled
        if (next && !_state.value.smartScanEnabled) {
            setSmartScanEnabled(true)
        }
        edgeDetector.resetTracking()
        requirePageChangeBeforeAutoCapture = false
        _state.value = _state.value.copy(
            autoCaptureEnabled = next,
            autoCapturePausedByUser = false,
            autoCaptureProgress = 0f
        )
        return next
    }

    fun toggleAutoCapturePause() {
        val st = _state.value
        if (!st.autoCaptureEnabled) {
            // Turn auto-capture on cleanly if currently off
            if (!st.smartScanEnabled) setSmartScanEnabled(true)
            edgeDetector.resetTracking()
            _state.value = _state.value.copy(
                autoCaptureEnabled = true,
                autoCapturePausedByUser = false,
                autoCaptureProgress = 0f
            )
            return
        }
        val nextPaused = !st.autoCapturePausedByUser
        _state.value = st.copy(
            autoCapturePausedByUser = nextPaused,
            autoCaptureProgress = 0f
        )
    }

    fun toggleBatchMode() {
        val next = !_state.value.batchModeEnabled
        requirePageChangeBeforeAutoCapture = false
        _state.value = _state.value.copy(
            batchModeEnabled = next,
            batchLastAddedBanner = null
        )
    }

    fun setZoomRatio(zoom: Float) {
        val clamped = zoom.coerceIn(_state.value.minZoomRatio, _state.value.maxZoomRatio)
        _state.value = _state.value.copy(zoomRatio = clamped)
    }

    /**
     * Throttled live CameraX frame analysis (~9 fps) with blur/glare/low-light gates,
     * 1.2s clockwise auto-capture progression, and duplicate stationary page suppression.
     */
    fun analyzeCameraFrame(imageProxy: ImageProxy) {
        val now = SystemClock.elapsedRealtime()
        if (_state.value.step != ScannerStep.CAMERA ||
            !_state.value.smartScanEnabled ||
            now - lastAnalysisMs < 105L ||
            !isAnalyzingFrame.compareAndSet(false, true)
        ) {
            if (_state.value.step == ScannerStep.CAMERA && !_state.value.smartScanEnabled && _state.value.liveQuad != null) {
                _state.value = _state.value.copy(
                    liveQuad = null,
                    autoCaptureProgress = 0f,
                    guidance = CameraGuidance.PRO_SCAN_OFF
                )
            }
            imageProxy.close()
            return
        }
        lastAnalysisMs = now

        val curState = _state.value
        val isFront = curState.isFrontCamera
        val autoCapActive = curState.autoCaptureEnabled && !curState.autoCapturePausedByUser
        val forcedType = curState.scanCategoryMode.forcedType

        viewModelScope.launch(Dispatchers.Default) {
            try {
                val res = edgeDetector.detectFromImageProxy(
                    imageProxy = imageProxy,
                    isFrontCamera = isFront,
                    forcedType = forcedType
                )
                val (smoothed, rawStableFrames) = edgeDetector.updateSmoothedQuad(res.quad)

                // Batch duplicate page suppression: reset lock once document leaves frame or moves notably
                if (requirePageChangeBeforeAutoCapture) {
                    if (smoothed == null || !edgeDetector.isSameDocumentPose(smoothed, lastAutoCapturedQuad, maxCornerDiff = 0.065f)) {
                        requirePageChangeBeforeAutoCapture = false
                    }
                }

                val stableType = if (forcedType != null) {
                    forcedType
                } else if (res.quad != null && res.objectType != ScanObjectType.UNKNOWN) {
                    recentDetectedTypes.addLast(res.objectType)
                    while (recentDetectedTypes.size > 4) recentDetectedTypes.removeFirst()
                    recentDetectedTypes.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key ?: res.objectType
                } else if (smoothed == null) {
                    recentDetectedTypes.clear()
                    ScanObjectType.UNKNOWN
                } else {
                    _state.value.detectedObjectType
                }

                val neededFrames = 11 // ~1.2 seconds at ~9 fps
                val minFilledFrac = if (stableType == ScanObjectType.ID_CARD || stableType == ScanObjectType.BUSINESS_CARD) {
                    0.075f
                } else {
                    0.15f
                }
                val qualityReadyForAuto = !res.isBlurry &&
                    (res.areaFraction == 0f || res.areaFraction >= minFilledFrac) &&
                    !requirePageChangeBeforeAutoCapture

                val effectiveStable = if (qualityReadyForAuto) rawStableFrames else minOf(rawStableFrames, 2)
                val autoProgress = if (autoCapActive && smoothed != null && !requirePageChangeBeforeAutoCapture) {
                    (effectiveStable.toFloat() / neededFrames).coerceIn(0f, 1f)
                } else 0f

                val guidance = when {
                    !_state.value.smartScanEnabled -> CameraGuidance.PRO_SCAN_OFF
                    res.isLowLight && _state.value.flashMode == ScanFlashMode.OFF -> CameraGuidance.LOW_LIGHT
                    smoothed == null -> CameraGuidance.PLACE_DOC
                    res.hasGlare -> CameraGuidance.REDUCE_GLARE
                    res.areaFraction in 0.01f..minFilledFrac -> CameraGuidance.MOVE_CLOSER
                    res.isBlurry -> CameraGuidance.HOLD_STEADY
                    autoCapActive && effectiveStable in 2 until neededFrames -> CameraGuidance.HOLD_STEADY
                    else -> CameraGuidance.DOC_DETECTED
                }

                _state.value = _state.value.copy(
                    liveQuad = smoothed,
                    detectedObjectType = stableType,
                    analysisAspectRatio = res.analysisAspectRatio ?: _state.value.analysisAspectRatio,
                    autoCaptureProgress = autoProgress,
                    guidance = guidance
                )

                if (autoCapActive &&
                    _state.value.smartScanEnabled &&
                    smoothed != null &&
                    qualityReadyForAuto &&
                    effectiveStable >= neededFrames &&
                    now - lastAutoCaptureMs > 2500L &&
                    !_state.value.isBusy
                ) {
                    lastAutoCaptureMs = now
                    lastAutoCapturedQuad = smoothed
                    requirePageChangeBeforeAutoCapture = _state.value.batchModeEnabled
                    edgeDetector.resetTracking()
                    _autoCaptureTrigger.trySend(Unit)
                }
            } finally {
                imageProxy.close()
                isAnalyzingFrame.set(false)
            }
        }
    }

    fun playShutterFeedback() {
        runCatching {
            val tg = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 70)
            tg.startTone(ToneGenerator.TONE_PROP_BEEP, 90)
            viewModelScope.launch {
                delay(180)
                tg.release()
            }
        }
    }

    fun createCaptureTempFile(): File {
        if (!sessionDir.exists()) sessionDir.mkdirs()
        return File(sessionDir, "raw_${UUID.randomUUID().toString().take(8)}.jpg")
    }

    /**
     * Called when camera finishes capturing a full-resolution JPEG file.
     * Re-detects/refines corners on the full oriented frame before perspective flattening.
     */
    fun onPhotoCaptured(rawFile: File, liveHintQuad: ScanQuad? = _state.value.liveQuad) {
        playShutterFeedback()
        viewModelScope.launch {
            if (_state.value.batchModeEnabled) {
                addBatchCapturedPage(rawFile, liveHintQuad)
            } else {
                processSingleCapturedFile(rawFile, liveHintQuad)
            }
        }
    }

    /**
     * Imports external images from "Scan with Dakhale" intent or gallery.
     * Detects corners + flattens + Clean Scans directly into the Review screen.
     */
    fun importSharedUrisToScanner(uris: List<Uri>) {
        if (uris.isEmpty()) return
        onGalleryImagesPicked(uris, forceDirectToReview = true)
    }

    /**
     * Imports pages already scanned, cropped, and styled by the Google ML Kit Document Scanner.
     * Strictly pass-through: does NOT run Dakhale edge detection, perspective straightening,
     * border trimming, or auto-enhancement filters, and lands directly on the Export step.
     */
    fun importGoogleScannedPages(uris: List<Uri>) {
        if (uris.isEmpty()) return
        cancelActiveTask()
        activeTaskJob = viewModelScope.launch {
            _state.value = _state.value.copy(
                isBusy = true,
                busyTitle = "Importing scanned pages",
                busyDetail = "Preparing ${uris.size} page(s)...",
                busyProgress = null
            )
            try {
                val newPages = withContext(Dispatchers.IO) {
                    val out = mutableListOf<ScannedPage>()
                    uris.forEachIndexed { idx, uri ->
                        _state.value = _state.value.copy(
                            busyDetail = "Adding page ${idx + 1} of ${uris.size}...",
                            busyProgress = (idx + 1).toFloat() / uris.size
                        )
                        val stableRaw = if (uri.scheme == "file" && !uri.path.isNullOrBlank()) {
                            copyToSessionDir(File(uri.path!!))
                        } else {
                            val info = fileHelper.inspectUri(uri)
                            val rawTmp = fileHelper.copyUriToTempFile(uri, info.name)
                            copyToSessionDir(rawTmp).also { copied ->
                                if (rawTmp.absolutePath != copied.absolutePath) {
                                    runCatching { rawTmp.delete() }
                                }
                            }
                        }

                        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        BitmapFactory.decodeFile(stableRaw.absolutePath, boundsOpts)
                        val orientation = runCatching {
                            ExifInterface(stableRaw.absolutePath).getAttributeInt(
                                ExifInterface.TAG_ORIENTATION,
                                ExifInterface.ORIENTATION_NORMAL
                            )
                        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
                        val swapDims = orientation == ExifInterface.ORIENTATION_ROTATE_90 ||
                            orientation == ExifInterface.ORIENTATION_ROTATE_270 ||
                            orientation == ExifInterface.ORIENTATION_TRANSPOSE ||
                            orientation == ExifInterface.ORIENTATION_TRANSVERSE
                        val w = if (swapDims) boundsOpts.outHeight else boundsOpts.outWidth
                        val h = if (swapDims) boundsOpts.outWidth else boundsOpts.outHeight

                        out.add(
                            ScannedPage(
                                rawFile = stableRaw,
                                quad = ScanQuad.FULL,
                                lastAutoOrFullQuad = ScanQuad.FULL,
                                userEditedCrop = true,
                                aspectPreset = AspectPreset.AUTO,
                                detectedObjectType = ScanObjectType.DOCUMENT,
                                rotationDegrees = 0,
                                filterParams = ScanFilterParams.PASS_THROUGH,
                                croppedPreviewFile = null,
                                enhancedPreviewFile = null,
                                fullEnhancedFile = null,
                                widthPx = w.coerceAtLeast(0),
                                heightPx = h.coerceAtLeast(0),
                                fromGoogleScanner = true
                            )
                        )
                    }
                    out
                }

                val updated = _state.value.pages + newPages
                _state.value = _state.value.copy(
                    isBusy = false,
                    pages = updated,
                    selectedPageIndex = (updated.size - 1).coerceAtLeast(0),
                    exportedResult = null,
                    step = ScannerStep.EXPORT
                )
                persistSnapshotAsync()
            } catch (_: CancellationException) {
                // Cancelled cleanly
            } catch (e: Exception) {
                _toast.trySend(ScannerToastEvent(e.message ?: "Failed to import scanned pages.", MessageType.ERROR))
            } finally {
                _state.value = _state.value.copy(isBusy = false)
            }
        }
    }

    fun onGalleryImagesPicked(uris: List<Uri>, forceDirectToReview: Boolean = false) {
        if (uris.isEmpty()) return
        cancelActiveTask()
        activeTaskJob = viewModelScope.launch {
            _state.value = _state.value.copy(
                isBusy = true,
                busyTitle = "Importing images",
                busyDetail = "Preparing ${uris.size} photo(s)...",
                busyProgress = null
            )
            try {
                if (uris.size == 1 && _state.value.pages.isEmpty() && !_state.value.batchModeEnabled && !forceDirectToReview) {
                    val info = fileHelper.inspectUri(uris.first())
                    val raw = fileHelper.copyUriToTempFile(uris.first(), info.name)
                    val stableRaw = copyToSessionDir(raw)
                    _state.value = _state.value.copy(isBusy = false)
                    openCropReviewForNewFile(stableRaw)
                } else {
                    val newPages = mutableListOf<ScannedPage>()
                    val smartEnabled = _state.value.smartScanEnabled
                    val forcedType = _state.value.scanCategoryMode.forcedType
                    val defaultFilter = _state.value.defaultFilterType

                    uris.forEachIndexed { idx, uri ->
                        _state.value = _state.value.copy(
                            busyDetail = "Detecting & cleaning page ${idx + 1}/${uris.size}...",
                            busyProgress = (idx + 1).toFloat() / uris.size
                        )
                        val info = fileHelper.inspectUri(uri)
                        val rawTmp = fileHelper.copyUriToTempFile(uri, info.name)
                        val stableRaw = copyToSessionDir(rawTmp)
                        val oriented = perspectiveEngine.loadOrientedBitmap(stableRaw, 0, 1600)
                        val det = try {
                            if (smartEnabled) edgeDetector.detectFromBitmap(oriented, forcedType = forcedType) else null
                        } finally {
                            oriented.recycle()
                        }
                        val quad = det?.quad ?: ScanQuad.FULL
                        val objType = det?.objectType ?: forcedType ?: ScanObjectType.DOCUMENT
                        val preset = if (objType == ScanObjectType.ID_CARD) AspectPreset.ID_CARD else AspectPreset.AUTO
                        val recommendedFilter = if (objType == ScanObjectType.WHITEBOARD) ScanFilterType.WHITEBOARD else defaultFilter
                        val page = buildProcessedPage(
                            rawFile = stableRaw,
                            quad = quad,
                            lastAutoOrFullQuad = quad,
                            userEditedCrop = false,
                            aspectPreset = preset,
                            detectedObjectType = objType,
                            rotationDegrees = 0,
                            filterParams = ScanFilterParams(
                                filterType = recommendedFilter,
                                enhanceEnabled = true,
                                dewarpCurved = objType == ScanObjectType.BOOK
                            ),
                            applySafeEdgeInset = (det?.quad != null)
                        )
                        newPages.add(page)
                    }
                    val updated = _state.value.pages + newPages
                    val targetIdx = (updated.size - 1).coerceAtLeast(0)
                    _state.value = _state.value.copy(
                        isBusy = false,
                        pages = updated,
                        selectedPageIndex = targetIdx,
                        step = ScannerStep.ENHANCE
                    )
                    persistSnapshotAsync()
                    loadEnhancePreviewsForSelectedPage()
                    newPages.forEach { scheduleFullResUpgrade(it.id) }
                }
            } catch (_: CancellationException) {
                // Cancelled cleanly
            } catch (e: Exception) {
                _toast.trySend(ScannerToastEvent(e.message ?: "Failed to import gallery images.", MessageType.ERROR))
            } finally {
                _state.value = _state.value.copy(isBusy = false)
            }
        }
    }

    private fun copyToSessionDir(srcFile: File): File {
        if (srcFile.parentFile?.absolutePath == sessionDir.absolutePath) return srcFile
        if (!sessionDir.exists()) sessionDir.mkdirs()
        val dst = File(sessionDir, "raw_${UUID.randomUUID().toString().take(8)}.jpg")
        srcFile.copyTo(dst, overwrite = true)
        return dst
    }

    private suspend fun addBatchCapturedPage(rawFile: File, liveHintQuad: ScanQuad?) {
        _state.value = _state.value.copy(
            isBusy = true,
            busyTitle = "Processing page",
            busyDetail = "Refining corners & cleaning page...",
            busyProgress = null
        )
        try {
            val smartEnabled = _state.value.smartScanEnabled
            val forcedType = _state.value.scanCategoryMode.forcedType
            val oriented = perspectiveEngine.loadOrientedBitmap(rawFile, 0, 1600)
            val det = try {
                if (smartEnabled) edgeDetector.refineCornersOnFullRes(oriented, liveHintQuad, forcedType) else null
            } finally {
                oriented.recycle()
            }
            val quad = if (smartEnabled) (det?.quad ?: liveHintQuad ?: ScanQuad.DEFAULT_INSET) else ScanQuad.FULL
            val objType = det?.objectType ?: forcedType ?: ScanObjectType.DOCUMENT
            val preset = if (objType == ScanObjectType.ID_CARD) AspectPreset.ID_CARD else AspectPreset.AUTO
            val chosenFilter = if (objType == ScanObjectType.WHITEBOARD) ScanFilterType.WHITEBOARD else _state.value.defaultFilterType
            val page = buildProcessedPage(
                rawFile = rawFile,
                quad = quad,
                lastAutoOrFullQuad = quad,
                userEditedCrop = false,
                aspectPreset = preset,
                detectedObjectType = objType,
                rotationDegrees = 0,
                filterParams = ScanFilterParams(
                    filterType = chosenFilter,
                    enhanceEnabled = true,
                    dewarpCurved = objType == ScanObjectType.BOOK
                ),
                applySafeEdgeInset = smartEnabled && (quad != ScanQuad.FULL)
            )
            val nextPages = _state.value.pages + page
            val badgeText = "Page ${nextPages.size}"
            _state.value = _state.value.copy(
                pages = nextPages,
                selectedPageIndex = nextPages.lastIndex,
                batchLastAddedBanner = badgeText,
                isBusy = false
            )
            persistSnapshotAsync()
            scheduleFullResUpgrade(page.id)
            viewModelScope.launch {
                delay(1800)
                if (_state.value.batchLastAddedBanner == badgeText) {
                    _state.value = _state.value.copy(batchLastAddedBanner = null)
                }
            }
        } catch (e: Exception) {
            _state.value = _state.value.copy(isBusy = false)
            _toast.trySend(ScannerToastEvent(e.message ?: "Could not process captured page.", MessageType.ERROR))
        }
    }

    /**
     * Single-page capture: when Pro Scan detects a confident document quad, refine corners at high res,
     * warp & Clean Scan directly to the Result/Review screen (matching Google Files), with Re-crop available.
     * Otherwise (Pro Off or no edge lock), open the manual Corner Editor directly.
     */
    private suspend fun processSingleCapturedFile(rawFile: File, liveHintQuad: ScanQuad?) {
        val smartEnabled = _state.value.smartScanEnabled
        if (!smartEnabled) {
            openCropReviewForNewFile(rawFile, liveHintQuad = null)
            return
        }

        val forcedType = _state.value.scanCategoryMode.forcedType
        _state.value = _state.value.copy(
            isBusy = true,
            busyTitle = "Cleaning scan",
            busyDetail = "Detecting corners & flattening page...",
            busyProgress = null
        )
        try {
            val previewBmp = perspectiveEngine.loadOrientedBitmap(rawFile, 0, 1600)
            val det = try {
                edgeDetector.refineCornersOnFullRes(previewBmp, liveHintQuad, forcedType)
            } finally {
                if (!previewBmp.isRecycled) previewBmp.recycle()
            }

            val finalQuad = det.quad ?: liveHintQuad
            if (finalQuad == null) {
                // No confident edge found -> let user manually drag corners on original photo
                _state.value = _state.value.copy(isBusy = false)
                openCropReviewForNewFile(rawFile, liveHintQuad = null)
                return
            }

            val objType = det.objectType
            val preset = if (objType == ScanObjectType.ID_CARD && det.objectConfidence >= 0.7f) {
                AspectPreset.ID_CARD
            } else {
                AspectPreset.AUTO
            }
            val filter = if (objType == ScanObjectType.WHITEBOARD) ScanFilterType.WHITEBOARD else _state.value.defaultFilterType
            val built = buildProcessedPage(
                rawFile = rawFile,
                quad = finalQuad,
                lastAutoOrFullQuad = finalQuad,
                userEditedCrop = false,
                aspectPreset = preset,
                detectedObjectType = objType,
                rotationDegrees = 0,
                filterParams = ScanFilterParams(
                    filterType = filter,
                    enhanceEnabled = true,
                    dewarpCurved = objType == ScanObjectType.BOOK
                ),
                applySafeEdgeInset = true
            )
            val updated = _state.value.pages + built
            _state.value = _state.value.copy(
                isBusy = false,
                pages = updated,
                selectedPageIndex = updated.lastIndex,
                step = ScannerStep.ENHANCE
            )
            persistSnapshotAsync()
            loadEnhancePreviewsForSelectedPage()
            // Progressive background upgrade: refine corners on full-res raw photo + warp/clean up to 3600px lossless PNG
            scheduleFullResUpgrade(built.id)
        } catch (e: Exception) {
            _state.value = _state.value.copy(isBusy = false)
            _toast.trySend(ScannerToastEvent(e.message ?: "Failed to process scan.", MessageType.ERROR))
        }
    }

    private suspend fun openCropReviewForNewFile(rawFile: File, liveHintQuad: ScanQuad? = null) {
        val smartEnabled = _state.value.smartScanEnabled
        val forcedType = _state.value.scanCategoryMode.forcedType
        _state.value = _state.value.copy(
            isBusy = true,
            busyTitle = if (smartEnabled) "Analyzing scan" else "Loading photo",
            busyDetail = if (smartEnabled) "Detecting edges & identifying object..." else "Preparing manual crop...",
            busyProgress = null
        )
        try {
            val previewBmp = perspectiveEngine.loadOrientedBitmap(rawFile, 0, 1440)
            val det = if (smartEnabled) {
                edgeDetector.refineCornersOnFullRes(previewBmp, liveHintQuad, forcedType)
            } else {
                null
            }
            val detectedQuad = if (smartEnabled) {
                det?.quad ?: liveHintQuad ?: ScanQuad.DEFAULT_INSET
            } else {
                ScanQuad.FULL
            }
            val initialType = if (smartEnabled) {
                det?.objectType ?: forcedType ?: _state.value.detectedObjectType
            } else {
                forcedType ?: ScanObjectType.UNKNOWN
            }
            val initialConf = det?.objectConfidence ?: 0f
            val initialPreset = if (smartEnabled && initialType == ScanObjectType.ID_CARD && initialConf >= 0.7f) {
                AspectPreset.ID_CARD
            } else {
                AspectPreset.AUTO
            }

            val initialCropState = CropState.fromNormalizedQuad(
                quad = detectedQuad,
                imageWidthPx = previewBmp.width.toFloat(),
                imageHeightPx = previewBmp.height.toFloat(),
                userEdited = false,
                aspectLocked = false,
                fixedRatioWidthOverHeight = initialPreset.ratioWidthOverHeight
            )
            _cropState.value = initialCropState

            _state.value = _state.value.copy(
                isBusy = false,
                step = ScannerStep.CROP_REVIEW,
                showWarpedPreviewInCrop = false,
                cropLiveWarpedBitmap = null,
                cropDraft = PreviewCropDraft(
                    rawFile = rawFile,
                    previewBitmap = previewBmp,
                    quad = detectedQuad,
                    cropState = initialCropState,
                    lastAutoOrFullQuad = detectedQuad,
                    rotationDegrees = 0,
                    aspectPreset = initialPreset,
                    aspectLocked = false,
                    userEdited = false,
                    cropResetRevision = 0,
                    detectedObjectType = initialType,
                    objectConfidence = initialConf,
                    editingPageId = null
                )
            )
        } catch (e: Exception) {
            _state.value = _state.value.copy(isBusy = false)
            _toast.trySend(ScannerToastEvent(e.message ?: "Failed to inspect captured image.", MessageType.ERROR))
        }
    }

    /**
     * Re-opens the original uncropped photo with preserved manual corners (never re-runs auto-detection).
     */
    fun openCropReviewForExistingPage(index: Int) {
        val page = _state.value.pages.getOrNull(index) ?: return
        viewModelScope.launch {
            _state.value = _state.value.copy(
                selectedPageIndex = index,
                isBusy = true,
                busyTitle = "Loading corners",
                busyDetail = "Opening original uncropped frame..."
            )
            try {
                val previewBmp = perspectiveEngine.loadOrientedBitmap(
                    page.rawFile,
                    page.rotationDegrees,
                    1440
                )
                val lastRefQuad = page.lastAutoOrFullQuad ?: page.quad
                val restoredCropState = CropState.fromNormalizedQuad(
                    quad = page.quad,
                    imageWidthPx = previewBmp.width.toFloat(),
                    imageHeightPx = previewBmp.height.toFloat(),
                    userEdited = true,
                    aspectLocked = false,
                    fixedRatioWidthOverHeight = page.aspectPreset.ratioWidthOverHeight
                )
                _cropState.value = restoredCropState
                _state.value = _state.value.copy(
                    isBusy = false,
                    step = ScannerStep.CROP_REVIEW,
                    showWarpedPreviewInCrop = false,
                    cropLiveWarpedBitmap = null,
                    cropDraft = PreviewCropDraft(
                        rawFile = page.rawFile,
                        previewBitmap = previewBmp,
                        quad = page.quad,
                        cropState = restoredCropState,
                        lastAutoOrFullQuad = lastRefQuad,
                        rotationDegrees = page.rotationDegrees,
                        aspectPreset = page.aspectPreset,
                        aspectLocked = false,
                        userEdited = true,
                        cropResetRevision = 0,
                        detectedObjectType = page.detectedObjectType,
                        editingPageId = page.id
                    )
                )
            } catch (e: Exception) {
                _state.value = _state.value.copy(isBusy = false)
                _toast.trySend(ScannerToastEvent(e.message ?: "Unable to re-open page crop.", MessageType.ERROR))
            }
        }
    }

    fun updateCropStateDuringDrag(updated: CropState) {
        _cropState.value = updated
    }

    fun commitCropState(finalState: CropState? = _cropState.value) {
        val draft = _state.value.cropDraft ?: return
        val resolved = finalState ?: return
        _cropState.value = resolved
        _state.value = _state.value.copy(
            cropDraft = draft.copy(
                cropState = resolved,
                quad = resolved.toNormalizedQuad(),
                userEdited = resolved.userEdited,
                aspectLocked = resolved.aspectLocked
            )
        )
        if (_state.value.showWarpedPreviewInCrop) {
            refreshLiveWarpedCropPreview()
        }
    }

    fun setCropAspectPreset(preset: AspectPreset) {
        val draft = _state.value.cropDraft ?: return
        val currentCrop = _cropState.value ?: draft.cropState
        val shouldUnlock = preset == AspectPreset.AUTO
        val nextLocked = if (shouldUnlock) false else draft.aspectLocked
        val nextCrop = currentCrop?.let {
            if (shouldUnlock) {
                it.withAspectLock(locked = false, ratioWidthOverHeight = null)
            } else if (nextLocked) {
                it.withAspectLock(locked = true, ratioWidthOverHeight = preset.ratioWidthOverHeight)
            } else {
                it.copy(aspectLocked = false, fixedRatioWidthOverHeight = preset.ratioWidthOverHeight)
            }
        }
        if (nextCrop != null) _cropState.value = nextCrop
        _state.value = _state.value.copy(
            cropDraft = draft.copy(
                aspectPreset = preset,
                aspectLocked = nextLocked,
                cropState = nextCrop,
                quad = nextCrop?.toNormalizedQuad() ?: draft.quad,
                userEdited = nextCrop?.userEdited ?: draft.userEdited,
                cropResetRevision = if (nextLocked && !shouldUnlock) draft.cropResetRevision + 1 else draft.cropResetRevision
            )
        )
        if (_state.value.showWarpedPreviewInCrop) refreshLiveWarpedCropPreview()
    }

    fun toggleAspectLock() {
        val draft = _state.value.cropDraft ?: return
        val currentCrop = _cropState.value ?: draft.cropState ?: return
        val targetLocked = !draft.aspectLocked
        val ratio = if (targetLocked) {
            draft.aspectPreset.ratioWidthOverHeight ?: run {
                val pts = currentCrop.corners()
                val w = (pts.maxOf { it.x } - pts.minOf { it.x }).coerceAtLeast(1f)
                val h = (pts.maxOf { it.y } - pts.minOf { it.y }).coerceAtLeast(1f)
                w / h
            }
        } else {
            draft.aspectPreset.ratioWidthOverHeight
        }
        val nextCrop = currentCrop.withAspectLock(locked = targetLocked, ratioWidthOverHeight = ratio)
        _cropState.value = nextCrop
        _state.value = _state.value.copy(
            cropDraft = draft.copy(
                aspectLocked = targetLocked,
                cropState = nextCrop,
                quad = nextCrop.toNormalizedQuad(),
                userEdited = nextCrop.userEdited,
                cropResetRevision = draft.cropResetRevision + 1
            )
        )
        if (_state.value.showWarpedPreviewInCrop) refreshLiveWarpedCropPreview()
    }

    fun setCropObjectType(objectType: ScanObjectType) {
        val draft = _state.value.cropDraft ?: return
        val currentCrop = _cropState.value ?: draft.cropState
        val nextPreset = when (objectType) {
            ScanObjectType.ID_CARD -> AspectPreset.ID_CARD
            ScanObjectType.BUSINESS_CARD -> AspectPreset.BUSINESS_CARD
            ScanObjectType.RECEIPT -> AspectPreset.RECEIPT
            else -> draft.aspectPreset
        }
        val nextCrop = currentCrop?.copy(fixedRatioWidthOverHeight = nextPreset.ratioWidthOverHeight)
        if (nextCrop != null) _cropState.value = nextCrop
        _state.value = _state.value.copy(
            cropDraft = draft.copy(
                detectedObjectType = objectType,
                aspectPreset = nextPreset,
                cropState = nextCrop,
                quad = nextCrop?.toNormalizedQuad() ?: draft.quad,
                userEdited = nextCrop?.userEdited ?: draft.userEdited,
                objectConfidence = 1f
            )
        )
        if (_state.value.showWarpedPreviewInCrop) refreshLiveWarpedCropPreview()
    }

    fun reAutoDetectCropCorners() {
        val draft = _state.value.cropDraft ?: return
        val bmp = draft.previewBitmap ?: return
        viewModelScope.launch {
            val forcedType = _state.value.scanCategoryMode.forcedType
            val res = edgeDetector.detectFromBitmap(bmp, forcedType = forcedType)
            val newQuad = res.quad ?: ScanQuad.DEFAULT_INSET
            val nextCrop = CropState.fromNormalizedQuad(
                quad = newQuad,
                imageWidthPx = bmp.width.toFloat(),
                imageHeightPx = bmp.height.toFloat(),
                userEdited = false,
                aspectLocked = false,
                fixedRatioWidthOverHeight = draft.aspectPreset.ratioWidthOverHeight
            )
            _cropState.value = nextCrop
            _state.value = _state.value.copy(
                cropDraft = draft.copy(
                    quad = newQuad,
                    cropState = nextCrop,
                    lastAutoOrFullQuad = newQuad,
                    aspectLocked = false,
                    userEdited = false,
                    cropResetRevision = draft.cropResetRevision + 1,
                    detectedObjectType = if (res.quad != null) res.objectType else draft.detectedObjectType,
                    objectConfidence = res.objectConfidence
                )
            )
            if (res.quad == null) {
                _toast.trySend(ScannerToastEvent("No sharp edge found — drag corners manually", MessageType.INFO))
            }
            if (_state.value.showWarpedPreviewInCrop) refreshLiveWarpedCropPreview()
        }
    }

    fun setCropFullImage() {
        val draft = _state.value.cropDraft ?: return
        val bmp = draft.previewBitmap
        val nextCrop = if (bmp != null) {
            CropState.fromNormalizedQuad(
                quad = ScanQuad.FULL,
                imageWidthPx = bmp.width.toFloat(),
                imageHeightPx = bmp.height.toFloat(),
                userEdited = false,
                aspectLocked = false,
                fixedRatioWidthOverHeight = draft.aspectPreset.ratioWidthOverHeight
            )
        } else null
        if (nextCrop != null) _cropState.value = nextCrop
        _state.value = _state.value.copy(
            cropDraft = draft.copy(
                quad = ScanQuad.FULL,
                cropState = nextCrop,
                lastAutoOrFullQuad = ScanQuad.FULL,
                aspectLocked = false,
                userEdited = false,
                cropResetRevision = draft.cropResetRevision + 1
            )
        )
        if (_state.value.showWarpedPreviewInCrop) refreshLiveWarpedCropPreview()
    }

    fun resetCropToLastAutoOrFull() {
        val draft = _state.value.cropDraft ?: return
        val bmp = draft.previewBitmap
        val targetQuad = draft.lastAutoOrFullQuad
        val nextCrop = if (bmp != null) {
            CropState.fromNormalizedQuad(
                quad = targetQuad,
                imageWidthPx = bmp.width.toFloat(),
                imageHeightPx = bmp.height.toFloat(),
                userEdited = false,
                aspectLocked = false,
                fixedRatioWidthOverHeight = draft.aspectPreset.ratioWidthOverHeight
            )
        } else null
        if (nextCrop != null) _cropState.value = nextCrop
        _state.value = _state.value.copy(
            cropDraft = draft.copy(
                quad = targetQuad,
                cropState = nextCrop,
                aspectLocked = false,
                userEdited = false,
                cropResetRevision = draft.cropResetRevision + 1
            )
        )
        if (_state.value.showWarpedPreviewInCrop) refreshLiveWarpedCropPreview()
    }

    fun rotateCropDraft90Cw() {
        val draft = _state.value.cropDraft ?: return
        val activeCrop = _cropState.value ?: draft.cropState
        viewModelScope.launch {
            val nextRot = (draft.rotationDegrees + 90) % 360
            val nextBmp = perspectiveEngine.loadOrientedBitmap(draft.rawFile, nextRot, 1440)
            val rotatedRefQuad = perspectiveEngine.rotateQuad90Cw(draft.lastAutoOrFullQuad)
            val rotatedQuad = activeCrop?.toNormalizedQuad()?.let { perspectiveEngine.rotateQuad90Cw(it) }
                ?: perspectiveEngine.rotateQuad90Cw(draft.quad)
            val nextCrop = CropState.fromNormalizedQuad(
                quad = rotatedQuad,
                imageWidthPx = nextBmp.width.toFloat(),
                imageHeightPx = nextBmp.height.toFloat(),
                userEdited = activeCrop?.userEdited ?: draft.userEdited,
                aspectLocked = activeCrop?.aspectLocked ?: draft.aspectLocked,
                fixedRatioWidthOverHeight = draft.aspectPreset.ratioWidthOverHeight
            )
            _cropState.value = nextCrop
            _state.value = _state.value.copy(
                cropDraft = draft.copy(
                    previewBitmap = nextBmp,
                    rotationDegrees = nextRot,
                    quad = rotatedQuad,
                    cropState = nextCrop,
                    lastAutoOrFullQuad = rotatedRefQuad,
                    cropResetRevision = draft.cropResetRevision + 1
                )
            )
            if (_state.value.showWarpedPreviewInCrop) refreshLiveWarpedCropPreview()
        }
    }

    fun toggleCropWarpedPreview() {
        commitCropState()
        val next = !_state.value.showWarpedPreviewInCrop
        _state.value = _state.value.copy(showWarpedPreviewInCrop = next)
        if (next) refreshLiveWarpedCropPreview()
    }

    private fun refreshLiveWarpedCropPreview() {
        val draft = _state.value.cropDraft ?: return
        val src = draft.previewBitmap ?: return
        val liveQuad = _cropState.value?.toNormalizedQuad() ?: draft.quad
        cropPreviewJob?.cancel()
        cropPreviewJob = viewModelScope.launch {
            val warped = perspectiveEngine.warpPerspective(
                sourceBitmap = src,
                quad = liveQuad,
                aspectPreset = draft.aspectPreset,
                maxOutputLongSide = 960
            )
            _state.value = _state.value.copy(cropLiveWarpedBitmap = warped)
        }
    }

    fun retakeFromCropReview() {
        val draft = _state.value.cropDraft
        if (draft?.editingPageId == null && draft?.rawFile != null) {
            val path = draft.rawFile.absolutePath
            if (_state.value.pages.none { it.rawFile.absolutePath == path }) {
                draft.rawFile.delete()
            }
        }
        _cropState.value = null
        _state.value = _state.value.copy(
            cropDraft = null,
            cropLiveWarpedBitmap = null,
            showWarpedPreviewInCrop = false,
            step = if (draft?.editingPageId != null) ScannerStep.ENHANCE else ScannerStep.CAMERA
        )
    }

    fun confirmCropAndProceedToEnhance() {
        commitCropState()
        val draft = _state.value.cropDraft ?: return
        val finalQuad = _cropState.value?.toNormalizedQuad() ?: draft.quad
        cancelActiveTask()
        activeTaskJob = viewModelScope.launch {
            _state.value = _state.value.copy(
                isBusy = true,
                busyTitle = "Straightening page",
                busyDetail = "Applying perspective correction & auto enhance...",
                busyProgress = 0.45f
            )
            try {
                val existingIdx = draft.editingPageId?.let { id ->
                    _state.value.pages.indexOfFirst { it.id == id }
                } ?: -1
                val existingPage = if (existingIdx >= 0) _state.value.pages[existingIdx] else null

                val filterForPage = existingPage?.filterParams ?: ScanFilterParams(
                    filterType = if (draft.detectedObjectType == ScanObjectType.WHITEBOARD) {
                        ScanFilterType.WHITEBOARD
                    } else {
                        _state.value.defaultFilterType
                    },
                    enhanceEnabled = true,
                    dewarpCurved = draft.detectedObjectType == ScanObjectType.BOOK
                )

                val built = buildProcessedPage(
                    rawFile = draft.rawFile,
                    quad = finalQuad,
                    lastAutoOrFullQuad = draft.lastAutoOrFullQuad,
                    userEditedCrop = draft.userEdited,
                    aspectPreset = draft.aspectPreset,
                    detectedObjectType = draft.detectedObjectType,
                    rotationDegrees = draft.rotationDegrees,
                    filterParams = filterForPage,
                    existingId = existingPage?.id,
                    applySafeEdgeInset = !draft.userEdited
                )

                val newPages = if (existingIdx >= 0) {
                    _state.value.pages.toMutableList().apply { set(existingIdx, built) }
                } else {
                    _state.value.pages + built
                }
                val newSelectedIdx = if (existingIdx >= 0) existingIdx else newPages.lastIndex

                _cropState.value = null
                _state.value = _state.value.copy(
                    isBusy = false,
                    pages = newPages,
                    selectedPageIndex = newSelectedIdx,
                    cropDraft = null,
                    cropLiveWarpedBitmap = null,
                    showWarpedPreviewInCrop = false,
                    step = ScannerStep.ENHANCE
                )
                persistSnapshotAsync()
                loadEnhancePreviewsForSelectedPage()
                scheduleFullResUpgrade(built.id)
            } catch (_: CancellationException) {
                _state.value = _state.value.copy(isBusy = false)
            } catch (e: Exception) {
                _state.value = _state.value.copy(isBusy = false)
                _toast.trySend(ScannerToastEvent(e.message ?: "Perspective correction failed.", MessageType.ERROR))
            }
        }
    }

    private suspend fun buildProcessedPage(
        rawFile: File,
        quad: ScanQuad,
        lastAutoOrFullQuad: ScanQuad? = quad,
        userEditedCrop: Boolean = false,
        aspectPreset: AspectPreset,
        detectedObjectType: ScanObjectType = ScanObjectType.UNKNOWN,
        rotationDegrees: Int,
        filterParams: ScanFilterParams,
        existingId: String? = null,
        applySafeEdgeInset: Boolean = false,
        sourceLoadCap: Int = 2400,
        outputMaxLongSide: Int = 1600,
        fromGoogleScanner: Boolean = false
    ): ScannedPage = withContext(Dispatchers.Default) {
        if (!sessionDir.exists()) sessionDir.mkdirs()
        if (fromGoogleScanner &&
            quad == ScanQuad.FULL &&
            rotationDegrees == 0 &&
            filterParams == ScanFilterParams.PASS_THROUGH
        ) {
            val oriented = perspectiveEngine.loadOrientedBitmap(rawFile, 0, maxOf(sourceLoadCap, 4000))
            val w = oriented.width
            val h = oriented.height
            oriented.recycle()
            return@withContext ScannedPage(
                id = existingId ?: UUID.randomUUID().toString(),
                rawFile = rawFile,
                quad = ScanQuad.FULL,
                lastAutoOrFullQuad = ScanQuad.FULL,
                userEditedCrop = true,
                aspectPreset = aspectPreset,
                detectedObjectType = detectedObjectType,
                rotationDegrees = 0,
                filterParams = filterParams,
                croppedPreviewFile = null,
                enhancedPreviewFile = null,
                fullEnhancedFile = null,
                widthPx = w,
                heightPx = h,
                fromGoogleScanner = true
            )
        }
        val oriented = perspectiveEngine.loadOrientedBitmap(rawFile, rotationDegrees, sourceLoadCap)
        val warped = perspectiveEngine.warpPerspective(
            sourceBitmap = oriented,
            quad = quad,
            aspectPreset = aspectPreset,
            maxOutputLongSide = outputMaxLongSide,
            applySafeEdgeInset = applySafeEdgeInset
        )
        oriented.recycle()

        val xformed = perspectiveEngine.applyFreeRotationAndFlip(
            bitmap = warped,
            freeRotateDegrees = filterParams.freeRotateDegrees,
            flipHorizontal = filterParams.flipHorizontal,
            flipVertical = filterParams.flipVertical
        )
        if (xformed !== warped) warped.recycle()

        val afterDewarp = if (filterParams.dewarpCurved) {
            perspectiveEngine.dewarpCurvedPage(xformed).also {
                if (it !== xformed) xformed.recycle()
            }
        } else xformed

        val afterDeskew = if (filterParams.deskew) {
            perspectiveEngine.deskewSmallAngle(afterDewarp).also {
                if (it !== afterDewarp) afterDewarp.recycle()
            }
        } else afterDewarp

        val trimmed = if (!userEditedCrop && quad != ScanQuad.FULL) {
            DocumentEdgeDetector.trimWarpedPageBorders(afterDeskew).also {
                if (it !== afterDeskew) afterDeskew.recycle()
            }
        } else afterDeskew

        val croppedFile = File(sessionDir, "crop_${UUID.randomUUID().toString().take(8)}.png")
        FileOutputStream(croppedFile).use { fos ->
            trimmed.compress(Bitmap.CompressFormat.PNG, 100, fos)
        }

        val enhanced = filterEngine.applyFilters(trimmed, filterParams)
        val enhancedFile = File(sessionDir, "enh_${UUID.randomUUID().toString().take(8)}.png")
        FileOutputStream(enhancedFile).use { fos ->
            enhanced.compress(Bitmap.CompressFormat.PNG, 100, fos)
        }

        val w = enhanced.width
        val h = enhanced.height
        if (enhanced !== trimmed) enhanced.recycle()
        trimmed.recycle()

        ScannedPage(
            id = existingId ?: UUID.randomUUID().toString(),
            rawFile = rawFile,
            quad = quad,
            lastAutoOrFullQuad = lastAutoOrFullQuad ?: quad,
            userEditedCrop = userEditedCrop,
            aspectPreset = aspectPreset,
            detectedObjectType = detectedObjectType,
            rotationDegrees = rotationDegrees,
            filterParams = filterParams,
            croppedPreviewFile = croppedFile,
            enhancedPreviewFile = enhancedFile,
            fullEnhancedFile = null,
            widthPx = w,
            heightPx = h,
            fromGoogleScanner = fromGoogleScanner
        )
    }

    /**
     * Progressive background upgrade: reloads raw still at full resolution (up to 4000px),
     * refines corners locally if not manually edited, warps up to 3600px, cleans & saves lossless PNG,
     * and collects dev-only stage images + quality metrics when BuildConfig.DEBUG is enabled.
     */
    private fun scheduleFullResUpgrade(pageId: String, forceDebugCapture: Boolean = BuildConfig.DEBUG) {
        fullResUpgradeJobs.remove(pageId)?.cancel()
        val job = viewModelScope.launch(Dispatchers.Default) {
            val currentPage = _state.value.pages.firstOrNull { it.id == pageId } ?: return@launch
            if (!currentPage.rawFile.exists() || currentPage.isUntouchedGoogleScan()) return@launch
            try {
                val t0 = SystemClock.elapsedRealtime()
                val stageTimings = LinkedHashMap<String, Long>()
                val captureDebug = forceDebugCapture && BuildConfig.DEBUG

                val tDecodeStart = SystemClock.elapsedRealtime()
                val oriented = perspectiveEngine.loadOrientedBitmap(
                    file = currentPage.rawFile,
                    userRotationDegrees = currentPage.rotationDegrees,
                    maxDimension = 4000
                )
                stageTimings["decode_full"] = SystemClock.elapsedRealtime() - tDecodeStart
                val srcW = oriented.width
                val srcH = oriented.height

                var refinedOverlay: Bitmap? = null
                var tightenedOverlay: Bitmap? = null
                var warpedDebug: Bitmap? = null

                val tRefineStart = SystemClock.elapsedRealtime()
                val finalQuad = if (!currentPage.userEditedCrop &&
                    _state.value.smartScanEnabled &&
                    currentPage.quad != ScanQuad.FULL
                ) {
                    val forcedType = currentPage.detectedObjectType.takeIf { it != ScanObjectType.UNKNOWN }
                    val refinedOnly = edgeDetector.refineCornersOnFullRes(
                        bitmap = oriented,
                        initialQuad = currentPage.quad,
                        forcedType = forcedType,
                        tightenToPaper = false
                    ).quad ?: currentPage.quad
                    val tightened = edgeDetector.tightenQuadInsidePaper(
                        bitmap = oriented,
                        quad = refinedOnly,
                        objectType = forcedType ?: ScanObjectType.DOCUMENT
                    )
                    if (captureDebug) {
                        refinedOverlay = drawDebugQuadOverlay(oriented, refinedOnly, android.graphics.Color.CYAN)
                        tightenedOverlay = drawDebugQuadOverlay(oriented, tightened, android.graphics.Color.GREEN)
                    }
                    tightened
                } else {
                    if (captureDebug) {
                        refinedOverlay = drawDebugQuadOverlay(oriented, currentPage.quad, android.graphics.Color.CYAN)
                        tightenedOverlay = drawDebugQuadOverlay(oriented, currentPage.quad, android.graphics.Color.GREEN)
                    }
                    currentPage.quad
                }
                stageTimings["refine_corners"] = SystemClock.elapsedRealtime() - tRefineStart

                val tWarpStart = SystemClock.elapsedRealtime()
                val applyInset = !currentPage.userEditedCrop && finalQuad != ScanQuad.FULL
                val warped = perspectiveEngine.warpPerspective(
                    sourceBitmap = oriented,
                    quad = finalQuad,
                    aspectPreset = currentPage.aspectPreset,
                    maxOutputLongSide = 3600,
                    applySafeEdgeInset = applyInset
                )
                oriented.recycle()
                if (captureDebug) {
                    warpedDebug = downscaleForDebug(warped, 720)
                }
                stageTimings["warp_bicubic"] = SystemClock.elapsedRealtime() - tWarpStart

                val tGeomStart = SystemClock.elapsedRealtime()
                val xformed = perspectiveEngine.applyFreeRotationAndFlip(
                    bitmap = warped,
                    freeRotateDegrees = currentPage.filterParams.freeRotateDegrees,
                    flipHorizontal = currentPage.filterParams.flipHorizontal,
                    flipVertical = currentPage.filterParams.flipVertical
                )
                if (xformed !== warped) warped.recycle()

                val afterDewarp = if (currentPage.filterParams.dewarpCurved) {
                    perspectiveEngine.dewarpCurvedPage(xformed).also {
                        if (it !== xformed) xformed.recycle()
                    }
                } else xformed

                val afterDeskew = if (currentPage.filterParams.deskew) {
                    perspectiveEngine.deskewSmallAngle(afterDewarp).also {
                        if (it !== afterDewarp) afterDewarp.recycle()
                    }
                } else afterDewarp

                val trimmed = if (!currentPage.userEditedCrop && finalQuad != ScanQuad.FULL) {
                    DocumentEdgeDetector.trimWarpedPageBorders(afterDeskew).also {
                        if (it !== afterDeskew) afterDeskew.recycle()
                    }
                } else afterDeskew
                stageTimings["deskew_trim"] = SystemClock.elapsedRealtime() - tGeomStart

                val fullCropFile = File(sessionDir, "crop_full_${UUID.randomUUID().toString().take(8)}.png")
                FileOutputStream(fullCropFile).use { fos ->
                    trimmed.compress(Bitmap.CompressFormat.PNG, 100, fos)
                }

                val tFilterStart = SystemClock.elapsedRealtime()
                val filterRes = filterEngine.applyFiltersWithDebug(
                    source = trimmed,
                    params = currentPage.filterParams,
                    captureDebugStages = captureDebug
                )
                stageTimings["filter_clean"] = SystemClock.elapsedRealtime() - tFilterStart

                val finalFullBmp = filterRes.finalBitmap
                val fullEnhFile = File(sessionDir, "enh_full_${UUID.randomUUID().toString().take(8)}.png")
                FileOutputStream(fullEnhFile).use { fos ->
                    finalFullBmp.compress(Bitmap.CompressFormat.PNG, 100, fos)
                }

                val debugData = if (captureDebug) {
                    val metrics = DocumentEdgeDetector.computePageQualityDiagnostics(finalFullBmp)
                    val residualTilt = perspectiveEngine.estimateResidualTiltDeg(finalFullBmp)
                    val areaRatio = ((finalQuad.topRight.x - finalQuad.topLeft.x + finalQuad.bottomRight.x - finalQuad.bottomLeft.x) * 0.5f) *
                        ((finalQuad.bottomLeft.y - finalQuad.topLeft.y + finalQuad.bottomRight.y - finalQuad.topRight.y) * 0.5f)
                    ScanPipelineDebugData(
                        sourceWidthPx = srcW,
                        sourceHeightPx = srcH,
                        warpedWidthPx = finalFullBmp.width,
                        warpedHeightPx = finalFullBmp.height,
                        cropAreaRatio = areaRatio.coerceIn(0f, 1f),
                        borderDarknessFraction = metrics.borderDarknessFraction,
                        paperMeanLuma = metrics.paperMeanLuma,
                        paperNoiseStd = metrics.paperNoiseStd,
                        textSharpnessLapVar = metrics.textSharpnessLapVar,
                        residualTiltDeg = residualTilt,
                        pipelineTimeMs = SystemClock.elapsedRealtime() - t0,
                        stageTimingsMs = stageTimings,
                        refinedOverlayBitmap = refinedOverlay,
                        tightenedOverlayBitmap = tightenedOverlay,
                        warpedBitmap = warpedDebug,
                        whiteBalancedBitmap = filterRes.whiteBalancedBitmap?.let { bmp ->
                            downscaleForDebug(bmp, 720).also { if (!bmp.isRecycled) bmp.recycle() }
                        },
                        illuminationCorrectedBitmap = filterRes.illuminationCorrectedBitmap?.let { bmp ->
                            downscaleForDebug(bmp, 720).also { if (!bmp.isRecycled) bmp.recycle() }
                        },
                        finalBitmap = downscaleForDebug(finalFullBmp, 720)
                    )
                } else {
                    filterRes.whiteBalancedBitmap?.let { if (!it.isRecycled) it.recycle() }
                    filterRes.illuminationCorrectedBitmap?.let { if (!it.isRecycled) it.recycle() }
                    null
                }

                val newW = finalFullBmp.width
                val newH = finalFullBmp.height
                if (finalFullBmp !== trimmed) finalFullBmp.recycle()
                trimmed.recycle()

                val latestList = _state.value.pages.toMutableList()
                val idx = latestList.indexOfFirst { it.id == pageId }
                if (idx >= 0) {
                    val latest = latestList[idx]
                    // Preserve user edits if user changed filters/crop while background job ran
                    val stillMatches = latest.filterParams == currentPage.filterParams &&
                        latest.rotationDegrees == currentPage.rotationDegrees &&
                        latest.aspectPreset == currentPage.aspectPreset
                    if (stillMatches) {
                        latest.croppedPreviewFile?.delete()
                        latest.fullEnhancedFile?.delete()
                        val updatedPage = latest.copy(
                            quad = if (latest.userEditedCrop) latest.quad else finalQuad,
                            lastAutoOrFullQuad = if (latest.userEditedCrop) latest.lastAutoOrFullQuad else finalQuad,
                            croppedPreviewFile = fullCropFile,
                            enhancedPreviewFile = fullEnhFile,
                            fullEnhancedFile = fullEnhFile,
                            widthPx = newW,
                            heightPx = newH,
                            debugData = debugData
                        )
                        latestList[idx] = updatedPage
                        _state.value = _state.value.copy(pages = latestList)
                        persistSnapshotAsync()
                        if (_state.value.step == ScannerStep.ENHANCE && _state.value.selectedPageIndex == idx) {
                            loadEnhancePreviewsForSelectedPage()
                        }
                    } else {
                        fullCropFile.delete()
                        fullEnhFile.delete()
                    }
                } else {
                    fullCropFile.delete()
                    fullEnhFile.delete()
                }
            } catch (_: CancellationException) {
                // Cancelled cleanly
            } catch (_: Exception) {
                // Keep fast preview intact
            }
        }
        fullResUpgradeJobs[pageId] = job
    }

    fun rebuildDebugDataForSelectedPage() {
        if (!BuildConfig.DEBUG) return
        val page = _state.value.pages.getOrNull(_state.value.selectedPageIndex) ?: return
        scheduleFullResUpgrade(page.id, forceDebugCapture = true)
    }

    private fun downscaleForDebug(src: Bitmap, maxSide: Int): Bitmap {
        val ls = maxOf(src.width, src.height).coerceAtLeast(1)
        if (ls <= maxSide) return src.copy(Bitmap.Config.ARGB_8888, false)
        val scale = maxSide.toFloat() / ls
        return Bitmap.createScaledBitmap(
            src,
            (src.width * scale).roundToInt().coerceAtLeast(32),
            (src.height * scale).roundToInt().coerceAtLeast(32),
            true
        )
    }

    private fun drawDebugQuadOverlay(src: Bitmap, quad: ScanQuad, strokeColor: Int): Bitmap {
        val bmp = downscaleForDebug(src, 720).copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = strokeColor
            style = Paint.Style.STROKE
            strokeWidth = 4f
        }
        val path = Path().apply {
            moveTo(quad.topLeft.x * bmp.width, quad.topLeft.y * bmp.height)
            lineTo(quad.topRight.x * bmp.width, quad.topRight.y * bmp.height)
            lineTo(quad.bottomRight.x * bmp.width, quad.bottomRight.y * bmp.height)
            lineTo(quad.bottomLeft.x * bmp.width, quad.bottomLeft.y * bmp.height)
            close()
        }
        canvas.drawPath(path, paint)
        return bmp
    }

    fun selectPage(index: Int) {
        if (index !in _state.value.pages.indices) return
        _state.value = _state.value.copy(
            selectedPageIndex = index,
            extractedOcrPreviewText = ""
        )
        persistSnapshotAsync()
        if (_state.value.step == ScannerStep.ENHANCE) {
            loadEnhancePreviewsForSelectedPage()
        }
    }

    fun rotateSelectedPage(deltaDegrees: Int = 90) {
        val idx = _state.value.selectedPageIndex
        val page = _state.value.pages.getOrNull(idx) ?: return
        cancelActiveTask()
        activeTaskJob = viewModelScope.launch {
            _state.value = _state.value.copy(
                isBusy = true,
                busyTitle = "Rotating page",
                busyDetail = "Updating orientation..."
            )
            try {
                val steps = (((deltaDegrees % 360) + 360) % 360) / 90
                var nextRot = page.rotationDegrees
                var nextQuad = page.quad
                var nextRef = page.lastAutoOrFullQuad
                repeat(steps) {
                    nextRot = (nextRot + 90) % 360
                    nextQuad = perspectiveEngine.rotateQuad90Cw(nextQuad)
                    nextRef = nextRef?.let { perspectiveEngine.rotateQuad90Cw(it) }
                }
                val updated = buildProcessedPage(
                    rawFile = page.rawFile,
                    quad = nextQuad,
                    lastAutoOrFullQuad = nextRef,
                    userEditedCrop = page.userEditedCrop,
                    aspectPreset = page.aspectPreset,
                    detectedObjectType = page.detectedObjectType,
                    rotationDegrees = nextRot,
                    filterParams = page.filterParams,
                    existingId = page.id
                )
                val list = _state.value.pages.toMutableList().apply { set(idx, updated) }
                _state.value = _state.value.copy(isBusy = false, pages = list)
                persistSnapshotAsync()
                loadEnhancePreviewsForSelectedPage()
                scheduleFullResUpgrade(updated.id)
            } catch (e: Exception) {
                _state.value = _state.value.copy(isBusy = false)
                _toast.trySend(ScannerToastEvent(e.message ?: "Rotation failed.", MessageType.ERROR))
            }
        }
    }

    fun rotateSelectedPage90Cw() = rotateSelectedPage(90)

    fun splitSelectedBookSpreadPage() {
        val idx = _state.value.selectedPageIndex
        val page = _state.value.pages.getOrNull(idx) ?: return
        cancelActiveTask()
        activeTaskJob = viewModelScope.launch {
            _state.value = _state.value.copy(
                isBusy = true,
                busyTitle = "Splitting 2-page spread",
                busyDetail = "Detecting book spine & separating pages..."
            )
            try {
                val full = exportEngine.renderFullProcessedBitmap(page, maxLongSide = 2600)
                val (leftBmp, rightBmp) = try {
                    perspectiveEngine.splitBookSpread(full)
                } finally {
                    if (!full.isRecycled) full.recycle()
                }

                val leftRaw = createCaptureTempFile()
                val rightRaw = createCaptureTempFile()
                withContext(Dispatchers.IO) {
                    FileOutputStream(leftRaw).use { leftBmp.compress(Bitmap.CompressFormat.JPEG, 94, it) }
                    FileOutputStream(rightRaw).use { rightBmp.compress(Bitmap.CompressFormat.JPEG, 94, it) }
                }
                leftBmp.recycle()
                rightBmp.recycle()

                val baseParams = page.filterParams.copy(dewarpCurved = false)
                val leftPage = buildProcessedPage(
                    rawFile = leftRaw,
                    quad = ScanQuad.FULL,
                    lastAutoOrFullQuad = ScanQuad.FULL,
                    aspectPreset = AspectPreset.BOOK,
                    detectedObjectType = ScanObjectType.BOOK,
                    rotationDegrees = 0,
                    filterParams = baseParams
                )
                val rightPage = buildProcessedPage(
                    rawFile = rightRaw,
                    quad = ScanQuad.FULL,
                    lastAutoOrFullQuad = ScanQuad.FULL,
                    aspectPreset = AspectPreset.BOOK,
                    detectedObjectType = ScanObjectType.BOOK,
                    rotationDegrees = 0,
                    filterParams = baseParams
                )

                val list = _state.value.pages.toMutableList()
                list.removeAt(idx)
                list.add(idx, rightPage)
                list.add(idx, leftPage)
                _state.value = _state.value.copy(
                    isBusy = false,
                    pages = list,
                    selectedPageIndex = idx
                )
                persistSnapshotAsync()
                loadEnhancePreviewsForSelectedPage()
                _toast.trySend(ScannerToastEvent("Split into 2 separate pages", MessageType.INFO))
            } catch (e: Exception) {
                _state.value = _state.value.copy(isBusy = false)
                _toast.trySend(ScannerToastEvent(e.message ?: "Could not split book spread.", MessageType.ERROR))
            }
        }
    }

    fun composeIdFrontAndBackIntoA4(firstIdx: Int = _state.value.selectedPageIndex) {
        val list = _state.value.pages
        if (list.size < 2 || firstIdx !in 0 until list.lastIndex) {
            _toast.trySend(ScannerToastEvent("Scan both front and back ID pages first.", MessageType.INFO))
            return
        }
        val front = list[firstIdx]
        val back = list[firstIdx + 1]
        cancelActiveTask()
        activeTaskJob = viewModelScope.launch {
            _state.value = _state.value.copy(
                isBusy = true,
                busyTitle = "Composing A4 ID Sheet",
                busyDetail = "Placing front & back onto one A4 page..."
            )
            try {
                val fBmp = exportEngine.renderFullProcessedBitmap(front, maxLongSide = 1600)
                val bBmp = exportEngine.renderFullProcessedBitmap(back, maxLongSide = 1600)
                val combined = try {
                    perspectiveEngine.composeTwoSidedIdPage(fBmp, bBmp)
                } finally {
                    if (!fBmp.isRecycled) fBmp.recycle()
                    if (!bBmp.isRecycled) bBmp.recycle()
                }
                val combinedRaw = createCaptureTempFile()
                withContext(Dispatchers.IO) {
                    FileOutputStream(combinedRaw).use { combined.compress(Bitmap.CompressFormat.JPEG, 95, it) }
                }
                combined.recycle()

                val combinedPage = buildProcessedPage(
                    rawFile = combinedRaw,
                    quad = ScanQuad.FULL,
                    lastAutoOrFullQuad = ScanQuad.FULL,
                    aspectPreset = AspectPreset.A4,
                    detectedObjectType = ScanObjectType.ID_CARD,
                    rotationDegrees = 0,
                    filterParams = ScanFilterParams(filterType = ScanFilterType.ORIGINAL, enhanceEnabled = false, deskew = false)
                )
                val nextList = list.toMutableList()
                nextList.removeAt(firstIdx + 1)
                nextList[firstIdx] = combinedPage
                _state.value = _state.value.copy(
                    isBusy = false,
                    pages = nextList,
                    selectedPageIndex = firstIdx
                )
                persistSnapshotAsync()
                loadEnhancePreviewsForSelectedPage()
                _toast.trySend(ScannerToastEvent("Combined front & back onto one A4 page", MessageType.INFO))
            } catch (e: Exception) {
                _state.value = _state.value.copy(isBusy = false)
                _toast.trySend(ScannerToastEvent(e.message ?: "Failed to combine ID pages.", MessageType.ERROR))
            }
        }
    }

    fun duplicatePage(index: Int) {
        val list = _state.value.pages.toMutableList()
        val src = list.getOrNull(index) ?: return
        val copyCrop = src.croppedPreviewFile?.let { f ->
            File(sessionDir, "crop_${UUID.randomUUID().toString().take(8)}.png").also { dst ->
                runCatching { f.copyTo(dst, overwrite = true) }
            }
        }
        val copyEnh = src.enhancedPreviewFile?.let { f ->
            File(sessionDir, "enh_${UUID.randomUUID().toString().take(8)}.png").also { dst ->
                runCatching { f.copyTo(dst, overwrite = true) }
            }
        }
        val copyFull = src.fullEnhancedFile?.let { f ->
            File(sessionDir, "enh_full_${UUID.randomUUID().toString().take(8)}.png").also { dst ->
                runCatching { f.copyTo(dst, overwrite = true) }
            }
        }
        val dup = src.copy(
            id = UUID.randomUUID().toString(),
            croppedPreviewFile = copyCrop,
            enhancedPreviewFile = copyEnh,
            fullEnhancedFile = copyFull
        )
        list.add(index + 1, dup)
        _state.value = _state.value.copy(pages = list, selectedPageIndex = index + 1)
        persistSnapshotAsync()
        loadEnhancePreviewsForSelectedPage()
    }

    fun deletePage(index: Int) {
        val list = _state.value.pages.toMutableList()
        if (index !in list.indices) return
        val removed = list.removeAt(index)
        fullResUpgradeJobs.remove(removed.id)?.cancel()
        removed.croppedPreviewFile?.delete()
        removed.enhancedPreviewFile?.delete()
        removed.fullEnhancedFile?.delete()
        if (list.none { it.rawFile.absolutePath == removed.rawFile.absolutePath }) {
            removed.rawFile.delete()
        }
        val nextIdx = if (list.isEmpty()) 0 else index.coerceAtMost(list.lastIndex)
        _state.value = _state.value.copy(
            pages = list,
            selectedPageIndex = nextIdx,
            step = if (list.isEmpty()) ScannerStep.CAMERA else _state.value.step
        )
        persistSnapshotAsync()
        if (list.isNotEmpty() && _state.value.step == ScannerStep.ENHANCE) {
            loadEnhancePreviewsForSelectedPage()
        }
    }

    fun movePage(fromIndex: Int, toIndex: Int) {
        val list = _state.value.pages.toMutableList()
        if (fromIndex !in list.indices || toIndex !in list.indices || fromIndex == toIndex) return
        val item = list.removeAt(fromIndex)
        list.add(toIndex, item)
        _state.value = _state.value.copy(pages = list, selectedPageIndex = toIndex)
        persistSnapshotAsync()
    }

    fun loadEnhancePreviewsForSelectedPage() {
        val page = _state.value.pages.getOrNull(_state.value.selectedPageIndex) ?: return
        filterPreviewJob?.cancel()
        filterPreviewJob = viewModelScope.launch {
            _state.value = _state.value.copy(isApplyingFilter = true)
            try {
                val cropFile = page.croppedPreviewFile
                if (cropFile == null || !cropFile.exists()) {
                    val rebuilt = buildProcessedPage(
                        rawFile = page.rawFile,
                        quad = page.quad,
                        lastAutoOrFullQuad = page.lastAutoOrFullQuad,
                        userEditedCrop = page.userEditedCrop,
                        aspectPreset = page.aspectPreset,
                        detectedObjectType = page.detectedObjectType,
                        rotationDegrees = page.rotationDegrees,
                        filterParams = page.filterParams,
                        existingId = page.id
                    )
                    val list = _state.value.pages.toMutableList()
                    val curIdx = _state.value.selectedPageIndex
                    if (curIdx in list.indices) list[curIdx] = rebuilt
                    val beforeBmp = rebuilt.croppedPreviewFile?.let { perspectiveEngine.loadOrientedBitmap(it, 0, 2400) }
                    val afterBmp = rebuilt.enhancedPreviewFile?.let { perspectiveEngine.loadOrientedBitmap(it, 0, 2400) }
                    _state.value = _state.value.copy(
                        pages = list,
                        enhanceBeforeBitmap = beforeBmp,
                        enhanceAfterBitmap = afterBmp,
                        isApplyingFilter = false
                    )
                    generateFilterThumbnails(beforeBmp)
                    scheduleFullResUpgrade(rebuilt.id)
                    return@launch
                }

                val enhFile = page.fullEnhancedFile?.takeIf { it.exists() } ?: page.enhancedPreviewFile
                val displayCap = 2600
                val beforeBmp = perspectiveEngine.loadOrientedBitmap(cropFile, 0, displayCap)
                val afterBmp = if (enhFile != null && enhFile.exists()) {
                    perspectiveEngine.loadOrientedBitmap(enhFile, 0, displayCap)
                } else {
                    filterEngine.applyFilters(beforeBmp, page.filterParams)
                }
                _state.value = _state.value.copy(
                    enhanceBeforeBitmap = beforeBmp,
                    enhanceAfterBitmap = afterBmp,
                    isApplyingFilter = false
                )
                generateFilterThumbnails(beforeBmp)
            } catch (_: CancellationException) {
                _state.value = _state.value.copy(isApplyingFilter = false)
            } catch (_: Exception) {
                _state.value = _state.value.copy(isApplyingFilter = false)
            }
        }
    }

    private fun generateFilterThumbnails(beforeBmp: Bitmap?) {
        if (beforeBmp == null || beforeBmp.isRecycled) return
        filterThumbsJob?.cancel()
        filterThumbsJob = viewModelScope.launch(Dispatchers.Default) {
            val scale = 124f / maxOf(beforeBmp.width, beforeBmp.height).coerceAtLeast(1)
            val tw = (beforeBmp.width * scale).roundToInt().coerceAtLeast(24)
            val th = (beforeBmp.height * scale).roundToInt().coerceAtLeast(24)
            val tiny = Bitmap.createScaledBitmap(beforeBmp, tw, th, true)
            val map = LinkedHashMap<ScanFilterType, Bitmap>(ScanFilterType.entries.size)
            try {
                for (preset in ScanFilterType.entries) {
                    val bmp = filterEngine.applyFilters(
                        tiny,
                        ScanFilterParams(filterType = preset, enhanceEnabled = preset != ScanFilterType.ORIGINAL)
                    )
                    map[preset] = bmp
                }
                _state.value = _state.value.copy(filterThumbnails = map)
            } finally {
                if (tiny !== beforeBmp && !tiny.isRecycled) tiny.recycle()
            }
        }
    }

    fun toggleSelectedPageEnhance() {
        val page = _state.value.pages.getOrNull(_state.value.selectedPageIndex) ?: return
        val nextEnabled = !page.filterParams.enhanceEnabled
        updateFilterParams {
            if (nextEnabled && it.filterType == ScanFilterType.ORIGINAL) {
                it.copy(enhanceEnabled = true, filterType = _state.value.defaultFilterType)
            } else {
                it.copy(enhanceEnabled = nextEnabled)
            }
        }
    }

    fun updateSelectedPageAspectPreset(preset: AspectPreset) {
        val idx = _state.value.selectedPageIndex
        val page = _state.value.pages.getOrNull(idx) ?: return
        if (page.aspectPreset == preset) return
        cancelActiveTask()
        activeTaskJob = viewModelScope.launch {
            _state.value = _state.value.copy(isApplyingFilter = true)
            try {
                val rebuilt = buildProcessedPage(
                    rawFile = page.rawFile,
                    quad = page.quad,
                    lastAutoOrFullQuad = page.lastAutoOrFullQuad,
                    userEditedCrop = page.userEditedCrop,
                    aspectPreset = preset,
                    detectedObjectType = page.detectedObjectType,
                    rotationDegrees = page.rotationDegrees,
                    filterParams = page.filterParams,
                    existingId = page.id
                )
                val list = _state.value.pages.toMutableList().apply { set(idx, rebuilt) }
                _state.value = _state.value.copy(pages = list, isApplyingFilter = false)
                persistSnapshotAsync()
                loadEnhancePreviewsForSelectedPage()
                scheduleFullResUpgrade(rebuilt.id)
            } catch (_: Exception) {
                _state.value = _state.value.copy(isApplyingFilter = false)
            }
        }
    }

    fun updateFilterParams(transform: (ScanFilterParams) -> ScanFilterParams) {
        val idx = _state.value.selectedPageIndex
        val page = _state.value.pages.getOrNull(idx) ?: return
        val newParams = transform(page.filterParams)
        val geometryChanged =
            newParams.deskew != page.filterParams.deskew ||
                newParams.dewarpCurved != page.filterParams.dewarpCurved ||
                newParams.freeRotateDegrees != page.filterParams.freeRotateDegrees ||
                newParams.flipHorizontal != page.filterParams.flipHorizontal ||
                newParams.flipVertical != page.filterParams.flipVertical

        val updatedPage = page.copy(filterParams = newParams)
        val updatedList = _state.value.pages.toMutableList().apply { set(idx, updatedPage) }
        _state.value = _state.value.copy(pages = updatedList)

        filterPreviewJob?.cancel()
        filterPreviewJob = viewModelScope.launch {
            _state.value = _state.value.copy(isApplyingFilter = true)
            try {
                if (geometryChanged || updatedPage.croppedPreviewFile == null) {
                    val rebuilt = buildProcessedPage(
                        rawFile = updatedPage.rawFile,
                        quad = updatedPage.quad,
                        lastAutoOrFullQuad = updatedPage.lastAutoOrFullQuad,
                        userEditedCrop = updatedPage.userEditedCrop,
                        aspectPreset = updatedPage.aspectPreset,
                        detectedObjectType = updatedPage.detectedObjectType,
                        rotationDegrees = updatedPage.rotationDegrees,
                        filterParams = newParams,
                        existingId = updatedPage.id
                    )
                    updatedPage.croppedPreviewFile?.delete()
                    updatedPage.enhancedPreviewFile?.delete()
                    updatedPage.fullEnhancedFile?.delete()
                    val latestList = _state.value.pages.toMutableList()
                    if (idx in latestList.indices) latestList[idx] = rebuilt
                    val beforeBmp = rebuilt.croppedPreviewFile?.let { perspectiveEngine.loadOrientedBitmap(it, 0, 2400) }
                    val afterBmp = rebuilt.enhancedPreviewFile?.let { perspectiveEngine.loadOrientedBitmap(it, 0, 2400) }
                    _state.value = _state.value.copy(
                        pages = latestList,
                        enhanceBeforeBitmap = beforeBmp,
                        enhanceAfterBitmap = afterBmp,
                        isApplyingFilter = false
                    )
                    scheduleFullResUpgrade(rebuilt.id)
                } else {
                    val base = perspectiveEngine.loadOrientedBitmap(updatedPage.croppedPreviewFile, 0, 2400)
                    val filtered = filterEngine.applyFilters(base, newParams)
                    val outEnh = File(sessionDir, "enh_${UUID.randomUUID().toString().take(8)}.png")
                    FileOutputStream(outEnh).use { fos ->
                        filtered.compress(Bitmap.CompressFormat.PNG, 100, fos)
                    }
                    updatedPage.enhancedPreviewFile?.delete()
                    updatedPage.fullEnhancedFile?.delete()
                    val latestList = _state.value.pages.toMutableList()
                    if (idx in latestList.indices) {
                        latestList[idx] = latestList[idx].copy(
                            enhancedPreviewFile = outEnh,
                            fullEnhancedFile = null
                        )
                    }
                    _state.value = _state.value.copy(
                        pages = latestList,
                        enhanceBeforeBitmap = base,
                        enhanceAfterBitmap = filtered,
                        isApplyingFilter = false
                    )
                    scheduleFullResUpgrade(updatedPage.id)
                }
                persistSnapshotAsync()
            } catch (_: CancellationException) {
                _state.value = _state.value.copy(isApplyingFilter = false)
            } catch (e: Exception) {
                _state.value = _state.value.copy(isApplyingFilter = false)
                _toast.trySend(ScannerToastEvent(e.message ?: "Filter failed.", MessageType.ERROR))
            }
        }
    }

    fun applyCurrentFilterToAllPages() {
        val current = _state.value.pages.getOrNull(_state.value.selectedPageIndex) ?: return
        val targetParams = current.filterParams
        val allPages = _state.value.pages
        if (allPages.size <= 1) return

        cancelActiveTask()
        activeTaskJob = viewModelScope.launch {
            _state.value = _state.value.copy(
                isBusy = true,
                busyTitle = "Applying to all pages",
                busyDetail = "Updating ${allPages.size} pages...",
                busyProgress = 0f
            )
            try {
                val updated = allPages.mapIndexed { idx, p ->
                    _state.value = _state.value.copy(
                        busyDetail = "Filtering page ${idx + 1} of ${allPages.size}...",
                        busyProgress = (idx + 1).toFloat() / allPages.size
                    )
                    buildProcessedPage(
                        rawFile = p.rawFile,
                        quad = p.quad,
                        lastAutoOrFullQuad = p.lastAutoOrFullQuad,
                        userEditedCrop = p.userEditedCrop,
                        aspectPreset = p.aspectPreset,
                        detectedObjectType = p.detectedObjectType,
                        rotationDegrees = p.rotationDegrees,
                        filterParams = targetParams,
                        existingId = p.id
                    )
                }
                _state.value = _state.value.copy(isBusy = false, pages = updated)
                persistSnapshotAsync()
                loadEnhancePreviewsForSelectedPage()
                updated.forEach { scheduleFullResUpgrade(it.id) }
            } catch (_: CancellationException) {
                _state.value = _state.value.copy(isBusy = false)
            } catch (e: Exception) {
                _state.value = _state.value.copy(isBusy = false)
                _toast.trySend(ScannerToastEvent(e.message ?: "Failed applying filter to all pages.", MessageType.ERROR))
            }
        }
    }

    fun extractOcrTextForSelectedPage(
        language: OcrLanguage = _state.value.exportOptions.ocrLanguage,
        onReady: ((String) -> Unit)? = null
    ) {
        val page = _state.value.pages.getOrNull(_state.value.selectedPageIndex) ?: return
        viewModelScope.launch {
            _state.value = _state.value.copy(isExtractingOcrText = true)
            try {
                val bmp = exportEngine.renderFullProcessedBitmap(page, maxLongSide = 2200)
                val ocr = try {
                    ocrService.recognizeBitmap(bmp, language)
                } finally {
                    if (!bmp.isRecycled) bmp.recycle()
                }
                val txt = ocr.fullText.trim()
                val idx = _state.value.selectedPageIndex
                val list = _state.value.pages.toMutableList()
                if (idx in list.indices) {
                    list[idx] = list[idx].copy(ocrText = txt, ocrBoxes = ocr.lineBoxes)
                }
                _state.value = _state.value.copy(
                    pages = list,
                    extractedOcrPreviewText = txt,
                    isExtractingOcrText = false
                )
                persistSnapshotAsync()
                onReady?.invoke(txt)
            } catch (e: Exception) {
                _state.value = _state.value.copy(isExtractingOcrText = false)
                _toast.trySend(ScannerToastEvent(e.message ?: "OCR text extraction failed.", MessageType.ERROR))
            }
        }
    }

    fun syncWatermarkSetting(enabled: Boolean) {
        if (_state.value.exportOptions.applyWatermark != enabled) {
            _state.value = _state.value.copy(
                exportOptions = _state.value.exportOptions.copy(applyWatermark = enabled),
                exportedResult = null
            )
        }
    }

    fun seedDefaultExportBaseName(baseName: String) {
        val current = _state.value.exportOptions.fileName
        if (current.isBlank() || current.startsWith("Scan", ignoreCase = true) || Regex("^(?:Dakhale|Paperly)\\d+$").matches(current)) {
            _state.value = _state.value.copy(
                exportOptions = _state.value.exportOptions.copy(fileName = baseName)
            )
        }
    }

    fun navigateToStep(step: ScannerStep) {
        if (step == ScannerStep.CAMERA) {
            edgeDetector.resetTracking()
            requirePageChangeBeforeAutoCapture = false
        }
        if (step == ScannerStep.EXPORT) {
            _state.value = _state.value.copy(
                step = step,
                exportedResult = null
            )
        } else {
            _state.value = _state.value.copy(step = step)
            if (step == ScannerStep.ENHANCE) {
                loadEnhancePreviewsForSelectedPage()
            }
        }
    }

    fun updateExportOptions(transform: (ScanExportOptions) -> ScanExportOptions) {
        _state.value = _state.value.copy(
            exportOptions = transform(_state.value.exportOptions),
            exportedResult = null
        )
    }

    fun setQualityPreset(preset: ScanQualityPreset) {
        _state.value = _state.value.copy(
            exportOptions = _state.value.exportOptions.copy(
                qualityPreset = preset,
                quality = preset.jpegQuality
            ),
            exportedResult = null
        )
    }

    fun runExport(onReady: ((ExportedScanResult) -> Unit)? = null) {
        val pages = _state.value.pages
        if (pages.isEmpty()) {
            _toast.trySend(ScannerToastEvent("Scan at least one page first.", MessageType.ERROR))
            return
        }
        cancelActiveTask()
        activeTaskJob = viewModelScope.launch {
            _state.value = _state.value.copy(
                isBusy = true,
                busyTitle = "Exporting Scan",
                busyDetail = "Preparing ${pages.size} page(s)...",
                busyProgress = 0.1f
            )
            try {
                val res = exportEngine.exportPages(
                    pages = pages,
                    options = _state.value.exportOptions,
                    exportDir = fileHelper.exportsDir()
                ) { detail, frac ->
                    _state.value = _state.value.copy(
                        busyDetail = detail,
                        busyProgress = frac
                    )
                }
                _state.value = _state.value.copy(
                    isBusy = false,
                    exportedResult = res
                )
                onReady?.invoke(res)
            } catch (_: CancellationException) {
                _state.value = _state.value.copy(isBusy = false)
            } catch (e: Exception) {
                _state.value = _state.value.copy(isBusy = false)
                _toast.trySend(ScannerToastEvent(e.message ?: "Export failed.", MessageType.ERROR))
            }
        }
    }

    fun exportAllPagesAsFiles(onFilesReady: (List<Pair<String, File>>) -> Unit) {
        val pages = _state.value.pages
        if (pages.isEmpty()) return
        cancelActiveTask()
        activeTaskJob = viewModelScope.launch {
            _state.value = _state.value.copy(
                isBusy = true,
                busyTitle = "Preparing Scanned Images",
                busyDetail = "Rendering full resolution...",
                busyProgress = 0f
            )
            try {
                val out = mutableListOf<Pair<String, File>>()
                pages.forEachIndexed { idx, p ->
                    _state.value = _state.value.copy(
                        busyDetail = "Rendering page ${idx + 1} of ${pages.size}...",
                        busyProgress = (idx + 1).toFloat() / pages.size
                    )
                    val bmp = exportEngine.renderFullProcessedBitmap(p, _state.value.exportOptions.qualityPreset.maxLongSidePx)
                    val outBmp = if (_state.value.exportOptions.applyWatermark) {
                        val mutable = if (bmp.isMutable) bmp else bmp.copy(Bitmap.Config.ARGB_8888, true)
                        if (mutable !== bmp && !bmp.isRecycled) bmp.recycle()
                        PaperlyWatermarkRenderer.drawOnAndroidCanvas(
                            canvas = android.graphics.Canvas(mutable),
                            canvasWidth = mutable.width.toFloat(),
                            canvasHeight = mutable.height.toFloat()
                        )
                        mutable
                    } else {
                        bmp
                    }
                    try {
                        val file = fileHelper.createTempFile("scan_page_${idx + 1}", "jpg")
                        withContext(Dispatchers.IO) {
                            FileOutputStream(file).use { fos ->
                                outBmp.compress(Bitmap.CompressFormat.JPEG, 92, fos)
                            }
                        }
                        out.add("Scan_Page_${idx + 1}.jpg" to file)
                    } finally {
                        if (!outBmp.isRecycled) outBmp.recycle()
                    }
                }
                _state.value = _state.value.copy(isBusy = false)
                onFilesReady(out)
            } catch (_: CancellationException) {
                _state.value = _state.value.copy(isBusy = false)
            } catch (e: Exception) {
                _state.value = _state.value.copy(isBusy = false)
                _toast.trySend(ScannerToastEvent(e.message ?: "Failed preparing images.", MessageType.ERROR))
            }
        }
    }

    fun cancelActiveTask() {
        activeTaskJob?.cancel()
        activeTaskJob = null
        _state.value = _state.value.copy(isBusy = false)
    }

    fun requestDiscardOrBack(onConfirmExit: () -> Unit) {
        if (_state.value.hasUnsavedScans && _state.value.exportedResult == null) {
            _state.value = _state.value.copy(showUnsavedDiscardDialog = true)
        } else {
            clearSession()
            onConfirmExit()
        }
    }

    fun forceAskDiscardDialog() {
        if (_state.value.hasUnsavedScans) {
            _state.value = _state.value.copy(showUnsavedDiscardDialog = true)
        }
    }

    fun dismissDiscardDialog() {
        _state.value = _state.value.copy(showUnsavedDiscardDialog = false)
    }

    fun clearSession() {
        activeTaskJob?.cancel()
        filterPreviewJob?.cancel()
        filterThumbsJob?.cancel()
        cropPreviewJob?.cancel()
        fullResUpgradeJobs.values.forEach { it.cancel() }
        fullResUpgradeJobs.clear()
        edgeDetector.resetTracking()
        ScannerSessionStorage.clearSessionDir(sessionDir)
        val st = _state.value
        _cropState.value = null
        _state.value = ScannerUiState(
            defaultFilterType = st.defaultFilterType,
            scanCategoryMode = st.scanCategoryMode,
            flashMode = st.flashMode,
            flashEnabled = st.flashEnabled,
            autoCaptureEnabled = st.autoCaptureEnabled,
            exportOptions = ScanExportOptions(
                fileName = exportEngine.defaultScanTitle(),
                applyWatermark = st.exportOptions.applyWatermark
            )
        )
    }

    private fun persistSnapshotAsync() {
        val st = _state.value
        viewModelScope.launch(Dispatchers.IO) {
            ScannerSessionStorage.saveSnapshot(
                sessionDir = sessionDir,
                pages = st.pages,
                selectedPageIndex = st.selectedPageIndex,
                scanCategoryMode = st.scanCategoryMode,
                exportOptions = st.exportOptions
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
        // Only cancel coroutines; do NOT wipe filesDir/scanner_session so accidental kills recover seamlessly.
        activeTaskJob?.cancel()
        filterPreviewJob?.cancel()
        filterThumbsJob?.cancel()
        cropPreviewJob?.cancel()
    }
}
