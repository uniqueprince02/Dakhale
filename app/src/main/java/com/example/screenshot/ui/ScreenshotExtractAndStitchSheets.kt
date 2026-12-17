package com.example.screenshot.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.screenshot.engine.TextCleanupAction
import com.example.screenshot.model.ExtractedParagraph
import com.example.screenshot.model.ScreenshotPageState
import com.example.screenshot.model.ScreenshotRedactMode
import com.example.screenshot.model.SensitiveMatch
import kotlin.math.min
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScreenshotExtractTextSheet(
    page: ScreenshotPageState,
    highlightedBlockIds: Set<String>,
    onCleanText: (String, TextCleanupAction) -> String,
    onHighlightBlocksOnCanvas: (List<String>) -> Unit,
    onOpenInTextEditor: (text: String) -> Unit,
    onExportTextDocument: (text: String, ext: String) -> Unit,
    onExportTableDocument: (rows: List<List<String>>, ext: String) -> Unit,
    onShowMessage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val selectedParagraphIds = remember(page.id, page.extractedParagraphs) {
        mutableStateListOf<Int>().apply { addAll(page.extractedParagraphs.map { it.id }) }
    }
    var editedText by remember(page.id, page.extractedParagraphs) {
        mutableStateOf(page.extractedParagraphs.joinToString("\n\n") { it.text })
    }
    var searchInExtract by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    "Extract & Edit Text",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                TextButton(onClick = {
                    if (selectedParagraphIds.size == page.extractedParagraphs.size) {
                        selectedParagraphIds.clear()
                    } else {
                        selectedParagraphIds.clear()
                        selectedParagraphIds.addAll(page.extractedParagraphs.map { it.id })
                    }
                    editedText = page.extractedParagraphs
                        .filter { it.id in selectedParagraphIds }
                        .joinToString("\n\n") { it.text }
                }) {
                    Text(if (selectedParagraphIds.size == page.extractedParagraphs.size) "Unselect all" else "Select all")
                }
            }

            if (page.extractedParagraphs.isEmpty()) {
                Text(
                    "No text detected yet. Tap Detect text in the top bar first.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                OutlinedTextField(
                    value = searchInExtract,
                    onValueChange = { searchInExtract = it },
                    label = { Text("Search inside extracted text") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                // Paragraph reading-order selector (bidirectional highlight with canvas)
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 170.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val filteredParas = if (searchInExtract.isBlank()) {
                        page.extractedParagraphs
                    } else {
                        page.extractedParagraphs.filter { it.text.contains(searchInExtract, ignoreCase = true) }
                    }
                    items(filteredParas, key = { it.id }) { para: ExtractedParagraph ->
                        val checked = para.id in selectedParagraphIds
                        val isLinked = para.blockIds.any { it in highlightedBlockIds }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(
                                1.dp,
                                if (isLinked) Color(0xFF0EA5E9) else MaterialTheme.colorScheme.outlineVariant
                            ),
                            color = if (isLinked) Color(0xFF0EA5E9).copy(alpha = 0.08f) else MaterialTheme.colorScheme.surface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onHighlightBlocksOnCanvas(para.blockIds) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = { now ->
                                        if (now) {
                                            if (para.id !in selectedParagraphIds) selectedParagraphIds.add(para.id)
                                        } else {
                                            selectedParagraphIds.remove(para.id)
                                        }
                                        editedText = page.extractedParagraphs
                                            .filter { it.id in selectedParagraphIds }
                                            .joinToString("\n\n") { it.text }
                                    }
                                )
                                Text(
                                    text = para.text,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                // Cleanup pills
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TextCleanupAction.entries.forEach { action ->
                        FilterChip(
                            selected = false,
                            onClick = { editedText = onCleanText(editedText, action) },
                            label = { Text(action.label) }
                        )
                    }
                }

                OutlinedTextField(
                    value = editedText,
                    onValueChange = { editedText = it },
                    label = { Text("Editable extracted text") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 100.dp, max = 180.dp)
                        .testTag("extract_text_editor_field")
                )

                // Copy / Share / Open in Text Editor / Export TXT-MD-DOCX
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("Extracted text", editedText))
                            onShowMessage("Copied extracted text")
                        },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Copy")
                    }
                    OutlinedButton(
                        onClick = {
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, editedText)
                            }
                            context.startActivity(Intent.createChooser(send, "Share text"))
                        },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Share")
                    }
                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            onOpenInTextEditor(editedText)
                        },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Default.EditNote, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Open in Text Editor")
                    }
                    OutlinedButton(onClick = { onExportTextDocument(editedText, "txt") }) { Text(".TXT") }
                    OutlinedButton(onClick = { onExportTextDocument(editedText, "md") }) { Text(".MD") }
                    OutlinedButton(onClick = { onExportTextDocument(editedText, "docx") }) {
                        Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(".DOCX")
                    }
                }

                // Tables detected section
                if (page.detectedTables.isNotEmpty()) {
                    HorizontalDivider()
                    val firstTable = page.detectedTables.first()
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.TableChart, contentDescription = null, tint = Color(0xFFC4501B))
                        Text(
                            "Detected table (${firstTable.size} rows)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(onClick = {
                            val tsv = firstTable.joinToString("\n") { it.joinToString("\t") }
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("Table", tsv))
                            onShowMessage("Copied table")
                        }) { Text("Copy as table") }
                        OutlinedButton(onClick = { onExportTableDocument(firstTable, "csv") }) { Text("Save CSV") }
                        OutlinedButton(onClick = { onExportTableDocument(firstTable, "xlsx") }) { Text("Save XLSX") }
                    }
                }
            }
            Spacer(Modifier.size(8.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScreenshotSensitiveInfoSheet(
    matches: List<SensitiveMatch>,
    onConfirmHide: (selected: List<SensitiveMatch>, mode: ScreenshotRedactMode) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val selectedIds = remember(matches) {
        mutableStateListOf<String>().apply { addAll(matches.filter { it.isSelected }.map { it.id }) }
    }
    var chosenMode by remember { mutableStateOf(ScreenshotRedactMode.BLUR) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.Shield, contentDescription = null, tint = Color(0xFFC4501B))
                Text(
                    "Auto-hide sensitive info",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                if (matches.isEmpty()) {
                    "No emails, phone numbers, card numbers, URLs, UPI IDs, or labeled names were detected in the current text."
                } else {
                    "Review items to permanently blur, pixelate, or black-redact on export:"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (matches.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ScreenshotRedactMode.entries.forEach { m ->
                        FilterChip(
                            selected = chosenMode == m,
                            onClick = { chosenMode = m },
                            label = { Text(m.label) }
                        )
                    }
                }
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(matches, key = { it.id }) { m ->
                        val checked = m.id in selectedIds
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (checked) selectedIds.remove(m.id) else selectedIds.add(m.id)
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = { now ->
                                        if (now && m.id !in selectedIds) selectedIds.add(m.id)
                                        else if (!now) selectedIds.remove(m.id)
                                    }
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(m.kind.label, style = MaterialTheme.typography.labelSmall, color = Color(0xFFC4501B))
                                    Text(m.matchedText, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                        Text("Cancel")
                    }
                    Button(
                        onClick = {
                            onConfirmHide(matches.filter { it.id in selectedIds }, chosenMode)
                        },
                        enabled = selectedIds.isNotEmpty(),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("confirm_auto_hide_button")
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Hide ${selectedIds.size}")
                    }
                }
            }
            Spacer(Modifier.size(8.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScreenshotStitchSheet(
    pages: List<ScreenshotPageState>,
    onDetectAutoOverlaps: suspend (vertical: Boolean) -> List<Int>,
    onApplyStitch: (vertical: Boolean, overlapsPx: List<Int>) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var vertical by remember { mutableStateOf(true) }
    val overlaps = remember(pages.size) {
        mutableStateListOf<Int>().apply { repeat((pages.size - 1).coerceAtLeast(0)) { add(0) } }
    }

    LaunchedEffect(vertical, pages.size) {
        val detected = onDetectAutoOverlaps(vertical)
        overlaps.clear()
        overlaps.addAll(detected)
    }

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
                "Stitch ${pages.size} screenshots",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                "Dakhale detects overlapping scroll seams automatically. Drag any seam slider to fine-tune.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FilterChip(selected = vertical, onClick = { vertical = true }, label = { Text("Vertical scroll") })
                FilterChip(selected = !vertical, onClick = { vertical = false }, label = { Text("Side-by-side") })
            }

            overlaps.forEachIndexed { idx, curOverlap ->
                val p1 = pages[idx]
                val p2 = pages[idx + 1]
                val maxOv = if (vertical) {
                    (min(p1.sourceHeightPx, p2.sourceHeightPx) / 2).coerceAtLeast(20)
                } else {
                    (min(p1.sourceWidthPx, p2.sourceWidthPx) / 2).coerceAtLeast(20)
                }
                Column {
                    Text(
                        "Seam ${idx + 1} (Screen ${idx + 1} -> ${idx + 2}): ${curOverlap}px overlap",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Slider(
                        value = curOverlap.toFloat().coerceIn(0f, maxOv.toFloat()),
                        onValueChange = { overlaps[idx] = it.roundToInt() },
                        valueRange = 0f..maxOv.toFloat()
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                    Text("Cancel")
                }
                Button(
                    onClick = { onApplyStitch(vertical, overlaps.toList()) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("apply_stitch_button")
                ) {
                    Text("Stitch Now")
                }
            }
            Spacer(Modifier.size(8.dp))
        }
    }
}
