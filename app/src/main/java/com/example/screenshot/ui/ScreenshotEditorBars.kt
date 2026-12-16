package com.example.screenshot.ui

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.BlurOn
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.FindReplace
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.FormatColorFill
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Highlight
import androidx.compose.material.icons.filled.HighlightOff
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LooksOne
import androidx.compose.material.icons.filled.MergeType
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.rememberAsyncImagePainter
import com.example.screenshot.model.ScreenshotBackdropStyle
import com.example.screenshot.model.ScreenshotMarkupShapeType
import com.example.screenshot.model.ScreenshotPageState
import com.example.screenshot.model.ScreenshotRedactMode
import com.example.screenshot.model.ScreenshotScriptLanguage
import com.example.screenshot.model.ScreenshotStrokeStyle
import com.example.screenshot.model.ScreenshotToolbarTool
import com.example.screenshot.viewmodel.ScreenshotEditorUiState
import com.example.ui.components.glassBarContainerColor
import com.example.ui.components.glassBarHairlineColor
import java.io.File

private val BrandOrange = Color(0xFFC4501B)

@Composable
fun ScreenshotEditorTopBar(
    state: ScreenshotEditorUiState,
    topGapDp: androidx.compose.ui.unit.Dp,
    isDark: Boolean,
    reduceTransparency: Boolean,
    onBack: () -> Unit,
    onOpenHome: (() -> Unit)?,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onSelectLanguage: (ScreenshotScriptLanguage) -> Unit,
    onDetectText: () -> Unit,
    onOpenExtractText: () -> Unit,
    onToggleFindReplace: () -> Unit,
    onOpenAutoHide: () -> Unit,
    onToggleTextBoxes: () -> Unit,
    onOpenLayers: () -> Unit,
    onOpenExport: () -> Unit
) {
    var langMenuOpen by remember { mutableStateOf(false) }
    val activeLang = state.activePage?.ocrLanguage ?: ScreenshotScriptLanguage.AUTO
    val topSafeInsets = WindowInsets.statusBars.union(WindowInsets.displayCutout)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(glassBarContainerColor(isDark, reduceTransparency))
            .windowInsetsPadding(topSafeInsets.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .padding(top = topGapDp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.minimumInteractiveComponentSize()) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Text(
                text = state.activePage?.sourceDisplayName?.ifBlank { "Screenshot" } ?: "Screenshot Editor",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onUndo, enabled = state.canUndo, modifier = Modifier.minimumInteractiveComponentSize()) {
                Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo")
            }
            IconButton(onClick = onRedo, enabled = state.canRedo, modifier = Modifier.minimumInteractiveComponentSize()) {
                Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "Redo")
            }
            Button(
                onClick = onOpenExport,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier
                    .padding(start = 2.dp, end = 6.dp)
                    .minimumInteractiveComponentSize()
                    .testTag("screenshot_save_export_top_button")
            ) {
                Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Save", maxLines = 1)
            }
        }

        // Secondary OCR, Layers & Privacy action pills
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box {
                FilterChip(
                    selected = activeLang != ScreenshotScriptLanguage.AUTO,
                    onClick = { langMenuOpen = true },
                    leadingIcon = { Icon(Icons.Default.Translate, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text(activeLang.shortLabel, maxLines = 1) }
                )
                DropdownMenu(expanded = langMenuOpen, onDismissRequest = { langMenuOpen = false }) {
                    ScreenshotScriptLanguage.entries.forEach { lang ->
                        DropdownMenuItem(
                            text = { Text(lang.label) },
                            onClick = {
                                langMenuOpen = false
                                onSelectLanguage(lang)
                            }
                        )
                    }
                }
            }
            FilterChip(
                selected = state.isProcessingOcr,
                onClick = onDetectText,
                leadingIcon = { Icon(Icons.Default.DocumentScanner, contentDescription = null, modifier = Modifier.size(16.dp)) },
                label = { Text("Detect text", maxLines = 1) },
                modifier = Modifier.testTag("screenshot_detect_text_chip")
            )
            FilterChip(
                selected = state.showTextBoxes,
                onClick = onToggleTextBoxes,
                leadingIcon = {
                    Icon(
                        if (state.showTextBoxes) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                label = { Text("Show text boxes", maxLines = 1) },
                modifier = Modifier.testTag("screenshot_toggle_boxes_chip")
            )
            FilterChip(
                selected = false,
                onClick = onOpenExtractText,
                leadingIcon = { Icon(Icons.Default.TextFields, contentDescription = null, modifier = Modifier.size(16.dp)) },
                label = { Text("Extract text", maxLines = 1) },
                modifier = Modifier.testTag("screenshot_extract_text_chip")
            )
            FilterChip(
                selected = state.findReplaceVisible,
                onClick = onToggleFindReplace,
                leadingIcon = { Icon(Icons.Default.FindReplace, contentDescription = null, modifier = Modifier.size(16.dp)) },
                label = { Text("Find & Replace", maxLines = 1) }
            )
            FilterChip(
                selected = false,
                onClick = onOpenAutoHide,
                leadingIcon = { Icon(Icons.Default.Shield, contentDescription = null, modifier = Modifier.size(16.dp)) },
                label = { Text("Hide sensitive", maxLines = 1) },
                modifier = Modifier.testTag("screenshot_hide_sensitive_chip")
            )
            val layerCount = state.activePage?.layers?.size ?: 0
            FilterChip(
                selected = false,
                onClick = onOpenLayers,
                leadingIcon = { Icon(Icons.Default.Layers, contentDescription = null, modifier = Modifier.size(16.dp)) },
                label = { Text(if (layerCount > 0) "Layers ($layerCount)" else "Layers", maxLines = 1) },
                modifier = Modifier.testTag("screenshot_layers_chip")
            )
            if (onOpenHome != null) {
                FilterChip(
                    selected = false,
                    onClick = onOpenHome,
                    leadingIcon = { Icon(Icons.Default.Home, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text("Home", maxLines = 1) }
                )
            }
        }
        HorizontalDivider(color = glassBarHairlineColor(isDark))
    }
}

@Composable
fun MultiScreenshotStrip(
    pages: List<ScreenshotPageState>,
    activeIndex: Int,
    onSelectPage: (Int) -> Unit,
    onAddMore: () -> Unit,
    onOpenStitch: () -> Unit,
    onOpenInPageComposer: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        LazyRow(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            itemsIndexed(pages, key = { _, p -> p.id }) { idx, page ->
                val isActive = idx == activeIndex
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(if (isActive) 2.dp else 1.dp, if (isActive) BrandOrange else MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .size(width = 46.dp, height = 56.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onSelectPage(idx) }
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        Image(
                            painter = rememberAsyncImagePainter(File(page.sourceFilePath)),
                            contentDescription = "Screenshot ${idx + 1}",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Surface(
                            color = if (isActive) BrandOrange else Color.Black.copy(alpha = 0.65f),
                            shape = CircleShape,
                            modifier = Modifier.align(Alignment.BottomEnd).padding(2.dp)
                        ) {
                            Text(
                                text = "${idx + 1}",
                                color = Color.White,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            )
                        }
                    }
                }
            }
        }
        OutlinedButton(onClick = onAddMore, modifier = Modifier.minimumInteractiveComponentSize()) {
            Icon(Icons.Default.Add, contentDescription = "Add screenshot", modifier = Modifier.size(16.dp))
        }
        if (pages.size >= 2) {
            Button(
                onClick = onOpenStitch,
                modifier = Modifier.minimumInteractiveComponentSize().testTag("screenshot_stitch_button")
            ) {
                Icon(Icons.Default.MergeType, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Stitch")
            }
        }
        OutlinedButton(onClick = onOpenInPageComposer, modifier = Modifier.minimumInteractiveComponentSize()) {
            Icon(Icons.Default.GridView, contentDescription = "Page Composer", modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
fun ScreenshotFindReplaceBar(
    state: ScreenshotEditorUiState,
    onQueryChange: (String) -> Unit,
    onReplaceChange: (String) -> Unit,
    onToggleMatchCase: () -> Unit,
    onToggleWholeWord: () -> Unit,
    onPrevMatch: () -> Unit,
    onNextMatch: () -> Unit,
    onReplaceSingle: () -> Unit,
    onReplaceAll: () -> Unit,
    onClose: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        tonalElevation = 4.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = state.findQuery,
                    onValueChange = onQueryChange,
                    label = { Text("Find") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = state.replaceQuery,
                    onValueChange = onReplaceChange,
                    label = { Text("Replace") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onClose) {
                    Icon(Icons.Default.Close, contentDescription = "Close find and replace")
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val countLabel = if (state.matchingBlockIds.isEmpty()) "0/0" else "${state.currentMatchIndex + 1}/${state.matchingBlockIds.size}"
                Text(countLabel, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                IconButton(onClick = onPrevMatch, enabled = state.matchingBlockIds.isNotEmpty()) {
                    Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Previous match")
                }
                IconButton(onClick = onNextMatch, enabled = state.matchingBlockIds.isNotEmpty()) {
                    Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Next match")
                }
                FilterChip(selected = state.matchCase, onClick = onToggleMatchCase, label = { Text("Aa") })
                FilterChip(selected = state.wholeWord, onClick = onToggleWholeWord, label = { Text("Word") })
                OutlinedButton(onClick = onReplaceSingle, enabled = state.matchingBlockIds.isNotEmpty()) { Text("Replace") }
                Button(onClick = onReplaceAll, enabled = state.matchingBlockIds.isNotEmpty()) { Text("Replace all") }
            }
        }
    }
}

@Composable
fun ScreenshotInlineTextEditBar(
    textValue: String,
    canStyleLayer: Boolean,
    canDuplicate: Boolean,
    onTextChange: (String) -> Unit,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    onOpenStyleSheet: () -> Unit,
    onDuplicate: () -> Unit,
    onDeleteInpaint: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.98f),
        shadowElevation = 8.dp,
        modifier = Modifier.fillMaxWidth().imePadding()
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (canStyleLayer) {
                    FilterChip(
                        selected = false,
                        onClick = onOpenStyleSheet,
                        leadingIcon = { Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("Font / Style") }
                    )
                }
                if (canDuplicate) {
                    FilterChip(
                        selected = false,
                        onClick = onDuplicate,
                        leadingIcon = { Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("Duplicate") }
                    )
                }
                FilterChip(
                    selected = false,
                    onClick = onDeleteInpaint,
                    leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text("Erase text") }
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = textValue,
                    onValueChange = onTextChange,
                    label = { Text("Edit text in screenshot") },
                    modifier = Modifier.weight(1f).testTag("screenshot_inline_edit_field")
                )
                IconButton(onClick = onCancel, modifier = Modifier.minimumInteractiveComponentSize()) {
                    Icon(Icons.Default.Close, contentDescription = "Cancel edit")
                }
                Button(
                    onClick = onConfirm,
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("screenshot_inline_confirm_button")
                ) {
                    Icon(Icons.Default.Check, contentDescription = "Confirm text replacement")
                }
            }
        }
    }
}

@Composable
fun ScreenshotBottomToolbar(
    state: ScreenshotEditorUiState,
    eraserMode: Boolean,
    isDark: Boolean,
    reduceTransparency: Boolean,
    onSelectTool: (ScreenshotToolbarTool) -> Unit,
    onToggleEraser: () -> Unit,
    onToggleMultiSelect: () -> Unit,
    onSelectAllText: () -> Unit,
    onDeleteSelected: () -> Unit,
    onAddTextQuick: () -> Unit,
    onUpdateToolStyle: (
        color: Long?,
        width: Float?,
        strokeStyle: ScreenshotStrokeStyle?,
        shapeType: ScreenshotMarkupShapeType?,
        redactMode: ScreenshotRedactMode?,
        sticker: String?
    ) -> Unit,
    onRotate90: () -> Unit,
    onFlipH: () -> Unit,
    onFlipV: () -> Unit,
    onResetCrop: () -> Unit,
    onSelectBackdrop: (ScreenshotBackdropStyle) -> Unit
) {
    val swatches = listOf(0xFFC4501BL, 0xFFDC2626L, 0xFF2563EBL, 0xFF16A34AL, 0xFFFDE047L, 0xFF1F1A17L, 0xFFFFFFFFL)
    val stickers = listOf("✅", "❌", "👉", "⬇️", "⚠️", "⭐", "💡", "🔒", "🔥")

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(glassBarContainerColor(isDark, reduceTransparency))
            .navigationBarsPadding()
    ) {
        HorizontalDivider(color = glassBarHairlineColor(isDark))

        // Context-sensitive sub-bar
        when {
            eraserMode -> {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Tap or drag over any added markup to erase it.", style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = onToggleEraser) { Text("Done") }
                }
            }
            state.activeTool == ScreenshotToolbarTool.SELECT || state.activeTool == ScreenshotToolbarTool.TEXT_BOXES -> {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = state.multiSelectMode,
                        onClick = onToggleMultiSelect,
                        leadingIcon = { Icon(Icons.Default.CheckBox, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("Multi / Lasso") }
                    )
                    FilterChip(
                        selected = false,
                        onClick = onSelectAllText,
                        leadingIcon = { Icon(Icons.Default.SelectAll, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("Select all text") }
                    )
                    if (state.selectedBlockIds.isNotEmpty() || state.selectedLayerIds.isNotEmpty()) {
                        FilterChip(
                            selected = true,
                            onClick = onDeleteSelected,
                            leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text("Delete selected") }
                        )
                    }
                }
            }
            state.activeTool == ScreenshotToolbarTool.ADD_TEXT -> {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Tap anywhere on the image or tap New Text:", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    Button(onClick = onAddTextQuick) { Text("Add text box") }
                }
            }
            state.activeTool == ScreenshotToolbarTool.DRAW || state.activeTool == ScreenshotToolbarTool.HIGHLIGHT -> {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (state.activeTool == ScreenshotToolbarTool.DRAW) {
                        ScreenshotStrokeStyle.entries.forEach { st ->
                            FilterChip(
                                selected = state.drawStyle == st,
                                onClick = { onUpdateToolStyle(null, null, st, null, null, null) },
                                label = { Text(st.label) }
                            )
                        }
                        listOf("Thin" to 5f, "Med" to 10f, "Thick" to 18f).forEach { (lbl, px) ->
                            FilterChip(
                                selected = kotlin.math.abs(state.drawStrokeWidthPx - px) < 2f,
                                onClick = { onUpdateToolStyle(null, px, null, null, null, null) },
                                label = { Text(lbl) }
                            )
                        }
                    }
                    swatches.forEach { argb ->
                        val activeCol = if (state.activeTool == ScreenshotToolbarTool.HIGHLIGHT) state.highlightColorArgb else state.drawColorArgb
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(Color(argb))
                                .border(if (activeCol == argb) 2.5.dp else 1.dp, if (activeCol == argb) BrandOrange else MaterialTheme.colorScheme.outline, CircleShape)
                                .clickable { onUpdateToolStyle(argb, null, null, null, null, null) }
                        )
                    }
                }
            }
            state.activeTool == ScreenshotToolbarTool.SHAPE -> {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ScreenshotMarkupShapeType.entries.forEach { sh ->
                        FilterChip(
                            selected = state.shapeType == sh,
                            onClick = { onUpdateToolStyle(null, null, null, sh, null, null) },
                            label = { Text(sh.label) }
                        )
                    }
                }
            }
            state.activeTool == ScreenshotToolbarTool.STICKER -> {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    stickers.forEach { em ->
                        FilterChip(
                            selected = state.selectedStickerEmoji == em,
                            onClick = { onUpdateToolStyle(null, null, null, null, null, em) },
                            label = { Text(em) }
                        )
                    }
                }
            }
            state.activeTool == ScreenshotToolbarTool.BLUR_REDACT -> {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ScreenshotRedactMode.entries.forEach { mode ->
                        FilterChip(
                            selected = state.redactMode == mode,
                            onClick = { onUpdateToolStyle(null, null, null, null, mode, null) },
                            label = { Text(mode.label) }
                        )
                    }
                }
            }
            state.activeTool == ScreenshotToolbarTool.CROP -> {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(onClick = onRotate90) {
                        Icon(Icons.AutoMirrored.Filled.RotateRight, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Rotate 90°")
                    }
                    OutlinedButton(onClick = onFlipH) {
                        Icon(Icons.Default.Flip, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Flip H")
                    }
                    OutlinedButton(onClick = onFlipV) { Text("Flip V") }
                    TextButton(onClick = onResetCrop) { Text("Reset crop") }
                }
            }
            state.activeTool == ScreenshotToolbarTool.FRAME -> {
                val activeBackdrop = state.activePage?.frameSpec?.backdropStyle ?: ScreenshotBackdropStyle.NONE
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ScreenshotBackdropStyle.entries.forEach { st ->
                        FilterChip(
                            selected = activeBackdrop == st,
                            onClick = { onSelectBackdrop(st) },
                            label = { Text(st.label) }
                        )
                    }
                }
            }
        }

        // Scrollable primary tools strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ScreenshotToolbarTool.entries.forEach { tool ->
                val isSelected = !eraserMode && state.activeTool == tool
                val icon = when (tool) {
                    ScreenshotToolbarTool.SELECT -> Icons.Default.OpenWith
                    ScreenshotToolbarTool.TEXT_BOXES -> Icons.Default.AutoFixHigh
                    ScreenshotToolbarTool.ADD_TEXT -> Icons.Default.TextFields
                    ScreenshotToolbarTool.HIGHLIGHT -> Icons.Default.Highlight
                    ScreenshotToolbarTool.DRAW -> Icons.Default.Draw
                    ScreenshotToolbarTool.SHAPE -> Icons.Default.Category
                    ScreenshotToolbarTool.STEP_NUMBER -> Icons.Default.LooksOne
                    ScreenshotToolbarTool.STICKER -> Icons.Default.EmojiEmotions
                    ScreenshotToolbarTool.BLUR_REDACT -> Icons.Default.BlurOn
                    ScreenshotToolbarTool.SPOTLIGHT -> Icons.Default.Search
                    ScreenshotToolbarTool.MAGNIFIER -> Icons.Default.ZoomIn
                    ScreenshotToolbarTool.CROP -> Icons.Default.Crop
                    ScreenshotToolbarTool.FRAME -> Icons.Default.PhoneAndroid
                }
                FilterChip(
                    selected = isSelected,
                    onClick = { onSelectTool(tool) },
                    leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text(tool.label, maxLines = 1) },
                    modifier = Modifier.testTag("screenshot_tool_${tool.name.lowercase()}")
                )
            }
            FilterChip(
                selected = eraserMode,
                onClick = onToggleEraser,
                leadingIcon = { Icon(Icons.Default.HighlightOff, contentDescription = null, modifier = Modifier.size(16.dp)) },
                label = { Text("Eraser", maxLines = 1) },
                modifier = Modifier.testTag("screenshot_tool_eraser")
            )
        }
    }
}
