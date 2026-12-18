package com.example.scanner.model

import android.graphics.Bitmap
import com.example.model.OcrLanguage
import com.example.model.PdfPageSize
import com.example.service.OcrWordBox
import kotlinx.serialization.Serializable
import java.io.File
import java.util.UUID

@Serializable
data class ScanCorner(
    val x: Float,
    val y: Float
)

@Serializable
data class ScanQuad(
    val topLeft: ScanCorner,
    val topRight: ScanCorner,
    val bottomRight: ScanCorner,
    val bottomLeft: ScanCorner
) {
    fun asList(): List<ScanCorner> = listOf(topLeft, topRight, bottomRight, bottomLeft)

    companion object {
        val FULL = ScanQuad(
            topLeft = ScanCorner(0f, 0f),
            topRight = ScanCorner(1f, 0f),
            bottomRight = ScanCorner(1f, 1f),
            bottomLeft = ScanCorner(0f, 1f)
        )

        val DEFAULT_INSET = ScanQuad(
            topLeft = ScanCorner(0.08f, 0.08f),
            topRight = ScanCorner(0.92f, 0.08f),
            bottomRight = ScanCorner(0.92f, 0.92f),
            bottomLeft = ScanCorner(0.08f, 0.92f)
        )

        fun fromUnordered(points: List<ScanCorner>): ScanQuad {
            if (points.size < 4) return FULL
            val tl = points.minBy { it.x + it.y }
            val br = points.maxBy { it.x + it.y }
            val tr = points.maxBy { it.x - it.y }
            val bl = points.minBy { it.x - it.y }
            return ScanQuad(
                topLeft = tl.coerceUnit(),
                topRight = tr.coerceUnit(),
                bottomRight = br.coerceUnit(),
                bottomLeft = bl.coerceUnit()
            )
        }
    }
}

private fun ScanCorner.coerceUnit(): ScanCorner = ScanCorner(
    x = x.coerceIn(0f, 1f),
    y = y.coerceIn(0f, 1f)
)

@Serializable
enum class ScanFlashMode(val label: String) {
    OFF("Flash Off"),
    AUTO("Auto Flash"),
    ON("Flash On"),
    TORCH("Torch")
}

@Serializable
enum class AspectPreset(val label: String, val ratioWidthOverHeight: Float?) {
    AUTO("Auto", null),
    A4("A4", 210f / 297f),
    BOOK("Book", 155f / 235f),
    LETTER("Letter", 8.5f / 11f),
    LEGAL("Legal", 8.5f / 14f),
    RECEIPT("Receipt", 1f / 2.5f),
    ID_CARD("ID Card", 85.6f / 53.98f),
    BUSINESS_CARD("Business Card", 3.5f / 2.0f)
}

@Serializable
enum class ScanFilterType(val label: String) {
    ORIGINAL("Original"),
    AUTO_ENHANCE("Auto"),
    BW_DOCUMENT("B&W"),
    GRAYSCALE("Grayscale"),
    MAGIC_COLOR("Color"),
    WHITEBOARD("Whiteboard"),
    LIGHTEN("Lighten"),
    SOFT("Soft"),
    PHOTO("Photo")
}

@Serializable
enum class ScanObjectType(
    val label: String,
    val detectedMessage: String,
    val defaultAspectPreset: AspectPreset,
    val recommendedFilter: ScanFilterType
) {
    DOCUMENT("Document", "Scanning...", AspectPreset.A4, ScanFilterType.AUTO_ENHANCE),
    BOOK("Book", "Scanning book...", AspectPreset.BOOK, ScanFilterType.AUTO_ENHANCE),
    ID_CARD("ID Card", "Scanning ID card...", AspectPreset.ID_CARD, ScanFilterType.MAGIC_COLOR),
    RECEIPT("Receipt", "Scanning receipt...", AspectPreset.RECEIPT, ScanFilterType.BW_DOCUMENT),
    BUSINESS_CARD("Business Card", "Scanning card...", AspectPreset.BUSINESS_CARD, ScanFilterType.MAGIC_COLOR),
    WHITEBOARD("Whiteboard", "Scanning board...", AspectPreset.AUTO, ScanFilterType.WHITEBOARD),
    UNKNOWN("Document", "Scanning...", AspectPreset.AUTO, ScanFilterType.AUTO_ENHANCE)
}

@Serializable
enum class ScanCategoryMode(
    val label: String,
    val forcedType: ScanObjectType?
) {
    AUTO("Auto", null),
    DOCUMENT("Document", ScanObjectType.DOCUMENT),
    BOOK("Book", ScanObjectType.BOOK),
    ID_CARD("ID Card", ScanObjectType.ID_CARD),
    RECEIPT("Receipt", ScanObjectType.RECEIPT),
    WHITEBOARD("Whiteboard", ScanObjectType.WHITEBOARD),
    BUSINESS_CARD("Card", ScanObjectType.BUSINESS_CARD)
}

@Serializable
enum class ScanQualityPreset(val label: String, val jpegQuality: Int, val maxLongSidePx: Int) {
    STANDARD("Standard", 78, 1900),
    HIGH("High", 90, 2600),
    ORIGINAL("Original", 98, 4000)
}

@Serializable
data class ScanFilterParams(
    val filterType: ScanFilterType = ScanFilterType.AUTO_ENHANCE,
    val enhanceEnabled: Boolean = true,
    val brightness: Float = 0f,        // -0.45f .. +0.45f
    val contrast: Float = 1f,          // 0.6f .. 1.8f
    val sharpness: Float = 0.25f,      // 0f .. 1f
    val shadowRemoval: Float = 0.70f,  // 0f .. 1f
    val denoise: Boolean = true,
    val deskew: Boolean = true,
    val dewarpCurved: Boolean = false,
    val strokeThickness: Float = 0f,   // -1f (thinner) .. +1f (bolder ink in B&W)
    val freeRotateDegrees: Float = 0f, // -15f .. +15f
    val flipHorizontal: Boolean = false,
    val flipVertical: Boolean = false
) {
    companion object {
        val PASS_THROUGH = ScanFilterParams(
            filterType = ScanFilterType.ORIGINAL,
            enhanceEnabled = false,
            brightness = 0f,
            contrast = 1f,
            sharpness = 0f,
            shadowRemoval = 0f,
            denoise = false,
            deskew = false,
            dewarpCurved = false,
            strokeThickness = 0f,
            freeRotateDegrees = 0f,
            flipHorizontal = false,
            flipVertical = false
        )
    }
}

enum class ScannerStep {
    PRE_PERMISSION,
    CAMERA,
    CROP_REVIEW,
    ENHANCE,
    EXPORT
}

enum class CameraAccessState {
    CHECKING,
    PRE_PERMISSION,
    READY,
    DENIED,
    PERMANENTLY_DENIED,
    NO_CAMERA,
    CAMERA_BUSY,
    ERROR
}

enum class CameraGuidance(val message: String) {
    PRO_SCAN_OFF("Pro Scan Off • Manual capture"),
    PLACE_DOC("Searching for documents"),
    MOVE_CLOSER("Move closer"),
    HOLD_STEADY("Hold steady..."),
    DOC_DETECTED("Scanning..."),
    LOW_LIGHT("Too dark, turn on flash"),
    REDUCE_GLARE("Reduce glare")
}

@Serializable
enum class ScanExportFormat(val label: String, val ext: String) {
    PDF("PDF Document", "pdf"),
    JPG("JPG Images", "jpg"),
    PNG("PNG Images", "png"),
    DOCX("Word Document", "docx"),
    TXT("Plain Text (OCR)", "txt")
}

data class ScanPipelineDebugData(
    val sourceWidthPx: Int = 0,
    val sourceHeightPx: Int = 0,
    val warpedWidthPx: Int = 0,
    val warpedHeightPx: Int = 0,
    val cropAreaRatio: Float = 0f,
    val borderDarknessFraction: Float = 0f,
    val paperMeanLuma: Float = 0f,
    val paperNoiseStd: Float = 0f,
    val textSharpnessLapVar: Float = 0f,
    val residualTiltDeg: Float = 0f,
    val pipelineTimeMs: Long = 0L,
    val stageTimingsMs: Map<String, Long> = emptyMap(),
    val refinedOverlayBitmap: Bitmap? = null,
    val tightenedOverlayBitmap: Bitmap? = null,
    val warpedBitmap: Bitmap? = null,
    val whiteBalancedBitmap: Bitmap? = null,
    val illuminationCorrectedBitmap: Bitmap? = null,
    val finalBitmap: Bitmap? = null
)

data class ScannedPage(
    val id: String = UUID.randomUUID().toString(),
    val rawFile: File,
    val quad: ScanQuad = ScanQuad.DEFAULT_INSET,
    val lastAutoOrFullQuad: ScanQuad? = null,
    val userEditedCrop: Boolean = false,
    val aspectPreset: AspectPreset = AspectPreset.AUTO,
    val detectedObjectType: ScanObjectType = ScanObjectType.UNKNOWN,
    val rotationDegrees: Int = 0,
    val filterParams: ScanFilterParams = ScanFilterParams(),
    val croppedPreviewFile: File? = null,
    val enhancedPreviewFile: File? = null,
    val fullEnhancedFile: File? = null,
    val ocrText: String = "",
    val ocrBoxes: List<OcrWordBox> = emptyList(),
    val widthPx: Int = 0,
    val heightPx: Int = 0,
    val fromGoogleScanner: Boolean = false,
    val debugData: ScanPipelineDebugData? = null
) {
    fun isUntouchedGoogleScan(): Boolean =
        fromGoogleScanner &&
            quad == ScanQuad.FULL &&
            rotationDegrees == 0 &&
            filterParams.filterType == ScanFilterType.ORIGINAL &&
            !filterParams.enhanceEnabled &&
            !filterParams.deskew &&
            !filterParams.dewarpCurved &&
            filterParams.freeRotateDegrees == 0f &&
            !filterParams.flipHorizontal &&
            !filterParams.flipVertical &&
            filterParams.brightness == 0f &&
            filterParams.contrast == 1f &&
            filterParams.sharpness == 0f &&
            filterParams.shadowRemoval == 0f &&
            !filterParams.denoise
}

data class ScanExportOptions(
    val fileName: String,
    val format: ScanExportFormat = ScanExportFormat.PDF,
    val pageSize: PdfPageSize = PdfPageSize.A4,
    val marginPt: Float = 18f,
    val qualityPreset: ScanQualityPreset = ScanQualityPreset.HIGH,
    val quality: Int = 90,
    val targetSizeKb: Int = 0,
    val searchablePdf: Boolean = true,
    val ocrLanguage: OcrLanguage = OcrLanguage.ENGLISH,
    val applyWatermark: Boolean = true
)

data class ExportedScanResult(
    val file: File,
    val fileName: String,
    val mimeType: String,
    val format: ScanExportFormat,
    val ocrTextCombined: String = ""
)

data class PreviewCropDraft(
    val rawFile: File,
    val previewBitmap: Bitmap?,
    val quad: ScanQuad,
    val cropState: CropState? = null,
    val lastAutoOrFullQuad: ScanQuad = quad,
    val rotationDegrees: Int = 0,
    val aspectPreset: AspectPreset = AspectPreset.AUTO,
    val aspectLocked: Boolean = false,
    val userEdited: Boolean = false,
    val cropResetRevision: Int = 0,
    val detectedObjectType: ScanObjectType = ScanObjectType.UNKNOWN,
    val objectConfidence: Float = 0f,
    val editingPageId: String? = null
)

@Serializable
data class SerializedScanPage(
    val id: String,
    val rawFilePath: String,
    val quad: ScanQuad,
    val lastAutoOrFullQuad: ScanQuad? = null,
    val userEditedCrop: Boolean = false,
    val aspectPreset: AspectPreset = AspectPreset.AUTO,
    val detectedObjectType: ScanObjectType = ScanObjectType.UNKNOWN,
    val rotationDegrees: Int = 0,
    val filterParams: ScanFilterParams = ScanFilterParams(),
    val croppedPreviewPath: String? = null,
    val enhancedPreviewPath: String? = null,
    val fullEnhancedPath: String? = null,
    val ocrText: String = "",
    val widthPx: Int = 0,
    val heightPx: Int = 0,
    val fromGoogleScanner: Boolean = false
)

@Serializable
data class ScannerSessionSnapshot(
    val updatedAtMs: Long = System.currentTimeMillis(),
    val selectedPageIndex: Int = 0,
    val scanCategoryMode: ScanCategoryMode = ScanCategoryMode.AUTO,
    val exportFormat: ScanExportFormat = ScanExportFormat.PDF,
    val fileName: String = "",
    val pages: List<SerializedScanPage> = emptyList()
)
