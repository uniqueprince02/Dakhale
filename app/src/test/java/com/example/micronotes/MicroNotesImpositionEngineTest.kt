package com.example.micronotes

import com.example.micronotes.engine.MicroNotesImpositionEngine
import com.example.micronotes.model.MM_TO_PT
import com.example.micronotes.model.MicroDuplexMode
import com.example.micronotes.model.MicroMargins
import com.example.micronotes.model.MicroNotesConfig
import com.example.micronotes.model.MicroOrientation
import com.example.micronotes.model.MicroOutputMode
import com.example.micronotes.model.MicroPageEntry
import com.example.micronotes.model.MicroPageOrder
import com.example.micronotes.model.MicroPaperSize
import com.example.micronotes.model.MicroReadingDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MicroNotesImpositionEngineTest {

    private fun makePages(count: Int, docId: String = "doc1"): List<MicroPageEntry> =
        (0 until count).map { idx ->
            MicroPageEntry(
                id = "${docId}_p_$idx",
                sourceDocId = docId,
                sourceDocName = "Sample.pdf",
                originalPageIndex0 = idx,
                displayPageNumber1 = idx + 1
            )
        }

    // ── N-up grid positions ──

    @Test
    fun chooseGrid_standardCounts_portraitAndLandscape() {
        val cfg = MicroNotesConfig(useCustomGrid = false)
        val a4PortraitW = 210f * MM_TO_PT
        val a4PortraitH = 297f * MM_TO_PT
        val a4LandscapeW = a4PortraitH
        val a4LandscapeH = a4PortraitW

        assertEquals(Pair(1, 1), MicroNotesImpositionEngine.chooseGrid(1, a4PortraitW, a4PortraitH, 0.707f, cfg))
        assertEquals(Pair(2, 1), MicroNotesImpositionEngine.chooseGrid(2, a4PortraitW, a4PortraitH, 0.707f, cfg))
        assertEquals(Pair(1, 2), MicroNotesImpositionEngine.chooseGrid(2, a4LandscapeW, a4LandscapeH, 0.707f, cfg))
        assertEquals(Pair(2, 2), MicroNotesImpositionEngine.chooseGrid(4, a4PortraitW, a4PortraitH, 0.707f, cfg))
        assertEquals(Pair(3, 2), MicroNotesImpositionEngine.chooseGrid(6, a4PortraitW, a4PortraitH, 0.707f, cfg))
        assertEquals(Pair(2, 3), MicroNotesImpositionEngine.chooseGrid(6, a4LandscapeW, a4LandscapeH, 0.707f, cfg))
        assertEquals(Pair(4, 2), MicroNotesImpositionEngine.chooseGrid(8, a4PortraitW, a4PortraitH, 0.707f, cfg))
        assertEquals(Pair(2, 4), MicroNotesImpositionEngine.chooseGrid(8, a4LandscapeW, a4LandscapeH, 0.707f, cfg))
        assertEquals(Pair(3, 3), MicroNotesImpositionEngine.chooseGrid(9, a4PortraitW, a4PortraitH, 0.707f, cfg))
        assertEquals(Pair(4, 3), MicroNotesImpositionEngine.chooseGrid(12, a4PortraitW, a4PortraitH, 0.707f, cfg))
        assertEquals(Pair(3, 4), MicroNotesImpositionEngine.chooseGrid(12, a4LandscapeW, a4LandscapeH, 0.707f, cfg))
        assertEquals(Pair(4, 4), MicroNotesImpositionEngine.chooseGrid(16, a4PortraitW, a4PortraitH, 0.707f, cfg))
    }

    @Test
    fun orderCellIndices_rowColSnakeAndRtl() {
        val rowMajor = MicroNotesImpositionEngine.orderCellIndices(2, 3, MicroPageOrder.ROW_MAJOR, rtl = false)
        assertEquals(listOf(0 to 0, 0 to 1, 0 to 2, 1 to 0, 1 to 1, 1 to 2), rowMajor)

        val colMajor = MicroNotesImpositionEngine.orderCellIndices(2, 3, MicroPageOrder.COLUMN_MAJOR, rtl = false)
        assertEquals(listOf(0 to 0, 1 to 0, 0 to 1, 1 to 1, 0 to 2, 1 to 2), colMajor)

        val snake = MicroNotesImpositionEngine.orderCellIndices(2, 3, MicroPageOrder.SNAKE, rtl = false)
        assertEquals(listOf(0 to 0, 0 to 1, 0 to 2, 1 to 2, 1 to 1, 1 to 0), snake)

        val rowRtl = MicroNotesImpositionEngine.orderCellIndices(2, 2, MicroPageOrder.ROW_MAJOR, rtl = true)
        assertEquals(listOf(0 to 1, 0 to 0, 1 to 1, 1 to 0), rowRtl)
    }

    // ── Duplex back-side 180° rotation rule ──

    @Test
    fun computeBackRotationDegrees_exactRules() {
        // Single-sided never rotates
        assertEquals(0, MicroNotesImpositionEngine.computeBackRotationDegrees(MicroDuplexMode.SINGLE_SIDED, MicroDuplexMode.LONG_EDGE, false))
        assertEquals(0, MicroNotesImpositionEngine.computeBackRotationDegrees(MicroDuplexMode.SINGLE_SIDED, MicroDuplexMode.LONG_EDGE, true))

        // Long edge + portrait => 0° ; Long edge + landscape => 180°
        assertEquals(0, MicroNotesImpositionEngine.computeBackRotationDegrees(MicroDuplexMode.LONG_EDGE, MicroDuplexMode.LONG_EDGE, isLandscapeSheet = false))
        assertEquals(180, MicroNotesImpositionEngine.computeBackRotationDegrees(MicroDuplexMode.LONG_EDGE, MicroDuplexMode.LONG_EDGE, isLandscapeSheet = true))

        // Short edge + landscape => 0° ; Short edge + portrait => 180°
        assertEquals(0, MicroNotesImpositionEngine.computeBackRotationDegrees(MicroDuplexMode.SHORT_EDGE, MicroDuplexMode.SHORT_EDGE, isLandscapeSheet = true))
        assertEquals(180, MicroNotesImpositionEngine.computeBackRotationDegrees(MicroDuplexMode.SHORT_EDGE, MicroDuplexMode.SHORT_EDGE, isLandscapeSheet = false))

        // Manual duplex follows manualFlipEdge
        assertEquals(180, MicroNotesImpositionEngine.computeBackRotationDegrees(MicroDuplexMode.MANUAL_DUPLEX, MicroDuplexMode.LONG_EDGE, isLandscapeSheet = true))
        assertEquals(0, MicroNotesImpositionEngine.computeBackRotationDegrees(MicroDuplexMode.MANUAL_DUPLEX, MicroDuplexMode.SHORT_EDGE, isLandscapeSheet = true))
    }

    // ── Binding margin mirroring ──

    @Test
    fun computeBindingMarginsPt_mirroredForLongAndShortEdge() {
        val bindMm = 10f
        val expectedPt = 10f * MM_TO_PT

        val longFront = MicroNotesImpositionEngine.computeBindingMarginsPt(bindMm, MicroDuplexMode.LONG_EDGE, MicroDuplexMode.LONG_EDGE, isFront = true)
        val longBack = MicroNotesImpositionEngine.computeBindingMarginsPt(bindMm, MicroDuplexMode.LONG_EDGE, MicroDuplexMode.LONG_EDGE, isFront = false)
        assertEquals(expectedPt, longFront[0], 0.01f) // left
        assertEquals(0f, longFront[1], 0.01f)
        assertEquals(0f, longBack[0], 0.01f)
        assertEquals(expectedPt, longBack[1], 0.01f) // right

        val shortFront = MicroNotesImpositionEngine.computeBindingMarginsPt(bindMm, MicroDuplexMode.SHORT_EDGE, MicroDuplexMode.SHORT_EDGE, isFront = true)
        val shortBack = MicroNotesImpositionEngine.computeBindingMarginsPt(bindMm, MicroDuplexMode.SHORT_EDGE, MicroDuplexMode.SHORT_EDGE, isFront = false)
        assertEquals(expectedPt, shortFront[2], 0.01f) // top
        assertEquals(expectedPt, shortBack[3], 0.01f) // bottom
    }

    // ── Odd page padding & Manual duplex order ──

    @Test
    fun oddPageCount_andManualDuplexReverseOrder() {
        val pages = makePages(10) // 4-up duplex => sheet 1 front 1..4, back 5..8; sheet 2 front 9..10 (2 empty), back empty
        val cfg = MicroNotesConfig(
            outputMode = MicroOutputMode.N_UP,
            paperSize = MicroPaperSize.A4,
            orientation = MicroOrientation.PORTRAIT,
            pagesPerSheet = 4,
            useCustomGrid = false,
            duplexMode = MicroDuplexMode.MANUAL_DUPLEX,
            manualFlipEdge = MicroDuplexMode.LONG_EDGE
        )
        val (sheets, stats) = MicroNotesImpositionEngine.buildSheetPlan(pages, cfg)
        assertEquals(2, sheets.size)
        assertEquals(4, stats.sideCount)

        // Sheet 2 front has pages 9,10 and 2 null slots
        assertEquals(listOf(9, 10, null, null), sheets[1].front.cells.map { it.page?.displayPageNumber1 })
        // Sheet 2 back is blank padding
        assertTrue(sheets[1].back!!.cells.all { it.page == null })

        // Manual duplex face-down reverses backs order
        val (frontsDown, backsDown) = MicroNotesImpositionEngine.buildManualDuplexOrder(sheets, faceUpFeed = false)
        assertEquals(listOf(0, 1), frontsDown.map { it.sheetIndex0 })
        assertEquals(listOf(1, 0), backsDown.map { it.sheetIndex0 })

        // Face-up keeps normal order
        val (_, backsUp) = MicroNotesImpositionEngine.buildManualDuplexOrder(sheets, faceUpFeed = true)
        assertEquals(listOf(0, 1), backsUp.map { it.sheetIndex0 })
    }

    // ── Booklet ordering (4, 8, 12, 10 padded) ──

    @Test
    fun buildBookletPairs_standardAndPadded() {
        assertEquals(
            listOf((4 to 1) to (2 to 3)),
            MicroNotesImpositionEngine.buildBookletPairs(4)
        )
        assertEquals(
            listOf(
                (8 to 1) to (2 to 7),
                (6 to 3) to (4 to 5)
            ),
            MicroNotesImpositionEngine.buildBookletPairs(8)
        )
        assertEquals(
            listOf(
                (12 to 1) to (2 to 11),
                (10 to 3) to (4 to 9),
                (8 to 5) to (6 to 7)
            ),
            MicroNotesImpositionEngine.buildBookletPairs(12)
        )
        // 10 pages pads to 12
        val padded10 = MicroNotesImpositionEngine.buildBookletPairs(10)
        assertEquals(3, padded10.size)
        assertEquals((12 to 1) to (2 to 11), padded10[0])

        // RTL swaps left/right slots
        val rtl8 = MicroNotesImpositionEngine.buildBookletPairs(8, rtl = true)
        assertEquals((1 to 8) to (7 to 2), rtl8[0])
    }

    // ── Ranges, exclusions & reordering ──

    @Test
    fun parsePageSelection_rangesKeywordsAndExclusions() {
        assertEquals((1..10).toList(), MicroNotesImpositionEngine.parsePageSelection("all", "", 10))
        assertEquals(listOf(1, 3, 5, 7, 9), MicroNotesImpositionEngine.parsePageSelection("odd", "", 10))
        assertEquals(listOf(2, 4, 6, 8, 10), MicroNotesImpositionEngine.parsePageSelection("even", "", 10))
        assertEquals(listOf(1, 2, 4, 5, 8, 10), MicroNotesImpositionEngine.parsePageSelection("1-5, 8, 10", "3", 10))
        // Reverse range preserves requested order
        assertEquals(listOf(5, 4, 3, 2, 1), MicroNotesImpositionEngine.parsePageSelection("5-1", "", 10))
    }

    // ── Golden-file test 1: 24 pages @ 6-up duplex => 2 sheets / 4 sides ──

    @Test
    fun golden_24Pages_6UpDuplex_exactSideRanges() {
        val pages = makePages(24)
        val cfg = MicroNotesConfig(
            outputMode = MicroOutputMode.N_UP,
            paperSize = MicroPaperSize.A4,
            orientation = MicroOrientation.PORTRAIT,
            pagesPerSheet = 6,
            useCustomGrid = false,
            duplexMode = MicroDuplexMode.LONG_EDGE,
            margins = MicroMargins(sheetMarginMm = 5f, gapMm = 2f)
        )
        val (sheets, stats) = MicroNotesImpositionEngine.buildSheetPlan(pages, cfg)

        assertEquals(2, sheets.size)
        assertEquals(4, stats.sideCount)
        assertEquals(listOf(1, 2, 3, 4, 5, 6), sheets[0].front.cells.map { it.page?.displayPageNumber1 })
        assertEquals(listOf(7, 8, 9, 10, 11, 12), sheets[0].back!!.cells.map { it.page?.displayPageNumber1 })
        assertEquals(listOf(13, 14, 15, 16, 17, 18), sheets[1].front.cells.map { it.page?.displayPageNumber1 })
        assertEquals(listOf(19, 20, 21, 22, 23, 24), sheets[1].back!!.cells.map { it.page?.displayPageNumber1 })
        assertEquals(0, sheets[0].back!!.rotationDegrees)
        assertEquals(0, sheets[1].back!!.rotationDegrees)
        assertTrue(stats.paperSavedPercent > 85)
    }

    // ── Golden-file test 2: 20-page booklet => 5 sheets with exact saddle-stitch pairs ──

    @Test
    fun golden_20PageBooklet_5Sheets_exactPairs() {
        val pages = makePages(20)
        val cfg = MicroNotesConfig(
            outputMode = MicroOutputMode.BOOKLET,
            paperSize = MicroPaperSize.A4,
            orientation = MicroOrientation.LANDSCAPE,
            duplexMode = MicroDuplexMode.SHORT_EDGE,
            readingDirection = MicroReadingDirection.LTR
        )
        val (sheets, stats) = MicroNotesImpositionEngine.buildSheetPlan(pages, cfg)

        assertEquals(5, sheets.size)
        assertEquals(10, stats.sideCount)
        val expected = listOf(
            (20 to 1) to (2 to 19),
            (18 to 3) to (4 to 17),
            (16 to 5) to (6 to 15),
            (14 to 7) to (8 to 13),
            (12 to 9) to (10 to 11)
        )
        expected.forEachIndexed { idx, (expFront, expBack) ->
            val actualFront = sheets[idx].front.cells.map { it.page?.displayPageNumber1 }
            val actualBack = sheets[idx].back!!.cells.map { it.page?.displayPageNumber1 }
            assertEquals("Sheet $idx front", listOf(expFront.first, expFront.second), actualFront)
            assertEquals("Sheet $idx back", listOf(expBack.first, expBack.second), actualBack)
            // Landscape + short-edge => back side 0° rotation
            assertEquals(0, sheets[idx].back!!.rotationDegrees)
        }
        assertNotNull(stats.bookletInstruction)
    }

    @Test
    fun singleSided_hasNoBackSide() {
        val pages = makePages(4)
        val cfg = MicroNotesConfig(
            outputMode = MicroOutputMode.N_UP,
            pagesPerSheet = 4,
            useCustomGrid = false,
            duplexMode = MicroDuplexMode.SINGLE_SIDED
        )
        val (sheets, stats) = MicroNotesImpositionEngine.buildSheetPlan(pages, cfg)
        assertEquals(1, sheets.size)
        assertEquals(1, stats.sideCount)
        assertNull(sheets[0].back)
    }

    // ── Reference-aligned Front & Back Split (mirrored row registration) ──

    @Test
    fun golden_19Pages_8UpFrontBackSplit_exactMirroredGrid() {
        val pages = makePages(19)
        val cfg = MicroNotesConfig(
            outputMode = MicroOutputMode.N_UP,
            layoutMode = com.example.micronotes.model.MicroLayoutMode.FRONT_BACK_SPLIT,
            paperSize = MicroPaperSize.A4,
            orientation = MicroOrientation.LANDSCAPE,
            pagesPerSheet = 8,
            useCustomGrid = false,
            duplexMode = MicroDuplexMode.LONG_EDGE
        )
        val (sheets, stats) = MicroNotesImpositionEngine.buildSheetPlan(pages, cfg)

        assertEquals(2, sheets.size)
        assertEquals(4, stats.sideCount)
        // Sheet 1 Front (2x4): [1,3,5,7 | 9,11,13,15]
        assertEquals(
            listOf(1, 3, 5, 7, 9, 11, 13, 15),
            sheets[0].front.cells.map { it.page?.displayPageNumber1 }
        )
        // Sheet 1 Back (2x4 mirrored left-to-right): [8,6,4,2 | 16,14,12,10]
        assertEquals(
            listOf(8, 6, 4, 2, 16, 14, 12, 10),
            sheets[0].back!!.cells.map { it.page?.displayPageNumber1 }
        )
        // Back rotation stays 0° because columns are mirrored horizontally
        assertEquals(0, sheets[0].back!!.rotationDegrees)
        assertEquals(0, sheets[1].back!!.rotationDegrees)

        // Sheet 2 Front has remaining odd pages 17, 19
        assertEquals(
            listOf(17, 19, null, null, null, null, null, null),
            sheets[1].front.cells.map { it.page?.displayPageNumber1 }
        )
        // Sheet 2 Back puts page 18 directly behind front cell (0,0) -> back cell (0,3)
        assertEquals(
            listOf(null, null, null, 18, null, null, null, null),
            sheets[1].back!!.cells.map { it.page?.displayPageNumber1 }
        )
    }

    @Test
    fun sequential_19Pages_8UpSingleSided_3SheetsInOrder() {
        val pages = makePages(19)
        val cfg = MicroNotesConfig(
            outputMode = MicroOutputMode.N_UP,
            layoutMode = com.example.micronotes.model.MicroLayoutMode.SEQUENTIAL,
            paperSize = MicroPaperSize.A4,
            orientation = MicroOrientation.LANDSCAPE,
            pagesPerSheet = 8,
            useCustomGrid = false,
            duplexMode = MicroDuplexMode.SINGLE_SIDED
        )
        val (sheets, _) = MicroNotesImpositionEngine.buildSheetPlan(pages, cfg)

        assertEquals(3, sheets.size)
        assertEquals((1..8).toList(), sheets[0].front.cells.map { it.page?.displayPageNumber1 })
        assertEquals((9..16).toList(), sheets[1].front.cells.map { it.page?.displayPageNumber1 })
        assertEquals(listOf(17, 18, 19, null, null, null, null, null), sheets[2].front.cells.map { it.page?.displayPageNumber1 })
    }

    @Test
    fun sizeAdjustPercent_scalesCellContentProportionally() {
        val pages = makePages(4)
        val cfg100 = MicroNotesConfig(
            pagesPerSheet = 4,
            useCustomGrid = false,
            sizeAdjustPercent = 100
        )
        val cfg90 = cfg100.copy(sizeAdjustPercent = 90)
        val (sheets100, _) = MicroNotesImpositionEngine.buildSheetPlan(pages, cfg100)
        val (sheets90, _) = MicroNotesImpositionEngine.buildSheetPlan(pages, cfg90)

        val scale100 = sheets100[0].front.cells[0].scaleFactor
        val scale90 = sheets90[0].front.cells[0].scaleFactor
        assertEquals(scale100 * 0.9f, scale90, 0.0005f)
    }

    @Test
    fun editedSparsePages_renumberSequentially_andSplitUsesEditedOrder() {
        val sparse = listOf(4, 5, 6, 9, 11, 17).mapIndexed { i, orig ->
            MicroPageEntry(
                id = "doc1_p_$orig",
                sourceDocId = "doc1",
                sourceDocName = "Sample.pdf",
                originalPageIndex0 = orig - 1,
                displayPageNumber1 = orig
            )
        }
        val renumbered = MicroNotesImpositionEngine.renumberPagesSequentially(sparse)
        assertEquals(listOf(1, 2, 3, 4, 5, 6), renumbered.map { it.displayPageNumber1 })

        val cfg = MicroNotesConfig(
            outputMode = MicroOutputMode.N_UP,
            layoutMode = com.example.micronotes.model.MicroLayoutMode.SEQUENTIAL,
            pagesPerSheet = 6,
            useCustomGrid = false,
            duplexMode = MicroDuplexMode.SINGLE_SIDED
        )
        val (sheets, _) = MicroNotesImpositionEngine.buildSheetPlan(sparse, cfg)
        assertEquals(listOf(1, 2, 3, 4, 5, 6), sheets[0].front.cells.map { it.page?.displayPageNumber1 })

        // Front & back split also uses edited sequential numbers 1..6 (never 4,5,6,9,11,17)
        val splitCfg = cfg.copy(layoutMode = com.example.micronotes.model.MicroLayoutMode.FRONT_BACK_SPLIT, pagesPerSheet = 4)
        val (splitSheets, _) = MicroNotesImpositionEngine.buildSheetPlan(sparse, splitCfg)
        assertEquals(listOf(1, 3, 5, null), splitSheets[0].front.cells.map { it.page?.displayPageNumber1 })
        assertEquals(listOf(4, 2, null, 6), splitSheets[0].back!!.cells.map { it.page?.displayPageNumber1 })
    }

    @Test
    fun renumberPagesSequentially_skipsBlankPages() {
        val list = listOf(
            MicroPageEntry("p10", "doc1", "A.pdf", 9, 10),
            MicroNotesImpositionEngine.blankEntry(1),
            MicroPageEntry("p15", "doc1", "A.pdf", 14, 15),
            MicroPageEntry("p20", "doc1", "A.pdf", 19, 20)
        )
        val out = MicroNotesImpositionEngine.renumberPagesSequentially(list)
        assertEquals(listOf(1, 0, 2, 3), out.map { it.displayPageNumber1 })
    }

    @Test
    fun cellPageNumbers_doesNotReserveBottomBackgroundStrip() {
        val pages = makePages(4)
        val baseCfg = MicroNotesConfig(
            pagesPerSheet = 4,
            useCustomGrid = false,
            sizeAdjustPercent = 100
        )
        val cfgWithNum = baseCfg.copy(decorations = baseCfg.decorations.copy(cellPageNumbers = true))
        val cfgWithoutNum = baseCfg.copy(decorations = baseCfg.decorations.copy(cellPageNumbers = false))
        val (withNum, _) = MicroNotesImpositionEngine.buildSheetPlan(pages, cfgWithNum)
        val (withoutNum, _) = MicroNotesImpositionEngine.buildSheetPlan(pages, cfgWithoutNum)
        val cWith = withNum[0].front.cells[0]
        val cWithout = withoutNum[0].front.cells[0]
        assertEquals(cWithout.contentBottomPt, cWith.contentBottomPt, 0.01f)
        assertEquals(cWithout.contentHeightPt, cWith.contentHeightPt, 0.01f)
    }

    @Test
    fun watermarkPageNumbers_defaultsOff_andDoesNotShiftContent() {
        val pages = makePages(8)
        val defaultCfg = MicroNotesConfig(
            pagesPerSheet = 8,
            useCustomGrid = false,
            sizeAdjustPercent = 100
        )
        assertEquals(false, defaultCfg.decorations.watermarkPageNumbers)
        assertTrue(defaultCfg.decorations.watermarkOpacity in 0.10f..0.45f)

        val wmCfg = defaultCfg.copy(
            decorations = defaultCfg.decorations.copy(watermarkPageNumbers = true, watermarkOpacity = 0.25f)
        )
        val (withoutWm, _) = MicroNotesImpositionEngine.buildSheetPlan(pages, defaultCfg)
        val (withWm, _) = MicroNotesImpositionEngine.buildSheetPlan(pages, wmCfg)
        assertEquals(withoutWm[0].front.cells.size, withWm[0].front.cells.size)
        withoutWm[0].front.cells.zip(withWm[0].front.cells).forEach { (a, b) ->
            assertEquals(a.contentLeftPt, b.contentLeftPt, 0.001f)
            assertEquals(a.contentBottomPt, b.contentBottomPt, 0.001f)
            assertEquals(a.contentWidthPt, b.contentWidthPt, 0.001f)
            assertEquals(a.contentHeightPt, b.contentHeightPt, 0.001f)
            assertEquals(a.scaleFactor, b.scaleFactor, 0.001f)
            assertEquals(a.page?.displayPageNumber1, b.page?.displayPageNumber1)
        }
    }
}
