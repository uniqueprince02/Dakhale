package com.example.micronotes.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix as AndroidMatrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.example.micronotes.model.MM_TO_PT
import com.example.micronotes.model.MicroColorMode
import com.example.micronotes.model.MicroImageOptions
import com.example.micronotes.model.MicroNotesConfig
import com.example.micronotes.model.MicroOutputMode
import com.example.micronotes.model.MicroPageEntry
import com.example.micronotes.model.MicroScaleMode
import com.example.micronotes.model.MicroSheetPlan
import com.example.micronotes.model.MicroSidePlan
import com.example.micronotes.model.MicroSourceDoc
import com.example.micronotes.model.NormalizedRect
import com.tom_roush.pdfbox.multipdf.LayerUtility
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.form.PDFormXObject
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import com.tom_roush.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.destination.PDPageFitDestination
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDDocumentOutline
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem
import com.tom_roush.pdfbox.util.Matrix
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * On-device PDFBox-Android engine for Micro Notes imposition, smart crop margin detection,
 * blank page detection, image filtering, bookmarks, manual duplex export, calibration pages,
 * and fast preview rendering.
 */
object MicroNotesPdfEngine {

    /**
     * Inspects a PDF file (page count and per-page effective sizes accounting for /Rotate & CropBox).
     */
    suspend fun inspectPdf(
        file: File,
        password: String? = null
    ): List<Pair<Float, Float>> = withContext(Dispatchers.IO) {
        val doc = if (password.isNullOrEmpty()) {
            PDDocument.load(file)
        } else {
            PDDocument.load(file, password)
        }
        doc.use { pd ->
            (0 until pd.numberOfPages).map { idx ->
                val p = pd.getPage(idx)
                val box = p.cropBox ?: p.mediaBox ?: PDRectangle.A4
                val rot = ((p.rotation % 360) + 360) % 360
                if (rot == 90 || rot == 270) {
                    Pair(box.height, box.width)
                } else {
                    Pair(box.width, box.height)
                }
            }
        }
    }

    /**
     * Detects non-white content bounding box and whether a page appears blank.
     * Applies a 2 mm safety margin so text/graphics are never clipped.
     */
    fun detectSmartCropAndBlank(
        file: File,
        pageIndex0: Int,
        pageWidthPt: Float,
        pageHeightPt: Float
    ): Pair<NormalizedRect, Boolean> {
        val probeW = 220
        val aspect = (pageHeightPt / pageWidthPt.coerceAtLeast(1f)).coerceIn(0.3f, 3.0f)
        val probeH = (probeW * aspect).roundToInt().coerceIn(80, 660)
        val bmp = Bitmap.createBitmap(probeW, probeH, Bitmap.Config.ARGB_8888)
        try {
            bmp.eraseColor(Color.WHITE)
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    if (pageIndex0 !in 0 until renderer.pageCount) {
                        return Pair(NormalizedRect(), false)
                    }
                    renderer.openPage(pageIndex0).use { page ->
                        val m = AndroidMatrix().apply {
                            setScale(probeW.toFloat() / page.width.coerceAtLeast(1), probeH.toFloat() / page.height.coerceAtLeast(1))
                        }
                        page.render(bmp, null, m, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    }
                }
            }
            val pixels = IntArray(probeW * probeH)
            bmp.getPixels(pixels, 0, probeW, 0, 0, probeW, probeH)

            var minX = probeW
            var minY = probeH
            var maxX = -1
            var maxY = -1
            var darkCount = 0
            val threshold = 242 // Ignore near-white scanner/paper noise

            for (y in 0 until probeH) {
                val rowOff = y * probeW
                for (x in 0 until probeW) {
                    val c = pixels[rowOff + x]
                    val r = (c shr 16) and 0xFF
                    val g = (c shr 8) and 0xFF
                    val b = c and 0xFF
                    val lum = (r * 299 + g * 587 + b * 114) / 1000
                    if (lum < threshold) {
                        darkCount++
                        if (x < minX) minX = x
                        if (x > maxX) maxX = x
                        if (y < minY) minY = y
                        if (y > maxY) maxY = y
                    }
                }
            }

            val totalPx = (probeW * probeH).toFloat()
            val isBlank = (darkCount / totalPx) < 0.0012f || maxX < minX || maxY < minY
            if (isBlank) {
                return Pair(NormalizedRect(), true)
            }

            val safetyMmPt = 2.0f * MM_TO_PT
            val padX = (safetyMmPt / pageWidthPt.coerceAtLeast(1f)).coerceIn(0.008f, 0.06f)
            val padY = (safetyMmPt / pageHeightPt.coerceAtLeast(1f)).coerceIn(0.008f, 0.06f)

            val normLeft = ((minX.toFloat() / probeW) - padX).coerceIn(0f, 0.45f)
            val normTop = ((minY.toFloat() / probeH) - padY).coerceIn(0f, 0.45f)
            val normRight = (((maxX + 1).toFloat() / probeW) + padX).coerceIn(0.55f, 1f)
            val normBottom = (((maxY + 1).toFloat() / probeH) + padY).coerceIn(0.55f, 1f)
            return Pair(NormalizedRect(normLeft, normTop, normRight, normBottom), false)
        } finally {
            bmp.recycle()
        }
    }

    /**
     * Generates the imposed PDF using vector form XObjects whenever no raster image filter is enabled,
     * falling back to filtered/sharpened raster bitmaps only when image options are requested.
     */
    suspend fun generateImposedPdf(
        sources: List<MicroSourceDoc>,
        sheets: List<MicroSheetPlan>,
        config: MicroNotesConfig,
        outputFile: File,
        sidesSubset: List<MicroSidePlan>? = null,
        includeInstructionPage: String? = null,
        onProgress: (doneSides: Int, totalSides: Int, message: String) -> Unit = { _, _, _ -> }
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val allSides = sidesSubset ?: sheets.flatMap { listOfNotNull(it.front, it.back) }
            val totalSides = allSides.size.coerceAtLeast(1)
            val useRaster = config.imageOptions.requiresRasterization || config.maxCompatibilityFile

            val outDoc = PDDocument()
            val openSourceDocs = mutableMapOf<String, PDDocument>()
            val sourceFilesById = sources.associateBy { it.id }
            val importedFormsCache = mutableMapOf<Pair<String, Int>, PDFormXObject>()
            val outline = if (config.decorations.embedBookmarks) PDDocumentOutline() else null

            try {
                // Pre-load source documents for vector XObject imposition
                if (!useRaster) {
                    val neededIds = allSides.flatMap { s -> s.cells.mapNotNull { it.page?.sourceDocId } }
                        .filter { it != "__blank__" }
                        .toSet()
                    for (docId in neededIds) {
                        val src = sourceFilesById[docId] ?: continue
                        val f = File(src.filePath)
                        if (!f.exists()) continue
                        openSourceDocs[docId] = if (src.unlockedPassword.isNullOrEmpty()) {
                            PDDocument.load(f)
                        } else {
                            PDDocument.load(f, src.unlockedPassword)
                        }
                    }
                }

                val layerUtility = if (!useRaster) LayerUtility(outDoc) else null
                val font = PDType1Font.HELVETICA
                val fontBold = PDType1Font.HELVETICA_BOLD

                if (!includeInstructionPage.isNullOrBlank()) {
                    val refW = allSides.firstOrNull()?.sheetWidthPt ?: (210f * MM_TO_PT)
                    val refH = allSides.firstOrNull()?.sheetHeightPt ?: (297f * MM_TO_PT)
                    addInstructionPage(outDoc, refW, refH, includeInstructionPage)
                }

                allSides.forEachIndexed { sideIdx, side ->
                    currentCoroutineContext().ensureActive()
                    onProgress(sideIdx, totalSides, "Building ${side.label} (${sideIdx + 1}/$totalSides)…")

                    val outPage = PDPage(PDRectangle(side.sheetWidthPt, side.sheetHeightPt))
                    outDoc.addPage(outPage)

                    val content = PDPageContentStream(outDoc, outPage)
                    try {
                        // Apply back-side 180-degree rotation + front/back printer calibration offset
                        content.saveGraphicsState()
                        if (side.rotationDegrees == 180) {
                            content.transform(Matrix(-1f, 0f, 0f, -1f, side.sheetWidthPt, side.sheetHeightPt))
                        }
                        if (side.offsetXPt != 0f || side.offsetYPt != 0f) {
                            content.transform(Matrix.getTranslateInstance(side.offsetXPt, side.offsetYPt))
                        }

                        // Sheet header line
                        if (config.decorations.headerLine && side.headerText.isNotBlank()) {
                            val headerH = config.decorations.headerFontSizePt.coerceIn(5f, 14f)
                            val y = side.sheetHeightPt - max(4f * MM_TO_PT, config.margins.sheetMarginMm * MM_TO_PT) - headerH
                            val x = max(4f * MM_TO_PT, config.margins.sheetMarginMm * MM_TO_PT) + side.bindingMarginLeftPt
                            content.beginText()
                            content.setFont(font, headerH)
                            content.setNonStrokingColor(0.28f, 0.28f, 0.28f)
                            content.newLineAtOffset(x, y)
                            content.showText(sanitizePdfText(side.headerText))
                            content.endText()
                        }

                        // Draw each placed cell
                        for (cell in side.cells) {
                            currentCoroutineContext().ensureActive()
                            val p = cell.page
                            if (p != null && !p.isBlank) {
                                val src = sourceFilesById[p.sourceDocId]
                                if (src != null) {
                                    if (!useRaster && layerUtility != null) {
                                        val srcPd = openSourceDocs[src.id]
                                        if (srcPd != null && p.originalPageIndex0 in 0 until srcPd.numberOfPages) {
                                            drawVectorCell(
                                                outDoc = outDoc,
                                                content = content,
                                                layerUtility = layerUtility,
                                                srcDoc = srcPd,
                                                cache = importedFormsCache,
                                                docId = src.id,
                                                pageIndex0 = p.originalPageIndex0,
                                                extraRotDeg = p.extraRotationDeg,
                                                crop = cell.cropRect,
                                                left = cell.contentLeftPt,
                                                bottom = cell.contentBottomPt,
                                                width = cell.contentWidthPt,
                                                height = cell.contentHeightPt
                                            )
                                        }
                                    } else {
                                        drawRasterFilteredCell(
                                            outDoc = outDoc,
                                            content = content,
                                            srcFile = File(src.filePath),
                                            pageIndex0 = p.originalPageIndex0,
                                            extraRotDeg = p.extraRotationDeg,
                                            crop = cell.cropRect,
                                            targetWidthPt = cell.contentWidthPt,
                                            targetHeightPt = cell.contentHeightPt,
                                            left = cell.contentLeftPt,
                                            bottom = cell.contentBottomPt,
                                            imageOptions = config.imageOptions
                                        )
                                    }
                                }
                            }

                            // Slides notes ruled space
                            if (config.decorations.slidesNotesSpace && !config.isBookletEffective) {
                                val notesX = cell.cellLeftPt + cell.cellWidthPt * 0.66f
                                val notesW = cell.cellWidthPt * 0.31f
                                content.setStrokingColor(0.75f, 0.75f, 0.75f)
                                content.setLineWidth(0.35f)
                                val lineStep = 10f
                                var y = cell.cellBottomPt + 12f
                                val maxY = cell.cellBottomPt + cell.cellHeightPt - 8f
                                while (y < maxY) {
                                    content.moveTo(notesX, y)
                                    content.lineTo(notesX + notesW, y)
                                    content.stroke()
                                    y += lineStep
                                }
                            }

                            // Thin cell border
                            if (config.decorations.thinBorder && p != null && !p.isBlank) {
                                content.setStrokingColor(0.68f, 0.68f, 0.68f)
                                content.setLineWidth(0.35f)
                                content.addRect(cell.cellLeftPt, cell.cellBottomPt, cell.cellWidthPt, cell.cellHeightPt)
                                content.stroke()
                            }

                            // Watermark-style round circle with bold sequential page number (zero content shift)
                            if (config.decorations.watermarkPageNumbers && p != null && !p.isBlank && p.displayPageNumber1 > 0) {
                                drawWatermarkCircleNumberPdf(
                                    content = content,
                                    fontBold = fontBold,
                                    pageNumber = p.displayPageNumber1,
                                    left = cell.contentLeftPt,
                                    bottom = cell.contentBottomPt,
                                    width = cell.contentWidthPt,
                                    height = cell.contentHeightPt,
                                    opacity = config.decorations.watermarkOpacity
                                )
                            }

                            // Small sequential page number badge placed inside the PDF page (not in the bottom background)
                            if (config.decorations.cellPageNumbers && p != null && !p.isBlank && p.displayPageNumber1 > 0) {
                                val lblSize = config.decorations.pageNumFontSizePt.coerceIn(3.5f, 10f)
                                val lbl = p.displayPageNumber1.toString()
                                val textW = font.getStringWidth(lbl) / 1000f * lblSize
                                val padX = 2.4f
                                val padY = 1.2f
                                val pillW = (textW + padX * 2f).coerceAtMost(cell.contentWidthPt - 2f).coerceAtLeast(textW)
                                val pillH = (lblSize + padY * 2f).coerceAtMost(cell.contentHeightPt - 2f).coerceAtLeast(lblSize)
                                val insetBottom = (cell.contentHeightPt * 0.025f).coerceIn(1.5f, 4.5f)
                                val pillLeft = cell.contentLeftPt + (cell.contentWidthPt - pillW) / 2f
                                val pillBottom = cell.contentBottomPt + insetBottom
                                content.setNonStrokingColor(1f, 1f, 1f)
                                content.addRect(pillLeft, pillBottom, pillW, pillH)
                                content.fill()
                                content.setStrokingColor(0.76f, 0.76f, 0.76f)
                                content.setLineWidth(0.25f)
                                content.addRect(pillLeft, pillBottom, pillW, pillH)
                                content.stroke()
                                content.beginText()
                                content.setFont(font, lblSize)
                                content.setNonStrokingColor(0.14f, 0.14f, 0.14f)
                                content.newLineAtOffset(pillLeft + (pillW - textW) / 2f, pillBottom + padY + lblSize * 0.12f)
                                content.showText(lbl)
                                content.endText()
                            }
                        }

                        // Cut or fold/staple marks + corner registration crosshairs
                        if (config.decorations.cutOrFoldMarks) {
                            drawCutOrFoldMarks(content, side, config.isBookletEffective)
                        }

                        content.restoreGraphicsState()
                    } finally {
                        content.close()
                    }

                    // Bookmark outline entry
                    if (outline != null) {
                        val nums = side.cells.mapNotNull { it.page?.takeIf { pg -> !pg.isBlank }?.displayPageNumber1 }
                        if (nums.isNotEmpty()) {
                            val title = "${side.label}: pages ${nums.first()}-${nums.last()}"
                            val item = PDOutlineItem().apply {
                                this.title = title
                                destination = PDPageFitDestination().apply { page = outPage }
                            }
                            outline.addLast(item)
                        }
                    }

                    onProgress(sideIdx + 1, totalSides, "Finished ${side.label}")
                }

                if (outline != null) {
                    outDoc.documentCatalog.documentOutline = outline
                }
                outputFile.parentFile?.mkdirs()
                outDoc.save(outputFile)
                outputFile
            } finally {
                importedFormsCache.clear()
                openSourceDocs.values.forEach { runCatching { it.close() } }
                runCatching { outDoc.close() }
            }
        }
    }

    private fun drawVectorCell(
        outDoc: PDDocument,
        content: PDPageContentStream,
        layerUtility: LayerUtility,
        srcDoc: PDDocument,
        cache: MutableMap<Pair<String, Int>, PDFormXObject>,
        docId: String,
        pageIndex0: Int,
        extraRotDeg: Int,
        crop: NormalizedRect,
        left: Float,
        bottom: Float,
        width: Float,
        height: Float
    ) {
        val form = cache.getOrPut(Pair(docId, pageIndex0)) {
            layerUtility.importPageAsForm(srcDoc, pageIndex0)
        }
        val bBox = form.bBox ?: PDRectangle.A4
        val formW = bBox.width.coerceAtLeast(1f)
        val formH = bBox.height.coerceAtLeast(1f)

        // Compute cropped source region inside the form XObject (PDF bottom-left origin)
        val cropL = bBox.lowerLeftX + crop.left * formW
        val cropB = bBox.lowerLeftY + (1f - crop.bottom) * formH
        val cropW = (crop.width * formW).coerceAtLeast(1f)
        val cropH = (crop.height * formH).coerceAtLeast(1f)

        content.saveGraphicsState()
        // Clip cleanly to the destination cell rectangle
        content.addRect(left, bottom, width, height)
        content.clip()

        val normRot = ((extraRotDeg % 360) + 360) % 360
        when (normRot) {
            90 -> {
                val sx = width / cropH
                val sy = height / cropW
                content.transform(Matrix(0f, -sy, sx, 0f, left - cropB * sx, bottom + height + cropL * sy))
            }
            180 -> {
                val sx = width / cropW
                val sy = height / cropH
                content.transform(Matrix(-sx, 0f, 0f, -sy, left + width + cropL * sx, bottom + height + cropB * sy))
            }
            270 -> {
                val sx = width / cropH
                val sy = height / cropW
                content.transform(Matrix(0f, sy, -sx, 0f, left + width + cropB * sx, bottom - cropL * sy))
            }
            else -> {
                val sx = width / cropW
                val sy = height / cropH
                content.transform(Matrix(sx, 0f, 0f, sy, left - cropL * sx, bottom - cropB * sy))
            }
        }
        content.drawForm(form)
        content.restoreGraphicsState()
    }

    private fun drawRasterFilteredCell(
        outDoc: PDDocument,
        content: PDPageContentStream,
        srcFile: File,
        pageIndex0: Int,
        extraRotDeg: Int,
        crop: NormalizedRect,
        targetWidthPt: Float,
        targetHeightPt: Float,
        left: Float,
        bottom: Float,
        imageOptions: MicroImageOptions
    ) {
        val dpi = when {
            imageOptions.sharpenTinyText -> imageOptions.sharpenDpi.coerceIn(400, 600).toFloat()
            else -> 280f
        }
        val pxPerPt = dpi / 72f
        // Bound per-cell pixel count to prevent OOM on large pages / 500-page batches
        val targetW = (targetWidthPt * pxPerPt).roundToInt().coerceIn(64, 2200)
        val targetH = (targetHeightPt * pxPerPt).roundToInt().coerceIn(64, 2200)

        var rendered: Bitmap? = null
        var cropped: Bitmap? = null
        var processed: Bitmap? = null
        try {
            ParcelFileDescriptor.open(srcFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    if (pageIndex0 !in 0 until renderer.pageCount) return
                    renderer.openPage(pageIndex0).use { page ->
                        val fullW = (targetW / crop.width).roundToInt().coerceIn(targetW, 2400)
                        val fullH = (targetH / crop.height).roundToInt().coerceIn(targetH, 2400)
                        val bmp = Bitmap.createBitmap(fullW, fullH, Bitmap.Config.ARGB_8888)
                        bmp.eraseColor(Color.WHITE)
                        val m = AndroidMatrix().apply {
                            setScale(fullW.toFloat() / page.width.coerceAtLeast(1), fullH.toFloat() / page.height.coerceAtLeast(1))
                        }
                        page.render(bmp, null, m, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                        rendered = bmp
                    }
                }
            }
            val srcBmp = rendered ?: return
            val cx = (crop.left * srcBmp.width).roundToInt().coerceIn(0, srcBmp.width - 1)
            val cy = (crop.top * srcBmp.height).roundToInt().coerceIn(0, srcBmp.height - 1)
            val cw = (crop.width * srcBmp.width).roundToInt().coerceIn(1, srcBmp.width - cx)
            val ch = (crop.height * srcBmp.height).roundToInt().coerceIn(1, srcBmp.height - cy)

            val sub = if (cx == 0 && cy == 0 && cw == srcBmp.width && ch == srcBmp.height) {
                srcBmp
            } else {
                Bitmap.createBitmap(srcBmp, cx, cy, cw, ch).also { cropped = it }
            }

            val normRot = ((extraRotDeg % 360) + 360) % 360
            val rotBmp = if (normRot != 0) {
                val rm = AndroidMatrix().apply { postRotate(normRot.toFloat()) }
                Bitmap.createBitmap(sub, 0, 0, sub.width, sub.height, rm, true)
            } else sub

            val filtered = applyMicroImageFilters(rotBmp, imageOptions)
            if (rotBmp !== sub && rotBmp !== filtered) rotBmp.recycle()
            processed = filtered

            val pdImage = if (imageOptions.colorMode == MicroColorMode.BLACK_AND_WHITE) {
                LosslessFactory.createFromImage(outDoc, filtered)
            } else {
                JPEGFactory.createFromImage(outDoc, filtered, 0.88f)
            }
            content.drawImage(pdImage, left, bottom, targetWidthPt, targetHeightPt)
        } finally {
            processed?.let { if (!it.isRecycled) it.recycle() }
            cropped?.let { if (it !== processed && !it.isRecycled) it.recycle() }
            rendered?.let { if (it !== processed && it !== cropped && !it.isRecycled) it.recycle() }
        }
    }

    private fun applyMicroImageFilters(source: Bitmap, opts: MicroImageOptions): Bitmap {
        val w = source.width
        val h = source.height
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG)

        val cm = ColorMatrix()
        when (opts.colorMode) {
            MicroColorMode.GRAYSCALE, MicroColorMode.BLACK_AND_WHITE -> cm.setSaturation(0f)
            MicroColorMode.INK_SAVER -> {
                cm.setSaturation(0f)
                val contrast = 1.35f
                val bright = 28f
                val shift = ColorMatrix(floatArrayOf(
                    contrast, 0f, 0f, 0f, bright,
                    0f, contrast, 0f, 0f, bright,
                    0f, 0f, contrast, 0f, bright,
                    0f, 0f, 0f, 1f, 0f
                ))
                cm.postConcat(shift)
            }
            MicroColorMode.COLOR -> Unit
        }
        if (opts.boostContrast) {
            val c = 1.28f
            val t = (-0.5f * c + 0.5f) * 255f
            cm.postConcat(ColorMatrix(floatArrayOf(
                c, 0f, 0f, 0f, t,
                0f, c, 0f, 0f, t,
                0f, 0f, c, 0f, t,
                0f, 0f, 0f, 1f, 0f
            )))
        }
        paint.colorFilter = ColorMatrixColorFilter(cm)
        canvas.drawBitmap(source, 0f, 0f, paint)

        if (opts.colorMode == MicroColorMode.BLACK_AND_WHITE) {
            val px = IntArray(w * h)
            out.getPixels(px, 0, w, 0, 0, w, h)
            for (i in px.indices) {
                val c = px[i]
                val lum = ((c shr 16) and 0xFF)
                px[i] = when {
                    lum < 168 -> Color.BLACK
                    lum > 210 -> Color.WHITE
                    else -> Color.rgb(lum, lum, lum)
                }
            }
            out.setPixels(px, 0, w, 0, 0, w, h)
        } else if (opts.sharpenTinyText) {
            applyFastUnsharpMask(out)
        }
        return out
    }

    private fun applyFastUnsharpMask(bmp: Bitmap) {
        val w = bmp.width
        val h = bmp.height
        if (w < 4 || h < 4) return
        val src = IntArray(w * h)
        val dst = IntArray(w * h)
        bmp.getPixels(src, 0, w, 0, 0, w, h)
        System.arraycopy(src, 0, dst, 0, src.size)
        for (y in 1 until h - 1) {
            val row = y * w
            for (x in 1 until w - 1) {
                val idx = row + x
                val c = src[idx]
                val l = src[idx - 1]
                val r = src[idx + 1]
                val t = src[idx - w]
                val b = src[idx + w]
                val nr = clamp255(((c shr 16) and 0xFF) * 5 - ((l shr 16) and 0xFF) - ((r shr 16) and 0xFF) - ((t shr 16) and 0xFF) - ((b shr 16) and 0xFF))
                val ng = clamp255(((c shr 8) and 0xFF) * 5 - ((l shr 8) and 0xFF) - ((r shr 8) and 0xFF) - ((t shr 8) and 0xFF) - ((b shr 8) and 0xFF))
                val nb = clamp255((c and 0xFF) * 5 - (l and 0xFF) - (r and 0xFF) - (t and 0xFF) - (b and 0xFF))
                // Blend 45% sharpened with original to avoid ringing noise
                val or = (c shr 16) and 0xFF
                val og = (c shr 8) and 0xFF
                val ob = c and 0xFF
                dst[idx] = Color.rgb(
                    (or * 55 + nr * 45) / 100,
                    (og * 55 + ng * 45) / 100,
                    (ob * 55 + nb * 45) / 100
                )
            }
        }
        bmp.setPixels(dst, 0, w, 0, 0, w, h)
    }

    private fun clamp255(v: Int): Int = v.coerceIn(0, 255)

    private fun drawWatermarkCircleNumberPdf(
        content: PDPageContentStream,
        fontBold: PDType1Font,
        pageNumber: Int,
        left: Float,
        bottom: Float,
        width: Float,
        height: Float,
        opacity: Float
    ) {
        val alpha = opacity.coerceIn(0.10f, 0.45f)
        val minSide = min(width, height).coerceAtLeast(8f)
        val radius = (minSide * 0.22f).coerceIn(7f, 52f)
        val cx = left + width / 2f
        val cy = bottom + height / 2f
        val k = 0.55228475f * radius

        val label = pageNumber.toString()
        var fontSize = radius * 1.15f
        val rawWidth = fontBold.getStringWidth(label) / 1000f * fontSize
        val maxTextWidth = radius * 1.48f
        if (rawWidth > maxTextWidth && rawWidth > 0f) {
            fontSize *= maxTextWidth / rawWidth
        }
        val textW = fontBold.getStringWidth(label) / 1000f * fontSize
        val strokeW = (radius * 0.095f).coerceIn(0.6f, 2.8f)

        content.saveGraphicsState()

        // Soft translucent circular tint fill so it stays subtle over text and diagrams
        val fillGs = PDExtendedGraphicsState().apply {
            nonStrokingAlphaConstant = (alpha * 0.16f).coerceIn(0.02f, 0.12f)
        }
        content.setGraphicsStateParameters(fillGs)
        content.setNonStrokingColor(0.16f, 0.22f, 0.30f)
        content.moveTo(cx + radius, cy)
        content.curveTo(cx + radius, cy + k, cx + k, cy + radius, cx, cy + radius)
        content.curveTo(cx - k, cy + radius, cx - radius, cy + k, cx - radius, cy)
        content.curveTo(cx - radius, cy - k, cx - k, cy - radius, cx, cy - radius)
        content.curveTo(cx + k, cy - radius, cx + radius, cy - k, cx + radius, cy)
        content.closePath()
        content.fill()

        // Crisp translucent round circle ring
        val strokeGs = PDExtendedGraphicsState().apply {
            strokingAlphaConstant = alpha
            nonStrokingAlphaConstant = (alpha * 1.18f).coerceAtMost(0.55f)
        }
        content.setGraphicsStateParameters(strokeGs)
        content.setStrokingColor(0.14f, 0.19f, 0.27f)
        content.setLineWidth(strokeW)
        content.moveTo(cx + radius, cy)
        content.curveTo(cx + radius, cy + k, cx + k, cy + radius, cx, cy + radius)
        content.curveTo(cx - k, cy + radius, cx - radius, cy + k, cx - radius, cy)
        content.curveTo(cx - radius, cy - k, cx - k, cy - radius, cx, cy - radius)
        content.curveTo(cx + k, cy - radius, cx + radius, cy - k, cx + radius, cy)
        content.closePath()
        content.stroke()

        // Bold centered sequential page number
        content.beginText()
        content.setFont(fontBold, fontSize)
        content.setNonStrokingColor(0.12f, 0.16f, 0.24f)
        content.newLineAtOffset(cx - textW / 2f, cy - fontSize * 0.34f)
        content.showText(label)
        content.endText()

        content.restoreGraphicsState()
    }

    private fun drawCutOrFoldMarks(
        content: PDPageContentStream,
        side: MicroSidePlan,
        isBooklet: Boolean
    ) {
        content.setStrokingColor(0.50f, 0.50f, 0.50f)
        content.setLineWidth(0.5f)
        if (isBooklet) {
            val midX = side.sheetWidthPt / 2f
            content.setLineDashPattern(floatArrayOf(4f, 4f), 0f)
            content.moveTo(midX, 0f)
            content.lineTo(midX, side.sheetHeightPt)
            content.stroke()
            content.setLineDashPattern(floatArrayOf(), 0f)
            // Staple marks near top/bottom quarters along center fold
            val stapleYs = listOf(side.sheetHeightPt * 0.25f, side.sheetHeightPt * 0.75f)
            for (sy in stapleYs) {
                content.moveTo(midX - 5f, sy)
                content.lineTo(midX + 5f, sy)
                content.stroke()
            }
        } else {
            val mark = 6f
            for (cell in side.cells) {
                val x1 = cell.cellLeftPt
                val y1 = cell.cellBottomPt
                val x2 = x1 + cell.cellWidthPt
                val y2 = y1 + cell.cellHeightPt
                content.moveTo(x1, y1); content.lineTo(x1 + mark, y1); content.stroke()
                content.moveTo(x1, y1); content.lineTo(x1, y1 + mark); content.stroke()
                content.moveTo(x2 - mark, y1); content.lineTo(x2, y1); content.stroke()
                content.moveTo(x2, y1); content.lineTo(x2, y1 + mark); content.stroke()
                content.moveTo(x1, y2); content.lineTo(x1 + mark, y2); content.stroke()
                content.moveTo(x1, y2 - mark); content.lineTo(x1, y2); content.stroke()
                content.moveTo(x2 - mark, y2); content.lineTo(x2, y2); content.stroke()
                content.moveTo(x2, y2 - mark); content.lineTo(x2, y2); content.stroke()
            }
            // Corner registration crosshairs for exact front-to-back print alignment
            val inset = 9f
            val arm = 4.5f
            val corners = listOf(
                inset to inset,
                (side.sheetWidthPt - inset) to inset,
                inset to (side.sheetHeightPt - inset),
                (side.sheetWidthPt - inset) to (side.sheetHeightPt - inset)
            )
            content.setStrokingColor(0.32f, 0.32f, 0.32f)
            content.setLineWidth(0.45f)
            for ((cx, cy) in corners) {
                content.moveTo(cx - arm, cy); content.lineTo(cx + arm, cy); content.stroke()
                content.moveTo(cx, cy - arm); content.lineTo(cx, cy + arm); content.stroke()
            }
        }
    }

    private fun addInstructionPage(outDoc: PDDocument, widthPt: Float, heightPt: Float, instruction: String) {
        val page = PDPage(PDRectangle(widthPt, heightPt))
        outDoc.addPage(page)
        PDPageContentStream(outDoc, page).use { cs ->
            val fontBold = PDType1Font.HELVETICA_BOLD
            val font = PDType1Font.HELVETICA
            cs.beginText()
            cs.setFont(fontBold, 16f)
            cs.newLineAtOffset(42f, heightPt - 64f)
            cs.showText("Dakhale Manual Duplex Print Instructions")
            cs.endText()

            var y = heightPt - 100f
            for (line in instruction.split("\n")) {
                cs.beginText()
                cs.setFont(font, 11f)
                cs.newLineAtOffset(42f, y)
                cs.showText(sanitizePdfText(line))
                cs.endText()
                y -= 18f
            }
        }
    }

    /**
     * Generates a 1-sheet double-sided duplex calibration test PDF with big arrows,
     * FRONT TOP / BACK TOP labels, corner crosshairs, and mm rulers on both sides.
     */
    suspend fun generateDuplexCalibrationPdf(
        outputFile: File,
        widthMm: Float = 210f,
        heightMm: Float = 297f
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val wPt = widthMm * MM_TO_PT
            val hPt = heightMm * MM_TO_PT
            PDDocument().use { doc ->
                val sides = listOf(Pair("FRONT", "FRONT TOP"), Pair("BACK", "BACK TOP"))
                for ((sideName, topLabel) in sides) {
                    val page = PDPage(PDRectangle(wPt, hPt))
                    doc.addPage(page)
                    PDPageContentStream(doc, page).use { cs ->
                        val bold = PDType1Font.HELVETICA_BOLD
                        val regular = PDType1Font.HELVETICA

                        // Border frame
                        cs.setStrokingColor(0.2f, 0.2f, 0.2f)
                        cs.setLineWidth(1.2f)
                        cs.addRect(10f * MM_TO_PT, 10f * MM_TO_PT, wPt - 20f * MM_TO_PT, hPt - 20f * MM_TO_PT)
                        cs.stroke()

                        // Top direction arrow
                        val cx = wPt / 2f
                        val arrowTopY = hPt - 18f * MM_TO_PT
                        cs.setLineWidth(2.4f)
                        cs.moveTo(cx, arrowTopY - 38f * MM_TO_PT)
                        cs.lineTo(cx, arrowTopY)
                        cs.stroke()
                        cs.moveTo(cx - 12f * MM_TO_PT, arrowTopY - 12f * MM_TO_PT)
                        cs.lineTo(cx, arrowTopY)
                        cs.lineTo(cx + 12f * MM_TO_PT, arrowTopY - 12f * MM_TO_PT)
                        cs.stroke()

                        cs.beginText()
                        cs.setFont(bold, 22f)
                        cs.newLineAtOffset(cx - 65f, hPt - 68f * MM_TO_PT)
                        cs.showText(topLabel)
                        cs.endText()

                        cs.beginText()
                        cs.setFont(regular, 12f)
                        cs.newLineAtOffset(36f, hPt / 2f + 16f)
                        cs.showText("Dakhale Duplex Calibration Test — $sideName SIDE")
                        cs.endText()

                        cs.beginText()
                        cs.setFont(regular, 10f)
                        cs.newLineAtOffset(36f, hPt / 2f - 4f)
                        cs.showText("Print double-sided. Check if FRONT TOP & BACK TOP arrows point the same way")
                        cs.endText()

                        cs.beginText()
                        cs.setFont(regular, 10f)
                        cs.newLineAtOffset(36f, hPt / 2f - 20f)
                        cs.showText("and hold up to light to measure any X/Y misalignment in mm using the rulers.")
                        cs.endText()

                        // Horizontal mm ruler along center-bottom
                        val rulerY = 30f * MM_TO_PT
                        cs.setLineWidth(0.7f)
                        cs.moveTo(20f * MM_TO_PT, rulerY)
                        cs.lineTo(wPt - 20f * MM_TO_PT, rulerY)
                        cs.stroke()
                        val totalMm = (widthMm - 40f).toInt()
                        for (mm in 0..totalMm step 5) {
                            val rx = (20f + mm) * MM_TO_PT
                            val tick = if (mm % 10 == 0) 6f * MM_TO_PT else 3f * MM_TO_PT
                            cs.moveTo(rx, rulerY)
                            cs.lineTo(rx, rulerY + tick)
                            cs.stroke()
                        }

                        // Vertical mm ruler along left edge
                        val rulerX = 20f * MM_TO_PT
                        cs.moveTo(rulerX, 30f * MM_TO_PT)
                        cs.lineTo(rulerX, hPt - 30f * MM_TO_PT)
                        cs.stroke()
                        val totalHMm = (heightMm - 60f).toInt()
                        for (mm in 0..totalHMm step 10) {
                            val ry = (30f + mm) * MM_TO_PT
                            cs.moveTo(rulerX, ry)
                            cs.lineTo(rulerX + 5f * MM_TO_PT, ry)
                            cs.stroke()
                        }

                        // Center crosshair
                        val cy = hPt / 2f - 50f * MM_TO_PT
                        cs.moveTo(cx - 10f * MM_TO_PT, cy)
                        cs.lineTo(cx + 10f * MM_TO_PT, cy)
                        cs.stroke()
                        cs.moveTo(cx, cy - 10f * MM_TO_PT)
                        cs.lineTo(cx, cy + 10f * MM_TO_PT)
                        cs.stroke()
                    }
                }
                outputFile.parentFile?.mkdirs()
                doc.save(outputFile)
            }
            outputFile
        }
    }

    /**
     * Renders a fast live preview Bitmap of one imposed sheet side directly via PdfRenderer.
     */
    fun renderSidePreviewBitmap(
        side: MicroSidePlan,
        sources: Map<String, MicroSourceDoc>,
        config: MicroNotesConfig,
        targetLongEdgePx: Int = 720,
        showGuides: Boolean = true,
        pageBitmapCache: MutableMap<String, Bitmap> = mutableMapOf(),
        sourceThumbMaxDim: Int = 260
    ): Bitmap {
        val aspect = side.sheetWidthPt / side.sheetHeightPt.coerceAtLeast(1f)
        val bmpW = if (aspect >= 1f) targetLongEdgePx else (targetLongEdgePx * aspect).roundToInt().coerceAtLeast(160)
        val bmpH = if (aspect >= 1f) (targetLongEdgePx / aspect).roundToInt().coerceAtLeast(160) else targetLongEdgePx
        val out = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.WHITE)

        val sx = bmpW / side.sheetWidthPt.coerceAtLeast(1f)
        val sy = bmpH / side.sheetHeightPt.coerceAtLeast(1f)

        canvas.save()
        if (side.rotationDegrees == 180) {
            canvas.rotate(180f, bmpW / 2f, bmpH / 2f)
        }
        canvas.translate(side.offsetXPt * sx, -side.offsetYPt * sy)

        // Draw binding/punch zone tint when guides are enabled
        if (showGuides) {
            val bindPaint = Paint().apply { color = Color.argb(42, 196, 80, 27) }
            if (side.bindingMarginLeftPt > 0f) {
                canvas.drawRect(0f, 0f, side.bindingMarginLeftPt * sx, bmpH.toFloat(), bindPaint)
            }
            if (side.bindingMarginRightPt > 0f) {
                canvas.drawRect((side.sheetWidthPt - side.bindingMarginRightPt) * sx, 0f, bmpW.toFloat(), bmpH.toFloat(), bindPaint)
            }
            if (side.bindingMarginTopPt > 0f) {
                canvas.drawRect(0f, 0f, bmpW.toFloat(), side.bindingMarginTopPt * sy, bindPaint)
            }
            if (side.bindingMarginBottomPt > 0f) {
                canvas.drawRect(0f, (side.sheetHeightPt - side.bindingMarginBottomPt) * sy, bmpW.toFloat(), bmpH.toFloat(), bindPaint)
            }
        }

        // Header line preview
        if (config.decorations.headerLine && side.headerText.isNotBlank()) {
            val hp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.DKGRAY
                textSize = (config.decorations.headerFontSizePt * sy).coerceAtLeast(8f)
            }
            val hx = (max(4f * MM_TO_PT, config.margins.sheetMarginMm * MM_TO_PT) + side.bindingMarginLeftPt) * sx
            val hy = (max(4f * MM_TO_PT, config.margins.sheetMarginMm * MM_TO_PT) + config.decorations.headerFontSizePt) * sy
            canvas.drawText(side.headerText, hx, hy, hp)
        }

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(160, 160, 160)
            style = Paint.Style.STROKE
            strokeWidth = 1f
        }
        val guideBlockFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (side.isFront) Color.argb(38, 0, 150, 136) else Color.argb(38, 229, 72, 77)
            style = Paint.Style.FILL
        }
        val guidePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (side.isFront) Color.argb(145, 0, 137, 123) else Color.argb(145, 220, 62, 68)
            style = Paint.Style.STROKE
            strokeWidth = 1.6f
        }
        val badgeBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (side.isFront) Color.argb(215, 0, 105, 92) else Color.argb(215, 185, 28, 28)
        }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            isFakeBoldText = true
            textSize = 22f
        }
        val smallNumPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.DKGRAY
            textAlign = Paint.Align.CENTER
            textSize = (config.decorations.pageNumFontSizePt * sy).coerceAtLeast(8.5f)
        }

        val imgPaint = Paint(Paint.FILTER_BITMAP_FLAG)
        if (config.imageOptions.colorMode != MicroColorMode.COLOR) {
            val cm = ColorMatrix().apply { setSaturation(0f) }
            imgPaint.colorFilter = ColorMatrixColorFilter(cm)
        }

        for (cell in side.cells) {
            val cLeft = cell.cellLeftPt * sx
            val cTop = (side.sheetHeightPt - cell.cellBottomPt - cell.cellHeightPt) * sy
            val cRight = (cell.cellLeftPt + cell.cellWidthPt) * sx
            val cBottom = (side.sheetHeightPt - cell.cellBottomPt) * sy

            val dLeft = cell.contentLeftPt * sx
            val dTop = (side.sheetHeightPt - cell.contentBottomPt - cell.contentHeightPt) * sy
            val dRight = (cell.contentLeftPt + cell.contentWidthPt) * sx
            val dBottom = (side.sheetHeightPt - cell.contentBottomPt) * sy

            if (showGuides) {
                canvas.drawRect(cLeft, cTop, cRight, cBottom, guideBlockFill)
            }

            val page = cell.page
            if (page != null && !page.isBlank) {
                val src = sources[page.sourceDocId]
                val cacheKey = "${page.sourceDocId}:${page.originalPageIndex0}:${page.extraRotationDeg}"
                val pageBmp = pageBitmapCache[cacheKey] ?: src?.let { s ->
                    renderSourceThumb(File(s.filePath), page.originalPageIndex0, page.extraRotationDeg, sourceThumbMaxDim)
                        ?.also { pageBitmapCache[cacheKey] = it }
                }
                if (pageBmp != null && !pageBmp.isRecycled) {
                    val srcRect = Rect(
                        (cell.cropRect.left * pageBmp.width).roundToInt().coerceIn(0, pageBmp.width - 1),
                        (cell.cropRect.top * pageBmp.height).roundToInt().coerceIn(0, pageBmp.height - 1),
                        (cell.cropRect.right * pageBmp.width).roundToInt().coerceIn(1, pageBmp.width),
                        (cell.cropRect.bottom * pageBmp.height).roundToInt().coerceIn(1, pageBmp.height)
                    )
                    canvas.drawBitmap(pageBmp, srcRect, RectF(dLeft, dTop, dRight, dBottom), imgPaint)
                } else {
                    canvas.drawRect(dLeft, dTop, dRight, dBottom, Paint().apply { color = Color.rgb(240, 236, 232) })
                }

                // Watermark-style round circle with bold sequential page number (zero content shift)
                if (config.decorations.watermarkPageNumbers && page.displayPageNumber1 > 0) {
                    val alpha = config.decorations.watermarkOpacity.coerceIn(0.10f, 0.45f)
                    val alphaInt = (alpha * 255f).roundToInt().coerceIn(20, 120)
                    val fillAlphaInt = (alpha * 0.16f * 255f).roundToInt().coerceIn(6, 36)
                    val textAlphaInt = ((alpha * 1.18f).coerceAtMost(0.55f) * 255f).roundToInt().coerceIn(26, 145)
                    val minSide = min(dRight - dLeft, dBottom - dTop).coerceAtLeast(16f)
                    val radius = (minSide * 0.22f).coerceIn(10f, 64f)
                    val bx = (dLeft + dRight) / 2f
                    val by = (dTop + dBottom) / 2f
                    val wmFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = Color.argb(fillAlphaInt, 41, 56, 77)
                        style = Paint.Style.FILL
                    }
                    val wmStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = Color.argb(alphaInt, 36, 48, 69)
                        style = Paint.Style.STROKE
                        strokeWidth = (radius * 0.095f).coerceIn(1.2f, 4.5f)
                    }
                    val wmText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = Color.argb(textAlphaInt, 31, 41, 61)
                        textAlign = Paint.Align.CENTER
                        isFakeBoldText = true
                        textSize = radius * 1.15f
                    }
                    val lbl = page.displayPageNumber1.toString()
                    val rawW = wmText.measureText(lbl)
                    val maxW = radius * 1.48f
                    if (rawW > maxW && rawW > 0f) {
                        wmText.textSize *= maxW / rawW
                    }
                    canvas.drawCircle(bx, by, radius, wmFill)
                    canvas.drawCircle(bx, by, radius, wmStroke)
                    val baselineY = by - (wmText.descent() + wmText.ascent()) / 2f
                    canvas.drawText(lbl, bx, baselineY, wmText)
                } else if (showGuides && page.displayPageNumber1 > 0) {
                    // Crisp high-contrast sequential page number badge when Guide blocks are enabled
                    val minSide = min(dRight - dLeft, dBottom - dTop).coerceAtLeast(24f)
                    val radius = (minSide * 0.19f).coerceIn(12f, 26f)
                    labelPaint.textSize = (radius * 1.15f).coerceIn(12f, 28f)
                    val bx = (dLeft + dRight) / 2f
                    val by = (dTop + dBottom) / 2f
                    canvas.drawCircle(bx, by, radius, badgeBg)
                    val textOffset = (labelPaint.descent() + labelPaint.ascent()) / 2f
                    canvas.drawText(page.displayPageNumber1.toString(), bx, by - textOffset, labelPaint)
                }

                // Small sequential page number pill inside the PDF page (never in the bottom background)
                if (config.decorations.cellPageNumbers && page.displayPageNumber1 > 0) {
                    val lbl = page.displayPageNumber1.toString()
                    val textW = smallNumPaint.measureText(lbl)
                    val fm = smallNumPaint.fontMetrics
                    val textH = (fm.descent - fm.ascent)
                    val padX = 4f
                    val padY = 2f
                    val pillW = (textW + padX * 2f).coerceAtMost((dRight - dLeft - 2f).coerceAtLeast(textW))
                    val pillH = (textH + padY * 2f).coerceAtMost((dBottom - dTop - 2f).coerceAtLeast(textH))
                    val insetBottom = ((dBottom - dTop) * 0.03f).coerceIn(3f, 8f)
                    val pillRect = RectF(
                        (dLeft + dRight - pillW) / 2f,
                        dBottom - insetBottom - pillH,
                        (dLeft + dRight + pillW) / 2f,
                        dBottom - insetBottom
                    )
                    val pillBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = Color.argb(242, 255, 255, 255)
                        style = Paint.Style.FILL
                    }
                    val pillStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = Color.argb(180, 180, 180, 180)
                        style = Paint.Style.STROKE
                        strokeWidth = 0.8f
                    }
                    canvas.drawRect(pillRect, pillBg)
                    canvas.drawRect(pillRect, pillStroke)
                    val baselineY = pillRect.centerY() - (fm.descent + fm.ascent) / 2f
                    canvas.drawText(lbl, pillRect.centerX(), baselineY, smallNumPaint)
                }
            } else {
                canvas.drawRect(cLeft, cTop, cRight, cBottom, Paint().apply { color = Color.rgb(247, 245, 243) })
            }

            if (config.decorations.slidesNotesSpace && !config.isBookletEffective) {
                val nx = cLeft + (cRight - cLeft) * 0.66f
                val nr = cRight - 3f
                var ny = cTop + 10f
                while (ny < cBottom - 6f) {
                    canvas.drawLine(nx, ny, nr, ny, borderPaint)
                    ny += 10f
                }
            }

            if (config.decorations.thinBorder && page != null && !page.isBlank) {
                canvas.drawRect(cLeft, cTop, cRight, cBottom, borderPaint)
            }
            if (showGuides) {
                canvas.drawRect(cLeft, cTop, cRight, cBottom, guidePaint)
            }
        }

        // Corner registration crosshairs preview when cut guides enabled
        if (config.decorations.cutOrFoldMarks && !config.isBookletEffective) {
            val regPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(175, 70, 70, 70)
                strokeWidth = 1.4f
            }
            val insetPx = 9f * sx
            val armPx = 5.5f * sx
            val pts = listOf(
                insetPx to insetPx,
                (bmpW - insetPx) to insetPx,
                insetPx to (bmpH - insetPx),
                (bmpW - insetPx) to (bmpH - insetPx)
            )
            for ((rx, ry) in pts) {
                canvas.drawLine(rx - armPx, ry, rx + armPx, ry, regPaint)
                canvas.drawLine(rx, ry - armPx, rx, ry + armPx, regPaint)
            }
        }

        if (config.isBookletEffective && (config.decorations.cutOrFoldMarks || showGuides)) {
            val midX = bmpW / 2f
            canvas.drawLine(midX, 0f, midX, bmpH.toFloat(), guidePaint)
        }

        canvas.restore()

        // Optional Measuring Ruler overlay (cm/mm ticks along top & left edges)
        if (config.showMeasuringRuler) {
            val rulerBg = Paint().apply { color = Color.argb(220, 245, 245, 245) }
            val rulerLine = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(60, 60, 60)
                strokeWidth = 1.1f
            }
            val rulerText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(40, 40, 40)
                textSize = (bmpW * 0.019f).coerceIn(10f, 16f)
            }
            val band = (bmpW * 0.032f).coerceIn(16f, 26f)
            canvas.drawRect(0f, 0f, bmpW.toFloat(), band, rulerBg)
            canvas.drawRect(0f, 0f, band, bmpH.toFloat(), rulerBg)
            val widthMm = side.sheetWidthPt / MM_TO_PT
            val heightMm = side.sheetHeightPt / MM_TO_PT
            val pxPerMmX = bmpW / widthMm.coerceAtLeast(1f)
            val pxPerMmY = bmpH / heightMm.coerceAtLeast(1f)
            for (mm in 0..widthMm.toInt() step 10) {
                val x = mm * pxPerMmX
                if (x > band) {
                    val tick = if (mm % 50 == 0) band * 0.6f else band * 0.35f
                    canvas.drawLine(x, band - tick, x, band, rulerLine)
                    if (mm % 50 == 0) {
                        canvas.drawText("${mm / 10}", x + 2f, band * 0.45f, rulerText)
                    }
                }
            }
            for (mm in 0..heightMm.toInt() step 10) {
                val y = mm * pxPerMmY
                if (y > band) {
                    val tick = if (mm % 50 == 0) band * 0.6f else band * 0.35f
                    canvas.drawLine(band - tick, y, band, y, rulerLine)
                    if (mm % 50 == 0) {
                        canvas.drawText("${mm / 10}", 2f, y + rulerText.textSize * 0.7f, rulerText)
                    }
                }
            }
        }

        return out
    }

    fun renderPageThumbnail(file: File, pageIndex0: Int, extraRotDeg: Int, maxDim: Int = 360): Bitmap? =
        renderSourceThumb(file, pageIndex0, extraRotDeg, maxDim)

    private fun renderSourceThumb(file: File, pageIndex0: Int, extraRotDeg: Int, maxDim: Int): Bitmap? {
        if (!file.exists()) return null
        return runCatching {
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    if (pageIndex0 !in 0 until renderer.pageCount) return@runCatching null
                    renderer.openPage(pageIndex0).use { page ->
                        val ratio = page.width.toFloat() / page.height.coerceAtLeast(1)
                        val w = if (ratio >= 1f) maxDim else (maxDim * ratio).roundToInt().coerceAtLeast(32)
                        val h = if (ratio >= 1f) (maxDim / ratio).roundToInt().coerceAtLeast(32) else maxDim
                        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                        bmp.eraseColor(Color.WHITE)
                        val m = AndroidMatrix().apply {
                            setScale(w.toFloat() / page.width.coerceAtLeast(1), h.toFloat() / page.height.coerceAtLeast(1))
                        }
                        page.render(bmp, null, m, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        val rot = ((extraRotDeg % 360) + 360) % 360
                        if (rot != 0) {
                            val rm = AndroidMatrix().apply { postRotate(rot.toFloat()) }
                            val rotated = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, rm, true)
                            if (rotated !== bmp) bmp.recycle()
                            rotated
                        } else bmp
                    }
                }
            }
        }.getOrNull()
    }

    private fun sanitizePdfText(text: String): String {
        return text.map { ch ->
            if (ch.code in 32..126) ch else ' '
        }.joinToString("")
    }
}
