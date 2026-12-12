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

class DocumentFilterEngine {

    /**
     * Applies preset filter + morphological background whitening, luminance CLAHE,
     * edge-preserving denoise, Sauvola B&W / Whiteboard / Color enhancement, ink thickness,
     * and r=1.2 unsharp mask. OOM-safe with automatic scaled fallback if needed.
     */
    suspend fun applyFilters(
        source: Bitmap,
        params: ScanFilterParams
    ): Bitmap = withContext(Dispatchers.Default) {
        if (!params.enhanceEnabled ||
            (params.filterType == ScanFilterType.ORIGINAL &&
                abs(params.brightness) < 0.01f &&
                abs(params.contrast - 1f) < 0.01f &&
                params.sharpness < 0.01f &&
                !params.denoise)
        ) {
            return@withContext source.copy(Bitmap.Config.ARGB_8888, false)
        }

        try {
            runFilterPipeline(source, params)
        } catch (_: OutOfMemoryError) {
            val scale = 0.72f
            val sw = (source.width * scale).roundToInt().coerceAtLeast(256)
            val sh = (source.height * scale).roundToInt().coerceAtLeast(256)
            val smaller = Bitmap.createScaledBitmap(source, sw, sh, true)
            try {
                runFilterPipeline(smaller, params)
            } finally {
                if (smaller !== source && !smaller.isRecycled) smaller.recycle()
            }
        }
    }

    private suspend fun runFilterPipeline(
        source: Bitmap,
        params: ScanFilterParams
    ): Bitmap {
        val w = source.width
        val h = source.height
        val n = w * h
        val pixels = IntArray(n)
        source.getPixels(pixels, 0, w, 0, 0, w, h)

        var workPixels = pixels
        if (params.denoise || params.filterType == ScanFilterType.SOFT) {
            workPixels = edgeSafeDenoise3x3(workPixels, w, h)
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

        val effectiveShadowStrength = when (params.filterType) {
            ScanFilterType.ORIGINAL, ScanFilterType.PHOTO -> 0f
            ScanFilterType.AUTO_ENHANCE -> max(0.68f, params.shadowRemoval.coerceIn(0f, 1f))
            ScanFilterType.MAGIC_COLOR -> max(0.65f, params.shadowRemoval)
            ScanFilterType.WHITEBOARD -> max(0.82f, params.shadowRemoval)
            ScanFilterType.BW_DOCUMENT -> max(0.82f, params.shadowRemoval)
            ScanFilterType.GRAYSCALE -> params.shadowRemoval * 0.72f
            ScanFilterType.LIGHTEN -> params.shadowRemoval * 0.55f
            ScanFilterType.SOFT -> params.shadowRemoval * 0.42f
        }

        // 1. Morphological Closing Illumination Estimation (~w/8 window on downsampled grid)
        if (effectiveShadowStrength > 0.02f) {
            coroutineContext.ensureActive()
            val windowSmall = max(5, max(w, h) / 8)
            val bgR = estimateBackgroundMorphClose(rArr, w, h, windowSmall)
            val bgG = estimateBackgroundMorphClose(gArr, w, h, windowSmall)
            val bgB = estimateBackgroundMorphClose(bArr, w, h, windowSmall)

            val targetPaperWhite = if (params.filterType == ScanFilterType.GRAYSCALE) 244f else 250f
            for (i in 0 until n) {
                if ((i and 65535) == 0) coroutineContext.ensureActive()
                val br = bgR[i].coerceAtLeast(38)
                val bg = bgG[i].coerceAtLeast(38)
                val bb = bgB[i].coerceAtLeast(38)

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

        // 2. Preset Color, CLAHE, White Paper Levels & Sauvola Binarization
        when (params.filterType) {
            ScanFilterType.BW_DOCUMENT -> {
                coroutineContext.ensureActive()
                val radius = (max(w, h) / 38).coerceIn(9, 28)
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
                val eqLuma = applyLuminanceClahe(luma, w, h, clipFactor = 2.0f, strength = 0.45f)
                val (low, high) = findPercentiles(eqLuma, 0.005f, 0.96f)
                val span = (high - low).coerceAtLeast(24).toFloat()
                for (i in 0 until n) {
                    val stretched = (((eqLuma[i] - low) / span) * 255f).roundToInt().coerceIn(0, 255)
                    val whitePinned = if (stretched >= 238) 255 else stretched
                    rArr[i] = whitePinned
                    gArr[i] = whitePinned
                    bArr[i] = whitePinned
                }
            }

            ScanFilterType.AUTO_ENHANCE -> {
                coroutineContext.ensureActive()
                val eqLuma = applyLuminanceClahe(luma, w, h, clipFactor = 2.2f, strength = 0.42f)
                val (low, high) = findPercentiles(eqLuma, 0.005f, 0.955f)
                val span = (high - low).coerceAtLeast(28).toFloat()
                for (i in 0 until n) {
                    val baseL = luma[i].coerceAtLeast(1)
                    val targetL = (((eqLuma[i] - low) / span) * 255f).coerceIn(0f, 255f)
                    if (targetL >= 234f) {
                        rArr[i] = 255
                        gArr[i] = 255
                        bArr[i] = 255
                    } else {
                        val ratio = (targetL / baseL).coerceIn(0.45f, 1.85f)
                        rArr[i] = (rArr[i] * ratio).roundToInt().coerceIn(0, 255)
                        gArr[i] = (gArr[i] * ratio).roundToInt().coerceIn(0, 255)
                        bArr[i] = (bArr[i] * ratio).roundToInt().coerceIn(0, 255)
                    }
                }
            }

            ScanFilterType.MAGIC_COLOR -> {
                val eqLuma = applyLuminanceClahe(luma, w, h, clipFactor = 2.4f, strength = 0.48f)
                val (low, high) = findPercentiles(eqLuma, 0.008f, 0.94f)
                val span = (high - low).coerceAtLeast(28).toFloat()
                for (i in 0 until n) {
                    var r = ((rArr[i] - low) / span) * 255f
                    var g = ((gArr[i] - low) / span) * 255f
                    var b = ((bArr[i] - low) / span) * 255f
                    val avg = (r + g + b) / 3f
                    if (avg >= 232f) {
                        rArr[i] = 255; gArr[i] = 255; bArr[i] = 255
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
                val (low, high) = findPercentiles(luma, 0.005f, 0.94f)
                val span = (high - low).coerceAtLeast(28).toFloat()
                for (i in 0 until n) {
                    var r = ((rArr[i] - low) / span) * 255f
                    var g = ((gArr[i] - low) / span) * 255f
                    var b = ((bArr[i] - low) / span) * 255f
                    val avg = (r + g + b) / 3f
                    val maxC = maxOf(r, g, b)
                    val minC = minOf(r, g, b)
                    val chroma = maxC - minC
                    if (avg > 212f && chroma < 24f) {
                        rArr[i] = 255; gArr[i] = 255; bArr[i] = 255
                    } else {
                        val satBoost = 1.68f
                        val gain = if (avg < 170f) 0.86f else 1f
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
                val gamma = 0.70f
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
                    rArr[i] = (14 + rArr[i] * 0.94f).roundToInt().coerceIn(0, 255)
                    gArr[i] = (14 + gArr[i] * 0.94f).roundToInt().coerceIn(0, 255)
                    bArr[i] = (14 + bArr[i] * 0.94f).roundToInt().coerceIn(0, 255)
                }
            }

            ScanFilterType.PHOTO, ScanFilterType.ORIGINAL -> Unit
        }

        // 3. Manual Brightness & Contrast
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

        // Optional crisp thin-edge clean-up on white paper presets (removes dark scanner rim fringes)
        if (params.filterType == ScanFilterType.AUTO_ENHANCE ||
            params.filterType == ScanFilterType.BW_DOCUMENT ||
            params.filterType == ScanFilterType.WHITEBOARD
        ) {
            val rimPx = max(1, min(w, h) / 140)
            for (y in 0 until h) {
                val row = y * w
                val inY = y < rimPx || y >= h - rimPx
                for (x in 0 until w) {
                    if (inY || x < rimPx || x >= w - rimPx) {
                        val idx = row + x
                        val lum = (rArr[idx] + gArr[idx] + bArr[idx]) / 3
                        if (lum < 110) {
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

        // 4. Unsharp Mask (radius ~1.2 equivalent crisp 3x3+5x5 blend)
        val effectiveSharp = when (params.filterType) {
            ScanFilterType.ORIGINAL -> params.sharpness * 0.45f
            ScanFilterType.BW_DOCUMENT -> 0f
            else -> params.sharpness
        }
        val finalPixels = if (effectiveSharp > 0.03f) {
            coroutineContext.ensureActive()
            unsharpMaskRadius12(outPixels, w, h, amount = effectiveSharp * 1.15f)
        } else {
            outPixels
        }

        return Bitmap.createBitmap(finalPixels, w, h, Bitmap.Config.ARGB_8888)
    }

    /**
     * Morphological closing (dilate -> erode) on a 4x downsampled grid with separable 1D extrema
     * + bilinear upsample. Cleanly removes ink text from the illumination map so paper shadows lift evenly.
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
        val radiusSmall = ((fullResWindowPx / factor) / 2).coerceIn(3, 42)

        val small = IntArray(dw * dh)
        for (sy in 0 until dh) {
            val fy = min(h - 1, (sy * h) / dh) * w
            val dRow = sy * dw
            for (sx in 0 until dw) {
                val fx = min(w - 1, (sx * w) / dw)
                small[dRow + sx] = channel[fy + fx]
            }
        }

        // Closing = Dilation (max) then Erosion (min) -> removes dark ink lines cleanly while keeping lighting gradients
        val dil = separableExtrema(small, dw, dh, radiusSmall, isMax = true)
        val closedSmall = separableExtrema(dil, dw, dh, radiusSmall, isMax = false)

        // Bilinear upsample back to w x h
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
                val v00 = closedSmall[y0 * dw + x0]
                val v10 = closedSmall[y0 * dw + x1]
                val v01 = closedSmall[y1 * dw + x0]
                val v11 = closedSmall[y1 * dw + x1]
                val top = v00 + (v10 - v00) * fx
                val bot = v01 + (v11 - v01) * fx
                fullBg[outRow + x] = (top + (bot - top) * fy).roundToInt().coerceIn(0, 255)
            }
        }
        return fullBg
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
     * Tiled 4x4 Luminance CLAHE with bilinear tile blending.
     */
    private fun applyLuminanceClahe(
        luma: IntArray,
        w: Int,
        h: Int,
        clipFactor: Float,
        strength: Float
    ): IntArray {
        if (w < 32 || h < 32) return luma
        val gridX = 4
        val gridY = 4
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
                out[row + x] = (v + (eq - v) * strength).roundToInt().coerceIn(0, 255)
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
                // Sauvola threshold with floor protection against flat white margins
                val threshold = mean * (1.0 + k * (std / 128.0 - 1.0))
                val v = luma[dRow + x].toDouble()
                val diff = v - threshold

                // Smooth sub-pixel anti-aliased edge around binary ink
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

        // Remove isolated 1-pixel dust specks inside clean white paper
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

        // Optional ink boldness adjustment from strokeThickness slider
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

    private fun edgeSafeDenoise3x3(src: IntArray, w: Int, h: Int): IntArray {
        val dst = src.copyOf()
        for (y in 1 until h - 1) {
            val row = y * w
            for (x in 1 until w - 1) {
                val c = src[row + x]
                val cr = (c shr 16) and 0xFF
                val cg = (c shr 8) and 0xFF
                val cb = c and 0xFF

                var sumR = cr * 2
                var sumG = cg * 2
                var sumB = cb * 2
                var wSum = 2

                val n1 = src[row - w + x]; val n2 = src[row + w + x]
                val n3 = src[row + x - 1]; val n4 = src[row + x + 1]
                for (n in intArrayOf(n1, n2, n3, n4)) {
                    val nr = (n shr 16) and 0xFF
                    val ng = (n shr 8) and 0xFF
                    val nb = n and 0xFF
                    if (abs(nr - cr) + abs(ng - cg) + abs(nb - cb) < 42) {
                        sumR += nr
                        sumG += ng
                        sumB += nb
                        wSum += 1
                    }
                }
                dst[row + x] = (0xFF shl 24) or
                    ((sumR / wSum) shl 16) or
                    ((sumG / wSum) shl 8) or
                    (sumB / wSum)
            }
        }
        return dst
    }

    private fun unsharpMaskRadius12(src: IntArray, w: Int, h: Int, amount: Float): IntArray {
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

                // Gaussian r=1.2 style 3x3 weighted kernel: center=4, axial=2, diag=1 (/16)
                val blurR = (r * 4 + (((top shr 16) and 0xFF) + ((bot shr 16) and 0xFF) + ((left shr 16) and 0xFF) + ((right shr 16) and 0xFF)) * 2 +
                    (((tl shr 16) and 0xFF) + ((tr shr 16) and 0xFF) + ((bl shr 16) and 0xFF) + ((br shr 16) and 0xFF))) / 16f
                val blurG = (g * 4 + (((top shr 8) and 0xFF) + ((bot shr 8) and 0xFF) + ((left shr 8) and 0xFF) + ((right shr 8) and 0xFF)) * 2 +
                    (((tl shr 8) and 0xFF) + ((tr shr 8) and 0xFF) + ((bl shr 8) and 0xFF) + ((br shr 8) and 0xFF))) / 16f
                val blurB = (b * 4 + ((top and 0xFF) + (bot and 0xFF) + (left and 0xFF) + (right and 0xFF)) * 2 +
                    ((tl and 0xFF) + (tr and 0xFF) + (bl and 0xFF) + (br and 0xFF))) / 16f

                val outR = (r + (r - blurR) * amount).roundToInt().coerceIn(0, 255)
                val outG = (g + (g - blurG) * amount).roundToInt().coerceIn(0, 255)
                val outB = (b + (b - blurB) * amount).roundToInt().coerceIn(0, 255)

                dst[row + x] = (0xFF shl 24) or (outR shl 16) or (outG shl 8) or outB
            }
        }
        return dst
    }
}
