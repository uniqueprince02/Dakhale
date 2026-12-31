package com.example.ui.screens

import android.graphics.Bitmap
import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.VectorConverter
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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.model.PdfAnnotation
import com.example.ui.theme.BurntOrange
import com.example.viewmodel.PdfAnchoredZoomResult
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

@Stable
class PdfViewerZoomController {
    var stepZoomHandler: ((zoomIn: Boolean) -> Unit)? = null

    fun zoomIn() {
        stepZoomHandler?.invoke(true)
    }

    fun zoomOut() {
        stepZoomHandler?.invoke(false)
    }
}

@Composable
fun rememberPdfViewerZoomController(): PdfViewerZoomController = remember { PdfViewerZoomController() }

/**
 * Unified 60fps zoom, anchored double-tap, pinch, pan & fling viewport for:
 * - Horizontal Pager mode (1 page per swipe)
 * - Single Page mode (1 page + prev/next controls)
 */
@Composable
fun PdfZoomableSingleOrPagerViewport(
    state: PdfUiState,
    pdfVm: PdfWorkspaceViewModel,
    zoomController: PdfViewerZoomController,
    pagerState: PagerState,
    viewportWidthDp: Float,
    viewportHeightDp: Float,
    viewerToolbarVisible: Boolean,
    isHorizontalMode: Boolean,
    onToggleToolbar: () -> Unit,
    onLongPressPage: (Int) -> Unit
) {
    val density = LocalDensity.current
    val viewConfig = LocalViewConfiguration.current
    val scope = rememberCoroutineScope()

    val densityPx = density.density.coerceAtLeast(1f)
    val vpWPx = (viewportWidthDp * densityPx).coerceAtLeast(1f)
    val footerReservedDp = if (!isHorizontalMode && viewerToolbarVisible) 58f else 0f
    val effectiveVpHDp = (viewportHeightDp - footerReservedDp).coerceAtLeast(120f)
    val vpHPx = (effectiveVpHDp * densityPx).coerceAtLeast(1f)

    // Current active page geometry
    val activePage = state.currentPage.coerceIn(0, (state.pageCount - 1).coerceAtLeast(0))
    val activeGeom = state.pageGeometries.getOrNull(activePage)
    val fitWidthDp = remember(activeGeom, viewportWidthDp, effectiveVpHDp) {
        PdfFitCalculator.computeDisplaySizeDp(
            geometry = activeGeom,
            fitMode = PdfFitMode.FIT_WIDTH,
            viewportWidthDp = viewportWidthDp,
            viewportHeightDp = effectiveVpHDp,
            customZoomScale = 1f
        )
    }
    val fitWidthPx = (fitWidthDp.widthDp * densityPx).coerceAtLeast(1f)
    val fitHeightPx = (fitWidthDp.heightDp * densityPx).coerceAtLeast(1f)

    val restoredMode = if (state.restoredFitMode == PdfFitMode.CUSTOM) PdfFitMode.FIT_WIDTH else state.restoredFitMode
    val baseFitRel = remember(activeGeom, restoredMode, viewportWidthDp, effectiveVpHDp) {
        PdfZoomMath.fitModeRelativeScale(
            geometry = activeGeom,
            fitMode = restoredMode,
            viewportWidthDp = viewportWidthDp,
            viewportHeightDp = effectiveVpHDp
        )
    }

    val targetScaleForState = remember(state.fitMode, state.zoomScale, baseFitRel) {
        if (state.fitMode == PdfFitMode.CUSTOM) {
            state.zoomScale.coerceIn(PdfZoomMath.MIN_ZOOM_SCALE, PdfZoomMath.MAX_ZOOM_SCALE)
        } else {
            baseFitRel
        }
    }

    val animRelScale = remember(activePage, isHorizontalMode) { Animatable(targetScaleForState) }
    val animOriginX = remember(activePage, isHorizontalMode) {
        val w = fitWidthPx * targetScaleForState
        Animatable(((vpWPx - w) / 2f).let { if (w > vpWPx) 0f else it })
    }
    val animOriginY = remember(activePage, isHorizontalMode) {
        val h = fitHeightPx * targetScaleForState
        Animatable(((vpHPx - h) / 2f).let { if (h > vpHPx) 0f else it })
    }

    var isAnimatingZoom by remember { mutableStateOf(false) }
    var isPinching by remember { mutableStateOf(false) }
    var lastPinchEndMs by remember { mutableLongStateOf(-10_000L) }
    var flingStoppedAtMs by remember { mutableLongStateOf(-10_000L) }
    var activeAnimJob by remember { mutableStateOf<Job?>(null) }
    var activeFlingJob by remember { mutableStateOf<Job?>(null) }

    // Prefetch page text blocks for instant smart double-tap hit-testing
    LaunchedEffect(state.currentFile, activePage) {
        pdfVm.prefetchPageTextBlocks(activePage)
    }

    // Sync when user explicitly selects Fit Width / Fit Page / Zoom +/- externally (outside our own anim)
    LaunchedEffect(state.fitMode, state.zoomScale, viewportWidthDp, effectiveVpHDp, activePage) {
        if (!isAnimatingZoom && !isPinching && activeAnimJob?.isActive != true) {
            val w = fitWidthPx * targetScaleForState
            val h = fitHeightPx * targetScaleForState
            val origin = PdfZoomMath.clampPageOrigin(
                idealLeftPx = if (abs(animRelScale.value - targetScaleForState) < 0.01f) animOriginX.value else (vpWPx - w) / 2f,
                idealTopPx = if (abs(animRelScale.value - targetScaleForState) < 0.01f) animOriginY.value else (vpHPx - h) / 2f,
                pageWidthPx = w,
                pageHeightPx = h,
                viewportWidthPx = vpWPx,
                viewportHeightPx = vpHPx
            )
            animRelScale.snapTo(targetScaleForState)
            animOriginX.snapTo(origin.leftPx)
            animOriginY.snapTo(origin.topPx)
        }
    }

    val liveRelScale by rememberUpdatedState(animRelScale.value)
    val liveFitMode by rememberUpdatedState(state.fitMode)
    val liveRestoredFit by rememberUpdatedState(restoredMode)
    val liveBaseFitRel by rememberUpdatedState(baseFitRel)
    val isCurrentlyZoomed = PdfZoomMath.isZoomedIn(
        fitMode = state.fitMode,
        currentRelativeScale = animRelScale.value,
        baseFitRelativeScale = baseFitRel
    )

    val runAnimatedTransition: (PdfAnchoredZoomResult) -> Unit = { result ->
        activeFlingJob?.cancel()
        activeAnimJob?.cancel()
        activeAnimJob = scope.launch {
            isAnimatingZoom = true
            try {
                if (result.targetFitMode == PdfFitMode.CUSTOM) {
                    pdfVm.setZoom(result.targetRelativeScale)
                } else {
                    pdfVm.restorePreZoomFitMode()
                }
                val spec = tween<Float>(durationMillis = PdfZoomMath.DOUBLE_TAP_ANIM_MS, easing = EaseOut)
                coroutineScope {
                    launch { animRelScale.animateTo(result.targetRelativeScale, spec) }
                    launch { animOriginX.animateTo(result.pageLeftPx, spec) }
                    launch { animOriginY.animateTo(result.pageTopPx, spec) }
                }
            } finally {
                isAnimatingZoom = false
            }
        }
    }

    val performAnchoredDoubleTap: (Offset) -> Unit = { tapOffset ->
        val snapScale = animRelScale.value
        val snapLeft = animOriginX.value
        val snapTop = animOriginY.value
        val alreadyZoomed = PdfZoomMath.isZoomedIn(liveFitMode, snapScale, liveBaseFitRel)
        scope.launch {
            val blocks = if (alreadyZoomed) {
                emptyList()
            } else {
                pdfVm.getCachedTextBlocks(activePage) ?: pdfVm.getOrExtractPageTextBlocks(activePage)
            }
            val transition = PdfZoomMath.computeDoubleTapTransition(
                geometry = activeGeom,
                blocks = blocks,
                currentFitMode = liveFitMode,
                restoredFitMode = liveRestoredFit,
                currentRelativeScale = snapScale,
                currentPageLeftPx = snapLeft,
                currentPageTopPx = snapTop,
                viewportWidthDp = viewportWidthDp,
                viewportHeightDp = effectiveVpHDp,
                density = densityPx,
                tapX = tapOffset.x,
                tapY = tapOffset.y
            )
            runAnimatedTransition(transition)
        }
    }

    val performStepZoom: (Boolean) -> Unit = { zoomIn ->
        val cur = liveRelScale
        val targetRel = if (zoomIn) {
            (cur + 0.35f).coerceIn(PdfZoomMath.MIN_ZOOM_SCALE, PdfZoomMath.MAX_ZOOM_SCALE)
        } else {
            val candidate = cur - 0.35f
            if (candidate <= liveBaseFitRel + 0.08f) liveBaseFitRel else candidate.coerceAtLeast(PdfZoomMath.MIN_ZOOM_SCALE)
        }
        val targetMode = if (!zoomIn && abs(targetRel - liveBaseFitRel) < 0.02f) {
            liveRestoredFit
        } else {
            PdfFitMode.CUSTOM
        }
        val newW = fitWidthPx * targetRel
        val newH = fitHeightPx * targetRel
        val origin = PdfZoomMath.computeAnchoredOrigin(
            oldLeftPx = animOriginX.value,
            oldTopPx = animOriginY.value,
            oldWidthPx = fitWidthPx * cur,
            oldHeightPx = fitHeightPx * cur,
            tapX = vpWPx * 0.5f,
            tapY = vpHPx * 0.5f,
            newWidthPx = newW,
            newHeightPx = newH,
            viewportWidthPx = vpWPx,
            viewportHeightPx = vpHPx
        )
        runAnimatedTransition(
            PdfAnchoredZoomResult(
                targetRelativeScale = targetRel,
                targetFitMode = targetMode,
                pageLeftPx = origin.leftPx,
                pageTopPx = origin.topPx,
                pageWidthPx = newW,
                pageHeightPx = newH
            )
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

    Column(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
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
                // Pass 1: Detect down to stop any active inertia fling immediately
                .pointerInput(activePage, isHorizontalMode) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        val flingWasActive = activeFlingJob?.isActive == true
                        if (flingWasActive) {
                            activeFlingJob?.cancel()
                            activeFlingJob = null
                            flingStoppedAtMs = SystemClock.uptimeMillis()
                        }
                        do {
                            val ev = awaitPointerEvent(PointerEventPass.Initial)
                        } while (ev.changes.any { it.pressed })
                    }
                }
                // Pass 2: Tap (toolbar toggle), Double-Tap (anchored smart zoom), Long-Press (text selection)
                .pointerInput(activePage, isHorizontalMode, viewportWidthDp, effectiveVpHDp) {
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
                            performAnchoredDoubleTap(tapOffset)
                        },
                        onLongPress = {
                            onLongPressPage(activePage)
                        }
                    )
                }
                // Pass 3: Pinch-to-Zoom (2..4x) + 1-Finger Pan & Inertia Fling
                .pointerInput(activePage, isHorizontalMode, viewportWidthDp, effectiveVpHDp, baseFitRel) {
                    val decaySpec = exponentialDecay<Float>(frictionMultiplier = 2.4f)
                    awaitEachGesture {
                        val firstDown = awaitFirstDown(requireUnconsumed = false)
                        val velocityTracker = VelocityTracker()
                        var totalPan = Offset.Zero
                        var panSlopCrossed = false
                        var didPinchInGesture = false
                        val slop = viewConfig.touchSlop

                        while (true) {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.filter { it.pressed }
                            if (pressed.isEmpty()) break

                            if (pressed.size >= 2) {
                                didPinchInGesture = true
                                isPinching = true
                                lastPinchEndMs = SystemClock.uptimeMillis()
                                activeFlingJob?.cancel()
                                activeAnimJob?.cancel()

                                val zoomChange = event.calculateZoom()
                                val panChange = event.calculatePan()
                                val centroid = event.calculateCentroid(useCurrent = true)
                                if (zoomChange != 1f || panChange != Offset.Zero) {
                                    val oldScale = animRelScale.value
                                    val newScale = (oldScale * zoomChange).coerceIn(
                                        PdfZoomMath.MIN_ZOOM_SCALE,
                                        PdfZoomMath.MAX_ZOOM_SCALE
                                    )
                                    val oldW = fitWidthPx * oldScale
                                    val oldH = fitHeightPx * oldScale
                                    val newW = fitWidthPx * newScale
                                    val newH = fitHeightPx * newScale

                                    val anchored = PdfZoomMath.computeAnchoredOrigin(
                                        oldLeftPx = animOriginX.value + panChange.x,
                                        oldTopPx = animOriginY.value + panChange.y,
                                        oldWidthPx = oldW,
                                        oldHeightPx = oldH,
                                        tapX = centroid.x,
                                        tapY = centroid.y,
                                        newWidthPx = newW,
                                        newHeightPx = newH,
                                        viewportWidthPx = vpWPx,
                                        viewportHeightPx = vpHPx
                                    )
                                    scope.launch {
                                        animRelScale.snapTo(newScale)
                                        animOriginX.snapTo(anchored.leftPx)
                                        animOriginY.snapTo(anchored.topPx)
                                    }
                                    pdfVm.setZoom(newScale)
                                }
                                event.changes.forEach { it.consume() }
                            } else if (!didPinchInGesture) {
                                val change = pressed.first()
                                if (change.id == firstDown.id) {
                                    val curW = fitWidthPx * animRelScale.value
                                    val curH = fitHeightPx * animRelScale.value
                                    val canPanX = curW > vpWPx + 1f
                                    val canPanY = curH > vpHPx + 1f
                                    val zoomed = PdfZoomMath.isZoomedIn(liveFitMode, animRelScale.value, baseFitRel)

                                    if (canPanX || (canPanY && (!isHorizontalMode || zoomed || abs(totalPan.y) > abs(totalPan.x)))) {
                                        val delta = change.positionChange()
                                        totalPan += delta
                                        if (!panSlopCrossed && hypot(totalPan.x, totalPan.y) > slop) {
                                            // Yield purely horizontal drags to HorizontalPager when not zoomed
                                            val purelyHorizForPager = isHorizontalMode && !zoomed && !canPanX &&
                                                abs(totalPan.x) > abs(totalPan.y) * 1.15f
                                            if (purelyHorizForPager) {
                                                break
                                            }
                                            panSlopCrossed = true
                                        }
                                        if (panSlopCrossed && delta != Offset.Zero) {
                                            velocityTracker.addPosition(change.uptimeMillis, change.position)
                                            val clamped = PdfZoomMath.clampPageOrigin(
                                                idealLeftPx = animOriginX.value + if (canPanX) delta.x else 0f,
                                                idealTopPx = animOriginY.value + if (canPanY) delta.y else 0f,
                                                pageWidthPx = curW,
                                                pageHeightPx = curH,
                                                viewportWidthPx = vpWPx,
                                                viewportHeightPx = vpHPx
                                            )
                                            scope.launch {
                                                animOriginX.snapTo(clamped.leftPx)
                                                animOriginY.snapTo(clamped.topPx)
                                            }
                                            change.consume()
                                        }
                                    }
                                }
                            }
                        }

                        if (didPinchInGesture) {
                            isPinching = false
                            lastPinchEndMs = SystemClock.uptimeMillis()
                        } else if (panSlopCrossed) {
                            val vel = velocityTracker.calculateVelocity()
                            val curW = fitWidthPx * animRelScale.value
                            val curH = fitHeightPx * animRelScale.value
                            val minX = if (curW > vpWPx) vpWPx - curW else (vpWPx - curW) / 2f
                            val maxX = if (curW > vpWPx) 0f else minX
                            val minY = if (curH > vpHPx) vpHPx - curH else (vpHPx - curH) / 2f
                            val maxY = if (curH > vpHPx) 0f else minY

                            activeFlingJob?.cancel()
                            activeFlingJob = scope.launch {
                                coroutineScope {
                                    if (curW > vpWPx && abs(vel.x) > 80f) {
                                        launch {
                                            animOriginX.updateBounds(lowerBound = minX, upperBound = maxX)
                                            animOriginX.animateDecay(vel.x, decaySpec)
                                            animOriginX.updateBounds(lowerBound = null, upperBound = null)
                                        }
                                    }
                                    if (curH > vpHPx && abs(vel.y) > 80f) {
                                        launch {
                                            animOriginY.updateBounds(lowerBound = minY, upperBound = maxY)
                                            animOriginY.animateDecay(vel.y, decaySpec)
                                            animOriginY.updateBounds(lowerBound = null, upperBound = null)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
        ) {
            val isTransformBusy = isAnimatingZoom || isPinching

            if (isHorizontalMode) {
                HorizontalPager(
                    state = pagerState,
                    userScrollEnabled = !isCurrentlyZoomed && !isPinching,
                    modifier = Modifier.fillMaxSize()
                ) { pageIdx ->
                    val pageGeom = state.pageGeometries.getOrNull(pageIdx)
                    val pageFitWidthDp = PdfFitCalculator.computeDisplaySizeDp(
                        geometry = pageGeom,
                        fitMode = PdfFitMode.FIT_WIDTH,
                        viewportWidthDp = viewportWidthDp,
                        viewportHeightDp = effectiveVpHDp,
                        customZoomScale = 1f
                    )
                    val baseDisplayDp = PdfFitCalculator.computeDisplaySizeDp(
                        geometry = pageGeom,
                        fitMode = restoredMode,
                        viewportWidthDp = viewportWidthDp,
                        viewportHeightDp = effectiveVpHDp,
                        customZoomScale = 1f
                    )

                    val isActive = pageIdx == activePage
                    val drawScale = if (isActive) animRelScale.value else baseDisplayDp.relativeToFitWidth
                    val drawW = pageFitWidthDp.widthDp.dp
                    val drawH = pageFitWidthDp.heightDp.dp
                    val drawLeftPx = if (isActive) {
                        animOriginX.value
                    } else {
                        ((vpWPx - baseDisplayDp.widthDp * densityPx) / 2f)
                    }
                    val drawTopPx = if (isActive) {
                        animOriginY.value
                    } else {
                        ((vpHPx - baseDisplayDp.heightDp * densityPx) / 2f)
                    }

                    val baseRenderW = PdfFitCalculator.targetBitmapWidthPx(baseDisplayDp.widthDp, densityPx)
                    val fullZoomedWPx = (pageFitWidthDp.widthDp * drawScale * densityPx).roundToInt()

                    Box(modifier = Modifier.fillMaxSize()) {
                        Box(
                            modifier = Modifier
                                .graphicsLayer {
                                    transformOrigin = TransformOrigin(0f, 0f)
                                    scaleX = drawScale
                                    scaleY = drawScale
                                    translationX = drawLeftPx
                                    translationY = drawTopPx
                                }
                        ) {
                            PdfRenderedPageCard(
                                pageIndex = pageIdx,
                                pdfVm = pdfVm,
                                darkReadingMode = state.darkReadingMode,
                                pageWidthDp = drawW,
                                pageHeightDp = drawH,
                                targetRenderWidthPx = baseRenderW,
                                fullZoomedWidthPx = fullZoomedWPx,
                                settledRelativeZoom = drawScale,
                                isTransformActive = isTransformBusy || !isActive,
                                visibleNormalizedRegion = if (isActive && drawScale > 1.12f) {
                                    PdfZoomMath.computeVisibleNormalizedRect(
                                        pageLeftPx = drawLeftPx,
                                        pageTopPx = drawTopPx,
                                        pageWidthPx = pageFitWidthDp.widthDp * densityPx * drawScale,
                                        pageHeightPx = pageFitWidthDp.heightDp * densityPx * drawScale,
                                        viewportWidthPx = vpWPx,
                                        viewportHeightPx = vpHPx,
                                        overscanNorm = 0.15f
                                    )
                                } else null,
                                annotations = state.annotations.filter { it.pageIndex == pageIdx }
                            )
                        }
                    }
                }
            } else {
                // Single Page mode
                val baseRenderW = PdfFitCalculator.targetBitmapWidthPx(fitWidthDp.widthDp, densityPx)
                val drawScale = animRelScale.value
                val drawLeftPx = animOriginX.value
                val drawTopPx = animOriginY.value
                val fullZoomedWPx = (fitWidthPx * drawScale).roundToInt()

                Box(modifier = Modifier.fillMaxSize()) {
                    Box(
                        modifier = Modifier
                            .graphicsLayer {
                                transformOrigin = TransformOrigin(0f, 0f)
                                scaleX = drawScale
                                scaleY = drawScale
                                translationX = drawLeftPx
                                translationY = drawTopPx
                            }
                    ) {
                        PdfRenderedPageCard(
                            pageIndex = activePage,
                            pdfVm = pdfVm,
                            darkReadingMode = state.darkReadingMode,
                            pageWidthDp = fitWidthDp.widthDp.dp,
                            pageHeightDp = fitWidthDp.heightDp.dp,
                            targetRenderWidthPx = baseRenderW,
                            fullZoomedWidthPx = fullZoomedWPx,
                            settledRelativeZoom = drawScale,
                            isTransformActive = isTransformBusy,
                            visibleNormalizedRegion = if (drawScale > 1.12f) {
                                PdfZoomMath.computeVisibleNormalizedRect(
                                    pageLeftPx = drawLeftPx,
                                    pageTopPx = drawTopPx,
                                    pageWidthPx = fitWidthPx * drawScale,
                                    pageHeightPx = fitHeightPx * drawScale,
                                    viewportWidthPx = vpWPx,
                                    viewportHeightPx = vpHPx,
                                    overscanNorm = 0.15f
                                )
                            } else null,
                            annotations = state.annotations.filter { it.pageIndex == activePage }
                        )
                    }
                }
            }
        }

        // Single-page Prev / Next footer (shown when toolbars are visible in Single mode)
        AnimatedVisibility(visible = !isHorizontalMode && viewerToolbarVisible) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = { pdfVm.setCurrentPage(activePage - 1) },
                    enabled = activePage > 0,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Previous page")
                }
                Spacer(Modifier.width(16.dp))
                Text("Page ${activePage + 1} of ${state.pageCount}", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.width(16.dp))
                OutlinedButton(
                    onClick = { pdfVm.setCurrentPage(activePage + 1) },
                    enabled = activePage < state.pageCount - 1,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Next page")
                }
            }
        }
    }
}
