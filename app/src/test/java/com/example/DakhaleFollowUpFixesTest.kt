package com.example

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import android.os.Looper
import androidx.core.content.ContextCompat
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import com.example.scanner.export.ScanExportEngine
import com.example.scanner.filters.DocumentFilterEngine
import com.example.scanner.model.ScanFilterParams
import com.example.scanner.model.ScanFilterType
import com.example.scanner.model.ScanQuad
import com.example.scanner.model.ScannerSessionStorage
import com.example.scanner.model.ScannerStep
import com.example.scanner.perspective.PerspectiveTransformEngine
import com.example.scanner.ui.ScannerExportStepScreen
import com.example.scanner.viewmodel.ScannerUiState
import com.example.scanner.viewmodel.ScannerViewModel
import com.example.service.OcrService
import com.example.ui.theme.PaperlyTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DakhaleFollowUpFixesTest {

    @get:Rule
    val composeRule = createComposeRule()

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun uploadedDakhaleIconAndSplashDrawablesResolve() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val drawableIds = listOf(
            R.drawable.dakhale_icon_foreground,
            R.drawable.dakhale_icon_background,
            R.drawable.dakhale_icon_monochrome,
            R.drawable.dakhale_splash_icon,
            R.drawable.paperly_icon_padded,
            R.drawable.ic_launcher_foreground,
            R.drawable.ic_launcher_background,
            R.drawable.ic_launcher_monochrome,
            R.drawable.ic_widget_logo,
            R.mipmap.ic_launcher,
            R.mipmap.ic_launcher_round
        )
        drawableIds.forEach { resId ->
            val d = ContextCompat.getDrawable(context, resId)
            assertNotNull("Expected drawable resource $resId to resolve", d)
        }
    }

    @Test
    fun launcherIconForegroundStaysStrictlyWithinAdaptiveSafeZone() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val fg = requireNotNull(ContextCompat.getDrawable(context, R.drawable.ic_launcher_foreground))
        val size = 108
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        fg.setBounds(0, 0, size, size)
        fg.draw(canvas)

        var minX = size
        var maxX = -1
        var minY = size
        var maxY = -1
        for (y in 0 until size) {
            for (x in 0 until size) {
                val alpha = Color.alpha(bmp.getPixel(x, y))
                if (alpha > 8) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }
        bmp.recycle()

        // 66dp safe zone in 108dp canvas spans [21..87] on X and Y; maintain >= 21px margin all around
        assertTrue("Foreground non-transparent bounds [$minX..$maxX, $minY..$maxY] exceeded safe zone",
            minX >= 21 && maxX <= 86 && minY >= 21 && maxY <= 86)
    }

    @Test
    fun googleScanEngineBypassesAllCropStraightenAndEnhanceProcessing() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val scannerVm = ScannerViewModel(app)

        val srcW = 320
        val srcH = 440
        val rimColor = Color.rgb(30, 32, 36)
        val innerColor = Color.rgb(215, 198, 170)
        val pixels = IntArray(srcW * srcH) { idx ->
            val x = idx % srcW
            val y = idx / srcW
            if (x in 36 until (srcW - 36) && y in 44 until (srcH - 44)) innerColor else rimColor
        }
        val bmp = Bitmap.createBitmap(srcW, srcH, Bitmap.Config.ARGB_8888)
        bmp.setPixels(pixels, 0, srcW, 0, 0, srcW, srcH)

        val srcPng = tempFolder.newFile("google_scan_sample.png")
        FileOutputStream(srcPng).use { fos ->
            bmp.compress(Bitmap.CompressFormat.PNG, 100, fos)
        }
        bmp.recycle()

        scannerVm.importGoogleScannedPages(listOf(Uri.fromFile(srcPng)))

        val deadline = System.currentTimeMillis() + 5000L
        while ((scannerVm.state.value.pages.isEmpty() || scannerVm.state.value.isBusy) &&
            System.currentTimeMillis() < deadline
        ) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(20)
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()

        val state = scannerVm.state.value
        assertEquals(ScannerStep.EXPORT, state.step)
        assertEquals(1, state.pages.size)

        val page = state.pages.first()
        assertTrue(page.fromGoogleScanner)
        assertTrue(page.isUntouchedGoogleScan())
        assertEquals(ScanQuad.FULL, page.quad)
        assertEquals(ScanFilterType.ORIGINAL, page.filterParams.filterType)
        assertFalse(page.filterParams.enhanceEnabled)
        assertFalse(page.filterParams.deskew)
        assertFalse(page.filterParams.dewarpCurved)
        assertEquals(srcW, page.widthPx)
        assertEquals(srcH, page.heightPx)

        // Verify export pass-through preserves exact geometry & pixel values without cropping or enhancing
        val exportEngine = ScanExportEngine(
            perspectiveEngine = PerspectiveTransformEngine(),
            filterEngine = DocumentFilterEngine(),
            ocrService = OcrService()
        )
        val rendered = exportEngine.renderFullProcessedBitmap(page, maxLongSide = 2600, applySafeEdgeInset = true)
        try {
            assertEquals(srcW, rendered.width)
            assertEquals(srcH, rendered.height)
            // Corner pixel remains dark rim (uncropped), center pixel stays warm off-white (unenhanced)
            val cornerPixel = rendered.getPixel(4, 4)
            assertEquals(30, Color.red(cornerPixel))
            assertEquals(32, Color.green(cornerPixel))
            val centerPixel = rendered.getPixel(srcW / 2, srcH / 2)
            assertEquals(215, Color.red(centerPixel))
            assertEquals(198, Color.green(centerPixel))
        } finally {
            rendered.recycle()
        }

        // Verify session snapshot persistence round-trips fromGoogleScanner = true
        val snapDir = tempFolder.newFolder("snap_dir")
        ScannerSessionStorage.saveSnapshot(
            sessionDir = snapDir,
            pages = state.pages,
            selectedPageIndex = 0,
            scanCategoryMode = state.scanCategoryMode,
            exportOptions = state.exportOptions
        )
        val restored = ScannerSessionStorage.loadSnapshot(snapDir)
        assertNotNull(restored)
        assertTrue(restored!!.second.first().fromGoogleScanner)

        scannerVm.clearSession()
    }

    @Test
    fun googleScanExportScreenShowsUntouchedPageStripAndAddPagesWithoutDakhaleCamera() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val scannerVm = ScannerViewModel(app)

        val imgFile = File(tempFolder.root, "gpage.png")
        val bmp = Bitmap.createBitmap(120, 160, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(Color.WHITE)
        FileOutputStream(imgFile).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bmp.recycle()

        scannerVm.importGoogleScannedPages(listOf(Uri.fromFile(imgFile)))
        val deadline = System.currentTimeMillis() + 5000L
        while ((scannerVm.state.value.pages.isEmpty() || scannerVm.state.value.isBusy) &&
            System.currentTimeMillis() < deadline
        ) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(20)
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()

        val st: ScannerUiState = scannerVm.state.value
        composeRule.setContent {
            PaperlyTheme(dynamicColor = false) {
                ScannerExportStepScreen(
                    uiState = st,
                    scannerVm = scannerVm,
                    returnToImagesToPdf = false,
                    watermarkEnabled = false,
                    onToggleWatermark = {},
                    isGoogleScanSession = true,
                    onAddMorePages = {},
                    onSaveToDevice = { _, _, _ -> },
                    onShareFile = { _, _, _ -> },
                    onSendToPdfTool = { _, _, _ -> },
                    onSendToMergePdf = { _, _ -> },
                    onSendToImagesToPdf = {},
                    onBackToEnhance = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("google_scan_export_pages_card").assertIsDisplayed()
        composeRule.onNodeWithTag("google_export_add_pages_button").assertIsDisplayed()
        composeRule.onNodeWithText("Google Scanner Pages").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithTag("review_floating_recrop_button").fetchSemanticsNodes().isEmpty())

        scannerVm.clearSession()
    }
}
