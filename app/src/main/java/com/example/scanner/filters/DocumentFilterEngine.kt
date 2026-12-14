package com.example.scanner.filters

import android.graphics.Bitmap
import com.example.scanner.model.ScanFilterParams
import com.example.scanner.model.ScanFilterType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class FilterStageDebugResult(
    val finalBitmap: Bitmap,
    val whiteBalancedBitmap: Bitmap? = null,
    val illuminationCorrectedBitmap: Bitmap? = null
)

class DocumentFilterEngine {

    /**
     * Applies preset filter + edge-preserving denoise FIRST -> neutral RGB white balance ->
     * smoothed morphological-closing illumination whitening -> 8x8 attenuated L-CLAHE &
     * chroma-aware white knee -> thresholded r=1.2 unsharp mask LAST.
     */
    suspend fun applyFilters(
        source: Bitmap,
        params: ScanFilterParams
    ): Bitmap = applyFiltersWithDebug(source, params, captureDebugStages = false).finalBitmap

    suspend fun applyFiltersWithDebug(
        source: Bitmap,
        params: ScanFilterParams,
        captureDebugStages: Boolean
    ): FilterStageDebugResult = withContext(Dispatchers.Default) {
        if (!params.enhanceEnabled ||
            (params.filterType == ScanFilterType.ORIGINAL &&
                abs(params.brightness) < 0.01f &&
                abs(params.contrast - 1f) < 0.01f &&
                params.sharpness < 0.01f &&
                !params.denoise)
        ) {
            return@withContext FilterStageDebugResult(
                finalBitmap = source.copy(Bitmap.Config.ARGB_8888, false)
            )
        }

        try {
            runFilterPipeline(source, params, captureDebugStages)
        } catch (_: OutOfMemoryError) {
            val scale = 0.72f
            val sw = (source.width * scale).roundToInt().coerceAtLeast(256)
            val sh = (source.height * scale).roundToInt().coerceAtLeast(256)
            val smaller = Bitmap.createScaledBitmap(source, sw, sh, true)
            try {
                runFilterPipeline(smaller, params, captureDebugStages)
            } finally {
                if (smaller !== source && !smaller.isRecycled) smaller.recycle()
            }
        }
    }

    private suspend fun runFilterPipeline(
        source: Bitmap,
        params: ScanFilterParams,
        captureDebugStages: Boolean
    ): FilterStageDebugResult {
        val w = source.width
        val h = source.height
        val n = w * h
        val pixels = IntArray(n)
        source.getPixels(pixels, 0, w, 0, 0, w, h)

        // 0. Edge-preserving bilateral denoise FIRST (cleans sensor grain while keeping ink edges razor sharp)
        var workPixels = pixels
        if (params.denoise || params.filterType != ScanFilterType.ORIGINAL) {
            coroutineContext.ensureActive()
            workPixels = edgeSafeBilateralDenoise(
                src = workPixels,
                w = w,
                h = h,
                rangeThreshold = if (params.filterType == ScanFilterType.SOFT) 42 else 30
            )
        }

        val rArr = IntArray(n)
        val gArr = IntArray(n)
        val bArr = IntArray(n)
        val luma = IntArray(n)
        for (i in 0 until n) {
            val c = workPixels[i]
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            rArr[i] = r
            gArr[i] = g
            bArr[i] = b
            luma[i] = (r * 77 + g * 150 + b * 29) shr 8
        }

        // 1. Neutral Paper White Balance (removes grey-pink/yellow/cool color casts from brightest non-ink paper pixels)
        val wbStrength = when (params.filterType) {
            ScanFilterType.ORIGINAL, ScanFilterType.PHOTO -> 0f
            ScanFilterType.MAGIC_COLOR -> 0.58f
            ScanFilterType.SOFT -> 0.35f
            ScanFilterType.GRAYSCALE, ScanFilterType.BW_DOCUMENT -> 0.90f
            ScanFilterType.AUTO_ENHANCE, ScanFilterType.WHITEBOARD, ScanFilterType.LIGHTEN -> 0.96f
        }
        if (wbStrength > 0.02f) {
            coroutineContext.ensureActive()
            applyNeutralPaperWhiteBalance(rArr, gArr, bArr, luma, strength = wbStrength)
        }
        val wbDebugBmp = if (captureDebugStages) buildBitmapFromRgb(rArr, gArr, bArr, w, h) else null

        // 2. Smooth Morphological Closing Illumination Estimation (w/9 window, smoothed grid -> bilinear upsample)
        val effectiveShadowStrength = when (params.filterType) {
            ScanFilterType.ORIGINAL, ScanFilterType.PHOTO -> 0f
            ScanFilterType.AUTO_ENHANCE -> max(0.92f, params.shadowRemoval.coerceIn(0f, 1f))
            ScanFilterType.MAGIC_COLOR -> max(0.75f, params.shadowRemoval)
            ScanFilterType.WHITEBOARD -> max(0.95f, params.shadowRemoval)
            ScanFilterType.BW_DOCUMENT -> max(0.95f, params.shadowRemoval)
            ScanFilterType.GRAYSCALE -> max(0.84f, params.shadowRemoval)
            ScanFilterType.LIGHTEN -> max(0.65f, params.shadowRemoval * 0.85f)
            ScanFilterType.SOFT -> params.shadowRemoval * 0.45f
        }

        if (effectiveShadowStrength > 0.02f) {
            coroutineContext.ensureActive()
            val windowSmall = max(6, max(w, h) / 9)
            val bgR = estimateBackgroundMorphClose(rArr, w, h, windowSmall)
            val bgG = estimateBackgroundMorphClose(gArr, w, h, windowSmall)
            val bgB = estimateBackgroundMorphClose(bArr, w, h, windowSmall)

            val targetPaperWhite = when (params.filterType) {
                ScanFilterType.GRAYSCALE -> 248f
                ScanFilterType.AUTO_ENHANCE, ScanFilterType.WHITEBOARD -> 252f
                else -> 250f
            }
            for (i in 0 until n) {
                if ((i and 65535) == 0) coroutineContext.ensureActive()
                val br = bgR[i].coerceAtLeast(36)
                val bg = bgG[i].coerceAtLeast(36)
                val bb = bgB[i].coerceAtLeast(36)

                val normR = ((rArr[i] * targetPaperWhite) / br).coerceIn(0f, 255f)
                val normG = ((gArr[i] * targetPaperWhite) / bg).coerceIn(0f, 255f)
                val normB = ((bArr[i] * targetPaperWhite) / bb).coerceIn(0f, 255f)

                val nr = (rArr[i] + (normR - rArr[i]) * effectiveShadowStrength).roundToInt().coerceIn(0, 255)
                val ng = (gArr[i] + (normG - gArr[i]) * effectiveShadowStrength).roundToInt().coerceIn(0, 255)
                val nb = (bArr[i] + (normB - bArr[i]) * effectiveShadowStrength).roundToInt().coerceIn(0, 255)
                rArr[i] = nr
                gArr[i] = ng
                bArr[i] = nb
                luma[i] = (nr * 77 + ng * 150 + nb * 29) shr 8
            }
        }
        val illumDebugBmp = if (captureDebugStages) buildBitmapFromRgb(rArr, gArr, bArr, w, h) else null

        // 3. Preset Color, 8x8 Attenuated CLAHE, Clean White Knee & Ink Enrichment
        when (params.filterType) {
            ScanFilterType.BW_DOCUMENT -> {
                coroutineContext.ensureActive()
                val radius = (max(w, h) / 38).coerceIn(9, 32)
                val bin = sauvolaBinarizeWithSpeckleClean(
                    luma = luma,
                    w = w,
                    h = h,
                    radius = radius,
                    contrast = params.contrast,
                    strokeThickness = params.strokeThickness
                )
                for (i in 0 until n) {
                    val v = bin[i]
                    rArr[i] = v
                    gArr[i] = v
                    bArr[i] = v
                }
            }

            ScanFilterType.GRAYSCALE -> {
                val eqLuma = applyLuminanceClahe8x8(luma, w, h, clipFactor = 2.0f, strength = 0.36f)
                val (lowRaw, highRaw) = findPercentiles(eqLuma, 0.01f, 0.78f)
                val low = lowRaw.coerceAtMost(36)
                val high = highRaw.coerceAtLeast(low + 60)
                val span = (high - low).toFloat()
                for (i in 0 until n) {
                    val norm = (((eqLuma[i] - low) / span) * 255f).coerceIn(0f, 255f)
                    val kneed = smoothWhiteKnee(norm, kneeStart = 216f)
                    rArr[i] = kneed
                    gArr[i] = kneed
                    bArr[i] = kneed
                }
            }

            ScanFilterType.AUTO_ENHANCE -> {
                coroutineContext.ensureActive()
                val eqLuma = applyLuminanceClahe8x8(luma, w, h, clipFactor = 2.0f, strength = 0.34f)
                val (lowRaw, p74Raw) = findPercentiles(eqLuma, 0.012f, 0.74f)
                val low = (lowRaw * 0.75f).roundToInt().coerceIn(0, 32)
                // Pull paper median cleanly up toward bright neutral white (~249..255)
                val high = p74Raw.coerceIn(low + 72, 246)
                val span = (high - low).toFloat()

                for (i in 0 until n) {
                    val r0 = rArr[i]
                    val g0 = gArr[i]
                    val b0 = bArr[i]
                    val maxC = maxOf(r0, g0, b0)
                    val minC = minOf(r0, g0, b0)
                    val chroma = maxC - minC

                    val baseL = luma[i].coerceAtLeast(1)
                    val targetL = (((eqLuma[i] - low) / span) * 253f).coerceIn(0f, 255f)

                    if (targetL >= 218f && chroma < 28) {
                        // Neutral paper background: clean smooth white knee eliminates grey-pink tint and speckling
                        val whiteBlend = ((targetL - 218f) / 26f).coerceIn(0f, 1f)
                        val cleanGray = (targetL + (255f - targetL) * whiteBlend)
                        val keepColor = 1f - whiteBlend * 0.92f
                        val avg = (r0 + g0 + b0) / 3f
                        val scale = (cleanGray / avg.coerceAtLeast(1f)).coerceIn(0.6f, 1.85f)
                        rArr[i] = (cleanGray + ((r0 * scale) - cleanGray) * keepColor).roundToInt().coerceIn(0, 255)
                        gArr[i] = (cleanGray + ((g0 * scale) - cleanGray) * keepColor).roundToInt().coerceIn(0, 255)
                        bArr[i] = (cleanGray + ((b0 * scale) - cleanGray) * keepColor).roundToInt().coerceIn(0, 255)
                    } else {
                        // Crisp dark handwriting / printed ink & colored pens/highlighters preserved
                        val inkBoost = if (targetL < 140f) {
                            // Deepen mid-dark ink slightly for punchy legibility without clipping light strokes
                            targetL * 0.88f
                        } else {
                            targetL
                        }
                        val ratio = (inkBoost / baseL).coerceIn(0.42f, 1.80f)
                        rArr[i] = (r0 * ratio).roundToInt().coerceIn(0, 255)
                        gArr[i] = (g0 * ratio).roundToInt().coerceIn(0, 255)
                        bArr[i] = (b0 * ratio).roundToInt().coerceIn(0, 255)
                    }
                }
            }

            ScanFilterType.MAGIC_COLOR -> {
                val eqLuma = applyLuminanceClahe8x8(luma, w, h, clipFactor = 2.2f, strength = 0.42f)
                val (lowRaw, highRaw) = findPercentiles(eqLuma, 0.01f, 0.80f)
                val low = lowRaw.coerceAtMost(32)
                val span = (highRaw - low).coerceAtLeast(48).toFloat()
                for (i in 0 until n) {
                    var r = ((rArr[i] - low) / span) * 255f
                    var g = ((gArr[i] - low) / span) * 255f
                    var b = ((bArr[i] - low) / span) * 255f
                    val avg = (r + g + b) / 3f
                    val chroma = maxOf(r, g, b) - minOf(r, g, b)
                    if (avg >= 224f && chroma < 26f) {
                        val wb = ((avg - 224f) / 24f).coerceIn(0f, 1f)
                        val v = (avg + (255f - avg) * wb).roundToInt().coerceIn(0, 255)
                        rArr[i] = v; gArr[i] = v; bArr[i] = v
                    } else {
                        val satBoost = 1.48f
                        r = avg + (r - avg) * satBoost
                        g = avg + (g - avg) * satBoost
                        b = avg + (b - avg) * satBoost
                        rArr[i] = r.roundToInt().coerceIn(0, 255)
                        gArr[i] = g.roundToInt().coerceIn(0, 255)
                        bArr[i] = b.roundToInt().coerceIn(0, 255)
                    }
                }
            }

            ScanFilterType.WHITEBOARD -> {
                val (lowRaw, highRaw) = findPercentiles(luma, 0.008f, 0.84f)
                val low = lowRaw.coerceAtMost(34)
                val span = (highRaw - low).coerceAtLeast(42).toFloat()
                for (i in 0 until n) {
                    var r = ((rArr[i] - low) / span) * 255f
                    var g = ((gArr[i] - low) / span) * 255f
                    var b = ((bArr[i] - low) / span) * 255f
                    val avg = (r + g + b) / 3f
                    val chroma = maxOf(r, g, b) - minOf(r, g, b)
                    if (avg > 210f && chroma < 26f) {
                        rArr[i] = 255; gArr[i] = 255; bArr[i] = 255
                    } else {
                        val satBoost = 1.65f
                        val gain = if (avg < 170f) 0.85f else 1f
                        r = (avg + (r - avg) * satBoost) * gain
                        g = (avg + (g - avg) * satBoost) * gain
                        b = (avg + (b - avg) * satBoost) * gain
                        rArr[i] = r.roundToInt().coerceIn(0, 255)
                        gArr[i] = g.roundToInt().coerceIn(0, 255)
                        bArr[i] = b.roundToInt().coerceIn(0, 255)
                    }
                }
            }

            ScanFilterType.LIGHTEN -> {
                val gamma = 0.68f
                val lut = IntArray(256) { v ->
                    ((v / 255f).pow(gamma) * 255f).roundToInt().coerceIn(0, 255)
                }
                for (i in 0 until n) {
                    rArr[i] = lut[rArr[i]]
                    gArr[i] = lut[gArr[i]]
                    bArr[i] = lut[bArr[i]]
                }
            }

            ScanFilterType.SOFT -> {
                for (i in 0 until n) {
                    rArr[i] = (12 + rArr[i] * 0.95f).roundToInt().coerceIn(0, 255)
                    gArr[i] = (12 + gArr[i] * 0.95f).roundToInt().coerceIn(0, 255)
                    bArr[i] = (12 + bArr[i] * 0.95f).roundToInt().coerceIn(0, 255)
                }
            }

            ScanFilterType.PHOTO, ScanFilterType.ORIGINAL -> Unit
        }

        // 4. Manual Brightness & Contrast
        val brightOffset = params.brightness * 255f
        val contrastMul = if (params.filterType == ScanFilterType.BW_DOCUMENT) 1f else params.contrast
        if (brightOffset != 0f || contrastMul != 1f) {
            val lut = IntArray(256) { v ->
                (((v - 128f) * contrastMul + 128f) + brightOffset).roundToInt().coerceIn(0, 255)
            }
            for (i in 0 until n) {
                rArr[i] = lut[rArr[i]]
                gArr[i] = lut[gArr[i]]
                bArr[i] = lut[bArr[i]]
            }
        }

        // Subtle rim cleanup for paper presets (eliminates 1-3px dark border interpolation fringes)
        if (params.filterType == ScanFilterType.AUTO_ENHANCE ||
            params.filterType == ScanFilterType.BW_DOCUMENT ||
            params.filterType == ScanFilterType.WHITEBOARD ||
            params.filterType == ScanFilterType.GRAYSCALE
        ) {
            val rimPx = max(1, min(w, h) / 140)
            for (y in 0 until h) {
                val row = y * w
                val inY = y < rimPx || y >= h - rimPx
                for (x in 0 until w) {
                    if (inY || x < rimPx || x >= w - rimPx) {
                        val idx = row + x
                        val lum = (rArr[idx] + gArr[idx] + bArr[idx]) / 3
                        if (lum < 130) {
                            rArr[idx] = 255
                            gArr[idx] = 255
                            bArr[idx] = 255
                        }
                    }
                }
            }
        }

        val outPixels = IntArray(n)
        for (i in 0 until n) {
            outPixels[i] = (0xFF shl 24) or (rArr[i] shl 16) or (gArr[i] shl 8) or bArr[i]
        }

        // 5. Thresholded Unsharp Mask LAST (radius ~1.2 equivalent, ignores noise deltas < 7 so paper stays silky clean)
        val effectiveSharp = when (params.filterType) {
            ScanFilterType.ORIGINAL -> params.sharpness * 0.45f
            ScanFilterType.BW_DOCUMENT -> 0f
            ScanFilterType.AUTO_ENHANCE -> max(0.35f, params.sharpness)
            else -> params.sharpness
        }
        val finalPixels = if (effectiveSharp > 0.03f) {
            coroutineContext.ensureActive()
            thresholdedUnsharpMaskRadius12(
                src = outPixels,
                w = w,
                h = h,
                amount = effectiveSharp * 1.05f,
                noiseGateThreshold = 7
            )
        } else {
            outPixels
        }

        return FilterStageDebugResult(
            finalBitmap = Bitmap.createBitmap(finalPixels, w, h, Bitmap.Config.ARGB_8888),
            whiteBalancedBitmap = wbDebugBmp,
            illuminationCorrectedBitmap = illumDebugBmp
        )
    }

    private fun buildBitmapFromRgb(r: IntArray, g: IntArray, b: IntArray, w: Int, h: Int): Bitmap {
        val px = IntArray(w * h)
        for (i in px.indices) {
            px[i] = (0xFF shl 24) or (r[i] shl 16) or (g[i] shl 8) or b[i]
        }
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
    }

    private fun smoothWhiteKnee(value: Float, kneeStart: Float): Int {
        if (value <= kneeStart) return value.roundToInt().coerceIn(0, 255)
        val t = ((value - kneeStart) / (255f - kneeStart)).coerceIn(0f, 1f)
        val eased = t * t * (3f - 2f * t)
        return (value + (255f - value) * eased).roundToInt().coerceIn(0, 255)
    }

    /**
     * Estimates paper tint from the brightest non-saturated non-ink pixels (p45..p90 of luma >= 95),
     * then applies neutral per-channel scaling toward paper luminance so grey-pink or yellow casts disappear.
     */
    private fun applyNeutralPaperWhiteBalance(
        rArr: IntArray,
        gArr: IntArray,
        bArr: IntArray,
        luma: IntArray,
        strength: Float
    ) {
        val histR = IntArray(256)
        val histG = IntArray(256)
        val histB = IntArray(256)
        var totalBright = 0
        val step = max(1, luma.size / 16000)

        var maxLumaSeen = 0
        for (i in luma.indices step step) {
            if (luma[i] > maxLumaSeen) maxLumaSeen = luma[i]
        }
        val minPaperGate = max(85, (maxLumaSeen * 0.58f).roundToInt())

        for (i in luma.indices step step) {
            val l = luma[i]
            if (l >= minPaperGate && l < 252) {
                val maxC = maxOf(rArr[i], gArr[i], bArr[i])
                val minC = minOf(rArr[i], gArr[i], bArr[i])
                if (maxC - minC < 75) {
                    histR[rArr[i]]++
                    histG[gArr[i]]++
                    histB[bArr[i]]++
                    totalBright++
                }
            }
        }
        if (totalBright < 24) return

        val p70R = percentileFromHist(histR, totalBright, 0.72f).toFloat().coerceAtLeast(40f)
        val p70G = percentileFromHist(histG, totalBright, 0.72f).toFloat().coerceAtLeast(40f)
        val p70B = percentileFromHist(histB, totalBright, 0.72f).toFloat().coerceAtLeast(40f)

        val neutralRef = (p70R * 0.299f + p70G * 0.587f + p70B * 0.114f).coerceIn(80f, 245f)
        val scaleR = (neutralRef / p70R).coerceIn(0.68f, 1.48f)
        val scaleG = (neutralRef / p70G).coerceIn(0.68f, 1.48f)
        val scaleB = (neutralRef / p70B).coerceIn(0.68f, 1.48f)

        // Blend ratio according to strength so saturated natural scenes keep warmth while paper becomes neutral
        val gainR = 1f + (scaleR - 1f) * strength
        val gainG = 1f + (scaleG - 1f) * strength
        val gainB = 1f + (scaleB - 1f) * strength

        for (i in rArr.indices) {
            val nr = (rArr[i] * gainR).roundToInt().coerceIn(0, 255)
            val ng = (gArr[i] * gainG).roundToInt().coerceIn(0, 255)
            val nb = (bArr[i] * gainB).roundToInt().coerceIn(0, 255)
            rArr[i] = nr
            gArr[i] = ng
            bArr[i] = nb
            luma[i] = (nr * 77 + ng * 150 + nb * 29) shr 8
        }
    }

    private fun percentileFromHist(hist: IntArray, total: Int, pct: Float): Int {
        val target = (total * pct).roundToInt().coerceIn(1, total)
        var acc = 0
        for (i in 0..255) {
            acc += hist[i]
            if (acc >= target) return i
        }
        return 255
    }

    /**
     * Morphological closing (dilate -> erode -> separable box smooth) on a downsampled grid + bilinear upsample.
     * The extra separable box blur eliminates block/blotch transitions completely.
     */
    private fun estimateBackgroundMorphClose(
        channel: IntArray,
        w: Int,
        h: Int,
        fullResWindowPx: Int
    ): IntArray {
        val factor = max(2, min(4, min(w, h) / 64)).coerceAtLeast(1)
        val dw = (w / factor).coerceAtLeast(16)
        val dh = (h / factor).coerceAtLeast(16)
        val radiusSmall = ((fullResWindowPx / factor) / 2).coerceIn(3, 44)

        val small = IntArray(dw * dh)
        for (sy in 0 until dh) {
            val fy = min(h - 1, (sy * h) / dh) * w
            val dRow = sy * dw
            for (sx in 0 until dw) {
                val fx = min(w - 1, (sx * w) / dw)
                small[dRow + sx] = channel[fy + fx]
            }
        }

        val dil = separableExtrema(small, dw, dh, radiusSmall, isMax = true)
        val closedSmall = separableExtrema(dil, dw, dh, radiusSmall, isMax = false)
        val smoothSmall = separableBoxBlur(closedSmall, dw, dh, radius = max(2, radiusSmall / 3))

        val fullBg = IntArray(w * h)
        for (y in 0 until h) {
            val gy = (y.toFloat() / (h - 1).coerceAtLeast(1)) * (dh - 1)
            val y0 = gy.toInt().coerceIn(0, dh - 1)
            val y1 = min(dh - 1, y0 + 1)
            val fy = gy - y0
            val outRow = y * w
            for (x in 0 until w) {
                val gx = (x.toFloat() / (w - 1).coerceAtLeast(1)) * (dw - 1)
                val x0 = gx.toInt().coerceIn(0, dw - 1)
                val x1 = min(dw - 1, x0 + 1)
                val fx = gx - x0
                val v00 = smoothSmall[y0 * dw + x0]
                val v10 = smoothSmall[y0 * dw + x1]
                val v01 = smoothSmall[y1 * dw + x0]
                val v11 = smoothSmall[y1 * dw + x1]
                val top = v00 + (v10 - v00) * fx
                val bot = v01 + (v11 - v01) * fx
                fullBg[outRow + x] = (top + (bot - top) * fy).roundToInt().coerceIn(0, 255)
            }
        }
        return fullBg
    }

    private fun separableBoxBlur(src: IntArray, w: Int, h: Int, radius: Int): IntArray {
        val tmp = IntArray(w * h)
        val dst = IntArray(w * h)
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                val a = (x - radius).coerceAtLeast(0)
                val b = (x + radius).coerceAtMost(w - 1)
                var sum = 0
                for (k in a..b) sum += src[row + k]
                tmp[row + x] = sum / (b - a + 1)
            }
        }
        for (y in 0 until h) {
            val a = (y - radius).coerceAtLeast(0)
            val b = (y + radius).coerceAtMost(h - 1)
            val row = y * w
            val cnt = (b - a + 1)
            for (x in 0 until w) {
                var sum = 0
                for (k in a..b) sum += tmp[k * w + x]
                dst[row + x] = sum / cnt
            }
        }
        return dst
    }

    private fun separableExtrema(src: IntArray, w: Int, h: Int, radius: Int, isMax: Boolean): IntArray {
        val tmp = IntArray(w * h)
        val dst = IntArray(w * h)
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                val a = (x - radius).coerceAtLeast(0)
                val b = (x + radius).coerceAtMost(w - 1)
                var best = src[row + a]
                for (k in a + 1..b) {
                    val v = src[row + k]
                    if (if (isMax) v > best else v < best) best = v
                }
                tmp[row + x] = best
            }
        }
        for (y in 0 until h) {
            val a = (y - radius).coerceAtLeast(0)
            val b = (y + radius).coerceAtMost(h - 1)
            val row = y * w
            for (x in 0 until w) {
                var best = tmp[a * w + x]
                for (k in a + 1..b) {
                    val v = tmp[k * w + x]
                    if (if (isMax) v > best else v < best) best = v
                }
                dst[row + x] = best
            }
        }
        return dst
    }

    /**
     * Tiled 8x8 Luminance CLAHE attenuated smoothly above luma > 195 so flat white paper stays spotless
     * without amplifying micro-noise or grain.
     */
    private fun applyLuminanceClahe8x8(
        luma: IntArray,
        w: Int,
        h: Int,
        clipFactor: Float,
        strength: Float
    ): IntArray {
        if (w < 64 || h < 64) return luma
        val gridX = 8
        val gridY = 8
        val luts = Array(gridY * gridX) { IntArray(256) }

        for (ty in 0 until gridY) {
            val y0 = (ty * h) / gridY
            val y1 = ((ty + 1) * h) / gridY
            for (tx in 0 until gridX) {
                val x0 = (tx * w) / gridX
                val x1 = ((tx + 1) * w) / gridX
                val hist = IntArray(256)
                var count = 0
                for (y in y0 until y1) {
                    val row = y * w
                    for (x in x0 until x1) {
                        hist[luma[row + x].coerceIn(0, 255)]++
                        count++
                    }
                }
                val avgBin = (count / 256f).coerceAtLeast(1f)
                val clipLimit = max(2, (avgBin * clipFactor).roundToInt())
                var excess = 0
                for (i in 0..255) {
                    if (hist[i] > clipLimit) {
                        excess += hist[i] - clipLimit
                        hist[i] = clipLimit
                    }
                }
                val redist = excess / 256
                var rem = excess % 256
                for (i in 0..255) {
                    hist[i] += redist
                    if (rem > 0) {
                        hist[i]++
                        rem--
                    }
                }
                val lut = luts[ty * gridX + tx]
                var cdf = 0
                val normDenom = count.coerceAtLeast(1).toFloat()
                for (i in 0..255) {
                    cdf += hist[i]
                    lut[i] = ((cdf / normDenom) * 255f).roundToInt().coerceIn(0, 255)
                }
            }
        }

        val out = IntArray(w * h)
        val tileW = (w.toFloat() / gridX).coerceAtLeast(1f)
        val tileH = (h.toFloat() / gridY).coerceAtLeast(1f)

        for (y in 0 until h) {
            val cy = (y / tileH) - 0.5f
            val ty0 = cy.toInt().coerceIn(0, gridY - 1)
            val ty1 = (ty0 + 1).coerceIn(0, gridY - 1)
            val fy = (cy - ty0).coerceIn(0f, 1f)
            val row = y * w
            for (x in 0 until w) {
                val cx = (x / tileW) - 0.5f
                val tx0 = cx.toInt().coerceIn(0, gridX - 1)
                val tx1 = (tx0 + 1).coerceIn(0, gridX - 1)
                val fx = (cx - tx0).coerceIn(0f, 1f)

                val v = luma[row + x].coerceIn(0, 255)
                val a = luts[ty0 * gridX + tx0][v]
                val b = luts[ty0 * gridX + tx1][v]
                val c = luts[ty1 * gridX + tx0][v]
                val d = luts[ty1 * gridX + tx1][v]
                val top = a + (b - a) * fx
                val bot = c + (d - c) * fx
                val eq = top + (bot - top) * fy

                // Smoothly attenuate CLAHE in high-luma white paper band (>195..228)
                val paperFade = if (v >= 228) 0f else if (v <= 195) 1f else (228 - v) / 33f
                val effStrength = strength * paperFade
                out[row + x] = (v + (eq - v) * effStrength).roundToInt().coerceIn(0, 255)
            }
        }
        return out
    }

    /**
     * Sauvola adaptive binarization via O(1) integral mean + squared integral std-dev,
     * followed by 3x3 isolated speckle cleanup and optional stroke thickness adjustment.
     */
    private fun sauvolaBinarizeWithSpeckleClean(
        luma: IntArray,
        w: Int,
        h: Int,
        radius: Int,
        contrast: Float,
        strokeThickness: Float
    ): IntArray {
        val n = w * h
        val stride = w + 1
        val sat = LongArray((w + 1) * (h + 1))
        val satSq = LongArray((w + 1) * (h + 1))

        for (y in 0 until h) {
            var rowSum = 0L
            var rowSqSum = 0L
            val sRow = y * w
            val dRow = (y + 1) * stride
            val pRow = y * stride
            for (x in 0 until w) {
                val v = luma[sRow + x].toLong()
                rowSum += v
                rowSqSum += v * v
                sat[dRow + x + 1] = sat[pRow + x + 1] + rowSum
                satSq[dRow + x + 1] = satSq[pRow + x + 1] + rowSqSum
            }
        }

        val k = (0.24f - (contrast - 1f) * 0.14f - strokeThickness * 0.08f).coerceIn(0.08f, 0.42f)
        val out = IntArray(n)
        val inkMask = BooleanArray(n)

        for (y in 0 until h) {
            val y1 = (y - radius).coerceAtLeast(0)
            val y2 = (y + radius).coerceAtMost(h - 1)
            val dRow = y * w
            val topOff = y1 * stride
            val botOff = (y2 + 1) * stride
            for (x in 0 until w) {
                val x1 = (x - radius).coerceAtLeast(0)
                val x2 = (x + radius).coerceAtMost(w - 1)
                val count = ((x2 - x1 + 1) * (y2 - y1 + 1)).toDouble()
                val sum = (sat[botOff + x2 + 1] - sat[topOff + x2 + 1] - sat[botOff + x1] + sat[topOff + x1]).toDouble()
                val sqSum = (satSq[botOff + x2 + 1] - satSq[topOff + x2 + 1] - satSq[botOff + x1] + satSq[topOff + x1]).toDouble()

                val mean = sum / count
                val variance = (sqSum / count - mean * mean).coerceAtLeast(0.0)
                val std = sqrt(variance)
                val threshold = mean * (1.0 + k * (std / 128.0 - 1.0))
                val v = luma[dRow + x].toDouble()
                val diff = v - threshold

                val outVal = when {
                    std < 7.5 && mean > 195.0 -> 255
                    diff >= 6.0 -> 255
                    diff <= -6.0 -> 14
                    else -> (14.0 + ((diff + 6.0) / 12.0) * 241.0).roundToInt().coerceIn(0, 255)
                }
                out[dRow + x] = outVal
                inkMask[dRow + x] = outVal < 140
            }
        }

        for (y in 1 until h - 1) {
            val row = y * w
            for (x in 1 until w - 1) {
                if (inkMask[row + x]) {
                    var nInk = 0
                    if (inkMask[row - w + x - 1]) nInk++
                    if (inkMask[row - w + x]) nInk++
                    if (inkMask[row - w + x + 1]) nInk++
                    if (inkMask[row + x - 1]) nInk++
                    if (inkMask[row + x + 1]) nInk++
                    if (inkMask[row + w + x - 1]) nInk++
                    if (inkMask[row + w + x]) nInk++
                    if (inkMask[row + w + x + 1]) nInk++
                    if (nInk == 0) {
                        out[row + x] = 255
                        inkMask[row + x] = false
                    }
                }
            }
        }

        if (strokeThickness > 0.28f) {
            val dilStrength = ((strokeThickness - 0.28f) / 0.72f).coerceIn(0f, 1f)
            val copy = out.copyOf()
            for (y in 1 until h - 1) {
                val row = y * w
                for (x in 1 until w - 1) {
                    val m = minOf(copy[row + x], copy[row - w + x], copy[row + w + x], copy[row + x - 1], copy[row + x + 1])
                    if (m < out[row + x]) {
                        out[row + x] = (out[row + x] + (m - out[row + x]) * dilStrength * 0.7f).roundToInt().coerceIn(0, 255)
                    }
                }
            }
        } else if (strokeThickness < -0.28f) {
            val eroStrength = ((-strokeThickness - 0.28f) / 0.72f).coerceIn(0f, 1f)
            val copy = out.copyOf()
            for (y in 1 until h - 1) {
                val row = y * w
                for (x in 1 until w - 1) {
                    val m = maxOf(copy[row + x], copy[row - w + x], copy[row + w + x], copy[row + x - 1], copy[row + x + 1])
                    if (m > out[row + x]) {
                        out[row + x] = (out[row + x] + (m - out[row + x]) * eroStrength * 0.65f).roundToInt().coerceIn(0, 255)
                    }
                }
            }
        }

        return out
    }

    private fun findPercentiles(values: IntArray, lowPct: Float, highPct: Float): Pair<Int, Int> {
        val hist = IntArray(256)
        for (v in values) hist[v.coerceIn(0, 255)]++
        val total = values.size
        val lowTarget = (total * lowPct).toInt()
        val highTarget = (total * highPct).toInt()
        var acc = 0
        var lowVal = 0
        var highVal = 255
        var foundLow = false
        for (i in 0..255) {
            acc += hist[i]
            if (!foundLow && acc >= lowTarget) {
                lowVal = i
                foundLow = true
            }
            if (acc >= highTarget) {
                highVal = i
                break
            }
        }
        return lowVal to highVal.coerceAtLeast(lowVal + 16)
    }

    /**
     * 3x3 8-neighbor bilateral edge-preserving filter:
     * Smooths paper micro-speckles while preserving high-contrast ink strokes completely intact.
     */
    private fun edgeSafeBilateralDenoise(
        src: IntArray,
        w: Int,
        h: Int,
        rangeThreshold: Int = 30
    ): IntArray {
        val dst = src.copyOf()
        val offsets = intArrayOf(-w - 1, -w, -w + 1, -1, 1, w - 1, w, w + 1)
        val spatialWeights = intArrayOf(1, 2, 1, 2, 2, 1, 2, 1)
        val rangeLimit = rangeThreshold * 3

        for (y in 1 until h - 1) {
            val row = y * w
            for (x in 1 until w - 1) {
                val centerIdx = row + x
                val c = src[centerIdx]
                val cr = (c shr 16) and 0xFF
                val cg = (c shr 8) and 0xFF
                val cb = c and 0xFF

                var sumR = cr * 4
                var sumG = cg * 4
                var sumB = cb * 4
                var wSum = 4

                for (k in offsets.indices) {
                    val nb = src[centerIdx + offsets[k]]
                    val nr = (nb shr 16) and 0xFF
                    val ng = (nb shr 8) and 0xFF
                    val nbB = nb and 0xFF
                    val diff = abs(nr - cr) + abs(ng - cg) + abs(nbB - cb)
                    if (diff <= rangeLimit) {
                        val wt = spatialWeights[k]
                        sumR += nr * wt
                        sumG += ng * wt
                        sumB += nbB * wt
                        wSum += wt
                    }
                }
                dst[centerIdx] = (0xFF shl 24) or
                    ((sumR / wSum) shl 16) or
                    ((sumG / wSum) shl 8) or
                    (sumB / wSum)
            }
        }
        return dst
    }

    /**
     * Thresholded unsharp mask (~r=1.2 equivalent):
     * Sharpens real text strokes and fine lines without magnifying flat paper grain (deltas < threshold ignored).
     */
    private fun thresholdedUnsharpMaskRadius12(
        src: IntArray,
        w: Int,
        h: Int,
        amount: Float,
        noiseGateThreshold: Int = 7
    ): IntArray {
        val dst = src.copyOf()
        for (y in 1 until h - 1) {
            val row = y * w
            for (x in 1 until w - 1) {
                val c = src[row + x]
                val top = src[row - w + x]
                val bot = src[row + w + x]
                val left = src[row + x - 1]
                val right = src[row + x + 1]
                val tl = src[row - w + x - 1]
                val tr = src[row - w + x + 1]
                val bl = src[row + w + x - 1]
                val br = src[row + w + x + 1]

                val r = ((c shr 16) and 0xFF)
                val g = ((c shr 8) and 0xFF)
                val b = (c and 0xFF)

                val blurR = (r * 4 + (((top shr 16) and 0xFF) + ((bot shr 16) and 0xFF) + ((left shr 16) and 0xFF) + ((right shr 16) and 0xFF)) * 2 +
                    (((tl shr 16) and 0xFF) + ((tr shr 16) and 0xFF) + ((bl shr 16) and 0xFF) + ((br shr 16) and 0xFF))) / 16f
                val blurG = (g * 4 + (((top shr 8) and 0xFF) + ((bot shr 8) and 0xFF) + ((left shr 8) and 0xFF) + ((right shr 8) and 0xFF)) * 2 +
                    (((tl shr 8) and 0xFF) + ((tr shr 8) and 0xFF) + ((bl shr 8) and 0xFF) + ((br shr 8) and 0xFF))) / 16f
                val blurB = (b * 4 + ((top and 0xFF) + (bot and 0xFF) + (left and 0xFF) + (right and 0xFF)) * 2 +
                    ((tl and 0xFF) + (tr and 0xFF) + (bl and 0xFF) + (br and 0xFF))) / 16f

                val dR = r - blurR
                val dG = g - blurG
                val dB = b - blurB
                val maxDelta = maxOf(abs(dR), abs(dG), abs(dB))
                if (maxDelta < noiseGateThreshold) {
                    dst[row + x] = c
                } else {
                    val outR = (r + dR * amount).roundToInt().coerceIn(0, 255)
                    val outG = (g + dG * amount).roundToInt().coerceIn(0, 255)
                    val outB = (b + dB * amount).roundToInt().coerceIn(0, 255)
                    dst[row + x] = (0xFF shl 24) or (outR shl 16) or (outG shl 8) or outB
                }
            }
        }
        return dst
    }
}
