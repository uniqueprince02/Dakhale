package com.example.service

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.example.viewmodel.PdfGlyphNormRect
import com.example.viewmodel.PdfRectNorm
import com.example.viewmodel.PdfTextBlockNorm
import com.example.viewmodel.PdfZoomMath
import com.example.model.AcroFormFieldItem
import com.example.model.BlockAlignment
import com.example.model.CompressionMode
import com.example.model.CropConfig
import com.example.model.HeaderFooterConfig
import com.example.model.MarkupKind
import com.example.model.OcrLanguage
import com.example.model.PdfAnnotation
import com.example.model.PdfCompressionReport
import com.example.model.PdfMetadataInfo
import com.example.model.PdfPageSize
import com.example.model.PdfSearchMatch
import com.example.model.RichBlock
import com.example.model.RichBlockType
import com.example.model.RichRun
import com.example.model.ShapeKind
import com.example.model.SpreadsheetSheet
import com.example.model.SpreadsheetWorkbook
import com.example.model.WatermarkConfig
import com.tom_roush.pdfbox.contentstream.operator.Operator
import com.tom_roush.pdfbox.cos.COSBase
import com.tom_roush.pdfbox.cos.COSNumber
import com.tom_roush.pdfbox.multipdf.PDFMergerUtility
import com.tom_roush.pdfbox.multipdf.Splitter
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import com.tom_roush.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState
import com.tom_roush.pdfbox.pdmodel.graphics.state.RenderingMode
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDCheckBox
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDTextField
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import com.tom_roush.pdfbox.util.Matrix
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.IdentityHashMap
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.coroutines.coroutineContext
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

class PdfPasswordRequiredException : Exception("This PDF is password-protected.")

class PdfService(private val ocrService: OcrService) {

    private val renderMutex = Mutex()

    suspend fun getPageCount(file: File): Int = withContext(Dispatchers.IO) {
        renderMutex.withLock {
            val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            try {
                PdfRenderer(pfd).use { renderer ->
                    renderer.pageCount
                }
            } catch (sec: SecurityException) {
                throw PdfPasswordRequiredException()
            } finally {
                pfd.close()
            }
        }
    }

    suspend fun getPageGeometries(file: File): List<com.example.viewmodel.PdfPageGeometry> =
        withContext(Dispatchers.IO) {
            try {
                PDDocument.load(file).use { doc ->
                    (0 until doc.numberOfPages).map { idx ->
                        val page = doc.getPage(idx)
                        val box = page.cropBox ?: page.mediaBox ?: PDRectangle.A4
                        com.example.viewmodel.PdfPageGeometry(
                            widthPt = box.width.coerceAtLeast(1f),
                            heightPt = box.height.coerceAtLeast(1f),
                            baseRotationDeg = page.rotation
                        )
                    }
                }
            } catch (e: InvalidPasswordException) {
                throw PdfPasswordRequiredException()
            }
        }

    suspend fun inspectSecurity(
        file: File,
        password: CharArray? = null,
        wipePassword: Boolean = false
    ): PdfSecurityInspection = withContext(Dispatchers.IO) {
        PdfSecurityEngine.inspectPdf(file, password, wipePassword)
    }

    suspend fun unlockPdf(
        encryptedFile: File,
        password: CharArray,
        outputFile: File,
        requireOwnerPermission: Boolean = false,
        wipePassword: Boolean = true
    ): PdfUnlockResult = withContext(Dispatchers.IO) {
        PdfSecurityEngine.unlockPdf(
            sourceFile = encryptedFile,
            password = password,
            outputFile = outputFile,
            requireOwnerPermission = requireOwnerPermission,
            wipePassword = wipePassword
        )
    }

    suspend fun unlockPdf(encryptedFile: File, password: String, outputFile: File): File =
        withContext(Dispatchers.IO) {
            val chars = password.toCharArray()
            val res = PdfSecurityEngine.unlockPdf(
                sourceFile = encryptedFile,
                password = chars,
                outputFile = outputFile,
                requireOwnerPermission = false,
                wipePassword = true
            )
            when (res.status) {
                PdfUnlockStatus.SUCCESS -> res.outputFile ?: outputFile
                PdfUnlockStatus.WRONG_PASSWORD,
                PdfUnlockStatus.NOT_OWNER_PASSWORD -> throw IllegalArgumentException(res.errorMessage ?: "Incorrect password")
                PdfUnlockStatus.CORRUPT_OR_UNSUPPORTED -> throw IllegalStateException(res.errorMessage ?: "Unable to unlock PDF.")
            }
        }

    suspend fun renderPageBitmap(
        file: File,
        pageIndex: Int,
        targetWidthPx: Int = 1080,
        darkReadingMode: Boolean = false
    ): Bitmap = withContext(Dispatchers.IO) {
        renderMutex.withLock {
            val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            try {
                PdfRenderer(pfd).use { renderer ->
                    if (pageIndex < 0 || pageIndex >= renderer.pageCount) {
                        throw IndexOutOfBoundsException("Page ${pageIndex + 1} out of range")
                    }
                    renderer.openPage(pageIndex).use { page ->
                        val aspect = page.height.toFloat() / page.width.toFloat().coerceAtLeast(1f)
                        val w = targetWidthPx.coerceIn(120, 2400)
                        val h = (w * aspect).roundToInt().coerceAtLeast(120)
                        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                        val canvas = Canvas(bmp)
                        canvas.drawColor(Color.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)

                        if (darkReadingMode) {
                            applyDarkReadingFilter(bmp, w, h)
                        } else {
                            bmp
                        }
                    }
                }
            } catch (sec: SecurityException) {
                throw PdfPasswordRequiredException()
            } finally {
                pfd.close()
            }
        }
    }

    suspend fun renderPageRegionTile(
        file: File,
        pageIndex: Int,
        fullPageWidthPx: Int,
        region: PdfRectNorm,
        darkReadingMode: Boolean = false,
        maxTileDimPx: Int = 2048
    ): Bitmap = withContext(Dispatchers.IO) {
        coroutineContext.ensureActive()
        renderMutex.withLock {
            coroutineContext.ensureActive()
            val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            try {
                PdfRenderer(pfd).use { renderer ->
                    if (pageIndex < 0 || pageIndex >= renderer.pageCount) {
                        throw IndexOutOfBoundsException("Page ${pageIndex + 1} out of range")
                    }
                    renderer.openPage(pageIndex).use { page ->
                        coroutineContext.ensureActive()
                        val aspect = page.height.toFloat() / page.width.toFloat().coerceAtLeast(1f)
                        val fullW = fullPageWidthPx.coerceIn(256, 8192)
                        val fullH = (fullW * aspect).roundToInt().coerceAtLeast(120)

                        val cropL = (region.left.coerceIn(0f, 1f) * fullW)
                        val cropT = (region.top.coerceIn(0f, 1f) * fullH)
                        val cropR = (region.right.coerceIn(0f, 1f) * fullW)
                        val cropB = (region.bottom.coerceIn(0f, 1f) * fullH)

                        val rawTileW = (cropR - cropL).roundToInt().coerceAtLeast(32)
                        val rawTileH = (cropB - cropT).roundToInt().coerceAtLeast(32)
                        val downscale = minOf(
                            1f,
                            maxTileDimPx.toFloat() / maxOf(rawTileW, rawTileH).toFloat()
                        )
                        val tileW = (rawTileW * downscale).roundToInt().coerceIn(32, maxTileDimPx)
                        val tileH = (rawTileH * downscale).roundToInt().coerceIn(32, maxTileDimPx)

                        val bmp = Bitmap.createBitmap(tileW, tileH, Bitmap.Config.ARGB_8888)
                        val canvas = Canvas(bmp)
                        canvas.drawColor(Color.WHITE)

                        val sx = (fullW * downscale) / page.width.toFloat().coerceAtLeast(1f)
                        val sy = (fullH * downscale) / page.height.toFloat().coerceAtLeast(1f)
                        val matrix = android.graphics.Matrix().apply {
                            setScale(sx, sy)
                            postTranslate(-cropL * downscale, -cropT * downscale)
                        }
                        page.render(
                            bmp,
                            Rect(0, 0, tileW, tileH),
                            matrix,
                            PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY
                        )

                        if (darkReadingMode) {
                            applyDarkReadingFilter(bmp, tileW, tileH)
                        } else {
                            bmp
                        }
                    }
                }
            } catch (sec: SecurityException) {
                throw PdfPasswordRequiredException()
            } finally {
                pfd.close()
            }
        }
    }

    private fun applyDarkReadingFilter(bmp: Bitmap, w: Int, h: Int): Bitmap {
        val inverted = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val invCanvas = Canvas(inverted)
        val matrix = ColorMatrix(
            floatArrayOf(
                -0.9f, 0f, 0f, 0f, 240f,
                0f, -0.9f, 0f, 0f, 235f,
                0f, 0f, -0.9f, 0f, 230f,
                0f, 0f, 0f, 1f, 0f
            )
        )
        val paint = Paint().apply { colorFilter = ColorMatrixColorFilter(matrix) }
        invCanvas.drawBitmap(bmp, 0f, 0f, paint)
        bmp.recycle()
        return inverted
    }

    suspend fun extractPageTextBlocks(
        file: File,
        pageIndex: Int
    ): List<PdfTextBlockNorm> = withContext(Dispatchers.IO) {
        runCatching {
            PDDocument.load(file).use { doc ->
                if (pageIndex !in 0 until doc.numberOfPages) return@use emptyList()
                coroutineContext.ensureActive()
                val glyphs = mutableListOf<PdfGlyphNormRect>()
                val pageNumOneBased = pageIndex + 1
                val stripper = object : PDFTextStripper() {
                    override fun processTextPosition(text: TextPosition) {
                        val unicode = text.unicode
                        if (!unicode.isNullOrBlank()) {
                            val pageW = text.pageWidth.coerceAtLeast(1f)
                            val pageH = text.pageHeight.coerceAtLeast(1f)
                            val glyphH = text.heightDir.takeIf { it > 0f } ?: text.fontSizeInPt.takeIf { it > 0f } ?: 10f
                            val left = (text.xDirAdj / pageW).coerceIn(0f, 1f)
                            val right = ((text.xDirAdj + text.widthDirAdj.coerceAtLeast(1f)) / pageW).coerceIn(0f, 1f)
                            val top = ((text.yDirAdj - glyphH) / pageH).coerceIn(0f, 1f)
                            val bottom = ((text.yDirAdj + glyphH * 0.2f) / pageH).coerceIn(0f, 1f)
                            val spaceW = ((text.widthOfSpace.takeIf { it > 0f } ?: 4f) / pageW).coerceIn(0.002f, 0.04f)
                            if (right > left && bottom > top) {
                                glyphs.add(
                                    PdfGlyphNormRect(
                                        left = left,
                                        top = top,
                                        right = right,
                                        bottom = bottom,
                                        spaceWidthNorm = spaceW
                                    )
                                )
                            }
                        }
                        super.processTextPosition(text)
                    }

                    override fun writeString(text: String?, textPositions: MutableList<TextPosition>?) {
                        // Captured directly in processTextPosition
                    }
                }.apply {
                    sortByPosition = true
                    startPage = pageNumOneBased
                    endPage = pageNumOneBased
                }
                stripper.getText(doc)
                PdfZoomMath.groupGlyphRectsToTextBlocks(glyphs)
            }
        }.getOrDefault(emptyList())
    }

    suspend fun extractTextPerPage(
        file: File,
        onProgress: (page: Int, total: Int) -> Unit = { _, _ -> }
    ): List<String> = withContext(Dispatchers.IO) {
        PDDocument.load(file).use { doc ->
            val total = doc.numberOfPages
            val stripper = PDFTextStripper()
            val pages = mutableListOf<String>()
            for (i in 1..total) {
                coroutineContext.ensureActive()
                onProgress(i, total)
                stripper.startPage = i
                stripper.endPage = i
                pages.add(stripper.getText(doc).trim())
            }
            pages
        }
    }

    fun searchPages(pagesText: List<String>, query: String): List<PdfSearchMatch> {
        if (query.isBlank()) return emptyList()
        val matches = mutableListOf<PdfSearchMatch>()
        pagesText.forEachIndexed { idx, text ->
            val count = Regex(Regex.escape(query), RegexOption.IGNORE_CASE).findAll(text).count()
            if (count > 0) {
                val firstIdx = text.indexOf(query, ignoreCase = true)
                val start = (firstIdx - 32).coerceAtLeast(0)
                val end = (firstIdx + query.length + 48).coerceAtMost(text.length)
                val snippet = text.substring(start, end).replace('\n', ' ').trim()
                matches.add(PdfSearchMatch(idx, snippet, count))
            }
        }
        return matches
    }

    suspend fun applyPageOperations(
        sourceFile: File,
        outputFile: File,
        pageOrderIndices: List<Int>,
        rotations: Map<Int, Int>,
        insertBlankAfterIndex: Int? = null
    ): File = withContext(Dispatchers.IO) {
        PDDocument.load(sourceFile).use { srcDoc ->
            PDDocument().use { dstDoc ->
                for (origIdx in pageOrderIndices) {
                    coroutineContext.ensureActive()
                    if (origIdx in 0 until srcDoc.numberOfPages) {
                        val imported = dstDoc.importPage(srcDoc.getPage(origIdx))
                        val extraRot = rotations[origIdx] ?: 0
                        if (extraRot != 0) {
                            imported.rotation = (imported.rotation + extraRot) % 360
                        }
                        if (insertBlankAfterIndex == origIdx) {
                            dstDoc.addPage(PDPage(PDRectangle.A4))
                        }
                    }
                }
                if (dstDoc.numberOfPages == 0) {
                    dstDoc.addPage(PDPage(PDRectangle.A4))
                }
                stampDakhalePdfMetadata(dstDoc)
                dstDoc.save(outputFile)
            }
        }
        outputFile
    }

    suspend fun extractSelectedPages(
        sourceFile: File,
        selectedIndices: List<Int>,
        outputFile: File
    ): File = withContext(Dispatchers.IO) {
        PDDocument.load(sourceFile).use { srcDoc ->
            PDDocument().use { dstDoc ->
                selectedIndices.sorted().forEach { idx ->
                    if (idx in 0 until srcDoc.numberOfPages) {
                        dstDoc.importPage(srcDoc.getPage(idx))
                    }
                }
                dstDoc.save(outputFile)
            }
        }
        outputFile
    }

    suspend fun splitPdfToZip(
        sourceFile: File,
        everyNPages: Int,
        rangeSpec: String?,
        outputZip: File,
        entryBaseName: String = "Dakhale"
    ): File = withContext(Dispatchers.IO) {
        PDDocument.load(sourceFile).use { srcDoc ->
            val total = srcDoc.numberOfPages
            ZipOutputStream(FileOutputStream(outputZip)).use { zos ->
                zos.setComment("Exported with Dakhale")
                if (!rangeSpec.isNullOrBlank()) {
                    val indices = parsePageRanges(rangeSpec, total)
                    val partDoc = PDDocument()
                    indices.forEach { idx -> partDoc.importPage(srcDoc.getPage(idx)) }
                    val tmp = File.createTempFile("split_range_", ".pdf")
                    try {
                        stampDakhalePdfMetadata(partDoc)
                        partDoc.save(tmp)
                        partDoc.close()
                        zos.putNextEntry(ZipEntry(FileNamingEngine.childEntryName(entryBaseName, 1, "pdf")))
                        tmp.inputStream().use { it.copyTo(zos) }
                        zos.closeEntry()
                    } finally {
                        tmp.delete()
                    }
                } else {
                    val splitter = Splitter().apply { setSplitAtPage(everyNPages.coerceAtLeast(1)) }
                    val parts = splitter.split(srcDoc)
                    parts.forEachIndexed { idx, partDoc ->
                        coroutineContext.ensureActive()
                        val tmp = File.createTempFile("split_part_", ".pdf")
                        try {
                            stampDakhalePdfMetadata(partDoc)
                            partDoc.save(tmp)
                            partDoc.close()
                            zos.putNextEntry(ZipEntry(FileNamingEngine.childEntryName(entryBaseName, idx + 1, "pdf")))
                            tmp.inputStream().use { it.copyTo(zos) }
                            zos.closeEntry()
                        } finally {
                            tmp.delete()
                        }
                    }
                }
            }
        }
        outputZip
    }

    fun parsePageRanges(spec: String, totalPages: Int): List<Int> {
        val result = linkedSetOf<Int>()
        for (part in spec.split(",")) {
            val trimmed = part.trim()
            if ("-" in trimmed) {
                val bounds = trimmed.split("-")
                val start = bounds.getOrNull(0)?.trim()?.toIntOrNull()?.coerceIn(1, totalPages)
                val end = bounds.getOrNull(1)?.trim()?.toIntOrNull()?.coerceIn(1, totalPages)
                if (start != null && end != null) {
                    val lo = minOf(start, end)
                    val hi = maxOf(start, end)
                    for (p in lo..hi) result.add(p - 1)
                }
            } else {
                val single = trimmed.toIntOrNull()?.coerceIn(1, totalPages)
                if (single != null) result.add(single - 1)
            }
        }
        return result.toList()
    }

    suspend fun mergePdfs(files: List<File>, outputFile: File): File = withContext(Dispatchers.IO) {
        val merger = PDFMergerUtility()
        merger.destinationFileName = outputFile.absolutePath
        files.forEach { file ->
            coroutineContext.ensureActive()
            merger.addSource(file)
        }
        merger.mergeDocuments(null)
        outputFile
    }

    suspend fun bakeEditsAndSave(
        sourceFile: File,
        outputFile: File,
        annotations: List<PdfAnnotation>,
        watermark: WatermarkConfig?,
        headerFooter: HeaderFooterConfig?,
        cropConfig: CropConfig?
    ): File = withContext(Dispatchers.IO) {
        PDDocument.load(sourceFile).use { doc ->
            val totalPages = doc.numberOfPages
            for (pageIdx in 0 until totalPages) {
                coroutineContext.ensureActive()
                val page = doc.getPage(pageIdx)
                val box = page.cropBox ?: page.mediaBox
                val pageW = box.width
                val pageH = box.height

                // Crop if requested
                if (cropConfig != null && (cropConfig.leftPercent > 0f || cropConfig.rightPercent > 0f || cropConfig.topPercent > 0f || cropConfig.bottomPercent > 0f)) {
                    val l = box.lowerLeftX + pageW * (cropConfig.leftPercent / 100f)
                    val b = box.lowerLeftY + pageH * (cropConfig.bottomPercent / 100f)
                    val r = box.upperRightX - pageW * (cropConfig.rightPercent / 100f)
                    val t = box.upperRightY - pageH * (cropConfig.topPercent / 100f)
                    if (r > l + 20f && t > b + 20f) {
                        page.cropBox = PDRectangle(l, b, r - l, t - b)
                    }
                }

                val pageAnns = annotations.filter { it.pageIndex == pageIdx }
                val hasWatermark = watermark != null && watermark.text.isNotBlank()
                val hasHF = headerFooter != null && (headerFooter.headerText.isNotBlank() || headerFooter.footerText.isNotBlank() || headerFooter.includePageNumbers)

                if (pageAnns.isNotEmpty() || hasWatermark || hasHF) {
                    PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
                        // Annotations
                        for (ann in pageAnns) {
                            when (ann) {
                                is PdfAnnotation.MarkupRect -> {
                                    val x = box.lowerLeftX + ann.normLeft * pageW
                                    val w = (ann.normRight - ann.normLeft) * pageW
                                    val yTop = box.upperRightY - ann.normTop * pageH
                                    val yBot = box.upperRightY - ann.normBottom * pageH
                                    val h = (yTop - yBot).coerceAtLeast(2f)

                                    val r = Color.red(ann.colorArgb)
                                    val g = Color.green(ann.colorArgb)
                                    val b = Color.blue(ann.colorArgb)
                                    val alpha = ann.opacity.coerceIn(0.1f, 1f)

                                    when (ann.kind) {
                                        MarkupKind.HIGHLIGHT -> {
                                            val gs = PDExtendedGraphicsState().apply {
                                                nonStrokingAlphaConstant = minOf(0.45f, alpha)
                                            }
                                            cs.saveGraphicsState()
                                            cs.setGraphicsStateParameters(gs)
                                            cs.setNonStrokingColor(r, g, b)
                                            cs.addRect(x, yBot, w, h)
                                            cs.fill()
                                            cs.restoreGraphicsState()
                                        }
                                        MarkupKind.WHITEOUT -> {
                                            val gs = PDExtendedGraphicsState().apply { nonStrokingAlphaConstant = alpha }
                                            cs.saveGraphicsState()
                                            cs.setGraphicsStateParameters(gs)
                                            cs.setNonStrokingColor(255, 255, 255)
                                            cs.addRect(x, yBot, w, h)
                                            cs.fill()
                                            cs.restoreGraphicsState()
                                        }
                                        MarkupKind.UNDERLINE -> {
                                            val gs = PDExtendedGraphicsState().apply { strokingAlphaConstant = alpha }
                                            cs.saveGraphicsState()
                                            cs.setGraphicsStateParameters(gs)
                                            cs.setStrokingColor(r, g, b)
                                            cs.setLineWidth(ann.strokeWidthPt.coerceIn(1f, 12f))
                                            cs.moveTo(x, yBot)
                                            cs.lineTo(x + w, yBot)
                                            cs.stroke()
                                            cs.restoreGraphicsState()
                                        }
                                        MarkupKind.STRIKE -> {
                                            val gs = PDExtendedGraphicsState().apply { strokingAlphaConstant = alpha }
                                            cs.saveGraphicsState()
                                            cs.setGraphicsStateParameters(gs)
                                            cs.setStrokingColor(r, g, b)
                                            cs.setLineWidth(ann.strokeWidthPt.coerceIn(1f, 12f))
                                            val midY = yBot + h / 2f
                                            cs.moveTo(x, midY)
                                            cs.lineTo(x + w, midY)
                                            cs.stroke()
                                            cs.restoreGraphicsState()
                                        }
                                    }
                                }
                                is PdfAnnotation.TextBox -> {
                                    val x = box.lowerLeftX + ann.normX * pageW
                                    val y = box.upperRightY - ann.normY * pageH
                                    val font = when {
                                        ann.isBold && ann.isItalic -> PDType1Font.HELVETICA_BOLD_OBLIQUE
                                        ann.isBold -> PDType1Font.HELVETICA_BOLD
                                        ann.isItalic -> PDType1Font.HELVETICA_OBLIQUE
                                        else -> PDType1Font.HELVETICA
                                    }
                                    val gs = PDExtendedGraphicsState().apply {
                                        nonStrokingAlphaConstant = ann.opacity.coerceIn(0.1f, 1f)
                                    }
                                    cs.saveGraphicsState()
                                    cs.setGraphicsStateParameters(gs)
                                    cs.beginText()
                                    cs.setFont(font, ann.fontSizePt)
                                    cs.setNonStrokingColor(Color.red(ann.colorArgb), Color.green(ann.colorArgb), Color.blue(ann.colorArgb))
                                    if (ann.rotationDeg != 0f) {
                                        cs.setTextMatrix(Matrix.getRotateInstance(Math.toRadians(-ann.rotationDeg.toDouble()), x, y))
                                    } else {
                                        cs.newLineAtOffset(x, y)
                                    }
                                    cs.showText(sanitizePdfText(ann.text))
                                    cs.endText()
                                    cs.restoreGraphicsState()
                                }
                                is PdfAnnotation.FreehandPath -> {
                                    if (ann.points.size >= 2) {
                                        val gs = PDExtendedGraphicsState().apply {
                                            strokingAlphaConstant = ann.opacity.coerceIn(0.1f, 1f)
                                        }
                                        cs.saveGraphicsState()
                                        cs.setGraphicsStateParameters(gs)
                                        cs.setStrokingColor(Color.red(ann.colorArgb), Color.green(ann.colorArgb), Color.blue(ann.colorArgb))
                                        cs.setLineWidth(ann.strokeWidthPt.coerceIn(1f, 16f))
                                        val first = ann.points.first()
                                        cs.moveTo(box.lowerLeftX + first.first * pageW, box.upperRightY - first.second * pageH)
                                        for (pt in ann.points.drop(1)) {
                                            cs.lineTo(box.lowerLeftX + pt.first * pageW, box.upperRightY - pt.second * pageH)
                                        }
                                        cs.stroke()
                                        cs.restoreGraphicsState()
                                    }
                                }
                                is PdfAnnotation.Shape -> {
                                    val x1 = box.lowerLeftX + ann.normStartX * pageW
                                    val y1 = box.upperRightY - ann.normStartY * pageH
                                    val x2 = box.lowerLeftX + ann.normEndX * pageW
                                    val y2 = box.upperRightY - ann.normEndY * pageH
                                    val gs = PDExtendedGraphicsState().apply {
                                        strokingAlphaConstant = ann.opacity.coerceIn(0.1f, 1f)
                                    }
                                    cs.saveGraphicsState()
                                    cs.setGraphicsStateParameters(gs)
                                    cs.setStrokingColor(Color.red(ann.colorArgb), Color.green(ann.colorArgb), Color.blue(ann.colorArgb))
                                    cs.setLineWidth(ann.strokeWidthPt.coerceIn(1f, 16f))
                                    when (ann.kind) {
                                        ShapeKind.RECTANGLE -> {
                                            cs.addRect(minOf(x1, x2), minOf(y1, y2), kotlin.math.abs(x2 - x1), kotlin.math.abs(y2 - y1))
                                            cs.stroke()
                                        }
                                        ShapeKind.LINE -> {
                                            cs.moveTo(x1, y1)
                                            cs.lineTo(x2, y2)
                                            cs.stroke()
                                        }
                                        ShapeKind.ARROW -> {
                                            cs.moveTo(x1, y1)
                                            cs.lineTo(x2, y2)
                                            val angle = atan2((y2 - y1).toDouble(), (x2 - x1).toDouble())
                                            val headLen = 12.0
                                            val a1 = angle - Math.PI / 6
                                            val a2 = angle + Math.PI / 6
                                            cs.moveTo(x2, y2)
                                            cs.lineTo((x2 - headLen * cos(a1)).toFloat(), (y2 - headLen * sin(a1)).toFloat())
                                            cs.moveTo(x2, y2)
                                            cs.lineTo((x2 - headLen * cos(a2)).toFloat(), (y2 - headLen * sin(a2)).toFloat())
                                            cs.stroke()
                                        }
                                        ShapeKind.ELLIPSE -> {
                                            val cx = (x1 + x2) / 2f
                                            val cy = (y1 + y2) / 2f
                                            val rx = kotlin.math.abs(x2 - x1) / 2f
                                            val ry = kotlin.math.abs(y2 - y1) / 2f
                                            val k = 0.5522848f
                                            cs.moveTo(cx, cy + ry)
                                            cs.curveTo(cx + k * rx, cy + ry, cx + rx, cy + k * ry, cx + rx, cy)
                                            cs.curveTo(cx + rx, cy - k * ry, cx + k * rx, cy - ry, cx, cy - ry)
                                            cs.curveTo(cx - k * rx, cy - ry, cx - rx, cy - k * ry, cx - rx, cy)
                                            cs.curveTo(cx - rx, cy + k * ry, cx - k * rx, cy + ry, cx, cy + ry)
                                            cs.stroke()
                                        }
                                    }
                                    cs.restoreGraphicsState()
                                }
                                is PdfAnnotation.BitmapStamp -> {
                                    val x = box.lowerLeftX + ann.normX * pageW
                                    val w = ann.normWidth * pageW
                                    val h = ann.normHeight * pageH
                                    val y = box.upperRightY - ann.normY * pageH - h
                                    val pdImg = LosslessFactory.createFromImage(doc, ann.bitmap)
                                    val gs = PDExtendedGraphicsState().apply {
                                        nonStrokingAlphaConstant = ann.opacity.coerceIn(0.1f, 1f)
                                    }
                                    cs.saveGraphicsState()
                                    cs.setGraphicsStateParameters(gs)
                                    if (ann.rotationDeg != 0f) {
                                        val cx = x + w / 2f
                                        val cy = y + h / 2f
                                        cs.transform(Matrix.getTranslateInstance(cx, cy))
                                        cs.transform(Matrix.getRotateInstance(Math.toRadians(-ann.rotationDeg.toDouble()), 0f, 0f))
                                        cs.drawImage(pdImg, -w / 2f, -h / 2f, w, h)
                                    } else {
                                        cs.drawImage(pdImg, x, y, w, h)
                                    }
                                    cs.restoreGraphicsState()
                                }
                            }
                        }

                        // Watermark
                        if (hasWatermark && watermark != null) {
                            val gs = PDExtendedGraphicsState().apply {
                                nonStrokingAlphaConstant = watermark.opacity.coerceIn(0.05f, 0.9f)
                            }
                            cs.saveGraphicsState()
                            cs.setGraphicsStateParameters(gs)
                            cs.beginText()
                            cs.setFont(PDType1Font.HELVETICA_BOLD, watermark.fontSizePt)
                            cs.setNonStrokingColor(196, 80, 27)
                            val cx = box.lowerLeftX + pageW * 0.25f
                            val cy = box.lowerLeftY + pageH * 0.4f
                            cs.setTextMatrix(Matrix.getRotateInstance(Math.toRadians(watermark.angleDegrees.toDouble()), cx, cy))
                            cs.showText(sanitizePdfText(watermark.text))
                            cs.endText()
                            cs.restoreGraphicsState()
                        }

                        // Header & Footer / Page Numbers
                        if (hasHF && headerFooter != null) {
                            cs.setNonStrokingColor(90, 82, 76)
                            if (headerFooter.headerText.isNotBlank()) {
                                cs.beginText()
                                cs.setFont(PDType1Font.HELVETICA, 10f)
                                cs.newLineAtOffset(box.lowerLeftX + 36f, box.upperRightY - 24f)
                                cs.showText(sanitizePdfText(headerFooter.headerText))
                                cs.endText()
                            }
                            val footerStr = buildString {
                                if (headerFooter.footerText.isNotBlank()) append(headerFooter.footerText)
                                if (headerFooter.includePageNumbers) {
                                    if (isNotEmpty()) append("   •   ")
                                    append("Page ${pageIdx + 1} of $totalPages")
                                }
                            }
                            if (footerStr.isNotBlank()) {
                                cs.beginText()
                                cs.setFont(PDType1Font.HELVETICA, 10f)
                                cs.newLineAtOffset(box.lowerLeftX + 36f, box.lowerLeftY + 18f)
                                cs.showText(sanitizePdfText(footerStr))
                                cs.endText()
                            }
                        }
                    }
                }
            }
            stampDakhalePdfMetadata(doc)
            doc.save(outputFile)
        }
        outputFile
    }

    suspend fun getAcroFormFields(file: File): List<AcroFormFieldItem> = withContext(Dispatchers.IO) {
        PDDocument.load(file).use { doc ->
            val form = doc.documentCatalog.acroForm ?: return@withContext emptyList()
            form.fieldTree.mapNotNull { field ->
                val name = field.fullyQualifiedName ?: return@mapNotNull null
                when (field) {
                    is PDCheckBox -> AcroFormFieldItem(
                        fullyQualifiedName = name,
                        fieldType = "Checkbox",
                        value = field.valueAsString,
                        isChecked = field.isChecked
                    )
                    is PDTextField -> AcroFormFieldItem(
                        fullyQualifiedName = name,
                        fieldType = "Text",
                        value = field.value.orEmpty()
                    )
                    else -> AcroFormFieldItem(
                        fullyQualifiedName = name,
                        fieldType = field.fieldType ?: "Field",
                        value = field.valueAsString.orEmpty()
                    )
                }
            }
        }
    }

    suspend fun saveAcroFormFields(
        sourceFile: File,
        outputFile: File,
        updates: List<AcroFormFieldItem>,
        flatten: Boolean
    ): File = withContext(Dispatchers.IO) {
        PDDocument.load(sourceFile).use { doc ->
            val form = doc.documentCatalog.acroForm
            if (form != null) {
                val updateMap = updates.associateBy { it.fullyQualifiedName }
                for (field in form.fieldTree) {
                    val item = updateMap[field.fullyQualifiedName] ?: continue
                    runCatching {
                        when (field) {
                            is PDCheckBox -> if (item.isChecked) field.check() else field.unCheck()
                            else -> field.setValue(item.value)
                        }
                    }
                }
                if (flatten) {
                    form.flatten()
                }
            }
            stampDakhalePdfMetadata(doc)
            doc.save(outputFile)
        }
        outputFile
    }

    suspend fun compressPdf(
        sourceFile: File,
        outputFile: File,
        mode: CompressionMode,
        dpi: Int,
        jpegQuality: Int,
        targetSizeBytes: Long?,
        onProgress: (page: Int, total: Int, status: String) -> Unit
    ): PdfCompressionReport = withContext(Dispatchers.IO) {
        val originalSize = sourceFile.length()

        if (mode == CompressionMode.LIGHT && targetSizeBytes == null) {
            onProgress(1, 1, "Optimizing PDF streams...")
            PDDocument.load(sourceFile).use { doc ->
                stampDakhalePdfMetadata(doc)
                doc.save(outputFile)
            }
            val newSize = outputFile.length()
            val saved = if (originalSize > 0) (((originalSize - newSize).toDouble() / originalSize) * 100).roundToInt() else 0
            return@withContext PdfCompressionReport(
                outputFile = outputFile,
                originalBytes = originalSize,
                compressedBytes = newSize,
                savedPercent = saved,
                warning = null
            )
        }

        val effectiveDpi = when (mode) {
            CompressionMode.LIGHT -> dpi.coerceIn(120, 200)
            CompressionMode.BALANCED -> dpi.coerceIn(100, 180)
            CompressionMode.STRONG -> dpi.coerceIn(72, 120)
        }

        suspend fun rasterizeWithQuality(q: Int, curDpi: Int, targetOut: File) {
            val totalPages = getPageCount(sourceFile)
            val widthPx = ((8.27f * curDpi).roundToInt()).coerceIn(480, 1800)
            PDDocument().use { dstDoc ->
                for (i in 0 until totalPages) {
                    coroutineContext.ensureActive()
                    onProgress(i + 1, totalPages, "Compressing page ${i + 1} of $totalPages...")
                    val bmp = renderPageBitmap(sourceFile, i, targetWidthPx = widthPx, darkReadingMode = false)
                    try {
                        val pageRect = PDRectangle(bmp.width * 72f / curDpi, bmp.height * 72f / curDpi)
                        val page = PDPage(pageRect)
                        dstDoc.addPage(page)
                        val jpegBytes = ByteArrayOutputStream().use { bos ->
                            bmp.compress(Bitmap.CompressFormat.JPEG, q.coerceIn(15, 95), bos)
                            bos.toByteArray()
                        }
                        val pdImage = JPEGFactory.createFromByteArray(dstDoc, jpegBytes)
                        PDPageContentStream(dstDoc, page).use { cs ->
                            cs.drawImage(pdImage, 0f, 0f, pageRect.width, pageRect.height)
                        }
                    } finally {
                        bmp.recycle()
                    }
                }
                stampDakhalePdfMetadata(dstDoc)
                dstDoc.save(targetOut)
            }
        }

        if (targetSizeBytes != null && targetSizeBytes > 0) {
            var q = jpegQuality.coerceIn(25, 85)
            var curDpi = effectiveDpi
            for (attempt in 0 until 4) {
                coroutineContext.ensureActive()
                onProgress(0, 1, "Auto-tuning compression (pass ${attempt + 1})...")
                rasterizeWithQuality(q, curDpi, outputFile)
                if (outputFile.length() <= targetSizeBytes) break
                q = (q - 18).coerceAtLeast(22)
                curDpi = (curDpi - 24).coerceAtLeast(72)
            }
        } else {
            rasterizeWithQuality(jpegQuality, effectiveDpi, outputFile)
        }

        val compressedSize = outputFile.length()
        val saved = if (originalSize > 0) (((originalSize - compressedSize).toDouble() / originalSize) * 100).roundToInt() else 0
        PdfCompressionReport(
            outputFile = outputFile,
            originalBytes = originalSize,
            compressedBytes = compressedSize,
            savedPercent = saved,
            warning = "Rasterized pages convert vector text into compressed images — text will no longer be selectable unless re-OCR'd."
        )
    }

    suspend fun getMetadata(file: File): PdfMetadataInfo = withContext(Dispatchers.IO) {
        PDDocument.load(file).use { doc ->
            val info = doc.documentInformation
            PdfMetadataInfo(
                title = info.title.orEmpty(),
                author = info.author.orEmpty(),
                subject = info.subject.orEmpty(),
                creator = info.creator.orEmpty()
            )
        }
    }

    suspend fun updateMetadata(
        sourceFile: File,
        outputFile: File,
        metadata: PdfMetadataInfo,
        clearAll: Boolean
    ): File = withContext(Dispatchers.IO) {
        PDDocument.load(sourceFile).use { doc ->
            val info = doc.documentInformation
            if (clearAll) {
                info.title = null
                info.author = null
                info.subject = null
                info.creator = null
                info.producer = null
                info.keywords = null
            } else {
                info.title = metadata.title.ifBlank { null }
                info.author = metadata.author.ifBlank { null }
                info.subject = metadata.subject.ifBlank { null }
                info.creator = metadata.creator.ifBlank { null }
            }
            doc.save(outputFile)
        }
        outputFile
    }

    suspend fun protectPdf(
        sourceFile: File,
        outputFile: File,
        openPassword: CharArray,
        ownerPassword: CharArray? = null,
        permissions: PdfPermissionConfig = PdfPermissionConfig(),
        wipePasswords: Boolean = true
    ): File = withContext(Dispatchers.IO) {
        PdfSecurityEngine.protectPdf(
            sourceFile = sourceFile,
            outputFile = outputFile,
            openPassword = openPassword,
            ownerPassword = ownerPassword,
            permissions = permissions,
            wipePasswords = wipePasswords
        )
        outputFile
    }

    suspend fun setPassword(
        sourceFile: File,
        outputFile: File,
        userPassword: String
    ): File = withContext(Dispatchers.IO) {
        val openChars = userPassword.toCharArray()
        PdfSecurityEngine.protectPdf(
            sourceFile = sourceFile,
            outputFile = outputFile,
            openPassword = openChars,
            ownerPassword = null,
            permissions = PdfPermissionConfig(),
            wipePasswords = true
        )
        outputFile
    }

    suspend fun exportPagesToImagesZip(
        sourceFile: File,
        selectedIndices: List<Int>?,
        asPng: Boolean,
        outputZip: File,
        entryBaseName: String = "Dakhale",
        onProgress: (Int, Int) -> Unit
    ): File = withContext(Dispatchers.IO) {
        val total = getPageCount(sourceFile)
        val targets = selectedIndices?.filter { it in 0 until total }?.ifEmpty { null } ?: (0 until total).toList()
        val ext = if (asPng) "png" else "jpg"
        val fmt = if (asPng) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
        ZipOutputStream(FileOutputStream(outputZip)).use { zos ->
            zos.setComment("Exported with Dakhale")
            targets.forEachIndexed { idx, pageIdx ->
                coroutineContext.ensureActive()
                onProgress(idx + 1, targets.size)
                val bmp = renderPageBitmap(sourceFile, pageIdx, targetWidthPx = 1440)
                try {
                    zos.putNextEntry(ZipEntry(FileNamingEngine.childEntryName(entryBaseName, idx + 1, ext)))
                    bmp.compress(fmt, 92, zos)
                    zos.closeEntry()
                } finally {
                    bmp.recycle()
                }
            }
        }
        outputZip
    }

    suspend fun imagesToPdf(
        imageFiles: List<File>,
        outputFile: File,
        pageSize: PdfPageSize,
        marginPt: Float = 24f,
        landscape: Boolean = false,
        applyPaperlyWatermark: Boolean = false,
        onProgress: (Int, Int) -> Unit = { _, _ -> }
    ): File = withContext(Dispatchers.IO) {
        val imageService = ImageService()
        PDDocument().use { doc ->
            imageFiles.forEachIndexed { idx, imgFile ->
                coroutineContext.ensureActive()
                onProgress(idx + 1, imageFiles.size)
                val bmp = imageService.loadBitmapSafely(imgFile, maxDimension = 2048)
                try {
                    val rect = when (pageSize) {
                        PdfPageSize.FIT_IMAGE -> PDRectangle(bmp.width.toFloat(), bmp.height.toFloat())
                        else -> {
                            val w = if (landscape) pageSize.heightPt else pageSize.widthPt
                            val h = if (landscape) pageSize.widthPt else pageSize.heightPt
                            PDRectangle(w, h)
                        }
                    }
                    val page = PDPage(rect)
                    doc.addPage(page)
                    val pdImage = LosslessFactory.createFromImage(doc, bmp)
                    val availW = (rect.width - marginPt * 2).coerceAtLeast(20f)
                    val availH = (rect.height - marginPt * 2).coerceAtLeast(20f)
                    val scale = minOf(availW / bmp.width, availH / bmp.height)
                    val drawW = bmp.width * scale
                    val drawH = bmp.height * scale
                    val drawX = (rect.width - drawW) / 2f
                    val drawY = (rect.height - drawH) / 2f
                    PDPageContentStream(doc, page).use { cs ->
                        cs.drawImage(pdImage, drawX, drawY, drawW, drawH)
                    }
                    if (applyPaperlyWatermark) {
                        com.example.watermark.PaperlyWatermarkRenderer.drawOnPdfPage(doc, page)
                    }
                } finally {
                    bmp.recycle()
                }
            }
            stampDakhalePdfMetadata(doc)
            doc.save(outputFile)
        }
        outputFile
    }

    suspend fun makeSearchablePdfWithOcr(
        sourceFile: File,
        outputFile: File,
        language: OcrLanguage,
        onProgress: (page: Int, total: Int) -> Unit
    ): Pair<File, List<String>> = withContext(Dispatchers.IO) {
        val total = getPageCount(sourceFile)
        val extractedPages = mutableListOf<String>()
        PDDocument.load(sourceFile).use { doc ->
            for (i in 0 until total) {
                coroutineContext.ensureActive()
                onProgress(i + 1, total)
                val bmp = renderPageBitmap(sourceFile, i, targetWidthPx = 1440)
                try {
                    val ocr = ocrService.recognizeBitmap(bmp, language)
                    extractedPages.add(ocr.fullText)
                    val page = doc.getPage(i)
                    val box = page.cropBox ?: page.mediaBox
                    PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
                        cs.setRenderingMode(RenderingMode.NEITHER)
                        for (line in ocr.lineBoxes) {
                            val normX = line.left.toFloat() / bmp.width.coerceAtLeast(1)
                            val normY = line.bottom.toFloat() / bmp.height.coerceAtLeast(1)
                            val boxH = ((line.bottom - line.top).toFloat() / bmp.height.coerceAtLeast(1)) * box.height
                            val fontPt = boxH.coerceIn(6f, 36f)
                            val pdfX = box.lowerLeftX + normX * box.width
                            val pdfY = box.upperRightY - normY * box.height
                            cs.beginText()
                            cs.setFont(PDType1Font.HELVETICA, fontPt)
                            cs.newLineAtOffset(pdfX, pdfY)
                            cs.showText(sanitizePdfText(line.text))
                            cs.endText()
                        }
                    }
                } finally {
                    bmp.recycle()
                }
            }
            stampDakhalePdfMetadata(doc)
            doc.save(outputFile)
        }
        outputFile to extractedPages
    }

    private data class PdfTextChunk(
        val xStart: Float,
        val xEnd: Float,
        val y: Float,
        val text: String
    )

    suspend fun extractPdfToWorkbook(
        pdfFile: File,
        onProgress: (page: Int, total: Int) -> Unit = { _, _ -> }
    ): SpreadsheetWorkbook = withContext(Dispatchers.IO) {
        PDDocument.load(pdfFile).use { doc ->
            val total = doc.numberOfPages.coerceAtLeast(1)
            val sheets = mutableListOf<SpreadsheetSheet>()
            for (pageNum in 1..doc.numberOfPages) {
                coroutineContext.ensureActive()
                onProgress(pageNum, total)
                val chunks = mutableListOf<PdfTextChunk>()
                val stripper = object : PDFTextStripper() {
                    override fun writeString(text: String?, textPositions: MutableList<TextPosition>?) {
                        if (text.isNullOrBlank() || textPositions.isNullOrEmpty()) return
                        // Split runs when horizontal gap between adjacent glyphs suggests separate table cells
                        val segBuilder = StringBuilder()
                        var segStartX = textPositions.first().xDirAdj
                        var prevEndX = segStartX
                        var segY = textPositions.first().yDirAdj

                        for (tp in textPositions) {
                            val ch = tp.unicode.orEmpty()
                            val gap = tp.xDirAdj - prevEndX
                            val splitGap = maxOf(tp.widthOfSpace * 1.85f, 10f)
                            if (segBuilder.isNotEmpty() && gap > splitGap) {
                                val flushed = segBuilder.toString().trim()
                                if (flushed.isNotEmpty()) {
                                    chunks.add(PdfTextChunk(segStartX, prevEndX, segY, flushed))
                                }
                                segBuilder.clear()
                                segStartX = tp.xDirAdj
                                segY = tp.yDirAdj
                            }
                            if (segBuilder.isEmpty() && ch.isBlank()) {
                                prevEndX = tp.xDirAdj + tp.widthDirAdj
                                segStartX = prevEndX
                                continue
                            }
                            segBuilder.append(ch)
                            prevEndX = tp.xDirAdj + tp.widthDirAdj
                        }
                        val tail = segBuilder.toString().trim()
                        if (tail.isNotEmpty()) {
                            chunks.add(PdfTextChunk(segStartX, prevEndX, segY, tail))
                        }
                    }
                }.apply {
                    sortByPosition = true
                    startPage = pageNum
                    endPage = pageNum
                }
                val plainFallback = stripper.getText(doc)

                val rows = if (chunks.isNotEmpty()) {
                    // Group chunks by baseline Y proximity into rows
                    val sortedByY = chunks.sortedWith(compareBy<PdfTextChunk> { it.y }.thenBy { it.xStart })
                    val rowBuckets = mutableListOf<MutableList<PdfTextChunk>>()
                    for (chunk in sortedByY) {
                        val lastRow = rowBuckets.lastOrNull()
                        if (lastRow != null && kotlin.math.abs(lastRow.first().y - chunk.y) <= 6f) {
                            lastRow.add(chunk)
                        } else {
                            rowBuckets.add(mutableListOf(chunk))
                        }
                    }

                    // Cluster xStart positions into aligned columns when table-like structure exists
                    val allX = chunks.map { it.xStart }.sorted()
                    val colAnchors = mutableListOf<Float>()
                    for (x in allX) {
                        val existingIdx = colAnchors.indexOfFirst { kotlin.math.abs(it - x) <= 22f }
                        if (existingIdx < 0) {
                            colAnchors.add(x)
                        }
                    }
                    colAnchors.sort()

                    val useAlignedCols = colAnchors.size in 2..14
                    val gridRows = rowBuckets.map { bucket ->
                        val ordered = bucket.sortedBy { it.xStart }
                        if (useAlignedCols) {
                            val cells = MutableList(colAnchors.size) { "" }
                            for (c in ordered) {
                                val bestCol = colAnchors.indices.minByOrNull { kotlin.math.abs(colAnchors[it] - c.xStart) } ?: 0
                                cells[bestCol] = if (cells[bestCol].isBlank()) c.text else "${cells[bestCol]} ${c.text}"
                            }
                            cells
                        } else {
                            ordered.map { it.text }
                        }
                    }.filter { row -> row.any { it.isNotBlank() } }

                    val maxCols = (gridRows.maxOfOrNull { it.size } ?: 3).coerceAtLeast(3)
                    gridRows.map { r -> if (r.size >= maxCols) r else r + List(maxCols - r.size) { "" } }
                } else {
                    plainFallback.lines()
                        .map { it.trim() }
                        .filter { it.isNotEmpty() }
                        .map { line ->
                            val parts = line.split(Regex("\\s{2,}|\\t"))
                            if (parts.size >= 3) parts else parts + List(3 - parts.size) { "" }
                        }
                }

                val safeRows = rows.ifEmpty { listOf(listOf("(No extractable text on Page $pageNum)", "", "")) }
                sheets.add(SpreadsheetSheet(name = "Page $pageNum", rows = safeRows))
            }

            if (sheets.isEmpty()) {
                sheets.add(SpreadsheetSheet(name = "Sheet1", rows = listOf(listOf("(Empty PDF)", "", ""))))
            }
            SpreadsheetWorkbook(sheets = sheets, activeSheetIndex = 0)
        }
    }

    data class PdfHorizontalRuleHint(
        val yPos: Float,
        val minX: Float = 0f,
        val maxX: Float = 595f,
        val colorHex: String = "#334155"
    )

    data class PdfExtractedSpan(
        val text: String,
        val isBold: Boolean = false,
        val isItalic: Boolean = false,
        val textColorHex: String = "#1F1A17",
        val fontSizePt: Float = 11f,
        val fontFamilyName: String = "Sans"
    )

    data class PdfExtractedLine(
        val text: String,
        val fontSizePt: Float,
        val yPos: Float = 0f,
        val minX: Float = 0f,
        val maxX: Float = 0f,
        val isBold: Boolean = false,
        val isItalic: Boolean = false,
        val textColorHex: String = "#1F1A17",
        val fontFamilyName: String = "Sans",
        val rightAlignedText: String? = null,
        val rightAlignedBold: Boolean? = null,
        val rightAlignedColorHex: String? = null,
        val rightAlignedFontSizePt: Float? = null,
        val spans: List<PdfExtractedSpan> = emptyList()
    )

    suspend fun extractPdfToRichBlocks(
        pdfFile: File,
        imageOutputDir: File? = null,
        onProgress: (page: Int, total: Int) -> Unit = { _, _ -> }
    ): List<RichBlock> = withContext(Dispatchers.IO) {
        val blocks = mutableListOf<RichBlock>()
        PDDocument.load(pdfFile).use { doc ->
            val total = doc.numberOfPages.coerceAtLeast(1)
            for (pageNum in 1..doc.numberOfPages) {
                coroutineContext.ensureActive()
                onProgress(pageNum, total)

                val page = doc.getPage(pageNum - 1)
                val pageBox = page.cropBox ?: page.mediaBox ?: PDRectangle.A4
                val pageWidthPt = pageBox.width.coerceAtLeast(200f)
                val pageHeightPt = pageBox.height.coerceAtLeast(200f)

                val allGlyphs = mutableListOf<TextPosition>()
                val glyphColors = IdentityHashMap<TextPosition, Int>()
                val horizontalRules = mutableListOf<PdfHorizontalRuleHint>()

                val stripper = object : PDFTextStripper() {
                    private var moveX = 0f
                    private var moveY = 0f
                    private var lineEndX = 0f
                    private var lineEndY = 0f
                    private var hasLineSeg = false

                    override fun processTextPosition(text: TextPosition) {
                        runCatching {
                            val rgb = graphicsState.nonStrokingColor.toRGB()
                            glyphColors[text] = rgb
                        }
                        allGlyphs.add(text)
                        super.processTextPosition(text)
                    }

                    override fun processOperator(operator: Operator, operands: MutableList<COSBase>) {
                        super.processOperator(operator, operands)
                        runCatching {
                            val opName = operator.name
                            val ctm = graphicsState.currentTransformationMatrix
                            when (opName) {
                                "re" -> if (operands.size >= 4) {
                                    val x = (operands[0] as? COSNumber)?.floatValue() ?: return@runCatching
                                    val y = (operands[1] as? COSNumber)?.floatValue() ?: return@runCatching
                                    val w = (operands[2] as? COSNumber)?.floatValue() ?: return@runCatching
                                    val h = (operands[3] as? COSNumber)?.floatValue() ?: return@runCatching
                                    val p0 = ctm.transformPoint(x, y)
                                    val p1 = ctm.transformPoint(x + w, y + h)
                                    val boxW = abs(p1.x - p0.x)
                                    val boxH = abs(p1.y - p0.y)
                                    if (boxW >= 72f && boxH in 0.2f..3.6f) {
                                        val midPdfY = (p0.y + p1.y) / 2f
                                        val topDownY = pageBox.upperRightY - midPdfY
                                        val rgb = graphicsState.nonStrokingColor.toRGB()
                                        val hex = rgbIntToHex(rgb, ignoreWhite = true)
                                        if (hex != null) {
                                            horizontalRules.add(
                                                PdfHorizontalRuleHint(
                                                    yPos = topDownY,
                                                    minX = minOf(p0.x, p1.x) - pageBox.lowerLeftX,
                                                    maxX = maxOf(p0.x, p1.x) - pageBox.lowerLeftX,
                                                    colorHex = hex
                                                )
                                            )
                                        }
                                    }
                                }
                                "m" -> if (operands.size >= 2) {
                                    val x = (operands[0] as? COSNumber)?.floatValue() ?: return@runCatching
                                    val y = (operands[1] as? COSNumber)?.floatValue() ?: return@runCatching
                                    val pt = ctm.transformPoint(x, y)
                                    moveX = pt.x
                                    moveY = pt.y
                                    hasLineSeg = false
                                }
                                "l" -> if (operands.size >= 2) {
                                    val x = (operands[0] as? COSNumber)?.floatValue() ?: return@runCatching
                                    val y = (operands[1] as? COSNumber)?.floatValue() ?: return@runCatching
                                    val pt = ctm.transformPoint(x, y)
                                    lineEndX = pt.x
                                    lineEndY = pt.y
                                    hasLineSeg = true
                                }
                                "S", "s" -> if (hasLineSeg) {
                                    hasLineSeg = false
                                    if (abs(lineEndY - moveY) <= 1.8f && abs(lineEndX - moveX) >= 72f) {
                                        val topDownY = pageBox.upperRightY - ((moveY + lineEndY) / 2f)
                                        val rgb = graphicsState.strokingColor.toRGB()
                                        val hex = rgbIntToHex(rgb, ignoreWhite = true) ?: "#334155"
                                        horizontalRules.add(
                                            PdfHorizontalRuleHint(
                                                yPos = topDownY,
                                                minX = minOf(moveX, lineEndX) - pageBox.lowerLeftX,
                                                maxX = maxOf(moveX, lineEndX) - pageBox.lowerLeftX,
                                                colorHex = hex
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }

                    override fun writeString(text: String?, textPositions: MutableList<TextPosition>?) {
                        // Captured directly via processTextPosition + allGlyphs
                    }
                }.apply {
                    sortByPosition = true
                    startPage = pageNum
                    endPage = pageNum
                }
                val plainFallback = stripper.getText(doc)

                // Group glyphs onto visual baseline rows sorted top-to-bottom
                val rowBuckets = mutableListOf<MutableList<TextPosition>>()
                val sortedByY = allGlyphs
                    .filter { !it.unicode.isNullOrEmpty() }
                    .sortedWith(compareBy<TextPosition> { it.yDirAdj }.thenBy { it.xDirAdj })
                for (tp in sortedByY) {
                    val lastRow = rowBuckets.lastOrNull()
                    if (lastRow != null && abs(lastRow.first().yDirAdj - tp.yDirAdj) <= 3.2f) {
                        lastRow.add(tp)
                    } else {
                        rowBuckets.add(mutableListOf(tp))
                    }
                }

                val extractedLines = if (rowBuckets.isNotEmpty()) {
                    rowBuckets.mapNotNull { rawTps ->
                        buildExtractedLineFromGlyphs(rawTps, glyphColors, pageWidthPt)
                    }
                } else {
                    plainFallback.lines()
                        .map { it.trim() }
                        .filter { it.isNotEmpty() }
                        .map { PdfExtractedLine(text = it, fontSizePt = 11f) }
                }

                // Extract embedded page images cleanly if an output directory was provided
                val extractedImagePaths = mutableListOf<String>()
                if (imageOutputDir != null) {
                    runCatching {
                        imageOutputDir.mkdirs()
                        val resources = page.resources
                        var imgCounter = 0
                        resources?.xObjectNames?.forEach { name ->
                            if (imgCounter >= 8) return@forEach
                            val xObj = runCatching { resources.getXObject(name) }.getOrNull()
                            if (xObj is PDImageXObject) {
                                val bmp = runCatching { xObj.image }.getOrNull()
                                if (bmp != null) {
                                    try {
                                        if (bmp.width >= 24 && bmp.height >= 24) {
                                            imgCounter++
                                            val imgFile = File(imageOutputDir, "pdf_p${pageNum}_img${imgCounter}.png")
                                            FileOutputStream(imgFile).use { fos ->
                                                bmp.compress(Bitmap.CompressFormat.PNG, 92, fos)
                                            }
                                            extractedImagePaths.add(imgFile.absolutePath)
                                        }
                                    } finally {
                                        if (!bmp.isRecycled) bmp.recycle()
                                    }
                                }
                            }
                        }
                    }
                }

                blocks.addAll(
                    mapExtractedLinesToRichBlocks(
                        lines = extractedLines,
                        pageIndex = pageNum - 1,
                        totalPages = total,
                        imagePaths = extractedImagePaths,
                        pageWidthPt = pageWidthPt,
                        pageHeightPt = pageHeightPt,
                        horizontalRules = horizontalRules,
                        includePageMarkerHeaders = false
                    )
                )
            }
        }
        if (blocks.isEmpty()) {
            blocks.add(RichBlock(text = "(No extractable text found in PDF)"))
        }
        blocks
    }

    suspend fun textToPdf(
        text: String,
        title: String,
        outputFile: File
    ): File = withContext(Dispatchers.IO) {
        PDDocument().use { doc ->
            val pageW = PDRectangle.A4.width
            val pageH = PDRectangle.A4.height
            val margin = 44f
            val bodySize = 11f
            val lineHeight = 15.5f
            val maxChars = 76

            val wrappedLines = mutableListOf<String>()
            for (rawLine in text.replace("\r\n", "\n").split('\n')) {
                val clean = sanitizePdfText(rawLine)
                if (clean.length <= maxChars) {
                    wrappedLines.add(clean)
                } else {
                    var remaining = clean
                    while (remaining.length > maxChars) {
                        val splitAt = remaining.lastIndexOf(' ', maxChars).let { if (it > 20) it else maxChars }
                        wrappedLines.add(remaining.substring(0, splitAt).trimEnd())
                        remaining = remaining.substring(splitAt).trimStart()
                    }
                    if (remaining.isNotEmpty()) wrappedLines.add(remaining)
                }
            }
            if (wrappedLines.isEmpty()) wrappedLines.add("")

            var lineIdx = 0
            var pageIdx = 0
            while (lineIdx < wrappedLines.size) {
                coroutineContext.ensureActive()
                val page = PDPage(PDRectangle.A4)
                doc.addPage(page)
                PDPageContentStream(doc, page).use { cs ->
                    var y = pageH - margin
                    if (pageIdx == 0 && title.isNotBlank()) {
                        cs.beginText()
                        cs.setFont(PDType1Font.HELVETICA_BOLD, 14f)
                        cs.setNonStrokingColor(31, 26, 23)
                        cs.newLineAtOffset(margin, y)
                        cs.showText(sanitizePdfText(title.take(72)))
                        cs.endText()
                        y -= 24f
                    }
                    cs.beginText()
                    cs.setFont(PDType1Font.HELVETICA, bodySize)
                    cs.setNonStrokingColor(31, 26, 23)
                    cs.newLineAtOffset(margin, y)
                    while (lineIdx < wrappedLines.size && y >= margin) {
                        cs.showText(wrappedLines[lineIdx])
                        cs.newLineAtOffset(0f, -lineHeight)
                        y -= lineHeight
                        lineIdx++
                    }
                    cs.endText()
                }
                pageIdx++
            }
            stampDakhalePdfMetadata(doc)
            doc.save(outputFile)
        }
        outputFile
    }

    private fun sanitizePdfText(text: String): String {
        return text.map { ch ->
            if (ch.code in 32..126) ch else ' '
        }.joinToString("")
    }

    companion object {
        internal fun stampDakhalePdfMetadata(doc: PDDocument, overwriteExisting: Boolean = false) {
            val info = doc.documentInformation
            if (overwriteExisting || info.creator.isNullOrBlank()) {
                info.creator = com.example.util.BrandConstants.APP_NAME
            }
            if (overwriteExisting || info.producer.isNullOrBlank()) {
                info.producer = com.example.util.BrandConstants.APP_NAME
            }
        }

        private val NUMBERED_ITEM_REGEX = Regex("^(\\d+[.)]|[a-zA-Z][)])\\s+(.+)$")

        private fun rgbIntToHex(rgb: Int, ignoreWhite: Boolean = false): String? {
            val r = (rgb shr 16) and 0xFF
            val g = (rgb shr 8) and 0xFF
            val b = rgb and 0xFF
            if (ignoreWhite && r > 246 && g > 246 && b > 246) return null
            return String.format(Locale.US, "#%02X%02X%02X", r, g, b)
        }

        private fun classifyPdfGlyphStyle(
            tp: TextPosition,
            glyphColors: IdentityHashMap<TextPosition, Int>
        ): Triple<Boolean, Boolean, String> {
            val fontName = tp.font?.name.orEmpty().lowercase(Locale.US)
            val fd = runCatching { tp.font?.fontDescriptor }.getOrNull()
            val isBold = "bold" in fontName || "black" in fontName || "heavy" in fontName ||
                "semibold" in fontName || "demi" in fontName || "medi" in fontName ||
                (fd?.fontWeight ?: 0f) >= 600f
            val isItalic = "italic" in fontName || "oblique" in fontName ||
                (fd?.italicAngle ?: 0f) < -3f
            val family = when {
                "mono" in fontName || "courier" in fontName || "consolas" in fontName || "fira" in fontName -> "Mono"
                "times" in fontName -> "Classic"
                "georgia" in fontName || "cambria" in fontName || "garamond" in fontName || "palatino" in fontName ||
                    ("serif" in fontName && "sans" !in fontName) -> "Serif"
                "arial" in fontName || "helvetica" in fontName || "arimo" in fontName -> "Clean"
                else -> "Sans"
            }
            val rgb = glyphColors[tp]
            val hex = if (rgb != null) rgbIntToHex(rgb, ignoreWhite = true) ?: "#1F1A17" else "#1F1A17"
            return Triple(isBold, isItalic, "$hex|$family")
        }

        private fun buildExtractedLineFromGlyphs(
            rawTps: List<TextPosition>,
            glyphColors: IdentityHashMap<TextPosition, Int>,
            pageWidthPt: Float
        ): PdfExtractedLine? {
            val sorted = rawTps.sortedBy { it.xDirAdj }
            if (sorted.isEmpty()) return null

            // Split into horizontal segments whenever a large column/tab gap exists
            val segments = mutableListOf<MutableList<TextPosition>>()
            var currentSeg = mutableListOf<TextPosition>()
            var prevEnd = sorted.first().xDirAdj

            for (tp in sorted) {
                val gap = tp.xDirAdj - prevEnd
                val colGapThreshold = maxOf(28f, (tp.widthOfSpace.takeIf { it > 0f } ?: 4f) * 6.5f)
                if (currentSeg.isNotEmpty() && gap >= colGapThreshold) {
                    segments.add(currentSeg)
                    currentSeg = mutableListOf()
                }
                currentSeg.add(tp)
                prevEnd = tp.xDirAdj + tp.widthDirAdj
            }
            if (currentSeg.isNotEmpty()) segments.add(currentSeg)

            fun assembleSegment(tps: List<TextPosition>): Pair<String, List<PdfExtractedSpan>> {
                val segSorted = tps.sortedBy { it.xDirAdj }
                val sb = StringBuilder()
                val spans = mutableListOf<PdfExtractedSpan>()
                val spanBuf = StringBuilder()
                var curBold = false
                var curItalic = false
                var curColor = "#1F1A17"
                var curFamily = "Sans"
                var curSize = 11f
                var hasSpanStyle = false
                var pEnd = segSorted.first().xDirAdj

                fun flushSpan() {
                    if (spanBuf.isNotEmpty()) {
                        spans.add(
                            PdfExtractedSpan(
                                text = spanBuf.toString(),
                                isBold = curBold,
                                isItalic = curItalic,
                                textColorHex = curColor,
                                fontSizePt = curSize,
                                fontFamilyName = curFamily
                            )
                        )
                        spanBuf.clear()
                    }
                }

                for (tp in segSorted) {
                    val gap = tp.xDirAdj - pEnd
                    val ch = tp.unicode.orEmpty()
                    val spaceWidth = tp.widthOfSpace.takeIf { it > 0f } ?: 4f
                    val needsSpace = sb.isNotEmpty() && gap > maxOf(spaceWidth * 0.42f, 2.2f) && !sb.endsWith(' ')
                    val (b, itl, colorAndFam) = classifyPdfGlyphStyle(tp, glyphColors)
                    val parts = colorAndFam.split('|')
                    val col = parts[0]
                    val fam = parts.getOrElse(1) { "Sans" }
                    val fSz = (tp.fontSizeInPt.takeIf { it > 0f } ?: tp.heightDir.takeIf { it > 0f } ?: 11f)
                        .let { (it * 2f).roundToInt() / 2f }

                    if (!hasSpanStyle) {
                        curBold = b; curItalic = itl; curColor = col; curFamily = fam; curSize = fSz
                        hasSpanStyle = true
                    } else if (ch.isNotBlank() && (b != curBold || itl != curItalic || col != curColor || abs(fSz - curSize) >= 0.8f)) {
                        flushSpan()
                        curBold = b; curItalic = itl; curColor = col; curFamily = fam; curSize = fSz
                    }

                    if (needsSpace) {
                        sb.append(' ')
                        spanBuf.append(' ')
                    }
                    sb.append(ch)
                    spanBuf.append(ch)
                    pEnd = tp.xDirAdj + tp.widthDirAdj
                }
                flushSpan()
                val trimmed = sb.toString().trim()
                val trimmedSpans = if (spans.size <= 1) {
                    if (trimmed.isEmpty()) emptyList() else listOf(spans.first().copy(text = trimmed))
                } else {
                    spans.toMutableList().also { list ->
                        if (list.isNotEmpty()) list[0] = list[0].copy(text = list[0].text.trimStart())
                        if (list.isNotEmpty()) list[list.lastIndex] = list.last().copy(text = list.last().text.trimEnd())
                    }.filter { it.text.isNotEmpty() }
                }
                return trimmed to trimmedSpans
            }

            // Detect clean left + flush-right split (e.g., Institution/Role on left, Date Range on right)
            val nonEmptySegs = segments.mapNotNull { seg ->
                val (txt, sp) = assembleSegment(seg)
                if (txt.isBlank()) null else Triple(txt, sp, seg)
            }
            if (nonEmptySegs.isEmpty()) return null

            val isSplitRightRow = nonEmptySegs.size == 2 &&
                nonEmptySegs[1].third.first().xDirAdj >= pageWidthPt * 0.48f &&
                nonEmptySegs[1].first.length <= 42

            val leftSpans: List<PdfExtractedSpan>
            val leftText: String
            val rightText: String?
            val rightBold: Boolean?
            val rightColor: String?
            val rightSize: Float?

            if (isSplitRightRow) {
                leftText = nonEmptySegs[0].first
                leftSpans = nonEmptySegs[0].second
                rightText = nonEmptySegs[1].first
                val rDom = nonEmptySegs[1].second.maxByOrNull { it.text.trim().length }
                rightBold = rDom?.isBold
                rightColor = rDom?.textColorHex
                rightSize = rDom?.fontSizePt
            } else if (nonEmptySegs.size >= 2) {
                leftText = nonEmptySegs.joinToString("   ") { it.first }
                leftSpans = nonEmptySegs.flatMapIndexed { idx, s ->
                    if (idx == 0) s.second else listOf(PdfExtractedSpan("   ")) + s.second
                }
                rightText = null; rightBold = null; rightColor = null; rightSize = null
            } else {
                leftText = nonEmptySegs[0].first
                leftSpans = nonEmptySegs[0].second
                rightText = null; rightBold = null; rightColor = null; rightSize = null
            }

            val dominantSpan = leftSpans.maxByOrNull { it.text.trim().length }
            val maxFont = leftSpans.maxOfOrNull { it.fontSizePt }
                ?: sorted.maxOfOrNull { it.fontSizeInPt.takeIf { s -> s > 0f } ?: it.heightDir } ?: 11f
            val minX = sorted.first().xDirAdj
            val maxX = sorted.last().xDirAdj + sorted.last().widthDirAdj

            return PdfExtractedLine(
                text = leftText,
                fontSizePt = maxFont.takeIf { it > 0f } ?: 11f,
                yPos = sorted.first().yDirAdj,
                minX = minX,
                maxX = maxX,
                isBold = dominantSpan?.isBold ?: false,
                isItalic = dominantSpan?.isItalic ?: false,
                textColorHex = dominantSpan?.textColorHex ?: "#1F1A17",
                fontFamilyName = dominantSpan?.fontFamilyName ?: "Sans",
                rightAlignedText = rightText,
                rightAlignedBold = rightBold,
                rightAlignedColorHex = rightColor,
                rightAlignedFontSizePt = rightSize,
                spans = leftSpans
            )
        }

        /**
         * Pure-Kotlin mapper converting extracted PDF lines + layout + colors + rules + images
         * into faithful RichBlocks preserving document theme colors, headings, rules,
         * centered headers, flush-right columns/dates, lists, and compact page pacing.
         */
        fun mapExtractedLinesToRichBlocks(
            lines: List<PdfExtractedLine>,
            pageIndex: Int,
            totalPages: Int,
            imagePaths: List<String> = emptyList(),
            pageWidthPt: Float = 595f,
            pageHeightPt: Float = 842f,
            horizontalRules: List<PdfHorizontalRuleHint> = emptyList(),
            includePageMarkerHeaders: Boolean = true
        ): List<RichBlock> {
            val blocks = mutableListOf<RichBlock>()
            if (includePageMarkerHeaders) {
                if (pageIndex > 0) {
                    blocks.add(RichBlock(type = RichBlockType.HORIZONTAL_RULE))
                }
                if (totalPages > 1) {
                    blocks.add(
                        RichBlock(
                            type = RichBlockType.HEADING_2,
                            text = "Page ${pageIndex + 1}",
                            isBold = true,
                            fontSizeSp = 18
                        )
                    )
                }
            }

            val hasHorizontalCoords = lines.any { it.maxX > 0f }
            val leftMargin = if (hasHorizontalCoords) {
                lines.filter { it.maxX > 0f }.minOfOrNull { it.minX }?.coerceIn(18f, 96f) ?: 42f
            } else 42f
            val rightEdge = if (hasHorizontalCoords) {
                lines.filter { it.maxX > 0f }.maxOfOrNull { it.maxX }?.coerceIn(leftMargin + 200f, pageWidthPt - 12f)
                    ?: (pageWidthPt - leftMargin)
            } else (pageWidthPt - 42f)
            val printableWidth = (rightEdge - leftMargin).coerceAtLeast(240f)
            val pageMarginPt = leftMargin.coerceIn(24f, 54f)

            val bodyFontPt = lines
                .map { it.fontSizePt }
                .filter { it in 7f..16f }
                .sorted()
                .let { sorted -> if (sorted.isEmpty()) 11f else sorted[sorted.size / 2] }

            val consumedRuleIndices = mutableSetOf<Int>()
            fun findAndConsumeRuleBelow(lineY: Float, fontSizePt: Float): String? {
                val idx = horizontalRules.indexOfFirst { r ->
                    r.yPos >= lineY - 2f && r.yPos <= lineY + maxOf(fontSizePt * 1.15f, 12f)
                }
                if (idx >= 0 && consumedRuleIndices.add(idx)) {
                    return horizontalRules[idx].colorHex
                }
                return null
            }

            // Estimate vertical density so compact 1-page PDFs stay compact in DOCX
            val verticalSpan = if (lines.size >= 2) (lines.last().yPos - lines.first().yPos).coerceAtLeast(0f) else 0f
            val isCompactDensity = hasHorizontalCoords && bodyFontPt <= 11.5f &&
                (verticalSpan > pageHeightPt * 0.65f || lines.size >= 20)

            var needsPageBreakOnNextBlock = !includePageMarkerHeaders && pageIndex > 0

            val paraLines = mutableListOf<PdfExtractedLine>()
            fun flushPara() {
                if (paraLines.isEmpty()) return
                val first = paraLines.first()
                val joinedText = paraLines.joinToString(" ") { it.text.trim() }.trim()
                val mergedRuns = mutableListOf<RichRun>()
                paraLines.forEachIndexed { i, ln ->
                    if (i > 0) mergedRuns.add(RichRun(text = " "))
                    if (ln.spans.isNotEmpty()) {
                        ln.spans.forEach { sp ->
                            mergedRuns.add(
                                RichRun(
                                    text = sp.text,
                                    isBold = sp.isBold,
                                    isItalic = sp.isItalic,
                                    textColorHex = sp.textColorHex,
                                    fontSizeSp = sp.fontSizePt.roundToInt().coerceIn(8, 34),
                                    fontFamilyName = sp.fontFamilyName
                                )
                            )
                        }
                    } else {
                        mergedRuns.add(
                            RichRun(
                                text = ln.text.trim(),
                                isBold = ln.isBold,
                                isItalic = ln.isItalic,
                                textColorHex = ln.textColorHex,
                                fontSizeSp = ln.fontSizePt.roundToInt().coerceIn(8, 34),
                                fontFamilyName = ln.fontFamilyName
                            )
                        )
                    }
                }
                if (joinedText.isNotEmpty()) {
                    val dominantFontSp = first.fontSizePt.roundToInt().coerceIn(8, 34)
                    blocks.add(
                        RichBlock(
                            type = RichBlockType.PARAGRAPH,
                            text = joinedText,
                            isBold = first.isBold && paraLines.all { it.isBold },
                            isItalic = first.isItalic && paraLines.all { it.isItalic },
                            fontSizeSp = dominantFontSp,
                            fontFamilyName = first.fontFamilyName,
                            textColorHex = first.textColorHex,
                            alignment = detectAlignment(first, leftMargin, rightEdge, pageWidthPt, hasHorizontalCoords),
                            spaceBeforePt = 0f,
                            spaceAfterPt = if (isCompactDensity) 2.5f else 5f,
                            lineSpacingMult = if (isCompactDensity) 1.08f else 1.18f,
                            pageMarginPt = if (hasHorizontalCoords) pageMarginPt else null,
                            hasPageBreakBefore = needsPageBreakOnNextBlock,
                            runs = if (hasHorizontalCoords && mergedRuns.isNotEmpty()) mergedRuns else emptyList()
                        )
                    )
                    needsPageBreakOnNextBlock = false
                }
                paraLines.clear()
            }

            for (lineIdx in lines.indices) {
                val line = lines[lineIdx]
                val trimmed = line.text.trim()
                if (trimmed.isEmpty()) {
                    flushPara()
                    continue
                }

                val align = detectAlignment(line, leftMargin, rightEdge, pageWidthPt, hasHorizontalCoords)
                val isBullet = trimmed.startsWith("•") || trimmed.startsWith("●") ||
                    trimmed.startsWith("- ") || trimmed.startsWith("* ") ||
                    trimmed.startsWith("▪ ") || trimmed.startsWith("◦ ") || trimmed.startsWith("‣ ")
                val numberedMatch = NUMBERED_ITEM_REGEX.matchEntire(trimmed)

                val isAllCapsSectionTitle = hasHorizontalCoords &&
                    line.rightAlignedText == null &&
                    align == BlockAlignment.START &&
                    trimmed.length in 3..48 &&
                    trimmed.any { it.isLetter() } &&
                    trimmed.none { it.isLowerCase() } &&
                    !trimmed.endsWith(".")

                val ruleBelowHex = if (hasHorizontalCoords) findAndConsumeRuleBelow(line.yPos, line.fontSizePt) else null

                val isHeading1 = !isBullet && numberedMatch == null && trimmed.length <= 100 &&
                    (line.fontSizePt >= bodyFontPt * 1.45f || line.fontSizePt >= 19f)
                val isHeading2 = !isHeading1 && !isBullet && numberedMatch == null && trimmed.length <= 110 &&
                    (line.fontSizePt >= bodyFontPt * 1.2f || line.fontSizePt >= 14.5f ||
                        isAllCapsSectionTitle || ruleBelowHex != null)

                val lineFontSp = line.fontSizePt.roundToInt().coerceIn(8, 34)
                val lineRuns = line.spans.map { sp ->
                    RichRun(
                        text = sp.text,
                        isBold = sp.isBold,
                        isItalic = sp.isItalic,
                        textColorHex = sp.textColorHex,
                        fontSizeSp = sp.fontSizePt.roundToInt().coerceIn(8, 34),
                        fontFamilyName = sp.fontFamilyName
                    )
                }

                when {
                    line.rightAlignedText != null -> {
                        flushPara()
                        blocks.add(
                            RichBlock(
                                type = RichBlockType.PARAGRAPH,
                                text = trimmed,
                                isBold = line.isBold,
                                isItalic = line.isItalic,
                                fontSizeSp = lineFontSp,
                                fontFamilyName = line.fontFamilyName,
                                textColorHex = line.textColorHex,
                                alignment = BlockAlignment.START,
                                rightAlignedText = line.rightAlignedText,
                                tabStopRightPt = printableWidth,
                                bottomBorderHex = ruleBelowHex,
                                spaceBeforePt = if (isCompactDensity) 2.5f else 4f,
                                spaceAfterPt = if (isCompactDensity) 1.5f else 3f,
                                lineSpacingMult = 1.1f,
                                pageMarginPt = if (hasHorizontalCoords) pageMarginPt else null,
                                hasPageBreakBefore = needsPageBreakOnNextBlock,
                                runs = if (hasHorizontalCoords && lineRuns.isNotEmpty()) lineRuns else emptyList()
                            )
                        )
                        needsPageBreakOnNextBlock = false
                    }
                    isHeading1 -> {
                        flushPara()
                        val preservedSizeSp = if (hasHorizontalCoords) lineFontSp else 22
                        blocks.add(
                            RichBlock(
                                type = RichBlockType.HEADING_1,
                                text = trimmed,
                                isBold = true,
                                isItalic = line.isItalic,
                                fontSizeSp = preservedSizeSp,
                                fontFamilyName = line.fontFamilyName,
                                textColorHex = line.textColorHex,
                                alignment = align,
                                bottomBorderHex = ruleBelowHex,
                                spaceBeforePt = if (blocks.isEmpty()) 0f else if (isCompactDensity) 4f else 6f,
                                spaceAfterPt = if (isCompactDensity) 1.5f else 3f,
                                pageMarginPt = if (hasHorizontalCoords) pageMarginPt else null,
                                hasPageBreakBefore = needsPageBreakOnNextBlock
                            )
                        )
                        needsPageBreakOnNextBlock = false
                    }
                    isHeading2 -> {
                        flushPara()
                        val preservedSizeSp = if (hasHorizontalCoords) lineFontSp else 18
                        blocks.add(
                            RichBlock(
                                type = RichBlockType.HEADING_2,
                                text = trimmed,
                                isBold = line.isBold || isAllCapsSectionTitle || !hasHorizontalCoords,
                                isItalic = line.isItalic,
                                fontSizeSp = preservedSizeSp,
                                fontFamilyName = line.fontFamilyName,
                                textColorHex = line.textColorHex,
                                alignment = align,
                                bottomBorderHex = ruleBelowHex ?: if (isAllCapsSectionTitle && !line.textColorHex.equals("#1F1A17", true)) line.textColorHex else null,
                                spaceBeforePt = if (isCompactDensity) 5f else 8f,
                                spaceAfterPt = if (isCompactDensity) 2f else 3.5f,
                                pageMarginPt = if (hasHorizontalCoords) pageMarginPt else null,
                                hasPageBreakBefore = needsPageBreakOnNextBlock
                            )
                        )
                        needsPageBreakOnNextBlock = false
                    }
                    isBullet -> {
                        flushPara()
                        val itemText = trimmed
                            .removePrefix("•")
                            .removePrefix("●")
                            .removePrefix("- ")
                            .removePrefix("* ")
                            .removePrefix("▪ ")
                            .removePrefix("◦ ")
                            .removePrefix("‣ ")
                            .trim()
                        blocks.add(
                            RichBlock(
                                type = RichBlockType.BULLET_ITEM,
                                text = itemText,
                                isBold = line.isBold,
                                isItalic = line.isItalic,
                                fontSizeSp = if (hasHorizontalCoords) lineFontSp else 16,
                                fontFamilyName = line.fontFamilyName,
                                textColorHex = line.textColorHex,
                                spaceBeforePt = 0f,
                                spaceAfterPt = if (isCompactDensity) 1.5f else 3f,
                                lineSpacingMult = if (isCompactDensity) 1.08f else 1.15f,
                                pageMarginPt = if (hasHorizontalCoords) pageMarginPt else null,
                                hasPageBreakBefore = needsPageBreakOnNextBlock
                            )
                        )
                        needsPageBreakOnNextBlock = false
                    }
                    numberedMatch != null -> {
                        flushPara()
                        blocks.add(
                            RichBlock(
                                type = RichBlockType.NUMBERED_ITEM,
                                text = numberedMatch.groupValues[2].trim(),
                                isBold = line.isBold,
                                isItalic = line.isItalic,
                                fontSizeSp = if (hasHorizontalCoords) lineFontSp else 16,
                                fontFamilyName = line.fontFamilyName,
                                textColorHex = line.textColorHex,
                                spaceBeforePt = 0f,
                                spaceAfterPt = if (isCompactDensity) 1.5f else 3f,
                                lineSpacingMult = if (isCompactDensity) 1.08f else 1.15f,
                                pageMarginPt = if (hasHorizontalCoords) pageMarginPt else null,
                                hasPageBreakBefore = needsPageBreakOnNextBlock
                            )
                        )
                        needsPageBreakOnNextBlock = false
                    }
                    else -> {
                        val prev = paraLines.lastOrNull()
                        val shouldMergeWithPrev = if (prev == null) {
                            false
                        } else if (!hasHorizontalCoords) {
                            abs(line.yPos - prev.yPos) <= (bodyFontPt * 1.9f)
                        } else {
                            val prevAlign = detectAlignment(prev, leftMargin, rightEdge, pageWidthPt, true)
                            val yGap = abs(line.yPos - prev.yPos)
                            val maxLineStep = maxOf(line.fontSizePt, prev.fontSizePt) * 1.55f
                            val prevWrappedAtMargin = prev.maxX >= (rightEdge - 72f)
                            prevAlign == BlockAlignment.START &&
                                align == BlockAlignment.START &&
                                prev.rightAlignedText == null &&
                                yGap <= maxLineStep &&
                                prevWrappedAtMargin &&
                                abs(line.fontSizePt - prev.fontSizePt) <= 1.2f &&
                                (line.isBold == prev.isBold)
                        }
                        if (!shouldMergeWithPrev) {
                            flushPara()
                        }
                        paraLines.add(line)
                    }
                }
            }
            flushPara()

            imagePaths.forEach { path ->
                blocks.add(
                    RichBlock(
                        type = RichBlockType.IMAGE,
                        imagePath = path,
                        imageWidthPercent = 85
                    )
                )
            }
            return blocks
        }

        private fun detectAlignment(
            line: PdfExtractedLine,
            leftMargin: Float,
            rightEdge: Float,
            pageWidthPt: Float,
            hasHorizontalCoords: Boolean
        ): BlockAlignment {
            if (!hasHorizontalCoords || line.maxX <= 0f || line.rightAlignedText != null) {
                return BlockAlignment.START
            }
            val printableWidth = (rightEdge - leftMargin).coerceAtLeast(200f)
            val lineWidth = (line.maxX - line.minX).coerceAtLeast(1f)
            val lineCenter = (line.minX + line.maxX) / 2f
            val pageCenter = pageWidthPt / 2f
            val contentCenter = (leftMargin + rightEdge) / 2f
            if (lineWidth < printableWidth * 0.86f &&
                line.minX > leftMargin + 20f &&
                (abs(lineCenter - pageCenter) <= 22f || abs(lineCenter - contentCenter) <= 18f)
            ) {
                return BlockAlignment.CENTER
            }
            if (line.minX > contentCenter + 20f && line.maxX >= rightEdge - 18f) {
                return BlockAlignment.END
            }
            return BlockAlignment.START
        }
    }
}
