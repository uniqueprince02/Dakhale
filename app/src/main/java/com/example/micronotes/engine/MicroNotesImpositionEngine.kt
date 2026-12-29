package com.example.micronotes.engine

import com.example.micronotes.model.LegibilityLevel
import com.example.micronotes.model.MM_TO_PT
import com.example.micronotes.model.MicroCellPlacement
import com.example.micronotes.model.MicroDuplexMode
import com.example.micronotes.model.MicroLayoutMode
import com.example.micronotes.model.MicroNotesConfig
import com.example.micronotes.model.MicroOrientation
import com.example.micronotes.model.MicroOutputMode
import com.example.micronotes.model.MicroPageEntry
import com.example.micronotes.model.MicroPageOrder
import com.example.micronotes.model.MicroPaperSize
import com.example.micronotes.model.MicroReadingDirection
import com.example.micronotes.model.MicroScaleMode
import com.example.micronotes.model.MicroSheetPlan
import com.example.micronotes.model.MicroSidePlan
import com.example.micronotes.model.MicroStats
import com.example.micronotes.model.NormalizedRect
import com.example.micronotes.model.PT_TO_MM
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Pure-Kotlin imposition mathematics for Micro Notes N-up, duplex, manual duplex,
 * binding-margin mirroring, booklet saddle-stitch ordering, and legibility estimates.
 */
object MicroNotesImpositionEngine {

    val SUPPORTED_N_UP = listOf(1, 2, 4, 6, 8, 9, 12, 16, 20, 25, 36)

    // Standard printer unprintable safe area inset (in mm) when bleed-free option is on.
    const val PRINTER_SAFE_EDGE_MM = 4.0f

    /**
     * Parses page selection text such as "all", "odd", "even", "1-10, 12, 15-20"
     * and applies optional exclusion ranges (e.g. "3, 7-9"). Returns 1-based page numbers.
     */
    fun parsePageSelection(
        includeSpec: String,
        excludeSpec: String,
        totalPages: Int
    ): List<Int> {
        if (totalPages <= 0) return emptyList()
        val inc = includeSpec.trim().lowercase(Locale.US)
        val included: List<Int> = when {
            inc.isEmpty() || inc == "all" -> (1..totalPages).toList()
            inc == "odd" -> (1..totalPages).filter { it % 2 == 1 }
            inc == "even" -> (1..totalPages).filter { it % 2 == 0 }
            else -> parseRangeTokens(inc, totalPages, preserveOrder = true)
        }
        val excluded = if (excludeSpec.isBlank()) {
            emptySet()
        } else {
            parseRangeTokens(excludeSpec.lowercase(Locale.US), totalPages, preserveOrder = false).toSet()
        }
        return included.filter { it !in excluded }
    }

    private fun parseRangeTokens(spec: String, totalPages: Int, preserveOrder: Boolean): List<Int> {
        val result = if (preserveOrder) mutableListOf<Int>() else linkedSetOf<Int>().toMutableList()
        val seen = mutableSetOf<Int>()
        val tokens = spec.split(',', ';', ' ').map { it.trim() }.filter { it.isNotEmpty() }
        for (token in tokens) {
            if (token.contains('-')) {
                val parts = token.split('-').map { it.trim() }
                val rawStart = parts.getOrNull(0)?.toIntOrNull()
                val rawEnd = parts.getOrNull(1)?.toIntOrNull()
                if (rawStart != null && rawEnd != null) {
                    val step = if (rawStart <= rawEnd) 1 else -1
                    var cur = rawStart
                    while (if (step > 0) cur <= rawEnd else cur >= rawEnd) {
                        if (cur in 1..totalPages && seen.add(cur)) result.add(cur)
                        cur += step
                    }
                } else if (rawStart != null && parts.getOrNull(1).isNullOrEmpty()) {
                    for (cur in rawStart..totalPages) {
                        if (cur in 1..totalPages && seen.add(cur)) result.add(cur)
                    }
                }
            } else {
                val num = token.toIntOrNull()
                if (num != null && num in 1..totalPages && seen.add(num)) {
                    result.add(num)
                }
            }
        }
        return result
    }

    /**
     * Resolves output paper sheet width and height in PDF points (1 pt = 1/72 in).
     */
    fun resolveSheetSizePt(
        config: MicroNotesConfig,
        samplePageWidthPt: Float = 595.28f,
        samplePageHeightPt: Float = 841.89f
    ): Pair<Float, Float> {
        val rawW = if (config.paperSize == MicroPaperSize.CUSTOM) {
            config.customPaperWidthMm.coerceIn(50f, 1000f)
        } else config.paperSize.widthMm
        val rawH = if (config.paperSize == MicroPaperSize.CUSTOM) {
            config.customPaperHeightMm.coerceIn(50f, 1000f)
        } else config.paperSize.heightMm

        val shortMm = min(rawW, rawH)
        val longMm = max(rawW, rawH)

        if (config.isBookletEffective) {
            return Pair(longMm * MM_TO_PT, shortMm * MM_TO_PT)
        }

        return when (config.orientation) {
            MicroOrientation.PORTRAIT -> Pair(shortMm * MM_TO_PT, longMm * MM_TO_PT)
            MicroOrientation.LANDSCAPE -> Pair(longMm * MM_TO_PT, shortMm * MM_TO_PT)
            MicroOrientation.AUTO -> {
                val n = config.effectivePagesPerSide
                val ratio = (samplePageWidthPt / samplePageHeightPt.coerceAtLeast(1f)).coerceIn(0.3f, 3.0f)
                val (pRows, pCols) = chooseGrid(n, shortMm * MM_TO_PT, longMm * MM_TO_PT, ratio, config)
                val (lRows, lCols) = chooseGrid(n, longMm * MM_TO_PT, shortMm * MM_TO_PT, ratio, config)
                val pScale = estimateCellFitScale(shortMm * MM_TO_PT, longMm * MM_TO_PT, pRows, pCols, samplePageWidthPt, samplePageHeightPt, config)
                val lScale = estimateCellFitScale(longMm * MM_TO_PT, shortMm * MM_TO_PT, lRows, lCols, samplePageWidthPt, samplePageHeightPt, config)
                if (lScale > pScale * 1.005f) {
                    Pair(longMm * MM_TO_PT, shortMm * MM_TO_PT)
                } else {
                    Pair(shortMm * MM_TO_PT, longMm * MM_TO_PT)
                }
            }
        }
    }

    /**
     * Picks `(rows, cols)` for N pages per side, choosing the factor pair that maximizes
     * fitted cell scale for the given sheet size and page aspect ratio.
     */
    fun chooseGrid(
        pagesPerSheet: Int,
        sheetWidthPt: Float,
        sheetHeightPt: Float,
        samplePageAspect: Float,
        config: MicroNotesConfig
    ): Pair<Int, Int> {
        if (config.isBookletEffective) return Pair(1, 2)
        if (config.useCustomGrid) {
            return Pair(config.customRows.coerceIn(1, 12), config.customCols.coerceIn(1, 12))
        }
        val n = pagesPerSheet.coerceAtLeast(1)
        val isLandscape = sheetWidthPt > sheetHeightPt
        // Explicit friendly defaults for common values when aspect is near standard A-series
        when (n) {
            1 -> return Pair(1, 1)
            2 -> return if (isLandscape) Pair(1, 2) else Pair(2, 1)
            4 -> return Pair(2, 2)
            6 -> return if (isLandscape) Pair(2, 3) else Pair(3, 2)
            8 -> return if (isLandscape) Pair(2, 4) else Pair(4, 2)
            9 -> return Pair(3, 3)
            12 -> return if (isLandscape) Pair(3, 4) else Pair(4, 3)
            16 -> return Pair(4, 4)
            20 -> return if (isLandscape) Pair(4, 5) else Pair(5, 4)
            25 -> return Pair(5, 5)
            36 -> return Pair(6, 6)
        }
        var bestRows = 1
        var bestCols = n
        var bestScore = -1f
        val maxTry = max(1, sqrt(n.toFloat()).toInt() + 1)
        for (a in 1..maxTry) {
            val b = ceil(n.toFloat() / a).toInt()
            for ((r, c) in listOf(Pair(a, b), Pair(b, a))) {
                val cellW = sheetWidthPt / c
                val cellH = sheetHeightPt / r
                val fitScale = min(cellW / samplePageAspect.coerceAtLeast(0.1f), cellH)
                val wasted = (r * c - n).toFloat() / (r * c)
                val score = fitScale * (1f - wasted * 0.15f)
                if (score > bestScore) {
                    bestScore = score
                    bestRows = r
                    bestCols = c
                }
            }
        }
        return Pair(bestRows, bestCols)
    }

    private fun estimateCellFitScale(
        sheetW: Float,
        sheetH: Float,
        rows: Int,
        cols: Int,
        pageW: Float,
        pageH: Float,
        config: MicroNotesConfig
    ): Float {
        val edgeMm = effectiveSheetMarginMm(config)
        val gapPt = config.margins.gapMm.coerceIn(0f, 10f) * MM_TO_PT
        val bindPt = config.margins.bindingMarginMm.coerceIn(0f, 25f) * MM_TO_PT
        val availW = (sheetW - 2 * edgeMm * MM_TO_PT - bindPt - (cols - 1) * gapPt).coerceAtLeast(10f)
        val availH = (sheetH - 2 * edgeMm * MM_TO_PT - (rows - 1) * gapPt).coerceAtLeast(10f)
        val cellW = availW / cols
        val cellH = availH / rows
        return min(cellW / pageW.coerceAtLeast(1f), cellH / pageH.coerceAtLeast(1f))
    }

    private fun effectiveSheetMarginMm(config: MicroNotesConfig): Float {
        val userMargin = config.margins.sheetMarginMm.coerceIn(0f, 20f)
        return if (config.margins.printableBleedSafeArea) max(userMargin, PRINTER_SAFE_EDGE_MM) else userMargin
    }

    /**
     * Returns grid cell coordinates `(row, col)` in reading order.
     */
    fun orderCellIndices(
        rows: Int,
        cols: Int,
        order: MicroPageOrder,
        rtl: Boolean
    ): List<Pair<Int, Int>> {
        val result = ArrayList<Pair<Int, Int>>(rows * cols)
        when (order) {
            MicroPageOrder.ROW_MAJOR -> {
                for (r in 0 until rows) {
                    for (c in 0 until cols) {
                        val col = if (rtl) cols - 1 - c else c
                        result.add(Pair(r, col))
                    }
                }
            }
            MicroPageOrder.COLUMN_MAJOR -> {
                for (c in 0 until cols) {
                    val col = if (rtl) cols - 1 - c else c
                    for (r in 0 until rows) {
                        result.add(Pair(r, col))
                    }
                }
            }
            MicroPageOrder.SNAKE -> {
                for (r in 0 until rows) {
                    val reverseRow = (r % 2 == 1) xor rtl
                    for (c in 0 until cols) {
                        val col = if (reverseRow) cols - 1 - c else c
                        result.add(Pair(r, col))
                    }
                }
            }
        }
        return result
    }

    /**
     * Exact duplex back-side rotation rule:
     * - Long-edge flip + portrait sheet => 0 deg
     * - Long-edge flip + landscape sheet => 180 deg
     * - Short-edge flip + landscape sheet => 0 deg
     * - Short-edge flip + portrait sheet => 180 deg
     * - Single-sided => 0 deg
     * - Manual duplex => follows `manualFlipEdge`
     */
    fun computeBackRotationDegrees(
        duplexMode: MicroDuplexMode,
        manualFlipEdge: MicroDuplexMode,
        isLandscapeSheet: Boolean
    ): Int {
        val effectiveEdge = when (duplexMode) {
            MicroDuplexMode.SINGLE_SIDED -> return 0
            MicroDuplexMode.MANUAL_DUPLEX -> if (manualFlipEdge == MicroDuplexMode.SHORT_EDGE) {
                MicroDuplexMode.SHORT_EDGE
            } else {
                MicroDuplexMode.LONG_EDGE
            }
            MicroDuplexMode.LONG_EDGE, MicroDuplexMode.SHORT_EDGE -> duplexMode
        }
        return when (effectiveEdge) {
            MicroDuplexMode.LONG_EDGE -> if (isLandscapeSheet) 180 else 0
            MicroDuplexMode.SHORT_EDGE -> if (isLandscapeSheet) 0 else 180
            else -> 0
        }
    }

    /**
     * Returns binding/hole-punch margin distribution `(left, right, top, bottom)` in points
     * for front and back sides, mirrored so holes and staples always line up physically.
     */
    fun computeBindingMarginsPt(
        bindingMarginMm: Float,
        duplexMode: MicroDuplexMode,
        manualFlipEdge: MicroDuplexMode,
        isFront: Boolean
    ): FloatArray {
        val bindPt = bindingMarginMm.coerceIn(0f, 25f) * MM_TO_PT
        if (bindPt <= 0f) return floatArrayOf(0f, 0f, 0f, 0f)
        val effectiveEdge = when (duplexMode) {
            MicroDuplexMode.MANUAL_DUPLEX -> if (manualFlipEdge == MicroDuplexMode.SHORT_EDGE) {
                MicroDuplexMode.SHORT_EDGE
            } else {
                MicroDuplexMode.LONG_EDGE
            }
            else -> duplexMode
        }
        return when (effectiveEdge) {
            MicroDuplexMode.SHORT_EDGE -> {
                if (isFront) floatArrayOf(0f, 0f, bindPt, 0f) else floatArrayOf(0f, 0f, 0f, bindPt)
            }
            else -> {
                if (isFront) floatArrayOf(bindPt, 0f, 0f, 0f) else floatArrayOf(0f, bindPt, 0f, 0f)
            }
        }
    }

    /**
     * Computes saddle-stitch booklet page pairs (1-based) padded to a multiple of 4.
     * Example for 8 pages: Sheet 0 front=[8,1], back=[2,7]; Sheet 1 front=[6,3], back=[4,5].
     * For RTL booklets, left and right slots are swapped cleanly.
     */
    fun buildBookletPairs(
        totalPages: Int,
        rtl: Boolean = false
    ): List<Pair<Pair<Int, Int>, Pair<Int, Int>>> {
        if (totalPages <= 0) return emptyList()
        val padded = ceil(totalPages / 4.0).toInt() * 4
        val sheetCount = padded / 4
        val sheets = ArrayList<Pair<Pair<Int, Int>, Pair<Int, Int>>>(sheetCount)
        for (i in 0 until sheetCount) {
            val frontLeft = padded - 2 * i
            val frontRight = 1 + 2 * i
            val backLeft = 2 + 2 * i
            val backRight = padded - 1 - 2 * i
            val front = if (rtl) Pair(frontRight, frontLeft) else Pair(frontLeft, frontRight)
            val back = if (rtl) Pair(backRight, backLeft) else Pair(backLeft, backRight)
            sheets.add(Pair(front, back))
        }
        return sheets
    }

    /**
     * Builds the ordered front and back side lists for manual duplex printing.
     * Backs are placed in reverse order so taking the stack out without reordering
     * and reinserting lines up pages properly (unless faceUpFeed toggles reversal).
     */
    fun buildManualDuplexOrder(
        sheets: List<MicroSheetPlan>,
        faceUpFeed: Boolean
    ): Pair<List<MicroSidePlan>, List<MicroSidePlan>> {
        val fronts = sheets.map { it.front }
        val backsRaw = sheets.mapNotNull { it.back }
        val backs = if (faceUpFeed) backsRaw else backsRaw.reversed()
        return Pair(fronts, backs)
    }

    /**
     * Renumbers non-blank pages sequentially (1, 2, 3, 4...) in the user's edited order,
     * so deleting, reordering, duplicating, or combining PDFs never shows stale source numbers.
     */
    fun renumberPagesSequentially(pages: List<MicroPageEntry>): List<MicroPageEntry> {
        var nextNum = 1
        return pages.map { entry ->
            if (entry.isBlank) {
                if (entry.displayPageNumber1 == 0) entry else entry.copy(displayPageNumber1 = 0)
            } else {
                val seq = nextNum++
                if (entry.displayPageNumber1 == seq) entry else entry.copy(displayPageNumber1 = seq)
            }
        }
    }

    /**
     * Master imposition planner turning selected pages + config into exact sheet/side/cell plans.
     */
    fun buildSheetPlan(
        pages: List<MicroPageEntry>,
        config: MicroNotesConfig,
        pageSizeLookup: (MicroPageEntry) -> Pair<Float, Float> = { Pair(595.28f, 841.89f) },
        unionCropByDoc: Map<String, NormalizedRect> = emptyMap(),
        estimatedBaseFontPt: Float = 11f,
        costPerSheet: Double = 0.0
    ): Pair<List<MicroSheetPlan>, MicroStats> {
        val numberedPages = renumberPagesSequentially(pages)
        val firstNonBlank = numberedPages.firstOrNull { !it.isBlank }
        val sampleSize = firstNonBlank?.let(pageSizeLookup) ?: Pair(595.28f, 841.89f)
        val (sheetW, sheetH) = resolveSheetSizePt(config, sampleSize.first, sampleSize.second)
        val isLandscape = sheetW > sheetH
        val isBooklet = config.isBookletEffective
        val isSplitMode = !isBooklet && config.layoutMode == MicroLayoutMode.FRONT_BACK_SPLIT
        val isDuplex = isBooklet || isSplitMode || config.duplexMode != MicroDuplexMode.SINGLE_SIDED
        val nPerSide = if (isBooklet) 2 else config.effectivePagesPerSide
        val (rows, cols) = chooseGrid(
            pagesPerSheet = nPerSide,
            sheetWidthPt = sheetW,
            sheetHeightPt = sheetH,
            samplePageAspect = sampleSize.first / sampleSize.second.coerceAtLeast(1f),
            config = config
        )

        val cellOrder = if (isBooklet) {
            listOf(Pair(0, 0), Pair(0, 1))
        } else {
            orderCellIndices(rows, cols, config.pageOrder, config.readingDirection == MicroReadingDirection.RTL)
        }

        val effectiveDuplexMode = when {
            isBooklet && config.duplexMode == MicroDuplexMode.SINGLE_SIDED -> MicroDuplexMode.SHORT_EDGE
            isSplitMode && config.duplexMode == MicroDuplexMode.SINGLE_SIDED -> MicroDuplexMode.LONG_EDGE
            else -> config.duplexMode
        }
        val backRot = if (isSplitMode) {
            // FRONT_BACK_SPLIT mirrors columns left-to-right per row so both sides stay upright when flipped like a book.
            0
        } else {
            computeBackRotationDegrees(effectiveDuplexMode, config.manualFlipEdge, isLandscape)
        }

        val sheets = mutableListOf<MicroSheetPlan>()
        val originalNonBlankCount = numberedPages.count { !it.isBlank }

        if (isBooklet) {
            val paddedList = numberedPages.toMutableList()
            while (paddedList.isNotEmpty() && paddedList.size % 4 != 0) {
                paddedList.add(blankEntry(paddedList.size))
            }
            val pairs = buildBookletPairs(paddedList.size, rtl = config.readingDirection == MicroReadingDirection.RTL)
            pairs.forEachIndexed { sheetIdx, (frontPair, backPair) ->
                val creepPt = sheetIdx * config.bookletCreepMmPerSheet.coerceIn(0f, 2f) * MM_TO_PT
                val frontPages = listOf(paddedList.getOrNull(frontPair.first - 1), paddedList.getOrNull(frontPair.second - 1))
                val backPages = listOf(paddedList.getOrNull(backPair.first - 1), paddedList.getOrNull(backPair.second - 1))
                val frontSide = layoutSide(
                    sheetIndex0 = sheetIdx,
                    isFront = true,
                    totalSheets = pairs.size,
                    sheetW = sheetW,
                    sheetH = sheetH,
                    rows = 1,
                    cols = 2,
                    cellOrder = cellOrder,
                    sidePages = frontPages,
                    config = config,
                    effectiveDuplex = effectiveDuplexMode,
                    rotationDeg = 0,
                    creepPt = creepPt,
                    pageSizeLookup = pageSizeLookup,
                    unionCropByDoc = unionCropByDoc
                )
                val backSide = layoutSide(
                    sheetIndex0 = sheetIdx,
                    isFront = false,
                    totalSheets = pairs.size,
                    sheetW = sheetW,
                    sheetH = sheetH,
                    rows = 1,
                    cols = 2,
                    cellOrder = cellOrder,
                    sidePages = backPages,
                    config = config,
                    effectiveDuplex = effectiveDuplexMode,
                    rotationDeg = backRot,
                    creepPt = creepPt,
                    pageSizeLookup = pageSizeLookup,
                    unionCropByDoc = unionCropByDoc
                )
                sheets.add(MicroSheetPlan(sheetIdx, frontSide, backSide))
            }
        } else if (isSplitMode) {
            val workingPages = if (config.startEachDocOnFreshSheet) {
                insertChapterPadding(numberedPages, nPerSide * 2)
            } else {
                numberedPages
            }
            val sheetCapacity = nPerSide * 2
            val totalSheets = if (workingPages.isEmpty()) 0 else ceil(workingPages.size.toDouble() / sheetCapacity).toInt()
            // Build horizontally mirrored cell order so back cell (r, cols - 1 - c) prints directly behind front (r, c).
            val backCellOrder = cellOrder.map { (r, c) -> Pair(r, (cols - 1 - c).coerceAtLeast(0)) }

            for (sheetIdx in 0 until totalSheets) {
                val start = sheetIdx * sheetCapacity
                val batch = workingPages.subList(start, min(start + sheetCapacity, workingPages.size))
                val frontPages = ArrayList<MicroPageEntry?>(nPerSide)
                val backPages = ArrayList<MicroPageEntry?>(nPerSide)
                for (slot in 0 until nPerSide) {
                    frontPages.add(batch.getOrNull(slot * 2))
                    backPages.add(batch.getOrNull(slot * 2 + 1))
                }
                val frontSide = layoutSide(
                    sheetIndex0 = sheetIdx,
                    isFront = true,
                    totalSheets = totalSheets,
                    sheetW = sheetW,
                    sheetH = sheetH,
                    rows = rows,
                    cols = cols,
                    cellOrder = cellOrder,
                    sidePages = frontPages,
                    config = config,
                    effectiveDuplex = effectiveDuplexMode,
                    rotationDeg = 0,
                    creepPt = 0f,
                    pageSizeLookup = pageSizeLookup,
                    unionCropByDoc = unionCropByDoc
                )
                val backSide = layoutSide(
                    sheetIndex0 = sheetIdx,
                    isFront = false,
                    totalSheets = totalSheets,
                    sheetW = sheetW,
                    sheetH = sheetH,
                    rows = rows,
                    cols = cols,
                    cellOrder = backCellOrder,
                    sidePages = backPages,
                    config = config,
                    effectiveDuplex = effectiveDuplexMode,
                    rotationDeg = 0,
                    creepPt = 0f,
                    pageSizeLookup = pageSizeLookup,
                    unionCropByDoc = unionCropByDoc
                )
                sheets.add(MicroSheetPlan(sheetIdx, frontSide, backSide))
            }
        } else {
            val workingPages = if (config.startEachDocOnFreshSheet) {
                insertChapterPadding(numberedPages, if (isDuplex) nPerSide * 2 else nPerSide)
            } else {
                numberedPages
            }
            val sideChunks = if (workingPages.isEmpty()) {
                emptyList()
            } else {
                workingPages.chunked(nPerSide)
            }

            if (isDuplex) {
                val totalSheets = ceil(sideChunks.size / 2.0).toInt()
                for (sheetIdx in 0 until totalSheets) {
                    val frontPages = sideChunks.getOrNull(sheetIdx * 2).orEmpty()
                    val backPages = sideChunks.getOrNull(sheetIdx * 2 + 1).orEmpty()
                    val frontSide = layoutSide(
                        sheetIndex0 = sheetIdx,
                        isFront = true,
                        totalSheets = totalSheets,
                        sheetW = sheetW,
                        sheetH = sheetH,
                        rows = rows,
                        cols = cols,
                        cellOrder = cellOrder,
                        sidePages = frontPages,
                        config = config,
                        effectiveDuplex = effectiveDuplexMode,
                        rotationDeg = 0,
                        creepPt = 0f,
                        pageSizeLookup = pageSizeLookup,
                        unionCropByDoc = unionCropByDoc
                    )
                    val backSide = layoutSide(
                        sheetIndex0 = sheetIdx,
                        isFront = false,
                        totalSheets = totalSheets,
                        sheetW = sheetW,
                        sheetH = sheetH,
                        rows = rows,
                        cols = cols,
                        cellOrder = cellOrder,
                        sidePages = backPages,
                        config = config,
                        effectiveDuplex = effectiveDuplexMode,
                        rotationDeg = backRot,
                        creepPt = 0f,
                        pageSizeLookup = pageSizeLookup,
                        unionCropByDoc = unionCropByDoc
                    )
                    sheets.add(MicroSheetPlan(sheetIdx, frontSide, backSide))
                }
            } else {
                val totalSheets = sideChunks.size
                sideChunks.forEachIndexed { sheetIdx, frontPages ->
                    val frontSide = layoutSide(
                        sheetIndex0 = sheetIdx,
                        isFront = true,
                        totalSheets = totalSheets,
                        sheetW = sheetW,
                        sheetH = sheetH,
                        rows = rows,
                        cols = cols,
                        cellOrder = cellOrder,
                        sidePages = frontPages,
                        config = config,
                        effectiveDuplex = effectiveDuplexMode,
                        rotationDeg = 0,
                        creepPt = 0f,
                        pageSizeLookup = pageSizeLookup,
                        unionCropByDoc = unionCropByDoc
                    )
                    sheets.add(MicroSheetPlan(sheetIdx, frontSide, null))
                }
            }
        }

        val allCells = sheets.flatMap { it.front.cells + (it.back?.cells ?: emptyList()) }
        val nonBlankCells = allCells.filter { it.page != null && !it.page.isBlank }
        val minScale = nonBlankCells.minOfOrNull { it.scaleFactor } ?: 1f
        val minFontPt = (estimatedBaseFontPt * minScale).coerceAtLeast(1f)
        val legibility = when {
            minFontPt >= 6.0f -> LegibilityLevel.GREEN
            minFontPt >= 4.5f -> LegibilityLevel.YELLOW
            else -> LegibilityLevel.RED
        }

        val sheetCount = sheets.size
        val sideCount = sheets.sumOf { if (it.back != null) 2L else 1L }.toInt()
        val originalSingleSidedSheets = max(1, originalNonBlankCount)
        val savedPct = if (originalNonBlankCount <= 0) 0 else {
            (((originalSingleSidedSheets - sheetCount).toFloat() / originalSingleSidedSheets) * 100f)
                .roundToInt()
                .coerceIn(0, 99)
        }
        val costSaving = (originalSingleSidedSheets - sheetCount).coerceAtLeast(0) * costPerSheet.coerceAtLeast(0.0)

        val sampleCell = sheets.firstOrNull()?.front?.cells?.firstOrNull()
        val cellWMm = (sampleCell?.cellWidthPt ?: (sheetW / cols)) * PT_TO_MM
        val cellHMm = (sampleCell?.cellHeightPt ?: (sheetH / rows)) * PT_TO_MM
        val sheetWMm = sheetW * PT_TO_MM
        val sheetHMm = sheetH * PT_TO_MM

        val fontStr = String.format(Locale.US, "%.1f", minFontPt)
        val summaryLine = "$originalNonBlankCount pages → $sheetCount sheet${if (sheetCount == 1) "" else "s"} ($sideCount side${if (sideCount == 1) "" else "s"}). Saves $savedPct% paper. Text size about $fontStr pt."

        val flipExplanation = when {
            isBooklet -> "Flip on short edge like a calendar/notepad, then fold in half and staple."
            isSplitMode -> "Registered split: page 2 prints right behind page 1 (rows mirrored left-to-right). Flip left-to-right like a book page."
            effectiveDuplexMode == MicroDuplexMode.SINGLE_SIDED -> "Prints on one side of each sheet only."
            effectiveDuplexMode == MicroDuplexMode.LONG_EDGE && !isLandscape -> "Turn the sheet over like a book page (long edge)."
            effectiveDuplexMode == MicroDuplexMode.LONG_EDGE && isLandscape -> "Back side auto-rotated 180° so it reads upright when flipped like a book."
            effectiveDuplexMode == MicroDuplexMode.SHORT_EDGE && isLandscape -> "Turn the sheet over like a calendar/notepad (short edge)."
            effectiveDuplexMode == MicroDuplexMode.SHORT_EDGE && !isLandscape -> "Back side auto-rotated 180° so it reads upright when flipped on the short edge."
            effectiveDuplexMode == MicroDuplexMode.MANUAL_DUPLEX -> {
                val edgeName = if (config.manualFlipEdge == MicroDuplexMode.SHORT_EDGE) "short edge" else "long edge"
                "Print fronts first, flip stack along the $edgeName without reordering, then print backs."
            }
            else -> ""
        }

        val bookletInstruction = if (isBooklet) {
            "Print double-sided, flip on the short edge, fold in half, staple at the fold."
        } else null

        val orientText = if (isLandscape) "landscape" else "portrait"
        val talkBack = "${nPerSide} pages per sheet, $cols columns, $rows rows, ${config.paperSize.label} $orientText."

        return Pair(
            sheets,
            MicroStats(
                originalPageCount = originalNonBlankCount,
                sheetCount = sheetCount,
                sideCount = sideCount,
                paperSavedPercent = savedPct,
                estimatedCostSaving = costSaving,
                minEffectiveFontPt = minFontPt,
                legibilityLevel = legibility,
                gridRows = rows,
                gridCols = cols,
                sheetWidthMm = sheetWMm,
                sheetHeightMm = sheetHMm,
                cellWidthMm = cellWMm,
                cellHeightMm = cellHMm,
                summaryLine = summaryLine,
                flipExplanation = flipExplanation,
                bookletInstruction = bookletInstruction,
                talkBackDescription = talkBack
            )
        )
    }

    private fun layoutSide(
        sheetIndex0: Int,
        isFront: Boolean,
        totalSheets: Int,
        sheetW: Float,
        sheetH: Float,
        rows: Int,
        cols: Int,
        cellOrder: List<Pair<Int, Int>>,
        sidePages: List<MicroPageEntry?>,
        config: MicroNotesConfig,
        effectiveDuplex: MicroDuplexMode,
        rotationDeg: Int,
        creepPt: Float,
        pageSizeLookup: (MicroPageEntry) -> Pair<Float, Float>,
        unionCropByDoc: Map<String, NormalizedRect>
    ): MicroSidePlan {
        val edgePt = effectiveSheetMarginMm(config) * MM_TO_PT
        val gapPt = config.margins.gapMm.coerceIn(0f, 10f) * MM_TO_PT
        val bindArr = computeBindingMarginsPt(config.margins.bindingMarginMm, effectiveDuplex, config.manualFlipEdge, isFront)
        val headerReservePt = if (config.decorations.headerLine) {
            (config.decorations.headerFontSizePt + 5f) * 1.15f
        } else 0f
        // Page numbers are drawn inside each PDF page itself, not in a bottom background strip.
        val pageLabelReservePt = 0f

        val leftBound = edgePt + bindArr[0]
        val rightBound = sheetW - edgePt - bindArr[1]
        val bottomBound = edgePt + bindArr[3]
        val topBound = sheetH - edgePt - bindArr[2] - headerReservePt

        val availW = (rightBound - leftBound - (cols - 1) * gapPt).coerceAtLeast(10f)
        val availH = (topBound - bottomBound - (rows - 1) * gapPt).coerceAtLeast(10f)
        val cellW = availW / cols
        val cellH = availH / rows

        val notesReserveW = if (config.decorations.slidesNotesSpace && !config.isBookletEffective) {
            cellW * 0.36f
        } else 0f

        val sizeFactor = (config.sizeAdjustPercent.coerceIn(50, 100) / 100f)

        val cells = ArrayList<MicroCellPlacement>(cellOrder.size)
        cellOrder.forEachIndexed { idx, (r, c) ->
            val page = sidePages.getOrNull(idx)
            val cellLeft = leftBound + c * (cellW + gapPt)
            // PDF origin is bottom-left: row 0 is at the top of the sheet.
            val cellTop = topBound - r * (cellH + gapPt)
            val cellBottom = cellTop - cellH

            val innerW = (cellW - notesReserveW).coerceAtLeast(4f)
            val innerH = (cellH - pageLabelReservePt).coerceAtLeast(4f)
            val innerBottom = cellBottom + pageLabelReservePt

            val creepShift = if (config.isBookletEffective && creepPt > 0f) {
                if (c == 0) -creepPt else creepPt
            } else 0f

            if (page == null || page.isBlank) {
                cells.add(
                    MicroCellPlacement(
                        row = r,
                        col = c,
                        page = page,
                        cellLeftPt = cellLeft,
                        cellBottomPt = cellBottom,
                        cellWidthPt = cellW,
                        cellHeightPt = cellH,
                        contentLeftPt = cellLeft,
                        contentBottomPt = innerBottom,
                        contentWidthPt = innerW,
                        contentHeightPt = innerH,
                        scaleFactor = 1f,
                        cropRect = NormalizedRect(),
                        creepShiftXPt = creepShift
                    )
                )
            } else {
                val rawSize = pageSizeLookup(page)
                val rot90 = (page.extraRotationDeg % 180 + 180) % 180 == 90
                val srcW = (if (rot90) rawSize.second else rawSize.first).coerceAtLeast(1f)
                val srcH = (if (rot90) rawSize.first else rawSize.second).coerceAtLeast(1f)

                val crop = if (config.scaleMode == MicroScaleMode.SMART_CROP) {
                    if (config.sameCropForAllPages) {
                        unionCropByDoc[page.sourceDocId] ?: page.detectedCrop ?: NormalizedRect()
                    } else {
                        page.detectedCrop ?: NormalizedRect()
                    }
                } else NormalizedRect()

                val croppedW = (srcW * crop.width).coerceAtLeast(1f)
                val croppedH = (srcH * crop.height).coerceAtLeast(1f)
                val baseScale = when (config.scaleMode) {
                    MicroScaleMode.FILL -> max(innerW / croppedW, innerH / croppedH)
                    MicroScaleMode.FIT, MicroScaleMode.SMART_CROP -> min(innerW / croppedW, innerH / croppedH)
                }
                val scale = baseScale * sizeFactor
                val drawnW = croppedW * scale
                val drawnH = croppedH * scale
                val contentLeft = cellLeft + (innerW - drawnW) / 2f + creepShift
                val contentBottom = innerBottom + (innerH - drawnH) / 2f

                cells.add(
                    MicroCellPlacement(
                        row = r,
                        col = c,
                        page = page,
                        cellLeftPt = cellLeft,
                        cellBottomPt = cellBottom,
                        cellWidthPt = cellW,
                        cellHeightPt = cellH,
                        contentLeftPt = contentLeft,
                        contentBottomPt = contentBottom,
                        contentWidthPt = drawnW,
                        contentHeightPt = drawnH,
                        scaleFactor = scale,
                        cropRect = crop,
                        creepShiftXPt = creepShift
                    )
                )
            }
        }

        val finalCells = if (!isFront && !config.isBookletEffective && config.layoutMode == MicroLayoutMode.FRONT_BACK_SPLIT) {
            cells.sortedWith(compareBy({ it.row }, { it.col }))
        } else {
            cells
        }

        val sideWord = if (isFront) "Front" else "Back"
        val headerText = "Sheet ${sheetIndex0 + 1} of $totalSheets - $sideWord"
        val offX = (if (isFront) config.frontOffsetXmm else config.backOffsetXmm) * MM_TO_PT
        val offY = (if (isFront) config.frontOffsetYmm else config.backOffsetYmm) * MM_TO_PT

        return MicroSidePlan(
            sheetIndex0 = sheetIndex0,
            isFront = isFront,
            sheetWidthPt = sheetW,
            sheetHeightPt = sheetH,
            rotationDegrees = rotationDeg,
            bindingMarginLeftPt = bindArr[0],
            bindingMarginRightPt = bindArr[1],
            bindingMarginTopPt = bindArr[2],
            bindingMarginBottomPt = bindArr[3],
            offsetXPt = offX,
            offsetYPt = offY,
            headerText = headerText,
            cells = finalCells
        )
    }

    private fun insertChapterPadding(pages: List<MicroPageEntry>, pagesPerSheetCapacity: Int): List<MicroPageEntry> {
        if (pages.isEmpty() || pagesPerSheetCapacity <= 1) return pages
        val out = mutableListOf<MicroPageEntry>()
        var lastDocId: String? = null
        var padCounter = 0
        for (p in pages) {
            if (lastDocId != null && p.sourceDocId != lastDocId) {
                val rem = out.size % pagesPerSheetCapacity
                if (rem != 0) {
                    repeat(pagesPerSheetCapacity - rem) {
                        out.add(blankEntry(padCounter++))
                    }
                }
            }
            out.add(p)
            lastDocId = p.sourceDocId
        }
        return out
    }

    fun unionCrop(rects: List<NormalizedRect>): NormalizedRect {
        if (rects.isEmpty()) return NormalizedRect()
        val left = rects.minOf { it.left }.coerceIn(0f, 0.45f)
        val top = rects.minOf { it.top }.coerceIn(0f, 0.45f)
        val right = rects.maxOf { it.right }.coerceIn(0.55f, 1f)
        val bottom = rects.maxOf { it.bottom }.coerceIn(0.55f, 1f)
        return NormalizedRect(left, top, right, bottom)
    }

    fun blankEntry(index: Int): MicroPageEntry = MicroPageEntry(
        id = "blank_pad_$index",
        sourceDocId = "__blank__",
        sourceDocName = "Blank",
        originalPageIndex0 = -1,
        displayPageNumber1 = 0,
        isBlank = true
    )

    fun buildDefaultOutputName(
        firstDocName: String?,
        config: MicroNotesConfig,
        partSuffix: String? = null
    ): String {
        val base = firstDocName
            ?.substringBeforeLast('.')
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: "Dakhale"
        val suffix = when {
            !partSuffix.isNullOrBlank() -> "micro notes ${config.effectivePagesPerSide}up $partSuffix"
            config.isBookletEffective -> "booklet"
            config.layoutMode == MicroLayoutMode.FRONT_BACK_SPLIT -> "micro notes ${config.effectivePagesPerSide}up split"
            else -> "micro notes ${config.effectivePagesPerSide}up"
        }
        return "$base - $suffix.pdf"
    }
}
