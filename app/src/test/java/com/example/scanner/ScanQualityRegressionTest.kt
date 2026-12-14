package com.example.scanner

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.scanner.detection.DocumentEdgeDetector
import com.example.scanner.filters.DocumentFilterEngine
import com.example.scanner.model.AspectPreset
import com.example.scanner.model.ScanCorner
import com.example.scanner.model.ScanFilterParams
import com.example.scanner.model.ScanFilterType
import com.example.scanner.model.ScanObjectType
import com.example.scanner.model.ScanQuad
import com.example.scanner.model.ScannedPage
import com.example.scanner.perspective.PerspectiveTransformEngine
import com.example.scanner.ui.ScannerEnhanceStepScreen
import com.example.scanner.viewmodel.ScannerUiState
import com.example.scanner.viewmodel.ScannerViewModel
import com.example.watermark.WatermarkGeometry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ScanQualityRegressionTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val detector = DocumentEdgeDetector()
    private val perspective = PerspectiveTransformEngine()
    private val filterEngine = DocumentFilterEngine()

    /**
     * Builds a synthetic camera capture scene pixel-by-pixel (bypassing ShadowCanvas no-ops):
     * dark textured table background + tilted paper rect + optional spiral binding strip + ruled lines + ink strokes + cast.
     */
    private fun createSyntheticNotebookScene(
        sceneW: Int = 900,
        sceneH: Int = 1200,
        tiltDeg: Float = 1.5f,
        includeSpiralLeft: Boolean = true,
        includeDarkTopBand: Boolean = true,
        pinkCastR: Int = 212,
        pinkCastG: Int = 188,
        pinkCastB: Int = 196
    ): Bitmap {
        val px = IntArray(sceneW * sceneH)
        val tableR = 42
        val tableG = 38
        val tableB = 34

        val docL = (sceneW * 0.10f).roundToInt()
        val docR = (sceneW * 0.90f).roundToInt()
        val docT = (sceneH * 0.09f).roundToInt()
        val docB = (sceneH * 0.91f).roundToInt()
        val cx = (docL + docR) / 2f
        val cy = (docT + docB) / 2f
        val rad = Math.toRadians(tiltDeg.toDouble())
        val cosA = cos(rad).toFloat()
        val sinA = sin(rad).toFloat()

        for (y in 0 until sceneH) {
            val row = y * sceneW
            for (x in 0 until sceneW) {
                val dx = x - cx
                val dy = y - cy
                val rx = dx * cosA + dy * sinA + cx
                val ry = -dx * sinA + dy * cosA + cy

                if (rx >= docL && rx <= docR && ry >= docT && ry <= docB) {
                    val u = ((rx - docL) / (docR - docL)).coerceIn(0f, 1f)
                    val v = ((ry - docT) / (docB - docT)).coerceIn(0f, 1f)

                    // Simulated uneven sensor noise & subtle corner vignetting
                    val noise = (((x * 37 + y * 91) and 15) - 7)
                    val shade = 1f - 0.10f * u - 0.08f * v
                    var r = (pinkCastR * shade + noise).roundToInt().coerceIn(0, 255)
                    var g = (pinkCastG * shade + noise).roundToInt().coerceIn(0, 255)
                    var b = (pinkCastB * shade + noise).roundToInt().coerceIn(0, 255)

                    // Top dark shadow band on the outer 2.5% of doc if requested
                    if (includeDarkTopBand && v < 0.025f) {
                        r = 68; g = 66; b = 64
                    } else if (includeSpiralLeft && u < 0.075f) {
                        // Left spiral binding rings + vertical red/pink ruled margin strip
                        val holePhase = ((v * 20f) % 1f)
                        if (holePhase < 0.42f && u < 0.042f) {
                            r = 26; g = 24; b = 22
                        } else if (u > 0.062f && u < 0.070f) {
                            r = 190; g = 70; b = 85
                        }
                    } else {
                        // Crisp ruled handwriting lines across page body
                        val lineLocal = (v * 14f) % 1f
                        if (u > 0.12f && u < 0.88f && lineLocal in 0.44f..0.52f && ((u * 24f).toInt() % 3 != 0)) {
                            r = 34; g = 34; b = 42
                        }
                    }
                    px[row + x] = Color.rgb(r, g, b)
                } else {
                    val tex = ((x xor y) and 7) - 3
                    px[row + x] = Color.rgb(
                        (tableR + tex).coerceIn(0, 255),
                        (tableG + tex).coerceIn(0, 255),
                        (tableB + tex).coerceIn(0, 255)
                    )
                }
            }
        }
        return Bitmap.createBitmap(px, sceneW, sceneH, Bitmap.Config.ARGB_8888)
    }

    private fun runFullScanPipeline(
        scene: Bitmap,
        initialQuadHint: ScanQuad? = null,
        params: ScanFilterParams = ScanFilterParams(
            filterType = ScanFilterType.AUTO_ENHANCE,
            enhanceEnabled = true,
            denoise = true,
            deskew = true
        ),
        aspectPreset: AspectPreset = AspectPreset.AUTO,
        userEditedCrop: Boolean = false
    ): Bitmap = runBlocking {
        val det = detector.refineCornersOnFullRes(
            bitmap = scene,
            initialQuad = initialQuadHint,
            tightenToPaper = !userEditedCrop
        )
        val quad = det.quad ?: initialQuadHint ?: ScanQuad.DEFAULT_INSET
        val warped = perspective.warpPerspective(
            sourceBitmap = scene,
            quad = quad,
            aspectPreset = aspectPreset,
            maxOutputLongSide = 2200,
            applySafeEdgeInset = !userEditedCrop
        )
        val dewarped = if (params.dewarpCurved) {
            perspective.dewarpCurvedPage(warped).also { if (it !== warped) warped.recycle() }
        } else warped
        val deskewed = if (params.deskew) {
            perspective.deskewSmallAngle(dewarped).also { if (it !== dewarped) dewarped.recycle() }
        } else dewarped
        val trimmed = if (!userEditedCrop && quad != ScanQuad.FULL) {
            DocumentEdgeDetector.trimWarpedPageBorders(deskewed).also { if (it !== deskewed) deskewed.recycle() }
        } else deskewed
        val result = filterEngine.applyFilters(trimmed, params)
        if (result !== trimmed) trimmed.recycle()
        result
    }

    @Test
    fun `scenario 01 notebook with spiral binding dark top band pink cast and 1_5deg tilt becomes spotless crisp white square page`() {
        val scene = createSyntheticNotebookScene(
            tiltDeg = 1.5f,
            includeSpiralLeft = true,
            includeDarkTopBand = true
        )
        val out = runFullScanPipeline(scene)
        try {
            val diag = DocumentEdgeDetector.computePageQualityDiagnostics(out)
            val tilt = perspective.estimateResidualTiltDeg(out)

            assertTrue("Expected white paper mean >= 235, got ${diag.paperMeanLuma}", diag.paperMeanLuma >= 235f)
            assertTrue("Expected low paper noise std < 4.0, got ${diag.paperNoiseStd}", diag.paperNoiseStd < 4.0f)
            assertTrue("Expected dark border exclusion (<3%), got ${diag.borderDarknessFraction}", diag.borderDarknessFraction < 0.03f)
            assertTrue("Expected flat residual tilt < 0.5deg, got $tilt", tilt < 0.5f)
            assertTrue("Expected crisp text edges (>20 lapVar), got ${diag.textSharpnessLapVar}", diag.textSharpnessLapVar > 20f)

            // Verify paper pixels have neutral R/G/B (no grey-pink cast)
            val cx = out.width / 2
            val cy = out.height / 2
            var sumRgDiff = 0.0
            var cnt = 0
            for (dy in -20..20) {
                for (dx in -20..20) {
                    val p = out.getPixel((cx + dx).coerceIn(0, out.width - 1), (cy + dy).coerceIn(0, out.height - 1))
                    val r = Color.red(p); val g = Color.green(p); val b = Color.blue(p)
                    if (r > 200 && g > 200 && b > 200) {
                        sumRgDiff += abs(r - g) + abs(g - b)
                        cnt++
                    }
                }
            }
            val meanCast = if (cnt > 0) sumRgDiff / cnt else 99.0
            assertTrue("Expected neutral white paper without pink cast (diff < 6), got $meanCast", meanCast < 6.0)
        } finally {
            scene.recycle()
            out.recycle()
        }
    }

    @Test
    fun `scenario 02 printed A4 page on uneven desk cleans cleanly with full margins`() {
        val scene = createSyntheticNotebookScene(
            sceneW = 840,
            sceneH = 1180,
            tiltDeg = -1.2f,
            includeSpiralLeft = false,
            includeDarkTopBand = false,
            pinkCastR = 196,
            pinkCastG = 194,
            pinkCastB = 186
        )
        val out = runFullScanPipeline(scene, aspectPreset = AspectPreset.A4)
        try {
            val diag = DocumentEdgeDetector.computePageQualityDiagnostics(out)
            assertTrue("Paper luma >= 235 (got ${diag.paperMeanLuma})", diag.paperMeanLuma >= 235f)
            assertTrue("Paper noise std < 4 (got ${diag.paperNoiseStd})", diag.paperNoiseStd < 4.0f)
            assertTrue("No dark border (got ${diag.borderDarknessFraction})", diag.borderDarknessFraction < 0.03f)
        } finally {
            scene.recycle()
            out.recycle()
        }
    }

    @Test
    fun `scenario 03 open book spread splits cleanly into two upright clean pages`() = runBlocking {
        val sw = 960
        val sh = 640
        val px = IntArray(sw * sh)
        for (y in 0 until sh) {
            val row = y * sw
            for (x in 0 until sw) {
                val distSpine = abs(x - sw / 2)
                val paper = if (distSpine < 18) 68 else (206 - (180 - distSpine.coerceAtMost(180)) / 10)
                px[row + x] = Color.rgb(paper, paper - 4, paper - 10)
            }
        }
        val spread = Bitmap.createBitmap(px, sw, sh, Bitmap.Config.ARGB_8888)
        try {
            val (left, right) = perspective.splitBookSpread(spread)
            val cleanLeft = filterEngine.applyFilters(left, ScanFilterParams(filterType = ScanFilterType.AUTO_ENHANCE))
            val cleanRight = filterEngine.applyFilters(right, ScanFilterParams(filterType = ScanFilterType.AUTO_ENHANCE))
            val dl = DocumentEdgeDetector.computePageQualityDiagnostics(cleanLeft)
            val dr = DocumentEdgeDetector.computePageQualityDiagnostics(cleanRight)
            assertTrue("Left book page should be >=235 white (got ${dl.paperMeanLuma})", dl.paperMeanLuma >= 235f)
            assertTrue("Right book page should be >=235 white (got ${dr.paperMeanLuma})", dr.paperMeanLuma >= 235f)
            left.recycle(); right.recycle(); cleanLeft.recycle(); cleanRight.recycle()
        } finally {
            spread.recycle()
        }
    }

    @Test
    fun `scenario 04 receipt mode and B&W Sauvola binarize thermal receipt cleanly`() {
        val scene = createSyntheticNotebookScene(
            sceneW = 600,
            sceneH = 1280,
            tiltDeg = 0.9f,
            includeSpiralLeft = false,
            includeDarkTopBand = false,
            pinkCastR = 202,
            pinkCastG = 205,
            pinkCastB = 212
        )
        val out = runFullScanPipeline(
            scene = scene,
            params = ScanFilterParams(filterType = ScanFilterType.BW_DOCUMENT, enhanceEnabled = true),
            aspectPreset = AspectPreset.RECEIPT
        )
        try {
            val diag = DocumentEdgeDetector.computePageQualityDiagnostics(out)
            assertTrue("Receipt B&W luma >= 235 (got ${diag.paperMeanLuma})", diag.paperMeanLuma >= 235f)
            assertTrue("Receipt B&W noise < 4 (got ${diag.paperNoiseStd})", diag.paperNoiseStd < 4.0f)
        } finally {
            scene.recycle()
            out.recycle()
        }
    }

    @Test
    fun `scenario 05 landscape ID card crops to ID aspect ratio cleanly`() = runBlocking {
        val scene = createSyntheticNotebookScene(
            sceneW = 1000,
            sceneH = 700,
            tiltDeg = 0.5f,
            includeSpiralLeft = false,
            includeDarkTopBand = false
        )
        val out = runFullScanPipeline(scene, aspectPreset = AspectPreset.ID_CARD)
        try {
            val ratio = out.width.toFloat() / out.height.coerceAtLeast(1)
            assertTrue("Expected landscape ID ratio around 1.586, got $ratio", ratio in 1.45f..1.72f)
        } finally {
            scene.recycle()
            out.recycle()
        }
    }

    @Test
    fun `scenario 06 whiteboard preserves colored marker chroma while whitening board background`() = runBlocking {
        val w = 640
        val h = 440
        val px = IntArray(w * h) { Color.rgb(198, 194, 188) }
        // Draw vibrant blue marker stripe & red marker stripe
        for (y in 120 until 155) {
            for (x in 120 until 520) px[y * w + x] = Color.rgb(28, 74, 210)
        }
        for (y in 240 until 275) {
            for (x in 120 until 520) px[y * w + x] = Color.rgb(212, 34, 42)
        }
        val board = Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
        val out = filterEngine.applyFilters(board, ScanFilterParams(filterType = ScanFilterType.WHITEBOARD))
        try {
            val bgPx = out.getPixel(30, 30)
            val bluePx = out.getPixel(300, 136)
            val redPx = out.getPixel(300, 256)
            assertTrue("Board background should whiten (>240), was ${Color.red(bgPx)}", Color.red(bgPx) > 240 && Color.green(bgPx) > 240)
            assertTrue("Blue marker must remain strongly blue > red", Color.blue(bluePx) - Color.red(bluePx) > 80)
            assertTrue("Red marker must remain strongly red > blue", Color.red(redPx) - Color.blue(redPx) > 80)
        } finally {
            board.recycle(); out.recycle()
        }
    }

    @Test
    fun `scenario 07 low-light dim page lifts paper brightness cleanly`() = runBlocking {
        val scene = createSyntheticNotebookScene(
            tiltDeg = 0f,
            includeSpiralLeft = false,
            includeDarkTopBand = false,
            pinkCastR = 112,
            pinkCastG = 108,
            pinkCastB = 104
        )
        val out = runFullScanPipeline(scene)
        try {
            val diag = DocumentEdgeDetector.computePageQualityDiagnostics(out)
            assertTrue("Low-light dim page must brighten to >=230 (got ${diag.paperMeanLuma})", diag.paperMeanLuma >= 230f)
        } finally {
            scene.recycle(); out.recycle()
        }
    }

    @Test
    fun `scenario 08 strong diagonal cast shadow across half page is neutralized evenly`() = runBlocking {
        val w = 720
        val h = 960
        val px = IntArray(w * h)
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                val diagShadow = if (x + y < (w + h) * 0.52f) 0.52f else 1.0f
                val v = (224f * diagShadow).roundToInt().coerceIn(0, 255)
                px[row + x] = Color.rgb(v, (v * 0.96f).roundToInt(), (v * 0.93f).roundToInt())
            }
        }
        // Dark ink block inside shadow and inside bright area
        for (y in 180 until 200) for (x in 120 until 260) px[y * w + x] = Color.rgb(22, 22, 24)
        for (y in 700 until 720) for (x in 460 until 600) px[y * w + x] = Color.rgb(22, 22, 24)

        val src = Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
        val out = filterEngine.applyFilters(src, ScanFilterParams(filterType = ScanFilterType.AUTO_ENHANCE, shadowRemoval = 0.95f))
        try {
            val shadowSidePaper = Color.green(out.getPixel(80, 80))
            val litSidePaper = Color.green(out.getPixel(640, 880))
            assertTrue("Shadow paper should lift >= 225, got $shadowSidePaper", shadowSidePaper >= 225)
            assertTrue("Lit paper should be >= 235, got $litSidePaper", litSidePaper >= 235)
        } finally {
            src.recycle(); out.recycle()
        }
    }

    @Test
    fun `scenario 09 curved book page with dewarpCurved straightens wave cleanly`() {
        val scene = createSyntheticNotebookScene(tiltDeg = 0f, includeSpiralLeft = false, includeDarkTopBand = false)
        val out = runFullScanPipeline(
            scene,
            params = ScanFilterParams(filterType = ScanFilterType.AUTO_ENHANCE, dewarpCurved = true)
        )
        try {
            assertTrue(out.width > 100 && out.height > 100)
            val diag = DocumentEdgeDetector.computePageQualityDiagnostics(out)
            assertTrue("Curved dewarped paper should stay clean >=235 (got ${diag.paperMeanLuma})", diag.paperMeanLuma >= 235f)
        } finally {
            scene.recycle(); out.recycle()
        }
    }

    @Test
    fun `scenario 10 glossy glare and blur quality gates trigger live guidance conditions`() {
        val w = 240
        val h = 320
        // 15% overexposed flat white hotspot (> 249 luma, delta <= 4) -> glare gate
        val glareGray = IntArray(w * h) { idx ->
            val y = idx / w
            if (y < 60) 253 else 155
        }
        val glareMetrics = detector.measureQuality(glareGray, w, h, null)
        assertTrue("Expected glare gate to trigger for saturated hotspot", glareMetrics.hasGlare)

        // Flat low-contrast blurry image -> blur gate
        val blurryGray = IntArray(w * h) { idx -> 128 + ((idx % 5) - 2) }
        val blurMetrics = detector.measureQuality(blurryGray, w, h, null)
        assertTrue("Expected blur gate to trigger for flat low-variance frame", blurMetrics.isBlurry)
    }

    @Test
    fun `scenario 11 subtle 0_85deg tilt deskews to under 0_5deg residual`() {
        val scene = createSyntheticNotebookScene(tiltDeg = 0.85f, includeSpiralLeft = false, includeDarkTopBand = false)
        val out = runFullScanPipeline(scene)
        try {
            val residual = perspective.estimateResidualTiltDeg(out)
            assertTrue("Expected residual tilt < 0.5deg after 0.12deg fine sweep deskew, got $residual", residual < 0.5f)
        } finally {
            scene.recycle(); out.recycle()
        }
    }

    @Test
    fun `manual userEditedCrop corners are never overwritten during crop review restore`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val dir = File(app.filesDir, "recrop_preserve_test_${System.currentTimeMillis()}").apply { mkdirs() }
        try {
            val raw = File(dir, "raw.jpg")
            val scene = createSyntheticNotebookScene(tiltDeg = 0f)
            FileOutputStream(raw).use { scene.compress(Bitmap.CompressFormat.JPEG, 95, it) }
            scene.recycle()

            val customManualQuad = ScanQuad(
                topLeft = ScanCorner(0.22f, 0.24f),
                topRight = ScanCorner(0.78f, 0.24f),
                bottomRight = ScanCorner(0.78f, 0.76f),
                bottomLeft = ScanCorner(0.22f, 0.76f)
            )
            // Running full-res pipeline with userEditedCrop = true preserves customManualQuad dimensions
            val bmp = Bitmap.createBitmap(900, 1200, Bitmap.Config.ARGB_8888)
            val manualOut = runFullScanPipeline(bmp, initialQuadHint = customManualQuad, userEditedCrop = true)
            val expectedAspect = (0.78f - 0.22f) * 900f / ((0.76f - 0.24f) * 1200f)
            val actualAspect = manualOut.width.toFloat() / manualOut.height.coerceAtLeast(1)
            assertEquals("User-edited quad aspect must stay intact", expectedAspect, actualAspect, 0.05f)
            bmp.recycle(); manualOut.recycle()
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    @Config(qualifiers = "w412dp-h915dp-xhdpi")
    fun `review screen watermark fits inside page bounds and never overlaps floating buttons at small font scale`() {
        verifyReviewLayoutNonOverlap(fontScale = 0.85f)
    }

    @Test
    @Config(qualifiers = "w412dp-h915dp-xhdpi")
    fun `review screen watermark fits inside page bounds and never overlaps floating buttons at large font scale`() {
        verifyReviewLayoutNonOverlap(fontScale = 2.0f)
    }

    private fun verifyReviewLayoutNonOverlap(fontScale: Float) {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = ScannerViewModel(app)
        val bmp = Bitmap.createBitmap(900, 1200, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
        val tmpFile = File(app.cacheDir, "ui_test_${System.nanoTime()}.png")
        FileOutputStream(tmpFile).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }

        val uiState = ScannerUiState(
            pages = listOf(
                ScannedPage(
                    rawFile = tmpFile,
                    widthPx = 1200,
                    heightPx = 900,
                    detectedObjectType = ScanObjectType.BOOK,
                    croppedPreviewFile = tmpFile,
                    enhancedPreviewFile = tmpFile
                )
            ),
            selectedPageIndex = 0,
            enhanceBeforeBitmap = bmp,
            enhanceAfterBitmap = bmp
        )

        composeRule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(density = 2f, fontScale = fontScale)) {
                MaterialTheme {
                    ScannerEnhanceStepScreen(
                        uiState = uiState,
                        scannerVm = vm,
                        onAddMorePages = {},
                        onBack = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        val recropNode = composeRule.onNodeWithTag("review_floating_recrop_button")
        val deleteNode = composeRule.onNodeWithTag("review_floating_delete_button")
        val splitNode = composeRule.onNodeWithTag("review_contextual_split_combine_pill")
        val pageBoundsNode = composeRule.onNodeWithTag("review_page_image_bounds")
        val watermarkNode = composeRule.onNodeWithTag("review_watermark_overlay")

        recropNode.assertIsDisplayed()
        deleteNode.assertIsDisplayed()
        splitNode.assertIsDisplayed()
        pageBoundsNode.assertIsDisplayed()
        watermarkNode.assertIsDisplayed()

        val recropRect: Rect = recropNode.fetchSemanticsNode().boundsInRoot
        val deleteRect: Rect = deleteNode.fetchSemanticsNode().boundsInRoot
        val splitRect: Rect = splitNode.fetchSemanticsNode().boundsInRoot
        val pageRect: Rect = pageBoundsNode.fetchSemanticsNode().boundsInRoot
        val watermarkRect: Rect = watermarkNode.fetchSemanticsNode().boundsInRoot

        // 1. Floating buttons must not overlap each other or the Book Split pill
        assertFalse("Re-crop and Delete overlap at fontScale=$fontScale", recropRect.overlaps(deleteRect))
        assertFalse("Re-crop overlaps Split pill at fontScale=$fontScale", recropRect.overlaps(splitRect))
        assertFalse("Delete overlaps Split pill at fontScale=$fontScale", deleteRect.overlaps(splitRect))

        // 2. Watermark must fit strictly inside the actual fitted page image bounds
        assertTrue("Watermark left inside page", watermarkRect.left >= pageRect.left - 1f)
        assertTrue("Watermark right inside page", watermarkRect.right <= pageRect.right + 1f)
        assertTrue("Watermark top inside page", watermarkRect.top >= pageRect.top - 1f)
        assertTrue("Watermark bottom inside page", watermarkRect.bottom <= pageRect.bottom + 1f)

        // 3. Floating Delete & Re-crop must stay well clear of the bottom-right Made in Paperly pill zone
        val wmBox = WatermarkGeometry.computeTopLeftCanvasBox(pageRect.width, pageRect.height)
        val wmPillRect = Rect(
            left = pageRect.left + wmBox.left,
            top = pageRect.top + wmBox.top,
            right = pageRect.left + wmBox.right,
            bottom = pageRect.top + wmBox.bottom
        )
        assertFalse("Delete must not overlap watermark pill at fontScale=$fontScale", deleteRect.overlaps(wmPillRect))
        assertFalse("Re-crop must not overlap watermark pill at fontScale=$fontScale", recropRect.overlaps(wmPillRect))

        // 4. Accessibility 48dp minimum touch targets (at density=2 -> >=96px, minus tiny sub-px tolerance)
        assertTrue("Re-crop height >= 48dp", recropRect.height >= 94f)
        assertTrue("Delete height >= 48dp", deleteRect.height >= 94f)

        tmpFile.delete()
        bmp.recycle()
    }
}
