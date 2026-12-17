package com.example.viewmodel

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Rect
import android.graphics.pdf.PdfRenderer
import android.os.Looper
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.data.PreferencesRepository
import com.example.model.OcrLanguage
import com.example.service.FileHelperService
import com.example.service.OcrService
import com.example.service.PdfService
import com.example.ui.screens.PdfViewTab
import com.example.ui.screens.rememberPdfViewerZoomController
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadow.api.Shadow
import java.io.File
import java.io.FileInputStream

@Implements(PdfRenderer::class)
class TestPdfRendererShadow {
    private var pages: Int = 1

    @Implementation
    fun __constructor__(input: ParcelFileDescriptor) {
        pages = runCatching {
            FileInputStream(input.fileDescriptor).use { fis ->
                PDDocument.load(fis).use { doc -> doc.numberOfPages.coerceAtLeast(1) }
            }
        }.getOrDefault(1)
    }

    @Implementation
    fun getPageCount(): Int = pages

    @Implementation
    fun openPage(index: Int): PdfRenderer.Page {
        return Shadow.newInstanceOf(PdfRenderer.Page::class.java)
    }

    @Implementation
    fun close() {}
}

@Implements(PdfRenderer.Page::class)
class TestPdfRendererPageShadow {
    @Implementation
    fun getWidth(): Int = 595

    @Implementation
    fun getHeight(): Int = 842

    @Implementation
    fun render(
        destination: Bitmap,
        destClip: Rect?,
        transform: Matrix?,
        renderMode: Int
    ) {
        Canvas(destination).drawColor(Color.WHITE)
    }

    @Implementation
    fun close() {}
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], shadows = [TestPdfRendererShadow::class, TestPdfRendererPageShadow::class])
class PdfDoubleTapZoomTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var pdfService: PdfService
    private lateinit var fileHelper: FileHelperService
    private lateinit var prefsRepo: PreferencesRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        PDFBoxResourceLoader.init(context)
        pdfService = PdfService(OcrService())
        fileHelper = FileHelperService(context)
        prefsRepo = PreferencesRepository(context)
    }

    private fun awaitPdfLoaded(vm: PdfWorkspaceViewModel) {
        val deadline = System.currentTimeMillis() + 8000L
        while (vm.state.value.isLoading && System.currentTimeMillis() < deadline) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(20)
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()
    }

    private fun createTwoColumnResumePdf(outFile: File) {
        PDDocument().use { doc ->
            val page = PDPage(PDRectangle.A4)
            doc.addPage(page)
            PDPageContentStream(doc, page).use { cs ->
                // Left sidebar column (x: 42..200 of 595pt)
                cs.beginText()
                cs.setFont(PDType1Font.HELVETICA_BOLD, 12f)
                cs.newLineAtOffset(42f, 760f)
                cs.showText("SKILLS")
                cs.newLineAtOffset(0f, -18f)
                cs.setFont(PDType1Font.HELVETICA, 10f)
                cs.showText("Kotlin, Compose, PDF")
                cs.newLineAtOffset(0f, -14f)
                cs.showText("Android Architecture")
                cs.endText()

                // Right experience column (x: 265..540 of 595pt)
                cs.beginText()
                cs.setFont(PDType1Font.HELVETICA_BOLD, 13f)
                cs.newLineAtOffset(265f, 760f)
                cs.showText("EXPERIENCE")
                cs.newLineAtOffset(0f, -18f)
                cs.setFont(PDType1Font.HELVETICA, 10f)
                cs.showText("Senior Engineer building mobile readers")
                cs.newLineAtOffset(0f, -14f)
                cs.showText("Optimized 60fps pinch and smart zoom")
                cs.endText()
            }
            doc.save(outFile)
        }
    }

    private fun createMultiPagePdf(outFile: File, pages: Int, rotateOddPages: Boolean = false) {
        PDDocument().use { doc ->
            repeat(pages) { idx ->
                val page = PDPage(PDRectangle.LETTER)
                if (rotateOddPages && idx % 2 == 1) {
                    page.rotation = 90
                }
                doc.addPage(page)
                if (idx == 0 || idx == pages - 1) {
                    PDPageContentStream(doc, page).use { cs ->
                        cs.beginText()
                        cs.setFont(PDType1Font.HELVETICA, 11f)
                        cs.newLineAtOffset(72f, 700f)
                        cs.showText("Page ${idx + 1} content block")
                        cs.endText()
                    }
                }
            }
            doc.save(outFile)
        }
    }

    @Test
    fun smartBlockDoubleTap_zoomsToSmallParagraphAnchored_thenRestoresFitWidth() {
        val resumeFile = File(context.cacheDir, "resume_smart_zoom.pdf")
        createTwoColumnResumePdf(resumeFile)

        val blocks = runBlocking { pdfService.extractPageTextBlocks(resumeFile, 0) }
        assertTrue("Expected extracted column blocks", blocks.size >= 2)

        val geom = PdfPageGeometry(widthPt = 595f, heightPt = 842f, baseRotationDeg = 0)
        val vpWDp = 400f
        val vpHDp = 800f
        val density = 3f
        val fitWidthDp = PdfFitCalculator.computeDisplaySizeDp(geom, PdfFitMode.FIT_WIDTH, vpWDp, vpHDp)
        val fitWPx = fitWidthDp.widthDp * density
        val fitHPx = fitWidthDp.heightDp * density
        val vpWPx = vpWDp * density
        val vpHPx = vpHDp * density
        val initialLeftPx = (vpWPx - fitWPx) / 2f
        val initialTopPx = 0f

        val leftBlock = blocks.minBy { it.normLeft }
        val tapX = initialLeftPx + ((leftBlock.normLeft + leftBlock.normRight) * 0.5f) * fitWPx
        val tapY = initialTopPx + ((leftBlock.normTop + leftBlock.normBottom) * 0.5f) * fitHPx

        val tapNormXBefore = (tapX - initialLeftPx) / fitWPx
        val tapNormYBefore = (tapY - initialTopPx) / fitHPx

        val zoomInResult = PdfZoomMath.computeDoubleTapTransition(
            geometry = geom,
            blocks = blocks,
            currentFitMode = PdfFitMode.FIT_WIDTH,
            restoredFitMode = PdfFitMode.FIT_WIDTH,
            currentRelativeScale = 1f,
            currentPageLeftPx = initialLeftPx,
            currentPageTopPx = initialTopPx,
            viewportWidthDp = vpWDp,
            viewportHeightDp = vpHDp,
            density = density,
            tapX = tapX,
            tapY = tapY
        )

        assertEquals(PdfFitMode.CUSTOM, zoomInResult.targetFitMode)
        assertNotNull("Expected smart match to hit column block", zoomInResult.matchedTextBlock)
        assertTrue("Expected smart zoom >= 1.45x, was ${zoomInResult.targetRelativeScale}", zoomInResult.targetRelativeScale >= 1.45f)
        assertTrue(zoomInResult.pageLeftPx <= 0f)
        assertTrue(zoomInResult.pageLeftPx >= vpWPx - zoomInResult.pageWidthPx)

        val tapNormXAfter = (tapX - zoomInResult.pageLeftPx) / zoomInResult.pageWidthPx
        val tapNormYAfter = (tapY - zoomInResult.pageTopPx) / zoomInResult.pageHeightPx
        if (zoomInResult.pageLeftPx < 0f && zoomInResult.pageLeftPx > vpWPx - zoomInResult.pageWidthPx) {
            assertEquals(tapNormXBefore, tapNormXAfter, 0.02f)
        }
        if (zoomInResult.pageTopPx < 0f && zoomInResult.pageTopPx > vpHPx - zoomInResult.pageHeightPx) {
            assertEquals(tapNormYBefore, tapNormYAfter, 0.02f)
        }

        val zoomOutResult = PdfZoomMath.computeDoubleTapTransition(
            geometry = geom,
            blocks = blocks,
            currentFitMode = zoomInResult.targetFitMode,
            restoredFitMode = PdfFitMode.FIT_WIDTH,
            currentRelativeScale = zoomInResult.targetRelativeScale,
            currentPageLeftPx = zoomInResult.pageLeftPx,
            currentPageTopPx = zoomInResult.pageTopPx,
            viewportWidthDp = vpWDp,
            viewportHeightDp = vpHDp,
            density = density,
            tapX = tapX,
            tapY = tapY
        )

        assertEquals(PdfFitMode.FIT_WIDTH, zoomOutResult.targetFitMode)
        assertEquals(1f, zoomOutResult.targetRelativeScale, 0.01f)
    }

    @Test
    fun doubleTapAfterPinchZoom_restoresFitPageMode_andEmptyAreaUses250Percent() {
        val geom = PdfPageGeometry(widthPt = 595f, heightPt = 842f, baseRotationDeg = 0)
        val vpWDp = 400f
        val vpHDp = 420f

        val fitPageRel = PdfZoomMath.fitModeRelativeScale(geom, PdfFitMode.FIT_PAGE, vpWDp, vpHDp)
        assertTrue(fitPageRel < 1f)

        val zoomedFromFitPage = PdfZoomMath.computeDoubleTapTransition(
            geometry = geom,
            blocks = emptyList(),
            currentFitMode = PdfFitMode.FIT_PAGE,
            restoredFitMode = PdfFitMode.FIT_PAGE,
            currentRelativeScale = fitPageRel,
            currentPageLeftPx = 100f,
            currentPageTopPx = 10f,
            viewportWidthDp = vpWDp,
            viewportHeightDp = vpHDp,
            density = 2f,
            tapX = 350f,
            tapY = 300f
        )
        assertEquals(PdfFitMode.CUSTOM, zoomedFromFitPage.targetFitMode)
        assertEquals(2.5f, zoomedFromFitPage.targetRelativeScale, 0.01f)

        val afterPinchDoubleTap = PdfZoomMath.computeDoubleTapTransition(
            geometry = geom,
            blocks = emptyList(),
            currentFitMode = PdfFitMode.CUSTOM,
            restoredFitMode = PdfFitMode.FIT_PAGE,
            currentRelativeScale = 3.1f,
            currentPageLeftPx = -200f,
            currentPageTopPx = -400f,
            viewportWidthDp = vpWDp,
            viewportHeightDp = vpHDp,
            density = 2f,
            tapX = 400f,
            tapY = 400f
        )
        assertEquals(PdfFitMode.FIT_PAGE, afterPinchDoubleTap.targetFitMode)
        assertEquals(fitPageRel, afterPinchDoubleTap.targetRelativeScale, 0.01f)
    }

    @Test
    fun edgeDoubleTaps_landscapeAndRotatedPages_clampWithoutBlankMargins() {
        val rotatedGeom = PdfPageGeometry(widthPt = 595f, heightPt = 842f, baseRotationDeg = 90)
        val vpWDp = 760f
        val vpHDp = 380f
        val density = 2f
        val vpWPx = vpWDp * density
        val vpHPx = vpHDp * density

        val corners = listOf(
            Offset(4f, 4f),
            Offset(vpWPx - 4f, 4f),
            Offset(4f, vpHPx - 4f),
            Offset(vpWPx - 4f, vpHPx - 4f)
        )
        for (corner in corners) {
            val res = PdfZoomMath.computeDoubleTapTransition(
                geometry = rotatedGeom,
                blocks = emptyList(),
                currentFitMode = PdfFitMode.FIT_WIDTH,
                restoredFitMode = PdfFitMode.FIT_WIDTH,
                currentRelativeScale = 1f,
                currentPageLeftPx = 16f * density,
                currentPageTopPx = 0f,
                viewportWidthDp = vpWDp,
                viewportHeightDp = vpHDp,
                density = density,
                tapX = corner.x,
                tapY = corner.y
            )
            assertTrue("Left edge > 0 at corner $corner: ${res.pageLeftPx}", res.pageLeftPx <= 0.01f)
            assertTrue(
                "Right blank band at corner $corner: left=${res.pageLeftPx}, w=${res.pageWidthPx}, vp=$vpWPx",
                res.pageLeftPx + res.pageWidthPx >= vpWPx - 0.5f
            )
            if (res.pageHeightPx > vpHPx) {
                assertTrue("Top edge > 0 at corner $corner", res.pageTopPx <= 0.01f)
                assertTrue(
                    "Bottom blank band at corner $corner",
                    res.pageTopPx + res.pageHeightPx >= vpHPx - 0.5f
                )
            }
        }
    }

    @Test
    fun tileCacheManager_recyclesEvictedBitmaps_onlyWhenReleased() {
        val manager = PdfTileCacheManager(maxMemoryKb = 4 * 1024)
        val b1 = Bitmap.createBitmap(800, 800, Bitmap.Config.ARGB_8888)
        val b2 = Bitmap.createBitmap(800, 800, Bitmap.Config.ARGB_8888)

        manager.retain(b1)
        manager.put(
            PdfRenderedTile(
                cacheKey = "tile_1",
                bitmap = b1,
                fullPageWidthPx = 2000,
                region = PdfRectNorm(0f, 0f, 0.5f, 0.5f),
                darkMode = false
            )
        )
        manager.put(
            PdfRenderedTile(
                cacheKey = "tile_2",
                bitmap = b2,
                fullPageWidthPx = 2000,
                region = PdfRectNorm(0.5f, 0.5f, 1f, 1f),
                darkMode = false
            )
        )

        assertFalse(b1.isRecycled)
        manager.release(b1)
        assertTrue(b1.isRecycled)

        manager.evictAll()
        assertTrue(b2.isRecycled)
    }

    @Test
    fun viewModel_200PagePdfAndSessionZoomLifecycle() {
        val bigPdf = File(context.cacheDir, "big_200_pages.pdf")
        createMultiPagePdf(bigPdf, pages = 200, rotateOddPages = true)
        val vm = PdfWorkspaceViewModel(pdfService, fileHelper, prefsRepo)

        vm.loadPdf(bigPdf, "big_200_pages.pdf")
        awaitPdfLoaded(vm)

        assertEquals(200, vm.state.value.pageCount)
        assertEquals(PdfFitMode.FIT_WIDTH, vm.state.value.fitMode)

        repeat(5) { vm.toggleDoubleTapZoom() }
        assertEquals(PdfFitMode.CUSTOM, vm.state.value.fitMode)
        assertEquals(2.5f, vm.state.value.zoomScale, 0.01f)

        // Simulating configuration change while viewer remains open preserves CUSTOM zoom
        vm.loadPdf(bigPdf, "big_200_pages.pdf")
        assertEquals(PdfFitMode.CUSTOM, vm.state.value.fitMode)

        vm.toggleDoubleTapZoom()
        assertEquals(PdfFitMode.FIT_WIDTH, vm.state.value.fitMode)
        vm.selectFitMode(PdfFitMode.FIT_PAGE)
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        Thread.sleep(60)
        Shadows.shadowOf(Looper.getMainLooper()).idle()

        vm.setZoom(3.0f)
        assertEquals(PdfFitMode.CUSTOM, vm.state.value.fitMode)
        assertEquals(PdfFitMode.FIT_PAGE, vm.state.value.restoredFitMode)
        vm.toggleDoubleTapZoom()
        assertEquals(PdfFitMode.FIT_PAGE, vm.state.value.fitMode)

        val reopenedVm = PdfWorkspaceViewModel(pdfService, fileHelper, prefsRepo)
        reopenedVm.loadPdf(bigPdf, "big_200_pages.pdf")
        awaitPdfLoaded(reopenedVm)
        assertEquals(PdfFitMode.FIT_PAGE, reopenedVm.state.value.fitMode)
        assertEquals(1f, reopenedVm.state.value.zoomScale, 0.01f)
    }

    @Test
    fun composeViewer_doubleTapChipsCustomZoomAndSingleTapToolbar_inScrollSingleAndHorizontal() {
        val pdfFile = File(context.cacheDir, "ui_zoom_test.pdf")
        createTwoColumnResumePdf(pdfFile)

        val pdfVm = PdfWorkspaceViewModel(pdfService, fileHelper, prefsRepo)
        val mainVm = MainViewModel(ApplicationProvider.getApplicationContext())
        pdfVm.loadPdf(pdfFile, "ui_zoom_test.pdf")
        awaitPdfLoaded(pdfVm)
        assertTrue(pdfVm.state.value.pageCount >= 1)

        var toolbarVisible = true

        composeRule.setContent {
            val state by pdfVm.state.collectAsState()
            val zoomController = rememberPdfViewerZoomController()
            var toolbarState by remember { mutableStateOf(true) }
            toolbarVisible = toolbarState
            MaterialTheme {
                Box(modifier = Modifier.size(width = 400.dp, height = 760.dp)) {
                    PdfViewTab(
                        state = state,
                        pdfVm = pdfVm,
                        mainVm = mainVm,
                        defaultOcrLanguage = OcrLanguage.ENGLISH,
                        isDark = false,
                        reduceTransparency = false,
                        showSearch = false,
                        showThumbs = false,
                        viewerToolbarVisible = toolbarState,
                        zoomController = zoomController,
                        onToggleToolbar = { toolbarState = !toolbarState },
                        onToolbarVisibleChange = { toolbarState = it }
                    )
                }
            }
        }

        composeRule.waitForIdle()

        composeRule.onNodeWithTag("pdf_fit_width_chip").assertIsSelected()
        composeRule.onNodeWithTag("pdf_fit_page_chip").assertIsNotSelected()
        composeRule.onNodeWithTag("pdf_zoom_label").assertTextContains("100%")

        val viewportNode = SemanticsMatcher.keyIsDefined(SemanticsActions.CustomActions)
        val customActions = composeRule.onNode(viewportNode)
            .fetchSemanticsNode()
            .config[SemanticsActions.CustomActions]
        assertTrue(customActions.any { it.label == "Zoom in" })
        assertTrue(customActions.any { it.label == "Zoom out" })

        composeRule.onNode(viewportNode).performTouchInput {
            doubleClick(center)
        }
        composeRule.mainClock.advanceTimeBy(400L)
        composeRule.waitForIdle()

        assertEquals(PdfFitMode.CUSTOM, pdfVm.state.value.fitMode)
        composeRule.onNodeWithTag("pdf_fit_width_chip").assertIsNotSelected()
        composeRule.onNodeWithTag("pdf_fit_page_chip").assertIsNotSelected()
        composeRule.onNodeWithTag("pdf_zoom_label").assertTextContains("Custom zoom (", substring = true)

        composeRule.onNode(viewportNode).performTouchInput {
            doubleClick(center)
        }
        composeRule.mainClock.advanceTimeBy(400L)
        composeRule.waitForIdle()

        assertEquals(PdfFitMode.FIT_WIDTH, pdfVm.state.value.fitMode)
        composeRule.onNodeWithTag("pdf_fit_width_chip").assertIsSelected()

        composeRule.onNodeWithTag("pdf_fit_page_chip").performClick()
        composeRule.waitForIdle()
        assertEquals(PdfFitMode.FIT_PAGE, pdfVm.state.value.fitMode)

        composeRule.onNodeWithTag("pdf_zoom_in_button").performScrollTo().performClick()
        composeRule.mainClock.advanceTimeBy(400L)
        composeRule.waitForIdle()
        assertEquals(PdfFitMode.CUSTOM, pdfVm.state.value.fitMode)

        composeRule.onNode(viewportNode).performTouchInput {
            doubleClick(center)
        }
        composeRule.mainClock.advanceTimeBy(400L)
        composeRule.waitForIdle()
        assertEquals(PdfFitMode.FIT_PAGE, pdfVm.state.value.fitMode)
        composeRule.onNodeWithTag("pdf_fit_page_chip").assertIsSelected()

        val prevVisible = toolbarVisible
        composeRule.onNode(viewportNode).performTouchInput {
            click(center)
        }
        composeRule.mainClock.advanceTimeBy(600L)
        composeRule.waitForIdle()
        assertFalse(toolbarVisible == prevVisible)

        // Ensure toolbar visible again and test Single + Horizontal modes
        if (!toolbarVisible) {
            composeRule.onNode(viewportNode).performTouchInput {
                click(center)
            }
            composeRule.mainClock.advanceTimeBy(600L)
            composeRule.waitForIdle()
        }

        pdfVm.toggleContinuousScroll()
        composeRule.waitForIdle()
        composeRule.onNode(viewportNode).performTouchInput {
            doubleClick(center)
        }
        composeRule.mainClock.advanceTimeBy(400L)
        composeRule.waitForIdle()
        assertEquals(PdfFitMode.CUSTOM, pdfVm.state.value.fitMode)

        pdfVm.toggleHorizontalPaging()
        composeRule.waitForIdle()
        composeRule.onNode(viewportNode).performTouchInput {
            doubleClick(center)
        }
        composeRule.mainClock.advanceTimeBy(400L)
        composeRule.waitForIdle()
        assertEquals(PdfFitMode.FIT_PAGE, pdfVm.state.value.fitMode)
    }
}
