package com.example.scanner.export

import android.graphics.Bitmap
import com.example.model.BlockAlignment
import com.example.model.PdfPageSize
import com.example.model.RichBlock
import com.example.model.RichBlockType
import com.example.scanner.detection.DocumentEdgeDetector
import com.example.scanner.filters.DocumentFilterEngine
import com.example.scanner.model.ExportedScanResult
import com.example.scanner.model.ScanExportFormat
import com.example.scanner.model.ScanExportOptions
import com.example.scanner.model.ScanFilterType
import com.example.scanner.model.ScanQuad
import com.example.scanner.model.ScanQualityPreset
import com.example.scanner.model.ScannedPage
import com.example.scanner.perspective.PerspectiveTransformEngine
import com.example.service.DocxService
import com.example.service.FileNamingEngine
import com.example.service.OcrResult
import com.example.service.OcrService
import com.example.watermark.PaperlyWatermarkRenderer
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import com.tom_roush.pdfbox.pdmodel.graphics.state.RenderingMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.coroutines.coroutineContext
import kotlin.math.min
import kotlin.math.roundToInt

class ScanExportEngine(
    private val perspectiveEngine: PerspectiveTransformEngine,
    private val filterEngine: DocumentFilterEngine,
    private val ocrService: OcrService,
    private val docxService: DocxService = DocxService()
) {

    fun defaultScanTitle(now: Date = Date()): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd HH.mm", Locale.US)
        return "Scan ${fmt.format(now)}"
    }

    /**
     * Renders a full-resolution processed bitmap for a single ScannedPage:
     * EXIF/user rotate -> safe inset perspective warp -> optional flip/free-rotate ->
     * optional curved-page dewarp -> optional deskew -> Clean Scan filter pipeline.
     */
    suspend fun renderFullProcessedBitmap(
        page: ScannedPage,
        maxLongSide: Int = 3600,
        applySafeEdgeInset: Boolean = false
    ): Bitmap {
        val oriented = perspectiveEngine.loadOrientedBitmap(
            file = page.rawFile,
            userRotationDegrees = page.rotationDegrees,
            maxDimension = maxOf(4000, maxLongSide)
        )
        if (page.isUntouchedGoogleScan()) {
            return oriented
        }
        var warped: Bitmap? = null
        var xformed: Bitmap? = null
        var dewarped: Bitmap? = null
        var deskewed: Bitmap? = null
        var trimmed: Bitmap? = null
        try {
            warped = perspectiveEngine.warpPerspective(
                sourceBitmap = oriented,
                quad = page.quad,
                aspectPreset = page.aspectPreset,
                maxOutputLongSide = maxLongSide,
                applySafeEdgeInset = applySafeEdgeInset
            )
            if (!oriented.isRecycled) oriented.recycle()

            xformed = perspectiveEngine.applyFreeRotationAndFlip(
                bitmap = warped,
                freeRotateDegrees = page.filterParams.freeRotateDegrees,
                flipHorizontal = page.filterParams.flipHorizontal,
                flipVertical = page.filterParams.flipVertical
            )
            if (xformed !== warped && !warped.isRecycled) warped.recycle()

            dewarped = if (page.filterParams.dewarpCurved) {
                perspectiveEngine.dewarpCurvedPage(xformed).also { res ->
                    if (res !== xformed && !xformed.isRecycled) xformed.recycle()
                }
            } else {
                xformed
            }

            deskewed = if (page.filterParams.deskew) {
                perspectiveEngine.deskewSmallAngle(dewarped).also { res ->
                    if (res !== dewarped && !dewarped.isRecycled) dewarped.recycle()
                }
            } else {
                dewarped
            }

            trimmed = if (!page.userEditedCrop && page.quad != ScanQuad.FULL) {
                DocumentEdgeDetector.trimWarpedPageBorders(deskewed).also { res ->
                    if (res !== deskewed && !deskewed.isRecycled) deskewed.recycle()
                }
            } else {
                deskewed
            }

            val filtered = filterEngine.applyFilters(trimmed, page.filterParams)
            if (filtered !== trimmed && !trimmed.isRecycled) {
                trimmed.recycle()
            }
            return filtered
        } catch (t: Throwable) {
            if (!oriented.isRecycled) oriented.recycle()
            warped?.let { if (!it.isRecycled) it.recycle() }
            xformed?.let { if (!it.isRecycled) it.recycle() }
            dewarped?.let { if (!it.isRecycled) it.recycle() }
            deskewed?.let { if (!it.isRecycled) it.recycle() }
            trimmed?.let { if (!it.isRecycled) it.recycle() }
            throw t
        }
    }

    private data class RenderedPageBundle(
        val pngFile: File,
        val widthPx: Int,
        val heightPx: Int,
        val isBwDocument: Boolean,
        val ocrResult: OcrResult?
    )

    suspend fun exportPages(
        pages: List<ScannedPage>,
        options: ScanExportOptions,
        exportDir: File,
        onProgress: (stepText: String, fraction: Float) -> Unit
    ): ExportedScanResult = withContext(Dispatchers.IO) {
        if (pages.isEmpty()) throw IllegalStateException("No scanned pages to export.")
        if (!exportDir.exists()) exportDir.mkdirs()

        val safeBase = options.fileName.trim()
            .ifBlank { defaultScanTitle() }
            .replace(Regex("[\\\\/:*?\"<>|]"), "_")
            .removeSuffix(".pdf")
            .removeSuffix(".jpg")
            .removeSuffix(".png")
            .removeSuffix(".docx")
            .removeSuffix(".txt")
            .removeSuffix(".zip")

        val needOcr = options.format == ScanExportFormat.TXT ||
            options.format == ScanExportFormat.DOCX ||
            (options.format == ScanExportFormat.PDF && options.searchablePdf)

        val renderCap = options.qualityPreset.maxLongSidePx.coerceIn(1400, 4000)
        val bundles = mutableListOf<RenderedPageBundle>()

        try {
            pages.forEachIndexed { idx, page ->
                coroutineContext.ensureActive()
                onProgress("Enhancing page ${idx + 1} of ${pages.size}...", (idx + 0.3f) / (pages.size * 1.4f))
                val cachedFull = page.fullEnhancedFile?.takeIf {
                    it.exists() && maxOf(page.widthPx, page.heightPx) >= min(renderCap, 2400)
                }
                val fullBmp = if (cachedFull != null) {
                    perspectiveEngine.loadOrientedBitmap(cachedFull, 0, renderCap)
                } else {
                    renderFullProcessedBitmap(
                        page = page,
                        maxLongSide = renderCap,
                        applySafeEdgeInset = !page.userEditedCrop && page.quad != ScanQuad.FULL
                    )
                }
                try {
                    val ocrRes = if (needOcr) {
                        onProgress("Recognizing text ${idx + 1} of ${pages.size}...", (idx + 0.65f) / (pages.size * 1.4f))
                        runCatching { ocrService.recognizeBitmap(fullBmp, options.ocrLanguage) }.getOrNull()
                    } else null

                    // Save intermediate master lossless PNG so final JPEG/PDF encoding compresses at most once (zero EXIF)
                    val tmpImg = File(exportDir, "tmp_scan_full_${idx}.png")
                    FileOutputStream(tmpImg).use { fos ->
                        fullBmp.compress(Bitmap.CompressFormat.PNG, 100, fos)
                    }
                    bundles.add(
                        RenderedPageBundle(
                            pngFile = tmpImg,
                            widthPx = fullBmp.width,
                            heightPx = fullBmp.height,
                            isBwDocument = page.filterParams.filterType == ScanFilterType.BW_DOCUMENT,
                            ocrResult = ocrRes
                        )
                    )
                } finally {
                    if (!fullBmp.isRecycled) fullBmp.recycle()
                }
            }

            val ocrTexts = bundles.map { it.ocrResult?.fullText.orEmpty() }
            val effectiveQuality = when (options.qualityPreset) {
                ScanQualityPreset.STANDARD -> min(options.quality, 76)
                ScanQualityPreset.HIGH -> options.quality.coerceIn(50, 95)
                ScanQualityPreset.ORIGINAL -> options.quality.coerceAtLeast(94)
            }

            when (options.format) {
                ScanExportFormat.TXT -> {
                    val outTxt = File(exportDir, "$safeBase.txt")
                    val combined = buildString {
                        ocrTexts.forEachIndexed { idx, txt ->
                            if (pages.size > 1) appendLine("=== Page ${idx + 1} ===")
                            appendLine(txt.trim())
                            appendLine()
                        }
                    }.trim()
                    outTxt.writeText(combined.ifBlank { "(No text recognized in scanned pages)" })
                    onProgress("Done", 1f)
                    ExportedScanResult(
                        file = outTxt,
                        fileName = "$safeBase.txt",
                        mimeType = "text/plain",
                        format = ScanExportFormat.TXT,
                        ocrTextCombined = combined
                    )
                }

                ScanExportFormat.DOCX -> {
                    val outDocx = File(exportDir, "$safeBase.docx")
                    onProgress("Building Word document...", 0.88f)
                    val blocks = mutableListOf<RichBlock>()
                    bundles.forEachIndexed { idx, bundle ->
                        if (idx > 0) {
                            blocks.add(RichBlock(type = RichBlockType.HORIZONTAL_RULE))
                        }
                        if (pages.size > 1) {
                            blocks.add(
                                RichBlock(
                                    type = RichBlockType.HEADING_2,
                                    text = "Page ${idx + 1}",
                                    isBold = true,
                                    fontSizeSp = 15
                                )
                            )
                        }
                        val imgFileForDocx = File(exportDir, "tmp_docx_img_$idx.jpg")
                        val bmp = perspectiveEngine.loadOrientedBitmap(bundle.pngFile, 0, renderCap)
                        val mutable = if (bmp.isMutable) bmp else bmp.copy(Bitmap.Config.ARGB_8888, true)
                        try {
                            if (mutable !== bmp && !bmp.isRecycled) bmp.recycle()
                            if (options.applyWatermark) {
                                PaperlyWatermarkRenderer.drawOnAndroidCanvas(
                                    canvas = android.graphics.Canvas(mutable),
                                    canvasWidth = mutable.width.toFloat(),
                                    canvasHeight = mutable.height.toFloat()
                                )
                            }
                            FileOutputStream(imgFileForDocx).use { fos ->
                                mutable.compress(Bitmap.CompressFormat.JPEG, effectiveQuality.coerceIn(70, 96), fos)
                            }
                        } finally {
                            if (!bmp.isRecycled) bmp.recycle()
                            if (!mutable.isRecycled) mutable.recycle()
                        }
                        blocks.add(
                            RichBlock(
                                type = RichBlockType.IMAGE,
                                imagePath = imgFileForDocx.absolutePath,
                                imageWidthPercent = 94,
                                alignment = BlockAlignment.CENTER
                            )
                        )
                        val text = bundle.ocrResult?.fullText.orEmpty().trim()
                        if (text.isNotBlank()) {
                            text.split(Regex("\\n{2,}")).forEach { para ->
                                val cleanPara = para.trim()
                                if (cleanPara.isNotBlank()) {
                                    blocks.add(
                                        RichBlock(
                                            type = RichBlockType.PARAGRAPH,
                                            text = cleanPara,
                                            fontSizeSp = 12
                                        )
                                    )
                                }
                            }
                        }
                    }
                    try {
                        docxService.writeDocx(blocks, outDocx)
                    } finally {
                        for (idx in bundles.indices) {
                            File(exportDir, "tmp_docx_img_$idx.jpg").delete()
                        }
                    }
                    onProgress("Done", 1f)
                    ExportedScanResult(
                        file = outDocx,
                        fileName = "$safeBase.docx",
                        mimeType = "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                        format = ScanExportFormat.DOCX,
                        ocrTextCombined = ocrTexts.joinToString("\n\n")
                    )
                }

                ScanExportFormat.JPG, ScanExportFormat.PNG -> {
                    val isPng = options.format == ScanExportFormat.PNG
                    val ext = if (isPng) "png" else "jpg"
                    val compressFmt = if (isPng) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
                    val mime = if (isPng) "image/png" else "image/jpeg"

                    if (bundles.size == 1) {
                        val outImg = File(exportDir, "$safeBase.$ext")
                        val rawBmp = perspectiveEngine.loadOrientedBitmap(bundles.first().pngFile, 0, renderCap)
                        val mutableBmp = if (rawBmp.isMutable) rawBmp else rawBmp.copy(Bitmap.Config.ARGB_8888, true)
                        try {
                            if (mutableBmp !== rawBmp && !rawBmp.isRecycled) rawBmp.recycle()
                            if (options.applyWatermark) {
                                PaperlyWatermarkRenderer.drawOnAndroidCanvas(
                                    canvas = android.graphics.Canvas(mutableBmp),
                                    canvasWidth = mutableBmp.width.toFloat(),
                                    canvasHeight = mutableBmp.height.toFloat()
                                )
                            }
                            FileOutputStream(outImg).use { fos ->
                                mutableBmp.compress(compressFmt, effectiveQuality.coerceIn(30, 100), fos)
                            }
                        } finally {
                            if (!rawBmp.isRecycled) rawBmp.recycle()
                            if (!mutableBmp.isRecycled) mutableBmp.recycle()
                        }
                        onProgress("Done", 1f)
                        ExportedScanResult(
                            file = outImg,
                            fileName = "$safeBase.$ext",
                            mimeType = mime,
                            format = options.format,
                            ocrTextCombined = ocrTexts.joinToString("\n\n")
                        )
                    } else {
                        val outZip = File(exportDir, "$safeBase.zip")
                        ZipOutputStream(FileOutputStream(outZip)).use { zos ->
                            zos.setComment("Exported with Dakhale")
                            bundles.forEachIndexed { idx, bundle ->
                                coroutineContext.ensureActive()
                                onProgress("Packaging page ${idx + 1}...", 0.85f)
                                val rawBmp = perspectiveEngine.loadOrientedBitmap(bundle.pngFile, 0, renderCap)
                                val mutableBmp = if (rawBmp.isMutable) rawBmp else rawBmp.copy(Bitmap.Config.ARGB_8888, true)
                                try {
                                    if (mutableBmp !== rawBmp && !rawBmp.isRecycled) rawBmp.recycle()
                                    if (options.applyWatermark) {
                                        PaperlyWatermarkRenderer.drawOnAndroidCanvas(
                                            canvas = android.graphics.Canvas(mutableBmp),
                                            canvasWidth = mutableBmp.width.toFloat(),
                                            canvasHeight = mutableBmp.height.toFloat()
                                        )
                                    }
                                    zos.putNextEntry(ZipEntry(FileNamingEngine.childEntryName(safeBase, idx + 1, ext)))
                                    mutableBmp.compress(compressFmt, effectiveQuality.coerceIn(30, 100), zos)
                                    zos.closeEntry()
                                } finally {
                                    if (!rawBmp.isRecycled) rawBmp.recycle()
                                    if (!mutableBmp.isRecycled) mutableBmp.recycle()
                                }
                            }
                        }
                        onProgress("Done", 1f)
                        ExportedScanResult(
                            file = outZip,
                            fileName = "$safeBase.zip",
                            mimeType = "application/zip",
                            format = options.format,
                            ocrTextCombined = ocrTexts.joinToString("\n\n")
                        )
                    }
                }

                ScanExportFormat.PDF -> {
                    val outPdf = File(exportDir, "$safeBase.pdf")
                    val pdfMaxSide = if (options.qualityPreset == ScanQualityPreset.STANDARD &&
                        bundles.all { it.isBwDocument }
                    ) {
                        1750
                    } else {
                        renderCap
                    }

                    if (options.targetSizeKb > 0) {
                        val targetBytes = options.targetSizeKb.toLong() * 1024L
                        var quality = effectiveQuality.coerceIn(35, 92)
                        var maxSide = pdfMaxSide.coerceAtMost(2800)
                        for (pass in 0 until 4) {
                            coroutineContext.ensureActive()
                            onProgress("Building PDF (size pass ${pass + 1})...", 0.82f + pass * 0.04f)
                            buildPdfFromBundles(
                                bundles = bundles,
                                outPdf = outPdf,
                                options = options.copy(quality = quality),
                                maxEmbedLongSide = maxSide
                            )
                            if (outPdf.length() <= targetBytes) break
                            quality = (quality - 18).coerceAtLeast(28)
                            maxSide = (maxSide * 0.78f).roundToInt().coerceAtLeast(1100)
                        }
                    } else {
                        onProgress("Building PDF...", 0.9f)
                        buildPdfFromBundles(
                            bundles = bundles,
                            outPdf = outPdf,
                            options = options.copy(quality = effectiveQuality),
                            maxEmbedLongSide = pdfMaxSide
                        )
                    }
                    onProgress("Done", 1f)
                    ExportedScanResult(
                        file = outPdf,
                        fileName = "$safeBase.pdf",
                        mimeType = "application/pdf",
                        format = ScanExportFormat.PDF,
                        ocrTextCombined = ocrTexts.joinToString("\n\n")
                    )
                }
            }
        } finally {
            bundles.forEach { it.pngFile.delete() }
        }
    }

    private suspend fun buildPdfFromBundles(
        bundles: List<RenderedPageBundle>,
        outPdf: File,
        options: ScanExportOptions,
        maxEmbedLongSide: Int
    ) = withContext(Dispatchers.IO) {
        PDDocument().use { doc ->
            bundles.forEach { bundle ->
                coroutineContext.ensureActive()
                val bmp = perspectiveEngine.loadOrientedBitmap(bundle.pngFile, 0, maxEmbedLongSide)
                try {
                    val rect = when (options.pageSize) {
                        PdfPageSize.FIT_IMAGE -> PDRectangle(bmp.width.toFloat(), bmp.height.toFloat())
                        else -> {
                            if (bmp.width > bmp.height) {
                                PDRectangle(options.pageSize.heightPt, options.pageSize.widthPt)
                            } else {
                                PDRectangle(options.pageSize.widthPt, options.pageSize.heightPt)
                            }
                        }
                    }
                    val page = PDPage(rect)
                    doc.addPage(page)

                    val margin = if (options.pageSize == PdfPageSize.FIT_IMAGE) 0f else options.marginPt
                    val availW = (rect.width - margin * 2).coerceAtLeast(20f)
                    val availH = (rect.height - margin * 2).coerceAtLeast(20f)
                    val scale = min(availW / bmp.width, availH / bmp.height)
                    val drawW = bmp.width * scale
                    val drawH = bmp.height * scale
                    val drawX = (rect.width - drawW) / 2f
                    val drawY = (rect.height - drawH) / 2f

                    val pdImage = if (options.quality >= 98 && options.qualityPreset == ScanQualityPreset.ORIGINAL) {
                        LosslessFactory.createFromImage(doc, bmp)
                    } else {
                        val effectiveJpegQ = if (bundle.isBwDocument && options.qualityPreset == ScanQualityPreset.STANDARD) {
                            min(options.quality, 72)
                        } else {
                            options.quality
                        }.coerceIn(25, 96)
                        val jpegBytes = ByteArrayOutputStream().use { bos ->
                            bmp.compress(Bitmap.CompressFormat.JPEG, effectiveJpegQ, bos)
                            bos.toByteArray()
                        }
                        JPEGFactory.createFromByteArray(doc, jpegBytes)
                    }

                    val ocr = bundle.ocrResult
                    val origW = bundle.widthPx.coerceAtLeast(1).toFloat()
                    val origH = bundle.heightPx.coerceAtLeast(1).toFloat()

                    PDPageContentStream(doc, page).use { cs ->
                        cs.drawImage(pdImage, drawX, drawY, drawW, drawH)
                        if (ocr != null && ocr.lineBoxes.isNotEmpty()) {
                            cs.setRenderingMode(RenderingMode.NEITHER)
                            for (line in ocr.lineBoxes) {
                                val normX = (line.left.toFloat() / origW).coerceIn(0f, 1f)
                                val normBottom = (line.bottom.toFloat() / origH).coerceIn(0f, 1f)
                                val boxH = ((line.bottom - line.top).toFloat() / origH) * drawH
                                val fontPt = boxH.coerceIn(6f, 36f)
                                val pdfX = drawX + normX * drawW
                                val pdfY = drawY + drawH - normBottom * drawH
                                val cleanText = sanitizePdfText(line.text)
                                if (cleanText.isNotBlank()) {
                                    cs.beginText()
                                    cs.setFont(PDType1Font.HELVETICA, fontPt)
                                    cs.newLineAtOffset(pdfX, pdfY)
                                    cs.showText(cleanText)
                                    cs.endText()
                                }
                            }
                        }
                    }
                    if (options.applyWatermark) {
                        PaperlyWatermarkRenderer.drawOnPdfPage(doc, page)
                    }
                } finally {
                    if (!bmp.isRecycled) bmp.recycle()
                }
            }
            doc.documentInformation.creator = com.example.util.BrandConstants.APP_NAME
            doc.documentInformation.producer = com.example.util.BrandConstants.APP_NAME
            doc.save(outPdf)
        }
    }

    private fun sanitizePdfText(text: String): String {
        return text.map { ch ->
            if (ch.code in 32..126) ch else ' '
        }.joinToString("")
    }
}
