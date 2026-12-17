package com.example.screenshot.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Build
import androidx.exifinterface.media.ExifInterface
import com.example.model.PdfPageSize
import com.example.model.RichBlock
import com.example.model.RichBlockType
import com.example.model.SpreadsheetSheet
import com.example.model.SpreadsheetWorkbook
import com.example.scanner.perspective.PerspectiveTransformEngine
import com.example.screenshot.model.ScreenshotExportFormat
import com.example.screenshot.model.ScreenshotExportOptions
import com.example.screenshot.model.ScreenshotPageState
import com.example.service.DocxService
import com.example.service.SpreadsheetService
import com.example.watermark.PaperlyWatermarkRenderer
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.coroutines.coroutineContext
import kotlin.math.min

data class ExportedScreenshotArtifact(
    val files: List<File>,
    val primaryFile: File,
    val suggestedFileName: String,
    val mimeType: String
)

class ScreenshotExportEngine(
    private val context: Context?,
    private val renderEngine: TextInpaintAndRenderEngine = TextInpaintAndRenderEngine(context),
    private val perspectiveEngine: PerspectiveTransformEngine = PerspectiveTransformEngine(),
    private val docxService: DocxService = DocxService(),
    private val spreadsheetService: SpreadsheetService = SpreadsheetService()
) {

    suspend fun exportPages(
        pages: List<ScreenshotPageState>,
        options: ScreenshotExportOptions,
        baseName: String,
        outputDir: File,
        onProgress: ((Float, String) -> Unit)? = null
    ): ExportedScreenshotArtifact = withContext(Dispatchers.IO) {
        require(pages.isNotEmpty()) { "Nothing to export." }
        outputDir.mkdirs()
        val safeBase = baseName.trim().ifBlank { "Dakhale1" }
            .replace(Regex("[^A-Za-z0-9._ ()-]"), "_")

        if (options.format == ScreenshotExportFormat.PDF) {
            onProgress?.invoke(0.1f, "Building PDF...")
            val pdfFile = File(outputDir, "$safeBase.pdf")
            val doc = PDDocument()
            try {
                pages.forEachIndexed { idx, page ->
                    coroutineContext.ensureActive()
                    onProgress?.invoke(
                        0.15f + (idx.toFloat() / pages.size) * 0.72f,
                        "Rendering page ${idx + 1} of ${pages.size}..."
                    )
                    val src = perspectiveEngine.loadOrientedBitmap(File(page.sourceFilePath), 0, 4096)
                    val rendered = try {
                        renderEngine.renderCompositeBitmap(src, page, maxLongSide = 4096)
                    } finally {
                        if (!src.isRecycled) src.recycle()
                    }
                    try {
                        val pageRect = resolvePdfPageRect(options.pdfPageSize, rendered.width, rendered.height)
                        val pdfPage = PDPage(pageRect)
                        doc.addPage(pdfPage)
                        val pdImg = LosslessFactory.createFromImage(doc, rendered)
                        PDPageContentStream(doc, pdfPage).use { cs ->
                            val pw = pageRect.width
                            val ph = pageRect.height
                            val scale = min(pw / rendered.width.coerceAtLeast(1), ph / rendered.height.coerceAtLeast(1))
                            val drawW = rendered.width * scale
                            val drawH = rendered.height * scale
                            val dx = (pw - drawW) * 0.5f
                            val dy = (ph - drawH) * 0.5f
                            cs.drawImage(pdImg, dx, dy, drawW, drawH)
                        }
                        if (options.applyWatermark) {
                            PaperlyWatermarkRenderer.drawOnPdfPage(doc, pdfPage)
                        }
                    } finally {
                        if (!rendered.isRecycled) rendered.recycle()
                    }
                }
                doc.documentInformation.creator = com.example.util.BrandConstants.APP_NAME
                doc.documentInformation.producer = com.example.util.BrandConstants.APP_NAME
                doc.save(pdfFile)
            } finally {
                runCatching { doc.close() }
            }
            onProgress?.invoke(1f, "Done")
            return@withContext ExportedScreenshotArtifact(
                files = listOf(pdfFile),
                primaryFile = pdfFile,
                suggestedFileName = "$safeBase.pdf",
                mimeType = ScreenshotExportFormat.PDF.mimeType
            )
        }

        val outFiles = mutableListOf<File>()
        pages.forEachIndexed { idx, page ->
            coroutineContext.ensureActive()
            onProgress?.invoke(
                0.15f + (idx.toFloat() / pages.size) * 0.8f,
                if (pages.size > 1) "Exporting screenshot ${idx + 1} of ${pages.size}..." else "Rendering full resolution..."
            )
            val suffix = if (pages.size == 1) "" else "_${idx + 1}"
            val outFile = File(outputDir, "$safeBase$suffix.${options.format.ext}")

            val src = perspectiveEngine.loadOrientedBitmap(File(page.sourceFilePath), 0, 4096)
            val rendered = try {
                renderEngine.renderCompositeBitmap(src, page, maxLongSide = 4096)
            } finally {
                if (!src.isRecycled) src.recycle()
            }
            val finalBmp = if (options.applyWatermark) {
                val mutable = rendered.copy(Bitmap.Config.ARGB_8888, true)
                if (!rendered.isRecycled) rendered.recycle()
                PaperlyWatermarkRenderer.drawOnAndroidCanvas(
                    canvas = Canvas(mutable),
                    canvasWidth = mutable.width.toFloat(),
                    canvasHeight = mutable.height.toFloat()
                )
                mutable
            } else {
                rendered
            }
            try {
                writeEncodedImage(finalBmp, options.format, options.jpgQuality, outFile)
                if (options.removeMetadata && (options.format == ScreenshotExportFormat.JPG || options.format == ScreenshotExportFormat.WEBP)) {
                    stripExifMetadata(outFile)
                }
                outFiles.add(outFile)
            } finally {
                if (!finalBmp.isRecycled) finalBmp.recycle()
            }
        }

        onProgress?.invoke(1f, "Done")
        ExportedScreenshotArtifact(
            files = outFiles,
            primaryFile = outFiles.first(),
            suggestedFileName = outFiles.first().name,
            mimeType = options.format.mimeType
        )
    }

    suspend fun exportExtractedTextFile(
        text: String,
        extension: String,
        baseName: String,
        outputDir: File
    ): File = withContext(Dispatchers.IO) {
        outputDir.mkdirs()
        val safeExt = extension.trim().lowercase().ifBlank { "txt" }
        val safeBase = baseName.trim().ifBlank { "Dakhale1" }
        val outFile = File(outputDir, "$safeBase.$safeExt")
        when (safeExt) {
            "md" -> {
                val md = buildString {
                    appendLine("# Extracted Text")
                    appendLine()
                    appendLine(text.trim())
                }
                outFile.writeText(md)
            }
            "docx" -> {
                val blocks = text.split(Regex("\\n\\s*\\n"))
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .ifEmpty { listOf(text) }
                    .map { para -> RichBlock(type = RichBlockType.PARAGRAPH, text = para) }
                docxService.writeDocx(blocks, outFile)
            }
            else -> outFile.writeText(text)
        }
        outFile
    }

    suspend fun exportTableFile(
        rows: List<List<String>>,
        extension: String,
        baseName: String,
        outputDir: File
    ): File = withContext(Dispatchers.IO) {
        outputDir.mkdirs()
        val safeExt = extension.trim().lowercase().ifBlank { "csv" }
        val safeBase = baseName.trim().ifBlank { "Dakhale1" }
        val outFile = File(outputDir, "$safeBase.$safeExt")
        if (safeExt == "xlsx") {
            val wb = SpreadsheetWorkbook(
                sheets = listOf(SpreadsheetSheet(name = "Extracted Table", rows = rows))
            )
            spreadsheetService.writeXlsx(wb, outFile)
        } else {
            outFile.writeText(formatAsCsv(rows))
        }
        outFile
    }

    fun formatAsCsv(rows: List<List<String>>): String {
        return rows.joinToString("\n") { row ->
            row.joinToString(",") { cell ->
                val escaped = cell.replace("\"", "\"\"")
                if (escaped.contains(',') || escaped.contains('"') || escaped.contains('\n')) {
                    "\"$escaped\""
                } else {
                    escaped
                }
            }
        }
    }

    fun stripExifMetadata(file: File) {
        runCatching {
            val exif = ExifInterface(file.absolutePath)
            val tagsToClear = listOf(
                ExifInterface.TAG_GPS_LATITUDE,
                ExifInterface.TAG_GPS_LATITUDE_REF,
                ExifInterface.TAG_GPS_LONGITUDE,
                ExifInterface.TAG_GPS_LONGITUDE_REF,
                ExifInterface.TAG_GPS_ALTITUDE,
                ExifInterface.TAG_GPS_ALTITUDE_REF,
                ExifInterface.TAG_GPS_TIMESTAMP,
                ExifInterface.TAG_GPS_DATESTAMP,
                ExifInterface.TAG_MAKE,
                ExifInterface.TAG_MODEL,
                ExifInterface.TAG_DATETIME,
                ExifInterface.TAG_DATETIME_ORIGINAL,
                ExifInterface.TAG_DATETIME_DIGITIZED,
                ExifInterface.TAG_USER_COMMENT,
                ExifInterface.TAG_IMAGE_DESCRIPTION,
                ExifInterface.TAG_SOFTWARE
            )
            for (tag in tagsToClear) {
                exif.setAttribute(tag, null)
            }
            exif.saveAttributes()
        }
    }

    private fun writeEncodedImage(
        bitmap: Bitmap,
        format: ScreenshotExportFormat,
        quality: Int,
        outFile: File
    ) {
        val q = quality.coerceIn(50, 100)
        val compressFmt = when (format) {
            ScreenshotExportFormat.PNG -> Bitmap.CompressFormat.PNG
            ScreenshotExportFormat.JPG -> Bitmap.CompressFormat.JPEG
            ScreenshotExportFormat.WEBP -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Bitmap.CompressFormat.WEBP_LOSSLESS
            } else {
                @Suppress("DEPRECATION")
                Bitmap.CompressFormat.WEBP
            }
            ScreenshotExportFormat.PDF -> Bitmap.CompressFormat.PNG
        }
        FileOutputStream(outFile).use { fos ->
            bitmap.compress(compressFmt, if (format == ScreenshotExportFormat.PNG) 100 else q, fos)
        }
    }

    private fun resolvePdfPageRect(size: PdfPageSize, imgW: Int, imgH: Int): PDRectangle {
        return when (size) {
            PdfPageSize.A4 -> if (imgW > imgH) {
                PDRectangle(PDRectangle.A4.height, PDRectangle.A4.width)
            } else {
                PDRectangle.A4
            }
            PdfPageSize.LETTER -> if (imgW > imgH) {
                PDRectangle(PDRectangle.LETTER.height, PDRectangle.LETTER.width)
            } else {
                PDRectangle.LETTER
            }
            PdfPageSize.FIT_IMAGE -> {
                val maxPt = 1100f
                val w = imgW.coerceAtLeast(1).toFloat()
                val h = imgH.coerceAtLeast(1).toFloat()
                val scale = if (w > maxPt) maxPt / w else 1f
                PDRectangle(w * scale, h * scale)
            }
        }
    }
}
