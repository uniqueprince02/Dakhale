package com.example.screenshot.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FormatBold
import androidx.compose.material.icons.filled.FormatItalic
import androidx.compose.material.icons.filled.FormatUnderlined
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.PdfPageSize
import com.example.screenshot.model.AddedTextLayer
import com.example.screenshot.model.ReplacedTextLayer
import com.example.screenshot.model.ScreenshotExportFormat
import com.example.screenshot.model.ScreenshotExportOptions
import com.example.screenshot.model.ScreenshotFonts
import com.example.screenshot.model.ScreenshotLayer
import com.example.screenshot.model.ScreenshotTextAlign
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScreenshotLayersSheet(
    layers: List<ScreenshotLayer>,
    selectedLayerIds: Set<String>,
    onSelectLayer: (String) -> Unit,
    onToggleVisibility: (String) -> Unit,
    onToggleLock: (String) -> Unit,
    onMoveLayer: (String, moveUp: Boolean) -> Unit,
    onDeleteLayer: (String) -> Unit,
    onGroupSelected: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val orderedTopFirst = remember(layers) { layers.sortedByDescending { it.zIndex } }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.Layers, contentDescription = null, tint = Color(0xFFC4501B))
                    Text("Layers (${layers.size})", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                }
                if (selectedLayerIds.size >= 2) {
                    TextButton(onClick = onGroupSelected) { Text("Group selected") }
                }
            }

            if (orderedTopFirst.isEmpty()) {
                Text(
                    "No edits or markup layers yet. Tap a detected text box or pick a markup tool below.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    itemsIndexed(orderedTopFirst, key = { _, l -> l.id }) { idx, layer ->
                        val isSelected = layer.id in selectedLayerIds
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(
                                1.dp,
                                if (isSelected) Color(0xFFC4501B) else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectLayer(layer.id) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = layer.name.ifBlank { "Layer" },
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (layer.groupId != null) {
                                        Text(
                                            text = "Grouped",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color(0xFFC4501B)
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = { onToggleVisibility(layer.id) },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        if (layer.isVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                        contentDescription = if (layer.isVisible) "Hide layer" else "Show layer"
                                    )
                                }
                                IconButton(
                                    onClick = { onToggleLock(layer.id) },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        if (layer.isLocked) Icons.Default.Lock else Icons.Default.LockOpen,
                                        contentDescription = if (layer.isLocked) "Unlock layer" else "Lock layer"
                                    )
                                }
                                IconButton(
                                    onClick = { onMoveLayer(layer.id, true) },
                                    enabled = idx > 0
                                ) {
                                    Icon(Icons.Default.ArrowUpward, contentDescription = "Bring forward")
                                }
                                IconButton(
                                    onClick = { onMoveLayer(layer.id, false) },
                                    enabled = idx < orderedTopFirst.lastIndex
                                ) {
                                    Icon(Icons.Default.ArrowDownward, contentDescription = "Send backward")
                                }
                                IconButton(onClick = { onDeleteLayer(layer.id) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete layer")
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.size(8.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TextStyleInspectorSheet(
    layer: ScreenshotLayer,
    onUpdateStyle: (
        fontId: String?,
        fontSizeDelta: Float?,
        textColorArgb: Long?,
        toggleBold: Boolean,
        toggleItalic: Boolean,
        toggleUnderline: Boolean,
        highlightColorArgb: Long?,
        clearHighlight: Boolean,
        backgroundFillArgb: Long?,
        clearBackgroundFill: Boolean,
        align: ScreenshotTextAlign?,
        opacity: Float?,
        rotationDeg: Float?
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val fontId = (layer as? ReplacedTextLayer)?.fontId ?: (layer as? AddedTextLayer)?.fontId ?: "roboto"
    val bold = (layer as? ReplacedTextLayer)?.bold ?: (layer as? AddedTextLayer)?.bold ?: false
    val italic = (layer as? ReplacedTextLayer)?.italic ?: (layer as? AddedTextLayer)?.italic ?: false
    val underline = (layer as? ReplacedTextLayer)?.underline ?: (layer as? AddedTextLayer)?.underline ?: false
    val align = (layer as? ReplacedTextLayer)?.align ?: (layer as? AddedTextLayer)?.align ?: ScreenshotTextAlign.START
    var opacityVal by remember(layer.id) { mutableFloatStateOf(layer.opacity) }
    var rotationVal by remember(layer.id) {
        mutableFloatStateOf((layer as? ReplacedTextLayer)?.rotationDeg ?: (layer as? AddedTextLayer)?.rotationDeg ?: 0f)
    }

    val colorSwatches = listOf(
        0xFF1F1A17L, 0xFFFFFFFFL, 0xFFC4501BL, 0xFFDC2626L, 0xFF2563EBL, 0xFF16A34AL, 0xFFCA8A04L
    )

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Adjust Text Style", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)

            Text("Font", style = MaterialTheme.typography.labelLarge)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ScreenshotFonts.CATALOG.forEach { opt ->
                    FilterChip(
                        selected = fontId == opt.id,
                        onClick = {
                            onUpdateStyle(opt.id, null, null, false, false, false, null, false, null, false, null, null, null)
                        },
                        label = { Text(opt.displayName) }
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                FilterChip(
                    selected = bold,
                    onClick = { onUpdateStyle(null, null, null, true, false, false, null, false, null, false, null, null, null) },
                    label = { Icon(Icons.Default.FormatBold, contentDescription = "Bold") }
                )
                FilterChip(
                    selected = italic,
                    onClick = { onUpdateStyle(null, null, null, false, true, false, null, false, null, false, null, null, null) },
                    label = { Icon(Icons.Default.FormatItalic, contentDescription = "Italic") }
                )
                FilterChip(
                    selected = underline,
                    onClick = { onUpdateStyle(null, null, null, false, false, true, null, false, null, false, null, null, null) },
                    label = { Icon(Icons.Default.FormatUnderlined, contentDescription = "Underline") }
                )
                OutlinedButton(onClick = { onUpdateStyle(null, -3f, null, false, false, false, null, false, null, false, null, null, null) }) {
                    Text("A-")
                }
                OutlinedButton(onClick = { onUpdateStyle(null, 3f, null, false, false, false, null, false, null, false, null, null, null) }) {
                    Text("A+")
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ScreenshotTextAlign.entries.forEach { a ->
                    FilterChip(
                        selected = align == a,
                        onClick = { onUpdateStyle(null, null, null, false, false, false, null, false, null, false, a, null, null) },
                        label = { Text(a.label) }
                    )
                }
            }

            Text("Text Color", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                colorSwatches.forEach { argb ->
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color(argb))
                            .border(1.5.dp, MaterialTheme.colorScheme.outline, CircleShape)
                            .clickable {
                                onUpdateStyle(null, null, argb, false, false, false, null, false, null, false, null, null, null)
                            }
                    )
                }
            }

            Text("Background Fill", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                FilterChip(
                    selected = false,
                    onClick = { onUpdateStyle(null, null, null, false, false, false, null, false, null, true, null, null, null) },
                    label = { Text("None") }
                )
                FilterChip(
                    selected = false,
                    onClick = { onUpdateStyle(null, null, null, false, false, false, null, false, 0xFFFFFFFFL, false, null, null, null) },
                    label = { Text("White box") }
                )
                FilterChip(
                    selected = false,
                    onClick = { onUpdateStyle(null, null, null, false, false, false, null, false, 0xFF1F1A17L, false, null, null, null) },
                    label = { Text("Dark box") }
                )
                FilterChip(
                    selected = false,
                    onClick = { onUpdateStyle(null, null, null, false, false, false, 0xFFFDE047L, false, null, false, null, null, null) },
                    label = { Text("Highlight") }
                )
            }

            Text("Opacity: ${(opacityVal * 100).roundToInt()}%", style = MaterialTheme.typography.labelLarge)
            Slider(
                value = opacityVal,
                onValueChange = { opacityVal = it },
                onValueChangeFinished = {
                    onUpdateStyle(null, null, null, false, false, false, null, false, null, false, null, opacityVal, null)
                },
                valueRange = 0.2f..1f
            )

            Text("Rotate: ${rotationVal.roundToInt()}°", style = MaterialTheme.typography.labelLarge)
            Slider(
                value = rotationVal,
                onValueChange = { rotationVal = it },
                onValueChangeFinished = {
                    onUpdateStyle(null, null, null, false, false, false, null, false, null, false, null, null, rotationVal)
                },
                valueRange = -45f..45f
            )

            Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
                Text("Done")
            }
            Spacer(Modifier.size(8.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScreenshotExportSheet(
    pageCount: Int,
    hasNamedSource: Boolean,
    sourceDisplayName: String,
    onExportSave: (options: ScreenshotExportOptions, replaceOriginal: Boolean) -> Unit,
    onExportShare: (options: ScreenshotExportOptions) -> Unit,
    onCopyImageToClipboard: (options: ScreenshotExportOptions) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var format by remember { mutableStateOf(ScreenshotExportFormat.PNG) }
    var jpgQuality by remember { mutableIntStateOf(92) }
    var pdfPageSize by remember { mutableStateOf(PdfPageSize.FIT_IMAGE) }
    var removeMetadata by remember { mutableStateOf(true) }
    var applyWatermark by remember { mutableStateOf(false) }
    var saveModeKeepBoth by remember { mutableStateOf(true) }
    var showReplaceConfirm by remember { mutableStateOf(false) }

    val options = ScreenshotExportOptions(
        format = format,
        jpgQuality = jpgQuality,
        pdfPageSize = pdfPageSize,
        removeMetadata = removeMetadata,
        applyWatermark = applyWatermark,
        replaceOriginalConfirmed = !saveModeKeepBoth
    )

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                if (pageCount > 1) "Export $pageCount Screenshots" else "Export & Save",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )

            Text("Format", style = MaterialTheme.typography.labelLarge)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ScreenshotExportFormat.entries.forEach { fmt ->
                    FilterChip(
                        selected = format == fmt,
                        onClick = { format = fmt },
                        label = { Text(if (fmt == ScreenshotExportFormat.PNG) "PNG (Lossless)" else fmt.label) }
                    )
                }
            }

            if (format == ScreenshotExportFormat.JPG) {
                Text("JPG Quality: $jpgQuality%", style = MaterialTheme.typography.labelLarge)
                Slider(
                    value = jpgQuality.toFloat(),
                    onValueChange = { jpgQuality = it.roundToInt() },
                    valueRange = 55f..100f
                )
            }

            if (format == ScreenshotExportFormat.PDF) {
                Text("PDF Page Size", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PdfPageSize.entries.forEach { sz ->
                        FilterChip(
                            selected = pdfPageSize == sz,
                            onClick = { pdfPageSize = sz },
                            label = { Text(sz.label) }
                        )
                    }
                }
            }

            HorizontalDivider()

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text("Remove metadata (EXIF / location)", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    Text("Strips camera and GPS metadata before saving", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = removeMetadata, onCheckedChange = { removeMetadata = it })
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text("Made in Dakhale watermark", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    Text("Off by default for screenshots", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = applyWatermark, onCheckedChange = { applyWatermark = it })
            }

            if (hasNamedSource && pageCount == 1 && format != ScreenshotExportFormat.PDF) {
                HorizontalDivider()
                Text("Original file: $sourceDisplayName", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = saveModeKeepBoth,
                        onClick = { saveModeKeepBoth = true },
                        label = { Text("Keep both (Recommended)") }
                    )
                    FilterChip(
                        selected = !saveModeKeepBoth,
                        onClick = { saveModeKeepBoth = false },
                        label = { Text("Replace original") }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { onCopyImageToClipboard(options) },
                    modifier = Modifier.weight(1f).minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Copy", maxLines = 1)
                }
                OutlinedButton(
                    onClick = { onExportShare(options) },
                    modifier = Modifier.weight(1f).minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Share", maxLines = 1)
                }
            }

            Button(
                onClick = {
                    if (!saveModeKeepBoth && hasNamedSource && pageCount == 1 && format != ScreenshotExportFormat.PDF) {
                        showReplaceConfirm = true
                    } else {
                        onExportSave(options, false)
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("screenshot_export_save_button")
            ) {
                Text("Save ${format.label}")
            }
            Spacer(Modifier.size(8.dp))
        }
    }

    if (showReplaceConfirm) {
        AlertDialog(
            onDismissRequest = { showReplaceConfirm = false },
            title = { Text("Replace original file?") },
            text = { Text("Overwrite $sourceDisplayName with your edited image, or save a new copy instead?") },
            confirmButton = {
                Button(onClick = {
                    showReplaceConfirm = false
                    onExportSave(options, true)
                }) {
                    Text("Replace Original")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showReplaceConfirm = false
                    onExportSave(options.copy(replaceOriginalConfirmed = false), false)
                }) {
                    Text("Keep Both")
                }
            }
        )
    }
}
