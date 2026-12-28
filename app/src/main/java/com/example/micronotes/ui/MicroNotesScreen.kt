package com.example.micronotes.ui

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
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
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.micronotes.viewmodel.MicroNotesViewModel
import com.example.ui.components.GlassHeaderMetrics
import com.example.ui.components.LiquidGlassBackground
import com.example.ui.components.MessageType
import com.example.ui.components.glassBarContainerColor
import com.example.ui.components.glassBarHairlineColor
import com.example.ui.components.isPaperlyDarkTheme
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

    var showSavePresetDialog by remember { mutableStateOf(false) }
    var showSavePrinterDialog by remember { mutableStateOf(false) }

    val multiPdfPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        uris.forEach { uri ->
            val name = resolveDisplayName(context, uri)
            vm.addSourceFromUri(uri, name)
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

    BackHandler(onBack = onNavigateBack)

    val stepTitles = remember { listOf("Pages", "Layout", "Sides", "Output") }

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
                // Top Glass Bar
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
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        IconButton(
                            onClick = onNavigateBack,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("micro_back_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                        Text(
                            text = "Micro notes print",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (onOpenPaperlyHome != null) {
                            IconButton(
                                onClick = onOpenPaperlyHome,
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Default.Home, contentDescription = "Open Dakhale Home")
                            }
                        }
                    }

                    PrimaryTabRow(
                        selectedTabIndex = state.currentStep,
                        containerColor = Color.Transparent
                    ) {
                        stepTitles.forEachIndexed { idx, title ->
                            Tab(
                                selected = state.currentStep == idx,
                                onClick = { vm.setStep(idx) },
                                text = {
                                    Text(
                                        title,
                                        maxLines = 1,
                                        softWrap = false,
                                        fontWeight = if (state.currentStep == idx) FontWeight.SemiBold else FontWeight.Normal
                                    )
                                },
                                modifier = Modifier.testTag("micro_step_tab_$idx")
                            )
                        }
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
                                .padding(horizontal = 16.dp, vertical = 8.dp),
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

                val stepContent: @Composable () -> Unit = {
                    when (state.currentStep) {
                        0 -> MicroNotesPagesStep(
                            state = state,
                            onAddPdfs = { multiPdfPicker.launch(arrayOf("application/pdf")) },
                            onOpenConverters = onOpenConverters,
                            onApplyRanges = vm::applyPageRanges,
                            onUndo = vm::undo,
                            onRedo = vm::redo,
                            onMovePage = vm::movePage,
                            onRotatePage = vm::rotatePage,
                            onDuplicatePage = vm::duplicatePage,
                            onInsertBlankAfter = vm::insertBlankAfter,
                            onRemovePage = vm::removePage,
                            onAutoRemoveBlanks = vm::removeBlankPagesAutomatically
                        )
                        1 -> MicroNotesLayoutStep(
                            state = state,
                            allPresets = vm.allPresets,
                            onApplyPreset = vm::applyPreset,
                            onResetPreset = vm::resetToActivePreset,
                            onRequestSavePreset = { showSavePresetDialog = true },
                            onUpdateConfig = vm::updateConfig
                        )
                        2 -> MicroNotesSidesStep(
                            state = state,
                            onUpdateConfig = vm::updateConfig,
                            onApplyPrinterProfile = vm::applyPrinterProfile,
                            onRequestSavePrinterProfile = { showSavePrinterDialog = true },
                            onGenerateCalibrationTest = {
                                vm.generateCalibrationTest { file, name ->
                                    mainVm.requestSaveCopyKeepingName(file, name, "application/pdf")
                                }
                            }
                        )
                        else -> MicroNotesOutputStep(
                            state = state,
                            outputName = vm.defaultOutputName(),
                            onCostPerSheetChange = vm::setCostPerSheet,
                            onSavePdf = {
                                vm.exportPdf { file, name ->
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
                }

                // Responsive layout: Side-by-side on wide screens/tablets, Live Preview pinned above controls on phones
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
                                onToggleFlip = vm::toggleFrontBack,
                                onToggleGuides = vm::toggleGuides,
                                onToggleActualSize = vm::toggleActualSize
                            )
                        }
                        Column(
                            modifier = Modifier
                                .weight(0.52f)
                                .fillMaxHeight()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            stepContent()
                            Spacer(Modifier.height(16.dp))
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
                            onToggleFlip = vm::toggleFrontBack,
                            onToggleGuides = vm::toggleGuides,
                            onToggleActualSize = vm::toggleActualSize
                        )
                        stepContent()
                        Spacer(Modifier.height(16.dp))
                    }
                }

                // Compact step footer bar
                Surface(
                    color = glassBarContainerColor(isDark, a11y.reduceTransparency),
                    tonalElevation = 3.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = { vm.setStep(state.currentStep - 1) },
                            enabled = state.currentStep > 0,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("micro_prev_step_button")
                        ) {
                            Text("Back")
                        }
                        Button(
                            onClick = {
                                if (state.currentStep < 3) {
                                    vm.setStep(state.currentStep + 1)
                                } else {
                                    vm.exportPdf { file, name ->
                                        mainVm.requestSaveCopyKeepingName(file, name, "application/pdf")
                                    }
                                }
                            },
                            enabled = if (state.currentStep == 3) state.sheets.isNotEmpty() && !state.isBusy else true,
                            modifier = Modifier
                                .weight(1.3f)
                                .heightIn(min = 48.dp)
                                .testTag("micro_next_step_button")
                        ) {
                            Text(if (state.currentStep < 3) "Next: ${stepTitles[state.currentStep + 1]}" else "Save PDF")
                        }
                    }
                }
            }
        }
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
