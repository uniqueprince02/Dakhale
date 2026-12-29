package com.example.micronotes.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.ArrowForward
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DragIndicator
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.InsertPageBreak
import androidx.compose.material.icons.outlined.NoteAdd
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.launch
import com.example.micronotes.engine.MicroNotesImpositionEngine
import com.example.micronotes.model.MicroLayoutMode
import com.example.micronotes.model.MicroNotesConfig
import com.example.micronotes.model.MicroOrientation
import com.example.micronotes.model.MicroPageEntry
import com.example.micronotes.model.MicroPreset
import com.example.micronotes.model.MicroScaleMode
import com.example.micronotes.model.PrinterCalibrationProfile
import com.example.micronotes.viewmodel.MicroNotesUiState
import java.util.Locale
import kotlin.math.roundToInt

// ───────────────────────────────────────────────────────────────────────────
// STAGE 1: CLEAN ENTRY (IMPORT PDF OR PHOTOS)
// ───────────────────────────────────────────────────────────────────────────

@Composable
fun MicroNotesEntryPane(
    onImportPdf: () -> Unit,
    onImportPhotos: () -> Unit,
    onOpenConverters: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxSize()
            .padding(20.dp)
    ) {
        Card(
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(containerColor = cs.surfaceContainerLow),
            border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.6f)),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = cs.primaryContainer,
                    modifier = Modifier.size(68.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.GridView,
                            contentDescription = null,
                            tint = cs.onPrimaryContainer,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                }
                Text(
                    text = "MicroNotes",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "Pack 2, 4, 6, 8 or more pages per sheet with aligned front & back printing and pocket booklets.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(4.dp))
                Button(
                    onClick = onImportPdf,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .testTag("micro_entry_import_pdf")
                ) {
                    Icon(Icons.Outlined.PictureAsPdf, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Import PDF", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                }
                OutlinedButton(
                    onClick = onImportPhotos,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .testTag("micro_entry_import_photos")
                ) {
                    Icon(Icons.Outlined.PhotoLibrary, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Import Photos", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                }
                TextButton(
                    onClick = onOpenConverters,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("micro_entry_convert_first")
                ) {
                    Icon(Icons.Outlined.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Convert DOCX / PPTX to PDF first")
                }
                HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.5f))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        Icons.Outlined.VerifiedUser,
                        contentDescription = null,
                        tint = cs.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "100% offline • No ads • No watermarks",
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onSurfaceVariant,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}

// ───────────────────────────────────────────────────────────────────────────
// STAGE 2: VISUAL 2-COLUMN PAGE GRID PICKER
// ───────────────────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MicroNotesPagesGridPane(
    state: MicroNotesUiState,
    isWide: Boolean,
    onChangeFiles: () -> Unit,
    onAddPdf: () -> Unit,
    onAddPhotos: () -> Unit,
    onAddBlankEnd: () -> Unit,
    onApplyRanges: (String, String) -> Unit,
    onBeginDrag: () -> Unit,
    onDragMove: (Int, Int) -> Unit,
    onEndDrag: () -> Unit,
    onMovePage: (Int, Int) -> Unit,
    onRotatePage: (Int) -> Unit,
    onDuplicatePage: (Int) -> Unit,
    onInsertBlankAfter: (Int) -> Unit,
    onRemovePage: (Int) -> Unit,
    onRemovePages: (Set<String>) -> Unit,
    onContinueToStudio: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val autoScrollEdgePx = with(density) { 64.dp.toPx() }
    val autoScrollStepPx = with(density) { 14.dp.toPx() }
    val gridState = rememberLazyGridState()

    var selectedPageIdx by remember { mutableStateOf<Int?>(null) }
    var showAddSheet by remember { mutableStateOf(false) }
    var showRangeEditor by remember { mutableStateOf(false) }
    var multiDeleteMode by remember { mutableStateOf(false) }
    var markedForDelete by remember { mutableStateOf<Set<String>>(emptySet()) }
    var includeText by remember(state.pageRangeInput) { mutableStateOf(state.pageRangeInput) }
    var excludeText by remember(state.excludeRangeInput) { mutableStateOf(state.excludeRangeInput) }

    var draggedItemId by remember { mutableStateOf<String?>(null) }
    var dragOffset by remember { mutableStateOf(Offset.Zero) }

    val latestPages by rememberUpdatedState(state.pages)
    val latestMultiDelete by rememberUpdatedState(multiDeleteMode)
    val latestOnBeginDrag by rememberUpdatedState(onBeginDrag)
    val latestOnDragMove by rememberUpdatedState(onDragMove)
    val latestOnEndDrag by rememberUpdatedState(onEndDrag)

    Column(modifier = modifier.fillMaxSize()) {
        // Compact helper + Add / Change files + Selection count header
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = if (multiDeleteMode) {
                    "Tap unwanted pages to mark them, then tap Delete below."
                } else {
                    "Hold & drag any page to reorder. Tap a page to edit. Tap × to delete."
                },
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (multiDeleteMode) {
                        "${markedForDelete.size} marked to delete"
                    } else {
                        "${state.pages.size} page${if (state.pages.size == 1) "" else "s"} ready"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = if (multiDeleteMode) cs.error else cs.primary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(
                        onClick = { showAddSheet = true },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("micro_grid_add_page")
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Add")
                    }
                    OutlinedButton(
                        onClick = onChangeFiles,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("micro_grid_change_files")
                    ) {
                        Text("Replace")
                    }
                }
            }

            // Quick range + multi-delete chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("all" to "All", "odd" to "Odd", "even" to "Even").forEach { (spec, label) ->
                    FilterChip(
                        selected = !showRangeEditor && !multiDeleteMode && state.pageRangeInput.equals(spec, ignoreCase = true) && state.excludeRangeInput.isBlank(),
                        onClick = {
                            multiDeleteMode = false
                            markedForDelete = emptySet()
                            includeText = spec
                            excludeText = ""
                            showRangeEditor = false
                            onApplyRanges(spec, "")
                        },
                        label = { Text(label) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
                FilterChip(
                    selected = showRangeEditor,
                    onClick = {
                        multiDeleteMode = false
                        markedForDelete = emptySet()
                        showRangeEditor = !showRangeEditor
                    },
                    leadingIcon = { Icon(Icons.Outlined.Tune, null, modifier = Modifier.size(16.dp)) },
                    label = { Text("Range") },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
                FilterChip(
                    selected = multiDeleteMode,
                    onClick = {
                        multiDeleteMode = !multiDeleteMode
                        markedForDelete = emptySet()
                        showRangeEditor = false
                    },
                    leadingIcon = { Icon(Icons.Outlined.DeleteOutline, null, modifier = Modifier.size(16.dp)) },
                    label = { Text(if (multiDeleteMode) "Done" else "Delete many") },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("micro_grid_multi_delete")
                )
            }

            AnimatedVisibility(visible = showRangeEditor) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = includeText,
                            onValueChange = { includeText = it },
                            label = { Text("Pages (1-10, 12)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = excludeText,
                            onValueChange = { excludeText = it },
                            label = { Text("Exclude (3, 7)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Button(
                        onClick = { onApplyRanges(includeText, excludeText) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                    ) {
                        Text("Apply range")
                    }
                }
            }

            if (state.thumbsTotalCount > 0 && state.thumbsLoadedCount < state.thumbsTotalCount) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LinearProgressIndicator(
                        progress = { state.thumbsLoadedCount.toFloat() / state.thumbsTotalCount.coerceAtLeast(1) },
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "Loading ${state.thumbsLoadedCount} of ${state.thumbsTotalCount} pages…",
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onSurfaceVariant
                    )
                }
            }
        }

        // Visual 2-column drag-to-reorder thumbnail grid (3 columns on tablets)
        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Fixed(if (isWide) 3 else 2),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .testTag("micro_page_thumbnail_grid")
                .pointerInput(Unit) {
                    detectDragGesturesAfterLongPress(
                        onDragStart = { startOffset ->
                            if (latestMultiDelete) return@detectDragGesturesAfterLongPress
                            val hit = gridState.layoutInfo.visibleItemsInfo.firstOrNull { item ->
                                item.key != "__add_page__" &&
                                    startOffset.x.toInt() in item.offset.x..(item.offset.x + item.size.width) &&
                                    startOffset.y.toInt() in item.offset.y..(item.offset.y + item.size.height)
                            } ?: return@detectDragGesturesAfterLongPress
                            draggedItemId = hit.key as? String ?: return@detectDragGesturesAfterLongPress
                            dragOffset = Offset.Zero
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            latestOnBeginDrag()
                        },
                        onDrag = { change, dragAmount ->
                            val activeId = draggedItemId ?: return@detectDragGesturesAfterLongPress
                            change.consume()
                            dragOffset += dragAmount

                            val currentInfo = gridState.layoutInfo.visibleItemsInfo
                                .firstOrNull { it.key == activeId }
                                ?: return@detectDragGesturesAfterLongPress
                            val centerX = currentInfo.offset.x + currentInfo.size.width / 2f + dragOffset.x
                            val centerY = currentInfo.offset.y + currentInfo.size.height / 2f + dragOffset.y

                            val target = gridState.layoutInfo.visibleItemsInfo.firstOrNull { item ->
                                item.key != activeId &&
                                    item.key != "__add_page__" &&
                                    centerX in item.offset.x.toFloat()..(item.offset.x + item.size.width).toFloat() &&
                                    centerY in item.offset.y.toFloat()..(item.offset.y + item.size.height).toFloat()
                            }
                            if (target != null) {
                                val fromIdx = latestPages.indexOfFirst { it.id == activeId }
                                val toIdx = latestPages.indexOfFirst { it.id == target.key }
                                if (fromIdx >= 0 && toIdx >= 0 && fromIdx != toIdx) {
                                    dragOffset += Offset(
                                        x = (currentInfo.offset.x - target.offset.x).toFloat(),
                                        y = (currentInfo.offset.y - target.offset.y).toFloat()
                                    )
                                    latestOnDragMove(fromIdx, toIdx)
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            }

                            val vpStart = gridState.layoutInfo.viewportStartOffset.toFloat()
                            val vpEnd = gridState.layoutInfo.viewportEndOffset.toFloat()
                            val scrollDelta = when {
                                centerY < vpStart + autoScrollEdgePx -> -autoScrollStepPx
                                centerY > vpEnd - autoScrollEdgePx -> autoScrollStepPx
                                else -> 0f
                            }
                            if (scrollDelta != 0f) {
                                scope.launch {
                                    gridState.scrollBy(scrollDelta)
                                }
                            }
                        },
                        onDragEnd = {
                            draggedItemId = null
                            dragOffset = Offset.Zero
                            latestOnEndDrag()
                        },
                        onDragCancel = {
                            draggedItemId = null
                            dragOffset = Offset.Zero
                            latestOnEndDrag()
                        }
                    )
                }
        ) {
            itemsIndexed(
                items = state.pages,
                key = { _, entry -> entry.id }
            ) { idx, entry ->
                val isDragging = draggedItemId == entry.id
                val isMarked = entry.id in markedForDelete
                val thumbKey = "${entry.sourceDocId}:${entry.originalPageIndex0}:${entry.extraRotationDeg}"
                val thumb = state.pageThumbnails[thumbKey]
                val seqLabel = if (entry.isBlank) "B" else "${entry.displayPageNumber1.coerceAtLeast(1)}"
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = cs.surfaceContainerHigh,
                    tonalElevation = if (isDragging) 8.dp else 1.dp,
                    shadowElevation = if (isDragging) 12.dp else 0.dp,
                    border = BorderStroke(
                        width = if (isDragging || isMarked) 2.5.dp else 1.dp,
                        color = when {
                            isMarked -> cs.error
                            isDragging -> cs.primary
                            else -> cs.outlineVariant.copy(alpha = 0.55f)
                        }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(0.75f)
                        .zIndex(if (isDragging) 10f else 0f)
                        .then(if (!isDragging) Modifier.animateItem() else Modifier)
                        .graphicsLayer {
                            if (isDragging) {
                                translationX = dragOffset.x
                                translationY = dragOffset.y
                                scaleX = 1.04f
                                scaleY = 1.04f
                                alpha = 0.94f
                            }
                        }
                        .clip(RoundedCornerShape(16.dp))
                        .clickable {
                            if (multiDeleteMode) {
                                markedForDelete = if (isMarked) markedForDelete - entry.id else markedForDelete + entry.id
                            } else {
                                selectedPageIdx = idx
                            }
                        }
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        if (entry.isBlank) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(cs.surfaceContainerLowest)
                            ) {
                                Text(
                                    text = "Blank page",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = cs.onSurfaceVariant
                                )
                            }
                        } else if (thumb != null && !thumb.isRecycled) {
                            Image(
                                bitmap = thumb.asImageBitmap(),
                                contentDescription = "Page $seqLabel",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color.White)
                                    .padding(6.dp)
                            )
                        } else {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.fillMaxSize()
                            ) {
                                CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
                            }
                        }

                        if (isMarked) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(cs.error.copy(alpha = 0.22f))
                            )
                        }

                        // Subtle drag handle hint in top-left corner
                        if (!multiDeleteMode) {
                            Surface(
                                shape = CircleShape,
                                color = Color.Black.copy(alpha = if (isDragging) 0.78f else 0.42f),
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(8.dp)
                                    .size(24.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.Outlined.DragIndicator,
                                        contentDescription = "Hold and drag to reorder page $seqLabel",
                                        tint = Color.White,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }
                        }

                        // Bottom-left sequential page number badge (always 1, 2, 3, 4... in edited order)
                        Surface(
                            shape = CircleShape,
                            color = if (isMarked) cs.error else cs.primary,
                            shadowElevation = 2.dp,
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(8.dp)
                                .size(28.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = seqLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isMarked) cs.onError else cs.onPrimary
                                )
                            }
                        }

                        if (!entry.isBlank && entry.extraRotationDeg != 0) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = cs.inverseSurface.copy(alpha = 0.82f),
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(8.dp)
                            ) {
                                Text(
                                    text = "${entry.extraRotationDeg}°",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = cs.inverseOnSurface,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }

                        // Top-right button: X to remove or checkmark in multi-delete mode
                        if (multiDeleteMode) {
                            Surface(
                                shape = CircleShape,
                                color = if (isMarked) cs.error else Color.Black.copy(alpha = 0.45f),
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(8.dp)
                                    .size(28.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.Outlined.CheckCircle,
                                        contentDescription = if (isMarked) "Marked for delete" else "Tap to mark",
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        } else {
                            IconButton(
                                onClick = { onRemovePage(idx) },
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .minimumInteractiveComponentSize()
                                    .testTag("micro_remove_page_$idx")
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = Color.Black.copy(alpha = 0.65f),
                                    modifier = Modifier.size(26.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            Icons.Outlined.Close,
                                            contentDescription = "Delete page $seqLabel",
                                            tint = Color.White,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Trailing "+ Add page" card right inside the page selection grid
            if (!multiDeleteMode) {
                item(key = "__add_page__") {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = cs.surfaceContainerLow,
                        border = BorderStroke(1.5.dp, cs.primary.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(0.75f)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { showAddSheet = true }
                            .testTag("micro_grid_add_tile")
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize().padding(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = cs.primaryContainer,
                                modifier = Modifier.size(44.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.Outlined.Add,
                                        contentDescription = "Add page",
                                        tint = cs.onPrimaryContainer,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = "Add page",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = cs.primary
                            )
                            Text(
                                text = "PDF, photo or blank",
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }

        // Sticky bottom CTA (Delete selected in multi-delete mode, or Continue to MicroNotes)
        Surface(
            color = cs.surfaceContainerLow,
            tonalElevation = 4.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                if (multiDeleteMode) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                multiDeleteMode = false
                                markedForDelete = emptySet()
                            },
                            modifier = Modifier.heightIn(min = 52.dp)
                        ) {
                            Text("Cancel")
                        }
                        Button(
                            onClick = {
                                onRemovePages(markedForDelete)
                                markedForDelete = emptySet()
                                multiDeleteMode = false
                            },
                            enabled = markedForDelete.isNotEmpty(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = cs.error,
                                contentColor = cs.onError
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 52.dp)
                                .testTag("micro_confirm_multi_delete")
                        ) {
                            Icon(Icons.Outlined.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Delete ${markedForDelete.size} page${if (markedForDelete.size == 1) "" else "s"}",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                } else {
                    Button(
                        onClick = onContinueToStudio,
                        enabled = state.pages.isNotEmpty(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag("micro_continue_to_studio")
                    ) {
                        Text(
                            text = "Continue to MicroNotes (${state.pages.size} page${if (state.pages.size == 1) "" else "s"})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.width(8.dp))
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }

    // Add page bottom sheet (Add PDF, Add Photos, or Add Blank page)
    if (showAddSheet) {
        ModalBottomSheet(onDismissRequest = { showAddSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Add pages",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Button(
                    onClick = {
                        showAddSheet = false
                        onAddPdf()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                ) {
                    Icon(Icons.Outlined.NoteAdd, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Text("Add PDF pages")
                }
                OutlinedButton(
                    onClick = {
                        showAddSheet = false
                        onAddPhotos()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                ) {
                    Icon(Icons.Outlined.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Text("Add photos")
                }
                OutlinedButton(
                    onClick = {
                        showAddSheet = false
                        onAddBlankEnd()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                ) {
                    Icon(Icons.Outlined.InsertPageBreak, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Text("Insert blank page at end")
                }
            }
        }
    }

    // Per-page quick action bottom sheet
    selectedPageIdx?.let { idx ->
        val entry: MicroPageEntry? = state.pages.getOrNull(idx)
        if (entry != null) {
            ModalBottomSheet(onDismissRequest = { selectedPageIdx = null }) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .padding(bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = if (entry.isBlank) "Blank page (position ${idx + 1})" else "Page ${entry.displayPageNumber1.coerceAtLeast(1)} (position ${idx + 1})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (!entry.isBlank) {
                            OutlinedButton(
                                onClick = { onRotatePage(idx) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.RotateRight, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Rotate 90°")
                            }
                            OutlinedButton(
                                onClick = {
                                    onDuplicatePage(idx)
                                    selectedPageIdx = null
                                },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Outlined.ContentCopy, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Duplicate")
                            }
                        }
                        OutlinedButton(
                            onClick = {
                                onMovePage(idx, (idx - 1).coerceAtLeast(0))
                                selectedPageIdx = (idx - 1).coerceAtLeast(0)
                            },
                            enabled = idx > 0,
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Outlined.ArrowBack, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Move earlier")
                        }
                        OutlinedButton(
                            onClick = {
                                onMovePage(idx, (idx + 1).coerceAtMost(state.pages.lastIndex))
                                selectedPageIdx = (idx + 1).coerceAtMost(state.pages.lastIndex)
                            },
                            enabled = idx < state.pages.lastIndex,
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Outlined.ArrowForward, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Move later")
                        }
                        OutlinedButton(
                            onClick = {
                                onInsertBlankAfter(idx)
                                selectedPageIdx = null
                            },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Outlined.InsertPageBreak, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Insert blank after")
                        }
                        OutlinedButton(
                            onClick = {
                                onRemovePage(idx)
                                selectedPageIdx = null
                            },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = cs.error),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Outlined.DeleteOutline, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Delete")
                        }
                    }
                }
            }
        }
    }
}

// ───────────────────────────────────────────────────────────────────────────
// STAGE 3: SIMPLIFIED SINGLE-SCROLL IMPOSITION STUDIO
// ───────────────────────────────────────────────────────────────────────────

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MicroNotesStudioControls(
    state: MicroNotesUiState,
    allPresets: List<MicroPreset>,
    outputName: String,
    onChangeFile: () -> Unit,
    onSetLayoutMode: (MicroLayoutMode) -> Unit,
    onSetSizeAdjustPercent: (Int) -> Unit,
    onSetMaxCompatibility: (Boolean) -> Unit,
    onUpdateConfig: ((MicroNotesConfig) -> MicroNotesConfig) -> Unit,
    onApplyPreset: (MicroPreset) -> Unit,
    onResetPreset: () -> Unit,
    onRequestSavePreset: () -> Unit,
    onApplyPrinterProfile: (PrinterCalibrationProfile) -> Unit,
    onRequestSavePrinterProfile: () -> Unit,
    onGenerateCalibrationTest: () -> Unit,
    onCostPerSheetChange: (Double) -> Unit,
    onExportSequential: () -> Unit,
    onExportFrontPdf: () -> Unit,
    onExportBackPdf: () -> Unit,
    onPrint: () -> Unit,
    onShare: () -> Unit,
    onExportManualFronts: () -> Unit,
    onExportManualBacks: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val cfg = state.config
    var showMoreNUp by remember { mutableStateOf(false) }
    var showAdvanced by remember { mutableStateOf(false) }

    val primaryDoc = state.sources.firstOrNull()
    val isSplitMode = cfg.layoutMode == MicroLayoutMode.FRONT_BACK_SPLIT && !cfg.isBookletEffective
    val isBooklet = cfg.isBookletEffective
    val sheetIsLandscape = (state.sheets.firstOrNull()?.front?.let { it.sheetWidthPt > it.sheetHeightPt })
        ?: (cfg.orientation != MicroOrientation.PORTRAIT)

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // File summary bar
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = cs.surfaceContainerLow,
            border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Outlined.PictureAsPdf, null, tint = cs.primary, modifier = Modifier.size(22.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (state.sources.size > 1) "${state.sources.size} PDFs combined" else (primaryDoc?.displayName ?: "No PDF selected"),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${state.pages.size} page${if (state.pages.size == 1) "" else "s"} • ${if (sheetIsLandscape) "Landscape" else "Portrait"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onSurfaceVariant
                    )
                }
                TextButton(
                    onClick = onChangeFile,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Change")
                }
            }
        }

        // SIZE ADJUSTER slider (50% - 100%)
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = cs.surfaceContainerLow,
            border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "SIZE ADJUSTER",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = cs.onSurfaceVariant
                    )
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = cs.primaryContainer
                    ) {
                        Text(
                            text = "${cfg.sizeAdjustPercent}%",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = cs.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
                Slider(
                    value = cfg.sizeAdjustPercent.toFloat(),
                    onValueChange = { onSetSizeAdjustPercent(it.roundToInt()) },
                    valueRange = 50f..100f,
                    modifier = Modifier.testTag("micro_size_adjuster_slider")
                )
            }
        }

        // Card 1: PAGES PER SHEET + LAYOUT MODE
        StudioCard(title = "PAGES PER SHEET & LAYOUT") {
            if (!isBooklet) {
                val quickChoices = listOf(1, 2, 4, 6, 8)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    quickChoices.forEach { n ->
                        val selected = !cfg.useCustomGrid && cfg.pagesPerSheet == n
                        val (r, c) = MicroNotesImpositionEngine.chooseGrid(
                            n,
                            if (sheetIsLandscape) 842f else 595f,
                            if (sheetIsLandscape) 595f else 842f,
                            0.707f,
                            cfg.copy(useCustomGrid = false)
                        )
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) cs.primary else cs.surfaceContainerHigh,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .widthIn(min = 52.dp)
                                .clip(RoundedCornerShape(12.dp))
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
                                .testTag("micro_nup_pill_$n")
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
                                Text(
                                    text = "$n",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (selected) cs.onPrimary else cs.onSurface
                                )
                            }
                        }
                    }
                    FilterChip(
                        selected = showMoreNUp || cfg.useCustomGrid || cfg.pagesPerSheet !in quickChoices,
                        onClick = { showMoreNUp = !showMoreNUp },
                        label = { Text(if (cfg.pagesPerSheet !in quickChoices) "${cfg.effectivePagesPerSide}-up" else "More") },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }

                AnimatedVisibility(visible = showMoreNUp) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            listOf(9, 12, 16, 20, 25, 36).forEach { n ->
                                val selected = !cfg.useCustomGrid && cfg.pagesPerSheet == n
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        onUpdateConfig { it.copy(pagesPerSheet = n, useCustomGrid = false) }
                                    },
                                    label = { Text("$n-up") },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                            }
                            FilterChip(
                                selected = cfg.useCustomGrid,
                                onClick = { onUpdateConfig { it.copy(useCustomGrid = !it.useCustomGrid) } },
                                label = { Text("Custom") },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                        if (cfg.useCustomGrid) {
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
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
                                    Text("Cols: ${cfg.customCols}", style = MaterialTheme.typography.labelMedium)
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
            }

            HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.45f))
            Text(
                text = "LAYOUT MODE",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = cs.onSurfaceVariant
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                MicroLayoutMode.entries.forEach { mode ->
                    FilterChip(
                        selected = cfg.layoutMode == mode,
                        onClick = { onSetLayoutMode(mode) },
                        label = { Text(mode.label, maxLines = 1) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("micro_layout_mode_${mode.name.lowercase(Locale.US)}")
                    )
                }
            }
            state.stats?.flipExplanation?.takeIf { it.isNotBlank() }?.let { note ->
                Text(
                    text = note,
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant
                )
            }
        }

        // Card 2: Quick Options Switches
        StudioCard(title = "QUICK OPTIONS") {
            SimpleToggleRow(
                title = "Page numbers on each cell",
                checked = cfg.decorations.cellPageNumbers,
                onCheckedChange = { v -> onUpdateConfig { it.copy(decorations = it.decorations.copy(cellPageNumbers = v)) } },
                testTag = "micro_toggle_cell_page_numbers"
            )
            SimpleToggleRow(
                title = "Watermark circle number",
                subtitle = "Bold number in a round circle without disturbing content",
                checked = cfg.decorations.watermarkPageNumbers,
                onCheckedChange = { v -> onUpdateConfig { it.copy(decorations = it.decorations.copy(watermarkPageNumbers = v)) } },
                testTag = "micro_toggle_watermark_page_numbers"
            )
            AnimatedVisibility(visible = cfg.decorations.watermarkPageNumbers) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 4.dp, end = 4.dp, bottom = 2.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Watermark opacity",
                            style = MaterialTheme.typography.labelMedium,
                            color = cs.onSurfaceVariant
                        )
                        Text(
                            text = "${(cfg.decorations.watermarkOpacity * 100f).roundToInt()}%",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = cs.primary
                        )
                    }
                    Slider(
                        value = cfg.decorations.watermarkOpacity.coerceIn(0.10f, 0.45f),
                        onValueChange = { v ->
                            onUpdateConfig {
                                it.copy(decorations = it.decorations.copy(watermarkOpacity = v.coerceIn(0.10f, 0.45f)))
                            }
                        },
                        valueRange = 0.10f..0.45f,
                        modifier = Modifier.testTag("micro_watermark_opacity_slider")
                    )
                }
            }
            SimpleToggleRow(
                title = "Smart crop margins",
                checked = cfg.scaleMode == MicroScaleMode.SMART_CROP,
                onCheckedChange = { v ->
                    onUpdateConfig {
                        it.copy(scaleMode = if (v) MicroScaleMode.SMART_CROP else MicroScaleMode.FIT)
                    }
                },
                testTag = "micro_toggle_smart_crop"
            )
            SimpleToggleRow(
                title = "Cut guides & registration marks",
                checked = cfg.decorations.cutOrFoldMarks,
                onCheckedChange = { v -> onUpdateConfig { it.copy(decorations = it.decorations.copy(cutOrFoldMarks = v)) } },
                testTag = "micro_toggle_cut_guides"
            )
        }

        // Collapsible Advanced Options accordion (preserves 100% of existing power features!)
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = cs.surfaceContainerLow),
            border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 54.dp)
                        .clickable { showAdvanced = !showAdvanced }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Outlined.Tune, contentDescription = null, tint = cs.primary, modifier = Modifier.size(20.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Advanced options",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Presets, paper size, ink saver, sharpness, duplex calibration",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(
                        imageVector = if (showAdvanced) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                        contentDescription = if (showAdvanced) "Collapse advanced options" else "Expand advanced options"
                    )
                }
                AnimatedVisibility(visible = showAdvanced) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 10.dp, end = 10.dp, bottom = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        MicroNotesLayoutStep(
                            state = state,
                            allPresets = allPresets,
                            onApplyPreset = onApplyPreset,
                            onResetPreset = onResetPreset,
                            onRequestSavePreset = onRequestSavePreset,
                            onUpdateConfig = onUpdateConfig
                        )
                        MicroNotesSidesStep(
                            state = state,
                            onUpdateConfig = onUpdateConfig,
                            onApplyPrinterProfile = onApplyPrinterProfile,
                            onRequestSavePrinterProfile = onRequestSavePrinterProfile,
                            onGenerateCalibrationTest = onGenerateCalibrationTest
                        )
                        MicroNotesOutputStep(
                            state = state,
                            outputName = outputName,
                            onCostPerSheetChange = onCostPerSheetChange,
                            onSavePdf = onExportSequential,
                            onPrint = onPrint,
                            onShare = onShare,
                            onExportManualFronts = onExportManualFronts,
                            onExportManualBacks = onExportManualBacks
                        )
                    }
                }
            }
        }

        // Card 3: EXPORT
        StudioCard(title = "EXPORT") {
            if (isSplitMode) {
                Button(
                    onClick = onExportFrontPdf,
                    enabled = state.sheets.isNotEmpty() && !state.isBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                        .testTag("micro_export_front_pdf")
                ) {
                    Icon(Icons.Outlined.Save, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Export Front-pages PDF")
                }
                FilledTonalButton(
                    onClick = onExportBackPdf,
                    enabled = state.sheets.isNotEmpty() && !state.isBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                        .testTag("micro_export_back_pdf")
                ) {
                    Icon(Icons.Outlined.Save, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Export Back-pages PDF")
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onExportSequential,
                        enabled = state.sheets.isNotEmpty() && !state.isBusy,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Text("Combined", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onPrint,
                        enabled = state.sheets.isNotEmpty() && !state.isBusy,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Outlined.Print, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Print", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onShare,
                        enabled = state.sheets.isNotEmpty() && !state.isBusy,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Outlined.Share, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Share", maxLines = 1)
                    }
                }
            } else {
                Button(
                    onClick = onExportSequential,
                    enabled = state.sheets.isNotEmpty() && !state.isBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .testTag("micro_export_main_pdf")
                ) {
                    Icon(Icons.Outlined.Save, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (isBooklet) "Export Booklet PDF" else "Export PDF (all pages, in order)",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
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
                            .testTag("micro_studio_print")
                    ) {
                        Icon(Icons.Outlined.Print, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Print")
                    }
                    OutlinedButton(
                        onClick = onShare,
                        enabled = state.sheets.isNotEmpty() && !state.isBusy,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("micro_studio_share")
                    ) {
                        Icon(Icons.Outlined.Share, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Share")
                    }
                }
            }

            // Maximum-compatibility checkbox for older print-shop printers
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable { onSetMaxCompatibility(!cfg.maxCompatibilityFile) },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    checked = cfg.maxCompatibilityFile,
                    onCheckedChange = onSetMaxCompatibility
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Maximum-compatibility file",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "Flattens pages cleanly for older Xerox / print-shop machines",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant
                    )
                }
            }
        }

        // Clean Print Tip Card (Zero ads, zero paywall, zero watermark!)
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = cs.secondaryContainer.copy(alpha = 0.55f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top
            ) {
                Icon(Icons.Outlined.Info, null, tint = cs.onSecondaryContainer, modifier = Modifier.size(20.dp))
                Text(
                    text = "Tip: Tell your printer / Xerox shop to print in ${if (sheetIsLandscape) "Landscape" else "Portrait"} mode at Actual size (100%) for exact front-to-back alignment. Runs 100% offline with zero watermarks.",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSecondaryContainer
                )
            }
        }
    }
}

@Composable
private fun StudioCard(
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
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            content()
        }
    }
}

@Composable
private fun SimpleToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    subtitle: String? = null,
    testTag: String? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable { onCheckedChange(!checked) }
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
