package com.example.micronotes.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.BookmarkAdded
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.InsertPageBreak
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.micronotes.engine.MicroNotesImpositionEngine
import com.example.micronotes.model.MicroColorMode
import com.example.micronotes.model.MicroDuplexMode
import com.example.micronotes.model.MicroNotesConfig
import com.example.micronotes.model.MicroOrientation
import com.example.micronotes.model.MicroOutputMode
import com.example.micronotes.model.MicroPageOrder
import com.example.micronotes.model.MicroPaperSize
import com.example.micronotes.model.MicroPreset
import com.example.micronotes.model.MicroReadingDirection
import com.example.micronotes.model.MicroScaleMode
import com.example.micronotes.model.PrinterCalibrationProfile
import com.example.micronotes.viewmodel.MicroNotesUiState
import java.util.Locale
import kotlin.math.roundToInt

// ───────────────────────────────────────────────────────────────────────────
// STEP 1: PAGES
// ───────────────────────────────────────────────────────────────────────────

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MicroNotesPagesStep(
    state: MicroNotesUiState,
    onAddPdfs: () -> Unit,
    onOpenConverters: () -> Unit,
    onApplyRanges: (String, String) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onMovePage: (Int, Int) -> Unit,
    onRotatePage: (Int) -> Unit,
    onDuplicatePage: (Int) -> Unit,
    onInsertBlankAfter: (Int) -> Unit,
    onRemovePage: (Int) -> Unit,
    onAutoRemoveBlanks: () -> Unit
) {
    var includeText by remember(state.pageRangeInput) { mutableStateOf(state.pageRangeInput) }
    var excludeText by remember(state.excludeRangeInput) { mutableStateOf(state.excludeRangeInput) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Source files card
        SectionCard(title = "PDF sources") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onAddPdfs,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("micro_add_pdf_button")
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (state.sources.isEmpty()) "Choose PDFs" else "Add more PDFs", maxLines = 1)
                }
            }
            TextButton(
                onClick = onOpenConverters,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("micro_convert_first_button")
            ) {
                Icon(Icons.Outlined.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Convert DOCX / PPTX / image to PDF first")
            }

            if (state.sources.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                state.sources.forEach { src ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Outlined.PictureAsPdf,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                src.displayName,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                "${src.pageCount} page${if (src.pageCount == 1) "" else "s"}" +
                                    if (src.isPasswordProtected) " • Unlocked" else "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Page selection & ranges
        if (state.sources.isNotEmpty()) {
            SectionCard(title = "Select pages") {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf("all" to "All", "odd" to "Odd", "even" to "Even").forEach { (spec, label) ->
                        FilterChip(
                            selected = includeText.equals(spec, ignoreCase = true),
                            onClick = {
                                includeText = spec
                                onApplyRanges(spec, excludeText)
                            },
                            label = { Text(label) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }

                OutlinedTextField(
                    value = includeText,
                    onValueChange = { includeText = it },
                    label = { Text("Pages / ranges (e.g. 1-10, 12, 15-20)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("micro_page_range_input")
                )
                OutlinedTextField(
                    value = excludeText,
                    onValueChange = { excludeText = it },
                    label = { Text("Exclude pages (optional, e.g. 3, 7-9)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("micro_exclude_range_input")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = { onApplyRanges(includeText, excludeText) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("micro_apply_range_button")
                    ) {
                        Text("Apply range")
                    }
                    OutlinedButton(
                        onClick = onAutoRemoveBlanks,
                        enabled = !state.isScanningCrops,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("micro_remove_blanks_button")
                    ) {
                        Icon(Icons.Outlined.CleaningServices, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (state.isScanningCrops) "Scanning…" else "Remove blanks")
                    }
                }
            }

            // Reorder, rotate, duplicate, blank pages list
            SectionCard(title = "Arrange pages (${state.pages.size})") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onUndo,
                        enabled = state.canUndo,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Undo")
                    }
                    OutlinedButton(
                        onClick = onRedo,
                        enabled = state.canRedo,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Redo")
                    }
                    Spacer(Modifier.weight(1f))
                    TextButton(
                        onClick = { onInsertBlankAfter(state.pages.lastIndex) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Outlined.InsertPageBreak, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("+ Blank")
                    }
                }

                val shownLimit = 60
                state.pages.take(shownLimit).forEachIndexed { idx, entry ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (entry.isBlank) {
                                        "${idx + 1}. Blank page"
                                    } else {
                                        "${idx + 1}. p.${entry.displayPageNumber1}" +
                                            (if (entry.extraRotationDeg != 0) " (${entry.extraRotationDeg}°)" else "") +
                                            (if (entry.isDuplicate) " • Copy" else "")
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (!entry.isBlank && state.sources.size > 1) {
                                    Text(
                                        entry.sourceDocName,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            IconButton(
                                onClick = { onMovePage(idx, idx - 1) },
                                enabled = idx > 0,
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Outlined.ArrowUpward, contentDescription = "Move page up", modifier = Modifier.size(18.dp))
                            }
                            IconButton(
                                onClick = { onMovePage(idx, idx + 1) },
                                enabled = idx < state.pages.lastIndex,
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Outlined.ArrowDownward, contentDescription = "Move page down", modifier = Modifier.size(18.dp))
                            }
                            if (!entry.isBlank) {
                                IconButton(
                                    onClick = { onRotatePage(idx) },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.RotateRight, contentDescription = "Rotate 90 degrees", modifier = Modifier.size(18.dp))
                                }
                                IconButton(
                                    onClick = { onDuplicatePage(idx) },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Outlined.ContentCopy, contentDescription = "Duplicate page", modifier = Modifier.size(18.dp))
                                }
                            }
                            IconButton(
                                onClick = { onRemovePage(idx) },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Outlined.DeleteOutline, contentDescription = "Remove page", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
                if (state.pages.size > shownLimit) {
                    Text(
                        "Showing first $shownLimit of ${state.pages.size} pages in the list. All ${state.pages.size} pages will be exported.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

// ───────────────────────────────────────────────────────────────────────────
// STEP 2: LAYOUT (N-UP, PRESETS, SPACING, DECORATIONS, IMAGE OPTIONS)
// ───────────────────────────────────────────────────────────────────────────

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MicroNotesLayoutStep(
    state: MicroNotesUiState,
    allPresets: List<MicroPreset>,
    onApplyPreset: (MicroPreset) -> Unit,
    onResetPreset: () -> Unit,
    onRequestSavePreset: () -> Unit,
    onUpdateConfig: ((MicroNotesConfig) -> MicroNotesConfig) -> Unit
) {
    val cfg = state.config
    var customWidthText by remember(cfg.customPaperWidthMm) { mutableStateOf(cfg.customPaperWidthMm.roundToInt().toString()) }
    var customHeightText by remember(cfg.customPaperHeightMm) { mutableStateOf(cfg.customPaperHeightMm.roundToInt().toString()) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Presets
        SectionCard(title = "Presets") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                allPresets.forEach { preset ->
                    FilterChip(
                        selected = cfg.activePresetId == preset.id,
                        onClick = { onApplyPreset(preset) },
                        label = { Text(preset.name, maxLines = 1) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onRequestSavePreset,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Outlined.BookmarkAdded, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Save preset")
                }
                TextButton(
                    onClick = onResetPreset,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Outlined.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Reset preset")
                }
            }
        }

        // Paper & Orientation
        SectionCard(title = "Paper & orientation") {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                MicroPaperSize.entries.forEach { size ->
                    FilterChip(
                        selected = cfg.paperSize == size,
                        onClick = { onUpdateConfig { it.copy(paperSize = size) } },
                        label = { Text(size.label) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }
            if (cfg.paperSize == MicroPaperSize.CUSTOM) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = customWidthText,
                        onValueChange = { txt ->
                            customWidthText = txt
                            txt.toFloatOrNull()?.let { v ->
                                onUpdateConfig { it.copy(customPaperWidthMm = v.coerceIn(50f, 1000f)) }
                            }
                        },
                        label = { Text("Width (mm)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = customHeightText,
                        onValueChange = { txt ->
                            customHeightText = txt
                            txt.toFloatOrNull()?.let { v ->
                                onUpdateConfig { it.copy(customPaperHeightMm = v.coerceIn(50f, 1000f)) }
                            }
                        },
                        label = { Text("Height (mm)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                MicroOrientation.entries.forEach { orient ->
                    FilterChip(
                        selected = cfg.orientation == orient,
                        onClick = { onUpdateConfig { it.copy(orientation = orient) } },
                        label = { Text(orient.label) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }
        }

        // Pages per sheet grid selector
        if (cfg.outputMode == MicroOutputMode.N_UP) {
            SectionCard(title = "Pages per sheet") {
                val stats = state.stats
                if (stats != null) {
                    Text(
                        "Cell size: ${String.format(Locale.US, "%.0f × %.0f mm", stats.cellWidthMm, stats.cellHeightMm)}  (${stats.gridRows}×${stats.gridCols})",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MicroNotesImpositionEngine.SUPPORTED_N_UP.forEach { n ->
                        val selected = !cfg.useCustomGrid && cfg.pagesPerSheet == n
                        val (r, c) = MicroNotesImpositionEngine.chooseGrid(
                            n,
                            if (cfg.orientation == MicroOrientation.PORTRAIT) 595f else 842f,
                            if (cfg.orientation == MicroOrientation.PORTRAIT) 842f else 595f,
                            0.707f,
                            cfg.copy(useCustomGrid = false)
                        )
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(
                                if (selected) 1.5.dp else 1.dp,
                                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clickable {
                                    onUpdateConfig {
                                        it.copy(
                                            pagesPerSheet = n,
                                            useCustomGrid = false,
                                            customRows = r,
                                            customCols = c
                                        )
                                    }
                                }
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                MiniGridDiagram(
                                    rows = r,
                                    cols = c,
                                    tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    "$n-up",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        }
                    }

                    FilterChip(
                        selected = cfg.useCustomGrid,
                        onClick = { onUpdateConfig { it.copy(useCustomGrid = true) } },
                        leadingIcon = { Icon(Icons.Outlined.Tune, null, modifier = Modifier.size(16.dp)) },
                        label = { Text("Custom") },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }

                if (cfg.useCustomGrid) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Rows: ${cfg.customRows}", style = MaterialTheme.typography.labelMedium)
                            Slider(
                                value = cfg.customRows.toFloat(),
                                onValueChange = { v -> onUpdateConfig { it.copy(customRows = v.roundToInt().coerceIn(1, 8)) } },
                                valueRange = 1f..8f,
                                steps = 6
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Columns: ${cfg.customCols}", style = MaterialTheme.typography.labelMedium)
                            Slider(
                                value = cfg.customCols.toFloat(),
                                onValueChange = { v -> onUpdateConfig { it.copy(customCols = v.roundToInt().coerceIn(1, 8)) } },
                                valueRange = 1f..8f,
                                steps = 6
                            )
                        }
                    }
                }
            }
        }

        // Reading order & scaling
        SectionCard(title = "Order & scaling") {
            if (cfg.outputMode == MicroOutputMode.N_UP) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    MicroPageOrder.entries.forEach { order ->
                        FilterChip(
                            selected = cfg.pageOrder == order,
                            onClick = { onUpdateConfig { it.copy(pageOrder = order) } },
                            label = { Text(order.label) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MicroReadingDirection.entries.forEach { dir ->
                    FilterChip(
                        selected = cfg.readingDirection == dir,
                        onClick = { onUpdateConfig { it.copy(readingDirection = dir) } },
                        label = { Text(dir.label) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                MicroScaleMode.entries.forEach { mode ->
                    FilterChip(
                        selected = cfg.scaleMode == mode,
                        onClick = { onUpdateConfig { it.copy(scaleMode = mode) } },
                        label = { Text(mode.label) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }
            if (cfg.scaleMode == MicroScaleMode.SMART_CROP) {
                SwitchRow(
                    title = "Same crop for all pages",
                    subtitle = "Use one shared box so pages align cleanly",
                    checked = cfg.sameCropForAllPages,
                    onCheckedChange = { v -> onUpdateConfig { it.copy(sameCropForAllPages = v) } }
                )
            }
        }

        // Spacing & Margins
        SectionCard(title = "Spacing & margins") {
            SliderRow("Sheet margin", "${cfg.margins.sheetMarginMm.roundToInt()} mm", cfg.margins.sheetMarginMm, 0f..20f) { v ->
                onUpdateConfig { it.copy(margins = it.margins.copy(sheetMarginMm = v)) }
            }
            SliderRow("Gap between pages", "${String.format(Locale.US, "%.1f", cfg.margins.gapMm)} mm", cfg.margins.gapMm, 0f..10f) { v ->
                onUpdateConfig { it.copy(margins = it.margins.copy(gapMm = v)) }
            }
            SliderRow("Binding / punch margin", "${cfg.margins.bindingMarginMm.roundToInt()} mm", cfg.margins.bindingMarginMm, 0f..25f) { v ->
                onUpdateConfig { it.copy(margins = it.margins.copy(bindingMarginMm = v)) }
            }
            SwitchRow(
                title = "Bleed-free safe area",
                subtitle = "Keep inside typical 4 mm unprintable edge",
                checked = cfg.margins.printableBleedSafeArea,
                onCheckedChange = { v -> onUpdateConfig { it.copy(margins = it.margins.copy(printableBleedSafeArea = v)) } }
            )
        }

        // Decorations
        SectionCard(title = "Marks & labels") {
            SwitchRow("Thin border around each page", null, cfg.decorations.thinBorder) { v ->
                onUpdateConfig { it.copy(decorations = it.decorations.copy(thinBorder = v)) }
            }
            SwitchRow("Cut / fold marks", null, cfg.decorations.cutOrFoldMarks) { v ->
                onUpdateConfig { it.copy(decorations = it.decorations.copy(cutOrFoldMarks = v)) }
            }
            SwitchRow("Original page numbers", null, cfg.decorations.cellPageNumbers) { v ->
                onUpdateConfig { it.copy(decorations = it.decorations.copy(cellPageNumbers = v)) }
            }
            if (cfg.decorations.cellPageNumbers) {
                SliderRow("Page number size", "${String.format(Locale.US, "%.1f", cfg.decorations.pageNumFontSizePt)} pt", cfg.decorations.pageNumFontSizePt, 3.5f..9f) { v ->
                    onUpdateConfig { it.copy(decorations = it.decorations.copy(pageNumFontSizePt = v)) }
                }
            }
            SwitchRow(
                "Watermark circle number",
                "Bold number in a round circle without disturbing content",
                cfg.decorations.watermarkPageNumbers
            ) { v ->
                onUpdateConfig { it.copy(decorations = it.decorations.copy(watermarkPageNumbers = v)) }
            }
            if (cfg.decorations.watermarkPageNumbers) {
                SliderRow(
                    "Watermark opacity",
                    "${(cfg.decorations.watermarkOpacity * 100f).roundToInt()}%",
                    cfg.decorations.watermarkOpacity.coerceIn(0.10f, 0.45f),
                    0.10f..0.45f
                ) { v ->
                    onUpdateConfig { it.copy(decorations = it.decorations.copy(watermarkOpacity = v.coerceIn(0.10f, 0.45f))) }
                }
            }
            SwitchRow("Header line (file & sheet #)", null, cfg.decorations.headerLine) { v ->
                onUpdateConfig { it.copy(decorations = it.decorations.copy(headerLine = v)) }
            }
            if (cfg.decorations.headerLine) {
                SliderRow("Header font size", "${String.format(Locale.US, "%.1f", cfg.decorations.headerFontSizePt)} pt", cfg.decorations.headerFontSizePt, 5f..12f) { v ->
                    onUpdateConfig { it.copy(decorations = it.decorations.copy(headerFontSizePt = v)) }
                }
            }
            SwitchRow("Slides notes lines", "Ruled writing area beside each page", cfg.decorations.slidesNotesSpace) { v ->
                onUpdateConfig { it.copy(decorations = it.decorations.copy(slidesNotesSpace = v)) }
            }
            SwitchRow("Include PDF bookmarks", "Add sheet jump outline", cfg.decorations.embedBookmarks) { v ->
                onUpdateConfig { it.copy(decorations = it.decorations.copy(embedBookmarks = v)) }
            }
        }

        // Image options for tiny print
        SectionCard(title = "Tiny print quality") {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                MicroColorMode.entries.forEach { mode ->
                    FilterChip(
                        selected = cfg.imageOptions.colorMode == mode,
                        onClick = { onUpdateConfig { it.copy(imageOptions = it.imageOptions.copy(colorMode = mode)) } },
                        label = { Text(mode.label) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }
            SwitchRow(
                title = "Boost contrast",
                subtitle = "Darken text & lighten grey backgrounds",
                checked = cfg.imageOptions.boostContrast,
                onCheckedChange = { v -> onUpdateConfig { it.copy(imageOptions = it.imageOptions.copy(boostContrast = v)) } }
            )
            SwitchRow(
                title = "Sharpen tiny text",
                subtitle = "High-DPI render with unsharp mask",
                checked = cfg.imageOptions.sharpenTinyText,
                onCheckedChange = { v -> onUpdateConfig { it.copy(imageOptions = it.imageOptions.copy(sharpenTinyText = v)) } }
            )
            if (cfg.imageOptions.sharpenTinyText) {
                SliderRow("Sharpness DPI", "${cfg.imageOptions.sharpenDpi} DPI", cfg.imageOptions.sharpenDpi.toFloat(), 400f..600f) { v ->
                    onUpdateConfig { it.copy(imageOptions = it.imageOptions.copy(sharpenDpi = v.roundToInt())) }
                }
            }
            Text(
                text = if (cfg.imageOptions.requiresRasterization) {
                    "Raster filter active for crisp tiny print & ink saving."
                } else {
                    "Vector text preserved (sharpest possible PDF)."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

// ───────────────────────────────────────────────────────────────────────────
// STEP 3: SIDES (SINGLE, DUPLEX, MANUAL DUPLEX, BOOKLET, CALIBRATION)
// ───────────────────────────────────────────────────────────────────────────

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MicroNotesSidesStep(
    state: MicroNotesUiState,
    onUpdateConfig: ((MicroNotesConfig) -> MicroNotesConfig) -> Unit,
    onApplyPrinterProfile: (PrinterCalibrationProfile) -> Unit,
    onRequestSavePrinterProfile: () -> Unit,
    onGenerateCalibrationTest: () -> Unit
) {
    val cfg = state.config
    val stats = state.stats

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Output mode: N-up vs Booklet
        SectionCard(title = "Output type") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MicroOutputMode.entries.forEach { mode ->
                    FilterChip(
                        selected = cfg.outputMode == mode,
                        onClick = { onUpdateConfig { it.copy(outputMode = mode) } },
                        label = { Text(mode.label) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }
            if (cfg.outputMode == MicroOutputMode.BOOKLET) {
                stats?.bookletInstruction?.let { instruction ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            instruction,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
                SliderRow(
                    label = "Booklet creep shift",
                    valueText = "${String.format(Locale.US, "%.2f", cfg.bookletCreepMmPerSheet)} mm/sheet",
                    value = cfg.bookletCreepMmPerSheet,
                    range = 0f..1.5f
                ) { v ->
                    onUpdateConfig { it.copy(bookletCreepMmPerSheet = v) }
                }
                Text(
                    "Compensates for inner folded sheets pushing slightly outward in thick booklets.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Sides / Duplex
        SectionCard(title = "Printing sides") {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                MicroDuplexMode.entries.forEach { mode ->
                    FilterChip(
                        selected = cfg.duplexMode == mode,
                        onClick = { onUpdateConfig { it.copy(duplexMode = mode) } },
                        label = { Text(mode.label) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }
            if (stats != null && stats.flipExplanation.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        stats.flipExplanation,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            if (cfg.duplexMode == MicroDuplexMode.MANUAL_DUPLEX) {
                Text("Flip edge when reinserting stack:", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = cfg.manualFlipEdge != MicroDuplexMode.SHORT_EDGE,
                        onClick = { onUpdateConfig { it.copy(manualFlipEdge = MicroDuplexMode.LONG_EDGE) } },
                        label = { Text("Long edge") },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                    FilterChip(
                        selected = cfg.manualFlipEdge == MicroDuplexMode.SHORT_EDGE,
                        onClick = { onUpdateConfig { it.copy(manualFlipEdge = MicroDuplexMode.SHORT_EDGE) } },
                        label = { Text("Short edge") },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
                SwitchRow(
                    title = "Face-up output tray",
                    subtitle = "Toggle if your printer drops sheets face-up (controls reverse order)",
                    checked = cfg.manualFaceUpFeed,
                    onCheckedChange = { v -> onUpdateConfig { it.copy(manualFaceUpFeed = v) } }
                )
            }

            if (state.sources.size > 1 && cfg.outputMode == MicroOutputMode.N_UP) {
                SwitchRow(
                    title = "Start each PDF on a new sheet",
                    subtitle = "Keeps combined chapters separated neatly",
                    checked = cfg.startEachDocOnFreshSheet,
                    onCheckedChange = { v -> onUpdateConfig { it.copy(startEachDocOnFreshSheet = v) } }
                )
            }
        }

        // Duplex calibration & printer profiles
        if (cfg.duplexMode != MicroDuplexMode.SINGLE_SIDED || cfg.outputMode == MicroOutputMode.BOOKLET) {
            SectionCard(title = "Duplex alignment & printer profiles") {
                if (state.printerProfiles.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        state.printerProfiles.forEach { profile ->
                            FilterChip(
                                selected = cfg.activePrinterProfileName == profile.name,
                                onClick = { onApplyPrinterProfile(profile) },
                                label = { Text(profile.name) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                }
                SliderRow("Front X offset", "${String.format(Locale.US, "%.1f", cfg.frontOffsetXmm)} mm", cfg.frontOffsetXmm, -10f..10f) { v ->
                    onUpdateConfig { it.copy(frontOffsetXmm = v) }
                }
                SliderRow("Front Y offset", "${String.format(Locale.US, "%.1f", cfg.frontOffsetYmm)} mm", cfg.frontOffsetYmm, -10f..10f) { v ->
                    onUpdateConfig { it.copy(frontOffsetYmm = v) }
                }
                SliderRow("Back X offset", "${String.format(Locale.US, "%.1f", cfg.backOffsetXmm)} mm", cfg.backOffsetXmm, -10f..10f) { v ->
                    onUpdateConfig { it.copy(backOffsetXmm = v) }
                }
                SliderRow("Back Y offset", "${String.format(Locale.US, "%.1f", cfg.backOffsetYmm)} mm", cfg.backOffsetYmm, -10f..10f) { v ->
                    onUpdateConfig { it.copy(backOffsetYmm = v) }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onGenerateCalibrationTest,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("micro_calibration_button")
                    ) {
                        Icon(Icons.Outlined.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Test page", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onRequestSavePrinterProfile,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Outlined.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Save printer", maxLines = 1)
                    }
                }
            }
        }
    }
}

// ───────────────────────────────────────────────────────────────────────────
// STEP 4: OUTPUT
// ───────────────────────────────────────────────────────────────────────────

@Composable
fun MicroNotesOutputStep(
    state: MicroNotesUiState,
    outputName: String,
    onCostPerSheetChange: (Double) -> Unit,
    onSavePdf: () -> Unit,
    onPrint: () -> Unit,
    onShare: () -> Unit,
    onExportManualFronts: () -> Unit,
    onExportManualBacks: () -> Unit
) {
    val stats = state.stats
    var costText by remember(state.costPerSheet) {
        mutableStateOf(if (state.costPerSheet > 0.0) String.format(Locale.US, "%.2f", state.costPerSheet) else "")
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionCard(title = "Summary") {
            if (stats != null) {
                Text(
                    stats.summaryLine,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "Paper: ${state.config.paperSize.label} (${stats.sheetWidthMm.roundToInt()}×${stats.sheetHeightMm.roundToInt()} mm) • Cell: ${stats.cellWidthMm.roundToInt()}×${stats.cellHeightMm.roundToInt()} mm",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (state.costPerSheet > 0.0 && stats.estimatedCostSaving > 0.0) {
                    Text(
                        "Estimated saving: ${String.format(Locale.US, "%.2f", stats.estimatedCostSaving)} per copy",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            } else {
                Text("Select at least one PDF in Step 1 to generate micro notes.")
            }

            OutlinedTextField(
                value = costText,
                onValueChange = { raw ->
                    costText = raw
                    onCostPerSheetChange(raw.toDoubleOrNull() ?: 0.0)
                },
                label = { Text("Cost per sheet (optional, for savings)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.Description, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                Text(
                    outputName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        SectionCard(title = "Export & print") {
            Button(
                onClick = onSavePdf,
                enabled = state.sheets.isNotEmpty() && !state.isBusy,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
                    .testTag("micro_save_pdf_button")
            ) {
                Icon(Icons.Outlined.Save, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("Save as PDF")
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onPrint,
                    enabled = state.sheets.isNotEmpty() && !state.isBusy,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("micro_print_button")
                ) {
                    Icon(Icons.Outlined.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Print")
                }
                OutlinedButton(
                    onClick = onShare,
                    enabled = state.sheets.isNotEmpty() && !state.isBusy,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("micro_share_button")
                ) {
                    Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Share")
                }
            }

            if (state.config.duplexMode == MicroDuplexMode.MANUAL_DUPLEX) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                Text(
                    "Manual duplex 2-part export",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onExportManualFronts,
                        enabled = state.sheets.isNotEmpty() && !state.isBusy,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("micro_manual_fronts_button")
                    ) {
                        Text("Part 1: Fronts", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onExportManualBacks,
                        enabled = state.sheets.isNotEmpty() && !state.isBusy,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("micro_manual_backs_button")
                    ) {
                        Text("Part 2: Backs", maxLines = 1)
                    }
                }
            }

            if (state.config.duplexMode != MicroDuplexMode.SINGLE_SIDED) {
                Text(
                    "Tip: In the system print dialog, choose matching flip edge (long or short edge). This PDF already rotates back sides correctly so they won't double-flip.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                "Everything runs offline on your device. No files are uploaded.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

// ───────────────────────────────────────────────────────────────────────────
// SHARED SMALL UI HELPERS
// ───────────────────────────────────────────────────────────────────────────

@Composable
private fun SectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            content()
        }
    }
}

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String?,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            Text(
                valueText,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range
        )
    }
}
