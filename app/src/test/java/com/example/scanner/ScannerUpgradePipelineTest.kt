package com.example.scanner

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.test.core.app.ApplicationProvider
import com.example.model.PdfPageSize
import com.example.scanner.detection.DocumentEdgeDetector
import com.example.scanner.export.ScanExportEngine
import com.example.scanner.filters.DocumentFilterEngine
import com.example.scanner.model.AspectPreset
import com.example.scanner.model.ScanCategoryMode
import com.example.scanner.model.ScanCorner
import com.example.scanner.model.ScanExportFormat
import com.example.scanner.model.ScanExportOptions
import com.example.scanner.model.ScanFilterParams
import com.example.scanner.model.ScanFilterType
import com.example.scanner.model.ScanObjectType
import com.example.scanner.model.ScanQuad
import com.example.scanner.model.ScanQualityPreset
import com.example.scanner.model.ScannedPage
import com.example.scanner.model.ScannerSessionStorage
import com.example.scanner.perspective.PerspectiveTransformEngine
import com.example.service.OcrService
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipFile
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ScannerUpgradePipelineTest {

    @Test
    fun `empty uniform frame rejects false-positive quads cleanly`() {
        val w = 180
        val h = 240
        val emptyGray = IntArray(w * h) { 128 }
        val detector = DocumentEdgeDetector()
        val res = detector.detectFromGrayBuffer(emptyGray, w, h)
        assertNull("Uniform background must not trigger false edge detection", res.quad)
    }

    @Test
    fun `temporal smoothing rejects sudden outlier jumps holds hysteresis and preserves TL TR BR BL order`() {
        val detector = DocumentEdgeDetector()
        val base = ScanQuad(
            topLeft = ScanCorner(0.15f, 0.15f),
            topRight = ScanCorner(0.85f, 0.15f),
            bottomRight = ScanCorner(0.85f, 0.85f),
            bottomLeft = ScanCorner(0.15f, 0.85f)
        )

        // Initial lock
        val (q0, s0) = detector.updateSmoothedQuad(base)
        assertNotNull(q0)
        assertEquals(1, s0)

        // Sudden >12% diagonal jump spike (e.g. hand passing frame) should be ignored up to 3 frames
        val hugeJump = ScanQuad(
            topLeft = ScanCorner(0.45f, 0.45f),
            topRight = ScanCorner(0.95f, 0.45f),
            bottomRight = ScanCorner(0.95f, 0.95f),
            bottomLeft = ScanCorner(0.45f, 0.95f)
        )
        val (afterSpike, _) = detector.updateSmoothedQuad(hugeJump)
        assertNotNull(afterSpike)
        assertTrue(
            "Single-frame huge jump must be ignored",
            abs(afterSpike!!.topLeft.x - 0.15f) < 0.02f
        )

        // Steady frames accumulate stability and keep corner order [TL, TR, BR, BL]
        repeat(4) {
            val jittered = ScanQuad(
                topLeft = ScanCorner(0.152f, 0.151f),
                topRight = ScanCorner(0.848f, 0.152f),
                bottomRight = ScanCorner(0.851f, 0.849f),
                bottomLeft = ScanCorner(0.149f, 0.852f)
            )
            val (smoothed, _) = detector.updateSmoothedQuad(jittered)
            assertNotNull(smoothed)
            assertTrue(smoothed!!.topLeft.x < smoothed.topRight.x)
            assertTrue(smoothed.topLeft.y < smoothed.bottomLeft.y)
            assertTrue(smoothed.topRight.y < smoothed.bottomRight.y)
        }

        // Hysteresis: missing 7 frames retains outline; 8th missed frame clears it
        repeat(7) {
            val (held, _) = detector.updateSmoothedQuad(null)
            assertNotNull("Outline should survive transient 7 missed frames", held)
        }
        val (cleared, clearedFrames) = detector.updateSmoothedQuad(null)
        assertNull("Outline must clear after 8 consecutive missed frames", cleared)
        assertEquals(0, clearedFrames)
    }

    @Test
    fun `isSameDocumentPose detects duplicate stationary page in batch mode`() {
        val detector = DocumentEdgeDetector()
        val a = ScanQuad(
            topLeft = ScanCorner(0.12f, 0.14f),
            topRight = ScanCorner(0.88f, 0.14f),
            bottomRight = ScanCorner(0.88f, 0.86f),
            bottomLeft = ScanCorner(0.12f, 0.86f)
        )
        val almostSame = ScanQuad(
            topLeft = ScanCorner(0.13f, 0.15f),
            topRight = ScanCorner(0.87f, 0.14f),
            bottomRight = ScanCorner(0.87f, 0.85f),
            bottomLeft = ScanCorner(0.13f, 0.86f)
        )
        val movedPage = ScanQuad(
            topLeft = ScanCorner(0.28f, 0.22f),
            topRight = ScanCorner(0.90f, 0.22f),
            bottomRight = ScanCorner(0.90f, 0.90f),
            bottomLeft = ScanCorner(0.28f, 0.90f)
        )
        assertTrue(detector.isSameDocumentPose(a, almostSame))
        assertFalse(detector.isSameDocumentPose(a, movedPage))
    }

    @Test
    fun `perspective engine insets quad splits book spread and combines ID cards onto A4`() = runBlocking {
        val engine = PerspectiveTransformEngine()

        // Safe inset pulls normalized corners slightly inward toward centroid
        val inset = engine.insetQuadSafely(ScanQuad.DEFAULT_INSET, imageWidth = 1000, imageHeight = 1400, insetPx = 4f)
        assertTrue(inset.topLeft.x > ScanQuad.DEFAULT_INSET.topLeft.x)
        assertTrue(inset.topLeft.y > ScanQuad.DEFAULT_INSET.topLeft.y)
        assertTrue(inset.bottomRight.x < ScanQuad.DEFAULT_INSET.bottomRight.x)
        assertTrue(inset.bottomRight.y < ScanQuad.DEFAULT_INSET.bottomRight.y)

        // Two-page book spread split (write pixels directly so Robolectric LEGACY ShadowCanvas no-ops don't blank the bitmap)
        val sw = 600
        val sh = 400
        val spreadPx = IntArray(sw * sh) { Color.WHITE }
        val spineColor = Color.rgb(65, 65, 65)
        for (y in 0 until sh) {
            val row = y * sw
            for (x in 292 until 308) {
                spreadPx[row + x] = spineColor
            }
        }
        val spread = Bitmap.createBitmap(spreadPx, sw, sh, Bitmap.Config.ARGB_8888)
        val (left, right) = engine.splitBookSpread(spread)
        assertTrue("Expected left.width in 220..320, got ${left.width}", left.width in 220..320)
        assertTrue("Expected right.width in 220..320, got ${right.width}", right.width in 220..320)
        assertEquals(400, left.height)
        assertEquals(400, right.height)
        left.recycle()
        right.recycle()
        spread.recycle()

        // Compose front + back ID card onto single A4 portrait page
        val front = Bitmap.createBitmap(340, 215, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.BLUE) }
        val back = Bitmap.createBitmap(340, 215, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.DKGRAY) }
        val a4 = engine.composeTwoSidedIdPage(front, back, pageWidth = 827, pageHeight = 1169)
        assertEquals(827, a4.width)
        assertEquals(1169, a4.height)
        assertTrue(a4.getPixel(413, 584) == Color.WHITE || a4.getPixel(413, 584) == 0)
        front.recycle()
        back.recycle()
        a4.recycle()
    }

    @Test
    fun `sauvola BW filter produces crisp white background and dark ink within preview budget`() = runBlocking {
        val w = 720
        val h = 960
        // Simulated unevenly lit greyish-warm paper + cast shadow + crisp dark ink strokes
        val lightPaper = Color.rgb(175, 168, 154)
        val shadowPaper = Color.rgb(112, 108, 98)
        val inkColor = Color.rgb(34, 34, 38)
        val srcPx = IntArray(w * h)
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                srcPx[row + x] = if (x < 320) shadowPaper else lightPaper
            }
        }
        // Paint horizontal dark ink bands simulating multiple text lines across both lit and shadow regions
        for (lineY in 90..860 step 70) {
            for (dy in 0 until 8) {
                val row = (lineY + dy) * w
                for (x in 64 until 640) {
                    if ((x / 18) % 5 != 0) {
                        srcPx[row + x] = inkColor
                    }
                }
            }
        }
        val bmp = Bitmap.createBitmap(srcPx, w, h, Bitmap.Config.ARGB_8888)

        val engine = DocumentFilterEngine()
        val t0 = System.currentTimeMillis()
        val out = engine.applyFilters(
            bmp,
            ScanFilterParams(
                filterType = ScanFilterType.BW_DOCUMENT,
                enhanceEnabled = true,
                shadowRemoval = 0.85f
            )
        )
        val elapsedMs = System.currentTimeMillis() - t0
        assertEquals(w, out.width)
        assertEquals(h, out.height)

        var brightCount = 0
        var darkCount = 0
        val px = IntArray(w * h)
        out.getPixels(px, 0, w, 0, 0, w, h)
        for (c in px) {
            val luma = (((c shr 16) and 0xFF) * 77 + ((c shr 8) and 0xFF) * 150 + (c and 0xFF) * 29) shr 8
            if (luma >= 240) brightCount++
            if (luma <= 45) darkCount++
        }
        val brightFrac = brightCount.toFloat() / px.size
        assertTrue("Expected >75% crisp white background, got $brightFrac", brightFrac > 0.75f)
        assertTrue("Expected crisp dark text pixels preserved", darkCount > 500)
        assertTrue("Preview filtering took ${elapsedMs}ms (>5s budget)", elapsedMs < 5000L)

        bmp.recycle()
        out.recycle()
    }

    @Test
    fun `export engine produces compact B&W PDF and valid DOCX archive plus session restore`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        PDFBoxResourceLoader.init(context)

        val workDir = File(context.filesDir, "scanner_pipeline_test_${System.currentTimeMillis()}").apply { mkdirs() }
        try {
            val rawFile = File(workDir, "raw_test.jpg")
            val bmp = Bitmap.createBitmap(800, 1100, Bitmap.Config.ARGB_8888).apply {
                val c = Canvas(this)
                c.drawColor(Color.WHITE)
                val p = Paint().apply { color = Color.BLACK; textSize = 36f }
                c.drawText("Invoice #1042 - Total 99.00", 80f, 160f, p)
            }
            FileOutputStream(rawFile).use { bmp.compress(Bitmap.CompressFormat.JPEG, 92, it) }
            bmp.recycle()

            val page = ScannedPage(
                rawFile = rawFile,
                quad = ScanQuad.FULL,
                aspectPreset = AspectPreset.A4,
                detectedObjectType = ScanObjectType.DOCUMENT,
                filterParams = ScanFilterParams(filterType = ScanFilterType.BW_DOCUMENT, enhanceEnabled = true, deskew = false),
                widthPx = 800,
                heightPx = 1100
            )

            // Session persistence round-trip
            ScannerSessionStorage.saveSnapshot(
                sessionDir = workDir,
                pages = listOf(page),
                selectedPageIndex = 0,
                scanCategoryMode = ScanCategoryMode.DOCUMENT,
                exportOptions = ScanExportOptions(fileName = "Paperly1", format = ScanExportFormat.PDF)
            )
            val restored = ScannerSessionStorage.loadSnapshot(workDir)
            assertNotNull("Expected saved session snapshot to restore", restored)
            assertEquals(1, restored!!.second.size)
            assertEquals(ScanCategoryMode.DOCUMENT, restored.first.scanCategoryMode)

            val engine = ScanExportEngine(PerspectiveTransformEngine(), DocumentFilterEngine(), OcrService())

            // Compact Standard B&W PDF export
            val pdfRes = engine.exportPages(
                pages = listOf(page),
                options = ScanExportOptions(
                    fileName = "PaperlyTestPdf",
                    format = ScanExportFormat.PDF,
                    pageSize = PdfPageSize.A4,
                    qualityPreset = ScanQualityPreset.STANDARD,
                    searchablePdf = false,
                    applyWatermark = false
                ),
                exportDir = workDir
            ) { _, _ -> }
            assertTrue(pdfRes.file.exists())
            assertTrue("Expected compact PDF < 250KB, was ${pdfRes.file.length()} bytes", pdfRes.file.length() in 500L..250_000L)

            // Valid DOCX Word export
            val docxRes = engine.exportPages(
                pages = listOf(page),
                options = ScanExportOptions(
                    fileName = "PaperlyTestDocx",
                    format = ScanExportFormat.DOCX,
                    qualityPreset = ScanQualityPreset.STANDARD,
                    applyWatermark = false
                ),
                exportDir = workDir
            ) { _, _ -> }
            assertTrue(docxRes.file.exists())
            ZipFile(docxRes.file).use { zip ->
                assertNotNull("DOCX must contain word/document.xml", zip.getEntry("word/document.xml"))
            }

            ScannerSessionStorage.clearSessionDir(workDir)
            assertFalse(File(workDir, "session.json").exists())
        } finally {
            workDir.deleteRecursively()
        }
    }
}
