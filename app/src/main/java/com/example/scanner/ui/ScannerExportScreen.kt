package com.example.scanner.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CallMerge
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.model.OcrLanguage
import com.example.model.PdfPageSize
import com.example.scanner.model.ExportedScanResult
import com.example.scanner.model.ScanExportFormat
import com.example.scanner.model.ScanQualityPreset
import com.example.scanner.viewmodel.ScannerUiState
import com.example.scanner.viewmodel.ScannerViewModel
import com.example.service.FileHelperService
import com.example.ui.components.AppMessage
import com.example.ui.components.MessageType
import com.example.ui.responsive.ResponsiveLayoutRules
import com.example.ui.theme.BurntOrange
import java.io.File
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScannerExportStepScreen(
    uiState: ScannerUiState,
    scannerVm: ScannerViewModel,
    returnToImagesToPdf: Boolean,
    watermarkEnabled: Boolean,
    onToggleWatermark: (Boolean) -> Unit,
    isGoogleScanSession: Boolean = false,
    onAddMorePages: (() -> Unit)? = null,
    onSaveToDevice: (File, String, String) -> Unit,
    onShareFile: (File, String, String) -> Unit,
    onSendToPdfTool: (File, String, String) -> Unit,
    onSendToMergePdf: (File, String) -> Unit,
    onSendToImagesToPdf: (List<Pair<String, File>>) -> Unit,
    onBackToEnhance: () -> Unit
) {
    val context = LocalContext.current
    val opts = uiState.exportOptions
    var targetSizeInput by remember(opts.targetSizeKb) {
        mutableStateOf(if (opts.targetSizeKb > 0) opts.targetSizeKb.toString() else "")
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Export Scan (${uiState.pages.size} page${if (uiState.pages.size == 1) "" else "s"})",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBackToEnhance, modifier = Modifier.minimumInteractiveComponentSize()) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = if (isGoogleScanSession) "Close scanner" else "Back to review"
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (isGoogleScanSession && uiState.pages.isNotEmpty()) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.testTag("google_scan_export_pages_card")
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Google Scanner Pages",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Kept untouched without Dakhale crop or enhance",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (onAddMorePages != null) {
                                OutlinedButton(
                                    onClick = onAddMorePages,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("google_export_add_pages_button")
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Add pages")
                                }
                            }
                        }

                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            itemsIndexed(uiState.pages, key = { _, p -> p.id }) { idx, page ->
                                val thumbFile = page.enhancedPreviewFile ?: page.croppedPreviewFile ?: page.rawFile
                                Box(
                                    modifier = Modifier
                                        .size(width = 72.dp, height = 96.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .border(
                                            width = 1.dp,
                                            color = MaterialTheme.colorScheme.outlineVariant,
                                            shape = RoundedCornerShape(10.dp)
                                        )
                                ) {
                                    AsyncImage(
                                        model = thumbFile,
                                        contentDescription = "Scanned page ${idx + 1}",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    Surface(
                                        color = Color.Black.copy(alpha = 0.68f),
                                        shape = RoundedCornerShape(bottomEnd = 8.dp),
                                        modifier = Modifier.align(Alignment.TopStart)
                                    ) {
                                        Text(
                                            text = "${idx + 1}",
                                            color = Color.White,
                                            style = MaterialTheme.typography.labelSmall,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                    if (uiState.pages.size > 1) {
                                        Surface(
                                            color = Color.Black.copy(alpha = 0.68f),
                                            shape = RoundedCornerShape(bottomStart = 8.dp),
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .minimumInteractiveComponentSize()
                                                .clickable { scannerVm.deletePage(idx) }
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Close,
                                                contentDescription = "Remove page ${idx + 1}",
                                                tint = Color.White,
                                                modifier = Modifier
                                                    .padding(4.dp)
                                                    .size(14.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            OutlinedTextField(
                value = opts.fileName,
                onValueChange = { name -> scannerVm.updateExportOptions { it.copy(fileName = name) } },
                label = { Text("File name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            // Format Selector (PDF, DOCX, JPG, PNG, TXT)
            Text("Format", style = MaterialTheme.typography.titleSmall)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ScanExportFormat.entries.forEach { fmt ->
                    FilterChip(
                        selected = opts.format == fmt,
                        onClick = { scannerVm.updateExportOptions { it.copy(format = fmt) } },
                        label = { Text(fmt.label) }
                    )
                }
            }

            // Quality Presets (Standard, High, Original) for PDF/JPG/PNG/DOCX
            if (opts.format != ScanExportFormat.TXT) {
                Text("Quality Preset", style = MaterialTheme.typography.titleSmall)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ScanQualityPreset.entries.forEach { preset ->
                        FilterChip(
                            selected = opts.qualityPreset == preset,
                            onClick = { scannerVm.setQualityPreset(preset) },
                            label = { Text(preset.label) }
                        )
                    }
                }
            }

            // PDF Specific Options
            if (opts.format == ScanExportFormat.PDF) {
                Text("PDF Page Size & Margins", style = MaterialTheme.typography.titleSmall)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PdfPageSize.entries.forEach { sz ->
                        FilterChip(
                            selected = opts.pageSize == sz,
                            onClick = { scannerVm.updateExportOptions { it.copy(pageSize = sz) } },
                            label = { Text(sz.label) }
                        )
                    }
                    FilterChip(
                        selected = opts.marginPt == 0f,
                        onClick = {
                            scannerVm.updateExportOptions {
                                it.copy(marginPt = if (it.marginPt == 0f) 18f else 0f)
                            }
                        },
                        label = { Text(if (opts.marginPt == 0f) "No Margins" else "18pt Margin") }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Image Quality: ${opts.quality}%", style = MaterialTheme.typography.labelMedium)
                        Slider(
                            value = opts.quality.toFloat(),
                            onValueChange = { q -> scannerVm.updateExportOptions { it.copy(quality = q.roundToInt()) } },
                            valueRange = 40f..100f
                        )
                    }
                    OutlinedTextField(
                        value = targetSizeInput,
                        onValueChange = { raw ->
                            val clean = raw.filter { it.isDigit() }
                            targetSizeInput = clean
                            scannerVm.updateExportOptions { it.copy(targetSizeKb = clean.toIntOrNull() ?: 0) }
                        },
                        label = { Text("Max KB") },
                        placeholder = { Text("Auto") },
                        singleLine = true,
                        modifier = Modifier.width(104.dp)
                    )
                }
            }

            // OCR Searchable Text Layer (PDF, DOCX, TXT)
            if (opts.format == ScanExportFormat.PDF || opts.format == ScanExportFormat.TXT || opts.format == ScanExportFormat.DOCX) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Make text searchable (OCR)", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "On-device text recognition with zero uploads",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (opts.format == ScanExportFormat.PDF) {
                                Switch(
                                    checked = opts.searchablePdf,
                                    onCheckedChange = { v -> scannerVm.updateExportOptions { it.copy(searchablePdf = v) } }
                                )
                            }
                        }

                        if (opts.format == ScanExportFormat.TXT || opts.format == ScanExportFormat.DOCX || opts.searchablePdf) {
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                OcrLanguage.entries.forEach { lang ->
                                    FilterChip(
                                        selected = opts.ocrLanguage == lang,
                                        onClick = { scannerVm.updateExportOptions { it.copy(ocrLanguage = lang) } },
                                        label = { Text(lang.label) }
                                    )
                                }
                            }
                        }

                        OutlinedButton(
                            onClick = {
                                scannerVm.extractOcrTextForSelectedPage { txt ->
                                    if (txt.isBlank()) {
                                        AppMessage.show(MessageType.INFO, "No readable text found on selected page")
                                    } else {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        cm.setPrimaryClip(ClipData.newPlainText("Scanned Text", txt))
                                        AppMessage.show(MessageType.INFO, "Copied OCR text from selected page")
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Extract & Copy OCR Text")
                        }
                    }
                }
            }

            if (opts.format != ScanExportFormat.TXT) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Made in Dakhale Watermark", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Adds subtle bottom-right badge on exported scans",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = watermarkEnabled,
                            onCheckedChange = onToggleWatermark,
                            modifier = Modifier.testTag("scanner_export_watermark_switch")
                        )
                    }
                }
            }

            // Primary Generate button
            Button(
                onClick = { scannerVm.runExport() },
                colors = ButtonDefaults.buttonColors(containerColor = BurntOrange),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("export_generate_button")
            ) {
                Text("Generate ${opts.format.label}", fontWeight = FontWeight.Bold)
            }

            if (returnToImagesToPdf) {
                OutlinedButton(
                    onClick = {
                        scannerVm.exportAllPagesAsFiles { files ->
                            onSendToImagesToPdf(files)
                        }
                    },
                    modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Send Pages Back to Images to PDF")
                }
            }

            // Exported Result Card (Save & Share)
            val result: ExportedScanResult? = uiState.exportedResult
            if (result != null) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    shape = MaterialTheme.shapes.large
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(result.fileName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            "Ready • ${FileHelperService.formatBytes(result.file.length())}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        val densityFontScale = LocalDensity.current.fontScale
                        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                            val stackActions = ResponsiveLayoutRules.shouldStackSideBySideButtons(
                                availableWidthDp = maxWidth.value,
                                fontScale = densityFontScale,
                                minLabelWidthAt1xDp = 84f,
                                extraChromePerButtonDp = 44f
                            )
                            if (stackActions) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    Button(
                                        onClick = { onSaveToDevice(result.file, result.fileName, result.mimeType) },
                                        modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize()
                                    ) {
                                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Save", maxLines = 1, softWrap = false)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            onShareFile(
                                                result.file,
                                                result.file.extension.ifBlank { opts.format.ext },
                                                result.fileName
                                            )
                                        },
                                        modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize()
                                    ) {
                                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Share", maxLines = 1, softWrap = false)
                                    }
                                }
                            } else {
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                    Button(
                                        onClick = { onSaveToDevice(result.file, result.fileName, result.mimeType) },
                                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize()
                                    ) {
                                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Save", maxLines = 1, softWrap = false)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            onShareFile(
                                                result.file,
                                                result.file.extension.ifBlank { opts.format.ext },
                                                result.fileName
                                            )
                                        },
                                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize()
                                    ) {
                                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Share", maxLines = 1, softWrap = false)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Send Straight Into Dakhale Tools (Edit PDF, Sign PDF, Compress, Protect PDF, Merge)
            Text("Send to Dakhale Tool", style = MaterialTheme.typography.titleSmall)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        scannerVm.updateExportOptions { it.copy(format = ScanExportFormat.PDF) }
                        scannerVm.runExport { res -> onSendToPdfTool(res.file, res.fileName, "EDIT") }
                    },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Edit PDF")
                }
                OutlinedButton(
                    onClick = {
                        scannerVm.updateExportOptions { it.copy(format = ScanExportFormat.PDF) }
                        scannerVm.runExport { res -> onSendToPdfTool(res.file, res.fileName, "SIGN") }
                    },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Default.Draw, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Sign PDF")
                }
                OutlinedButton(
                    onClick = {
                        scannerVm.updateExportOptions { it.copy(format = ScanExportFormat.PDF) }
                        scannerVm.runExport { res -> onSendToPdfTool(res.file, res.fileName, "COMPRESS") }
                    },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Default.Compress, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Compress")
                }
                OutlinedButton(
                    onClick = {
                        scannerVm.updateExportOptions { it.copy(format = ScanExportFormat.PDF) }
                        scannerVm.runExport { res -> onSendToPdfTool(res.file, res.fileName, "PROTECT") }
                    },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Protect PDF")
                }
                OutlinedButton(
                    onClick = {
                        scannerVm.updateExportOptions { it.copy(format = ScanExportFormat.PDF) }
                        scannerVm.runExport { res -> onSendToMergePdf(res.file, res.fileName) }
                    },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Default.CallMerge, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Merge")
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}
