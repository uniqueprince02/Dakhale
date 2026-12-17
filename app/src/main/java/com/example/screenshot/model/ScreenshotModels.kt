package com.example.screenshot.model

import com.example.model.PdfPageSize
import kotlinx.serialization.Serializable
import java.util.UUID

enum class ScreenshotScriptLanguage(
    val id: String,
    val label: String,
    val shortLabel: String,
    val hasBundledOcrModel: Boolean
) {
    AUTO("auto", "Auto (Multi-script)", "Auto", true),
    LATIN("latin", "Latin (English / EU)", "Latin", true),
    DEVANAGARI("devanagari", "Devanagari (Hindi / Marathi)", "Devanagari", true),
    CHINESE("chinese", "Chinese", "Chinese", true),
    JAPANESE("japanese", "Japanese", "Japanese", true),
    KOREAN("korean", "Korean", "Korean", true),
    KANNADA("kannada", "Kannada (Manual font & layout)", "Kannada", false),
    TAMIL("tamil", "Tamil (Manual font & layout)", "Tamil", false),
    TELUGU("telugu", "Telugu (Manual font & layout)", "Telugu", false),
    ARABIC("arabic", "Arabic (Manual font & layout)", "Arabic", false);

    companion object {
        fun fromId(id: String?): ScreenshotScriptLanguage =
            entries.firstOrNull { it.id == id } ?: AUTO
    }
}

enum class ScreenshotTextAlign(val label: String) {
    START("Left"),
    CENTER("Center"),
    END("Right")
}

enum class InpaintMode {
    SOLID,
    VERTICAL_GRADIENT,
    HORIZONTAL_GRADIENT,
    COMPLEX_BLUR
}

@Serializable
data class InpaintSample(
    val mode: InpaintMode = InpaintMode.SOLID,
    val primaryColorArgb: Long = 0xFFFFFFFFL,
    val secondaryColorArgb: Long = 0xFFFFFFFFL
)

@Serializable
data class DetectedWordBox(
    val id: String = UUID.randomUUID().toString(),
    val text: String,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
)

@Serializable
data class DetectedTextBlock(
    val id: String = UUID.randomUUID().toString(),
    val originalText: String,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val angleDeg: Float = 0f,
    val words: List<DetectedWordBox> = emptyList(),
    val estimatedFontSizePx: Float = 28f,
    val estimatedTextColorArgb: Long = 0xFF1F1A17L,
    val estimatedBold: Boolean = false,
    val estimatedItalic: Boolean = false,
    val estimatedAlign: ScreenshotTextAlign = ScreenshotTextAlign.START,
    val estimatedFontId: String = "roboto",
    val inpaintSample: InpaintSample = InpaintSample(),
    val paragraphGroupId: Int = 0,
    val columnIndex: Int = 0,
    val isDeleted: Boolean = false,
    val replacementLayerId: String? = null
) {
    val width: Float get() = (right - left).coerceAtLeast(1f)
    val height: Float get() = (bottom - top).coerceAtLeast(1f)
    val centerX: Float get() = (left + right) * 0.5f
    val centerY: Float get() = (top + bottom) * 0.5f
}

@Serializable
data class ExtractedParagraph(
    val id: Int,
    val text: String,
    val columnIndex: Int,
    val blockIds: List<String>
)

enum class SensitiveKind(val label: String) {
    EMAIL("Email address"),
    PHONE("Phone number"),
    CARD("Card / account number"),
    URL("URL / link"),
    UPI("UPI ID"),
    NAME("Name / contact")
}

data class SensitiveMatch(
    val id: String = UUID.randomUUID().toString(),
    val kind: SensitiveKind,
    val matchedText: String,
    val blockId: String,
    val leftPx: Float,
    val topPx: Float,
    val rightPx: Float,
    val bottomPx: Float,
    val isSelected: Boolean = true
)

enum class ScreenshotToolbarTool(val label: String) {
    SELECT("Select"),
    TEXT_BOXES("Edit text"),
    ADD_TEXT("Add text"),
    HIGHLIGHT("Highlight"),
    DRAW("Draw"),
    SHAPE("Shapes"),
    STEP_NUMBER("Steps"),
    STICKER("Stickers"),
    BLUR_REDACT("Blur / Hide"),
    SPOTLIGHT("Spotlight"),
    MAGNIFIER("Magnifier"),
    CROP("Crop & Fit"),
    FRAME("Frame")
}

enum class ScreenshotMarkupShapeType(val label: String) {
    RECT("Rectangle"),
    ROUNDED_RECT("Rounded box"),
    ELLIPSE("Circle / Oval"),
    ARROW("Arrow"),
    LINE("Line"),
    CALLOUT("Callout bubble")
}

enum class ScreenshotRedactMode(val label: String) {
    BLUR("Blur"),
    PIXELATE("Pixelate"),
    SOLID_BLACK("Redact")
}

enum class ScreenshotStrokeStyle(val label: String) {
    PEN("Pen"),
    MARKER("Marker")
}

enum class ScreenshotBackdropStyle(val label: String) {
    NONE("Original"),
    SOLID("Solid"),
    GRADIENT_WARM("Dakhale Glow"),
    GRADIENT_OCEAN("Ocean"),
    GRADIENT_SLATE("Midnight"),
    PHONE_FRAME("Phone Frame")
}

@Serializable
data class StrokePoint(
    val x: Float,
    val y: Float
)

@Serializable
data class ScreenshotCropRect(
    val leftFrac: Float = 0f,
    val topFrac: Float = 0f,
    val rightFrac: Float = 1f,
    val bottomFrac: Float = 1f,
    val quarterTurns: Int = 0,
    val freeRotateDeg: Float = 0f,
    val flipH: Boolean = false,
    val flipV: Boolean = false,
    val resizeWidthPx: Int? = null,
    val resizeHeightPx: Int? = null
) {
    val isIdentity: Boolean
        get() = leftFrac <= 0.001f &&
            topFrac <= 0.001f &&
            rightFrac >= 0.999f &&
            bottomFrac >= 0.999f &&
            (quarterTurns % 4) == 0 &&
            kotlin.math.abs(freeRotateDeg) < 0.1f &&
            !flipH &&
            !flipV &&
            resizeWidthPx == null &&
            resizeHeightPx == null
}

@Serializable
data class ScreenshotFrameSpec(
    val enabled: Boolean = false,
    val backdropStyle: ScreenshotBackdropStyle = ScreenshotBackdropStyle.NONE,
    val backdropColorArgb: Long = 0xFFF3ECE6L,
    val paddingFraction: Float = 0.06f,
    val cornerRadiusPx: Float = 28f,
    val shadowEnabled: Boolean = true
)

@Serializable
sealed interface ScreenshotLayer {
    val id: String
    val name: String
    val isVisible: Boolean
    val isLocked: Boolean
    val groupId: String?
    val opacity: Float
    val zIndex: Int

    fun withBase(
        isVisible: Boolean = this.isVisible,
        isLocked: Boolean = this.isLocked,
        groupId: String? = this.groupId,
        opacity: Float = this.opacity,
        zIndex: Int = this.zIndex,
        name: String = this.name
    ): ScreenshotLayer
}

@Serializable
data class ReplacedTextLayer(
    override val id: String = UUID.randomUUID().toString(),
    override val name: String = "Edited text",
    override val isVisible: Boolean = true,
    override val isLocked: Boolean = false,
    override val groupId: String? = null,
    override val opacity: Float = 1f,
    override val zIndex: Int = 0,
    val blockId: String,
    val originalText: String,
    val text: String,
    val xPx: Float,
    val yPx: Float,
    val widthPx: Float,
    val heightPx: Float,
    val rotationDeg: Float = 0f,
    val fontId: String = "roboto",
    val fontSizePx: Float = 28f,
    val textColorArgb: Long = 0xFF1F1A17L,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val highlightColorArgb: Long? = null,
    val backgroundFillArgb: Long? = null,
    val strokeColorArgb: Long? = null,
    val strokeWidthPx: Float = 2.5f,
    val shadowEnabled: Boolean = false,
    val align: ScreenshotTextAlign = ScreenshotTextAlign.START,
    val lineSpacingMult: Float = 1.15f,
    val inpaintSample: InpaintSample = InpaintSample(),
    val inpaintLeftPx: Float,
    val inpaintTopPx: Float,
    val inpaintRightPx: Float,
    val inpaintBottomPx: Float
) : ScreenshotLayer {
    override fun withBase(
        isVisible: Boolean,
        isLocked: Boolean,
        groupId: String?,
        opacity: Float,
        zIndex: Int,
        name: String
    ): ScreenshotLayer = copy(
        isVisible = isVisible,
        isLocked = isLocked,
        groupId = groupId,
        opacity = opacity,
        zIndex = zIndex,
        name = name
    )
}

@Serializable
data class AddedTextLayer(
    override val id: String = UUID.randomUUID().toString(),
    override val name: String = "Text",
    override val isVisible: Boolean = true,
    override val isLocked: Boolean = false,
    override val groupId: String? = null,
    override val opacity: Float = 1f,
    override val zIndex: Int = 0,
    val text: String = "New text",
    val xPx: Float,
    val yPx: Float,
    val widthPx: Float,
    val heightPx: Float,
    val rotationDeg: Float = 0f,
    val fontId: String = "inter",
    val fontSizePx: Float = 36f,
    val textColorArgb: Long = 0xFF1F1A17L,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val highlightColorArgb: Long? = null,
    val backgroundFillArgb: Long? = null,
    val strokeColorArgb: Long? = null,
    val strokeWidthPx: Float = 2.5f,
    val shadowEnabled: Boolean = false,
    val align: ScreenshotTextAlign = ScreenshotTextAlign.CENTER,
    val lineSpacingMult: Float = 1.18f
) : ScreenshotLayer {
    override fun withBase(
        isVisible: Boolean,
        isLocked: Boolean,
        groupId: String?,
        opacity: Float,
        zIndex: Int,
        name: String
    ): ScreenshotLayer = copy(
        isVisible = isVisible,
        isLocked = isLocked,
        groupId = groupId,
        opacity = opacity,
        zIndex = zIndex,
        name = name
    )
}

@Serializable
data class ShapeLayer(
    override val id: String = UUID.randomUUID().toString(),
    override val name: String = "Shape",
    override val isVisible: Boolean = true,
    override val isLocked: Boolean = false,
    override val groupId: String? = null,
    override val opacity: Float = 1f,
    override val zIndex: Int = 0,
    val shapeType: ScreenshotMarkupShapeType = ScreenshotMarkupShapeType.ROUNDED_RECT,
    val leftPx: Float,
    val topPx: Float,
    val rightPx: Float,
    val bottomPx: Float,
    val strokeColorArgb: Long = 0xFFC4501BL,
    val fillColorArgb: Long? = null,
    val strokeWidthPx: Float = 6f,
    val rotationDeg: Float = 0f,
    val calloutText: String = ""
) : ScreenshotLayer {
    override fun withBase(
        isVisible: Boolean,
        isLocked: Boolean,
        groupId: String?,
        opacity: Float,
        zIndex: Int,
        name: String
    ): ScreenshotLayer = copy(
        isVisible = isVisible,
        isLocked = isLocked,
        groupId = groupId,
        opacity = opacity,
        zIndex = zIndex,
        name = name
    )
}

@Serializable
data class NumberStepLayer(
    override val id: String = UUID.randomUUID().toString(),
    override val name: String = "Step badge",
    override val isVisible: Boolean = true,
    override val isLocked: Boolean = false,
    override val groupId: String? = null,
    override val opacity: Float = 1f,
    override val zIndex: Int = 0,
    val number: Int = 1,
    val centerXPx: Float,
    val centerYPx: Float,
    val radiusPx: Float = 26f,
    val badgeColorArgb: Long = 0xFFC4501BL,
    val textColorArgb: Long = 0xFFFFFFFFL
) : ScreenshotLayer {
    override fun withBase(
        isVisible: Boolean,
        isLocked: Boolean,
        groupId: String?,
        opacity: Float,
        zIndex: Int,
        name: String
    ): ScreenshotLayer = copy(
        isVisible = isVisible,
        isLocked = isLocked,
        groupId = groupId,
        opacity = opacity,
        zIndex = zIndex,
        name = name
    )
}

@Serializable
data class StickerLayer(
    override val id: String = UUID.randomUUID().toString(),
    override val name: String = "Sticker",
    override val isVisible: Boolean = true,
    override val isLocked: Boolean = false,
    override val groupId: String? = null,
    override val opacity: Float = 1f,
    override val zIndex: Int = 0,
    val emoji: String = "✅",
    val centerXPx: Float,
    val centerYPx: Float,
    val sizePx: Float = 72f,
    val rotationDeg: Float = 0f
) : ScreenshotLayer {
    override fun withBase(
        isVisible: Boolean,
        isLocked: Boolean,
        groupId: String?,
        opacity: Float,
        zIndex: Int,
        name: String
    ): ScreenshotLayer = copy(
        isVisible = isVisible,
        isLocked = isLocked,
        groupId = groupId,
        opacity = opacity,
        zIndex = zIndex,
        name = name
    )
}

@Serializable
data class HighlightLayer(
    override val id: String = UUID.randomUUID().toString(),
    override val name: String = "Highlight",
    override val isVisible: Boolean = true,
    override val isLocked: Boolean = false,
    override val groupId: String? = null,
    override val opacity: Float = 0.42f,
    override val zIndex: Int = 0,
    val leftPx: Float,
    val topPx: Float,
    val rightPx: Float,
    val bottomPx: Float,
    val colorArgb: Long = 0xFFFDE047L,
    val rotationDeg: Float = 0f
) : ScreenshotLayer {
    override fun withBase(
        isVisible: Boolean,
        isLocked: Boolean,
        groupId: String?,
        opacity: Float,
        zIndex: Int,
        name: String
    ): ScreenshotLayer = copy(
        isVisible = isVisible,
        isLocked = isLocked,
        groupId = groupId,
        opacity = opacity,
        zIndex = zIndex,
        name = name
    )
}

@Serializable
data class FreehandStrokeLayer(
    override val id: String = UUID.randomUUID().toString(),
    override val name: String = "Drawing",
    override val isVisible: Boolean = true,
    override val isLocked: Boolean = false,
    override val groupId: String? = null,
    override val opacity: Float = 1f,
    override val zIndex: Int = 0,
    val style: ScreenshotStrokeStyle = ScreenshotStrokeStyle.PEN,
    val colorArgb: Long = 0xFFC4501BL,
    val strokeWidthPx: Float = 8f,
    val points: List<StrokePoint> = emptyList()
) : ScreenshotLayer {
    override fun withBase(
        isVisible: Boolean,
        isLocked: Boolean,
        groupId: String?,
        opacity: Float,
        zIndex: Int,
        name: String
    ): ScreenshotLayer = copy(
        isVisible = isVisible,
        isLocked = isLocked,
        groupId = groupId,
        opacity = opacity,
        zIndex = zIndex,
        name = name
    )
}

@Serializable
data class BlurRedactLayer(
    override val id: String = UUID.randomUUID().toString(),
    override val name: String = "Privacy mask",
    override val isVisible: Boolean = true,
    override val isLocked: Boolean = false,
    override val groupId: String? = null,
    override val opacity: Float = 1f,
    override val zIndex: Int = 0,
    val mode: ScreenshotRedactMode = ScreenshotRedactMode.BLUR,
    val leftPx: Float,
    val topPx: Float,
    val rightPx: Float,
    val bottomPx: Float,
    val intensity: Float = 0.75f
) : ScreenshotLayer {
    override fun withBase(
        isVisible: Boolean,
        isLocked: Boolean,
        groupId: String?,
        opacity: Float,
        zIndex: Int,
        name: String
    ): ScreenshotLayer = copy(
        isVisible = isVisible,
        isLocked = isLocked,
        groupId = groupId,
        opacity = opacity,
        zIndex = zIndex,
        name = name
    )
}

@Serializable
data class SpotlightLayer(
    override val id: String = UUID.randomUUID().toString(),
    override val name: String = "Spotlight",
    override val isVisible: Boolean = true,
    override val isLocked: Boolean = false,
    override val groupId: String? = null,
    override val opacity: Float = 1f,
    override val zIndex: Int = 0,
    val leftPx: Float,
    val topPx: Float,
    val rightPx: Float,
    val bottomPx: Float,
    val dimAlpha: Float = 0.62f,
    val cornerRadiusPx: Float = 22f
) : ScreenshotLayer {
    override fun withBase(
        isVisible: Boolean,
        isLocked: Boolean,
        groupId: String?,
        opacity: Float,
        zIndex: Int,
        name: String
    ): ScreenshotLayer = copy(
        isVisible = isVisible,
        isLocked = isLocked,
        groupId = groupId,
        opacity = opacity,
        zIndex = zIndex,
        name = name
    )
}

@Serializable
data class MagnifierLayer(
    override val id: String = UUID.randomUUID().toString(),
    override val name: String = "Magnifier",
    override val isVisible: Boolean = true,
    override val isLocked: Boolean = false,
    override val groupId: String? = null,
    override val opacity: Float = 1f,
    override val zIndex: Int = 0,
    val sourceCenterXPx: Float,
    val sourceCenterYPx: Float,
    val displayCenterXPx: Float,
    val displayCenterYPx: Float,
    val radiusPx: Float = 96f,
    val zoomFactor: Float = 2.0f,
    val borderColorArgb: Long = 0xFFC4501BL
) : ScreenshotLayer {
    override fun withBase(
        isVisible: Boolean,
        isLocked: Boolean,
        groupId: String?,
        opacity: Float,
        zIndex: Int,
        name: String
    ): ScreenshotLayer = copy(
        isVisible = isVisible,
        isLocked = isLocked,
        groupId = groupId,
        opacity = opacity,
        zIndex = zIndex,
        name = name
    )
}

@Serializable
data class ScreenshotPageState(
    val id: String = UUID.randomUUID().toString(),
    val sourceUriString: String? = null,
    val sourceDisplayName: String = "",
    val sourceFilePath: String = "",
    val sourceWidthPx: Int = 1080,
    val sourceHeightPx: Int = 1920,
    val sourceWasProtectedPdf: Boolean = false,
    val ocrLanguage: ScreenshotScriptLanguage = ScreenshotScriptLanguage.AUTO,
    val detectedBlocks: List<DetectedTextBlock> = emptyList(),
    val deletedBlockIds: Set<String> = emptySet(),
    val deletedBlockSamples: Map<String, InpaintSample> = emptyMap(),
    val layers: List<ScreenshotLayer> = emptyList(),
    val cropSpec: ScreenshotCropRect = ScreenshotCropRect(),
    val frameSpec: ScreenshotFrameSpec = ScreenshotFrameSpec(),
    val extractedParagraphs: List<ExtractedParagraph> = emptyList(),
    val detectedTables: List<List<List<String>>> = emptyList()
)

enum class ScreenshotExportFormat(val ext: String, val mimeType: String, val label: String) {
    PNG("png", "image/png", "PNG"),
    JPG("jpg", "image/jpeg", "JPG"),
    WEBP("webp", "image/webp", "WebP"),
    PDF("pdf", "application/pdf", "PDF")
}

data class ScreenshotExportOptions(
    val format: ScreenshotExportFormat = ScreenshotExportFormat.PNG,
    val jpgQuality: Int = 92,
    val pdfPageSize: PdfPageSize = PdfPageSize.FIT_IMAGE,
    val removeMetadata: Boolean = true,
    val applyWatermark: Boolean = false,
    val replaceOriginalConfirmed: Boolean = false
)

data class ScreenshotEditorSnapshot(
    val pages: List<ScreenshotPageState>,
    val activePageIndex: Int,
    val selectedLayerIds: Set<String>,
    val selectedBlockIds: Set<String>
)

@Serializable
data class ScreenshotProjectDraft(
    val id: String = "active_draft",
    val updatedAtMs: Long = System.currentTimeMillis(),
    val activePageIndex: Int = 0,
    val pages: List<ScreenshotPageState> = emptyList()
)

data class RecentScreenshotItem(
    val uriString: String,
    val displayName: String,
    val dateAddedSec: Long,
    val widthPx: Int,
    val heightPx: Int
)
