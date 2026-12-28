package com.example.micronotes.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Flip
import androidx.compose.material.icons.outlined.GridOn
import androidx.compose.material.icons.outlined.Straighten
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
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

@Composable
fun MicroNotesLivePreviewCard(
    state: MicroNotesUiState,
    onSelectSheet: (Int, Boolean) -> Unit,
    onToggleFlip: () -> Unit,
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
        animationSpec = tween(durationMillis = 360),
        label = "micro_notes_flip"
    )

    val dm = LocalContext.current.resources.displayMetrics
    val physicalWidthDp = if (state.actualSizePreview && side != null) {
        val inches = side.sheetWidthPt / 72f
        val px = inches * dm.xdpi.coerceAtLeast(160f)
        (px / dm.density.coerceAtLeast(1f)).dp
    } else null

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
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Preview canvas area
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 170.dp, max = 270.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(colorScheme.surfaceContainerHighest.copy(alpha = 0.55f))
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
                            .heightIn(max = 240.dp)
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
                            .border(1.dp, Color.Black.copy(alpha = 0.18f), RoundedCornerShape(6.dp))
                    )
                } else if (state.sources.isEmpty()) {
                    Text(
                        text = "Select a PDF in Step 1\nto preview your micro notes sheet",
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
            }

            // Compact controls strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (hasBack) {
                    FilterChip(
                        selected = state.showBackSide,
                        onClick = onToggleFlip,
                        leadingIcon = { Icon(Icons.Outlined.Flip, null, modifier = Modifier.size(16.dp)) },
                        label = { Text(if (state.showBackSide) "Back side" else "Front side") },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("micro_flip_button")
                    )
                }
                FilterChip(
                    selected = state.showGuides,
                    onClick = onToggleGuides,
                    leadingIcon = { Icon(Icons.Outlined.GridOn, null, modifier = Modifier.size(16.dp)) },
                    label = { Text("Guides") },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("micro_guides_toggle")
                )
                FilterChip(
                    selected = state.actualSizePreview,
                    onClick = onToggleActualSize,
                    leadingIcon = { Icon(Icons.Outlined.Straighten, null, modifier = Modifier.size(16.dp)) },
                    label = { Text("Actual size") },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("micro_actual_size_toggle")
                )
            }

            // Sheet thumbnail strip
            if (state.sheets.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    state.sheets.forEach { s ->
                        val fSel = state.selectedSheetIndex == s.sheetIndex0 && !state.showBackSide
                        SheetPill(
                            label = "S${s.sheetIndex0 + 1} Front",
                            selected = fSel,
                            onClick = { onSelectSheet(s.sheetIndex0, false) }
                        )
                        if (s.back != null) {
                            val bSel = state.selectedSheetIndex == s.sheetIndex0 && state.showBackSide
                            SheetPill(
                                label = "S${s.sheetIndex0 + 1} Back",
                                selected = bSel,
                                onClick = { onSelectSheet(s.sheetIndex0, true) }
                            )
                        }
                    }
                }
            }

            // Legibility gauge + summary line
            state.stats?.let { stats ->
                LegibilityGaugeRow(stats = stats)
            }
        }
    }
}

@Composable
private fun SheetPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (selected) colorScheme.primaryContainer else colorScheme.surfaceContainerHigh,
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) colorScheme.onPrimaryContainer else colorScheme.onSurfaceVariant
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
