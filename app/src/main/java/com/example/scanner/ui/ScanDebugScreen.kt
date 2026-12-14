package com.example.scanner.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.BuildConfig
import com.example.scanner.model.ScanPipelineDebugData
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Dev-only full-pipeline inspection overlay (strictly gated behind BuildConfig.DEBUG).
 * Displays intermediate stage bitmaps alongside objective crop, lighting, noise, tilt, and timing metrics.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScanPipelineDebugDialog(
    debugData: ScanPipelineDebugData?,
    onRefresh: () -> Unit,
    onDismiss: () -> Unit
) {
    if (!BuildConfig.DEBUG) return

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("Scan Pipeline Debug") },
                    navigationIcon = {
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Close debug screen")
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = onRefresh,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = "Re-capture debug metrics")
                        }
                    }
                )
            },
            modifier = Modifier
                .fillMaxSize()
                .testTag("scan_debug_screen")
        ) { innerPadding ->
            if (debugData == null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Full-resolution debug stages have not finished computing yet.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Button(onClick = onRefresh) {
                            Text("Capture Debug Metrics")
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                            )
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Pipeline Quality Metrics",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                DebugMetricRow("Source size", "${debugData.sourceWidthPx} × ${debugData.sourceHeightPx} px")
                                DebugMetricRow("Warped / Final size", "${debugData.warpedWidthPx} × ${debugData.warpedHeightPx} px")
                                DebugMetricRow("Crop area ratio", "${(debugData.cropAreaRatio * 100f).roundToInt()}%")
                                DebugMetricRow(
                                    "Border darkness (<165 luma in outer 1.2%)",
                                    String.format(Locale.US, "%.2f%%", debugData.borderDarknessFraction * 100f)
                                )
                                DebugMetricRow(
                                    "Paper mean luma (target >= 235)",
                                    String.format(Locale.US, "%.1f / 255", debugData.paperMeanLuma)
                                )
                                DebugMetricRow(
                                    "Paper noise std-dev (target < 4.0)",
                                    String.format(Locale.US, "%.2f", debugData.paperNoiseStd)
                                )
                                DebugMetricRow(
                                    "Text Laplacian variance",
                                    String.format(Locale.US, "%.1f", debugData.textSharpnessLapVar)
                                )
                                DebugMetricRow(
                                    "Residual tilt (target < 0.5°)",
                                    String.format(Locale.US, "%.2f°", debugData.residualTiltDeg)
                                )
                                DebugMetricRow("Total full-res time", "${debugData.pipelineTimeMs} ms")
                                if (debugData.stageTimingsMs.isNotEmpty()) {
                                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                                    debugData.stageTimingsMs.forEach { (stage, ms) ->
                                        DebugMetricRow("  • $stage", "$ms ms")
                                    }
                                }
                            }
                        }
                    }

                    val stages = listOf(
                        "1. Refined Corners (4-line RANSAC)" to debugData.refinedOverlayBitmap,
                        "2. Tightened Crop (Paper Segmentation & Margin Trim)" to debugData.tightenedOverlayBitmap,
                        "3. Bicubic Warped" to debugData.warpedBitmap,
                        "4. Neutral White Balanced" to debugData.whiteBalancedBitmap,
                        "5. Illumination Corrected (Morph Closing)" to debugData.illuminationCorrectedBitmap,
                        "6. Final Clean Result (8×8 CLAHE + Unsharp)" to debugData.finalBitmap
                    )

                    items(stages.size) { idx ->
                        val (label, bmp) = stages[idx]
                        DebugStageImageCard(label = label, bitmap = bmp)
                    }
                    item { Spacer(Modifier.height(16.dp)) }
                }
            }
        }
    }
}

@Composable
private fun DebugMetricRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun DebugStageImageCard(label: String, bitmap: Bitmap?) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        tonalElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
            if (bitmap != null && !bitmap.isRecycled) {
                val ratio = (bitmap.width.toFloat() / bitmap.height.coerceAtLeast(1)).coerceIn(0.35f, 2.5f)
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = label,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(ratio)
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                )
            } else {
                Text(
                    text = "Stage skipped / unavailable",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
