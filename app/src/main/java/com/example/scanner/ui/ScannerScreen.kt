package com.example.scanner.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.model.OperationProgress
import com.example.scanner.camera.ScannerCameraStepScreen
import com.example.scanner.model.CameraAccessState
import com.example.scanner.model.ScannerStep
import com.example.scanner.viewmodel.ScannerViewModel
import com.example.ui.components.AppMessage
import com.example.ui.components.ProgressOverlayDialog
import com.example.viewmodel.MainViewModel
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import java.io.File

@Composable
fun DocumentScannerScreen(
    mainVm: MainViewModel,
    returnToImagesToPdf: Boolean = false,
    onExitToHome: () -> Unit,
    onOpenPdfTool: (File, String, String) -> Unit,
    onOpenMergeTool: (File, String) -> Unit,
    onOpenImagesToPdfTool: (List<Pair<String, File>>) -> Unit,
    scannerVm: ScannerViewModel = viewModel()
) {
    val context = LocalContext.current
    val uiState by scannerVm.state.collectAsStateWithLifecycle()
    val settings by mainVm.settings.collectAsStateWithLifecycle()
    val pendingImportUris by mainVm.pendingScannerImportUris.collectAsStateWithLifecycle()
    var mlkitAttemptedThisOpen by remember { mutableStateOf(false) }
    var showGoogleScannerDisclosure by remember { mutableStateOf(false) }
    var googleScannerFallbackActive by remember { mutableStateOf(false) }

    val needsEngineChoice = (uiState.step == ScannerStep.PRE_PERMISSION || uiState.step == ScannerStep.CAMERA) &&
        uiState.cameraAccessState == CameraAccessState.READY &&
        !settings.hasChosenScannerEngine &&
        uiState.pages.isEmpty() &&
        pendingImportUris.isEmpty()

    val mlkitLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { activityResult ->
        if (activityResult.resultCode == Activity.RESULT_OK) {
            val scanResult = GmsDocumentScanningResult.fromActivityResultIntent(activityResult.data)
            val uris = scanResult?.pages?.map { it.imageUri }.orEmpty()
            if (uris.isNotEmpty()) {
                scannerVm.importSharedUrisToScanner(uris)
            } else if (uiState.pages.isEmpty()) {
                onExitToHome()
            }
        } else if (uiState.pages.isEmpty() && settings.scannerUseGoogleScanner) {
            onExitToHome()
        }
    }

    LaunchedEffect(Unit) {
        scannerVm.toast.collect { evt ->
            AppMessage.show(evt.type, evt.message)
        }
    }

    LaunchedEffect(
        settings.scannerLastCategoryMode,
        settings.scannerLastFilterType,
        settings.scannerLastFlashMode,
        settings.scannerAutoCaptureEnabled
    ) {
        scannerVm.applyInitialPreferences(
            categoryModeName = settings.scannerLastCategoryMode,
            filterTypeName = settings.scannerLastFilterType,
            flashModeName = settings.scannerLastFlashMode,
            autoCapture = settings.scannerAutoCaptureEnabled
        )
    }

    LaunchedEffect(pendingImportUris) {
        if (pendingImportUris.isNotEmpty()) {
            val uris = mainVm.consumePendingScannerImportUris()
            if (uris.isNotEmpty()) {
                mlkitAttemptedThisOpen = true
                scannerVm.importSharedUrisToScanner(uris)
            }
        }
    }

    // Optional Google ML Kit Document Scanner launch (only after engine is chosen & camera permission granted)
    LaunchedEffect(
        settings.hasChosenScannerEngine,
        settings.scannerUseGoogleScanner,
        uiState.cameraAccessState,
        uiState.isDetectorReady,
        mlkitAttemptedThisOpen
    ) {
        if (settings.hasChosenScannerEngine &&
            settings.scannerUseGoogleScanner &&
            uiState.cameraAccessState == CameraAccessState.READY &&
            !googleScannerFallbackActive &&
            uiState.isDetectorReady &&
            !mlkitAttemptedThisOpen &&
            uiState.pages.isEmpty() &&
            pendingImportUris.isEmpty()
        ) {
            mlkitAttemptedThisOpen = true
            val activity = context.findScannerActivity()
            if (activity != null) {
                runCatching {
                    val options = GmsDocumentScannerOptions.Builder()
                        .setPageLimit(20)
                        .setGalleryImportAllowed(true)
                        .setResultFormats(
                            GmsDocumentScannerOptions.RESULT_FORMAT_JPEG,
                            GmsDocumentScannerOptions.RESULT_FORMAT_PDF
                        )
                        .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
                        .build()
                    GmsDocumentScanning.getClient(options)
                        .getStartScanIntent(activity)
                        .addOnSuccessListener { intentSender ->
                            runCatching {
                                mlkitLauncher.launch(IntentSenderRequest.Builder(intentSender).build())
                            }.onFailure {
                                googleScannerFallbackActive = true
                                AppMessage.show(
                                    com.example.ui.components.MessageType.INFO,
                                    "Google scanner unavailable — using Paperly offline scanner"
                                )
                            }
                        }
                        .addOnFailureListener {
                            // Play Services unavailable or offline -> stay cleanly on Paperly's offline camera
                            googleScannerFallbackActive = true
                            AppMessage.show(
                                com.example.ui.components.MessageType.INFO,
                                "Google scanner unavailable — using Paperly offline scanner"
                            )
                        }
                }.onFailure {
                    googleScannerFallbackActive = true
                }
            }
        }
    }

    LaunchedEffect(settings.watermarkScansAndCollages) {
        scannerVm.syncWatermarkSetting(settings.watermarkScansAndCollages)
    }

    LaunchedEffect(uiState.step, uiState.exportOptions.format) {
        if (uiState.step == ScannerStep.EXPORT) {
            val ext = if (uiState.pages.size > 1 &&
                (uiState.exportOptions.format == com.example.scanner.model.ScanExportFormat.JPG ||
                    uiState.exportOptions.format == com.example.scanner.model.ScanExportFormat.PNG)
            ) {
                "zip"
            } else {
                uiState.exportOptions.format.ext
            }
            scannerVm.seedDefaultExportBaseName(mainVm.nextPaperlyBaseName(ext))
        }
    }

    val handleExitRequest = {
        scannerVm.requestDiscardOrBack {
            onExitToHome()
        }
    }

    val toggleWatermark: (Boolean) -> Unit = { enabled ->
        scannerVm.syncWatermarkSetting(enabled)
        mainVm.setWatermarkScansAndCollages(enabled)
    }

    BackHandler {
        when (uiState.step) {
            ScannerStep.PRE_PERMISSION, ScannerStep.CAMERA -> {
                handleExitRequest()
            }
            ScannerStep.CROP_REVIEW -> {
                if (uiState.cropDraft?.editingPageId != null) {
                    scannerVm.navigateToStep(ScannerStep.ENHANCE)
                } else {
                    scannerVm.retakeFromCropReview()
                }
            }
            ScannerStep.ENHANCE -> {
                if (uiState.pages.isEmpty()) {
                    handleExitRequest()
                } else {
                    scannerVm.navigateToStep(ScannerStep.CAMERA)
                }
            }
            ScannerStep.EXPORT -> {
                scannerVm.navigateToStep(ScannerStep.ENHANCE)
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        when (uiState.step) {
            ScannerStep.PRE_PERMISSION, ScannerStep.CAMERA -> {
                ScannerCameraStepScreen(
                    uiState = uiState,
                    scannerVm = scannerVm,
                    watermarkEnabled = settings.watermarkScansAndCollages,
                    onToggleWatermark = toggleWatermark,
                    useGoogleScanner = settings.scannerUseGoogleScanner,
                    pauseLiveCamera = needsEngineChoice,
                    onSelectScannerEngine = { useGoogle ->
                        if (!useGoogle) {
                            mainVm.setScannerUseGoogleScanner(false)
                        } else if (!settings.hasSeenGoogleScannerDisclosure) {
                            showGoogleScannerDisclosure = true
                        } else {
                            googleScannerFallbackActive = false
                            mlkitAttemptedThisOpen = false
                            mainVm.setScannerUseGoogleScanner(true)
                        }
                    },
                    onPersistCategoryMode = { mode -> mainVm.setScannerLastCategoryMode(mode.name) },
                    onPersistFlashMode = { flash -> mainVm.setScannerLastFlashMode(flash.name) },
                    onPersistAutoCapture = { auto -> mainVm.setScannerAutoCaptureEnabled(auto) },
                    onClose = handleExitRequest
                )
            }
            ScannerStep.CROP_REVIEW -> {
                ScannerCropStepScreen(
                    uiState = uiState,
                    scannerVm = scannerVm
                )
            }
            ScannerStep.ENHANCE -> {
                ScannerEnhanceStepScreen(
                    uiState = uiState,
                    scannerVm = scannerVm,
                    onAddMorePages = { scannerVm.navigateToStep(ScannerStep.CAMERA) },
                    onBack = { scannerVm.navigateToStep(ScannerStep.CAMERA) }
                )
            }
            ScannerStep.EXPORT -> {
                ScannerExportStepScreen(
                    uiState = uiState,
                    scannerVm = scannerVm,
                    returnToImagesToPdf = returnToImagesToPdf,
                    watermarkEnabled = settings.watermarkScansAndCollages,
                    onToggleWatermark = toggleWatermark,
                    onSaveToDevice = { file, name, mime ->
                        mainVm.requestSaveAs(file, name, mime)
                    },
                    onShareFile = { file, ext, fileName ->
                        mainVm.shareFile(file, ext, exactFileName = fileName)
                    },
                    onSendToPdfTool = { file, name, tab ->
                        scannerVm.clearSession()
                        onOpenPdfTool(file, name, tab)
                    },
                    onSendToMergePdf = { file, name ->
                        scannerVm.clearSession()
                        onOpenMergeTool(file, name)
                    },
                    onSendToImagesToPdf = { files ->
                        scannerVm.clearSession()
                        onOpenImagesToPdfTool(files)
                    },
                    onBackToEnhance = { scannerVm.navigateToStep(ScannerStep.ENHANCE) }
                )
            }
        }

        if (uiState.showUnsavedDiscardDialog) {
            AlertDialog(
                onDismissRequest = { scannerVm.dismissDiscardDialog() },
                title = { Text("Discard unsaved scans?") },
                text = {
                    Text("You have ${uiState.pages.size.coerceAtLeast(1)} unsaved scanned page(s) in this session. Leave without saving?")
                },
                confirmButton = {
                    Button(
                        onClick = {
                            scannerVm.clearSession()
                            onExitToHome()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                    ) {
                        Text("Discard")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { scannerVm.dismissDiscardDialog() }) {
                        Text("Keep Editing")
                    }
                }
            )
        }

        if (showGoogleScannerDisclosure) {
            AlertDialog(
                onDismissRequest = { showGoogleScannerDisclosure = false },
                title = { Text("Google Document Scanner") },
                text = {
                    Text(
                        "Uses Google Play services. Images are processed on your device, but the scanner module may be downloaded by Google Play services the first time."
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            showGoogleScannerDisclosure = false
                            mainVm.markGoogleScannerDisclosureSeen()
                            googleScannerFallbackActive = false
                            mlkitAttemptedThisOpen = false
                            mainVm.setScannerUseGoogleScanner(true)
                        }
                    ) {
                        Text("Continue")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showGoogleScannerDisclosure = false }) {
                        Text("Cancel")
                    }
                }
            )
        }

        if (needsEngineChoice) {
            ScannerEngineChooserDialog(
                initialUseGoogle = settings.scannerUseGoogleScanner,
                onConfirm = { useGoogle ->
                    googleScannerFallbackActive = false
                    mlkitAttemptedThisOpen = false
                    mainVm.chooseScannerEngine(useGoogle)
                },
                onDismiss = handleExitRequest
            )
        }

        if (uiState.isBusy) {
            ProgressOverlayDialog(
                progress = OperationProgress(
                    title = uiState.busyTitle.ifBlank { "Processing..." },
                    detail = uiState.busyDetail,
                    progress = uiState.busyProgress,
                    isCancellable = true
                ),
                onCancel = { scannerVm.cancelActiveTask() }
            )
        }
    }
}

@Composable
private fun ScannerEngineChooserDialog(
    initialUseGoogle: Boolean,
    onConfirm: (useGoogle: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedGoogle by remember { mutableStateOf(initialUseGoogle) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Outlined.DocumentScanner,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = "Choose Scanner Engine",
                fontWeight = FontWeight.SemiBold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Pick how you want to scan documents. You can change this anytime in Settings.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                ScannerEngineOptionCard(
                    title = "Paperly (offline)",
                    description = "Stays 100% on-device. Edge detection, filters, and offline capture.",
                    icon = Icons.Outlined.Lock,
                    selected = !selectedGoogle,
                    onClick = { selectedGoogle = false },
                    modifier = Modifier.testTag("scanner_engine_choice_paperly")
                )

                ScannerEngineOptionCard(
                    title = "Google scanner",
                    description = "Uses Google Play services on this device (may download module first time).",
                    icon = Icons.Outlined.CloudDownload,
                    selected = selectedGoogle,
                    onClick = { selectedGoogle = true },
                    modifier = Modifier.testTag("scanner_engine_choice_google")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(selectedGoogle) },
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("scanner_engine_choice_continue")
            ) {
                Text("Continue")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun ScannerEngineOptionCard(
    title: String,
    description: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(16.dp)
    val containerColor = if (selected) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }
    val borderColor = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }

    Surface(
        shape = shape,
        color = containerColor,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, borderColor),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(shape)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            RadioButton(
                selected = selected,
                onClick = onClick
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private tailrec fun Context.findScannerActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findScannerActivity()
    else -> null
}
