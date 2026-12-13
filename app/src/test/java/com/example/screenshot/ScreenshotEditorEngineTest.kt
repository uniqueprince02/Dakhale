package com.example.screenshot

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.exifinterface.media.ExifInterface
import androidx.test.core.app.ApplicationProvider
import com.example.model.PdfPageSize
import com.example.screenshot.engine.MultiScriptOcrEngine
import com.example.screenshot.engine.ScreenshotExportEngine
import com.example.screenshot.engine.ScreenshotStitchEngine
import com.example.screenshot.engine.TextCleanupAction
import com.example.screenshot.engine.TextInpaintAndRenderEngine
import com.example.screenshot.model.AddedTextLayer
import com.example.screenshot.model.BlurRedactLayer
import com.example.screenshot.model.DetectedTextBlock
import com.example.screenshot.model.HighlightLayer
import com.example.screenshot.model.InpaintMode
import com.example.screenshot.model.NumberStepLayer
import com.example.screenshot.model.ReplacedTextLayer
import com.example.screenshot.model.ScreenshotExportFormat
import com.example.screenshot.model.ScreenshotExportOptions
import com.example.screenshot.model.ScreenshotPageState
import com.example.screenshot.model.ScreenshotRedactMode
import com.example.screenshot.model.ScreenshotTextAlign
import com.example.screenshot.model.SensitiveKind
import com.example.screenshot.model.ShapeLayer
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScreenshotEditorEngineTest {

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()
    private val renderEngine by lazy { TextInpaintAndRenderEngine(context) }
    private val ocrEngine by lazy { MultiScriptOcrEngine(renderEngine) }
    private val stitchEngine by lazy { ScreenshotStitchEngine() }
    private val exportEngine by lazy { ScreenshotExportEngine(context, renderEngine) }

    private fun makeBufferBitmap(w: Int, h: Int, filler: (x: Int, y: Int) -> Int): Bitmap {
        val pixels = IntArray(w * h)
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                pixels[row + x] = filler(x, y)
            }
        }
        return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
    }

    @Test
    fun inpainting_samples_solid_and_gradients_accurately_and_replaces_text_cleanly() {
        runBlocking {
        // 1. Solid light gray background with dark ink in center box [40..160, 40..80]
        val solidBmp = makeBufferBitmap(200, 120) { x, y ->
            val inInk = x in 55..145 && y in 52..68 && ((x + y) % 3 == 0)
            if (inInk) Color.rgb(20, 24, 28) else Color.rgb(244, 240, 236)
        }
        val solidAnalysis = renderEngine.analyzeBlockAppearance(solidBmp, 40f, 40f, 160f, 80f, "Hello")
        assertEquals(InpaintMode.SOLID, solidAnalysis.inpaintSample.mode)
        assertTrue(Color.red(solidAnalysis.estimatedTextColorArgb.toInt()) < 60)

        // 2. Vertical gradient background (blue -> pale)
        val vGradBmp = makeBufferBitmap(200, 160) { x, y ->
            val t = y / 159f
            val r = (40 + (220 - 40) * t).toInt()
            val g = (80 + (235 - 80) * t).toInt()
            val b = (200 + (250 - 200) * t).toInt()
            if (x in 60..140 && y in 55..95 && x % 4 == 0) Color.WHITE else Color.rgb(r, g, b)
        }
        val vAnalysis = renderEngine.analyzeBlockAppearance(vGradBmp, 45f, 35f, 155f, 115f, "Headline")
        assertEquals(InpaintMode.VERTICAL_GRADIENT, vAnalysis.inpaintSample.mode)
        assertTrue(Color.red(vAnalysis.estimatedTextColorArgb.toInt()) > 200)

        // Composite render of ReplacedTextLayer clears old ink in solidBmp
        val page = ScreenshotPageState(
            sourceWidthPx = solidBmp.width,
            sourceHeightPx = solidBmp.height,
            layers = listOf(
                ReplacedTextLayer(
                    blockId = "b1",
                    originalText = "Hello",
                    text = "",
                    xPx = 40f,
                    yPx = 40f,
                    widthPx = 120f,
                    heightPx = 40f,
                    inpaintSample = solidAnalysis.inpaintSample,
                    inpaintLeftPx = 40f,
                    inpaintTopPx = 40f,
                    inpaintRightPx = 160f,
                    inpaintBottomPx = 80f
                )
            )
        )
        val rendered = renderEngine.renderCompositeBitmap(solidBmp, page)
        val centerPixel = rendered.getPixel(100, 60)
        assertTrue("Center ink should be inpainted to background gray", Color.red(centerPixel) > 225)
        solidBmp.recycle()
        vGradBmp.recycle()
        rendered.recycle()
        }
    }

    @Test
    fun irreversible_blur_pixelate_and_black_redact_destroy_secret_signature() {
        runBlocking {
        val secretBmp = makeBufferBitmap(240, 120) { x, _ ->
            if ((x / 2) % 2 == 0) Color.rgb(250, 10, 10) else Color.rgb(10, 250, 10)
        }

        val modes = listOf(ScreenshotRedactMode.SOLID_BLACK, ScreenshotRedactMode.PIXELATE, ScreenshotRedactMode.BLUR)
        for (mode in modes) {
            val page = ScreenshotPageState(
                sourceWidthPx = 240,
                sourceHeightPx = 120,
                layers = listOf(
                    BlurRedactLayer(
                        mode = mode,
                        leftPx = 30f,
                        topPx = 20f,
                        rightPx = 210f,
                        bottomPx = 100f,
                        intensity = 0.9f
                    )
                )
            )
            val out = renderEngine.renderCompositeBitmap(secretBmp, page)
            var highContrastPairs = 0
            for (x in 50 until 190 step 2) {
                val p1 = out.getPixel(x, 60)
                val p2 = out.getPixel(x + 2, 60)
                if (abs(Color.red(p1) - Color.red(p2)) > 160) highContrastPairs++
            }
            assertEquals("Original 2px secret stripes must be destroyed under $mode", 0, highContrastPairs)
            out.recycle()
        }
        secretBmp.recycle()
        }
    }

    @Test
    fun reading_order_multicolumn_table_cleanup_and_find_replace() {
        val blocks = listOf(
            // Column 0
            DetectedTextBlock(id = "c0_1", originalText = "Left top", left = 20f, top = 50f, right = 180f, bottom = 80f),
            DetectedTextBlock(id = "c0_2", originalText = "Left second", left = 20f, top = 88f, right = 180f, bottom = 118f),
            // Column 1
            DetectedTextBlock(id = "c1_1", originalText = "Right top", left = 320f, top = 52f, right = 480f, bottom = 82f),
            DetectedTextBlock(id = "c1_2", originalText = "Right price $42", left = 320f, top = 88f, right = 480f, bottom = 118f)
        )
        val ordered = ocrEngine.orderBlocksAndAssignColumns(blocks)
        assertEquals(0, ordered.first { it.id == "c0_1" }.columnIndex)
        assertEquals(1, ordered.first { it.id == "c1_1" }.columnIndex)

        val paragraphs = ocrEngine.reconstructReadingOrder(ordered)
        assertTrue(paragraphs.size >= 2)
        assertEquals(0, paragraphs.first().columnIndex)

        val tables = ocrEngine.detectTables(ordered)
        assertEquals(1, tables.size)
        assertEquals(2, tables[0].size)
        assertEquals(listOf("Left top", "Right top"), tables[0][0])

        assertEquals(
            "Hello world again",
            ocrEngine.cleanExtractedText("Hello\nworld  again", TextCleanupAction.REMOVE_LINE_BREAKS)
        )
        assertEquals(
            "screenshot editor",
            ocrEngine.cleanExtractedText("screen-\nshot editor", TextCleanupAction.JOIN_HYPHENATED)
        )
        assertEquals(
            "Paperly Screenshot Tools",
            ocrEngine.cleanExtractedText("paperly SCREENSHOT tools", TextCleanupAction.TITLE_CASE)
        )

        val wholeMatches = ocrEngine.findMatchingBlockIds(ordered, "top", matchCase = false, wholeWord = true)
        assertEquals(2, wholeMatches.size)
        val replaced = ocrEngine.replaceTextInString("Price is $42 today", "$42", "$99", matchCase = true, wholeWord = false)
        assertEquals("Price is $99 today", replaced)
    }

    @Test
    fun sensitive_pii_detection_honors_luhn_and_finds_email_phone_upi_url_name() {
        val blocks = listOf(
            DetectedTextBlock(id = "b1", originalText = "Email: alice@example.com", left = 10f, top = 10f, right = 300f, bottom = 40f),
            DetectedTextBlock(id = "b2", originalText = "Pay via bob@okicici", left = 10f, top = 50f, right = 300f, bottom = 80f),
            DetectedTextBlock(id = "b3", originalText = "Call +1 415-555-0199", left = 10f, top = 90f, right = 300f, bottom = 120f),
            DetectedTextBlock(id = "b4", originalText = "Card 4532 0151 1283 0366", left = 10f, top = 130f, right = 300f, bottom = 160f),
            DetectedTextBlock(id = "b5", originalText = "FakeCard 4532 0151 1283 0367", left = 10f, top = 170f, right = 300f, bottom = 200f),
            DetectedTextBlock(id = "b6", originalText = "Visit https://paperly.example.org/docs", left = 10f, top = 210f, right = 360f, bottom = 240f),
            DetectedTextBlock(id = "b7", originalText = "Name: Jordan Patel", left = 10f, top = 250f, right = 300f, bottom = 280f)
        )
        val detected = ocrEngine.detectSensitiveMatches(blocks)
        val kinds = detected.map { it.kind }.toSet()
        assertTrue(SensitiveKind.EMAIL in kinds)
        assertTrue(SensitiveKind.UPI in kinds)
        assertTrue(SensitiveKind.PHONE in kinds)
        assertTrue(SensitiveKind.CARD in kinds)
        assertTrue(SensitiveKind.URL in kinds)
        assertTrue(SensitiveKind.NAME in kinds)
        assertFalse(detected.any { it.kind == SensitiveKind.CARD && it.blockId == "b5" })
    }

    @Test
    fun stitch_detects_scroll_seam_and_produces_seamless_combined_bitmap() {
        runBlocking {
        // Vertical 180x300 bitmaps sharing an exact 60px band at bottom of first == top of second
        val sharedBandColor = { x: Int, bandY: Int ->
            val stripe = ((x / 12) + (bandY / 6)) % 2
            if (stripe == 0) Color.rgb(30, 110, 210) else Color.rgb(245, 220, 140)
        }
        val first = makeBufferBitmap(180, 300) { x, y ->
            if (y >= 240) sharedBandColor(x, y - 240)
            else Color.rgb(250, 250, 250)
        }
        val second = makeBufferBitmap(180, 300) { x, y ->
            if (y < 60) sharedBandColor(x, y)
            else Color.rgb(235, 240, 245)
        }
        val overlap = stitchEngine.detectBestOverlap(first, second, vertical = true)
        assertTrue("Expected overlap >= 40px, got ${overlap.overlapPx}", overlap.overlapPx in 40..80)

        val stitched = stitchEngine.composeStitchedBitmap(
            bitmaps = listOf(first, second),
            seamOverlapsPx = listOf(overlap.overlapPx),
            vertical = true
        )
        assertEquals(600 - overlap.overlapPx, stitched.height)
        first.recycle()
        second.recycle()
        stitched.recycle()
        }
    }

    @Test
    fun export_formats_exif_strip_and_office_documents_succeed() {
        runBlocking {
        PDFBoxResourceLoader.init(context)
        val workDir = File(context.cacheDir, "test_shot_export_${System.currentTimeMillis()}").apply { mkdirs() }
        val srcFile = File(workDir, "src.jpg")
        val bmp = makeBufferBitmap(400, 700) { x, y -> Color.rgb((x % 255), (y % 255), 180) }
        FileOutputStream(srcFile).use { fos -> bmp.compress(Bitmap.CompressFormat.JPEG, 95, fos) }
        bmp.recycle()

        // Plant EXIF GPS + camera model on source JPEG
        ExifInterface(srcFile.absolutePath).apply {
            setAttribute(ExifInterface.TAG_MAKE, "TestCameraBrand")
            setAttribute(ExifInterface.TAG_GPS_LATITUDE, "37/1,46/1,0/1")
            saveAttributes()
        }

        val page = ScreenshotPageState(
            sourceDisplayName = "Shot1.jpg",
            sourceFilePath = srcFile.absolutePath,
            sourceWidthPx = 400,
            sourceHeightPx = 700,
            layers = listOf(AddedTextLayer(text = "Annotation", xPx = 20f, yPx = 20f, widthPx = 150f, heightPx = 50f))
        )

        // Export JPG w/ EXIF strip ON
        val jpgArtifact = exportEngine.exportPages(
            pages = listOf(page),
            options = ScreenshotExportOptions(format = ScreenshotExportFormat.JPG, removeMetadata = true, applyWatermark = false),
            baseName = "Paperly1",
            outputDir = workDir
        )
        assertTrue(jpgArtifact.primaryFile.exists())
        val exportedExif = ExifInterface(jpgArtifact.primaryFile.absolutePath)
        assertEquals(null, exportedExif.getAttribute(ExifInterface.TAG_MAKE))
        assertEquals(null, exportedExif.getAttribute(ExifInterface.TAG_GPS_LATITUDE))

        // Export multi-page PDF
        val pdfArtifact = exportEngine.exportPages(
            pages = listOf(page, page),
            options = ScreenshotExportOptions(format = ScreenshotExportFormat.PDF, pdfPageSize = PdfPageSize.A4, applyWatermark = false),
            baseName = "Paperly2",
            outputDir = workDir
        )
        PDDocument.load(pdfArtifact.primaryFile).use { doc ->
            assertEquals(2, doc.numberOfPages)
        }

        // Export TXT, MD, DOCX, CSV, XLSX
        val txt = exportEngine.exportExtractedTextFile("Hello\nWorld", "txt", "Ex1", workDir)
        val md = exportEngine.exportExtractedTextFile("Hello", "md", "Ex2", workDir)
        val docx = exportEngine.exportExtractedTextFile("Para one\n\nPara two", "docx", "Ex3", workDir)
        val csv = exportEngine.exportTableFile(listOf(listOf("Col1", "Col2"), listOf("A", "B")), "csv", "Tbl1", workDir)
        val xlsx = exportEngine.exportTableFile(listOf(listOf("Col1", "Col2"), listOf("A", "B")), "xlsx", "Tbl2", workDir)
        assertTrue(txt.exists() && txt.readText().contains("Hello"))
        assertTrue(md.exists() && md.readText().contains("# Extracted Text"))
        assertTrue(docx.exists() && docx.length() > 100L)
        assertTrue(csv.exists() && csv.readText().contains("Col1,Col2"))
        assertTrue(xlsx.exists() && xlsx.length() > 100L)
        workDir.deleteRecursively()
        }
    }

    @Test
    fun performance_4000px_tall_screenshot_renders_within_budget() {
        runBlocking {
        val tallBmp = makeBufferBitmap(1080, 4000) { _, y ->
            if (y % 20 < 10) Color.WHITE else Color.rgb(245, 245, 248)
        }
        val page = ScreenshotPageState(
            sourceWidthPx = 1080,
            sourceHeightPx = 4000,
            layers = listOf(
                HighlightLayer(leftPx = 40f, topPx = 100f, rightPx = 500f, bottomPx = 160f),
                ShapeLayer(leftPx = 60f, topPx = 400f, rightPx = 400f, bottomPx = 700f),
                NumberStepLayer(number = 1, centerXPx = 900f, centerYPx = 800f),
                AddedTextLayer(text = "Long screenshot header", xPx = 80f, yPx = 200f, widthPx = 400f, heightPx = 80f)
            )
        )
        val startMs = System.currentTimeMillis()
        val rendered = renderEngine.renderCompositeBitmap(tallBmp, page, maxLongSide = 4096)
        val elapsedMs = System.currentTimeMillis() - startMs
        assertEquals(4000, rendered.height)
        assertNotEquals(0, rendered.width)
        assertTrue("4000px render should finish quickly on CPU, took ${elapsedMs}ms", elapsedMs < 15_000L)
        tallBmp.recycle()
        rendered.recycle()
        }
    }
}
