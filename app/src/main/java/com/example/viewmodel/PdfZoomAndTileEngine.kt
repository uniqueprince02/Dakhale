package com.example.viewmodel

import android.graphics.Bitmap
import android.util.LruCache
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Normalized [0f..1f] bounding box for a logical text column or paragraph on a PDF page,
 * expressed in visual page coordinates (matching the rendered PDF page orientation).
 */
data class PdfTextBlockNorm(
    val normLeft: Float,
    val normTop: Float,
    val normRight: Float,
    val normBottom: Float
) {
    val normWidth: Float
        get() = (normRight - normLeft).coerceIn(0.01f, 1f)

    val normHeight: Float
        get() = (normBottom - normTop).coerceIn(0.01f, 1f)

    val area: Float
        get() = normWidth * normHeight

    fun contains(nx: Float, ny: Float, padX: Float = 0.025f, padY: Float = 0.02f): Boolean {
        return nx in (normLeft - padX)..(normRight + padX) &&
            ny in (normTop - padY)..(normBottom + padY)
    }
}

data class PdfGlyphNormRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val spaceWidthNorm: Float = 0.008f
)

data class PdfRectNorm(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val width: Float get() = (right - left).coerceAtLeast(0f)
    val height: Float get() = (bottom - top).coerceAtLeast(0f)
}

data class PdfPageOriginPx(
    val leftPx: Float,
    val topPx: Float
)

data class PdfAnchoredZoomResult(
    val targetRelativeScale: Float,
    val targetFitMode: PdfFitMode,
    val pageLeftPx: Float,
    val pageTopPx: Float,
    val pageWidthPx: Float,
    val pageHeightPx: Float,
    val matchedTextBlock: PdfTextBlockNorm? = null
)

object PdfZoomMath {

    const val MIN_ZOOM_SCALE = 0.35f
    const val MAX_ZOOM_SCALE = 4.0f
    const val DEFAULT_DOUBLE_TAP_ZOOM = 2.5f
    const val DOUBLE_TAP_ANIM_MS = 250
    private const val BLOCK_FIT_MARGIN_FRACTION = 0.92f
    private const val ZOOMED_THRESHOLD_EPS = 0.04f

    fun groupGlyphRectsToTextBlocks(glyphs: List<PdfGlyphNormRect>): List<PdfTextBlockNorm> {
        if (glyphs.isEmpty()) return emptyList()
        val sortedGlyphs = glyphs
            .filter { it.right > it.left && it.bottom > it.top }
            .sortedWith(compareBy<PdfGlyphNormRect> { it.top }.thenBy { it.left })
        if (sortedGlyphs.isEmpty()) return emptyList()

        // 1. Group glyphs into baseline rows
        val rows = mutableListOf<MutableList<PdfGlyphNormRect>>()
        for (g in sortedGlyphs) {
            val h = (g.bottom - g.top).coerceAtLeast(0.006f)
            val centerY = (g.top + g.bottom) * 0.5f
            val prevRow = rows.lastOrNull()
            if (prevRow != null) {
                val rowTop = prevRow.minOf { it.top }
                val rowBottom = prevRow.maxOf { it.bottom }
                val rowCenterY = (rowTop + rowBottom) * 0.5f
                val rowH = (rowBottom - rowTop).coerceAtLeast(0.006f)
                if (abs(centerY - rowCenterY) <= max(rowH, h) * 0.55f) {
                    prevRow.add(g)
                    continue
                }
            }
            rows.add(mutableListOf(g))
        }

        // 2. Split each row horizontally across column gaps into line segments
        val lineSegments = mutableListOf<PdfTextBlockNorm>()
        for (row in rows) {
            val rowSorted = row.sortedBy { it.left }
            var segL = rowSorted.first().left
            var segT = rowSorted.first().top
            var segR = rowSorted.first().right
            var segB = rowSorted.first().bottom

            for (idx in 1 until rowSorted.size) {
                val g = rowSorted[idx]
                val gap = g.left - segR
                val segH = (segB - segT).coerceAtLeast(0.008f)
                val colGapThreshold = max(0.032f, max(g.spaceWidthNorm * 4.5f, segH * 1.35f))
                if (gap > colGapThreshold) {
                    lineSegments.add(
                        PdfTextBlockNorm(
                            normLeft = segL.coerceIn(0f, 1f),
                            normTop = segT.coerceIn(0f, 1f),
                            normRight = segR.coerceIn(0f, 1f),
                            normBottom = segB.coerceIn(0f, 1f)
                        )
                    )
                    segL = g.left
                    segT = g.top
                    segR = g.right
                    segB = g.bottom
                } else {
                    segL = min(segL, g.left)
                    segT = min(segT, g.top)
                    segR = max(segR, g.right)
                    segB = max(segB, g.bottom)
                }
            }
            lineSegments.add(
                PdfTextBlockNorm(
                    normLeft = segL.coerceIn(0f, 1f),
                    normTop = segT.coerceIn(0f, 1f),
                    normRight = segR.coerceIn(0f, 1f),
                    normBottom = segB.coerceIn(0f, 1f)
                )
            )
        }

        if (lineSegments.isEmpty()) return emptyList()

        // 3. Merge vertically adjacent segments in the same column into paragraph / column blocks
        val blocks = mutableListOf<PdfTextBlockNorm>()
        for (seg in lineSegments.sortedWith(compareBy<PdfTextBlockNorm> { it.normTop }.thenBy { it.normLeft })) {
            var matchedIndex = -1
            for (i in blocks.indices.reversed()) {
                val b = blocks[i]
                val vertGap = seg.normTop - b.normBottom
                val approxLineH = min(seg.normHeight, max(0.012f, b.normHeight / 2f)).coerceAtLeast(0.01f)
                if (vertGap > max(0.032f, approxLineH * 2.1f) || vertGap < -approxLineH) continue

                val overlapW = min(b.normRight, seg.normRight) - max(b.normLeft, seg.normLeft)
                val minW = min(b.normWidth, seg.normWidth).coerceAtLeast(0.01f)
                val alignedLeft = abs(b.normLeft - seg.normLeft) <= 0.045f
                val alignedCenter = abs((b.normLeft + b.normRight) * 0.5f - (seg.normLeft + seg.normRight) * 0.5f) <= 0.04f
                val sameColumnSpan = overlapW > 0f && (overlapW / minW >= 0.25f || alignedLeft || alignedCenter)
                val drasticWidthJump = max(b.normWidth, seg.normWidth) > minW * 1.85f &&
                    min(b.normWidth, seg.normWidth) < 0.45f &&
                    max(b.normWidth, seg.normWidth) > 0.65f
                if (sameColumnSpan && !drasticWidthJump) {
                    matchedIndex = i
                    break
                }
            }
            if (matchedIndex >= 0) {
                val existing = blocks[matchedIndex]
                blocks[matchedIndex] = PdfTextBlockNorm(
                    normLeft = min(existing.normLeft, seg.normLeft),
                    normTop = min(existing.normTop, seg.normTop),
                    normRight = max(existing.normRight, seg.normRight),
                    normBottom = max(existing.normBottom, seg.normBottom)
                )
            } else {
                blocks.add(seg)
            }
        }

        return blocks
            .filter { it.normWidth >= 0.03f && it.normHeight >= 0.008f }
            .sortedBy { it.area }
            .take(64)
    }

    fun fitModeRelativeScale(
        geometry: PdfPageGeometry?,
        fitMode: PdfFitMode,
        viewportWidthDp: Float,
        viewportHeightDp: Float,
        gutterDp: Float = PdfFitCalculator.DEFAULT_GUTTER_DP,
        extraRotationDeg: Int = 0
    ): Float {
        val targetMode = if (fitMode == PdfFitMode.CUSTOM) PdfFitMode.FIT_WIDTH else fitMode
        return PdfFitCalculator.computeDisplaySizeDp(
            geometry = geometry,
            fitMode = targetMode,
            viewportWidthDp = viewportWidthDp,
            viewportHeightDp = viewportHeightDp,
            gutterDp = gutterDp,
            customZoomScale = 1f,
            extraRotationDeg = extraRotationDeg
        ).relativeToFitWidth.coerceIn(MIN_ZOOM_SCALE, MAX_ZOOM_SCALE)
    }

    fun isZoomedIn(
        fitMode: PdfFitMode,
        currentRelativeScale: Float,
        baseFitRelativeScale: Float
    ): Boolean {
        if (fitMode == PdfFitMode.CUSTOM) {
            return abs(currentRelativeScale - baseFitRelativeScale) > ZOOMED_THRESHOLD_EPS ||
                currentRelativeScale > baseFitRelativeScale + ZOOMED_THRESHOLD_EPS
        }
        return currentRelativeScale > baseFitRelativeScale + ZOOMED_THRESHOLD_EPS
    }

    fun selectSmartBlockAt(
        blocks: List<PdfTextBlockNorm>,
        nx: Float,
        ny: Float
    ): PdfTextBlockNorm? {
        if (blocks.isEmpty()) return null
        val safeX = nx.coerceIn(0f, 1f)
        val safeY = ny.coerceIn(0f, 1f)
        return blocks
            .filter { it.contains(safeX, safeY) }
            .minByOrNull { it.area }
    }

    fun computeSmartZoomInScale(
        blocks: List<PdfTextBlockNorm>,
        tapNormX: Float,
        tapNormY: Float,
        currentRelativeScale: Float
    ): Pair<Float, PdfTextBlockNorm?> {
        val hitBlock = selectSmartBlockAt(blocks, tapNormX, tapNormY)
        if (hitBlock != null) {
            val blockScale = (BLOCK_FIT_MARGIN_FRACTION / hitBlock.normWidth)
            val minMeaningfulZoom = max(1.35f, currentRelativeScale * 1.25f)
            if (blockScale >= minMeaningfulZoom || hitBlock.normWidth <= 0.72f) {
                return blockScale.coerceIn(1.45f, MAX_ZOOM_SCALE) to hitBlock
            }
        }
        return DEFAULT_DOUBLE_TAP_ZOOM.coerceIn(MIN_ZOOM_SCALE, MAX_ZOOM_SCALE) to hitBlock
    }

    fun clampPageOrigin(
        idealLeftPx: Float,
        idealTopPx: Float,
        pageWidthPx: Float,
        pageHeightPx: Float,
        viewportWidthPx: Float,
        viewportHeightPx: Float
    ): PdfPageOriginPx {
        val safeVpW = viewportWidthPx.coerceAtLeast(1f)
        val safeVpH = viewportHeightPx.coerceAtLeast(1f)
        val safePageW = pageWidthPx.coerceAtLeast(1f)
        val safePageH = pageHeightPx.coerceAtLeast(1f)

        val clampedLeft = if (safePageW <= safeVpW) {
            (safeVpW - safePageW) / 2f
        } else {
            idealLeftPx.coerceIn(safeVpW - safePageW, 0f)
        }

        val clampedTop = if (safePageH <= safeVpH) {
            (safeVpH - safePageH) / 2f
        } else {
            idealTopPx.coerceIn(safeVpH - safePageH, 0f)
        }

        return PdfPageOriginPx(leftPx = clampedLeft, topPx = clampedTop)
    }

    fun computeAnchoredOrigin(
        oldLeftPx: Float,
        oldTopPx: Float,
        oldWidthPx: Float,
        oldHeightPx: Float,
        tapX: Float,
        tapY: Float,
        newWidthPx: Float,
        newHeightPx: Float,
        viewportWidthPx: Float,
        viewportHeightPx: Float
    ): PdfPageOriginPx {
        val safeOldW = oldWidthPx.coerceAtLeast(1f)
        val safeOldH = oldHeightPx.coerceAtLeast(1f)
        val anchorNormX = ((tapX - oldLeftPx) / safeOldW).coerceIn(0f, 1f)
        val anchorNormY = ((tapY - oldTopPx) / safeOldH).coerceIn(0f, 1f)

        val idealLeft = tapX - anchorNormX * newWidthPx
        val idealTop = tapY - anchorNormY * newHeightPx

        return clampPageOrigin(
            idealLeftPx = idealLeft,
            idealTopPx = idealTop,
            pageWidthPx = newWidthPx,
            pageHeightPx = newHeightPx,
            viewportWidthPx = viewportWidthPx,
            viewportHeightPx = viewportHeightPx
        )
    }

    fun computeDoubleTapTransition(
        geometry: PdfPageGeometry?,
        blocks: List<PdfTextBlockNorm>,
        currentFitMode: PdfFitMode,
        restoredFitMode: PdfFitMode,
        currentRelativeScale: Float,
        currentPageLeftPx: Float,
        currentPageTopPx: Float,
        viewportWidthDp: Float,
        viewportHeightDp: Float,
        density: Float,
        tapX: Float,
        tapY: Float,
        gutterDp: Float = PdfFitCalculator.DEFAULT_GUTTER_DP,
        extraRotationDeg: Int = 0
    ): PdfAnchoredZoomResult {
        val safeDensity = density.coerceAtLeast(1f)
        val vpWPx = (viewportWidthDp * safeDensity).coerceAtLeast(1f)
        val vpHPx = (viewportHeightDp * safeDensity).coerceAtLeast(1f)

        val fitWidthSizeDp = PdfFitCalculator.computeDisplaySizeDp(
            geometry = geometry,
            fitMode = PdfFitMode.FIT_WIDTH,
            viewportWidthDp = viewportWidthDp,
            viewportHeightDp = viewportHeightDp,
            gutterDp = gutterDp,
            customZoomScale = 1f,
            extraRotationDeg = extraRotationDeg
        )
        val fitWidthPx = (fitWidthSizeDp.widthDp * safeDensity).coerceAtLeast(1f)
        val fitHeightPx = (fitWidthSizeDp.heightDp * safeDensity).coerceAtLeast(1f)

        val oldPageWPx = fitWidthPx * currentRelativeScale
        val oldPageHPx = fitHeightPx * currentRelativeScale

        val tapNormX = ((tapX - currentPageLeftPx) / oldPageWPx.coerceAtLeast(1f)).coerceIn(0f, 1f)
        val tapNormY = ((tapY - currentPageTopPx) / oldPageHPx.coerceAtLeast(1f)).coerceIn(0f, 1f)

        val safeRestoredMode = if (restoredFitMode == PdfFitMode.CUSTOM) PdfFitMode.FIT_WIDTH else restoredFitMode
        val baseFitRel = fitModeRelativeScale(
            geometry = geometry,
            fitMode = safeRestoredMode,
            viewportWidthDp = viewportWidthDp,
            viewportHeightDp = viewportHeightDp,
            gutterDp = gutterDp,
            extraRotationDeg = extraRotationDeg
        )
        val currentlyZoomed = isZoomedIn(currentFitMode, currentRelativeScale, baseFitRel)

        val targetFitMode: PdfFitMode
        val targetRelScale: Float
        val matchedBlock: PdfTextBlockNorm?
        if (currentlyZoomed) {
            targetFitMode = safeRestoredMode
            targetRelScale = baseFitRel
            matchedBlock = null
        } else {
            val (smartScale, hit) = computeSmartZoomInScale(
                blocks = blocks,
                tapNormX = tapNormX,
                tapNormY = tapNormY,
                currentRelativeScale = currentRelativeScale
            )
            targetFitMode = PdfFitMode.CUSTOM
            targetRelScale = smartScale
            matchedBlock = hit
        }

        val newPageWPx = fitWidthPx * targetRelScale
        val newPageHPx = fitHeightPx * targetRelScale
        val origin = computeAnchoredOrigin(
            oldLeftPx = currentPageLeftPx,
            oldTopPx = currentPageTopPx,
            oldWidthPx = oldPageWPx,
            oldHeightPx = oldPageHPx,
            tapX = tapX,
            tapY = tapY,
            newWidthPx = newPageWPx,
            newHeightPx = newPageHPx,
            viewportWidthPx = vpWPx,
            viewportHeightPx = vpHPx
        )

        return PdfAnchoredZoomResult(
            targetRelativeScale = targetRelScale,
            targetFitMode = targetFitMode,
            pageLeftPx = origin.leftPx,
            pageTopPx = origin.topPx,
            pageWidthPx = newPageWPx,
            pageHeightPx = newPageHPx,
            matchedTextBlock = matchedBlock
        )
    }

    /**
     * Computes the normalized sub-rectangle [0..1] of a page that is currently visible
     * inside the viewport, padded by [overscanNorm] so small panning gestures remain sharp.
     */
    fun computeVisibleNormalizedRect(
        pageLeftPx: Float,
        pageTopPx: Float,
        pageWidthPx: Float,
        pageHeightPx: Float,
        viewportWidthPx: Float,
        viewportHeightPx: Float,
        overscanNorm: Float = 0.08f
    ): PdfRectNorm? {
        if (pageWidthPx < 1f || pageHeightPx < 1f || viewportWidthPx < 1f || viewportHeightPx < 1f) {
            return null
        }
        val interLeft = max(0f, pageLeftPx)
        val interTop = max(0f, pageTopPx)
        val interRight = min(viewportWidthPx, pageLeftPx + pageWidthPx)
        val interBottom = min(viewportHeightPx, pageTopPx + pageHeightPx)
        if (interRight <= interLeft + 2f || interBottom <= interTop + 2f) {
            return null
        }

        val rawL = ((interLeft - pageLeftPx) / pageWidthPx).coerceIn(0f, 1f)
        val rawT = ((interTop - pageTopPx) / pageHeightPx).coerceIn(0f, 1f)
        val rawR = ((interRight - pageLeftPx) / pageWidthPx).coerceIn(0f, 1f)
        val rawB = ((interBottom - pageTopPx) / pageHeightPx).coerceIn(0f, 1f)

        return PdfRectNorm(
            left = (rawL - overscanNorm).coerceIn(0f, 1f),
            top = (rawT - overscanNorm).coerceIn(0f, 1f),
            right = (rawR + overscanNorm).coerceIn(0f, 1f),
            bottom = (rawB + overscanNorm).coerceIn(0f, 1f)
        )
    }
}

data class PdfPageTileKey(
    val filePath: String,
    val pageIndex: Int,
    val fullPageWidthPx: Int,
    val regionLeftQ: Int,
    val regionTopQ: Int,
    val regionRightQ: Int,
    val regionBottomQ: Int,
    val darkMode: Boolean
) {
    fun asString(): String =
        "${filePath}_${pageIndex}_${fullPageWidthPx}_${regionLeftQ}_${regionTopQ}_${regionRightQ}_${regionBottomQ}_$darkMode"

    companion object {
        fun from(
            filePath: String,
            pageIndex: Int,
            fullPageWidthPx: Int,
            region: PdfRectNorm,
            darkMode: Boolean
        ): PdfPageTileKey {
            val qL = (region.left * 100f).roundToInt().coerceIn(0, 100)
            val qT = (region.top * 100f).roundToInt().coerceIn(0, 100)
            val qR = (region.right * 100f).roundToInt().coerceIn(0, 100)
            val qB = (region.bottom * 100f).roundToInt().coerceIn(0, 100)
            return PdfPageTileKey(
                filePath = filePath,
                pageIndex = pageIndex,
                fullPageWidthPx = fullPageWidthPx,
                regionLeftQ = qL,
                regionTopQ = qT,
                regionRightQ = qR,
                regionBottomQ = qB,
                darkMode = darkMode
            )
        }
    }
}

data class PdfRenderedTile(
    val cacheKey: String,
    val bitmap: Bitmap,
    val fullPageWidthPx: Int,
    val region: PdfRectNorm,
    val darkMode: Boolean
)

/**
 * Memory-bounded tile cache with reference counting so bitmaps currently attached to
 * Compose are never recycled mid-draw, while evicted / released tiles are recycled immediately.
 */
class PdfTileCacheManager(
    maxMemoryKb: Int = computeDefaultCacheKb()
) {
    private val lock = Any()
    private val activeRefs = LinkedHashMap<Bitmap, Int>()
    private val inCacheSet = LinkedHashSet<Bitmap>()

    private val cache = object : LruCache<String, PdfRenderedTile>(maxMemoryKb.coerceAtLeast(4 * 1024)) {
        override fun sizeOf(key: String, value: PdfRenderedTile): Int {
            val bytes = if (!value.bitmap.isRecycled) value.bitmap.allocationByteCount else 1024
            return (bytes / 1024).coerceAtLeast(1)
        }

        override fun entryRemoved(
            evicted: Boolean,
            key: String,
            oldValue: PdfRenderedTile,
            newValue: PdfRenderedTile?
        ) {
            synchronized(lock) {
                inCacheSet.remove(oldValue.bitmap)
                val refs = activeRefs[oldValue.bitmap] ?: 0
                if (refs <= 0 && !oldValue.bitmap.isRecycled) {
                    oldValue.bitmap.recycle()
                }
            }
        }
    }

    fun get(key: String): PdfRenderedTile? {
        val entry = cache.get(key) ?: return null
        if (entry.bitmap.isRecycled) {
            cache.remove(key)
            return null
        }
        return entry
    }

    fun put(tile: PdfRenderedTile) {
        if (tile.bitmap.isRecycled) return
        synchronized(lock) {
            inCacheSet.add(tile.bitmap)
        }
        cache.put(tile.cacheKey, tile)
    }

    fun retain(bitmap: Bitmap) {
        synchronized(lock) {
            if (!bitmap.isRecycled) {
                activeRefs[bitmap] = (activeRefs[bitmap] ?: 0) + 1
            }
        }
    }

    fun release(bitmap: Bitmap) {
        synchronized(lock) {
            val next = (activeRefs[bitmap] ?: 0) - 1
            if (next <= 0) {
                activeRefs.remove(bitmap)
                if (!inCacheSet.contains(bitmap) && !bitmap.isRecycled) {
                    bitmap.recycle()
                }
            } else {
                activeRefs[bitmap] = next
            }
        }
    }

    fun sizeKb(): Int = cache.size()

    fun maxSizeKb(): Int = cache.maxSize()

    fun entryCount(): Int = cache.snapshot().size

    fun evictAll() {
        cache.evictAll()
    }

    companion object {
        fun computeDefaultCacheKb(): Int {
            val maxHeapKb = (Runtime.getRuntime().maxMemory() / 1024L).toInt().coerceAtLeast(16 * 1024)
            return (maxHeapKb / 10).coerceIn(8 * 1024, 24 * 1024)
        }
    }
}
