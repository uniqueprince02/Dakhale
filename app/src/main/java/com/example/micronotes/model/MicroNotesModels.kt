package com.example.micronotes.model

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable

const val MM_TO_PT = 72f / 25.4f
const val PT_TO_MM = 25.4f / 72f

@Serializable
enum class MicroPaperSize(
    val label: String,
    val widthMm: Float,
    val heightMm: Float
) {
    A4("A4", 210f, 297f),
    A3("A3", 297f, 420f),
    A5("A5", 148f, 210f),
    LETTER("Letter", 215.9f, 279.4f),
    LEGAL("Legal", 215.9f, 355.6f),
    CUSTOM("Custom", 210f, 297f)
}

@Serializable
enum class MicroOrientation(val label: String) {
    AUTO("Auto"),
    PORTRAIT("Portrait"),
    LANDSCAPE("Landscape")
}

@Serializable
enum class MicroPageOrder(val label: String) {
    ROW_MAJOR("Left → Right, down"),
    COLUMN_MAJOR("Top → Bottom, right"),
    SNAKE("Snake")
}

@Serializable
enum class MicroReadingDirection(val label: String) {
    LTR("Left-to-right"),
    RTL("Right-to-left")
}

@Serializable
enum class MicroScaleMode(val label: String) {
    FIT("Fit"),
    FILL("Fill"),
    SMART_CROP("Smart crop")
}

@Serializable
enum class MicroColorMode(val label: String) {
    COLOR("Colour"),
    GRAYSCALE("Grayscale"),
    BLACK_AND_WHITE("B&W"),
    INK_SAVER("Ink saver")
}

@Serializable
enum class MicroDuplexMode(val label: String) {
    SINGLE_SIDED("Single-sided"),
    LONG_EDGE("Flip on long edge"),
    SHORT_EDGE("Flip on short edge"),
    MANUAL_DUPLEX("Manual duplex")
}

@Serializable
enum class MicroOutputMode(val label: String) {
    N_UP("N-up sheets"),
    BOOKLET("Booklet")
}

@Serializable
enum class MicroLayoutMode(val label: String) {
    SEQUENTIAL("Sequential"),
    FRONT_BACK_SPLIT("Front & back split"),
    BOOKLET("Booklet")
}

enum class MicroScreenStage {
    ENTRY,
    PAGES,
    STUDIO
}

@Serializable
enum class LegibilityLevel {
    GREEN,
    YELLOW,
    RED
}

@Immutable
@Serializable
data class MicroMargins(
    val sheetMarginMm: Float = 5f,
    val gapMm: Float = 2f,
    val bindingMarginMm: Float = 0f,
    val printableBleedSafeArea: Boolean = true
)

@Immutable
@Serializable
data class MicroDecorationOptions(
    val thinBorder: Boolean = true,
    val cutOrFoldMarks: Boolean = true,
    val cellPageNumbers: Boolean = true,
    val watermarkPageNumbers: Boolean = false,
    val watermarkOpacity: Float = 0.22f,
    val headerLine: Boolean = false,
    val headerFontSizePt: Float = 7f,
    val pageNumFontSizePt: Float = 5.5f,
    val embedBookmarks: Boolean = true,
    val slidesNotesSpace: Boolean = false
)

@Immutable
@Serializable
data class MicroImageOptions(
    val colorMode: MicroColorMode = MicroColorMode.GRAYSCALE,
    val sharpenTinyText: Boolean = false,
    val sharpenDpi: Int = 450,
    val boostContrast: Boolean = false
) {
    val requiresRasterization: Boolean
        get() = colorMode != MicroColorMode.COLOR || sharpenTinyText || boostContrast
}

@Immutable
@Serializable
data class MicroNotesConfig(
    val outputMode: MicroOutputMode = MicroOutputMode.N_UP,
    val layoutMode: MicroLayoutMode = MicroLayoutMode.SEQUENTIAL,
    val sizeAdjustPercent: Int = 90,
    val showMeasuringRuler: Boolean = false,
    val showGuideBlocks: Boolean = false,
    val maxCompatibilityFile: Boolean = false,
    val paperSize: MicroPaperSize = MicroPaperSize.A4,
    val customPaperWidthMm: Float = 210f,
    val customPaperHeightMm: Float = 297f,
    val orientation: MicroOrientation = MicroOrientation.LANDSCAPE,
    val pagesPerSheet: Int = 8,
    val useCustomGrid: Boolean = false,
    val customRows: Int = 2,
    val customCols: Int = 4,
    val pageOrder: MicroPageOrder = MicroPageOrder.ROW_MAJOR,
    val readingDirection: MicroReadingDirection = MicroReadingDirection.LTR,
    val scaleMode: MicroScaleMode = MicroScaleMode.SMART_CROP,
    val sameCropForAllPages: Boolean = false,
    val margins: MicroMargins = MicroMargins(),
    val decorations: MicroDecorationOptions = MicroDecorationOptions(),
    val imageOptions: MicroImageOptions = MicroImageOptions(),
    val duplexMode: MicroDuplexMode = MicroDuplexMode.LONG_EDGE,
    val manualFlipEdge: MicroDuplexMode = MicroDuplexMode.LONG_EDGE,
    val manualFaceUpFeed: Boolean = false,
    val startBackSideOnNewSheet: Boolean = false,
    val startEachDocOnFreshSheet: Boolean = false,
    val bookletCreepMmPerSheet: Float = 0f,
    val removeBlankPagesAuto: Boolean = false,
    val frontOffsetXmm: Float = 0f,
    val frontOffsetYmm: Float = 0f,
    val backOffsetXmm: Float = 0f,
    val backOffsetYmm: Float = 0f,
    val activePresetId: String = "micro_8up",
    val activePrinterProfileName: String = "Default"
) {
    val isBookletEffective: Boolean
        get() = layoutMode == MicroLayoutMode.BOOKLET || outputMode == MicroOutputMode.BOOKLET

    val effectivePagesPerSide: Int
        get() = when {
            isBookletEffective -> 2
            useCustomGrid -> (customRows.coerceAtLeast(1) * customCols.coerceAtLeast(1))
            else -> pagesPerSheet.coerceAtLeast(1)
        }
}

@Immutable
@Serializable
data class MicroPreset(
    val id: String,
    val name: String,
    val subtitle: String,
    val config: MicroNotesConfig,
    val isBuiltIn: Boolean = true
)

object BuiltInMicroPresets {
    val all: List<MicroPreset> = listOf(
        MicroPreset(
            id = "micro_8up",
            name = "Micro notes 8-up",
            subtitle = "A4 landscape, 2×4, grayscale, crop margins",
            config = MicroNotesConfig(
                outputMode = MicroOutputMode.N_UP,
                paperSize = MicroPaperSize.A4,
                orientation = MicroOrientation.LANDSCAPE,
                pagesPerSheet = 8,
                useCustomGrid = true,
                customRows = 2,
                customCols = 4,
                scaleMode = MicroScaleMode.SMART_CROP,
                margins = MicroMargins(sheetMarginMm = 4f, gapMm = 1.5f, bindingMarginMm = 0f),
                decorations = MicroDecorationOptions(thinBorder = true, cellPageNumbers = true),
                imageOptions = MicroImageOptions(colorMode = MicroColorMode.GRAYSCALE),
                duplexMode = MicroDuplexMode.SHORT_EDGE,
                activePresetId = "micro_8up"
            )
        ),
        MicroPreset(
            id = "revision_6up",
            name = "Revision 6-up",
            subtitle = "A4 portrait, 3×2, grayscale, readable",
            config = MicroNotesConfig(
                outputMode = MicroOutputMode.N_UP,
                paperSize = MicroPaperSize.A4,
                orientation = MicroOrientation.PORTRAIT,
                pagesPerSheet = 6,
                useCustomGrid = true,
                customRows = 3,
                customCols = 2,
                scaleMode = MicroScaleMode.SMART_CROP,
                margins = MicroMargins(sheetMarginMm = 5f, gapMm = 2f),
                decorations = MicroDecorationOptions(thinBorder = true, cellPageNumbers = true, headerLine = true),
                imageOptions = MicroImageOptions(colorMode = MicroColorMode.GRAYSCALE),
                duplexMode = MicroDuplexMode.LONG_EDGE,
                activePresetId = "revision_6up"
            )
        ),
        MicroPreset(
            id = "mini_12up",
            name = "Mini 12-up",
            subtitle = "A4 landscape, 3×4, ultra-compact",
            config = MicroNotesConfig(
                outputMode = MicroOutputMode.N_UP,
                paperSize = MicroPaperSize.A4,
                orientation = MicroOrientation.LANDSCAPE,
                pagesPerSheet = 12,
                useCustomGrid = true,
                customRows = 3,
                customCols = 4,
                scaleMode = MicroScaleMode.SMART_CROP,
                margins = MicroMargins(sheetMarginMm = 3.5f, gapMm = 1.2f),
                decorations = MicroDecorationOptions(thinBorder = true, cellPageNumbers = true, pageNumFontSizePt = 4.5f),
                imageOptions = MicroImageOptions(colorMode = MicroColorMode.GRAYSCALE, boostContrast = true),
                duplexMode = MicroDuplexMode.SHORT_EDGE,
                activePresetId = "mini_12up"
            )
        ),
        MicroPreset(
            id = "handout_2up",
            name = "Handout 2-up",
            subtitle = "A4 portrait, 2×1, colour, crisp vector",
            config = MicroNotesConfig(
                outputMode = MicroOutputMode.N_UP,
                paperSize = MicroPaperSize.A4,
                orientation = MicroOrientation.PORTRAIT,
                pagesPerSheet = 2,
                useCustomGrid = true,
                customRows = 2,
                customCols = 1,
                scaleMode = MicroScaleMode.FIT,
                margins = MicroMargins(sheetMarginMm = 8f, gapMm = 4f),
                decorations = MicroDecorationOptions(thinBorder = true, cellPageNumbers = true),
                imageOptions = MicroImageOptions(colorMode = MicroColorMode.COLOR),
                duplexMode = MicroDuplexMode.LONG_EDGE,
                activePresetId = "handout_2up"
            )
        ),
        MicroPreset(
            id = "slides_6up_notes",
            name = "Slides 6-up + notes",
            subtitle = "A4 portrait, 3×2, ruled lines",
            config = MicroNotesConfig(
                outputMode = MicroOutputMode.N_UP,
                paperSize = MicroPaperSize.A4,
                orientation = MicroOrientation.PORTRAIT,
                pagesPerSheet = 6,
                useCustomGrid = true,
                customRows = 3,
                customCols = 2,
                scaleMode = MicroScaleMode.FIT,
                margins = MicroMargins(sheetMarginMm = 7f, gapMm = 4f),
                decorations = MicroDecorationOptions(
                    thinBorder = true,
                    cellPageNumbers = true,
                    headerLine = true,
                    slidesNotesSpace = true
                ),
                imageOptions = MicroImageOptions(colorMode = MicroColorMode.COLOR),
                duplexMode = MicroDuplexMode.LONG_EDGE,
                activePresetId = "slides_6up_notes"
            )
        ),
        MicroPreset(
            id = "pocket_booklet",
            name = "Pocket booklet (A5 fold)",
            subtitle = "A4 landscape saddle-stitch booklet",
            config = MicroNotesConfig(
                outputMode = MicroOutputMode.BOOKLET,
                layoutMode = MicroLayoutMode.BOOKLET,
                paperSize = MicroPaperSize.A4,
                orientation = MicroOrientation.LANDSCAPE,
                pagesPerSheet = 2,
                useCustomGrid = true,
                customRows = 1,
                customCols = 2,
                scaleMode = MicroScaleMode.FIT,
                margins = MicroMargins(sheetMarginMm = 4f, gapMm = 2f),
                decorations = MicroDecorationOptions(
                    thinBorder = false,
                    cutOrFoldMarks = true,
                    cellPageNumbers = false
                ),
                imageOptions = MicroImageOptions(colorMode = MicroColorMode.GRAYSCALE),
                duplexMode = MicroDuplexMode.SHORT_EDGE,
                activePresetId = "pocket_booklet"
            )
        ),
        MicroPreset(
            id = "exam_16up",
            name = "Exam sheet 16-up",
            subtitle = "Tiny 4×4, high sharpness 450 DPI",
            config = MicroNotesConfig(
                outputMode = MicroOutputMode.N_UP,
                paperSize = MicroPaperSize.A4,
                orientation = MicroOrientation.PORTRAIT,
                pagesPerSheet = 16,
                useCustomGrid = true,
                customRows = 4,
                customCols = 4,
                scaleMode = MicroScaleMode.SMART_CROP,
                margins = MicroMargins(sheetMarginMm = 3f, gapMm = 1f),
                decorations = MicroDecorationOptions(thinBorder = true, cellPageNumbers = true, pageNumFontSizePt = 4f),
                imageOptions = MicroImageOptions(
                    colorMode = MicroColorMode.GRAYSCALE,
                    sharpenTinyText = true,
                    sharpenDpi = 450,
                    boostContrast = true
                ),
                duplexMode = MicroDuplexMode.LONG_EDGE,
                activePresetId = "exam_16up"
            )
        )
    )
}

@Immutable
@Serializable
data class PrinterCalibrationProfile(
    val id: String = "default",
    val name: String = "Default printer",
    val flipEdge: MicroDuplexMode = MicroDuplexMode.LONG_EDGE,
    val frontOffsetXmm: Float = 0f,
    val frontOffsetYmm: Float = 0f,
    val backOffsetXmm: Float = 0f,
    val backOffsetYmm: Float = 0f,
    val faceUpFeed: Boolean = false
)

@Immutable
data class NormalizedRect(
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 1f,
    val bottom: Float = 1f
) {
    val width: Float get() = (right - left).coerceAtLeast(0.05f)
    val height: Float get() = (bottom - top).coerceAtLeast(0.05f)
}

@Immutable
data class MicroSourceDoc(
    val id: String,
    val displayName: String,
    val filePath: String,
    val uriString: String? = null,
    val pageCount: Int,
    val isPasswordProtected: Boolean = false,
    val unlockedPassword: String? = null,
    val pageSizesPt: List<Pair<Float, Float>> = emptyList()
)

@Immutable
data class MicroPageEntry(
    val id: String,
    val sourceDocId: String,
    val sourceDocName: String,
    val originalPageIndex0: Int,
    val displayPageNumber1: Int,
    val extraRotationDeg: Int = 0,
    val isBlank: Boolean = false,
    val isDuplicate: Boolean = false,
    val detectedCrop: NormalizedRect? = null
)

@Immutable
data class MicroCellPlacement(
    val row: Int,
    val col: Int,
    val page: MicroPageEntry?,
    val cellLeftPt: Float,
    val cellBottomPt: Float,
    val cellWidthPt: Float,
    val cellHeightPt: Float,
    val contentLeftPt: Float,
    val contentBottomPt: Float,
    val contentWidthPt: Float,
    val contentHeightPt: Float,
    val scaleFactor: Float,
    val cropRect: NormalizedRect,
    val creepShiftXPt: Float = 0f
)

@Immutable
data class MicroSidePlan(
    val sheetIndex0: Int,
    val isFront: Boolean,
    val sheetWidthPt: Float,
    val sheetHeightPt: Float,
    val rotationDegrees: Int,
    val bindingMarginLeftPt: Float,
    val bindingMarginRightPt: Float,
    val bindingMarginTopPt: Float,
    val bindingMarginBottomPt: Float,
    val offsetXPt: Float,
    val offsetYPt: Float,
    val headerText: String,
    val cells: List<MicroCellPlacement>
) {
    val label: String
        get() = "Sheet ${sheetIndex0 + 1} ${if (isFront) "Front" else "Back"}"
}

@Immutable
data class MicroSheetPlan(
    val sheetIndex0: Int,
    val front: MicroSidePlan,
    val back: MicroSidePlan?
)

@Immutable
data class MicroStats(
    val originalPageCount: Int,
    val sheetCount: Int,
    val sideCount: Int,
    val paperSavedPercent: Int,
    val estimatedCostSaving: Double,
    val minEffectiveFontPt: Float,
    val legibilityLevel: LegibilityLevel,
    val gridRows: Int,
    val gridCols: Int,
    val sheetWidthMm: Float,
    val sheetHeightMm: Float,
    val cellWidthMm: Float,
    val cellHeightMm: Float,
    val summaryLine: String,
    val flipExplanation: String,
    val bookletInstruction: String?,
    val talkBackDescription: String
)
