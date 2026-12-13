package com.example.screenshot.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.example.screenshot.model.AddedTextLayer
import com.example.screenshot.model.BlurRedactLayer
import com.example.screenshot.model.FreehandStrokeLayer
import com.example.screenshot.model.HighlightLayer
import com.example.screenshot.model.InpaintMode
import com.example.screenshot.model.InpaintSample
import com.example.screenshot.model.MagnifierLayer
import com.example.screenshot.model.NumberStepLayer
import com.example.screenshot.model.ReplacedTextLayer
import com.example.screenshot.model.ScreenshotBackdropStyle
import com.example.screenshot.model.ScreenshotCropRect
import com.example.screenshot.model.ScreenshotFonts
import com.example.screenshot.model.ScreenshotFrameSpec
import com.example.screenshot.model.ScreenshotLayer
import com.example.screenshot.model.ScreenshotMarkupShapeType
import com.example.screenshot.model.ScreenshotPageState
import com.example.screenshot.model.ScreenshotRedactMode
import com.example.screenshot.model.ScreenshotScriptLanguage
import com.example.screenshot.model.ScreenshotStrokeStyle
import com.example.screenshot.model.ScreenshotTextAlign
import com.example.screenshot.model.ShapeLayer
import com.example.screenshot.model.SpotlightLayer
import com.example.screenshot.model.StickerLayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

data class BlockAppearanceAnalysis(
    val inpaintSample: InpaintSample,
    val estimatedTextColorArgb: Long,
    val estimatedFontSizePx: Float,
    val estimatedBold: Boolean,
    val estimatedItalic: Boolean,
    val estimatedAlign: ScreenshotTextAlign,
    val estimatedFontId: String
)

class TextInpaintAndRenderEngine(private val context: Context? = null) {

    fun analyzeBlockAppearance(
        bitmap: Bitmap,
        leftPx: Float,
        topPx: Float,
        rightPx: Float,
        bottomPx: Float,
        text: String,
        scriptLanguage: ScreenshotScriptLanguage = ScreenshotScriptLanguage.AUTO
    ): BlockAppearanceAnalysis {
        val w = bitmap.width
        val h = bitmap.height
        val l = leftPx.roundToInt().coerceIn(0, (w - 2).coerceAtLeast(0))
        val t = topPx.roundToInt().coerceIn(0, (h - 2).coerceAtLeast(0))
        val r = rightPx.roundToInt().coerceIn((l + 1).coerceAtMost(w - 1), w - 1)
        val b = bottomPx.roundToInt().coerceIn((t + 1).coerceAtMost(h - 1), h - 1)
        val bw = (r - l).coerceAtLeast(1)
        val bh = (b - t).coerceAtLeast(1)

        // Sample exterior perimeter ring pixels (3-5px outside glyph bounds) for clean background estimation
        val padX = max(3, min(10, bw / 14))
        val padY = max(2, min(8, bh / 8))
        val ringL = (l - padX).coerceAtLeast(0)
        val ringR = (r + padX).coerceAtMost(w - 1)
        val ringT = (t - padY).coerceAtLeast(0)
        val ringB = (b + padY).coerceAtMost(h - 1)

        val topSamples = ArrayList<Int>(32)
        val botSamples = ArrayList<Int>(32)
        val leftSamples = ArrayList<Int>(16)
        val rightSamples = ArrayList<Int>(16)
        val allBorder = ArrayList<Int>(96)

        val xStep = max(1, (ringR - ringL) / 24)
        for (x in ringL..ringR step xStep) {
            val cTop = bitmap.getPixel(x, ringT)
            val cBot = bitmap.getPixel(x, ringB)
            topSamples.add(cTop)
            botSamples.add(cBot)
            allBorder.add(cTop)
            allBorder.add(cBot)
        }
        val yStep = max(1, (ringB - ringT) / 10)
        for (y in ringT..ringB step yStep) {
            val cL = bitmap.getPixel(ringL, y)
            val cR = bitmap.getPixel(ringR, y)
            leftSamples.add(cL)
            rightSamples.add(cR)
            allBorder.add(cL)
            allBorder.add(cR)
        }

        val bgMedian = medianColor(allBorder)
        val bgVariance = colorVariance(allBorder, bgMedian)
        val topMed = medianColor(topSamples)
        val botMed = medianColor(botSamples)
        val leftMed = medianColor(leftSamples)
        val rightMed = medianColor(rightSamples)

        val vDiff = colorDistance(topMed, botMed)
        val hDiff = colorDistance(leftMed, rightMed)
        val topVar = colorVariance(topSamples, topMed)
        val botVar = colorVariance(botSamples, botMed)
        val leftVar = colorVariance(leftSamples, leftMed)
        val rightVar = colorVariance(rightSamples, rightMed)
        val sample = when {
            vDiff > 18f && vDiff >= hDiff && topVar < 700f && botVar < 700f -> InpaintSample(
                mode = InpaintMode.VERTICAL_GRADIENT,
                primaryColorArgb = (topMed.toLong() and 0xFFFFFFFFL),
                secondaryColorArgb = (botMed.toLong() and 0xFFFFFFFFL)
            )
            hDiff > 18f && leftVar < 700f && rightVar < 700f -> InpaintSample(
                mode = InpaintMode.HORIZONTAL_GRADIENT,
                primaryColorArgb = (leftMed.toLong() and 0xFFFFFFFFL),
                secondaryColorArgb = (rightMed.toLong() and 0xFFFFFFFFL)
            )
            bgVariance > 1900f -> InpaintSample(
                mode = InpaintMode.COMPLEX_BLUR,
                primaryColorArgb = (bgMedian.toLong() and 0xFFFFFFFFL),
                secondaryColorArgb = (botMed.toLong() and 0xFFFFFFFFL)
            )
            else -> InpaintSample(
                mode = InpaintMode.SOLID,
                primaryColorArgb = (bgMedian.toLong() and 0xFFFFFFFFL),
                secondaryColorArgb = (bgMedian.toLong() and 0xFFFFFFFFL)
            )
        }

        // Cluster foreground pixels inside [l..r, t..b] contrasting strongly with the local background
        val bgLuma = luma(bgMedian)
        var fgWeightSum = 0L
        var sumR = 0L
        var sumG = 0L
        var sumB = 0L
        var inkPixelCount = 0
        var interiorTotal = 0

        val spanX = (ringR - ringL).coerceAtLeast(1).toFloat()
        val spanY = (ringB - ringT).coerceAtLeast(1).toFloat()
        val inXStep = max(1, bw / 140)
        val inYStep = max(1, bh / 40)
        for (y in t..b step inYStep) {
            val rowRefBg = if (sample.mode == InpaintMode.VERTICAL_GRADIENT) {
                blendArgb(topMed, botMed, (y - ringT) / spanY)
            } else {
                bgMedian
            }
            for (x in l..r step inXStep) {
                interiorTotal++
                val c = bitmap.getPixel(x, y)
                val localBg = when (sample.mode) {
                    InpaintMode.VERTICAL_GRADIENT -> rowRefBg
                    InpaintMode.HORIZONTAL_GRADIENT -> blendArgb(leftMed, rightMed, (x - ringL) / spanX)
                    else -> bgMedian
                }
                val dist = colorDistance(c, localBg)
                if (dist > 34f) {
                    val weight = dist.toLong().coerceIn(1L, 400L)
                    sumR += Color.red(c) * weight
                    sumG += Color.green(c) * weight
                    sumB += Color.blue(c) * weight
                    fgWeightSum += weight
                    inkPixelCount++
                }
            }
        }

        val estimatedInkArgb = if (fgWeightSum > 0L) {
            val ir = (sumR / fgWeightSum).toInt().coerceIn(0, 255)
            val ig = (sumG / fgWeightSum).toInt().coerceIn(0, 255)
            val ib = (sumB / fgWeightSum).toInt().coerceIn(0, 255)
            ((0xFF shl 24) or (ir shl 16) or (ig shl 8) or ib).toLong() and 0xFFFFFFFFL
        } else {
            if (bgLuma > 135) 0xFF1F1A17L else 0xFFF8FAFC
        }

        val inkDensity = if (interiorTotal > 0) inkPixelCount.toFloat() / interiorTotal else 0f
        val estimatedBold = inkDensity > 0.27f
        val estimatedFontSizePx = (bh * 0.78f).coerceIn(12f, 240f)
        val fontId = ScreenshotFonts.recommendFontForText(text, scriptLanguage)

        return BlockAppearanceAnalysis(
            inpaintSample = sample,
            estimatedTextColorArgb = estimatedInkArgb,
            estimatedFontSizePx = estimatedFontSizePx,
            estimatedBold = estimatedBold,
            estimatedItalic = false,
            estimatedAlign = ScreenshotTextAlign.START,
            estimatedFontId = fontId
        )
    }

    fun applyInpaintToCanvas(
        canvas: Canvas,
        sourceBitmap: Bitmap,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        sample: InpaintSample
    ) {
        val pad = max(2f, min(6f, (bottom - top) * 0.08f))
        val l = (left - pad).coerceAtLeast(0f)
        val t = (top - pad).coerceAtLeast(0f)
        val r = (right + pad).coerceAtMost(sourceBitmap.width.toFloat())
        val b = (bottom + pad).coerceAtMost(sourceBitmap.height.toFloat())
        if (r <= l || b <= t) return

        val rect = RectF(l, t, r, b)
        when (sample.mode) {
            InpaintMode.SOLID -> {
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.FILL
                    color = sample.primaryColorArgb.toInt()
                }
                canvas.drawRoundRect(rect, 3f, 3f, p)
            }
            InpaintMode.VERTICAL_GRADIENT -> {
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.FILL
                    shader = LinearGradient(
                        l, t, l, b,
                        sample.primaryColorArgb.toInt(),
                        sample.secondaryColorArgb.toInt(),
                        Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRoundRect(rect, 3f, 3f, p)
            }
            InpaintMode.HORIZONTAL_GRADIENT -> {
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.FILL
                    shader = LinearGradient(
                        l, t, r, t,
                        sample.primaryColorArgb.toInt(),
                        sample.secondaryColorArgb.toInt(),
                        Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRoundRect(rect, 3f, 3f, p)
            }
            InpaintMode.COMPLEX_BLUR -> {
                drawComplexPatchBlur(canvas, sourceBitmap, rect, sample.primaryColorArgb.toInt())
            }
        }
    }

    private fun drawComplexPatchBlur(
        canvas: Canvas,
        sourceBitmap: Bitmap,
        rect: RectF,
        fallbackColor: Int
    ) {
        val l = rect.left.roundToInt().coerceIn(0, (sourceBitmap.width - 1).coerceAtLeast(0))
        val t = rect.top.roundToInt().coerceIn(0, (sourceBitmap.height - 1).coerceAtLeast(0))
        val r = rect.right.roundToInt().coerceIn((l + 1).coerceAtMost(sourceBitmap.width), sourceBitmap.width)
        val b = rect.bottom.roundToInt().coerceIn((t + 1).coerceAtMost(sourceBitmap.height), sourceBitmap.height)
        val rw = (r - l).coerceAtLeast(2)
        val rh = (b - t).coerceAtLeast(2)

        // Blend perimeter clean strips inward to erase foreground glyphs while keeping surrounding texture
        val patch = Bitmap.createBitmap(rw, rh, Bitmap.Config.ARGB_8888)
        val topRow = max(0, t - 3)
        val botRow = min(sourceBitmap.height - 1, b + 2)
        val leftCol = max(0, l - 3)
        val rightCol = min(sourceBitmap.width - 1, r + 2)
        val px = IntArray(rw * rh)
        for (y in 0 until rh) {
            val v = y.toFloat() / (rh - 1).coerceAtLeast(1)
            val srcTop = sourceBitmap.getPixel((l + rw / 2).coerceIn(0, sourceBitmap.width - 1), topRow)
            for (x in 0 until rw) {
                val u = x.toFloat() / (rw - 1).coerceAtLeast(1)
                val sx = (l + x).coerceIn(0, sourceBitmap.width - 1)
                val cTop = sourceBitmap.getPixel(sx, topRow)
                val cBot = sourceBitmap.getPixel(sx, botRow)
                val sy = (t + y).coerceIn(0, sourceBitmap.height - 1)
                val cLeft = sourceBitmap.getPixel(leftCol, sy)
                val cRight = sourceBitmap.getPixel(rightCol, sy)

                val vCol = blendArgb(cTop, cBot, v)
                val hCol = blendArgb(cLeft, cRight, u)
                val edgeWeight = 1f - 4f * u * (1f - u) * v * (1f - v)
                val mixed = blendArgb(vCol, hCol, 0.45f)
                px[y * rw + x] = blendArgb(fallbackColor, mixed, edgeWeight.coerceIn(0.45f, 1f))
                if (srcTop == 0) {
                    px[y * rw + x] = mixed
                }
            }
        }
        patch.setPixels(px, 0, rw, 0, 0, rw, rh)
        canvas.drawBitmap(patch, null, rect, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
        patch.recycle()
    }

    suspend fun renderCompositeBitmap(
        sourceBitmap: Bitmap,
        pageState: ScreenshotPageState,
        maxLongSide: Int = 4096
    ): Bitmap = withContext(Dispatchers.Default) {
        coroutineContext.ensureActive()
        val srcW = sourceBitmap.width.coerceAtLeast(1)
        val srcH = sourceBitmap.height.coerceAtLeast(1)
        val scaleDown = min(1f, maxLongSide.toFloat() / max(srcW, srcH))
        val workW = (srcW * scaleDown).roundToInt().coerceAtLeast(1)
        val workH = (srcH * scaleDown).roundToInt().coerceAtLeast(1)

        val workBitmap = Bitmap.createBitmap(workW, workH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(workBitmap)
        val drawScaleX = workW.toFloat() / srcW
        val drawScaleY = workH.toFloat() / srcH
        canvas.drawBitmap(
            sourceBitmap,
            Rect(0, 0, srcW, srcH),
            RectF(0f, 0f, workW.toFloat(), workH.toFloat()),
            Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        )

        canvas.save()
        canvas.scale(drawScaleX, drawScaleY)

        // 1. Inpaint deleted detected blocks
        val blockMap = pageState.detectedBlocks.associateBy { it.id }
        for (delId in pageState.deletedBlockIds) {
            val blk = blockMap[delId] ?: continue
            val sample = pageState.deletedBlockSamples[delId] ?: blk.inpaintSample
            applyInpaintToCanvas(
                canvas = canvas,
                sourceBitmap = sourceBitmap,
                left = blk.left,
                top = blk.top,
                right = blk.right,
                bottom = blk.bottom,
                sample = sample
            )
        }

        // 2. Render ordered layers
        val orderedLayers = pageState.layers
            .filter { it.isVisible }
            .sortedBy { it.zIndex }

        for (layer in orderedLayers) {
            coroutineContext.ensureActive()
            when (layer) {
                is ReplacedTextLayer -> {
                    applyInpaintToCanvas(
                        canvas = canvas,
                        sourceBitmap = sourceBitmap,
                        left = layer.inpaintLeftPx,
                        top = layer.inpaintTopPx,
                        right = layer.inpaintRightPx,
                        bottom = layer.inpaintBottomPx,
                        sample = layer.inpaintSample
                    )
                    drawTextLayer(
                        canvas = canvas,
                        text = layer.text,
                        x = layer.xPx,
                        y = layer.yPx,
                        width = layer.widthPx,
                        height = layer.heightPx,
                        rotationDeg = layer.rotationDeg,
                        fontId = layer.fontId,
                        fontSizePx = layer.fontSizePx,
                        textColorArgb = layer.textColorArgb,
                        bold = layer.bold,
                        italic = layer.italic,
                        underline = layer.underline,
                        highlightColorArgb = layer.highlightColorArgb,
                        backgroundFillArgb = layer.backgroundFillArgb,
                        strokeColorArgb = layer.strokeColorArgb,
                        strokeWidthPx = layer.strokeWidthPx,
                        shadowEnabled = layer.shadowEnabled,
                        align = layer.align,
                        lineSpacingMult = layer.lineSpacingMult,
                        opacity = layer.opacity
                    )
                }
                is AddedTextLayer -> {
                    drawTextLayer(
                        canvas = canvas,
                        text = layer.text,
                        x = layer.xPx,
                        y = layer.yPx,
                        width = layer.widthPx,
                        height = layer.heightPx,
                        rotationDeg = layer.rotationDeg,
                        fontId = layer.fontId,
                        fontSizePx = layer.fontSizePx,
                        textColorArgb = layer.textColorArgb,
                        bold = layer.bold,
                        italic = layer.italic,
                        underline = layer.underline,
                        highlightColorArgb = layer.highlightColorArgb,
                        backgroundFillArgb = layer.backgroundFillArgb,
                        strokeColorArgb = layer.strokeColorArgb,
                        strokeWidthPx = layer.strokeWidthPx,
                        shadowEnabled = layer.shadowEnabled,
                        align = layer.align,
                        lineSpacingMult = layer.lineSpacingMult,
                        opacity = layer.opacity
                    )
                }
                is HighlightLayer -> drawHighlightLayer(canvas, layer)
                is FreehandStrokeLayer -> drawStrokeLayer(canvas, layer)
                is ShapeLayer -> drawShapeLayer(canvas, layer)
                is NumberStepLayer -> drawStepBadgeLayer(canvas, layer)
                is StickerLayer -> drawStickerLayer(canvas, layer)
                is BlurRedactLayer -> {
                    canvas.restore()
                    applyIrreversibleBlurRedact(
                        targetBitmap = workBitmap,
                        layer = layer,
                        scaleX = drawScaleX,
                        scaleY = drawScaleY
                    )
                    canvas.save()
                    canvas.scale(drawScaleX, drawScaleY)
                }
                is SpotlightLayer -> drawSpotlightLayer(canvas, srcW.toFloat(), srcH.toFloat(), layer)
                is MagnifierLayer -> drawMagnifierLayer(canvas, workBitmap, layer, drawScaleX, drawScaleY)
            }
        }

        canvas.restore()

        // 3. Apply crop / rotate / flip / resize
        val cropped = applyCropRotateFlipResize(workBitmap, pageState.cropSpec)
        if (cropped !== workBitmap) workBitmap.recycle()

        // 4. Apply frame / device mockup / backdrop
        val framed = applyFrameAndBackdrop(cropped, pageState.frameSpec)
        if (framed !== cropped) cropped.recycle()
        framed
    }

    private fun drawTextLayer(
        canvas: Canvas,
        text: String,
        x: Float,
        y: Float,
        width: Float,
        height: Float,
        rotationDeg: Float,
        fontId: String,
        fontSizePx: Float,
        textColorArgb: Long,
        bold: Boolean,
        italic: Boolean,
        underline: Boolean,
        highlightColorArgb: Long?,
        backgroundFillArgb: Long?,
        strokeColorArgb: Long?,
        strokeWidthPx: Float,
        shadowEnabled: Boolean,
        align: ScreenshotTextAlign,
        lineSpacingMult: Float,
        opacity: Float
    ) {
        if (text.isEmpty()) return
        val boxW = width.coerceAtLeast(24f)
        val boxH = height.coerceAtLeast(16f)
        val cx = x + boxW * 0.5f
        val cy = y + boxH * 0.5f
        val alpha255 = (opacity.coerceIn(0f, 1f) * 255f).roundToInt()

        canvas.save()
        if (abs(rotationDeg) > 0.1f) {
            canvas.rotate(rotationDeg, cx, cy)
        }
        canvas.translate(x, y)

        backgroundFillArgb?.let { bg ->
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = applyAlpha(bg.toInt(), alpha255)
            }
            canvas.drawRoundRect(RectF(-4f, -2f, boxW + 4f, boxH + 2f), 8f, 8f, bgPaint)
        }
        highlightColorArgb?.let { hl ->
            val hlPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = applyAlpha(hl.toInt(), (alpha255 * 0.45f).roundToInt())
            }
            canvas.drawRoundRect(RectF(0f, 0f, boxW, boxH), 4f, 4f, hlPaint)
        }

        val typeface: Typeface = ScreenshotFonts.resolveTypeface(context, fontId, bold, italic)
        val layoutAlign = when (align) {
            ScreenshotTextAlign.START -> Layout.Alignment.ALIGN_NORMAL
            ScreenshotTextAlign.CENTER -> Layout.Alignment.ALIGN_CENTER
            ScreenshotTextAlign.END -> Layout.Alignment.ALIGN_OPPOSITE
        }

        val tp = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            this.typeface = typeface
            textSize = fontSizePx.coerceIn(10f, 320f)
            color = applyAlpha(textColorArgb.toInt(), alpha255)
            isUnderlineText = underline
            if (shadowEnabled) {
                setShadowLayer(4f, 1.5f, 2f, Color.argb((alpha255 * 0.45f).roundToInt(), 0, 0, 0))
            }
        }

        if (strokeColorArgb != null && strokeWidthPx > 0.2f) {
            val strokeTp = TextPaint(tp).apply {
                style = Paint.Style.STROKE
                strokeWidth = strokeWidthPx * 2f
                strokeJoin = Paint.Join.ROUND
                color = applyAlpha(strokeColorArgb.toInt(), alpha255)
                clearShadowLayer()
            }
            @Suppress("DEPRECATION")
            val strokeLayout = StaticLayout(
                text, strokeTp, boxW.roundToInt().coerceAtLeast(16),
                layoutAlign, lineSpacingMult.coerceIn(0.8f, 2.2f), 0f, false
            )
            strokeLayout.draw(canvas)
        }

        @Suppress("DEPRECATION")
        val fillLayout = StaticLayout(
            text, tp, boxW.roundToInt().coerceAtLeast(16),
            layoutAlign, lineSpacingMult.coerceIn(0.8f, 2.2f), 0f, false
        )
        fillLayout.draw(canvas)
        canvas.restore()
    }

    private fun drawHighlightLayer(canvas: Canvas, layer: HighlightLayer) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = applyAlpha(layer.colorArgb.toInt(), (layer.opacity.coerceIn(0f, 1f) * 255f).roundToInt())
        }
        val l = min(layer.leftPx, layer.rightPx)
        val r = max(layer.leftPx, layer.rightPx)
        val t = min(layer.topPx, layer.bottomPx)
        val b = max(layer.topPx, layer.bottomPx)
        canvas.save()
        if (abs(layer.rotationDeg) > 0.1f) {
            canvas.rotate(layer.rotationDeg, (l + r) * 0.5f, (t + b) * 0.5f)
        }
        canvas.drawRoundRect(RectF(l, t, r, b), 6f, 6f, p)
        canvas.restore()
    }

    private fun drawStrokeLayer(canvas: Canvas, layer: FreehandStrokeLayer) {
        if (layer.points.size < 2) return
        val effectiveAlpha = if (layer.style == ScreenshotStrokeStyle.MARKER) {
            (layer.opacity * 0.48f).coerceIn(0.1f, 1f)
        } else {
            layer.opacity.coerceIn(0f, 1f)
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            strokeWidth = if (layer.style == ScreenshotStrokeStyle.MARKER) layer.strokeWidthPx * 2.2f else layer.strokeWidthPx
            color = applyAlpha(layer.colorArgb.toInt(), (effectiveAlpha * 255f).roundToInt())
        }
        val path = Path().apply {
            val first = layer.points.first()
            moveTo(first.x, first.y)
            for (i in 1 until layer.points.size) {
                val prev = layer.points[i - 1]
                val curr = layer.points[i]
                quadTo(prev.x, prev.y, (prev.x + curr.x) * 0.5f, (prev.y + curr.y) * 0.5f)
            }
            val last = layer.points.last()
            lineTo(last.x, last.y)
        }
        canvas.drawPath(path, paint)
    }

    private fun drawShapeLayer(canvas: Canvas, layer: ShapeLayer) {
        val l = min(layer.leftPx, layer.rightPx)
        val r = max(layer.leftPx, layer.rightPx)
        val t = min(layer.topPx, layer.bottomPx)
        val b = max(layer.topPx, layer.bottomPx)
        val alpha = (layer.opacity.coerceIn(0f, 1f) * 255f).roundToInt()

        canvas.save()
        if (abs(layer.rotationDeg) > 0.1f) {
            canvas.rotate(layer.rotationDeg, (l + r) * 0.5f, (t + b) * 0.5f)
        }

        val fillPaint = layer.fillColorArgb?.let { fc ->
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = applyAlpha(fc.toInt(), alpha)
            }
        }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = layer.strokeWidthPx.coerceAtLeast(1.5f)
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            color = applyAlpha(layer.strokeColorArgb.toInt(), alpha)
        }
        val rect = RectF(l, t, r, b)

        when (layer.shapeType) {
            ScreenshotMarkupShapeType.RECT -> {
                fillPaint?.let { canvas.drawRect(rect, it) }
                canvas.drawRect(rect, strokePaint)
            }
            ScreenshotMarkupShapeType.ROUNDED_RECT -> {
                val rad = min(rect.width(), rect.height()) * 0.16f
                fillPaint?.let { canvas.drawRoundRect(rect, rad, rad, it) }
                canvas.drawRoundRect(rect, rad, rad, strokePaint)
            }
            ScreenshotMarkupShapeType.ELLIPSE -> {
                fillPaint?.let { canvas.drawOval(rect, it) }
                canvas.drawOval(rect, strokePaint)
            }
            ScreenshotMarkupShapeType.LINE -> {
                canvas.drawLine(layer.leftPx, layer.topPx, layer.rightPx, layer.bottomPx, strokePaint)
            }
            ScreenshotMarkupShapeType.ARROW -> {
                val sx = layer.leftPx
                val sy = layer.topPx
                val ex = layer.rightPx
                val ey = layer.bottomPx
                canvas.drawLine(sx, sy, ex, ey, strokePaint)
                val angle = atan2((ey - sy).toDouble(), (ex - sx).toDouble())
                val headLen = max(20f, layer.strokeWidthPx * 3.8f)
                val a1 = angle - Math.toRadians(28.0)
                val a2 = angle + Math.toRadians(28.0)
                val p1x = (ex - headLen * cos(a1)).toFloat()
                val p1y = (ey - headLen * sin(a1)).toFloat()
                val p2x = (ex - headLen * cos(a2)).toFloat()
                val p2y = (ey - headLen * sin(a2)).toFloat()
                val headPath = Path().apply {
                    moveTo(ex, ey)
                    lineTo(p1x, p1y)
                    moveTo(ex, ey)
                    lineTo(p2x, p2y)
                }
                canvas.drawPath(headPath, strokePaint)
            }
            ScreenshotMarkupShapeType.CALLOUT -> {
                val rad = min(rect.width(), rect.height()) * 0.22f
                val bubbleFill = fillPaint ?: Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.FILL
                    color = applyAlpha(0xFFFFFFFF.toInt(), alpha)
                }
                val tailH = (rect.height() * 0.22f).coerceIn(14f, 34f)
                val body = RectF(l, t, r, (b - tailH).coerceAtLeast(t + 16f))
                canvas.drawRoundRect(body, rad, rad, bubbleFill)
                canvas.drawRoundRect(body, rad, rad, strokePaint)
                val tailPath = Path().apply {
                    val tx = l + rect.width() * 0.25f
                    moveTo(tx, body.bottom - 1f)
                    lineTo(tx - tailH * 0.35f, b)
                    lineTo(tx + tailH * 0.55f, body.bottom - 1f)
                    close()
                }
                canvas.drawPath(tailPath, bubbleFill)
                canvas.drawPath(tailPath, strokePaint)
                if (layer.calloutText.isNotBlank()) {
                    val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = applyAlpha(0xFF1F1A17.toInt(), alpha)
                        textSize = (body.height() * 0.38f).coerceIn(16f, 44f)
                        textAlign = Paint.Align.CENTER
                    }
                    canvas.drawText(
                        layer.calloutText,
                        body.centerX(),
                        body.centerY() + tp.textSize * 0.35f,
                        tp
                    )
                }
            }
        }
        canvas.restore()
    }

    private fun drawStepBadgeLayer(canvas: Canvas, layer: NumberStepLayer) {
        val alpha = (layer.opacity.coerceIn(0f, 1f) * 255f).roundToInt()
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = applyAlpha(layer.badgeColorArgb.toInt(), alpha)
        }
        val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = max(2f, layer.radiusPx * 0.14f)
            color = applyAlpha(Color.WHITE, alpha)
        }
        canvas.drawCircle(layer.centerXPx, layer.centerYPx, layer.radiusPx, fill)
        canvas.drawCircle(layer.centerXPx, layer.centerYPx, layer.radiusPx, ring)
        val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = applyAlpha(layer.textColorArgb.toInt(), alpha)
            textSize = (layer.radiusPx * 1.15f).coerceIn(14f, 96f)
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
        }
        val fm = tp.fontMetrics
        val baseline = layer.centerYPx - (fm.ascent + fm.descent) * 0.5f
        canvas.drawText(layer.number.toString(), layer.centerXPx, baseline, tp)
    }

    private fun drawStickerLayer(canvas: Canvas, layer: StickerLayer) {
        val alpha = (layer.opacity.coerceIn(0f, 1f) * 255f).roundToInt()
        val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = layer.sizePx.coerceIn(24f, 320f)
            textAlign = Paint.Align.CENTER
            this.alpha = alpha
        }
        canvas.save()
        if (abs(layer.rotationDeg) > 0.1f) {
            canvas.rotate(layer.rotationDeg, layer.centerXPx, layer.centerYPx)
        }
        val fm = tp.fontMetrics
        val baseline = layer.centerYPx - (fm.ascent + fm.descent) * 0.5f
        canvas.drawText(layer.emoji, layer.centerXPx, baseline, tp)
        canvas.restore()
    }

    /**
     * Irreversibly bakes pixelation, blur, or solid redaction directly into the target bitmap buffer
     * so masked content cannot be recovered from the exported image.
     */
    private fun applyIrreversibleBlurRedact(
        targetBitmap: Bitmap,
        layer: BlurRedactLayer,
        scaleX: Float,
        scaleY: Float
    ) {
        val bw = targetBitmap.width
        val bh = targetBitmap.height
        val l = (min(layer.leftPx, layer.rightPx) * scaleX).roundToInt().coerceIn(0, bw - 1)
        val t = (min(layer.topPx, layer.bottomPx) * scaleY).roundToInt().coerceIn(0, bh - 1)
        val r = (max(layer.leftPx, layer.rightPx) * scaleX).roundToInt().coerceIn(l + 1, bw)
        val b = (max(layer.topPx, layer.bottomPx) * scaleY).roundToInt().coerceIn(t + 1, bh)
        val rw = r - l
        val rh = b - t
        if (rw <= 0 || rh <= 0) return

        val pixels = IntArray(rw * rh)
        targetBitmap.getPixels(pixels, 0, rw, l, t, rw, rh)

        when (layer.mode) {
            ScreenshotRedactMode.SOLID_BLACK -> {
                pixels.fill(0xFF0F1115.toInt())
            }
            ScreenshotRedactMode.PIXELATE -> {
                val block = max(6, (min(rw, rh) * 0.14f * (0.4f + layer.intensity)).roundToInt())
                for (by in 0 until rh step block) {
                    val yEnd = min(rh, by + block)
                    for (bx in 0 until rw step block) {
                        val xEnd = min(rw, bx + block)
                        var sr = 0L; var sg = 0L; var sb = 0L; var cnt = 0
                        for (y in by until yEnd) {
                            val row = y * rw
                            for (x in bx until xEnd) {
                                val c = pixels[row + x]
                                sr += (c shr 16) and 0xFF
                                sg += (c shr 8) and 0xFF
                                sb += c and 0xFF
                                cnt++
                            }
                        }
                        val avg = (0xFF shl 24) or
                            (((sr / cnt).toInt() and 0xFF) shl 16) or
                            (((sg / cnt).toInt() and 0xFF) shl 8) or
                            ((sb / cnt).toInt() and 0xFF)
                        for (y in by until yEnd) {
                            val row = y * rw
                            for (x in bx until xEnd) {
                                pixels[row + x] = avg
                            }
                        }
                    }
                }
            }
            ScreenshotRedactMode.BLUR -> {
                // Multi-pass separable box blur destroys fine glyphs irreversibly
                val radius = max(5, (14f * layer.intensity).roundToInt()).coerceAtMost(24)
                val tmp = IntArray(pixels.size)
                repeat(3) {
                    // Horizontal pass
                    for (y in 0 until rh) {
                        val row = y * rw
                        for (x in 0 until rw) {
                            val a = (x - radius).coerceAtLeast(0)
                            val z = (x + radius).coerceAtMost(rw - 1)
                            var sr = 0; var sg = 0; var sb = 0
                            for (k in a..z) {
                                val c = pixels[row + k]
                                sr += (c shr 16) and 0xFF
                                sg += (c shr 8) and 0xFF
                                sb += c and 0xFF
                            }
                            val cnt = z - a + 1
                            tmp[row + x] = (0xFF shl 24) or ((sr / cnt) shl 16) or ((sg / cnt) shl 8) or (sb / cnt)
                        }
                    }
                    // Vertical pass
                    for (y in 0 until rh) {
                        val a = (y - radius).coerceAtLeast(0)
                        val z = (y + radius).coerceAtMost(rh - 1)
                        val cnt = z - a + 1
                        val outRow = y * rw
                        for (x in 0 until rw) {
                            var sr = 0; var sg = 0; var sb = 0
                            for (k in a..z) {
                                val c = tmp[k * rw + x]
                                sr += (c shr 16) and 0xFF
                                sg += (c shr 8) and 0xFF
                                sb += c and 0xFF
                            }
                            pixels[outRow + x] = (0xFF shl 24) or ((sr / cnt) shl 16) or ((sg / cnt) shl 8) or (sb / cnt)
                        }
                    }
                }
            }
        }
        targetBitmap.setPixels(pixels, 0, rw, l, t, rw, rh)
    }

    private fun drawSpotlightLayer(canvas: Canvas, w: Float, h: Float, layer: SpotlightLayer) {
        val l = min(layer.leftPx, layer.rightPx)
        val r = max(layer.leftPx, layer.rightPx)
        val t = min(layer.topPx, layer.bottomPx)
        val b = max(layer.topPx, layer.bottomPx)
        val saved = canvas.saveLayer(0f, 0f, w, h, null)
        canvas.drawColor(Color.argb((layer.dimAlpha.coerceIn(0.1f, 0.9f) * 255f).roundToInt(), 12, 14, 18))
        val clearPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
        }
        canvas.drawRoundRect(RectF(l, t, r, b), layer.cornerRadiusPx, layer.cornerRadiusPx, clearPaint)
        canvas.restoreToCount(saved)

        val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f
            color = 0xFFC4501B.toInt()
        }
        canvas.drawRoundRect(RectF(l, t, r, b), layer.cornerRadiusPx, layer.cornerRadiusPx, border)
    }

    private fun drawMagnifierLayer(
        canvas: Canvas,
        workBitmap: Bitmap,
        layer: MagnifierLayer,
        scaleX: Float,
        scaleY: Float
    ) {
        val cx = layer.displayCenterXPx
        val cy = layer.displayCenterYPx
        val r = layer.radiusPx.coerceIn(28f, 340f)
        val sx = (layer.sourceCenterXPx * scaleX)
        val sy = (layer.sourceCenterYPx * scaleY)
        val srcRadiusX = (r * scaleX) / layer.zoomFactor.coerceIn(1.2f, 4f)
        val srcRadiusY = (r * scaleY) / layer.zoomFactor.coerceIn(1.2f, 4f)

        val srcRect = Rect(
            (sx - srcRadiusX).roundToInt().coerceIn(0, workBitmap.width - 1),
            (sy - srcRadiusY).roundToInt().coerceIn(0, workBitmap.height - 1),
            (sx + srcRadiusX).roundToInt().coerceIn(1, workBitmap.width),
            (sy + srcRadiusY).roundToInt().coerceIn(1, workBitmap.height)
        )
        val dstRect = RectF(cx - r, cy - r, cx + r, cy + r)

        canvas.save()
        val clipPath = Path().apply { addCircle(cx, cy, r, Path.Direction.CW) }
        canvas.clipPath(clipPath)
        canvas.drawBitmap(workBitmap, srcRect, dstRect, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        canvas.restore()

        val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = max(4f, r * 0.06f)
            color = layer.borderColorArgb.toInt()
        }
        canvas.drawCircle(cx, cy, r, ring)
    }

    private fun applyCropRotateFlipResize(bitmap: Bitmap, crop: ScreenshotCropRect): Bitmap {
        if (crop.isIdentity) return bitmap
        val w = bitmap.width
        val h = bitmap.height
        val l = (crop.leftFrac.coerceIn(0f, 0.95f) * w).roundToInt()
        val t = (crop.topFrac.coerceIn(0f, 0.95f) * h).roundToInt()
        val r = (crop.rightFrac.coerceIn(crop.leftFrac + 0.05f, 1f) * w).roundToInt().coerceAtLeast(l + 2)
        val b = (crop.bottomFrac.coerceIn(crop.topFrac + 0.05f, 1f) * h).roundToInt().coerceAtLeast(t + 2)

        val cropped = Bitmap.createBitmap(bitmap, l, t, r - l, b - t)
        val matrix = Matrix()
        if (crop.flipH || crop.flipV) {
            matrix.postScale(if (crop.flipH) -1f else 1f, if (crop.flipV) -1f else 1f)
        }
        val totalAngle = (crop.quarterTurns % 4) * 90f + crop.freeRotateDeg
        if (abs(totalAngle) >= 0.1f) {
            matrix.postRotate(totalAngle)
        }
        val transformed = if (matrix.isIdentity) {
            cropped
        } else {
            val out = Bitmap.createBitmap(cropped, 0, 0, cropped.width, cropped.height, matrix, true)
            if (out !== cropped) cropped.recycle()
            out
        }
        val targetW = crop.resizeWidthPx
        val targetH = crop.resizeHeightPx
        return if (targetW != null && targetH != null && targetW in 32..6000 && targetH in 32..6000 &&
            (targetW != transformed.width || targetH != transformed.height)
        ) {
            val resized = Bitmap.createScaledBitmap(transformed, targetW, targetH, true)
            if (resized !== transformed) transformed.recycle()
            resized
        } else {
            transformed
        }
    }

    private fun applyFrameAndBackdrop(bitmap: Bitmap, frame: ScreenshotFrameSpec): Bitmap {
        if (!frame.enabled || frame.backdropStyle == ScreenshotBackdropStyle.NONE) return bitmap
        val padPx = (min(bitmap.width, bitmap.height) * frame.paddingFraction.coerceIn(0.02f, 0.22f)).roundToInt()
        val bezel = if (frame.backdropStyle == ScreenshotBackdropStyle.PHONE_FRAME) max(14, padPx / 2) else 0
        val totalW = bitmap.width + padPx * 2 + bezel * 2
        val totalH = bitmap.height + padPx * 2 + bezel * 2
        val out = Bitmap.createBitmap(totalW, totalH, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        when (frame.backdropStyle) {
            ScreenshotBackdropStyle.SOLID -> bgPaint.color = frame.backdropColorArgb.toInt()
            ScreenshotBackdropStyle.GRADIENT_WARM -> bgPaint.shader = LinearGradient(
                0f, 0f, totalW.toFloat(), totalH.toFloat(),
                0xFFFFD8C2.toInt(), 0xFFC4501B.toInt(), Shader.TileMode.CLAMP
            )
            ScreenshotBackdropStyle.GRADIENT_OCEAN -> bgPaint.shader = LinearGradient(
                0f, 0f, totalW.toFloat(), totalH.toFloat(),
                0xFFBAE6FD.toInt(), 0xFF0369A1.toInt(), Shader.TileMode.CLAMP
            )
            ScreenshotBackdropStyle.GRADIENT_SLATE -> bgPaint.shader = LinearGradient(
                0f, 0f, totalW.toFloat(), totalH.toFloat(),
                0xFF1E293B.toInt(), 0xFF090D16.toInt(), Shader.TileMode.CLAMP
            )
            ScreenshotBackdropStyle.PHONE_FRAME -> bgPaint.color = 0xFFE9E2DC.toInt()
            ScreenshotBackdropStyle.NONE -> Unit
        }
        c.drawRect(0f, 0f, totalW.toFloat(), totalH.toFloat(), bgPaint)

        val imgRect = RectF(
            (padPx + bezel).toFloat(),
            (padPx + bezel).toFloat(),
            (totalW - padPx - bezel).toFloat(),
            (totalH - padPx - bezel).toFloat()
        )
        val corner = frame.cornerRadiusPx.coerceIn(0f, 96f)
        if (frame.shadowEnabled) {
            val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.TRANSPARENT
                setShadowLayer(26f, 0f, 12f, Color.argb(95, 0, 0, 0))
            }
            c.drawRoundRect(imgRect, corner, corner, shadowPaint)
        }
        if (frame.backdropStyle == ScreenshotBackdropStyle.PHONE_FRAME) {
            val bezelRect = RectF(
                padPx.toFloat(), padPx.toFloat(),
                (totalW - padPx).toFloat(), (totalH - padPx).toFloat()
            )
            val phonePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF18181B.toInt() }
            c.drawRoundRect(bezelRect, corner + bezel, corner + bezel, phonePaint)
        }
        c.save()
        val clipPath = Path().apply { addRoundRect(imgRect, corner, corner, Path.Direction.CW) }
        c.clipPath(clipPath)
        c.drawBitmap(bitmap, null, imgRect, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        c.restore()
        return out
    }

    private fun medianColor(colors: List<Int>): Int {
        if (colors.isEmpty()) return Color.WHITE
        val rs = colors.map { Color.red(it) }.sorted()
        val gs = colors.map { Color.green(it) }.sorted()
        val bs = colors.map { Color.blue(it) }.sorted()
        val m = colors.size / 2
        return Color.rgb(rs[m], gs[m], bs[m])
    }

    private fun colorVariance(colors: List<Int>, ref: Int): Float {
        if (colors.isEmpty()) return 0f
        var acc = 0.0
        for (c in colors) {
            val d = colorDistance(c, ref)
            acc += d * d
        }
        return (acc / colors.size).toFloat()
    }

    private fun colorDistance(a: Int, b: Int): Float {
        val dr = (Color.red(a) - Color.red(b)).toFloat()
        val dg = (Color.green(a) - Color.green(b)).toFloat()
        val db = (Color.blue(a) - Color.blue(b)).toFloat()
        return hypot(dr, hypot(dg, db))
    }

    private fun luma(c: Int): Int =
        (Color.red(c) * 77 + Color.green(c) * 150 + Color.blue(c) * 29) shr 8

    private fun blendArgb(c1: Int, c2: Int, t: Float): Int {
        val f = t.coerceIn(0f, 1f)
        val r = (Color.red(c1) + (Color.red(c2) - Color.red(c1)) * f).roundToInt().coerceIn(0, 255)
        val g = (Color.green(c1) + (Color.green(c2) - Color.green(c1)) * f).roundToInt().coerceIn(0, 255)
        val b = (Color.blue(c1) + (Color.blue(c2) - Color.blue(c1)) * f).roundToInt().coerceIn(0, 255)
        return Color.rgb(r, g, b)
    }

    private fun applyAlpha(colorInt: Int, alpha: Int): Int {
        val a = (((Color.alpha(colorInt) / 255f) * alpha).roundToInt()).coerceIn(0, 255)
        return (a shl 24) or (colorInt and 0x00FFFFFF)
    }
}
