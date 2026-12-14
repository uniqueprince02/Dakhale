package com.example.scanner.perspective

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import androidx.exifinterface.media.ExifInterface
import com.example.scanner.detection.DocumentEdgeDetector
import com.example.scanner.model.AspectPreset
import com.example.scanner.model.ScanCorner
import com.example.scanner.model.ScanQuad
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.MatOfPoint2f
import org.opencv.core.Point
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import java.io.File
import kotlin.coroutines.coroutineContext
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

class PerspectiveTransformEngine {

    /**
     * Loads a raw captured/picked image, corrects EXIF orientation, applies manual rotation,
     * and caps the long side at maxDimension (default 4000px) with OOM-safe downscale retry.
     */
    suspend fun loadOrientedBitmap(
        file: File,
        userRotationDegrees: Int = 0,
        maxDimension: Int = 4000
    ): Bitmap = withContext(Dispatchers.IO) {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, boundsOpts)
        val rawMax = max(boundsOpts.outWidth, boundsOpts.outHeight).coerceAtLeast(1)
        var targetCap = maxDimension.coerceAtLeast(512)

        for (attempt in 0 until 3) {
            var sampleSize = 1
            while (rawMax / sampleSize > targetCap) {
                sampleSize *= 2
            }
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            try {
                val decoded = BitmapFactory.decodeFile(file.absolutePath, opts)
                    ?: throw IllegalStateException("Could not decode captured image.")

                val exifOrientation = runCatching {
                    ExifInterface(file.absolutePath).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL
                    )
                }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

                val matrix = Matrix()
                when (exifOrientation) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
                    ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
                    ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
                    ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
                    ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
                }
                val extraRot = ((userRotationDegrees % 360) + 360) % 360
                if (extraRot != 0) {
                    matrix.postRotate(extraRot.toFloat())
                }

                var oriented = if (matrix.isIdentity) {
                    decoded
                } else {
                    val rotated = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
                    if (rotated !== decoded) decoded.recycle()
                    rotated
                }

                val longSide = max(oriented.width, oriented.height)
                if (longSide > targetCap) {
                    val scale = targetCap.toFloat() / longSide
                    val nw = (oriented.width * scale).roundToInt().coerceAtLeast(1)
                    val nh = (oriented.height * scale).roundToInt().coerceAtLeast(1)
                    val scaled = Bitmap.createScaledBitmap(oriented, nw, nh, true)
                    if (scaled !== oriented) oriented.recycle()
                    oriented = scaled
                }
                return@withContext oriented
            } catch (_: OutOfMemoryError) {
                targetCap = (targetCap * 0.65f).roundToInt().coerceAtLeast(800)
                if (attempt == 2) {
                    throw IllegalStateException("Not enough memory to open image at full resolution.")
                }
            }
        }
        throw IllegalStateException("Could not decode captured image.")
    }

    /**
     * Rotates a normalized ScanQuad clockwise by 90 degrees so corners stay aligned when user rotates preview.
     */
    fun rotateQuad90Cw(quad: ScanQuad): ScanQuad {
        fun rot(c: ScanCorner): ScanCorner = ScanCorner(x = 1f - c.y, y = c.x)
        return ScanQuad.fromUnordered(quad.asList().map(::rot))
    }

    /**
     * Applies a subtle safe inward inset (2..6 px) toward quad centroid to shave off thin dark desk borders
     * around detected document boundaries. Never modifies ScanQuad.FULL.
     */
    fun insetQuadSafely(
        quad: ScanQuad,
        imageWidth: Int,
        imageHeight: Int,
        insetPx: Float = 3.5f
    ): ScanQuad {
        if (quad == ScanQuad.FULL || insetPx <= 0f) return quad
        val pts = quad.asList()
        val cx = pts.map { it.x }.average().toFloat()
        val cy = pts.map { it.y }.average().toFloat()
        val safeW = imageWidth.coerceAtLeast(32).toFloat()
        val safeH = imageHeight.coerceAtLeast(32).toFloat()

        fun pullIn(c: ScanCorner): ScanCorner {
            val dx = (cx - c.x) * safeW
            val dy = (cy - c.y) * safeH
            val d = hypot(dx, dy).coerceAtLeast(1f)
            val clampedPull = insetPx.coerceIn(0f, min(24f, d * 0.04f))
            val nx = c.x + (dx / d) * (clampedPull / safeW)
            val ny = c.y + (dy / d) * (clampedPull / safeH)
            return ScanCorner(nx.coerceIn(0f, 1f), ny.coerceIn(0f, 1f))
        }
        return ScanQuad(
            topLeft = pullIn(quad.topLeft),
            topRight = pullIn(quad.topRight),
            bottomRight = pullIn(quad.bottomRight),
            bottomLeft = pullIn(quad.bottomLeft)
        )
    }

    /**
     * Runs high-quality perspective warp (OpenCV INTER_CUBIC when available, Catmull-Rom bicubic fallback)
     * from normalized quad onto a flat rectangle with natural aspect ratio or forced aspect preset.
     */
    suspend fun warpPerspective(
        sourceBitmap: Bitmap,
        quad: ScanQuad,
        aspectPreset: AspectPreset = AspectPreset.AUTO,
        maxOutputLongSide: Int = 3600,
        applySafeEdgeInset: Boolean = false
    ): Bitmap = withContext(Dispatchers.Default) {
        val sw = sourceBitmap.width
        val sh = sourceBitmap.height

        val effectiveQuad = if (applySafeEdgeInset && quad != ScanQuad.FULL) {
            insetQuadSafely(quad, sw, sh, insetPx = max(2f, min(10f, max(sw, sh) * 0.0025f)))
        } else {
            quad
        }

        val tlX = effectiveQuad.topLeft.x * (sw - 1)
        val tlY = effectiveQuad.topLeft.y * (sh - 1)
        val trX = effectiveQuad.topRight.x * (sw - 1)
        val trY = effectiveQuad.topRight.y * (sh - 1)
        val brX = effectiveQuad.bottomRight.x * (sw - 1)
        val brY = effectiveQuad.bottomRight.y * (sh - 1)
        val blX = effectiveQuad.bottomLeft.x * (sw - 1)
        val blY = effectiveQuad.bottomLeft.y * (sh - 1)

        val topWidth = hypot(trX - tlX, trY - tlY)
        val bottomWidth = hypot(brX - blX, brY - blY)
        val leftHeight = hypot(blX - tlX, blY - tlY)
        val rightHeight = hypot(brX - trX, brY - trY)

        var dstW = max(topWidth, bottomWidth).roundToInt().coerceAtLeast(64)
        var dstH = max(leftHeight, rightHeight).roundToInt().coerceAtLeast(64)

        val presetRatio = aspectPreset.ratioWidthOverHeight
        if (presetRatio != null) {
            val effectiveRatio = if (dstW > dstH && presetRatio < 1f) {
                1f / presetRatio
            } else if (dstH > dstW && presetRatio > 1f) {
                1f / presetRatio
            } else {
                presetRatio
            }
            val area = dstW.toDouble() * dstH.toDouble()
            dstW = sqrt(area * effectiveRatio).roundToInt().coerceAtLeast(64)
            dstH = (dstW / effectiveRatio).roundToInt().coerceAtLeast(64)
        }

        val longSide = max(dstW, dstH)
        if (longSide > maxOutputLongSide) {
            val scale = maxOutputLongSide.toFloat() / longSide
            dstW = (dstW * scale).roundToInt().coerceAtLeast(64)
            dstH = (dstH * scale).roundToInt().coerceAtLeast(64)
        }

        // Attempt OpenCV INTER_CUBIC hardware-friendly perspective warp first
        if (DocumentEdgeDetector.ensureOpenCvLoaded()) {
            val cvResult = runCatching {
                val srcMat = Mat()
                val dstMat = Mat(dstH, dstW, CvType.CV_8UC4)
                val srcPtsMat = MatOfPoint2f(
                    Point(tlX.toDouble(), tlY.toDouble()),
                    Point(trX.toDouble(), trY.toDouble()),
                    Point(brX.toDouble(), brY.toDouble()),
                    Point(blX.toDouble(), blY.toDouble())
                )
                val dstPtsMat = MatOfPoint2f(
                    Point(0.0, 0.0),
                    Point((dstW - 1).toDouble(), 0.0),
                    Point((dstW - 1).toDouble(), (dstH - 1).toDouble()),
                    Point(0.0, (dstH - 1).toDouble())
                )
                val transMat = Imgproc.getPerspectiveTransform(srcPtsMat, dstPtsMat)
                try {
                    Utils.bitmapToMat(sourceBitmap, srcMat)
                    Imgproc.warpPerspective(
                        srcMat,
                        dstMat,
                        transMat,
                        Size(dstW.toDouble(), dstH.toDouble()),
                        Imgproc.INTER_CUBIC,
                        Core.BORDER_REPLICATE
                    )
                    val out = Bitmap.createBitmap(dstW, dstH, Bitmap.Config.ARGB_8888)
                    Utils.matToBitmap(dstMat, out)
                    out
                } finally {
                    srcMat.release()
                    dstMat.release()
                    srcPtsMat.release()
                    dstPtsMat.release()
                    transMat.release()
                }
            }.getOrNull()
            if (cvResult != null) return@withContext cvResult
        }

        // Pure-Kotlin Homography + Catmull-Rom Bicubic (fallback / JVM test path)
        val dstPts = arrayOf(
            doubleArrayOf(0.0, 0.0),
            doubleArrayOf((dstW - 1).toDouble(), 0.0),
            doubleArrayOf((dstW - 1).toDouble(), (dstH - 1).toDouble()),
            doubleArrayOf(0.0, (dstH - 1).toDouble())
        )
        val srcPts = arrayOf(
            doubleArrayOf(tlX.toDouble(), tlY.toDouble()),
            doubleArrayOf(trX.toDouble(), trY.toDouble()),
            doubleArrayOf(brX.toDouble(), brY.toDouble()),
            doubleArrayOf(blX.toDouble(), blY.toDouble())
        )

        val h = solveHomography(dstPts, srcPts)
        val h0 = h[0]; val h1 = h[1]; val h2 = h[2]
        val h3 = h[3]; val h4 = h[4]; val h5 = h[5]
        val h6 = h[6]; val h7 = h[7]

        val srcPixels = IntArray(sw * sh)
        sourceBitmap.getPixels(srcPixels, 0, sw, 0, 0, sw, sh)
        val dstPixels = IntArray(dstW * dstH)

        val maxSx = sw - 1.001
        val maxSy = sh - 1.001
        val useBicubic = dstW * dstH <= 12_000_000

        for (y in 0 until dstH) {
            if ((y and 63) == 0) coroutineContext.ensureActive()
            val rowOffset = y * dstW
            val hy1 = h1 * y + h2
            val hy4 = h4 * y + h5
            val hy7 = h7 * y + 1.0

            for (x in 0 until dstW) {
                val denom = h6 * x + hy7
                val invD = if (abs(denom) < 1e-8) 1.0 else 1.0 / denom
                val sx = ((h0 * x + hy1) * invD).coerceIn(0.0, maxSx)
                val sy = ((h3 * x + hy4) * invD).coerceIn(0.0, maxSy)

                dstPixels[rowOffset + x] = if (useBicubic && sw >= 4 && sh >= 4) {
                    sampleBicubic(srcPixels, sw, sh, sx, sy)
                } else {
                    sampleBilinear(srcPixels, sw, sh, sx, sy)
                }
            }
        }

        Bitmap.createBitmap(dstPixels, dstW, dstH, Bitmap.Config.ARGB_8888)
    }

    /**
     * Flattens subtle curved-page / open-book spine arching by aligning text-line vertical offsets
     * across column slices against the mid-page baseline. Safe on already-flat documents.
     */
    suspend fun dewarpCurvedPage(bitmap: Bitmap): Bitmap = withContext(Dispatchers.Default) {
        val w = bitmap.width
        val h = bitmap.height
        if (w < 96 || h < 96) return@withContext bitmap

        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)

        val strips = 18
        val stripW = (w.toFloat() / strips).coerceAtLeast(4f)
        val yCurveOffsets = FloatArray(strips)
        var maxArch = 0f

        // Detect upper-band ink baseline shift per strip to model smooth page curvature
        val sampleTop = (h * 0.08f).roundToInt()
        val sampleBot = (h * 0.92f).roundToInt()
        val midRows = FloatArray(strips)

        for (s in 0 until strips) {
            val xStart = (s * stripW).roundToInt().coerceIn(0, w - 1)
            val xEnd = ((s + 1) * stripW).roundToInt().coerceIn(xStart + 1, w)
            var weightedY = 0.0
            var totalDarkWeight = 0.0
            for (y in sampleTop until sampleBot step 2) {
                val rowOff = y * w
                for (x in xStart until xEnd step 2) {
                    val c = pixels[rowOff + x]
                    val luma = ((c shr 16 and 0xFF) * 77 + (c shr 8 and 0xFF) * 150 + (c and 0xFF) * 29) shr 8
                    if (luma < 175) {
                        val inkW = (180 - luma).toDouble()
                        weightedY += y * inkW
                        totalDarkWeight += inkW
                    }
                }
            }
            midRows[s] = if (totalDarkWeight > 50.0) (weightedY / totalDarkWeight).toFloat() else h * 0.5f
        }

        val refMidY = (midRows[1] + midRows[strips - 2]) * 0.5f
        for (s in 0 until strips) {
            val shift = (midRows[s] - refMidY).coerceIn(-h * 0.045f, h * 0.045f)
            yCurveOffsets[s] = shift
            maxArch = max(maxArch, abs(shift))
        }

        // Only apply mesh warp if real curvature is detected (> 4px & > 0.4% height)
        if (maxArch < max(4f, h * 0.0045f)) {
            return@withContext bitmap
        }

        val dstPixels = IntArray(w * h)
        for (y in 0 until h) {
            if ((y and 63) == 0) coroutineContext.ensureActive()
            val v = y.toFloat() / (h - 1).coerceAtLeast(1)
            val edgeEnvelope = sin(v * Math.PI).toFloat().coerceIn(0.25f, 1f)
            val rowOff = y * w
            for (x in 0 until w) {
                val stripPos = ((x.toFloat() / w) * (strips - 1)).coerceIn(0f, (strips - 1).toFloat())
                val s0 = stripPos.toInt()
                val s1 = min(strips - 1, s0 + 1)
                val frac = stripPos - s0
                val shift = (yCurveOffsets[s0] * (1f - frac) + yCurveOffsets[s1] * frac) * edgeEnvelope
                val sx = x.toDouble().coerceIn(0.0, w - 1.001)
                val sy = (y + shift).toDouble().coerceIn(0.0, h - 1.001)
                dstPixels[rowOff + x] = sampleBilinear(pixels, w, h, sx, sy)
            }
        }
        Bitmap.createBitmap(dstPixels, w, h, Bitmap.Config.ARGB_8888)
    }

    /**
     * Splits a 2-page open Book spread horizontally near the detected spine valley into Left & Right pages.
     */
    suspend fun splitBookSpread(bitmap: Bitmap): Pair<Bitmap, Bitmap> = withContext(Dispatchers.Default) {
        val w = bitmap.width
        val h = bitmap.height
        if (w < 64 || h < 64) {
            val copyL = bitmap.copy(Bitmap.Config.ARGB_8888, false)
            val copyR = bitmap.copy(Bitmap.Config.ARGB_8888, false)
            return@withContext copyL to copyR
        }

        val xMin = (w * 0.38f).roundToInt()
        val xMax = (w * 0.62f).roundToInt()
        val yMin = (h * 0.12f).roundToInt()
        val yMax = (h * 0.88f).roundToInt()
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)

        var splitX = w / 2
        var lowestColLuma = Long.MAX_VALUE
        for (x in xMin..xMax) {
            var sum = 0L
            for (y in yMin until yMax step 3) {
                val c = pixels[y * w + x]
                sum += ((c shr 16 and 0xFF) * 77 + (c shr 8 and 0xFF) * 150 + (c and 0xFF) * 29) shr 8
            }
            if (sum < lowestColLuma) {
                lowestColLuma = sum
                splitX = x
            }
        }

        val gutterTrim = (w * 0.012f).roundToInt().coerceIn(0, 18)
        val leftEnd = (splitX - gutterTrim).coerceIn(32, w - 32)
        val rightStart = (splitX + gutterTrim).coerceIn(32, w - 32)

        val leftPage = Bitmap.createBitmap(bitmap, 0, 0, leftEnd, h)
        val rightPage = Bitmap.createBitmap(bitmap, rightStart, 0, (w - rightStart).coerceAtLeast(32), h)
        leftPage to rightPage
    }

    /**
     * Combines Front and Back ID card scans vertically centered onto a crisp white A4 portrait page.
     */
    suspend fun composeTwoSidedIdPage(
        front: Bitmap,
        back: Bitmap,
        pageWidth: Int = 1654,
        pageHeight: Int = 2339
    ): Bitmap = withContext(Dispatchers.Default) {
        val out = Bitmap.createBitmap(pageWidth, pageHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.WHITE)

        val cardTargetW = pageWidth * 0.68f
        val isoCardAspect = 85.6f / 53.98f
        val maxCardH = pageHeight * 0.34f
        val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = Color.argb(45, 0, 0, 0)
            strokeWidth = 2.5f
        }

        fun drawSlot(bmp: Bitmap, centerY: Float) {
            val scale = min(cardTargetW / bmp.width.coerceAtLeast(1), maxCardH / bmp.height.coerceAtLeast(1))
            val drawW = bmp.width * scale
            val drawH = bmp.height * scale
            val left = (pageWidth - drawW) / 2f
            val top = centerY - drawH / 2f
            val rect = RectF(left, top, left + drawW, top + drawH)
            canvas.drawBitmap(bmp, null, rect, bmpPaint)
            canvas.drawRoundRect(rect, 12f, 12f, borderPaint)
        }

        drawSlot(front, pageHeight * 0.29f)
        drawSlot(back, pageHeight * 0.71f)
        // Unused variable suppression for ratio reference
        isoCardAspect.let {}
        out
    }

    /**
     * Applies optional free rotation (-15..+15 deg) and horizontal/vertical flips cleanly.
     */
    suspend fun applyFreeRotationAndFlip(
        bitmap: Bitmap,
        freeRotateDegrees: Float,
        flipHorizontal: Boolean,
        flipVertical: Boolean
    ): Bitmap = withContext(Dispatchers.Default) {
        val hasRotate = abs(freeRotateDegrees) >= 0.2f
        if (!hasRotate && !flipHorizontal && !flipVertical) return@withContext bitmap

        val m = Matrix()
        val cx = bitmap.width / 2f
        val cy = bitmap.height / 2f
        if (flipHorizontal || flipVertical) {
            m.postScale(if (flipHorizontal) -1f else 1f, if (flipVertical) -1f else 1f, cx, cy)
        }
        if (hasRotate) {
            m.postRotate(freeRotateDegrees, cx, cy)
        }

        val out = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.WHITE)
        canvas.drawBitmap(bitmap, m, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        out
    }

    /**
     * Estimates residual page tilt in degrees (-8..+8) using high-res horizontal projection + gradient edges.
     */
    fun estimateResidualTiltDeg(bitmap: Bitmap): Float {
        val w = bitmap.width
        val h = bitmap.height
        if (w < 64 || h < 64) return 0f
        val longSide = max(w, h).coerceAtLeast(1)
        val scale = min(1f, 640f / longSide)
        val sw = (w * scale).roundToInt().coerceAtLeast(48)
        val sh = (h * scale).roundToInt().coerceAtLeast(48)
        val small = if (w != sw || h != sh) Bitmap.createScaledBitmap(bitmap, sw, sh, true) else bitmap
        val pixels = IntArray(sw * sh)
        small.getPixels(pixels, 0, sw, 0, 0, sw, sh)
        if (small !== bitmap) small.recycle()

        val luma = IntArray(sw * sh)
        for (i in pixels.indices) {
            val c = pixels[i]
            luma[i] = (Color.red(c) * 77 + Color.green(c) * 150 + Color.blue(c) * 29) shr 8
        }
        // Combine dark ink mask + strong directional vertical edge cue (catches ruled lines & handwriting baselines)
        val edgeFeature = BooleanArray(sw * sh)
        for (y in 2 until sh - 2) {
            val row = y * sw
            for (x in 2 until sw - 2) {
                val c = luma[row + x]
                val gy = abs(luma[row - sw + x] - luma[row + sw + x])
                if (c < 148 || gy >= 26) {
                    edgeFeature[row + x] = true
                }
            }
        }

        val cx = sw / 2f
        val cy = sh / 2f

        fun scoreAngle(deg: Float): Double {
            val rad = Math.toRadians(deg.toDouble())
            val sinA = sin(rad)
            val cosA = cos(rad)
            val rowCounts = IntArray(sh)
            for (y in 3 until sh - 3) {
                val rowOff = y * sw
                for (x in 3 until sw - 3) {
                    if (edgeFeature[rowOff + x]) {
                        val ny = ((x - cx) * sinA + (y - cy) * cosA + cy).roundToInt()
                        if (ny in 0 until sh) rowCounts[ny]++
                    }
                }
            }
            val mean = rowCounts.average()
            var varSum = 0.0
            for (cnt in rowCounts) {
                val d = cnt - mean
                varSum += d * d
            }
            return varSum
        }

        var bestAngle = 0f
        var bestVariance = -1.0
        var deg = -8.0f
        while (deg <= 8.01f) {
            val v = scoreAngle(deg)
            if (v > bestVariance) {
                bestVariance = v
                bestAngle = deg
            }
            deg += 1.0f
        }

        var fineDeg = (bestAngle - 1.2f).coerceAtLeast(-8.0f)
        val fineEnd = (bestAngle + 1.2f).coerceAtMost(8.0f)
        while (fineDeg <= fineEnd + 0.01f) {
            val v = scoreAngle(fineDeg)
            if (v > bestVariance) {
                bestVariance = v
                bestAngle = fineDeg
            }
            fineDeg += 0.12f
        }
        return bestAngle
    }

    /**
     * Detects and corrects small document tilt angles (-8 deg .. +8 deg) down to 0.22 deg
     * using high-res projection variance maximization, followed by border trim.
     */
    suspend fun deskewSmallAngle(bitmap: Bitmap): Bitmap = withContext(Dispatchers.Default) {
        coroutineContext.ensureActive()
        val bestAngle = estimateResidualTiltDeg(bitmap)
        if (abs(bestAngle) < 0.22f) return@withContext bitmap

        val rotated = if (DocumentEdgeDetector.ensureOpenCvLoaded()) {
            runCatching {
                val srcMat = Mat()
                val dstMat = Mat()
                val rotMat = Imgproc.getRotationMatrix2D(
                    Point(bitmap.width / 2.0, bitmap.height / 2.0),
                    -bestAngle.toDouble(),
                    1.0
                )
                try {
                    Utils.bitmapToMat(bitmap, srcMat)
                    Imgproc.warpAffine(
                        srcMat,
                        dstMat,
                        rotMat,
                        Size(bitmap.width.toDouble(), bitmap.height.toDouble()),
                        Imgproc.INTER_CUBIC,
                        Core.BORDER_REPLICATE
                    )
                    val res = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
                    Utils.matToBitmap(dstMat, res)
                    res
                } finally {
                    srcMat.release()
                    dstMat.release()
                    rotMat.release()
                }
            }.getOrNull()
        } else null

        val deskewedBmp = rotated ?: run {
            val bw = bitmap.width
            val bh = bitmap.height
            val srcPx = IntArray(bw * bh)
            bitmap.getPixels(srcPx, 0, bw, 0, 0, bw, bh)
            val dstPx = IntArray(bw * bh)
            val cx = (bw - 1) / 2.0
            val cy = (bh - 1) / 2.0
            // Match OpenCV warpAffine(getRotationMatrix2D(-bestAngle)) inverse transform direction:
            // Screen/output rotation by +bestAngle means sampling source by rotating offset by -bestAngle.
            val rad = Math.toRadians(bestAngle.toDouble())
            val cosA = cos(rad)
            val sinA = sin(rad)
            val maxSx = bw - 1.001
            val maxSy = bh - 1.001
            val useBicubic = bw * bh <= 12_000_000 && bw >= 4 && bh >= 4

            for (y in 0 until bh) {
                if ((y and 63) == 0) coroutineContext.ensureActive()
                val dy = y - cy
                val rowOff = y * bw
                for (x in 0 until bw) {
                    val dx = x - cx
                    val sx = (cx + dx * cosA + dy * sinA).coerceIn(0.0, maxSx)
                    val sy = (cy - dx * sinA + dy * cosA).coerceIn(0.0, maxSy)
                    dstPx[rowOff + x] = if (useBicubic) {
                        sampleBicubic(srcPx, bw, bh, sx, sy)
                    } else {
                        sampleBilinear(srcPx, bw, bh, sx, sy)
                    }
                }
            }
            Bitmap.createBitmap(dstPx, bw, bh, Bitmap.Config.ARGB_8888)
        }

        // Trim any rotated border triangles / residual outer edge strip cleanly
        val trimmed = DocumentEdgeDetector.trimWarpedPageBorders(deskewedBmp, maxTrimFraction = 0.08f)
        if (trimmed !== deskewedBmp && !deskewedBmp.isRecycled) {
            deskewedBmp.recycle()
        }
        trimmed
    }

    private fun sampleBilinear(srcPixels: IntArray, sw: Int, sh: Int, sx: Double, sy: Double): Int {
        if (sw < 2 || sh < 2) return srcPixels.firstOrNull() ?: Color.WHITE
        val x0 = sx.toInt().coerceIn(0, sw - 2)
        val y0 = sy.toInt().coerceIn(0, sh - 2)
        val fx = (sx - x0).toFloat().coerceIn(0f, 1f)
        val fy = (sy - y0).toFloat().coerceIn(0f, 1f)
        val invFx = 1f - fx
        val invFy = 1f - fy

        val i00 = y0 * sw + x0
        val p00 = srcPixels[i00]
        val p10 = srcPixels[i00 + 1]
        val p01 = srcPixels[i00 + sw]
        val p11 = srcPixels[i00 + sw + 1]

        val w00 = invFx * invFy
        val w10 = fx * invFy
        val w01 = invFx * fy
        val w11 = fx * fy

        val r = (Color.red(p00) * w00 + Color.red(p10) * w10 + Color.red(p01) * w01 + Color.red(p11) * w11).toInt()
        val g = (Color.green(p00) * w00 + Color.green(p10) * w10 + Color.green(p01) * w01 + Color.green(p11) * w11).toInt()
        val b = (Color.blue(p00) * w00 + Color.blue(p10) * w10 + Color.blue(p01) * w01 + Color.blue(p11) * w11).toInt()

        return (0xFF shl 24) or (r.coerceIn(0, 255) shl 16) or (g.coerceIn(0, 255) shl 8) or b.coerceIn(0, 255)
    }

    private fun sampleBicubic(srcPixels: IntArray, sw: Int, sh: Int, sx: Double, sy: Double): Int {
        val ix = sx.toInt()
        val iy = sy.toInt()
        val fx = (sx - ix).toFloat()
        val fy = (sy - iy).toFloat()

        fun cubicWeight(t: Float): Float {
            val a = -0.5f
            val x = abs(t)
            return when {
                x <= 1f -> ((a + 2f) * x - (a + 3f)) * x * x + 1f
                x < 2f -> ((a * x - 5f * a) * x + 8f * a) * x - 4f * a
                else -> 0f
            }
        }

        val wx = floatArrayOf(cubicWeight(1f + fx), cubicWeight(fx), cubicWeight(1f - fx), cubicWeight(2f - fx))
        val wy = floatArrayOf(cubicWeight(1f + fy), cubicWeight(fy), cubicWeight(1f - fy), cubicWeight(2f - fy))

        var accR = 0f
        var accG = 0f
        var accB = 0f
        for (j in 0 until 4) {
            val py = (iy + j - 1).coerceIn(0, sh - 1)
            val row = py * sw
            val wyj = wy[j]
            for (i in 0 until 4) {
                val px = (ix + i - 1).coerceIn(0, sw - 1)
                val w = wx[i] * wyj
                val c = srcPixels[row + px]
                accR += ((c shr 16) and 0xFF) * w
                accG += ((c shr 8) and 0xFF) * w
                accB += (c and 0xFF) * w
            }
        }
        return (0xFF shl 24) or
            (accR.roundToInt().coerceIn(0, 255) shl 16) or
            (accG.roundToInt().coerceIn(0, 255) shl 8) or
            accB.roundToInt().coerceIn(0, 255)
    }

    private fun solveHomography(
        fromPts: Array<DoubleArray>,
        toPts: Array<DoubleArray>
    ): DoubleArray {
        val a = Array(8) { DoubleArray(9) }
        for (i in 0 until 4) {
            val sx = fromPts[i][0]
            val sy = fromPts[i][1]
            val dx = toPts[i][0]
            val dy = toPts[i][1]

            val r1 = 2 * i
            a[r1][0] = sx; a[r1][1] = sy; a[r1][2] = 1.0
            a[r1][3] = 0.0; a[r1][4] = 0.0; a[r1][5] = 0.0
            a[r1][6] = -dx * sx; a[r1][7] = -dx * sy; a[r1][8] = dx

            val r2 = 2 * i + 1
            a[r2][0] = 0.0; a[r2][1] = 0.0; a[r2][2] = 0.0
            a[r2][3] = sx; a[r2][4] = sy; a[r2][5] = 1.0
            a[r2][6] = -dy * sx; a[r2][7] = -dy * sy; a[r2][8] = dy
        }

        for (col in 0 until 8) {
            var pivotRow = col
            var maxVal = abs(a[col][col])
            for (r in col + 1 until 8) {
                val v = abs(a[r][col])
                if (v > maxVal) {
                    maxVal = v
                    pivotRow = r
                }
            }
            if (pivotRow != col) {
                val tmp = a[col]
                a[col] = a[pivotRow]
                a[pivotRow] = tmp
            }
            val pivot = a[col][col]
            if (abs(pivot) < 1e-12) continue
            for (k in col..8) a[col][k] /= pivot
            for (r in 0 until 8) {
                if (r != col) {
                    val factor = a[r][col]
                    for (k in col..8) {
                        a[r][k] -= factor * a[col][k]
                    }
                }
            }
        }
        return DoubleArray(8) { i -> a[i][8] }
    }
}
