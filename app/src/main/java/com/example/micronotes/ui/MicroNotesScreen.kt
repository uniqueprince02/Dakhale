package com.example.micronotes.ui

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.micronotes.model.MicroScreenStage
import com.example.micronotes.viewmodel.MicroNotesViewModel
import com.example.ui.components.GlassHeaderMetrics
import com.example.ui.components.LiquidGlassBackground
import com.example.ui.components.MessageType
import com.example.ui.components.glassBarContainerColor
import com.example.ui.components.glassBarHairlineColor
import com.example.ui.components.FeatureTutorialId
import com.example.ui.components.isPaperlyDarkTheme
import com.example.ui.components.rememberFeatureTutorialController
import com.example.ui.components.rememberGlassAccessibilityPrefs
import com.example.viewmodel.MainViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MicroNotesScreen(
    mainVm: MainViewModel,
    initialFilePath: String? = null,
    initialUriString: String? = null,
    initialDisplayName: String? = null,
    onOpenConverters: () -> Unit,
    onNavigateBack: () -> Unit,
    onOpenPaperlyHome: (() -> Unit)? = null,
    vm: MicroNotesViewModel = viewModel()
) {
    val context = LocalContext.current
    val state by vm.uiState.collectAsStateWithLifecycle()
    val settings by mainVm.settings.collectAsStateWithLifecycle()
    val isDark = isPaperlyDarkTheme(settings.themeMode)
    val a11y = rememberGlassAccessibilityPrefs()
    rememberFeatureTutorialController(FeatureTutorialId.MICRO_NOTES, mainVm)

    var showSavePresetDialog by remember { mutableStateOf(false) }
    var showSavePrinterDialog by remember { mutableStateOf(false) }
    var showHelpDialog by remember { mutableStateOf(false) }
    var showPagesMenu by remember { mutableStateOf(false) }
    var replaceModeOnNextPick by remember { mutableStateOf(false) }
    var showFullscreenPreview by remember { mutableStateOf(false) }

    val multiPdfPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        val replaceFirst = replaceModeOnNextPick
        replaceModeOnNextPick = false
        uris.forEachIndexed { idx, uri ->
            val name = resolveDisplayName(context, uri)
            vm.addSourceFromUri(uri, name, replaceExisting = replaceFirst && idx == 0)
        }
    }

    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia()
    ) { uris ->
        if (uris.isNotEmpty()) {
            vm.addImagesAsPdf(uris, replaceExisting = false)
        }
    }

    LaunchedEffect(initialFilePath, initialUriString, initialDisplayName) {
        if (state.sources.isNotEmpty()) return@LaunchedEffect
        when {
            !initialFilePath.isNullOrBlank() -> {
                vm.addSourceFromPath(
                    filePath = initialFilePath,
                    displayName = initialDisplayName ?: initialFilePath.substringAfterLast('/'),
                    uriString = initialUriString,
                    replaceExisting = true
                )
            }
            !initialUriString.isNullOrBlank() -> {
                val parsed = runCatching { Uri.parse(initialUriString) }.getOrNull()
                if (parsed != null) {
                    val name = initialDisplayName ?: resolveDisplayName(context, parsed)
                    vm.addSourceFromUri(parsed, name, replaceExisting = true)
                }
            }
        }
    }

    val handleBack: () -> Unit = {
        when (state.stage) {
            MicroScreenStage.PAGES -> {
                if (state.sources.isNotEmpty()) vm.setStage(MicroScreenStage.STUDIO) else onNavigateBack()
            }
            MicroScreenStage.STUDIO -> onNavigateBack()
            MicroScreenStage.ENTRY -> onNavigateBack()
        }
    }

    BackHandler(onBack = handleBack)

    LiquidGlassBackground(
        isDark = isDark,
        reduceMotion = a11y.reduceMotion,
        subtle = true
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isTablet = maxWidth >= 600.dp
            val isWide = maxWidth >= 720.dp
            val isLandscapeCompact = maxHeight < 480.dp && maxWidth > maxHeight
            val topGapDp = GlassHeaderMetrics.compactTopGapDp(
                isTablet = isTablet,
                isLandscapeCompact = isLandscapeCompact
            )
            val topSafeInsets = WindowInsets.statusBars.union(WindowInsets.displayCutout)

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding()
            ) {
                // Clean Glass Top Bar adapting to current stage
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(glassBarContainerColor(isDark, a11y.reduceTransparency))
                        .windowInsetsPadding(
                            topSafeInsets.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
                        )
                        .padding(top = topGapDp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        IconButton(
                            onClick = handleBack,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("micro_back_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }

                        Text(
                            text = when (state.stage) {
                                MicroScreenStage.ENTRY -> "MicroNotes"
                                MicroScreenStage.PAGES -> "MicroNotes (${state.pages.size})"
                                MicroScreenStage.STUDIO -> "Imposition"
                            },
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )

                        IconButton(
                            onClick = { showHelpDialog = true },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("micro_help_button")
                        ) {
                            Icon(Icons.AutoMirrored.Outlined.HelpOutline, contentDescription = "Help")
                        }

                        when (state.stage) {
                            MicroScreenStage.PAGES -> {
                                IconButton(
                                    onClick = vm::undo,
                                    enabled = state.canUndo,
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo")
                                }
                                IconButton(
                                    onClick = vm::redo,
                                    enabled = state.canRedo,
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "Redo")
                                }
                                Box {
                                    IconButton(
                                        onClick = { showPagesMenu = true },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(Icons.Outlined.MoreVert, contentDescription = "More page options")
                                    }
                                    DropdownMenu(
                                        expanded = showPagesMenu,
                                        onDismissRequest = { showPagesMenu = false }
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text("Add more PDFs") },
                                            onClick = {
                                                showPagesMenu = false
                                                replaceModeOnNextPick = false
                                                multiPdfPicker.launch(arrayOf("application/pdf"))
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Add photos") },
                                            onClick = {
                                                showPagesMenu = false
                                                photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Remove blank pages") },
                                            onClick = {
                                                showPagesMenu = false
                                                vm.removeBlankPagesAutomatically()
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Insert blank at end") },
                                            onClick = {
                                                showPagesMenu = false
                                                vm.insertBlankAfter(state.pages.lastIndex)
                                            }
                                        )
                                    }
                                }
                            }
                            MicroScreenStage.STUDIO -> {
                                TextButton(
                                    onClick = { vm.setStage(MicroScreenStage.PAGES) },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("micro_open_pages_button")
                                ) {
                                    Text("Pages", fontWeight = FontWeight.SemiBold)
                                }
                                IconButton(
                                    onClick = vm::resetToActivePreset,
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Outlined.RestartAlt, contentDescription = "Reset layout")
                                }
                            }
                            MicroScreenStage.ENTRY -> {
                                if (onOpenPaperlyHome != null) {
                                    IconButton(
                                        onClick = onOpenPaperlyHome,
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(Icons.Default.Home, contentDescription = "Open Dakhale Home")
                                    }
                                }
                            }
                        }
                    }

                    if (state.stage == MicroScreenStage.STUDIO) {
                        Text(
                            text = "Multi-up PDF layouts that keep every sheet registered, front to back.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp)
                        )
                    }

                    HorizontalDivider(color = glassBarHairlineColor(isDark))
                }

                // Error banner
                state.lastError?.let { err ->
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                err,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = { vm.clearError() },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text("Dismiss")
                            }
                        }
                    }
                }

                // Main Stage Content
                when (state.stage) {
                    MicroScreenStage.ENTRY -> {
                        MicroNotesEntryPane(
                            onImportPdf = {
                                replaceModeOnNextPick = false
                                multiPdfPicker.launch(arrayOf("application/pdf"))
                            },
                            onImportPhotos = {
                                photoPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            onOpenConverters = onOpenConverters,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    MicroScreenStage.PAGES -> {
                        MicroNotesPagesGridPane(
                            state = state,
                            isWide = isWide,
                            onChangeFiles = {
                                replaceModeOnNextPick = true
                                multiPdfPicker.launch(arrayOf("application/pdf"))
                            },
                            onAddPdf = {
                                replaceModeOnNextPick = false
                                multiPdfPicker.launch(arrayOf("application/pdf"))
                            },
                            onAddPhotos = {
                                photoPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            onAddBlankEnd = {
                                vm.insertBlankAfter(state.pages.lastIndex)
                            },
                            onApplyRanges = vm::applyPageRanges,
                            onBeginDrag = vm::beginDragReorder,
                            onDragMove = vm::movePageDuringDrag,
                            onEndDrag = vm::endDragReorder,
                            onMovePage = vm::movePage,
                            onRotatePage = vm::rotatePage,
                            onDuplicatePage = vm::duplicatePage,
                            onInsertBlankAfter = vm::insertBlankAfter,
                            onRemovePage = vm::removePage,
                            onRemovePages = vm::removePages,
                            onContinueToStudio = { vm.setStage(MicroScreenStage.STUDIO) },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    MicroScreenStage.STUDIO -> {
                        val studioControls: @Composable () -> Unit = {
                            MicroNotesStudioControls(
                                state = state,
                                allPresets = vm.allPresets,
                                outputName = vm.defaultOutputName(),
                                onChangeFile = {
                                    replaceModeOnNextPick = true
                                    multiPdfPicker.launch(arrayOf("application/pdf"))
                                },
                                onSetLayoutMode = vm::setLayoutMode,
                                onSetSizeAdjustPercent = vm::setSizeAdjustPercent,
                                onSetMaxCompatibility = vm::setMaxCompatibilityFile,
                                onUpdateConfig = vm::updateConfig,
                                onApplyPreset = vm::applyPreset,
                                onResetPreset = vm::resetToActivePreset,
                                onRequestSavePreset = { showSavePresetDialog = true },
                                onApplyPrinterProfile = vm::applyPrinterProfile,
                                onRequestSavePrinterProfile = { showSavePrinterDialog = true },
                                onGenerateCalibrationTest = {
                                    vm.generateCalibrationTest { file, name ->
                                        mainVm.requestSaveCopyKeepingName(file, name, "application/pdf")
                                    }
                                },
                                onCostPerSheetChange = vm::setCostPerSheet,
                                onExportSequential = {
                                    vm.exportPdf { file, name ->
                                        mainVm.requestSaveCopyKeepingName(file, name, "application/pdf")
                                    }
                                },
                                onExportFrontPdf = {
                                    vm.exportFrontBackSplitPart(frontsPart = true) { file, name ->
                                        mainVm.requestSaveCopyKeepingName(file, name, "application/pdf")
                                    }
                                },
                                onExportBackPdf = {
                                    vm.exportFrontBackSplitPart(frontsPart = false) { file, name ->
                                        mainVm.requestSaveCopyKeepingName(file, name, "application/pdf")
                                    }
                                },
                                onPrint = {
                                    vm.printCurrent { errMsg ->
                                        mainVm.showToast(errMsg, MessageType.ERROR)
                                    }
                                },
                                onShare = {
                                    vm.exportPdf { file, name ->
                                        mainVm.shareFile(file, "pdf", exactFileName = name)
                                    }
                                },
                                onExportManualFronts = {
                                    vm.exportManualDuplexPart(frontsPart = true) { file, name ->
                                        mainVm.requestSaveCopyKeepingName(file, name, "application/pdf")
                                    }
                                },
                                onExportManualBacks = {
                                    vm.exportManualDuplexPart(frontsPart = false) { file, name ->
                                        mainVm.requestSaveCopyKeepingName(file, name, "application/pdf")
                                    }
                                }
                            )
                        }

                        if (isWide) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .weight(0.48f)
                                        .fillMaxHeight()
                                ) {
                                    MicroNotesLivePreviewCard(
                                        state = state,
                                        onSelectSheet = vm::selectSheet,
                                        onSelectSide = vm::setPreviewSide,
                                        onToggleRuler = vm::toggleMeasuringRuler,
                                        onToggleGuides = vm::toggleGuides,
                                        onToggleActualSize = vm::toggleActualSize,
                                        onOpenFullscreen = {
                                            showFullscreenPreview = true
                                            vm.setHighResPreviewWanted(true)
                                        },
                                        onHighResNeeded = { needed ->
                                            vm.setHighResPreviewWanted(needed || showFullscreenPreview)
                                        }
                                    )
                                }
                                Column(
                                    modifier = Modifier
                                        .weight(0.52f)
                                        .fillMaxHeight()
                                        .verticalScroll(rememberScrollState()),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    studioControls()
                                    Spacer(Modifier.height(18.dp))
                                }
                            }
                        } else {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .verticalScroll(rememberScrollState())
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                MicroNotesLivePreviewCard(
                                    state = state,
                                    onSelectSheet = vm::selectSheet,
                                    onSelectSide = vm::setPreviewSide,
                                    onToggleRuler = vm::toggleMeasuringRuler,
                                    onToggleGuides = vm::toggleGuides,
                                    onToggleActualSize = vm::toggleActualSize,
                                    onOpenFullscreen = {
                                        showFullscreenPreview = true
                                        vm.setHighResPreviewWanted(true)
                                    },
                                    onHighResNeeded = { needed ->
                                        vm.setHighResPreviewWanted(needed || showFullscreenPreview)
                                    }
                                )
                                studioControls()
                                Spacer(Modifier.height(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    // Full-screen zoomable sheet viewer
    if (showFullscreenPreview && state.sheets.isNotEmpty()) {
        MicroNotesFullscreenPreviewDialog(
            state = state,
            onSelectSheet = vm::selectSheet,
            onSelectSide = vm::setPreviewSide,
            onDismiss = {
                showFullscreenPreview = false
                vm.setHighResPreviewWanted(false)
            }
        )
    }

    // Help dialog explaining modes in plain language
    if (showHelpDialog) {
        AlertDialog(
            onDismissRequest = { showHelpDialog = false },
            title = { Text("How MicroNotes works") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "• Sequential: Places pages in order (1, 2, 3, 4…) into one ready-to-print PDF.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        "• Front & back split: Prints odd pages on Front sheets (1, 3, 5, 7…) and mirrored even pages on Back sheets (8, 6, 4, 2…) so page 2 lands right behind page 1 when flipped like a book.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        "• Booklet: Saddle-stitch order so you can print double-sided, fold in half, and staple.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        "• Measuring ruler & Guide blocks: Toggle overlays on the preview to verify margins and alignment before printing. Everything stays 100% offline with zero watermarks.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = { showHelpDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Got it")
                }
            }
        )
    }

    // Password prompt for encrypted PDFs
    state.passwordPrompt?.let { prompt ->
        var pwd by remember(prompt.docId) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = vm::dismissPasswordPrompt,
            title = { Text("Unlock PDF") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "\"${prompt.displayName}\" is password-protected. Enter the password to include it.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    OutlinedTextField(
                        value = pwd,
                        onValueChange = { pwd = it },
                        label = { Text("Password") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        isError = prompt.errorText != null,
                        supportingText = prompt.errorText?.let { e -> { Text(e) } },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = { vm.submitPassword(pwd) },
                    enabled = pwd.isNotEmpty(),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Unlock")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = vm::dismissPasswordPrompt,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    // Save custom preset dialog
    if (showSavePresetDialog) {
        var presetName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showSavePresetDialog = false },
            title = { Text("Save preset") },
            text = {
                OutlinedTextField(
                    value = presetName,
                    onValueChange = { presetName = it },
                    label = { Text("Preset name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        vm.saveUserPreset(presetName)
                        showSavePresetDialog = false
                    },
                    enabled = presetName.isNotBlank(),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showSavePresetDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    // Save printer calibration profile dialog
    if (showSavePrinterDialog) {
        var printerName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showSavePrinterDialog = false },
            title = { Text("Save printer profile") },
            text = {
                OutlinedTextField(
                    value = printerName,
                    onValueChange = { printerName = it },
                    label = { Text("Printer name (e.g. Home Inkjet)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        vm.savePrinterProfile(printerName)
                        showSavePrinterDialog = false
                    },
                    enabled = printerName.isNotBlank(),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showSavePrinterDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    // Busy / Export progress dialog with Cancel button
    if (state.isBusy) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text("Working on your PDF") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        state.progressText.ifBlank { "Please wait…" },
                        style = MaterialTheme.typography.bodyMedium
                    )
                    if (state.progressTotal > 0) {
                        LinearProgressIndicator(
                            progress = { (state.progressDone.toFloat() / state.progressTotal.coerceAtLeast(1)).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = vm::cancelActiveExport,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Cancel")
                }
            }
        )
    }
}

private fun resolveDisplayName(context: Context, uri: Uri): String {
    runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) {
                    val name = cursor.getString(idx)
                    if (!name.isNullOrBlank()) return name
                }
            }
        }
    }
    return uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { "Document.pdf" } ?: "Document.pdf"
}
