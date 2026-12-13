package com.example.screenshot.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class StitchOverlapResult(
    val overlapPx: Int,
    val confidence: Float
)

class ScreenshotStitchEngine {

    /**
     * Automatically detects the scrolling seam overlap between consecutive screenshots
     * (skips static status-bar regions when matching bottom of image A against top of image B).
     */
    suspend fun detectBestOverlap(
        first: Bitmap,
        second: Bitmap,
        vertical: Boolean = true
    ): StitchOverlapResult = withContext(Dispatchers.Default) {
        val scale = 220f / max(first.width, first.height).coerceAtLeast(1)
        val sw1 = (first.width * scale).roundToInt().coerceAtLeast(32)
        val sh1 = (first.height * scale).roundToInt().coerceAtLeast(32)
        val sw2 = (second.width * scale).roundToInt().coerceAtLeast(32)
        val sh2 = (second.height * scale).roundToInt().coerceAtLeast(32)

        val small1 = Bitmap.createScaledBitmap(first, sw1, sh1, true)
        val small2 = Bitmap.createScaledBitmap(second, sw2, sh2, true)
        try {
            if (vertical) {
                val stripW = min(sw1, sw2)
                val skipTop2 = (sh2 * 0.06f).roundToInt() // skip thin status-bar chrome
                val maxOverlap = min((sh1 * 0.48f).roundToInt(), (sh2 * 0.48f).roundToInt())
                val minOverlap = max(8, (sh2 * 0.06f).roundToInt())
                if (maxOverlap <= minOverlap + skipTop2) {
                    return@withContext StitchOverlapResult(0, 0f)
                }

                var bestOverlapSmall = minOverlap
                var lowestSad = Double.MAX_VALUE
                var secondBestSad = Double.MAX_VALUE

                for (overlap in minOverlap..maxOverlap) {
                    coroutineContext.ensureActive()
                    val yStart1 = sh1 - overlap
                    var diffSum = 0.0
                    var count = 0
                    // Skip static header rows at very top of overlap band
                    for (dy in skipTop2 until overlap step 2) {
                        val y1 = yStart1 + dy
                        val y2 = dy
                        if (y1 !in 0 until sh1 || y2 !in 0 until sh2) continue
                        for (x in 4 until stripW - 4 step 3) {
                            val c1 = small1.getPixel(x, y1)
                            val c2 = small2.getPixel(x, y2)
                            diffSum += abs(((c1 shr 16) and 0xFF) - ((c2 shr 16) and 0xFF)) +
                                abs(((c1 shr 8) and 0xFF) - ((c2 shr 8) and 0xFF)) +
                                abs((c1 and 0xFF) - (c2 and 0xFF))
                            count++
                        }
                    }
                    if (count > 20) {
                        val meanSad = diffSum / count
                        if (meanSad < lowestSad) {
                            secondBestSad = lowestSad
                            lowestSad = meanSad
                            bestOverlapSmall = overlap
                        } else if (meanSad < secondBestSad) {
                            secondBestSad = meanSad
                        }
                    }
                }

                val fullScaleOverlap = ((bestOverlapSmall / scale).roundToInt())
                    .coerceIn(0, min(first.height, second.height) / 2)
                val confidence = (1f - (lowestSad / 95.0).toFloat()).coerceIn(0f, 1f)
                StitchOverlapResult(
                    overlapPx = if (confidence >= 0.35f) fullScaleOverlap else 0,
                    confidence = confidence
                )
            } else {
                val stripH = min(sh1, sh2)
                val maxOverlap = min((sw1 * 0.42f).roundToInt(), (sw2 * 0.42f).roundToInt())
                val minOverlap = max(8, (sw2 * 0.05f).roundToInt())
                if (maxOverlap <= minOverlap) return@withContext StitchOverlapResult(0, 0f)

                var bestOverlapSmall = minOverlap
                var lowestSad = Double.MAX_VALUE
                for (overlap in minOverlap..maxOverlap) {
                    coroutineContext.ensureActive()
                    val xStart1 = sw1 - overlap
                    var diffSum = 0.0
                    var count = 0
                    for (dx in 2 until overlap step 2) {
                        val x1 = xStart1 + dx
                        val x2 = dx
                        for (y in 4 until stripH - 4 step 3) {
                            val c1 = small1.getPixel(x1, y)
                            val c2 = small2.getPixel(x2, y)
                            diffSum += abs(((c1 shr 16) and 0xFF) - ((c2 shr 16) and 0xFF)) +
                                abs(((c1 shr 8) and 0xFF) - ((c2 shr 8) and 0xFF)) +
                                abs((c1 and 0xFF) - (c2 and 0xFF))
                            count++
                        }
                    }
                    if (count > 20) {
                        val meanSad = diffSum / count
                        if (meanSad < lowestSad) {
                            lowestSad = meanSad
                            bestOverlapSmall = overlap
                        }
                    }
                }
                val fullScaleOverlap = ((bestOverlapSmall / scale).roundToInt())
                    .coerceIn(0, min(first.width, second.width) / 2)
                val confidence = (1f - (lowestSad / 95.0).toFloat()).coerceIn(0f, 1f)
                StitchOverlapResult(
                    overlapPx = if (confidence >= 0.35f) fullScaleOverlap else 0,
                    confidence = confidence
                )
            }
        } finally {
            small1.recycle()
            small2.recycle()
        }
    }

    /**
     * Composes [bitmaps] sequentially using [seamOverlapsPx] (size = bitmaps.size - 1)
     * with OOM-safe dimension bounding.
     */
    suspend fun composeStitchedBitmap(
        bitmaps: List<Bitmap>,
        seamOverlapsPx: List<Int>,
        vertical: Boolean = true,
        maxLongSidePx: Int = 8000
    ): Bitmap = withContext(Dispatchers.Default) {
        require(bitmaps.isNotEmpty()) { "At least one screenshot is required to stitch." }
        if (bitmaps.size == 1) {
            return@withContext bitmaps.first().copy(Bitmap.Config.ARGB_8888, false)
        }

        if (vertical) {
            val canvasW = bitmaps.maxOf { it.width }.coerceAtLeast(1)
            var totalH = bitmaps.first().height
            for (i in 1 until bitmaps.size) {
                val ov = seamOverlapsPx.getOrElse(i - 1) { 0 }.coerceIn(0, min(bitmaps[i - 1].height, bitmaps[i].height) / 2)
                totalH += (bitmaps[i].height - ov).coerceAtLeast(32)
            }
            val scale = min(1f, maxLongSidePx.toFloat() / max(canvasW, totalH))
            val outW = (canvasW * scale).roundToInt().coerceAtLeast(1)
            val outH = (totalH * scale).roundToInt().coerceAtLeast(1)

            val out = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
            val c = Canvas(out)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            var curY = 0f
            for (i in bitmaps.indices) {
                coroutineContext.ensureActive()
                val bmp = bitmaps[i]
                val ov = if (i == 0) 0 else seamOverlapsPx.getOrElse(i - 1) { 0 }
                    .coerceIn(0, min(bitmaps[i - 1].height, bmp.height) / 2)
                val srcRect = Rect(0, ov, bmp.width, bmp.height)
                val sliceH = (bmp.height - ov).coerceAtLeast(1)
                val dstRect = android.graphics.RectF(
                    0f,
                    curY * scale,
                    bmp.width * scale,
                    (curY + sliceH) * scale
                )
                c.drawBitmap(bmp, srcRect, dstRect, paint)
                curY += sliceH
            }
            out
        } else {
            val canvasH = bitmaps.maxOf { it.height }.coerceAtLeast(1)
            var totalW = bitmaps.first().width
            for (i in 1 until bitmaps.size) {
                val ov = seamOverlapsPx.getOrElse(i - 1) { 0 }.coerceIn(0, min(bitmaps[i - 1].width, bitmaps[i].width) / 2)
                totalW += (bitmaps[i].width - ov).coerceAtLeast(32)
            }
            val scale = min(1f, maxLongSidePx.toFloat() / max(totalW, canvasH))
            val outW = (totalW * scale).roundToInt().coerceAtLeast(1)
            val outH = (canvasH * scale).roundToInt().coerceAtLeast(1)

            val out = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
            val c = Canvas(out)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            var curX = 0f
            for (i in bitmaps.indices) {
                coroutineContext.ensureActive()
                val bmp = bitmaps[i]
                val ov = if (i == 0) 0 else seamOverlapsPx.getOrElse(i - 1) { 0 }
                    .coerceIn(0, min(bitmaps[i - 1].width, bmp.width) / 2)
                val srcRect = Rect(ov, 0, bmp.width, bmp.height)
                val sliceW = (bmp.width - ov).coerceAtLeast(1)
                val dstRect = android.graphics.RectF(
                    curX * scale,
                    0f,
                    (curX + sliceW) * scale,
                    bmp.height * scale
                )
                c.drawBitmap(bmp, srcRect, dstRect, paint)
                curX += sliceW
            }
            out
        }
    }
}
