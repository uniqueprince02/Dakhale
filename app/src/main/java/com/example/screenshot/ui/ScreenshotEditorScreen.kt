package com.example.screenshot.ui

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.screenshot.model.ScreenshotBackdropStyle
import com.example.screenshot.model.ScreenshotExportFormat
import com.example.screenshot.model.ScreenshotToolbarTool
import com.example.screenshot.viewmodel.ScreenshotEditorViewModel
import com.example.ui.components.GlassHeaderMetrics
import com.example.ui.components.LiquidGlassBackground
import com.example.ui.components.MessageType
import com.example.ui.components.isPaperlyDarkTheme
import com.example.ui.components.FeatureTutorialId
import com.example.ui.components.rememberFeatureTutorialController
import com.example.ui.components.rememberGlassAccessibilityPrefs
import com.example.viewmodel.MainViewModel
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun ScreenshotEditorScreen(
    mainVm: MainViewModel,
    storagePermissionGranted: Boolean,
    onRequestFolderAccess: () -> Unit,
    onOpenPageComposerWithImages: (List<Pair<String, File>>) -> Unit,
    onOpenTextEditor: (fileName: String, content: String) -> Unit,
    onNavigateBack: () -> Unit,
    onOpenPaperlyHome: (() -> Unit)? = null,
    editorVm: ScreenshotEditorViewModel = viewModel()
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val scope = rememberCoroutineScope()
    val settings by mainVm.settings.collectAsStateWithLifecycle()
    val pendingUris by mainVm.pendingScreenshotImportUris.collectAsStateWithLifecycle()
    val pendingWasProtected by mainVm.pendingScreenshotProtectedFlag.collectAsStateWithLifecycle()

    val state by editorVm.uiState.collectAsStateWithLifecycle()
    val previewBitmap by editorVm.previewBitmap.collectAsStateWithLifecycle()

    val isDark = isPaperlyDarkTheme(settings.themeMode)
    val a11y = rememberGlassAccessibilityPrefs()
    rememberFeatureTutorialController(FeatureTutorialId.SCREENSHOT_EDITOR, mainVm)

    var eraserMode by remember { mutableStateOf(false) }
    var showExtractSheet by remember { mutableStateOf(false) }
    var showLayersSheet by remember { mutableStateOf(false) }
    var showExportSheet by remember { mutableStateOf(false) }
    var showStitchSheet by remember { mutableStateOf(false) }
    var showSensitiveSheet by remember { mutableStateOf(false) }
    var styleInspectorLayerId by remember { mutableStateOf<String?>(null) }
    var showDiscardExitDialog by remember { mutableStateOf(false) }
    var pendingAppendMode by remember { mutableStateOf(false) }

    var pendingCameraFile by remember { mutableStateOf<File?>(null) }

    // Enforce FLAG_SECURE whenever any loaded screenshot originated from a protected PDF
    val hasProtectedPdfPage = state.pages.any { it.sourceWasProtectedPdf }
    DisposableEffect(activity, hasProtectedPdfPage, settings.hideProtectedPdfsInRecentsAndScreenshots) {
        val win = activity?.window
        if (win != null && hasProtectedPdfPage && settings.hideProtectedPdfsInRecentsAndScreenshots) {
            win.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
        onDispose {
            // MainActivity manages root FLAG_SECURE cleanly
        }
    }

    LaunchedEffect(pendingUris) {
        if (pendingUris.isNotEmpty()) {
            val uris = mainVm.consumePendingScreenshotImportUris()
            if (uris.isNotEmpty()) {
                editorVm.loadFromUris(uris, sourceWasProtectedPdf = pendingWasProtected, autoRunOcr = true)
            }
        }
    }

    LaunchedEffect(state.statusNotice) {
        val notice = state.statusNotice
        if (!notice.isNullOrBlank()) {
            mainVm.showToast(notice)
            editorVm.clearStatusNotice()
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(12)
    ) { uris ->
        if (uris.isNotEmpty()) {
            if (pendingAppendMode && state.pages.isNotEmpty()) {
                editorVm.appendUris(uris)
            } else {
                editorVm.loadFromUris(uris)
            }
        }
        pendingAppendMode = false
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { ok ->
        val file = pendingCameraFile
        pendingCameraFile = null
        if (ok && file != null && file.exists()) {
            val uri = Uri.fromFile(file)
            if (state.pages.isEmpty()) editorVm.loadFromUris(listOf(uri))
            else editorVm.appendUris(listOf(uri))
        }
    }

    fun launchCameraCapture() {
        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val targetFile = File(exportDir, "screenshot_cam_${System.currentTimeMillis()}.jpg")
        pendingCameraFile = targetFile
        val contentUri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", targetFile)
        cameraLauncher.launch(contentUri)
    }

    val attemptNavigateBack: () -> Unit = {
        when {
            state.editingBlockId != null || state.editingLayerId != null -> editorVm.cancelInlineEdit()
            state.pages.isNotEmpty() && state.isDirty -> showDiscardExitDialog = true
            else -> onNavigateBack()
        }
    }

    BackHandler(onBack = attemptNavigateBack)

    LiquidGlassBackground(isDark = isDark, reduceMotion = a11y.reduceMotion, subtle = true) {
        if (state.pages.isEmpty()) {
            ScreenshotSourcePickerScreen(
                isDark = isDark,
                reduceTransparency = a11y.reduceTransparency,
                hasDraftToResume = state.hasDraftToResume,
                storagePermissionGranted = storagePermissionGranted,
                recentScreenshots = state.recentScreenshots,
                recentScreenshotsLoading = state.recentScreenshotsLoading,
                onNavigateBack = onNavigateBack,
                onOpenPaperlyHome = onOpenPaperlyHome,
                onPickFromPhotoPicker = {
                    pendingAppendMode = false
                    photoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                onCaptureWithCamera = { launchCameraCapture() },
                onPasteFromClipboard = {
                    if (!editorVm.pasteFromClipboard()) {
                        mainVm.showToast("No image found in clipboard.")
                    }
                },
                onOpenRecentRowRequested = { editorVm.loadRecentScreenshots() },
                onRequestFolderAccess = onRequestFolderAccess,
                onSelectRecentScreenshot = { item ->
                    editorVm.loadFromUris(listOf(Uri.parse(item.uriString)))
                },
                onResumeDraft = { editorVm.resumeDraft() },
                onDiscardDraft = { editorVm.discardDraft() }
            )
        } else {
            val activePage = state.activePage!!
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val isTablet = maxWidth >= 600.dp
                val isLandscapeCompact = maxHeight < 480.dp && maxWidth > maxHeight
                val topGapDp = GlassHeaderMetrics.compactTopGapDp(isTablet, isLandscapeCompact)

                Column(modifier = Modifier.fillMaxSize()) {
                    ScreenshotEditorTopBar(
                        state = state,
                        topGapDp = topGapDp,
                        isDark = isDark,
                        reduceTransparency = a11y.reduceTransparency,
                        onBack = attemptNavigateBack,
                        onOpenHome = onOpenPaperlyHome,
                        onUndo = { editorVm.undo() },
                        onRedo = { editorVm.redo() },
                        onSelectLanguage = { lang -> editorVm.setOcrLanguage(lang, runImmediately = true) },
                        onDetectText = { editorVm.runOcrOnActivePage() },
                        onOpenExtractText = { showExtractSheet = true },
                        onToggleFindReplace = { editorVm.toggleFindReplaceVisible() },
                        onOpenAutoHide = {
                            editorVm.scanSensitiveInfo()
                            showSensitiveSheet = true
                        },
                        onToggleTextBoxes = { editorVm.toggleShowTextBoxes() },
                        onOpenLayers = { showLayersSheet = true },
                        onOpenExport = { showExportSheet = true }
                    )

                    MultiScreenshotStrip(
                        pages = state.pages,
                        activeIndex = state.activePageIndex,
                        onSelectPage = { editorVm.switchPage(it) },
                        onAddMore = {
                            pendingAppendMode = true
                            photoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        onOpenStitch = { showStitchSheet = true },
                        onOpenInPageComposer = {
                            scope.launch {
                                val flattened = editorVm.renderFlattenedPagesForHandoff()
                                onOpenPageComposerWithImages(flattened)
                            }
                        }
                    )

                    if (state.isProcessingOcr) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            LinearProgressIndicator(
                                progress = { state.ocrProgress.coerceIn(0.05f, 1f) },
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { editorVm.cancelOcr() }) { Text("Cancel") }
                        }
                    }

                    state.ocrNote?.let { note ->
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.78f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = note,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }

                    if (!state.plainBgHintDismissed && activePage.detectedBlocks.isNotEmpty()) {
                        Surface(
                            color = Color(0xFFC4501B).copy(alpha = 0.14f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 3.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "Best results on screenshots with plain backgrounds. Tap any orange box to edit.",
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = { editorVm.dismissPlainBgHint() }) {
                                    Text("Got it")
                                }
                            }
                        }
                    }

                    if (state.findReplaceVisible) {
                        ScreenshotFindReplaceBar(
                            state = state,
                            onQueryChange = { editorVm.updateFindReplace(findQuery = it) },
                            onReplaceChange = { editorVm.updateFindReplace(replaceQuery = it) },
                            onToggleMatchCase = { editorVm.updateFindReplace(matchCase = !state.matchCase) },
                            onToggleWholeWord = { editorVm.updateFindReplace(wholeWord = !state.wholeWord) },
                            onPrevMatch = { editorVm.stepFindMatch(-1) },
                            onNextMatch = { editorVm.stepFindMatch(1) },
                            onReplaceSingle = { editorVm.replaceCurrentFindMatch() },
                            onReplaceAll = { editorVm.replaceAllFindMatches() },
                            onClose = { editorVm.toggleFindReplaceVisible() }
                        )
                    }

                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        ScreenshotCanvasView(
                            page = activePage,
                            previewBitmap = previewBitmap,
                            activeTool = state.activeTool,
                            eraserMode = eraserMode,
                            multiSelectMode = state.multiSelectMode,
                            showTextBoxes = state.showTextBoxes,
                            selectedBlockIds = state.selectedBlockIds,
                            selectedLayerIds = state.selectedLayerIds,
                            matchingBlockIds = state.matchingBlockIds,
                            highlightedFromExtract = state.highlightedBlockIdsFromExtract,
                            drawColorArgb = state.drawColorArgb,
                            onTapPoint = { x, y ->
                                when (state.activeTool) {
                                    ScreenshotToolbarTool.SELECT,
                                    ScreenshotToolbarTool.TEXT_BOXES -> editorVm.selectBlockOrLayerAt(x, y)
                                    ScreenshotToolbarTool.ADD_TEXT -> editorVm.addNewText("New text", xPx = x - 80f, yPx = y - 24f)
                                    ScreenshotToolbarTool.STEP_NUMBER -> editorVm.addNumberStep(x, y)
                                    ScreenshotToolbarTool.STICKER -> editorVm.addSticker(state.selectedStickerEmoji, x, y)
                                    ScreenshotToolbarTool.MAGNIFIER -> editorVm.addMagnifier(x, y)
                                    else -> Unit
                                }
                            },
                            onMoveLayer = { id, dx, dy, pushUndo -> editorVm.moveSelectedLayer(id, dx, dy, pushUndo) },
                            onEraseAt = { x, y -> editorVm.eraseAt(x, y) },
                            onFinishStroke = { pts -> editorVm.addFreehandStroke(pts) },
                            onFinishRectTool = { l, t, r, b ->
                                if (state.multiSelectMode) {
                                    editorVm.lassoSelect(l, t, r, b)
                                } else {
                                    when (state.activeTool) {
                                        ScreenshotToolbarTool.HIGHLIGHT -> editorVm.addHighlight(l, t, r, b)
                                        ScreenshotToolbarTool.SHAPE -> editorVm.addShape(state.shapeType, l, t, r, b)
                                        ScreenshotToolbarTool.BLUR_REDACT -> editorVm.addBlurRedact(l, t, r, b)
                                        ScreenshotToolbarTool.SPOTLIGHT -> editorVm.addSpotlight(l, t, r, b)
                                        else -> Unit
                                    }
                                }
                            },
                            onOpenAdjustSelectedLayer = { layerId -> styleInspectorLayerId = layerId }
                        )

                        if (state.isBusy) {
                            Surface(
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                                shape = RoundedCornerShape(16.dp),
                                shadowElevation = 6.dp,
                                modifier = Modifier.align(Alignment.Center)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(20.dp))
                                    Text(state.busyMessage.ifBlank { "Working..." }, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }

                    if (state.editingBlockId != null || state.editingLayerId != null) {
                        val activeStyleLayerId = state.editingLayerId
                            ?: state.selectedLayerIds.firstOrNull()
                        ScreenshotInlineTextEditBar(
                            textValue = state.inlineEditText,
                            canStyleLayer = activeStyleLayerId != null,
                            canDuplicate = state.editingBlockId != null,
                            onTextChange = { editorVm.updateInlineEditText(it) },
                            onConfirm = { editorVm.confirmInlineEdit() },
                            onCancel = { editorVm.cancelInlineEdit() },
                            onOpenStyleSheet = {
                                if (activeStyleLayerId != null) styleInspectorLayerId = activeStyleLayerId
                            },
                            onDuplicate = {
                                state.editingBlockId?.let { editorVm.duplicateDetectedBlock(it) }
                            },
                            onDeleteInpaint = {
                                val blkId = state.editingBlockId
                                val lyrId = state.editingLayerId
                                if (blkId != null) editorVm.deleteDetectedBlock(blkId)
                                else if (lyrId != null) editorVm.deleteLayer(lyrId)
                            }
                        )
                    }

                    ScreenshotBottomToolbar(
                        state = state,
                        eraserMode = eraserMode,
                        isDark = isDark,
                        reduceTransparency = a11y.reduceTransparency,
                        onSelectTool = { tool ->
                            eraserMode = false
                            editorVm.selectTool(tool)
                        },
                        onToggleEraser = { eraserMode = !eraserMode },
                        onToggleMultiSelect = { editorVm.toggleMultiSelectMode() },
                        onSelectAllText = { editorVm.selectAllTextBlocks() },
                        onDeleteSelected = { editorVm.deleteSelectedItems() },
                        onAddTextQuick = { editorVm.addNewText() },
                        onUpdateToolStyle = { col, width, style, shape, redact, sticker ->
                            editorVm.updateStyleToolSettings(
                                drawColorArgb = if (state.activeTool != ScreenshotToolbarTool.HIGHLIGHT) col else null,
                                highlightColorArgb = if (state.activeTool == ScreenshotToolbarTool.HIGHLIGHT) col else null,
                                drawStrokeWidthPx = width,
                                drawStyle = style,
                                shapeType = shape,
                                redactMode = redact,
                                selectedStickerEmoji = sticker
                            )
                        },
                        onRotate90 = {
                            editorVm.updateCropSpec { it.copy(quarterTurns = (it.quarterTurns + 1) % 4) }
                        },
                        onFlipH = { editorVm.updateCropSpec { it.copy(flipH = !it.flipH) } },
                        onFlipV = { editorVm.updateCropSpec { it.copy(flipV = !it.flipV) } },
                        onResetCrop = { editorVm.updateCropSpec { com.example.screenshot.model.ScreenshotCropRect() } },
                        onSelectBackdrop = { style ->
                            editorVm.updateFrameSpec {
                                it.copy(enabled = style != ScreenshotBackdropStyle.NONE, backdropStyle = style)
                            }
                        }
                    )
                }
            }
        }
    }

    // Modal Sheets
    val currentPage = state.activePage
    if (showExtractSheet && currentPage != null) {
        ScreenshotExtractTextSheet(
            page = currentPage,
            highlightedBlockIds = state.highlightedBlockIdsFromExtract,
            onCleanText = { txt, act -> editorVm.cleanText(txt, act) },
            onHighlightBlocksOnCanvas = { ids -> editorVm.highlightBlocksFromExtract(ids) },
            onOpenInTextEditor = { extracted ->
                onOpenTextEditor("Extracted_Text.md", extracted)
            },
            onExportTextDocument = { extracted, ext ->
                scope.launch {
                    val outDir = File(context.cacheDir, "exports").apply { mkdirs() }
                    val reserved = mainVm.reservePaperlyName(ext)
                    val file = editorVm.exportEngine.exportExtractedTextFile(
                        text = extracted,
                        extension = ext,
                        baseName = reserved.fullFileName.substringBeforeLast('.'),
                        outputDir = outDir
                    )
                    mainVm.requestSaveAs(
                        file = file,
                        suggestedName = reserved.fullFileName,
                        mimeType = com.example.service.FileHelperService.mimeForExtension(ext)
                    )
                }
            },
            onExportTableDocument = { rows, ext ->
                scope.launch {
                    val outDir = File(context.cacheDir, "exports").apply { mkdirs() }
                    val reserved = mainVm.reservePaperlyName(ext)
                    val file = editorVm.exportEngine.exportTableFile(
                        rows = rows,
                        extension = ext,
                        baseName = reserved.fullFileName.substringBeforeLast('.'),
                        outputDir = outDir
                    )
                    mainVm.requestSaveAs(
                        file = file,
                        suggestedName = reserved.fullFileName,
                        mimeType = com.example.service.FileHelperService.mimeForExtension(ext)
                    )
                }
            },
            onShowMessage = { mainVm.showToast(it) },
            onDismiss = { showExtractSheet = false }
        )
    }

    if (showSensitiveSheet) {
        ScreenshotSensitiveInfoSheet(
            matches = state.sensitiveMatches,
            onConfirmHide = { selected, mode ->
                showSensitiveSheet = false
                editorVm.confirmAutoHideSensitive(selected, mode)
            },
            onDismiss = { showSensitiveSheet = false }
        )
    }

    if (showStitchSheet && state.pages.size >= 2) {
        ScreenshotStitchSheet(
            pages = state.pages,
            onDetectAutoOverlaps = { vertical -> editorVm.detectAutoStitchOverlaps(vertical) },
            onApplyStitch = { vertical, overlaps ->
                showStitchSheet = false
                editorVm.applyStitch(vertical, overlaps)
            },
            onDismiss = { showStitchSheet = false }
        )
    }

    if (showLayersSheet && currentPage != null) {
        ScreenshotLayersSheet(
            layers = currentPage.layers,
            selectedLayerIds = state.selectedLayerIds,
            onSelectLayer = { id ->
                styleInspectorLayerId = id
            },
            onToggleVisibility = { editorVm.toggleLayerVisibility(it) },
            onToggleLock = { editorVm.toggleLayerLock(it) },
            onMoveLayer = { id, up -> editorVm.reorderLayer(id, up) },
            onDeleteLayer = { editorVm.deleteLayer(it) },
            onGroupSelected = { editorVm.groupSelectedLayers() },
            onDismiss = { showLayersSheet = false }
        )
    }

    val inspLayer = styleInspectorLayerId?.let { id ->
        currentPage?.layers?.firstOrNull { it.id == id }
    }
    if (inspLayer != null) {
        TextStyleInspectorSheet(
            layer = inspLayer,
            onUpdateStyle = { fontId, sizeDelta, textColor, b, i, u, hl, clearHl, bg, clearBg, align, opacity, rot ->
                editorVm.updateTextLayerStyling(
                    layerId = inspLayer.id,
                    fontId = fontId,
                    fontSizeDelta = sizeDelta,
                    textColorArgb = textColor,
                    toggleBold = b,
                    toggleItalic = i,
                    toggleUnderline = u,
                    highlightColorArgb = hl,
                    clearHighlight = clearHl,
                    backgroundFillArgb = bg,
                    clearBackgroundFill = clearBg,
                    align = align,
                    opacity = opacity,
                    rotationDeg = rot
                )
            },
            onDismiss = { styleInspectorLayerId = null }
        )
    }

    if (showExportSheet && currentPage != null) {
        val named = currentPage.sourceDisplayName.isNotBlank() &&
            !currentPage.sourceDisplayName.startsWith("src_") &&
            !currentPage.sourceDisplayName.startsWith("screenshot_cam_")
        ScreenshotExportSheet(
            pageCount = state.pages.size,
            hasNamedSource = named,
            sourceDisplayName = currentPage.sourceDisplayName,
            onExportSave = { options, replaceOriginal ->
                showExportSheet = false
                scope.launch {
                    val base = if (named && state.pages.size == 1 && options.format != ScreenshotExportFormat.PDF) {
                        currentPage.sourceDisplayName.substringBeforeLast('.')
                    } else {
                        mainVm.reservePaperlyName(options.format.ext).fullFileName.substringBeforeLast('.')
                    }
                    val artifact = editorVm.exportPagesNow(options, base)
                    if (replaceOriginal && currentPage.sourceUriString != null) {
                        val destUri = Uri.parse(currentPage.sourceUriString)
                        val overwritten = mainVm.overwriteContentUri(artifact.primaryFile, destUri)
                        if (overwritten) {
                            mainVm.showToast("Updated ${currentPage.sourceDisplayName}")
                        } else {
                            mainVm.requestSaveCopyKeepingName(
                                file = artifact.primaryFile,
                                exactFileName = artifact.suggestedFileName,
                                mimeType = artifact.mimeType
                            )
                        }
                    } else {
                        artifact.files.forEachIndexed { idx, file ->
                            val reservedName = if (named && state.pages.size == 1 && options.format != ScreenshotExportFormat.PDF) {
                                "${base}_edited.${options.format.ext}"
                            } else {
                                if (artifact.files.size == 1) "$base.${options.format.ext}"
                                else "${base}_${idx + 1}.${options.format.ext}"
                            }
                            if (named) {
                                mainVm.requestSaveCopyKeepingName(file, reservedName, artifact.mimeType)
                            } else {
                                mainVm.requestSaveAs(file, reservedName, artifact.mimeType)
                            }
                        }
                    }
                    editorVm.discardDraft()
                }
            },
            onExportShare = { options ->
                showExportSheet = false
                scope.launch {
                    val base = if (named) currentPage.sourceDisplayName.substringBeforeLast('.')
                    else mainVm.reservePaperlyName(options.format.ext).fullFileName.substringBeforeLast('.')
                    val artifact = editorVm.exportPagesNow(options, base)
                    mainVm.shareFile(
                        file = artifact.primaryFile,
                        ext = options.format.ext,
                        exactFileName = artifact.suggestedFileName
                    )
                }
            },
            onCopyImageToClipboard = { options ->
                showExportSheet = false
                scope.launch {
                    val artifact = editorVm.exportPagesNow(options.copy(format = ScreenshotExportFormat.PNG), "clipboard_shot")
                    val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
                    val shareFile = File(exportDir, artifact.primaryFile.name)
                    artifact.primaryFile.copyTo(shareFile, overwrite = true)
                    val contentUri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", shareFile)
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newUri(context.contentResolver, "Edited Screenshot", contentUri))
                    mainVm.showToast("Copied edited image to clipboard", MessageType.INFO)
                }
            },
            onDismiss = { showExportSheet = false }
        )
    }

    if (showDiscardExitDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardExitDialog = false },
            title = { Text("Leave Screenshot Editor?") },
            text = { Text("Your edits are auto-saved as a draft, or you can discard them.") },
            confirmButton = {
                Button(onClick = {
                    showDiscardExitDialog = false
                    onNavigateBack()
                }) {
                    Text("Keep draft & exit")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = {
                        showDiscardExitDialog = false
                        editorVm.clearSessionAndDraft()
                        onNavigateBack()
                    }) {
                        Text("Discard")
                    }
                    TextButton(onClick = { showDiscardExitDialog = false }) {
                        Text("Stay")
                    }
                }
            }
        )
    }
}
