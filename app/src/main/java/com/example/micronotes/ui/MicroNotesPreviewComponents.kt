package com.example.micronotes.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.GridOn
import androidx.compose.material.icons.outlined.OpenInFull
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Straighten
import androidx.compose.material.icons.outlined.ZoomOutMap
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.micronotes.model.LegibilityLevel
import com.example.micronotes.model.MicroStats
import com.example.micronotes.viewmodel.MicroNotesUiState
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MicroNotesLivePreviewCard(
    state: MicroNotesUiState,
    onSelectSheet: (Int, Boolean) -> Unit,
    onSelectSide: (Boolean) -> Unit,
    onToggleRuler: () -> Unit,
    onToggleGuides: () -> Unit,
    onToggleActualSize: () -> Unit,
    onOpenFullscreen: () -> Unit = {},
    onHighResNeeded: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    val sheet = state.sheets.getOrNull(state.selectedSheetIndex)
    val side = if (state.showBackSide && sheet?.back != null) sheet.back else sheet?.front
    val hasBack = sheet?.back != null
    val aspect = remember(side) {
        if (side != null && side.sheetHeightPt > 0f) {
            (side.sheetWidthPt / side.sheetHeightPt).coerceIn(0.55f, 1.85f)
        } else 1.41f
    }

    var zoomScale by remember(state.selectedSheetIndex, state.showBackSide) { mutableFloatStateOf(1f) }
    var panX by remember(state.selectedSheetIndex, state.showBackSide) { mutableFloatStateOf(0f) }
    var panY by remember(state.selectedSheetIndex, state.showBackSide) { mutableFloatStateOf(0f) }
    var previewBoxSize by remember { mutableStateOf(IntSize.Zero) }

    LaunchedEffect(zoomScale) {
        onHighResNeeded(zoomScale > 1.35f)
    }

    val flipRotation by animateFloatAsState(
        targetValue = if (state.showBackSide) 180f else 0f,
        animationSpec = tween(durationMillis = 320),
        label = "micro_notes_flip"
    )

    val dm = LocalContext.current.resources.displayMetrics
    val physicalWidthDp = if (state.actualSizePreview && side != null) {
        val inches = side.sheetWidthPt / 72f
        val px = inches * dm.xdpi.coerceAtLeast(160f)
        (px / dm.density.coerceAtLeast(1f)).dp
    } else null

    val backAccent = Color(0xFFD64545)
    val frontAccent = colorScheme.primary

    fun clampPan(x: Float, y: Float, scale: Float): Offset {
        if (scale <= 1.01f) return Offset.Zero
        val maxX = (previewBoxSize.width * (scale - 1f) * 0.55f).coerceAtLeast(0f)
        val maxY = (previewBoxSize.height * (scale - 1f) * 0.55f).coerceAtLeast(0f)
        return Offset(x.coerceIn(-maxX, maxX), y.coerceIn(-maxY, maxY))
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = colorScheme.surfaceContainerLow,
        tonalElevation = 2.dp,
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, colorScheme.outlineVariant.copy(alpha = 0.65f), RoundedCornerShape(22.dp))
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Segmented FRONT SHEETS / BACK SHEETS toggle when duplex or split mode is active
            if (hasBack) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colorScheme.surfaceContainerHighest,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        SideTogglePill(
                            label = "FRONT SHEETS",
                            selected = !state.showBackSide,
                            activeColor = frontAccent,
                            onClick = { onSelectSide(false) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("micro_front_sheets_tab")
                        )
                        SideTogglePill(
                            label = "BACK SHEETS",
                            selected = state.showBackSide,
                            activeColor = backAccent,
                            onClick = { onSelectSide(true) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("micro_back_sheets_tab")
                        )
                    }
                }
            }

            // Live pinch-to-zoom & double-tap sheet canvas (never hijacks single-finger scroll at 1x)
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 195.dp, max = 300.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(colorScheme.surfaceContainerHighest.copy(alpha = 0.65f))
                    .onSizeChanged { previewBoxSize = it }
                    .pointerInput(state.selectedSheetIndex, state.showBackSide) {
                        detectTapGestures(
                            onDoubleTap = {
                                if (zoomScale > 1.15f) {
                                    zoomScale = 1f
                                    panX = 0f
                                    panY = 0f
                                } else {
                                    zoomScale = 2.5f
                                }
                            }
                        )
                    }
                    .pointerInput(state.selectedSheetIndex, state.showBackSide) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            do {
                                val event = awaitPointerEvent()
                                val pressedCount = event.changes.count { it.pressed }
                                if (pressedCount >= 2 || zoomScale > 1.02f) {
                                    val zoomChange = event.calculateZoom()
                                    val panChange = event.calculatePan()
                                    val newZoom = (zoomScale * zoomChange).coerceIn(1f, 5f)
                                    val clamped = clampPan(panX + panChange.x, panY + panChange.y, newZoom)
                                    zoomScale = newZoom
                                    panX = clamped.x
                                    panY = clamped.y
                                    event.changes.forEach { change ->
                                        if (change.positionChanged()) change.consume()
                                    }
                                }
                            } while (event.changes.any { it.pressed })
                        }
                    }
                    .padding(10.dp)
                    .testTag("micro_zoomable_preview_box")
            ) {
                val bmp = if (zoomScale > 1.35f && state.highResPreviewBitmap != null && !state.highResPreviewBitmap.isRecycled) {
                    state.highResPreviewBitmap
                } else {
                    state.previewBitmap
                }
                if (bmp != null && !bmp.isRecycled) {
                    val imgModifier = if (physicalWidthDp != null) {
                        Modifier
                            .width(physicalWidthDp)
                            .aspectRatio(aspect)
                    } else {
                        Modifier
                            .heightIn(max = 264.dp)
                            .aspectRatio(aspect)
                    }
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = side?.label ?: "Sheet preview",
                        contentScale = ContentScale.Fit,
                        modifier = imgModifier
                            .graphicsLayer {
                                scaleX = zoomScale
                                scaleY = zoomScale
                                translationX = panX
                                translationY = panY
                                cameraDistance = 12f * density
                                rotationY = if (flipRotation > 90f) flipRotation - 180f else flipRotation
                            }
                            .clip(RoundedCornerShape(6.dp))
                            .border(
                                width = 1.dp,
                                color = if (state.showBackSide) backAccent.copy(alpha = 0.55f) else Color.Black.copy(alpha = 0.18f),
                                shape = RoundedCornerShape(6.dp)
                            )
                    )
                } else if (state.sources.isEmpty()) {
                    Text(
                        text = "Import a PDF to preview your sheet",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }

                if ((state.isPreviewLoading || (zoomScale > 1.35f && state.isHighResLoading)) && state.sources.isNotEmpty()) {
                    CircularProgressIndicator(
                        strokeWidth = 2.5.dp,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(6.dp)
                            .size(18.dp)
                    )
                }

                // Expand to full-screen zoom viewer button
                if (state.sources.isNotEmpty() && state.sheets.isNotEmpty()) {
                    IconButton(
                        onClick = onOpenFullscreen,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .minimumInteractiveComponentSize()
                            .testTag("micro_preview_fullscreen_button")
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = colorScheme.inverseSurface.copy(alpha = 0.78f),
                            modifier = Modifier.size(34.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Outlined.OpenInFull,
                                    contentDescription = "Open full-screen zoom preview",
                                    tint = colorScheme.inverseOnSurface,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                // Zoom hint / Reset chip
                if (state.sources.isNotEmpty() && state.sheets.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = colorScheme.inverseSurface.copy(alpha = if (zoomScale > 1.05f) 0.86f else 0.62f),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(2.dp)
                            .minimumInteractiveComponentSize()
                            .clickable {
                                if (zoomScale > 1.05f) {
                                    zoomScale = 1f
                                    panX = 0f
                                    panY = 0f
                                } else {
                                    onOpenFullscreen()
                                }
                            }
                            .testTag("micro_preview_zoom_badge")
                    ) {
                        Text(
                            text = if (zoomScale > 1.05f) {
                                "${(zoomScale * 100).roundToInt()}% • Reset"
                            } else {
                                "Pinch / double-tap to zoom"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = colorScheme.inverseOnSurface,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            // Simple < Sheet X of Y > pager bar
            if (state.sheets.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(
                        onClick = {
                            onSelectSheet(
                                (state.selectedSheetIndex - 1).coerceAtLeast(0),
                                state.showBackSide
                            )
                        },
                        enabled = state.selectedSheetIndex > 0,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("micro_prev_sheet_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous sheet")
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "Sheet ${state.selectedSheetIndex + 1} of ${state.sheets.size}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        if (hasBack) {
                            Text(
                                text = if (state.showBackSide) "Back side (print second)" else "Front side (print first)",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (state.showBackSide) backAccent else frontAccent,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                    IconButton(
                        onClick = {
                            onSelectSheet(
                                (state.selectedSheetIndex + 1).coerceAtMost(state.sheets.lastIndex),
                                state.showBackSide
                            )
                        },
                        enabled = state.selectedSheetIndex < state.sheets.lastIndex,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("micro_next_sheet_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next sheet")
                    }
                }
            }

            // Quick toggle pills: Measuring ruler, Guide blocks, Actual size
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                FilterChip(
                    selected = state.config.showMeasuringRuler,
                    onClick = onToggleRuler,
                    leadingIcon = { Icon(Icons.Outlined.Straighten, null, modifier = Modifier.size(16.dp)) },
                    label = { Text("Measuring ruler") },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("micro_ruler_toggle")
                )
                FilterChip(
                    selected = state.showGuides,
                    onClick = onToggleGuides,
                    leadingIcon = { Icon(Icons.Outlined.GridOn, null, modifier = Modifier.size(16.dp)) },
                    label = { Text("Guide blocks") },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("micro_guides_toggle")
                )
                FilterChip(
                    selected = state.actualSizePreview,
                    onClick = onToggleActualSize,
                    leadingIcon = { Icon(Icons.Outlined.ZoomOutMap, null, modifier = Modifier.size(16.dp)) },
                    label = { Text("Actual size") },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("micro_actual_size_toggle")
                )
            }

            // Compact legibility & savings summary
            state.stats?.let { stats ->
                LegibilityGaugeRow(stats = stats)
            }
        }
    }
}

@Composable
private fun SideTogglePill(
    label: String,
    selected: Boolean,
    activeColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgColor by animateColorAsState(
        targetValue = if (selected) activeColor else Color.Transparent,
        animationSpec = tween(180),
        label = "side_pill_bg"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = tween(180),
        label = "side_pill_fg"
    )
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = bgColor,
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun LegibilityGaugeRow(stats: MicroStats) {
    val colorScheme = MaterialTheme.colorScheme
    val (gaugeColor, hint) = when (stats.legibilityLevel) {
        LegibilityLevel.GREEN -> Color(0xFF15803D) to "Comfortable micro print size."
        LegibilityLevel.YELLOW -> Color(0xFFB45309) to "Small text — try Smart crop or fewer pages/sheet."
        LegibilityLevel.RED -> Color(0xFFB91C1C) to "Very tiny — try 6-up or turn on Smart crop."
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .semantics { contentDescription = stats.talkBackDescription },
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = stats.summaryLine,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .clip(RoundedCornerShape(50))
                    .background(gaugeColor)
            )
            Text(
                text = hint,
                style = MaterialTheme.typography.bodySmall,
                color = gaugeColor,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
fun MiniGridDiagram(
    rows: Int,
    cols: Int,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(width = 34.dp, height = 24.dp)) {
        val safeR = rows.coerceIn(1, 6)
        val safeC = cols.coerceIn(1, 6)
        val gap = 2.dp.toPx()
        val cellW = (size.width - gap * (safeC - 1)) / safeC
        val cellH = (size.height - gap * (safeR - 1)) / safeR
        for (r in 0 until safeR) {
            for (c in 0 until safeC) {
                drawRect(
                    color = tint.copy(alpha = 0.25f),
                    topLeft = Offset(c * (cellW + gap), r * (cellH + gap)),
                    size = Size(cellW, cellH)
                )
                drawRect(
                    color = tint,
                    topLeft = Offset(c * (cellW + gap), r * (cellH + gap)),
                    size = Size(cellW, cellH),
                    style = Stroke(width = 0.9.dp.toPx())
                )
            }
        }
    }
}

@Composable
fun MicroNotesFullscreenPreviewDialog(
    state: MicroNotesUiState,
    onSelectSheet: (Int, Boolean) -> Unit,
    onSelectSide: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val sheet = state.sheets.getOrNull(state.selectedSheetIndex)
    val side = if (state.showBackSide && sheet?.back != null) sheet.back else sheet?.front
    val hasBack = sheet?.back != null
    val bmp = if (state.highResPreviewBitmap != null && !state.highResPreviewBitmap.isRecycled) {
        state.highResPreviewBitmap
    } else {
        state.previewBitmap
    }

    var zoomScale by remember(state.selectedSheetIndex, state.showBackSide) { mutableFloatStateOf(1f) }
    var panX by remember(state.selectedSheetIndex, state.showBackSide) { mutableFloatStateOf(0f) }
    var panY by remember(state.selectedSheetIndex, state.showBackSide) { mutableFloatStateOf(0f) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }

    fun clampPan(x: Float, y: Float, scale: Float): Offset {
        if (scale <= 1.01f) return Offset.Zero
        val maxX = (containerSize.width * (scale - 1f) * 0.55f).coerceAtLeast(0f)
        val maxY = (containerSize.height * (scale - 1f) * 0.55f).coerceAtLeast(0f)
        return Offset(x.coerceIn(-maxX, maxX), y.coerceIn(-maxY, maxY))
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF0E1116))
        ) {
            // Zoomable sheet canvas
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .onSizeChanged { containerSize = it }
                    .pointerInput(state.selectedSheetIndex, state.showBackSide) {
                        detectTapGestures(
                            onDoubleTap = {
                                val next = when {
                                    zoomScale < 1.8f -> 2.5f
                                    zoomScale < 3.6f -> 4.5f
                                    else -> 1f
                                }
                                zoomScale = next
                                if (next <= 1.01f) {
                                    panX = 0f
                                    panY = 0f
                                } else {
                                    val c = clampPan(panX, panY, next)
                                    panX = c.x
                                    panY = c.y
                                }
                            }
                        )
                    }
                    .pointerInput(state.selectedSheetIndex, state.showBackSide) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            do {
                                val event = awaitPointerEvent()
                                val zoomChange = event.calculateZoom()
                                val panChange = event.calculatePan()
                                val newZoom = (zoomScale * zoomChange).coerceIn(1f, 6f)
                                val clamped = clampPan(panX + panChange.x, panY + panChange.y, newZoom)
                                zoomScale = newZoom
                                panX = clamped.x
                                panY = clamped.y
                                event.changes.forEach { change ->
                                    if (change.positionChanged()) change.consume()
                                }
                            } while (event.changes.any { it.pressed })
                        }
                    }
                    .padding(horizontal = 12.dp, vertical = 76.dp)
                    .testTag("micro_fullscreen_zoom_canvas")
            ) {
                if (bmp != null && !bmp.isRecycled) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = side?.label ?: "Zoomable sheet preview",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = zoomScale
                                scaleY = zoomScale
                                translationX = panX
                                translationY = panY
                            }
                    )
                }
                if (state.isHighResLoading) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(12.dp)
                            .size(22.dp)
                    )
                }
            }

            // Top bar
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.55f))
                    .statusBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(modifier = Modifier.weight(1f).padding(start = 8.dp)) {
                    Text(
                        text = "Sheet ${state.selectedSheetIndex + 1} of ${state.sheets.size}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    if (hasBack) {
                        Text(
                            text = if (state.showBackSide) "Back side" else "Front side",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.8f)
                        )
                    }
                }
                if (hasBack) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color.White.copy(alpha = 0.16f),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(50))
                            .clickable { onSelectSide(!state.showBackSide) }
                            .testTag("micro_fullscreen_flip_side")
                    ) {
                        Text(
                            text = if (state.showBackSide) "Show Front" else "Show Back",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("micro_fullscreen_close")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Close zoom preview",
                        tint = Color.White
                    )
                }
            }

            // Bottom sheet pager + zoom controls
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.62f))
                    .navigationBarsPadding()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = {
                            onSelectSheet((state.selectedSheetIndex - 1).coerceAtLeast(0), state.showBackSide)
                        },
                        enabled = state.selectedSheetIndex > 0,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = "Previous sheet",
                            tint = if (state.selectedSheetIndex > 0) Color.White else Color.White.copy(alpha = 0.35f)
                        )
                    }
                    IconButton(
                        onClick = {
                            onSelectSheet((state.selectedSheetIndex + 1).coerceAtMost(state.sheets.lastIndex), state.showBackSide)
                        },
                        enabled = state.selectedSheetIndex < state.sheets.lastIndex,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "Next sheet",
                            tint = if (state.selectedSheetIndex < state.sheets.lastIndex) Color.White else Color.White.copy(alpha = 0.35f)
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = {
                            val next = (zoomScale - 0.75f).coerceAtLeast(1f)
                            zoomScale = next
                            val c = clampPan(panX, panY, next)
                            panX = c.x
                            panY = c.y
                        },
                        enabled = zoomScale > 1.05f,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("micro_fullscreen_zoom_out")
                    ) {
                        Icon(
                            Icons.Outlined.Remove,
                            contentDescription = "Zoom out",
                            tint = if (zoomScale > 1.05f) Color.White else Color.White.copy(alpha = 0.35f)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color.White.copy(alpha = 0.16f),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(50))
                            .clickable {
                                zoomScale = 1f
                                panX = 0f
                                panY = 0f
                            }
                            .testTag("micro_fullscreen_zoom_reset")
                    ) {
                        Text(
                            text = "${(zoomScale * 100).roundToInt()}%",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                    IconButton(
                        onClick = {
                            zoomScale = (zoomScale + 0.75f).coerceAtMost(6f)
                        },
                        enabled = zoomScale < 5.95f,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("micro_fullscreen_zoom_in")
                    ) {
                        Icon(
                            Icons.Outlined.Add,
                            contentDescription = "Zoom in",
                            tint = if (zoomScale < 5.95f) Color.White else Color.White.copy(alpha = 0.35f)
                        )
                    }
                }
            }
        }
    }
}
