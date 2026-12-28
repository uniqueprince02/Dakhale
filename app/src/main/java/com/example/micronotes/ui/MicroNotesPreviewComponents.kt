package com.example.micronotes.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.GridOn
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.micronotes.model.LegibilityLevel
import com.example.micronotes.model.MicroStats
import com.example.micronotes.viewmodel.MicroNotesUiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MicroNotesLivePreviewCard(
    state: MicroNotesUiState,
    onSelectSheet: (Int, Boolean) -> Unit,
    onSelectSide: (Boolean) -> Unit,
    onToggleRuler: () -> Unit,
    onToggleGuides: () -> Unit,
    onToggleActualSize: () -> Unit,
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

            // Live pinch-to-zoom sheet canvas
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 185.dp, max = 285.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(colorScheme.surfaceContainerHighest.copy(alpha = 0.65f))
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            val newZoom = (zoomScale * zoom).coerceIn(1f, 3.5f)
                            zoomScale = newZoom
                            if (newZoom > 1f) {
                                panX += pan.x
                                panY += pan.y
                            } else {
                                panX = 0f
                                panY = 0f
                            }
                        }
                    }
                    .padding(10.dp)
            ) {
                val bmp = state.previewBitmap
                if (bmp != null && !bmp.isRecycled) {
                    val imgModifier = if (physicalWidthDp != null) {
                        Modifier
                            .width(physicalWidthDp)
                            .aspectRatio(aspect)
                    } else {
                        Modifier
                            .heightIn(max = 250.dp)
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

                if (state.isPreviewLoading && state.sources.isNotEmpty()) {
                    CircularProgressIndicator(
                        strokeWidth = 2.5.dp,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                            .size(18.dp)
                    )
                }

                if (zoomScale > 1.05f) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = colorScheme.inverseSurface.copy(alpha = 0.8f),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(6.dp)
                            .clickable {
                                zoomScale = 1f
                                panX = 0f
                                panY = 0f
                            }
                    ) {
                        Text(
                            text = "${(zoomScale * 100).toInt()}% • Reset",
                            style = MaterialTheme.typography.labelSmall,
                            color = colorScheme.inverseOnSurface,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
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
