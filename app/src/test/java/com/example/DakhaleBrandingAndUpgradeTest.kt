package com.example

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import com.example.model.PptxSlide
import com.example.model.RichBlock
import com.example.model.SpreadsheetSheet
import com.example.model.SpreadsheetWorkbook
import com.example.model.ThemeMode
import com.example.service.ApkReleaseAsset
import com.example.service.DocxService
import com.example.service.FileNamingEngine
import com.example.service.PdfService
import com.example.service.PptxOoxmlWriter
import com.example.service.PptxService
import com.example.service.ReleaseChangelogCatalog
import com.example.service.SpreadsheetService
import com.example.service.UpdateCheckResult
import com.example.service.UpdateCheckerService
import com.example.service.UpdateManifest
import com.example.ui.components.PaperlySplashScreen
import com.example.ui.theme.PaperlyTheme
import com.example.util.BrandConstants
import com.example.watermark.PaperlyWatermarkRenderer
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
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
import org.robolectric.annotation.Config
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.ServerSocket
import java.util.zip.ZipFile
import kotlin.concurrent.thread

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DakhaleBrandingAndUpgradeTest {

    @get:Rule
    val composeRule = createComposeRule()

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun visibleStringsAndBuildConfigUseDakhaleWhileKeepingPackageId() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        assertEquals("Dakhale", BuildConfig.APP_NAME)
        assertEquals("com.princedevelopz.dakhale", BuildConfig.APPLICATION_ID)
        assertEquals("Dakhale", context.getString(R.string.app_name))
        assertEquals("Dakhale Quick Actions", context.getString(R.string.widget_paperly_name))
        assertEquals("Scan with Dakhale", context.getString(R.string.scan_with_paperly_alias))
        assertEquals("Edit in Dakhale", context.getString(R.string.edit_in_paperly_alias))
    }

    @Test
    fun fileNamingEngineContinuesCounterAcrossPaperlyAndDakhaleFiles() {
        val existing = (1..14).map { "Paperly$it.pdf" }
        val reserved = FileNamingEngine.buildReservedName(
            persistedCounter = 3,
            existingFileNames = existing,
            extension = "pdf"
        )
        assertEquals(15, reserved.number)
        assertEquals("Dakhale15", reserved.baseName)
        assertEquals("Dakhale15.pdf", reserved.fullFileName)

        // Existing Paperly# names remain valid and untouched when validated
        val keepExisting = FileNamingEngine.validateRenameWithClash(
            rawBaseInput = "Paperly4",
            extension = "pdf",
            existingNamesInFolder = existing,
            currentFullName = "Paperly4.pdf"
        )
        assertTrue(keepExisting.isValid)
        assertEquals("Paperly4", keepExisting.sanitized)
    }

    @Test
    fun watermarkTextAndCanvasAndPdfRenderUseDakhaleEmblem() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        PDFBoxResourceLoader.init(context)

        assertEquals("Made in Dakhale", BrandConstants.WATERMARK_TEXT)
        assertEquals("ದಾಖಲೆ", BrandConstants.APP_NAME_KANNADA)

        val bitmap = Bitmap.createBitmap(600, 800, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(bitmap)
            PaperlyWatermarkRenderer.drawOnAndroidCanvas(
                canvas = canvas,
                canvasWidth = 600f,
                canvasHeight = 800f
            )
        } finally {
            bitmap.recycle()
        }

        PDDocument().use { doc ->
            val page = PDPage(PDRectangle.A4)
            doc.addPage(page)
            PaperlyWatermarkRenderer.drawOnPdfPage(doc, page)
            assertFalse(page.contentStreams.hasNext().not())
        }
    }

    @Test
    fun exportedDocumentsStampDakhaleMetadataAndZipComments() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Application>()

        // 1. PDF metadata
        PDDocument().use { doc ->
            doc.addPage(PDPage(PDRectangle.A4))
            PdfService.stampDakhalePdfMetadata(doc)
            assertEquals("Dakhale", doc.documentInformation.creator)
            assertEquals("Dakhale", doc.documentInformation.producer)

            doc.documentInformation.creator = "CustomAuthor"
            PdfService.stampDakhalePdfMetadata(doc, overwriteExisting = false)
            assertEquals("CustomAuthor", doc.documentInformation.creator)

            PdfService.stampDakhalePdfMetadata(doc, overwriteExisting = true)
            assertEquals("Dakhale", doc.documentInformation.creator)
        }

        // 2. DOCX docProps/app.xml
        val docxFile = tempFolder.newFile("sample.docx")
        DocxService().writeDocx(
            blocks = listOf(RichBlock(text = "Hello Dakhale")),
            outputFile = docxFile
        )
        ZipFile(docxFile).use { zip ->
            val appXml = zip.getInputStream(zip.getEntry("docProps/app.xml"))
                .bufferedReader().use { it.readText() }
            assertTrue(appXml.contains("<Application>Dakhale</Application>"))
        }

        // 3. XLSX docProps/app.xml & comment author
        val xlsxFile = tempFolder.newFile("sample.xlsx")
        val sheet = SpreadsheetSheet(
            name = "Sheet1",
            rows = listOf(listOf("Item", "Value"), listOf("A", "1")),
            comments = mapOf(0L to "Checked")
        )
        SpreadsheetService().writeXlsx(
            workbook = SpreadsheetWorkbook(sheets = listOf(sheet)),
            outputFile = xlsxFile
        )
        ZipFile(xlsxFile).use { zip ->
            val appXml = zip.getInputStream(zip.getEntry("docProps/app.xml"))
                .bufferedReader().use { it.readText() }
            assertTrue(appXml.contains("<Application>Dakhale</Application>"))
            val commentsXml = zip.getInputStream(zip.getEntry("xl/comments1.xml"))
                .bufferedReader().use { it.readText() }
            assertTrue(commentsXml.contains("<author>Dakhale</author>"))
        }

        // 4. PPTX docProps/app.xml & comment author + ZIP export comment
        val pptxFile = tempFolder.newFile("sample.pptx")
        val presentation = PptxOoxmlWriter.createBlankPresentation()
        PptxOoxmlWriter.writePresentation(presentation, pptxFile)
        ZipFile(pptxFile).use { zip ->
            val appXml = zip.getInputStream(zip.getEntry("docProps/app.xml"))
                .bufferedReader().use { it.readText() }
            assertTrue(appXml.contains("<Application>Dakhale</Application>"))
        }

        val slidesZip = tempFolder.newFile("slides.zip")
        PptxService().exportSlidesAsZip(
            slides = listOf(PptxSlide(index = 1, title = "Slide 1", bodyLines = emptyList(), notes = "")),
            outputZip = slidesZip
        )
        ZipFile(slidesZip).use { zip ->
            assertEquals("Exported with Dakhale", zip.comment)
        }
    }

    @Test
    fun updaterFollowsRepoRenameRedirectsAndParsesDakhaleApkFromUpdateJson() {
        val server = ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"))
        val port = server.localPort
        val worker = thread(isDaemon = true) {
            repeat(2) {
                server.accept().use { socket ->
                    val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
                    val requestLine = reader.readLine().orEmpty()
                    while (true) {
                        val line = reader.readLine() ?: break
                        if (line.isEmpty()) break
                    }
                    val response = if (requestLine.contains("/uniqueprince02/Paperly/releases/latest")) {
                        "HTTP/1.1 301 Moved Permanently\r\n" +
                            "Location: http://127.0.0.1:$port/uniqueprince02/Dakhale/releases/latest\r\n" +
                            "Content-Length: 0\r\n\r\n"
                    } else {
                        "HTTP/1.1 302 Found\r\n" +
                            "Location: http://127.0.0.1:$port/uniqueprince02/Dakhale/releases/tag/v1.19.0\r\n" +
                            "Content-Length: 0\r\n\r\n"
                    }
                    socket.getOutputStream().write(response.toByteArray())
                    socket.getOutputStream().flush()
                }
            }
        }

        try {
            val resolved = UpdateCheckerService.resolveLatestReleaseWebTagFromUrl(
                "http://127.0.0.1:$port/uniqueprince02/Paperly/releases/latest"
            )
            assertNotNull(resolved)
            assertEquals("v1.19.0", resolved?.first)
            assertEquals(
                "http://127.0.0.1:$port/uniqueprince02/Dakhale/releases/tag/v1.19.0",
                resolved?.second
            )
        } finally {
            server.close()
            worker.join(2000)
        }

        val apkUrl = "https://github.com/uniqueprince02/Dakhale/releases/download/v1.19.0/dakhale-1.19.0-1050.apk"
        val rawJson = """
            {
              "tag_name": "v1.19.0",
              "name": "Dakhale v1.19.0",
              "draft": false,
              "prerelease": false,
              "html_url": "https://github.com/uniqueprince02/Dakhale/releases/tag/v1.19.0",
              "body": "Paperly is now Dakhale (ದಾಖಲೆ). Your files and settings are unchanged."
            }
        """.trimIndent()
        val manifest = UpdateManifest(
            versionName = "1.19.0",
            versionCode = 1050,
            apkUrl = apkUrl,
            sha256 = "abc123",
            notes = "Paperly is now Dakhale (ದಾಖಲೆ). Your files and settings are unchanged."
        )
        val result = UpdateCheckerService.evaluateStableReleaseFromRawJson(
            rawReleaseJson = rawJson,
            manifest = manifest,
            fallbackHtmlUrl = "https://github.com/uniqueprince02/Dakhale/releases",
            apkAsset = ApkReleaseAsset(
                fileName = "dakhale-1.19.0-1050.apk",
                downloadUrl = apkUrl,
                sizeBytes = 12_345_678L
            ),
            resolvedSha256 = "abc123",
            currentVersionName = "1.18.2",
            currentVersionCode = 18
        )
        assertTrue(result is UpdateCheckResult.Available)
        val available = result as UpdateCheckResult.Available
        assertEquals(apkUrl, available.apkDownloadUrl)
        assertEquals("dakhale-1.19.0-1050.apk", available.apkFileName)

        val entries = ReleaseChangelogCatalog.builtInEntries("1.19.0")
        assertTrue(entries.any { it.title == "Dakhale v1.19.0" })
        val v119 = entries.first { it.title == "Dakhale v1.19.0" }
        assertTrue(v119.highlights.any { it.startsWith("Added:") })
        assertTrue(v119.highlights.any { it.startsWith("Improved:") })
        assertTrue(v119.highlights.any { it.startsWith("Fixed:") })
        assertTrue(v119.highlights.none { it.contains("Paperly is now Dakhale") })
    }

    @Test
    fun splashScreenRendersDakhaleWordmarkKannadaSubtitleInLightAndDark() {
        var darkMode by androidx.compose.runtime.mutableStateOf(false)
        var fontScale by androidx.compose.runtime.mutableStateOf(1.0f)

        composeRule.setContent {
            val baseDensity = LocalDensity.current
            PaperlyTheme(
                themeMode = if (darkMode) ThemeMode.DARK else ThemeMode.LIGHT,
                dynamicColor = false
            ) {
                CompositionLocalProvider(
                    LocalDensity provides Density(baseDensity.density, fontScale)
                ) {
                    PaperlySplashScreen(
                        isAppReady = true,
                        isDark = darkMode,
                        reduceMotion = true,
                        onFinished = {}
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("splash_screen_container").assertIsDisplayed()
        composeRule.onNodeWithText("D").assertIsDisplayed()
        composeRule.onNodeWithText("akhale").assertIsDisplayed()
        composeRule.onNodeWithText(BrandConstants.APP_NAME_KANNADA).assertIsDisplayed()
        composeRule.onNodeWithText(BrandConstants.TAGLINE).assertIsDisplayed()

        // Switch to Dark mode + large font scale (1.5x)
        composeRule.runOnUiThread {
            darkMode = true
            fontScale = 1.5f
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("splash_screen_container").assertIsDisplayed()
        composeRule.onNodeWithText("D").assertIsDisplayed()
        composeRule.onNodeWithText("akhale").assertIsDisplayed()
        composeRule.onNodeWithText(BrandConstants.APP_NAME_KANNADA).assertIsDisplayed()
    }
}
