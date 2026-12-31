package com.example.ui.screens

import android.graphics.Bitmap
import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.stopScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.model.PdfAnnotation
import com.example.ui.theme.BurntOrange
import com.example.viewmodel.PdfFitCalculator
import com.example.viewmodel.PdfFitMode
import com.example.viewmodel.PdfPageGeometry
import com.example.viewmodel.PdfRectNorm
import com.example.viewmodel.PdfRenderedTile
import com.example.viewmodel.PdfUiState
import com.example.viewmodel.PdfWorkspaceViewModel
import com.example.viewmodel.PdfZoomMath
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt

private data class ScrollAnchorPoint(
    val pageIndex: Int,
    val itemTopPx: Float,
    val itemLeftPx: Float,
    val itemWidthPx: Float,
    val itemHeightPx: Float
)

@Composable
fun PdfZoomableScrollViewport(
    state: PdfUiState,
    pdfVm: PdfWorkspaceViewModel,
    zoomController: PdfViewerZoomController,
    listState: LazyListState,
    viewportWidthDp: Float,
    viewportHeightDp: Float,
    onToggleToolbar: () -> Unit,
    onLongPressPage: (Int) -> Unit
) {
    val density = LocalDensity.current
    val viewConfig = LocalViewConfiguration.current
    val scope = rememberCoroutineScope()

    val densityPx = density.density.coerceAtLeast(1f)
    val vpWPx = (viewportWidthDp * densityPx).coerceAtLeast(1f)
    val vpHPx = (viewportHeightDp * densityPx).coerceAtLeast(1f)
    val gutterDp = PdfFitCalculator.DEFAULT_GUTTER_DP
    val gutterPx = gutterDp * densityPx
    val itemSpacingPx = 12f * densityPx

    val restoredMode = if (state.restoredFitMode == PdfFitMode.CUSTOM) PdfFitMode.FIT_WIDTH else state.restoredFitMode
    val activePage = state.currentPage.coerceIn(0, (state.pageCount - 1).coerceAtLeast(0))
    val activeGeom = state.pageGeometries.getOrNull(activePage)
    val baseFitRel = remember(activeGeom, restoredMode, viewportWidthDp, viewportHeightDp) {
        PdfZoomMath.fitModeRelativeScale(
            geometry = activeGeom,
            fitMode = restoredMode,
            viewportWidthDp = viewportWidthDp,
            viewportHeightDp = viewportHeightDp
        )
    }
    val stateTargetRelScale = remember(state.fitMode, state.zoomScale, baseFitRel) {
        if (state.fitMode == PdfFitMode.CUSTOM) {
            state.zoomScale.coerceIn(PdfZoomMath.MIN_ZOOM_SCALE, PdfZoomMath.MAX_ZOOM_SCALE)
        } else {
            baseFitRel
        }
    }

    var layoutRelScale by remember { mutableFloatStateOf(stateTargetRelScale) }
    val panX = remember { Animatable(0f) }
    val visualScale = remember { Animatable(1f) }
    val visualTx = remember { Animatable(0f) }
    val visualTy = remember { Animatable(0f) }

    var isAnimatingZoom by remember { mutableStateOf(false) }
    var isPinching by remember { mutableStateOf(false) }
    var lastPinchEndMs by remember { mutableLongStateOf(-10_000L) }
    var flingStoppedAtMs by remember { mutableLongStateOf(-10_000L) }
    var activeAnimJob by remember { mutableStateOf<Job?>(null) }
    var activeFlingJob by remember { mutableStateOf<Job?>(null) }

    val maxPageFitWidthDp = remember(state.pageGeometries, state.pageCount, viewportWidthDp, viewportHeightDp) {
        if (state.pageCount <= 0) {
            (viewportWidthDp - 2f * gutterDp).coerceAtLeast(48f)
        } else {
            (0 until state.pageCount).maxOf { idx ->
                PdfFitCalculator.computeDisplaySizeDp(
                    geometry = state.pageGeometries.getOrNull(idx),
                    fitMode = PdfFitMode.FIT_WIDTH,
                    viewportWidthDp = viewportWidthDp,
                    viewportHeightDp = viewportHeightDp,
                    customZoomScale = 1f
                ).widthDp
            }
        }
    }

    val containerWidthDp = max(viewportWidthDp, maxPageFitWidthDp * layoutRelScale + 2f * gutterDp)
    val containerWidthPx = containerWidthDp * densityPx
    val maxPanXPx = (containerWidthPx - vpWPx).coerceAtLeast(0f)

    // Keep panX clamped cleanly when viewport resizes (e.g. portrait <-> landscape)
    LaunchedEffect(maxPanXPx) {
        if (!isAnimatingZoom && !isPinching) {
            val clamped = panX.value.coerceIn(0f, maxPanXPx)
            if (abs(clamped - panX.value) > 0.5f) {
                panX.snapTo(clamped)
            }
        }
    }

    // Prefetch text blocks for visible/current page
    LaunchedEffect(state.currentFile, activePage) {
        pdfVm.prefetchPageTextBlocks(activePage)
    }

    // Helper: measure current item layout rect in viewport coords for any offset
    fun findAnchorAtViewportY(tapY: Float, currentScale: Float, currentPanX: Float): ScrollAnchorPoint {
        val visible = listState.layoutInfo.visibleItemsInfo
        val chosen = visible.firstOrNull { info ->
            tapY >= info.offset && tapY <= info.offset + info.size
        } ?: visible.minByOrNull { info ->
            val mid = info.offset + info.size * 0.5f
            abs(mid - tapY)
        }
        val pageIdx = (chosen?.index ?: activePage).coerceIn(0, (state.pageCount - 1).coerceAtLeast(0))
        val itemTop = (chosen?.offset ?: 0).toFloat()
        val fitSize = PdfFitCalculator.computeDisplaySizeDp(
            geometry = state.pageGeometries.getOrNull(pageIdx),
            fitMode = PdfFitMode.FIT_WIDTH,
            viewportWidthDp = viewportWidthDp,
            viewportHeightDp = viewportHeightDp,
            customZoomScale = 1f
        )
        val itemW = fitSize.widthDp * densityPx * currentScale
        val itemH = fitSize.heightDp * densityPx * currentScale
        val curContainerW = max(vpWPx, maxPageFitWidthDp * densityPx * currentScale + 2f * gutterPx)
        val itemLeft = -currentPanX + (curContainerW - itemW) * 0.5f
        return ScrollAnchorPoint(
            pageIndex = pageIdx,
            itemTopPx = itemTop,
            itemLeftPx = itemLeft,
            itemWidthPx = itemW,
            itemHeightPx = itemH
        )
    }

    val verticalContentPaddingPx = 8f * densityPx

    fun computeTargetScrollPosition(anchorPageIndex: Int, idealItemTopPx: Float, targetRelScale: Float): Pair<Int, Int> {
        if (anchorPageIndex == 0) {
            return 0 to (verticalContentPaddingPx - idealItemTopPx).roundToInt().coerceAtLeast(0)
        }
        if (idealItemTopPx <= 0f) {
            return anchorPageIndex to (-idealItemTopPx).roundToInt().coerceAtLeast(0)
        }
        var p = anchorPageIndex - 1
        var rem = idealItemTopPx
        while (p >= 0 && rem > 0f) {
            val h = PdfFitCalculator.computeDisplaySizeDp(
                geometry = state.pageGeometries.getOrNull(p),
                fitMode = PdfFitMode.FIT_WIDTH,
                viewportWidthDp = viewportWidthDp,
                viewportHeightDp = viewportHeightDp,
                customZoomScale = 1f
            ).heightDp * densityPx * targetRelScale
            rem -= (h + itemSpacingPx)
            if (p == 0 || rem <= 0f) {
                val baseTop = if (p == 0) verticalContentPaddingPx else 0f
                return p to (baseTop - rem).roundToInt().coerceAtLeast(0)
            }
            p--
        }
        return 0 to 0
    }

    // Apply anchored 250ms EaseOut zoom transition (visual GPU transform -> atomic settle)
    fun launchAnchoredScrollZoom(
        targetRelScale: Float,
        targetFitMode: PdfFitMode,
        tapOffset: Offset,
        anchor: ScrollAnchorPoint
    ) {
        activeFlingJob?.cancel()
        activeAnimJob?.cancel()
        val oldVisualScale = visualScale.value
        val oldVisualTx = visualTx.value
        val oldVisualTy = visualTy.value

        // Map current visual item bounds (in case user double-tapped mid-animation)
        val effItemLeft = anchor.itemLeftPx * oldVisualScale + oldVisualTx
        val effItemTop = anchor.itemTopPx * oldVisualScale + oldVisualTy
        val effItemW = anchor.itemWidthPx * oldVisualScale
        val effItemH = anchor.itemHeightPx * oldVisualScale
        val effScale = layoutRelScale * oldVisualScale

        val tapNx = ((tapOffset.x - effItemLeft) / effItemW.coerceAtLeast(1f)).coerceIn(0f, 1f)
        val tapNy = ((tapOffset.y - effItemTop) / effItemH.coerceAtLeast(1f)).coerceIn(0f, 1f)

        val fitAnchorDp = PdfFitCalculator.computeDisplaySizeDp(
            geometry = state.pageGeometries.getOrNull(anchor.pageIndex),
            fitMode = PdfFitMode.FIT_WIDTH,
            viewportWidthDp = viewportWidthDp,
            viewportHeightDp = viewportHeightDp,
            customZoomScale = 1f
        )
        val newItemW = fitAnchorDp.widthDp * densityPx * targetRelScale
        val newItemH = fitAnchorDp.heightDp * densityPx * targetRelScale
        val newContainerW = max(vpWPx, maxPageFitWidthDp * densityPx * targetRelScale + 2f * gutterPx)
        val newMaxPanX = (newContainerW - vpWPx).coerceAtLeast(0f)

        val idealNewLeft = tapOffset.x - tapNx * newItemW
        val clampedNewLeft = if (newItemW <= vpWPx) {
            (vpWPx - newItemW) * 0.5f
        } else {
            idealNewLeft.coerceIn(vpWPx - newItemW, 0f)
        }
        val targetPanX = (-(clampedNewLeft - (newContainerW - newItemW) * 0.5f)).coerceIn(0f, newMaxPanX)

        var idealNewTop = tapOffset.y - tapNy * newItemH
        if (state.pageCount <= 1) {
            val minTop = vpHPx - verticalContentPaddingPx - newItemH
            idealNewTop = if (newItemH <= vpHPx - 2f * verticalContentPaddingPx) {
                verticalContentPaddingPx
            } else {
                idealNewTop.coerceIn(minTop, verticalContentPaddingPx)
            }
        } else if (anchor.pageIndex == 0 && idealNewTop > verticalContentPaddingPx) {
            idealNewTop = verticalContentPaddingPx
        } else if (anchor.pageIndex == (state.pageCount - 1) && idealNewTop + newItemH < vpHPx - verticalContentPaddingPx) {
            idealNewTop = (vpHPx - newItemH - verticalContentPaddingPx).coerceAtMost(verticalContentPaddingPx)
        }

        val ratio = (targetRelScale / layoutRelScale.coerceAtLeast(0.1f))
        val endVisualTx = clampedNewLeft - ratio * anchor.itemLeftPx
        val endVisualTy = idealNewTop - ratio * anchor.itemTopPx
        val (targetScrollIdx, targetScrollOff) = computeTargetScrollPosition(
            anchorPageIndex = anchor.pageIndex,
            idealItemTopPx = idealNewTop,
            targetRelScale = targetRelScale
        )

        activeAnimJob = scope.launch {
            isAnimatingZoom = true
            try {
                if (targetFitMode == PdfFitMode.CUSTOM) {
                    pdfVm.setZoom(targetRelScale)
                } else {
                    pdfVm.restorePreZoomFitMode()
                }
                val startRatio = effScale / layoutRelScale.coerceAtLeast(0.1f)
                if (abs(visualScale.value - startRatio) > 0.001f) {
                    visualScale.snapTo(startRatio)
                }
                val spec = tween<Float>(durationMillis = PdfZoomMath.DOUBLE_TAP_ANIM_MS, easing = EaseOut)
                coroutineScope {
                    launch { visualScale.animateTo(ratio, spec) }
                    launch { visualTx.animateTo(endVisualTx, spec) }
                    launch { visualTy.animateTo(endVisualTy, spec) }
                }
                // Commit new layout zoom and synced scroll offsets cleanly in the same frame
                layoutRelScale = targetRelScale
                panX.snapTo(targetPanX)
                listState.scrollToItem(targetScrollIdx, targetScrollOff)
                visualScale.snapTo(1f)
                visualTx.snapTo(0f)
                visualTy.snapTo(0f)
            } finally {
                isAnimatingZoom = false
            }
        }
    }

    // Respond to external toolbar/chip changes (Fit Width, Fit Page, or - / + buttons)
    LaunchedEffect(stateTargetRelScale, state.fitMode) {
        if (!isAnimatingZoom && !isPinching && activeAnimJob?.isActive != true &&
            abs(layoutRelScale - stateTargetRelScale) > 0.01f
        ) {
            val anchor = findAnchorAtViewportY(vpHPx * 0.5f, layoutRelScale, panX.value)
            launchAnchoredScrollZoom(
                targetRelScale = stateTargetRelScale,
                targetFitMode = state.fitMode,
                tapOffset = Offset(vpWPx * 0.5f, vpHPx * 0.5f),
                anchor = anchor
            )
        }
    }

    val liveFitMode by rememberUpdatedState(state.fitMode)
    val liveRestoredFit by rememberUpdatedState(restoredMode)
    val liveBaseFitRel by rememberUpdatedState(baseFitRel)

    val performStepZoom: (Boolean) -> Unit = { zoomIn ->
        val currentEff = layoutRelScale * visualScale.value
        val targetRel = if (zoomIn) {
            (currentEff + 0.35f).coerceIn(PdfZoomMath.MIN_ZOOM_SCALE, PdfZoomMath.MAX_ZOOM_SCALE)
        } else {
            val cand = currentEff - 0.35f
            if (cand <= liveBaseFitRel + 0.08f) liveBaseFitRel else cand.coerceAtLeast(PdfZoomMath.MIN_ZOOM_SCALE)
        }
        val targetMode = if (!zoomIn && abs(targetRel - liveBaseFitRel) < 0.02f) {
            liveRestoredFit
        } else {
            PdfFitMode.CUSTOM
        }
        val anchor = findAnchorAtViewportY(vpHPx * 0.5f, layoutRelScale, panX.value)
        launchAnchoredScrollZoom(
            targetRelScale = targetRel,
            targetFitMode = targetMode,
            tapOffset = Offset(vpWPx * 0.5f, vpHPx * 0.5f),
            anchor = anchor
        )
    }

    DisposableEffect(zoomController, performStepZoom) {
        zoomController.stepZoomHandler = performStepZoom
        onDispose {
            if (zoomController.stepZoomHandler === performStepZoom) {
                zoomController.stepZoomHandler = null
            }
        }
    }

    val isTransformBusy = isAnimatingZoom || isPinching || visualScale.value != 1f

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clipToBounds()
            .semantics {
                customActions = listOf(
                    CustomAccessibilityAction("Zoom in") {
                        performStepZoom(true)
                        true
                    },
                    CustomAccessibilityAction("Zoom out") {
                        performStepZoom(false)
                        true
                    }
                )
            }
            // Pass 1: Stop fling inertia immediately on tap
            .pointerInput(listState) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    val hFling = activeFlingJob?.isActive == true
                    val vFling = listState.isScrollInProgress
                    if (hFling || vFling) {
                        activeFlingJob?.cancel()
                        activeFlingJob = null
                        scope.launch { listState.stopScroll() }
                        flingStoppedAtMs = SystemClock.uptimeMillis()
                    }
                    do {
                        val ev = awaitPointerEvent(PointerEventPass.Initial)
                    } while (ev.changes.any { it.pressed })
                }
            }
            // Pass 2: Single tap (toolbars), Double tap (smart anchored zoom), Long press (select text)
            .pointerInput(state.currentFile, state.pageCount, viewportWidthDp, viewportHeightDp) {
                detectTapGestures(
                    onTap = {
                        val now = SystemClock.uptimeMillis()
                        if ((now - flingStoppedAtMs) > 450L &&
                            !isPinching &&
                            (now - lastPinchEndMs) > 280L
                        ) {
                            onToggleToolbar()
                        }
                    },
                    onDoubleTap = { tapOffset ->
                        val now = SystemClock.uptimeMillis()
                        if (isPinching || (now - lastPinchEndMs) < 240L) {
                            return@detectTapGestures
                        }
                        val layoutTapY = (tapOffset.y - visualTy.value) / visualScale.value.coerceAtLeast(0.1f)
                        val anchor = findAnchorAtViewportY(layoutTapY, layoutRelScale, panX.value)
                        scope.launch {
                            listState.stopScroll()
                            val effScale = layoutRelScale * visualScale.value
                            val zoomedNow = PdfZoomMath.isZoomedIn(liveFitMode, effScale, liveBaseFitRel)
                            val (targetScale, targetMode) = if (zoomedNow) {
                                liveBaseFitRel to liveRestoredFit
                            } else {
                                val blocks = pdfVm.getCachedTextBlocks(anchor.pageIndex)
                                    ?: pdfVm.getOrExtractPageTextBlocks(anchor.pageIndex)
                                val effLeft = anchor.itemLeftPx * visualScale.value + visualTx.value
                                val effTop = anchor.itemTopPx * visualScale.value + visualTy.value
                                val effW = anchor.itemWidthPx * visualScale.value
                                val effH = anchor.itemHeightPx * visualScale.value
                                val tapNx = ((tapOffset.x - effLeft) / effW.coerceAtLeast(1f)).coerceIn(0f, 1f)
                                val tapNy = ((tapOffset.y - effTop) / effH.coerceAtLeast(1f)).coerceIn(0f, 1f)
                                val (smart, _) = PdfZoomMath.computeSmartZoomInScale(
                                    blocks = blocks,
                                    tapNormX = tapNx,
                                    tapNormY = tapNy,
                                    currentRelativeScale = effScale
                                )
                                smart to PdfFitMode.CUSTOM
                            }
                            launchAnchoredScrollZoom(
                                targetRelScale = targetScale,
                                targetFitMode = targetMode,
                                tapOffset = tapOffset,
                                anchor = anchor
                            )
                        }
                    },
                    onLongPress = { offset ->
                        val anchor = findAnchorAtViewportY(offset.y, layoutRelScale, panX.value)
                        onLongPressPage(anchor.pageIndex)
                    }
                )
            }
            // Pass 3: Pinch-to-Zoom (with visual GPU transform -> commit on release) + 1-Finger Horizontal Pan & Fling
            .pointerInput(viewportWidthDp, viewportHeightDp, maxPanXPx) {
                val decaySpec = exponentialDecay<Float>(frictionMultiplier = 2.4f)
                awaitEachGesture {
                    val firstDown = awaitFirstDown(requireUnconsumed = false)
                    val velocityTracker = VelocityTracker()
                    var totalPan = Offset.Zero
                    var horizPanLocked = false
                    var didPinchInGesture = false
                    var pinchAnchor: ScrollAnchorPoint? = null
                    val slop = viewConfig.touchSlop

                    while (true) {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.isEmpty()) break

                        if (pressed.size >= 2) {
                            if (!didPinchInGesture) {
                                didPinchInGesture = true
                                isPinching = true
                                activeFlingJob?.cancel()
                                activeAnimJob?.cancel()
                                val centroid = event.calculateCentroid(useCurrent = true)
                                pinchAnchor = findAnchorAtViewportY(centroid.y, layoutRelScale, panX.value)
                            }
                            lastPinchEndMs = SystemClock.uptimeMillis()
                            val zoomChange = event.calculateZoom()
                            val panChange = event.calculatePan()
                            val centroid = event.calculateCentroid(useCurrent = true)
                            if (zoomChange != 1f || panChange != Offset.Zero) {
                                val oldVs = visualScale.value
                                val minRatio = PdfZoomMath.MIN_ZOOM_SCALE / layoutRelScale.coerceAtLeast(0.1f)
                                val maxRatio = PdfZoomMath.MAX_ZOOM_SCALE / layoutRelScale.coerceAtLeast(0.1f)
                                val newVs = (oldVs * zoomChange).coerceIn(minRatio, maxRatio)
                                val ratioDelta = newVs / oldVs.coerceAtLeast(0.01f)
                                val newTx = centroid.x - (centroid.x - (visualTx.value + panChange.x)) * ratioDelta
                                val newTy = centroid.y - (centroid.y - (visualTy.value + panChange.y)) * ratioDelta

                                val newAbsScale = (layoutRelScale * newVs).coerceIn(
                                    PdfZoomMath.MIN_ZOOM_SCALE,
                                    PdfZoomMath.MAX_ZOOM_SCALE
                                )
                                scope.launch {
                                    visualScale.snapTo(newVs)
                                    visualTx.snapTo(newTx)
                                    visualTy.snapTo(newTy)
                                }
                                pdfVm.setZoom(newAbsScale)
                            }
                            event.changes.forEach { it.consume() }
                        } else if (!didPinchInGesture && maxPanXPx > 0.5f) {
                            val change = pressed.first()
                            if (change.id == firstDown.id) {
                                val delta = change.positionChange()
                                totalPan += delta
                                if (!horizPanLocked && hypot(totalPan.x.toDouble(), totalPan.y.toDouble()) > slop) {
                                    if (abs(totalPan.x) > abs(totalPan.y) * 1.05f) {
                                        horizPanLocked = true
                                    } else {
                                        break
                                    }
                                }
                                if (horizPanLocked && delta.x != 0f) {
                                    velocityTracker.addPosition(change.uptimeMillis, change.position)
                                    val nextPanX = (panX.value - delta.x).coerceIn(0f, maxPanXPx)
                                    scope.launch { panX.snapTo(nextPanX) }
                                    change.consume()
                                }
                            }
                        }
                    }

                    if (didPinchInGesture) {
                        isPinching = false
                        lastPinchEndMs = SystemClock.uptimeMillis()
                        val anchor = pinchAnchor ?: findAnchorAtViewportY(vpHPx * 0.5f, layoutRelScale, panX.value)
                        val settledScale = (layoutRelScale * visualScale.value).coerceIn(
                            PdfZoomMath.MIN_ZOOM_SCALE,
                            PdfZoomMath.MAX_ZOOM_SCALE
                        )
                        val settledItemLeft = anchor.itemLeftPx * visualScale.value + visualTx.value
                        val settledItemTop = anchor.itemTopPx * visualScale.value + visualTy.value
                        val fitAnchor = PdfFitCalculator.computeDisplaySizeDp(
                            geometry = state.pageGeometries.getOrNull(anchor.pageIndex),
                            fitMode = PdfFitMode.FIT_WIDTH,
                            viewportWidthDp = viewportWidthDp,
                            viewportHeightDp = viewportHeightDp,
                            customZoomScale = 1f
                        )
                        val newItemW = fitAnchor.widthDp * densityPx * settledScale
                        val newItemH = fitAnchor.heightDp * densityPx * settledScale
                        val newContainerW = max(vpWPx, maxPageFitWidthDp * densityPx * settledScale + 2f * gutterPx)
                        val newMaxPan = (newContainerW - vpWPx).coerceAtLeast(0f)

                        val clampedLeft = if (newItemW <= vpWPx) {
                            (vpWPx - newItemW) * 0.5f
                        } else {
                            settledItemLeft.coerceIn(vpWPx - newItemW, 0f)
                        }
                        val nextPanX = (-(clampedLeft - (newContainerW - newItemW) * 0.5f)).coerceIn(0f, newMaxPan)
                        var targetTop = settledItemTop
                        if (anchor.pageIndex == 0 && targetTop > gutterPx) {
                            targetTop = if (newItemH > vpHPx) 0f else gutterPx
                        }
                        val (targetIdx, targetOff) = computeTargetScrollPosition(
                            anchorPageIndex = anchor.pageIndex,
                            idealItemTopPx = targetTop,
                            targetRelScale = settledScale
                        )
                        scope.launch {
                            layoutRelScale = settledScale
                            panX.snapTo(nextPanX)
                            listState.scrollToItem(targetIdx, targetOff)
                            visualScale.snapTo(1f)
                            visualTx.snapTo(0f)
                            visualTy.snapTo(0f)
                        }
                    } else if (horizPanLocked && maxPanXPx > 0.5f) {
                        val velX = velocityTracker.calculateVelocity().x
                        if (abs(velX) > 80f) {
                            activeFlingJob?.cancel()
                            activeFlingJob = scope.launch {
                                panX.updateBounds(lowerBound = 0f, upperBound = maxPanXPx)
                                panX.animateDecay(-velX, decaySpec)
                                panX.updateBounds(lowerBound = null, upperBound = null)
                            }
                        }
                    }
                }
            }
    ) {
        val visibleItemsSnapshot by remember {
            derivedStateOf { listState.layoutInfo.visibleItemsInfo.associateBy { it.index } }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    transformOrigin = TransformOrigin(0f, 0f)
                    scaleX = visualScale.value
                    scaleY = visualScale.value
                    translationX = visualTx.value - panX.value * visualScale.value
                    translationY = visualTy.value
                }
        ) {
            LazyColumn(
                state = listState,
                horizontalAlignment = Alignment.CenterHorizontally,
                contentPadding = PaddingValues(horizontal = gutterDp.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .wrapContentWidth(align = Alignment.Start, unbounded = true)
                    .width(containerWidthDp.dp)
                    .fillMaxHeight()
            ) {
                items(count = state.pageCount, key = { it }) { pageIdx ->
                    val geom = state.pageGeometries.getOrNull(pageIdx)
                    val displayFitWidth = PdfFitCalculator.computeDisplaySizeDp(
                        geometry = geom,
                        fitMode = PdfFitMode.FIT_WIDTH,
                        viewportWidthDp = viewportWidthDp,
                        viewportHeightDp = viewportHeightDp,
                        customZoomScale = 1f
                    )
                    val drawWDp = displayFitWidth.widthDp * layoutRelScale
                    val drawHDp = displayFitWidth.heightDp * layoutRelScale
                    val baseDisplayDp = PdfFitCalculator.computeDisplaySizeDp(
                        geometry = geom,
                        fitMode = restoredMode,
                        viewportWidthDp = viewportWidthDp,
                        viewportHeightDp = viewportHeightDp,
                        customZoomScale = 1f
                    )
                    val renderW = PdfFitCalculator.targetBitmapWidthPx(baseDisplayDp.widthDp, densityPx)
                    val fullZoomedWPx = (drawWDp * densityPx).roundToInt()

                    val itemInfo = visibleItemsSnapshot[pageIdx]
                    val visibleRegion = if (!isTransformBusy && layoutRelScale > 1.12f && itemInfo != null) {
                        val itemW = drawWDp * densityPx
                        val itemH = drawHDp * densityPx
                        val itemLeftPx = -panX.value + (containerWidthPx - itemW) * 0.5f
                        PdfZoomMath.computeVisibleNormalizedRect(
                            pageLeftPx = itemLeftPx,
                            pageTopPx = itemInfo.offset.toFloat(),
                            pageWidthPx = itemW,
                            pageHeightPx = itemH,
                            viewportWidthPx = vpWPx,
                            viewportHeightPx = vpHPx,
                            overscanNorm = 0.15f
                        )
                    } else null

                    PdfRenderedPageCard(
                        pageIndex = pageIdx,
                        pdfVm = pdfVm,
                        darkReadingMode = state.darkReadingMode,
                        pageWidthDp = drawWDp.dp,
                        pageHeightDp = drawHDp.dp,
                        targetRenderWidthPx = renderW,
                        fullZoomedWidthPx = fullZoomedWPx,
                        settledRelativeZoom = layoutRelScale,
                        isTransformActive = isTransformBusy,
                        visibleNormalizedRegion = visibleRegion,
                        annotations = state.annotations.filter { it.pageIndex == pageIdx }
                    )
                }
            }
        }
    }
}

@Composable
fun PdfRenderedPageCard(
    pageIndex: Int,
    pdfVm: PdfWorkspaceViewModel,
    darkReadingMode: Boolean,
    pageWidthDp: Dp,
    pageHeightDp: Dp,
    targetRenderWidthPx: Int = 1080,
    fullZoomedWidthPx: Int = targetRenderWidthPx,
    settledRelativeZoom: Float = 1f,
    isTransformActive: Boolean = false,
    visibleNormalizedRegion: PdfRectNorm? = null,
    annotations: List<PdfAnnotation> = emptyList()
) {
    val density = LocalDensity.current
    val docKey = pdfVm.currentDocumentKey()
    var displayedBmp by remember(docKey, pageIndex) {
        mutableStateOf(pdfVm.getBestCachedBitmap(pageIndex, targetRenderWidthPx, darkReadingMode))
    }
    var displayedDarkMode by remember(docKey, pageIndex) {
        mutableStateOf(darkReadingMode)
    }

    LaunchedEffect(docKey, pageIndex, darkReadingMode, targetRenderWidthPx) {
        val cached = pdfVm.getBestCachedBitmap(pageIndex, targetRenderWidthPx, darkReadingMode)
        if (cached != null && !cached.isRecycled) {
            val current = displayedBmp
            if (current == null || current.isRecycled ||
                displayedDarkMode != darkReadingMode ||
                abs(cached.width - targetRenderWidthPx) <= abs(current.width - targetRenderWidthPx)
            ) {
                displayedBmp = cached
                displayedDarkMode = darkReadingMode
            }
            if (abs(cached.width - targetRenderWidthPx) <= 16) {
                return@LaunchedEffect
            }
        }

        val current = displayedBmp
        val hasVisibleSameMode = current != null && !current.isRecycled && displayedDarkMode == darkReadingMode
        if (hasVisibleSameMode) {
            delay(110L)
        }

        val rendered = pdfVm.getOrRenderPage(pageIndex, targetRenderWidthPx, darkReadingMode)
        if (rendered != null && !rendered.isRecycled) {
            displayedBmp = rendered
            displayedDarkMode = darkReadingMode
        }
    }

    // Tile overlay state with safe retain/release reference counting
    var activeTile by remember(docKey, pageIndex) { mutableStateOf<PdfRenderedTile?>(null) }

    DisposableEffect(activeTile?.bitmap) {
        val bmp = activeTile?.bitmap
        if (bmp != null && !bmp.isRecycled) {
            pdfVm.retainTileBitmap(bmp)
        }
        onDispose {
            if (bmp != null) {
                pdfVm.releaseTileBitmap(bmp)
            }
        }
    }

    val tileRegionKey = if (!isTransformActive && settledRelativeZoom > 1.12f && visibleNormalizedRegion != null) {
        "${(visibleNormalizedRegion.left * 100f).roundToInt()}_${(visibleNormalizedRegion.top * 100f).roundToInt()}_" +
            "${(visibleNormalizedRegion.right * 100f).roundToInt()}_${(visibleNormalizedRegion.bottom * 100f).roundToInt()}"
    } else null

    LaunchedEffect(docKey, pageIndex, darkReadingMode, fullZoomedWidthPx, tileRegionKey) {
        if (isTransformActive || settledRelativeZoom <= 1.12f || visibleNormalizedRegion == null) {
            if (!isTransformActive && settledRelativeZoom <= 1.08f) {
                activeTile = null
            }
            return@LaunchedEffect
        }
        delay(55L)
        val tile = pdfVm.getOrRenderRegionTile(
            pageIndex = pageIndex,
            fullPageWidthPx = fullZoomedWidthPx,
            region = visibleNormalizedRegion,
            darkMode = darkReadingMode
        )
        if (tile != null && !tile.bitmap.isRecycled) {
            activeTile = tile
        }
    }

    val paperBg = if (darkReadingMode) Color(0xFF1A1E28) else Color(0xFFFDFCFB)
    val bmp = displayedBmp?.takeIf { !it.isRecycled }
    val tileOverlay = activeTile?.takeIf { !it.bitmap.isRecycled && it.darkMode == darkReadingMode }

    Card(
        shape = RoundedCornerShape(8.dp),
        colors = CardDefaults.cardColors(containerColor = paperBg),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        modifier = Modifier.size(width = pageWidthDp, height = pageHeightDp)
    ) {
        if (bmp != null) {
            Box(modifier = Modifier.fillMaxSize().clipToBounds()) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = "PDF Page ${pageIndex + 1}",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.FillBounds
                )
                if (tileOverlay != null) {
                    val reg = tileOverlay.region
                    val pageWPx = with(density) { pageWidthDp.toPx() }
                    val pageHPx = with(density) { pageHeightDp.toPx() }
                    val tileX = (reg.left * pageWPx).roundToInt()
                    val tileY = (reg.top * pageHPx).roundToInt()
                    val tileRight = (reg.right * pageWPx).roundToInt()
                    val tileBottom = (reg.bottom * pageHPx).roundToInt()
                    val tileW = with(density) { (tileRight - tileX).coerceAtLeast(1).toDp() }
                    val tileH = with(density) { (tileBottom - tileY).coerceAtLeast(1).toDp() }
                    Image(
                        bitmap = tileOverlay.bitmap.asImageBitmap(),
                        contentDescription = null,
                        modifier = Modifier
                            .offset { IntOffset(tileX, tileY) }
                            .size(width = tileW, height = tileH),
                        contentScale = ContentScale.FillBounds
                    )
                }
                if (annotations.isNotEmpty()) {
                    PdfAnnotationOverlayCanvas(annotations = annotations)
                }
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(paperBg),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(28.dp),
                    strokeWidth = 2.5.dp,
                    color = BurntOrange
                )
            }
        }
    }
}
