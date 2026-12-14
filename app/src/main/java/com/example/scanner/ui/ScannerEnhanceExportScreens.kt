package com.example.scanner.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.RotateLeft
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.ArrowBackIosNew
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.TextSnippet
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VerticalSplit
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.BuildConfig
import com.example.scanner.model.AspectPreset
import com.example.scanner.model.ScanFilterType
import com.example.scanner.model.ScanObjectType
import com.example.scanner.model.ScannedPage
import com.example.scanner.model.ScannerStep
import com.example.scanner.viewmodel.ScannerUiState
import com.example.scanner.viewmodel.ScannerViewModel
import com.example.ui.components.AppMessage
import com.example.ui.components.MessageType
import com.example.ui.theme.BurntOrange
import com.example.watermark.PaperlyWatermarkPreviewOverlay
import java.util.Locale
import kotlin.math.min
import kotlin.math.roundToInt

private enum class ReviewDrawerMode {
    NONE,
    FILTERS,
    CROP_ROTATE
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ScannerEnhanceStepScreen(
    uiState: ScannerUiState,
    scannerVm: ScannerViewModel,
    onAddMorePages: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val activePage = uiState.pages.getOrNull(uiState.selectedPageIndex)
    var drawerMode by remember { mutableStateOf(ReviewDrawerMode.NONE) }
    var showFineTuneSliders by remember { mutableStateOf(false) }
    var compareMode by remember { mutableStateOf(false) }
    var showAddMenu by remember { mutableStateOf(false) }
    var pageMenuIndex by remember { mutableStateOf<Int?>(null) }
    var showDebugDialog by remember { mutableStateOf(false) }

    val galleryPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia()
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            scannerVm.onGalleryImagesPicked(uris, forceDirectToReview = true)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    val typeSuffix = activePage?.detectedObjectType
                        ?.takeIf { it != ScanObjectType.UNKNOWN }
                        ?.let { " • ${it.label}" }
                        .orEmpty()
                    Text(
                        text = if (uiState.pages.isEmpty()) "Review scan"
                        else "Page ${uiState.selectedPageIndex + 1} of ${uiState.pages.size}$typeSuffix",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.minimumInteractiveComponentSize()) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to camera")
                    }
                },
                actions = {
                    if (activePage != null && BuildConfig.DEBUG) {
                        IconButton(
                            onClick = {
                                if (activePage.debugData == null) {
                                    scannerVm.rebuildDebugDataForSelectedPage()
                                }
                                showDebugDialog = true
                            },
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("review_debug_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.BugReport,
                                contentDescription = "Open scan pipeline debug",
                                tint = BurntOrange
                            )
                        }
                    }
                    if (activePage != null) {
                        IconButton(
                            onClick = { compareMode = !compareMode },
                            modifier = Modifier.minimumInteractiveComponentSize().testTag("review_compare_toggle")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Compare,
                                contentDescription = if (compareMode) "Hide before/after comparison" else "Compare before and after",
                                tint = if (compareMode) BurntOrange else MaterialTheme.colorScheme.onSurface
                            )
                        }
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
        ) {
            if (uiState.restoredSessionNotice) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Restored your previous unfinished scan",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { scannerVm.dismissRestoredSessionNotice() },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Dismiss notice", modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }

            if (uiState.isApplyingFilter || uiState.isExtractingOcrText) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            // Main Flattened Result Preview (edge-to-edge fit-width, watermark strictly inside page bounds,
            // floating Re-crop & Delete in top corners cleanly separated from watermark & each other)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                    .padding(vertical = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                if (compareMode) {
                    BeforeAfterComparisonView(
                        before = uiState.enhanceBeforeBitmap,
                        after = uiState.enhanceAfterBitmap,
                        showWatermarkPreview = uiState.exportOptions.applyWatermark
                    )
                } else {
                    ZoomableScanResultView(
                        bitmap = uiState.enhanceAfterBitmap,
                        showWatermarkPreview = uiState.exportOptions.applyWatermark
                    )
                }

                // Floating Re-crop (TopStart), Delete (TopEnd), and optional Book/ID contextual pill on a clean second row
                if (activePage != null) {
                    val isBookSpread = activePage.detectedObjectType == ScanObjectType.BOOK && activePage.widthPx > activePage.heightPx
                    val canCombineId = uiState.pages.size >= 2 &&
                        uiState.selectedPageIndex < uiState.pages.lastIndex &&
                        (activePage.detectedObjectType == ScanObjectType.ID_CARD ||
                            uiState.pages[uiState.selectedPageIndex + 1].detectedObjectType == ScanObjectType.ID_CARD)

                    Column(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                color = Color.Black.copy(alpha = 0.72f),
                                shape = RoundedCornerShape(99.dp),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.24f)),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(99.dp))
                                    .clickable { scannerVm.openCropReviewForExistingPage(uiState.selectedPageIndex) }
                                    .minimumInteractiveComponentSize()
                                    .testTag("review_floating_recrop_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(Icons.Default.Crop, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                    Text("Re-crop", color = Color.White, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                                }
                            }

                            Surface(
                                color = Color.Black.copy(alpha = 0.72f),
                                shape = RoundedCornerShape(99.dp),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.24f)),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(99.dp))
                                    .clickable { scannerVm.deletePage(uiState.selectedPageIndex) }
                                    .minimumInteractiveComponentSize()
                                    .testTag("review_floating_delete_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(Icons.Default.Delete, contentDescription = null, tint = Color(0xFFFF8A80), modifier = Modifier.size(16.dp))
                                    Text("Delete", color = Color.White, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                                }
                            }
                        }

                        if (isBookSpread || canCombineId) {
                            Box(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                Surface(
                                    color = Color.Black.copy(alpha = 0.72f),
                                    shape = RoundedCornerShape(99.dp),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(99.dp))
                                        .clickable {
                                            if (isBookSpread) {
                                                scannerVm.splitSelectedBookSpreadPage()
                                            } else {
                                                scannerVm.composeIdFrontAndBackIntoA4(uiState.selectedPageIndex)
                                            }
                                        }
                                        .minimumInteractiveComponentSize()
                                        .testTag("review_contextual_split_combine_pill")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isBookSpread) Icons.Default.VerticalSplit else Icons.Default.Badge,
                                            contentDescription = null,
                                            tint = BurntOrange,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = if (isBookSpread) "Split 2-page spread" else "Combine ID Front & Back (A4)",
                                            color = Color.White,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Expandable Filters & Fine-Tune Drawer OR Crop & Rotate Drawer
            AnimatedVisibility(visible = drawerMode == ReviewDrawerMode.FILTERS && activePage != null) {
                val p = activePage!!.filterParams
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Visual Filter Thumbnail Strip
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(horizontal = 2.dp)
                        ) {
                            items(ScanFilterType.entries.size) { idx ->
                                val preset = ScanFilterType.entries[idx]
                                val thumb = uiState.filterThumbnails[preset]
                                val selected = p.filterType == preset
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .width(62.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            scannerVm.updateFilterParams {
                                                it.copy(
                                                    filterType = preset,
                                                    enhanceEnabled = preset != ScanFilterType.ORIGINAL
                                                )
                                            }
                                        }
                                        .padding(2.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(54.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .border(
                                                width = if (selected) 2.dp else 1.dp,
                                                color = if (selected) BurntOrange else MaterialTheme.colorScheme.outlineVariant,
                                                shape = RoundedCornerShape(8.dp)
                                            )
                                            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (thumb != null && !thumb.isRecycled) {
                                            Image(
                                                bitmap = thumb.asImageBitmap(),
                                                contentDescription = preset.label,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        } else {
                                            Text(preset.label.take(3), style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                    Spacer(Modifier.height(3.dp))
                                    Text(
                                        text = preset.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                        color = if (selected) BurntOrange else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FilterChip(
                                selected = showFineTuneSliders,
                                onClick = { showFineTuneSliders = !showFineTuneSliders },
                                leadingIcon = { Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                label = { Text("Adjust") }
                            )
                            FilterChip(
                                selected = p.dewarpCurved,
                                onClick = { scannerVm.updateFilterParams { it.copy(dewarpCurved = !it.dewarpCurved) } },
                                label = { Text("Flatten curve") }
                            )
                            FilterChip(
                                selected = false,
                                onClick = {
                                    scannerVm.extractOcrTextForSelectedPage { txt ->
                                        if (txt.isBlank()) {
                                            AppMessage.show(MessageType.INFO, "No readable text found on this page")
                                        } else {
                                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                            cm.setPrimaryClip(ClipData.newPlainText("Scanned Text", txt))
                                            AppMessage.show(MessageType.INFO, "Copied OCR text to clipboard")
                                        }
                                    }
                                },
                                leadingIcon = { Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                label = { Text("Copy Text") }
                            )
                            if (uiState.pages.size > 1) {
                                FilterChip(
                                    selected = false,
                                    onClick = { scannerVm.applyCurrentFilterToAllPages() },
                                    leadingIcon = { Icon(Icons.Default.DoneAll, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                    label = { Text("Apply to all") }
                                )
                            }
                        }

                        AnimatedVisibility(visible = showFineTuneSliders) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 190.dp)
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                SliderRow("Brightness", p.brightness, -0.4f..0.4f) { v ->
                                    scannerVm.updateFilterParams { it.copy(brightness = v) }
                                }
                                SliderRow("Contrast", p.contrast, 0.6f..1.8f) { v ->
                                    scannerVm.updateFilterParams { it.copy(contrast = v) }
                                }
                                SliderRow("Sharpness", p.sharpness, 0f..1f) { v ->
                                    scannerVm.updateFilterParams { it.copy(sharpness = v) }
                                }
                                SliderRow("Shadow clean", p.shadowRemoval, 0f..1f) { v ->
                                    scannerVm.updateFilterParams { it.copy(shadowRemoval = v) }
                                }
                                if (p.filterType == ScanFilterType.BW_DOCUMENT) {
                                    SliderRow("Ink weight", p.strokeThickness, -1f..1f) { v ->
                                        scannerVm.updateFilterParams { it.copy(strokeThickness = v) }
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text("Denoise", style = MaterialTheme.typography.bodySmall)
                                        Spacer(Modifier.width(8.dp))
                                        Switch(
                                            checked = p.denoise,
                                            onCheckedChange = { v -> scannerVm.updateFilterParams { it.copy(denoise = v) } }
                                        )
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text("Auto De-skew", style = MaterialTheme.typography.bodySmall)
                                        Spacer(Modifier.width(8.dp))
                                        Switch(
                                            checked = p.deskew,
                                            onCheckedChange = { v -> scannerVm.updateFilterParams { it.copy(deskew = v) } }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(visible = drawerMode == ReviewDrawerMode.CROP_ROTATE && activePage != null) {
                val p = activePage!!.filterParams
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { scannerVm.rotateSelectedPage(-90) },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.AutoMirrored.Filled.RotateLeft, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Left 90°")
                            }
                            OutlinedButton(
                                onClick = { scannerVm.rotateSelectedPage(90) },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.AutoMirrored.Filled.RotateRight, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Right 90°")
                            }
                            OutlinedButton(
                                onClick = { scannerVm.updateFilterParams { it.copy(flipHorizontal = !it.flipHorizontal) } },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Default.Flip, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Flip H")
                            }
                            OutlinedButton(
                                onClick = { scannerVm.openCropReviewForExistingPage(uiState.selectedPageIndex) },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Default.Crop, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Edit corners")
                            }
                        }
                        SliderRow(
                            label = "Straighten ${String.format(Locale.US, "%+.0f°", p.freeRotateDegrees)}",
                            value = p.freeRotateDegrees,
                            range = -15f..15f
                        ) { deg ->
                            scannerVm.updateFilterParams { it.copy(freeRotateDegrees = deg.roundToInt().toFloat()) }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            AspectPreset.entries.forEach { preset ->
                                FilterChip(
                                    selected = activePage.aspectPreset == preset,
                                    onClick = { scannerVm.updateSelectedPageAspectPreset(preset) },
                                    label = { Text(preset.label, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                    }
                }
            }

            // Google-Files-style Bottom Action Chips: Enhance | Filters | Crop and rotate
            if (activePage != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val enhanceOn = activePage.filterParams.enhanceEnabled
                    FilterChip(
                        selected = enhanceOn,
                        onClick = { scannerVm.toggleSelectedPageEnhance() },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = BurntOrange.copy(alpha = 0.18f),
                            selectedLabelColor = BurntOrange,
                            selectedLeadingIconColor = BurntOrange
                        ),
                        leadingIcon = { Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("Enhance", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("review_chip_enhance")
                    )
                    FilterChip(
                        selected = drawerMode == ReviewDrawerMode.FILTERS,
                        onClick = {
                            drawerMode = if (drawerMode == ReviewDrawerMode.FILTERS) ReviewDrawerMode.NONE else ReviewDrawerMode.FILTERS
                        },
                        leadingIcon = { Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("Filters", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("review_chip_filters")
                    )
                    FilterChip(
                        selected = drawerMode == ReviewDrawerMode.CROP_ROTATE,
                        onClick = {
                            drawerMode = if (drawerMode == ReviewDrawerMode.CROP_ROTATE) ReviewDrawerMode.NONE else ReviewDrawerMode.CROP_ROTATE
                        },
                        leadingIcon = { Icon(Icons.Default.Crop, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("Crop & rotate", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        modifier = Modifier.weight(1.15f).minimumInteractiveComponentSize().testTag("review_chip_crop_rotate")
                    )
                }
            }

            HorizontalDivider()

            // Multi-Page Thumbnail Strip + Add Page Menu (Camera / Gallery)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box {
                    OutlinedButton(
                        onClick = { showAddMenu = true },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("enhance_add_page_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Add page", modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Add page", maxLines = 1, softWrap = false)
                    }
                    DropdownMenu(
                        expanded = showAddMenu,
                        onDismissRequest = { showAddMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Scan with camera") },
                            leadingIcon = { Icon(Icons.Default.AddAPhoto, contentDescription = null) },
                            onClick = {
                                showAddMenu = false
                                onAddMorePages()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Import from gallery") },
                            leadingIcon = { Icon(Icons.Default.PhotoLibrary, contentDescription = null) },
                            onClick = {
                                showAddMenu = false
                                galleryPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            }
                        )
                    }
                }

                LazyRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    itemsIndexed(uiState.pages, key = { _, p -> p.id }) { idx, page ->
                        Box {
                            PageStripThumb(
                                index = idx,
                                page = page,
                                selected = idx == uiState.selectedPageIndex,
                                onClick = { scannerVm.selectPage(idx) },
                                onLongClick = { pageMenuIndex = idx }
                            )
                            DropdownMenu(
                                expanded = pageMenuIndex == idx,
                                onDismissRequest = { pageMenuIndex = null }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Duplicate page") },
                                    onClick = {
                                        pageMenuIndex = null
                                        scannerVm.duplicatePage(idx)
                                    }
                                )
                                if (idx > 0) {
                                    DropdownMenuItem(
                                        text = { Text("Move earlier") },
                                        leadingIcon = { Icon(Icons.Default.ArrowBackIosNew, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                        onClick = {
                                            pageMenuIndex = null
                                            scannerVm.movePage(idx, idx - 1)
                                        }
                                    )
                                }
                                if (idx < uiState.pages.lastIndex) {
                                    DropdownMenuItem(
                                        text = { Text("Move later") },
                                        leadingIcon = { Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                        onClick = {
                                            pageMenuIndex = null
                                            scannerVm.movePage(idx, idx + 1)
                                        }
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text("Delete page", color = MaterialTheme.colorScheme.error) },
                                    leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                                    onClick = {
                                        pageMenuIndex = null
                                        scannerVm.deletePage(idx)
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // Bottom Google-Files-style Discard Scan + Next bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = { scannerVm.forceAskDiscardDialog() },
                    modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("review_discard_button")
                ) {
                    Text("Discard scan", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Button(
                    onClick = { scannerVm.navigateToStep(ScannerStep.EXPORT) },
                    enabled = uiState.pages.isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(containerColor = BurntOrange),
                    modifier = Modifier.weight(1.2f).minimumInteractiveComponentSize().testTag("enhance_export_button")
                ) {
                    Text("Next", fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(6.dp))
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
                }
            }
        }
    }

    if (showDebugDialog && BuildConfig.DEBUG) {
        ScanPipelineDebugDialog(
            debugData = activePage?.debugData,
            onRefresh = { scannerVm.rebuildDebugDataForSelectedPage() },
            onDismiss = { showDebugDialog = false }
        )
    }
}

@Composable
private fun ZoomableScanResultView(
    bitmap: Bitmap?,
    showWatermarkPreview: Boolean
) {
    if (bitmap == null || bitmap.isRecycled) {
        Text("Rendering crisp scan...", color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    var scale by remember(bitmap) { mutableFloatStateOf(1f) }
    var pan by remember(bitmap) { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    val density = LocalDensity.current

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(bitmap) {
                detectTapGestures(
                    onDoubleTap = {
                        if (scale > 1.05f) {
                            scale = 1f
                            pan = androidx.compose.ui.geometry.Offset.Zero
                        } else {
                            scale = 2.2f
                        }
                    }
                )
            }
            .pointerInput(bitmap) {
                detectTransformGestures { _, panChange, zoomChange, _ ->
                    val nextScale = (scale * zoomChange).coerceIn(1f, 4f)
                    scale = nextScale
                    pan = if (nextScale <= 1.02f) {
                        androidx.compose.ui.geometry.Offset.Zero
                    } else {
                        androidx.compose.ui.geometry.Offset(
                            x = (pan.x + panChange.x).coerceIn(-600f, 600f),
                            y = (pan.y + panChange.y).coerceIn(-800f, 800f)
                        )
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        val availW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val availH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        val bmpW = bitmap.width.toFloat().coerceAtLeast(1f)
        val bmpH = bitmap.height.toFloat().coerceAtLeast(1f)
        val fitScale = min(availW / bmpW, availH / bmpH)
        val fittedW = with(density) { (bmpW * fitScale).toDp() }
        val fittedH = with(density) { (bmpH * fitScale).toDp() }

        Box(
            modifier = Modifier
                .size(fittedW, fittedH)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = pan.x
                    translationY = pan.y
                }
                .clip(RoundedCornerShape(6.dp))
                .testTag("review_page_image_bounds")
        ) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = "Cleaned scan preview",
                contentScale = ContentScale.FillBounds,
                modifier = Modifier.fillMaxSize()
            )
            PaperlyWatermarkPreviewOverlay(
                visible = showWatermarkPreview,
                modifier = Modifier.fillMaxSize().testTag("review_watermark_overlay")
            )
        }
    }
}

@Composable
private fun BeforeAfterComparisonView(
    before: Bitmap?,
    after: Bitmap?,
    showWatermarkPreview: Boolean
) {
    var splitFraction by remember { mutableFloatStateOf(0.32f) }
    val density = LocalDensity.current

    if (after == null || after.isRecycled) {
        Text("Rendering preview...", color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectHorizontalDragGestures { change, dragAmount ->
                    change.consume()
                    val w = size.width.toFloat().coerceAtLeast(1f)
                    splitFraction = (splitFraction + dragAmount / w).coerceIn(0.02f, 0.98f)
                }
            },
        contentAlignment = Alignment.Center
    ) {
        val availW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val availH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        val bmpW = after.width.toFloat().coerceAtLeast(1f)
        val bmpH = after.height.toFloat().coerceAtLeast(1f)
        val fitScale = min(availW / bmpW, availH / bmpH)
        val fittedW = with(density) { (bmpW * fitScale).toDp() }
        val fittedH = with(density) { (bmpH * fitScale).toDp() }
        val fittedPxW = bmpW * fitScale
        val lineX = (fittedPxW * splitFraction).roundToInt()

        Box(
            modifier = Modifier
                .size(fittedW, fittedH)
                .clip(RoundedCornerShape(6.dp))
                .testTag("review_page_image_bounds")
        ) {
            Image(
                bitmap = after.asImageBitmap(),
                contentDescription = "Enhanced scan preview",
                contentScale = ContentScale.FillBounds,
                modifier = Modifier.fillMaxSize()
            )

            if (before != null && !before.isRecycled) {
                Image(
                    bitmap = before.asImageBitmap(),
                    contentDescription = "Original scan preview",
                    contentScale = ContentScale.FillBounds,
                    modifier = Modifier
                        .fillMaxSize()
                        .drawWithContent {
                            clipRect(right = size.width * splitFraction) {
                                this@drawWithContent.drawContent()
                            }
                        }
                )
            }

            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .offset { IntOffset(lineX - 2, 0) }
                    .width(2.5.dp)
                    .fillMaxHeight()
                    .background(BurntOrange)
            )

            Surface(
                color = BurntOrange,
                shape = CircleShape,
                shadowElevation = 4.dp,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .offset { IntOffset(lineX - 36, 0) }
                    .size(28.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text("↔", color = Color.White, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                }
            }

            PaperlyWatermarkPreviewOverlay(
                visible = showWatermarkPreview,
                modifier = Modifier.fillMaxSize().testTag("review_watermark_overlay")
            )

            Surface(
                color = Color.Black.copy(alpha = 0.58f),
                shape = RoundedCornerShape(99.dp),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp)
            ) {
                Text("Before", color = Color.White, style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
            }
            Surface(
                color = BurntOrange.copy(alpha = 0.9f),
                shape = RoundedCornerShape(99.dp),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp)
            ) {
                Text("After", color = Color.White, style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
            }
        }
    }
}

@Composable
private fun SliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(106.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            modifier = Modifier.weight(1f)
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PageStripThumb(
    index: Int,
    page: ScannedPage,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val thumbFile = page.enhancedPreviewFile ?: page.croppedPreviewFile ?: page.rawFile
    Box(
        modifier = Modifier
            .size(width = 48.dp, height = 62.dp)
            .clip(RoundedCornerShape(8.dp))
            .border(
                width = if (selected) 2.5.dp else 1.dp,
                color = if (selected) BurntOrange else MaterialTheme.colorScheme.outlineVariant,
                shape = RoundedCornerShape(8.dp)
            )
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
    ) {
        AsyncImage(
            model = thumbFile,
            contentDescription = "Page ${index + 1}",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Surface(
            color = if (selected) BurntOrange else Color.Black.copy(alpha = 0.65f),
            shape = RoundedCornerShape(bottomEnd = 6.dp),
            modifier = Modifier.align(Alignment.TopStart)
        ) {
            Text(
                text = "${index + 1}",
                color = Color.White,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
            )
        }
    }
}
