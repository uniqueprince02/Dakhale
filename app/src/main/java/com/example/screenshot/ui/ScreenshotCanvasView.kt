package com.example.screenshot.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.screenshot.model.AddedTextLayer
import com.example.screenshot.model.BlurRedactLayer
import com.example.screenshot.model.DetectedTextBlock
import com.example.screenshot.model.HighlightLayer
import com.example.screenshot.model.MagnifierLayer
import com.example.screenshot.model.NumberStepLayer
import com.example.screenshot.model.ReplacedTextLayer
import com.example.screenshot.model.ScreenshotLayer
import com.example.screenshot.model.ScreenshotPageState
import com.example.screenshot.model.ScreenshotToolbarTool
import com.example.screenshot.model.ShapeLayer
import com.example.screenshot.model.SpotlightLayer
import com.example.screenshot.model.StickerLayer
import com.example.screenshot.model.StrokePoint
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

private val PaperlyAccentOrange = Color(0xFFC4501B)

@Composable
fun ScreenshotCanvasView(
    page: ScreenshotPageState,
    previewBitmap: Bitmap?,
    activeTool: ScreenshotToolbarTool,
    eraserMode: Boolean,
    multiSelectMode: Boolean,
    showTextBoxes: Boolean,
    selectedBlockIds: Set<String>,
    selectedLayerIds: Set<String>,
    matchingBlockIds: List<String>,
    highlightedFromExtract: Set<String>,
    drawColorArgb: Long,
    onTapPoint: (xPx: Float, yPx: Float) -> Unit,
    onMoveLayer: (layerId: String, dxPx: Float, dyPx: Float, pushUndo: Boolean) -> Unit,
    onEraseAt: (xPx: Float, yPx: Float) -> Unit,
    onFinishStroke: (List<StrokePoint>) -> Unit,
    onFinishRectTool: (left: Float, top: Float, right: Float, bottom: Float) -> Unit,
    onOpenAdjustSelectedLayer: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var boxSize by remember { mutableStateOf(IntSize.Zero) }
    var zoomScale by remember(page.id) { mutableFloatStateOf(1f) }
    var panOffset by remember(page.id) { mutableStateOf(Offset.Zero) }

    val draftStrokePoints = remember { mutableStateListOf<StrokePoint>() }
    var dragRectStart by remember { mutableStateOf<Offset?>(null) }
    var dragRectEnd by remember { mutableStateOf<Offset?>(null) }

    val imgW = (previewBitmap?.width ?: page.sourceWidthPx).coerceAtLeast(1).toFloat()
    val imgH = (previewBitmap?.height ?: page.sourceHeightPx).coerceAtLeast(1).toFloat()
    val srcScaleToPageX = page.sourceWidthPx.toFloat() / imgW
    val srcScaleToPageY = page.sourceHeightPx.toFloat() / imgH

    fun viewOffsetToSourcePx(viewPt: Offset): Offset {
        if (boxSize.width <= 0 || boxSize.height <= 0) return Offset.Zero
        val bw = boxSize.width.toFloat()
        val bh = boxSize.height.toFloat()
        val cx = bw * 0.5f
        val cy = bh * 0.5f
        // Undo graphicsLayer zoom + translation around center
        val unpannedX = ((viewPt.x - cx - panOffset.x) / zoomScale) + cx
        val unpannedY = ((viewPt.y - cy - panOffset.y) / zoomScale) + cy
        val fitScale = min(bw / imgW, bh / imgH)
        val drawnW = imgW * fitScale
        val drawnH = imgH * fitScale
        val leftOffset = (bw - drawnW) * 0.5f
        val topOffset = (bh - drawnH) * 0.5f
        val bmpX = ((unpannedX - leftOffset) / fitScale).coerceIn(0f, imgW)
        val bmpY = ((unpannedY - topOffset) / fitScale).coerceIn(0f, imgH)
        return Offset(bmpX * srcScaleToPageX, bmpY * srcScaleToPageY)
    }

    val isCropFreeIdentity = page.cropSpec.isIdentity

    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { boxSize = it }
            .pointerInput(
                page.id,
                activeTool,
                eraserMode,
                multiSelectMode,
                selectedLayerIds,
                boxSize,
                page.cropSpec
            ) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val downPos = down.position
                    val startImg = viewOffsetToSourcePx(downPos)
                    var totalTravel = 0f
                    var wasMultiTouch = false
                    var pushedMoveUndo = false

                    val rectTools = setOf(
                        ScreenshotToolbarTool.HIGHLIGHT,
                        ScreenshotToolbarTool.SHAPE,
                        ScreenshotToolbarTool.BLUR_REDACT,
                        ScreenshotToolbarTool.SPOTLIGHT
                    )
                    val isDrawingFreehand = !eraserMode && activeTool == ScreenshotToolbarTool.DRAW
                    val isDrawingRect = !eraserMode && (activeTool in rectTools || multiSelectMode)
                    val draggingLayerId = if (!eraserMode && !multiSelectMode &&
                        (activeTool == ScreenshotToolbarTool.SELECT || activeTool == ScreenshotToolbarTool.TEXT_BOXES)
                    ) {
                        findTopLayerAt(page.layers, startImg.x, startImg.y)?.takeIf { !it.isLocked }?.id
                    } else null

                    if (isDrawingFreehand) {
                        draftStrokePoints.clear()
                        draftStrokePoints.add(StrokePoint(startImg.x, startImg.y))
                    } else if (isDrawingRect) {
                        dragRectStart = startImg
                        dragRectEnd = startImg
                    }

                    var lastImg = startImg
                    do {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.count { it.pressed }
                        if (pressed >= 2) {
                            wasMultiTouch = true
                            draftStrokePoints.clear()
                            dragRectStart = null
                            dragRectEnd = null
                            val z = event.calculateZoom()
                            val pan = event.calculatePan()
                            val nextZoom = (zoomScale * z).coerceIn(1f, 5f)
                            zoomScale = if (nextZoom < 1.03f) 1f else nextZoom
                            if (zoomScale <= 1.03f) {
                                panOffset = Offset.Zero
                            } else {
                                val maxX = boxSize.width * (zoomScale - 1f) * 0.55f
                                val maxY = boxSize.height * (zoomScale - 1f) * 0.55f
                                panOffset = Offset(
                                    (panOffset.x + pan.x).coerceIn(-maxX, maxX),
                                    (panOffset.y + pan.y).coerceIn(-maxY, maxY)
                                )
                            }
                            event.changes.forEach { it.consume() }
                        } else if (!wasMultiTouch) {
                            val ch = event.changes.firstOrNull { it.pressed } ?: event.changes.firstOrNull()
                            if (ch != null && ch.positionChanged()) {
                                totalTravel += hypot(ch.position.x - downPos.x, ch.position.y - downPos.y)
                                val curImg = viewOffsetToSourcePx(ch.position)
                                when {
                                    eraserMode -> {
                                        onEraseAt(curImg.x, curImg.y)
                                        ch.consume()
                                    }
                                    isDrawingFreehand -> {
                                        draftStrokePoints.add(StrokePoint(curImg.x, curImg.y))
                                        ch.consume()
                                    }
                                    isDrawingRect -> {
                                        dragRectEnd = curImg
                                        ch.consume()
                                    }
                                    draggingLayerId != null -> {
                                        val dx = curImg.x - lastImg.x
                                        val dy = curImg.y - lastImg.y
                                        if (abs(dx) > 0.5f || abs(dy) > 0.5f) {
                                            onMoveLayer(draggingLayerId, dx, dy, !pushedMoveUndo)
                                            pushedMoveUndo = true
                                        }
                                        ch.consume()
                                    }
                                    zoomScale > 1.04f -> {
                                        val pan = event.calculatePan()
                                        val maxX = boxSize.width * (zoomScale - 1f) * 0.55f
                                        val maxY = boxSize.height * (zoomScale - 1f) * 0.55f
                                        panOffset = Offset(
                                            (panOffset.x + pan.x).coerceIn(-maxX, maxX),
                                            (panOffset.y + pan.y).coerceIn(-maxY, maxY)
                                        )
                                        ch.consume()
                                    }
                                }
                                lastImg = curImg
                            }
                        }
                    } while (event.changes.any { it.pressed })

                    if (!wasMultiTouch) {
                        when {
                            isDrawingFreehand && draftStrokePoints.size >= 2 -> {
                                onFinishStroke(draftStrokePoints.toList())
                            }
                            isDrawingRect && dragRectStart != null && dragRectEnd != null -> {
                                val s = dragRectStart!!
                                val e = dragRectEnd!!
                                if (hypot(e.x - s.x, e.y - s.y) >= 18f) {
                                    onFinishRectTool(s.x, s.y, e.x, e.y)
                                } else if (!multiSelectMode) {
                                    // Tap placement fallback: sensible default rectangle around tap
                                    val hw = (page.sourceWidthPx * 0.16f).coerceIn(60f, 180f)
                                    val hh = (page.sourceHeightPx * 0.04f).coerceIn(28f, 90f)
                                    onFinishRectTool(
                                        (s.x - hw).coerceAtLeast(0f),
                                        (s.y - hh).coerceAtLeast(0f),
                                        (s.x + hw).coerceAtMost(page.sourceWidthPx.toFloat()),
                                        (s.y + hh).coerceAtMost(page.sourceHeightPx.toFloat())
                                    )
                                }
                            }
                            totalTravel < 18f && !pushedMoveUndo -> {
                                if (eraserMode) {
                                    onEraseAt(startImg.x, startImg.y)
                                } else {
                                    onTapPoint(startImg.x, startImg.y)
                                }
                            }
                        }
                    }
                    draftStrokePoints.clear()
                    dragRectStart = null
                    dragRectEnd = null
                }
            }
            .testTag("screenshot_interactive_canvas")
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = zoomScale
                    scaleY = zoomScale
                    translationX = panOffset.x
                    translationY = panOffset.y
                }
        ) {
            if (previewBitmap != null && !previewBitmap.isRecycled) {
                Image(
                    bitmap = previewBitmap.asImageBitmap(),
                    contentDescription = page.sourceDisplayName.ifBlank { "Screenshot preview" },
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Overlay boxes & live draft geometry (shown cleanly when crop is uncropped/identity)
            if (isCropFreeIdentity && boxSize.width > 0 && boxSize.height > 0) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val bw = size.width
                    val bh = size.height
                    val fitScale = min(bw / page.sourceWidthPx.coerceAtLeast(1), bh / page.sourceHeightPx.coerceAtLeast(1))
                    val leftOff = (bw - page.sourceWidthPx * fitScale) * 0.5f
                    val topOff = (bh - page.sourceHeightPx * fitScale) * 0.5f

                    fun toViewRect(l: Float, t: Float, r: Float, b: Float): Rect = Rect(
                        left = leftOff + l * fitScale,
                        top = topOff + t * fitScale,
                        right = leftOff + r * fitScale,
                        bottom = topOff + b * fitScale
                    )

                    if (showTextBoxes) {
                        val matchSet = matchingBlockIds.toSet()
                        for (blk in page.detectedBlocks) {
                            if (blk.isDeleted) continue
                            val vr = toViewRect(blk.left, blk.top, blk.right, blk.bottom)
                            val isSelected = blk.id in selectedBlockIds
                            val isMatch = blk.id in matchSet
                            val isExtractHighlighted = blk.id in highlightedFromExtract
                            val strokeColor = when {
                                isExtractHighlighted -> Color(0xFF0EA5E9)
                                isMatch -> Color(0xFFF59E0B)
                                isSelected -> PaperlyAccentOrange
                                else -> PaperlyAccentOrange.copy(alpha = 0.65f)
                            }
                            if (isSelected || isMatch || isExtractHighlighted) {
                                drawRect(
                                    color = strokeColor.copy(alpha = 0.22f),
                                    topLeft = vr.topLeft,
                                    size = Size(vr.width, vr.height)
                                )
                            }
                            drawRect(
                                color = strokeColor,
                                topLeft = vr.topLeft,
                                size = Size(vr.width, vr.height),
                                style = Stroke(width = if (isSelected || isMatch || isExtractHighlighted) 2.5.dp.toPx() else 1.2.dp.toPx())
                            )
                        }
                    }

                    // Active layer selection outline
                    for (layer in page.layers) {
                        if (layer.id !in selectedLayerIds || !layer.isVisible) continue
                        val b = layerBounds(layer) ?: continue
                        val vr = toViewRect(b.left, b.top, b.right, b.bottom)
                        drawRect(
                            color = PaperlyAccentOrange,
                            topLeft = vr.topLeft,
                            size = Size(vr.width, vr.height),
                            style = Stroke(
                                width = 2.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f), 0f)
                            )
                        )
                    }

                    // In-progress freehand stroke preview
                    if (draftStrokePoints.size >= 2) {
                        val path = Path().apply {
                            val f = draftStrokePoints.first()
                            moveTo(leftOff + f.x * fitScale, topOff + f.y * fitScale)
                            for (i in 1 until draftStrokePoints.size) {
                                val pt = draftStrokePoints[i]
                                lineTo(leftOff + pt.x * fitScale, topOff + pt.y * fitScale)
                            }
                        }
                        drawPath(
                            path = path,
                            color = Color(drawColorArgb),
                            style = Stroke(width = 4.dp.toPx())
                        )
                    }

                    // In-progress rect/lasso preview
                    val ds = dragRectStart
                    val de = dragRectEnd
                    if (ds != null && de != null) {
                        val vr = toViewRect(min(ds.x, de.x), min(ds.y, de.y), max(ds.x, de.x), max(ds.y, de.y))
                        drawRect(
                            color = if (multiSelectMode) Color(0xFF0EA5E9).copy(alpha = 0.2f) else PaperlyAccentOrange.copy(alpha = 0.18f),
                            topLeft = vr.topLeft,
                            size = Size(vr.width, vr.height)
                        )
                        drawRect(
                            color = if (multiSelectMode) Color(0xFF0EA5E9) else PaperlyAccentOrange,
                            topLeft = vr.topLeft,
                            size = Size(vr.width, vr.height),
                            style = Stroke(width = 2.dp.toPx())
                        )
                    }
                }
            }
        }

        // Quick "Looks off? Adjust" floating shortcut when a ReplacedTextLayer is selected
        val selectedReplaced = page.layers
            .filterIsInstance<ReplacedTextLayer>()
            .firstOrNull { it.id in selectedLayerIds }
        if (selectedReplaced != null) {
            Surface(
                onClick = { onOpenAdjustSelectedLayer(selectedReplaced.id) },
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                shape = RoundedCornerShape(999.dp),
                shadowElevation = 6.dp,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(12.dp)
                    .testTag("screenshot_looks_off_adjust_pill")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Default.Tune, contentDescription = null, tint = PaperlyAccentOrange)
                    Text(
                        text = "Looks off? Adjust",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = PaperlyAccentOrange
                    )
                }
            }
        }

        if (zoomScale > 1.04f) {
            Surface(
                onClick = {
                    zoomScale = 1f
                    panOffset = Offset.Zero
                },
                color = Color.Black.copy(alpha = 0.68f),
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(12.dp)
            ) {
                Text(
                    text = "${(zoomScale * 100).toInt()}% • Reset",
                    color = Color.White,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }
    }
}

private fun findTopLayerAt(layers: List<ScreenshotLayer>, x: Float, y: Float): ScreenshotLayer? {
    val pad = 20f
    return layers.sortedByDescending { it.zIndex }.firstOrNull { l ->
        if (!l.isVisible) return@firstOrNull false
        val b = layerBounds(l) ?: return@firstOrNull false
        x in (b.left - pad)..(b.right + pad) && y in (b.top - pad)..(b.bottom + pad)
    }
}

private fun layerBounds(l: ScreenshotLayer): Rect? = when (l) {
    is ReplacedTextLayer -> Rect(l.xPx, l.yPx, l.xPx + l.widthPx, l.yPx + l.heightPx)
    is AddedTextLayer -> Rect(l.xPx, l.yPx, l.xPx + l.widthPx, l.yPx + l.heightPx)
    is ShapeLayer -> Rect(min(l.leftPx, l.rightPx), min(l.topPx, l.bottomPx), max(l.leftPx, l.rightPx), max(l.topPx, l.bottomPx))
    is NumberStepLayer -> Rect(l.centerXPx - l.radiusPx, l.centerYPx - l.radiusPx, l.centerXPx + l.radiusPx, l.centerYPx + l.radiusPx)
    is StickerLayer -> Rect(l.centerXPx - l.sizePx * 0.55f, l.centerYPx - l.sizePx * 0.55f, l.centerXPx + l.sizePx * 0.55f, l.centerYPx + l.sizePx * 0.55f)
    is HighlightLayer -> Rect(min(l.leftPx, l.rightPx), min(l.topPx, l.bottomPx), max(l.leftPx, l.rightPx), max(l.topPx, l.bottomPx))
    is BlurRedactLayer -> Rect(min(l.leftPx, l.rightPx), min(l.topPx, l.bottomPx), max(l.leftPx, l.rightPx), max(l.topPx, l.bottomPx))
    is SpotlightLayer -> Rect(min(l.leftPx, l.rightPx), min(l.topPx, l.bottomPx), max(l.leftPx, l.rightPx), max(l.topPx, l.bottomPx))
    is MagnifierLayer -> Rect(l.displayCenterXPx - l.radiusPx, l.displayCenterYPx - l.radiusPx, l.displayCenterXPx + l.radiusPx, l.displayCenterYPx + l.radiusPx)
    else -> null
}
