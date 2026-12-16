package com.example.scanner.camera

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.net.Uri
import android.provider.Settings
import android.util.Size
import android.view.HapticFeedbackConstants
import android.view.ViewGroup
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateOffsetAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.AutoMode
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContactPage
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Exposure
import androidx.compose.material.icons.filled.FlashAuto
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.GridOff
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.Observer
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.example.scanner.model.CameraAccessState
import com.example.scanner.model.CameraGuidance
import com.example.scanner.model.ScanCategoryMode
import com.example.scanner.model.ScanFlashMode
import com.example.scanner.model.ScanObjectType
import com.example.scanner.model.ScanQuad
import com.example.scanner.model.ScannerStep
import com.example.scanner.viewmodel.ScannerUiState
import com.example.scanner.viewmodel.ScannerViewModel
import com.example.ui.theme.BurntOrange
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.roundToInt

@Composable
fun ScannerCameraStepScreen(
    uiState: ScannerUiState,
    scannerVm: ScannerViewModel,
    watermarkEnabled: Boolean,
    onToggleWatermark: (Boolean) -> Unit,
    useGoogleScanner: Boolean = false,
    pauseLiveCamera: Boolean = false,
    onSelectScannerEngine: (Boolean) -> Unit = {},
    onPersistCategoryMode: (ScanCategoryMode) -> Unit = {},
    onPersistFlashMode: (ScanFlashMode) -> Unit = {},
    onPersistAutoCapture: (Boolean) -> Unit = {},
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia()
    ) { uris ->
        if (uris.isNotEmpty()) {
            scannerVm.onGalleryImagesPicked(uris)
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            scannerVm.setCameraAccessState(CameraAccessState.READY)
        } else {
            val activity = context.findActivity()
            val shouldShowRationale = activity != null &&
                ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.CAMERA)
            scannerVm.setCameraAccessState(
                if (shouldShowRationale) CameraAccessState.DENIED else CameraAccessState.PERMANENTLY_DENIED
            )
        }
    }

    LaunchedEffect(Unit) {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) {
            scannerVm.setCameraAccessState(CameraAccessState.READY)
        } else {
            scannerVm.setCameraAccessState(CameraAccessState.PRE_PERMISSION)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                    PackageManager.PERMISSION_GRANTED
                if (granted && uiState.cameraAccessState != CameraAccessState.READY) {
                    scannerVm.setCameraAccessState(CameraAccessState.READY)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    when (uiState.cameraAccessState) {
        CameraAccessState.CHECKING,
        CameraAccessState.PRE_PERMISSION -> {
            PrePermissionScreen(
                onAllowCamera = { cameraPermissionLauncher.launch(Manifest.permission.CAMERA) },
                onPickFromGallery = {
                    galleryLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                onClose = onClose
            )
        }

        CameraAccessState.DENIED,
        CameraAccessState.PERMANENTLY_DENIED,
        CameraAccessState.NO_CAMERA,
        CameraAccessState.CAMERA_BUSY,
        CameraAccessState.ERROR -> {
            CameraUnavailableFallbackScreen(
                state = uiState.cameraAccessState,
                detail = uiState.cameraErrorDetail,
                onRequestAgain = { cameraPermissionLauncher.launch(Manifest.permission.CAMERA) },
                onOpenAppSettings = {
                    val intent = Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", context.packageName, null)
                    )
                    context.startActivity(intent)
                },
                onPickFromGallery = {
                    galleryLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                onClose = onClose
            )
        }

        CameraAccessState.READY -> {
            if (pauseLiveCamera) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = Color(0xFF12100F)
                ) {}
            } else {
                LiveCameraCaptureView(
                    uiState = uiState,
                    scannerVm = scannerVm,
                    watermarkEnabled = watermarkEnabled,
                    onToggleWatermark = onToggleWatermark,
                    useGoogleScanner = useGoogleScanner,
                    onSelectScannerEngine = onSelectScannerEngine,
                    onPersistCategoryMode = onPersistCategoryMode,
                    onPersistFlashMode = onPersistFlashMode,
                    onPersistAutoCapture = onPersistAutoCapture,
                    onPickFromGallery = {
                        galleryLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onShutterHaptic = {
                        view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                    },
                    onClose = onClose
                )
            }
        }
    }
}

@Composable
private fun PrePermissionScreen(
    onAllowCamera: () -> Unit,
    onPickFromGallery: () -> Unit,
    onClose: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Close scanner")
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(84.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Default.DocumentScanner,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(44.dp)
                        )
                    }
                }

                Text(
                    text = "Scan Documents Privately",
                    style = MaterialTheme.typography.headlineMedium,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "Paperly needs camera access to detect document edges, straighten pages, and enhance text clearly.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    shape = MaterialTheme.shapes.large,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "100% on-device. Scans stay on your phone and are never uploaded anywhere.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onAllowCamera,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("scanner_allow_camera_button")
                ) {
                    Text("Allow Camera")
                }
                OutlinedButton(
                    onClick = onPickFromGallery,
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("scanner_preperm_gallery_button")
                ) {
                    Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Import from gallery")
                }
            }
        }
    }
}

@Composable
private fun CameraUnavailableFallbackScreen(
    state: CameraAccessState,
    detail: String?,
    onRequestAgain: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onPickFromGallery: () -> Unit,
    onClose: () -> Unit
) {
    val (title, body) = when (state) {
        CameraAccessState.DENIED -> "Camera Permission Needed" to
            "Camera access was declined. Allow camera access to scan documents live, or import photos from your gallery."
        CameraAccessState.PERMANENTLY_DENIED -> "Enable Camera in Settings" to
            "Camera permission is turned off. Open Phone Settings -> Permissions -> Camera and set to Allow, then return to Paperly."
        CameraAccessState.NO_CAMERA -> "No Camera Detected" to
            "This device doesn't report an available camera. You can still scan and straighten photos imported from your gallery."
        CameraAccessState.CAMERA_BUSY -> "Camera Is Busy" to
            "Another app is currently using the camera. Close the other camera app and tap Retry, or import photos from your gallery."
        else -> "Camera Unavailable" to
            (detail ?: "Unable to open the camera right now. You can retry or import document photos from your gallery.")
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(modifier = Modifier.fillMaxWidth()) {
                IconButton(onClick = onClose, modifier = Modifier.minimumInteractiveComponentSize()) {
                    Icon(Icons.Default.Close, contentDescription = "Close")
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.size(72.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Default.Warning,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(36.dp)
                        )
                    }
                }
                Text(title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
                Text(
                    body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (state == CameraAccessState.PERMANENTLY_DENIED) {
                    Button(
                        onClick = onOpenAppSettings,
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Open App Settings")
                    }
                } else if (state != CameraAccessState.NO_CAMERA) {
                    Button(
                        onClick = onRequestAgain,
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(if (state == CameraAccessState.DENIED) "Allow Camera" else "Retry Camera")
                    }
                }
                OutlinedButton(
                    onClick = onPickFromGallery,
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Import from gallery")
                }
            }
        }
    }
}

@Composable
private fun LiveCameraCaptureView(
    uiState: ScannerUiState,
    scannerVm: ScannerViewModel,
    watermarkEnabled: Boolean,
    onToggleWatermark: (Boolean) -> Unit,
    useGoogleScanner: Boolean,
    onSelectScannerEngine: (Boolean) -> Unit,
    onPersistCategoryMode: (ScanCategoryMode) -> Unit,
    onPersistFlashMode: (ScanFlashMode) -> Unit,
    onPersistAutoCapture: (Boolean) -> Unit,
    onPickFromGallery: () -> Unit,
    onShutterHaptic: () -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val cameraExecutor = remember { Executors.newSingleThreadExecutor() }

    val previewView = remember {
        PreviewView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            scaleType = PreviewView.ScaleType.FIT_CENTER
            implementationMode = PreviewView.ImplementationMode.PERFORMANCE
        }
    }

    val scope = rememberCoroutineScope()
    val shutterSoundPlayer = remember(context) { ScannerShutterSoundPlayer(context) }
    DisposableEffect(shutterSoundPlayer) {
        onDispose { shutterSoundPlayer.release() }
    }

    var boundCamera by remember { mutableStateOf<Camera?>(null) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var focusRingPos by remember { mutableStateOf<Offset?>(null) }
    var isCapturing by remember { mutableStateOf(false) }
    var isPreviewStreaming by remember { mutableStateOf(false) }
    var showModePanel by remember { mutableStateOf(false) }
    var showExposureSlider by remember { mutableStateOf(false) }
    var shutterSoundEnabled by rememberSaveable { mutableStateOf(true) }
    var shutterFlashTarget by remember { mutableFloatStateOf(0f) }
    var shutterPressedPulse by remember { mutableStateOf(false) }
    var horizonRollDeg by remember { mutableFloatStateOf(0f) }

    // Rotation sensor for subtle horizon level indicator
    DisposableEffect(context) {
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val rotSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
            ?: sensorManager?.getDefaultSensor(Sensor.TYPE_GRAVITY)
        val listener = if (sensorManager != null && rotSensor != null) {
            object : SensorEventListener {
                private val rMat = FloatArray(9)
                private val ori = FloatArray(3)
                override fun onSensorChanged(event: SensorEvent) {
                    if (event.sensor.type == Sensor.TYPE_ROTATION_VECTOR) {
                        SensorManager.getRotationMatrixFromVector(rMat, event.values)
                        SensorManager.getOrientation(rMat, ori)
                        val deg = Math.toDegrees(ori[2].toDouble()).toFloat()
                        horizonRollDeg = (horizonRollDeg * 0.72f + deg * 0.28f)
                    } else if (event.sensor.type == Sensor.TYPE_GRAVITY) {
                        val gx = event.values[0]
                        val gy = event.values[1]
                        val deg = Math.toDegrees(atan2(gx.toDouble(), gy.toDouble())).toFloat()
                        horizonRollDeg = (horizonRollDeg * 0.72f + deg * 0.28f)
                    }
                }
                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
            }.also { l ->
                sensorManager.registerListener(l, rotSensor, SensorManager.SENSOR_DELAY_UI)
            }
        } else null
        onDispose {
            if (listener != null) sensorManager?.unregisterListener(listener)
        }
    }

    val shutterFlashAlpha by animateFloatAsState(
        targetValue = shutterFlashTarget,
        animationSpec = tween(durationMillis = if (shutterFlashTarget > 0f) 55 else 180),
        label = "cameraShutterFlash"
    )
    val shutterScale by animateFloatAsState(
        targetValue = if (shutterPressedPulse) 0.88f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "cameraShutterScale"
    )

    DisposableEffect(previewView, lifecycleOwner) {
        val streamObserver = Observer<PreviewView.StreamState> { st ->
            isPreviewStreaming = (st == PreviewView.StreamState.STREAMING)
        }
        previewView.previewStreamState.observe(lifecycleOwner, streamObserver)
        onDispose {
            previewView.previewStreamState.removeObserver(streamObserver)
        }
    }

    fun triggerCapture() {
        val cap = imageCapture ?: return
        if (isCapturing) return
        isCapturing = true
        onShutterHaptic()
        if (shutterSoundEnabled) {
            shutterSoundPlayer.play()
        }
        scope.launch {
            shutterPressedPulse = true
            shutterFlashTarget = 0.42f
            delay(85)
            shutterFlashTarget = 0f
            shutterPressedPulse = false
        }
        val destFile = scannerVm.createCaptureTempFile()
        val capturedHint = uiState.liveQuad
        val outputOptions = ImageCapture.OutputFileOptions.Builder(destFile).build()
        cap.takePicture(
            outputOptions,
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                    isCapturing = false
                    scannerVm.onPhotoCaptured(destFile, capturedHint)
                }

                override fun onError(exception: ImageCaptureException) {
                    isCapturing = false
                    destFile.delete()
                }
            }
        )
    }

    LaunchedEffect(Unit) {
        scannerVm.autoCaptureTrigger.collect {
            triggerCapture()
        }
    }

    LaunchedEffect(focusRingPos) {
        if (focusRingPos != null) {
            delay(950)
            focusRingPos = null
        }
    }

    // Bind CameraX: full-resolution CAPTURE_MODE_MAXIMIZE_QUALITY + 4:3 + ~520-640px ImageAnalysis
    DisposableEffect(lifecycleOwner, uiState.isFrontCamera, previewView) {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        var providerRef: ProcessCameraProvider? = null
        var disposed = false

        val listener = Runnable {
            if (disposed) return@Runnable
            previewView.post {
                if (disposed) return@post
                runCatching {
                    val provider = cameraProviderFuture.get()
                    providerRef = provider
                    val hasBack = runCatching { provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) }.getOrDefault(false)
                    val hasFront = runCatching { provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) }.getOrDefault(false)
                    if (!hasBack && !hasFront) {
                        scannerVm.setCameraAccessState(CameraAccessState.NO_CAMERA)
                        return@post
                    }

                    val selector = if (uiState.isFrontCamera && hasFront) {
                        CameraSelector.DEFAULT_FRONT_CAMERA
                    } else if (hasBack) {
                        CameraSelector.DEFAULT_BACK_CAMERA
                    } else {
                        CameraSelector.DEFAULT_FRONT_CAMERA
                    }

                    val previewResSelector = ResolutionSelector.Builder()
                        .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                        .build()

                    val captureResSelector = ResolutionSelector.Builder()
                        .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                        .setResolutionStrategy(ResolutionStrategy.HIGHEST_AVAILABLE_STRATEGY)
                        .build()

                    val analysisResSelector = ResolutionSelector.Builder()
                        .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                        .setResolutionStrategy(
                            ResolutionStrategy(
                                Size(640, 480),
                                ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER
                            )
                        )
                        .build()

                    val preview = Preview.Builder()
                        .setResolutionSelector(previewResSelector)
                        .build()
                        .also { it.surfaceProvider = previewView.surfaceProvider }

                    val capture = ImageCapture.Builder()
                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                        .setResolutionSelector(captureResSelector)
                        .build()

                    val analysis = ImageAnalysis.Builder()
                        .setResolutionSelector(analysisResSelector)
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build()
                        .also { analyzerUseCase ->
                            analyzerUseCase.setAnalyzer(cameraExecutor) { proxy ->
                                scannerVm.analyzeCameraFrame(proxy)
                            }
                        }

                    provider.unbindAll()
                    val cam = try {
                        provider.bindToLifecycle(lifecycleOwner, selector, preview, capture, analysis)
                    } catch (_: IllegalArgumentException) {
                        provider.unbindAll()
                        provider.bindToLifecycle(lifecycleOwner, selector, preview, capture)
                    }
                    boundCamera = cam
                    imageCapture = capture

                    val zoom = cam.cameraInfo.zoomState.value
                    val expState = cam.cameraInfo.exposureState
                    val expRange = expState.exposureCompensationRange
                    scannerVm.updateHardwareCapabilities(
                        hasFlash = cam.cameraInfo.hasFlashUnit(),
                        hasFront = hasFront && hasBack,
                        minZoom = zoom?.minZoomRatio ?: 1f,
                        maxZoom = zoom?.maxZoomRatio ?: 4f,
                        exposureMin = if (expState.isExposureCompensationSupported) expRange.lower else 0,
                        exposureMax = if (expState.isExposureCompensationSupported) expRange.upper else 0
                    )
                }.onFailure { err ->
                    val msg = err.message.orEmpty()
                    if (msg.contains("in use", ignoreCase = true) || msg.contains("CAMERA_IN_USE", ignoreCase = true)) {
                        scannerVm.setCameraAccessState(CameraAccessState.CAMERA_BUSY, msg)
                    } else {
                        scannerVm.setCameraAccessState(CameraAccessState.ERROR, msg)
                    }
                }
            }
        }
        cameraProviderFuture.addListener(listener, ContextCompat.getMainExecutor(context))

        onDispose {
            disposed = true
            runCatching { providerRef?.unbindAll() }
            boundCamera = null
            imageCapture = null
            isPreviewStreaming = false
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            cameraExecutor.shutdown()
        }
    }

    // Sync 4-state Flash (Off, Auto, On, Torch), Zoom, and Exposure Compensation
    LaunchedEffect(uiState.flashMode, boundCamera, imageCapture) {
        val cam = boundCamera ?: return@LaunchedEffect
        val cap = imageCapture
        if (cam.cameraInfo.hasFlashUnit()) {
            when (uiState.flashMode) {
                ScanFlashMode.OFF -> {
                    cam.cameraControl.enableTorch(false)
                    cap?.flashMode = ImageCapture.FLASH_MODE_OFF
                }
                ScanFlashMode.AUTO -> {
                    cam.cameraControl.enableTorch(false)
                    cap?.flashMode = ImageCapture.FLASH_MODE_AUTO
                }
                ScanFlashMode.ON -> {
                    cam.cameraControl.enableTorch(false)
                    cap?.flashMode = ImageCapture.FLASH_MODE_ON
                }
                ScanFlashMode.TORCH -> {
                    cap?.flashMode = ImageCapture.FLASH_MODE_OFF
                    cam.cameraControl.enableTorch(true)
                }
            }
        }
    }

    LaunchedEffect(uiState.zoomRatio, boundCamera) {
        boundCamera?.cameraControl?.setZoomRatio(uiState.zoomRatio)
    }

    LaunchedEffect(uiState.exposureIndex, boundCamera) {
        val cam = boundCamera ?: return@LaunchedEffect
        if (cam.cameraInfo.exposureState.isExposureCompensationSupported) {
            cam.cameraControl.setExposureCompensationIndex(uiState.exposureIndex)
        }
    }

    // 60fps Corner Interpolation for Google-Files-smooth live overlay
    val targetQuad = if (uiState.smartScanEnabled) uiState.liveQuad else null
    val hasQuad = targetQuad != null
    val cornerSpec = tween<Offset>(durationMillis = 105, easing = LinearOutSlowInEasing)
    val animTl by animateOffsetAsState(
        targetValue = targetQuad?.let { Offset(it.topLeft.x, it.topLeft.y) } ?: Offset(0.08f, 0.08f),
        animationSpec = cornerSpec,
        label = "quadTL"
    )
    val animTr by animateOffsetAsState(
        targetValue = targetQuad?.let { Offset(it.topRight.x, it.topRight.y) } ?: Offset(0.92f, 0.08f),
        animationSpec = cornerSpec,
        label = "quadTR"
    )
    val animBr by animateOffsetAsState(
        targetValue = targetQuad?.let { Offset(it.bottomRight.x, it.bottomRight.y) } ?: Offset(0.92f, 0.92f),
        animationSpec = cornerSpec,
        label = "quadBR"
    )
    val animBl by animateOffsetAsState(
        targetValue = targetQuad?.let { Offset(it.bottomLeft.x, it.bottomLeft.y) } ?: Offset(0.08f, 0.92f),
        animationSpec = cornerSpec,
        label = "quadBL"
    )
    val quadOverlayAlpha by animateFloatAsState(
        targetValue = if (hasQuad) 1f else 0f,
        animationSpec = tween(durationMillis = 160),
        label = "quadAlpha"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        // Center camera viewfinder matching the 4:3 stream aspect
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            val isPortraitViewport = maxHeight >= maxWidth
            val targetAspect = uiState.analysisAspectRatio?.takeIf { it in 0.45f..2.2f }
                ?: if (isPortraitViewport) 3f / 4f else 4f / 3f
            val viewfinderModifier = if (isPortraitViewport) {
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(targetAspect)
            } else {
                Modifier
                    .fillMaxHeight()
                    .aspectRatio(targetAspect)
            }

            Box(
                modifier = viewfinderModifier
                    .pointerInput(boundCamera) {
                        detectTransformGestures { _, _, zoomChange, _ ->
                            if (zoomChange != 1f) {
                                scannerVm.setZoomRatio(uiState.zoomRatio * zoomChange)
                            }
                        }
                    }
                    .pointerInput(boundCamera) {
                        detectTapGestures { offset ->
                            focusRingPos = offset
                            val cam = boundCamera ?: return@detectTapGestures
                            val factory = previewView.meteringPointFactory
                            val point = factory.createPoint(offset.x, offset.y)
                            val action = FocusMeteringAction.Builder(
                                point,
                                FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE
                            )
                                .setAutoCancelDuration(3, TimeUnit.SECONDS)
                                .build()
                            cam.cameraControl.startFocusAndMetering(action)
                        }
                    }
            ) {
                AndroidView(
                    factory = { previewView },
                    modifier = Modifier.fillMaxSize()
                )

                if (!isPreviewStreaming) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        androidx.compose.material3.CircularProgressIndicator(
                            color = BurntOrange,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                }

                // Live Grid + Horizon Level + Translucent Rounded Document Polygon + Focus Ring Canvas
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height

                    if (uiState.showGrid) {
                        val gridColor = Color.White.copy(alpha = 0.22f)
                        val stroke = 1.dp.toPx()
                        drawLine(gridColor, Offset(w / 3f, 0f), Offset(w / 3f, h), stroke)
                        drawLine(gridColor, Offset(2f * w / 3f, 0f), Offset(2f * w / 3f, h), stroke)
                        drawLine(gridColor, Offset(0f, h / 3f), Offset(w, h / 3f), stroke)
                        drawLine(gridColor, Offset(0f, 2f * h / 3f), Offset(w, 2f * h / 3f), stroke)
                    }

                    // Horizon level indicator when tilted mildly (within 25 deg of horizontal)
                    if (abs(horizonRollDeg) < 25f && uiState.showGrid) {
                        val isLevel = abs(horizonRollDeg) <= 2.2f
                        val levelColor = if (isLevel) Color(0xFF4ADE80).copy(alpha = 0.85f) else Color.White.copy(alpha = 0.45f)
                        val cx = w / 2f
                        val cy = h / 2f
                        rotate(degrees = -horizonRollDeg, pivot = Offset(cx, cy)) {
                            drawLine(
                                color = levelColor,
                                start = Offset(cx - 32.dp.toPx(), cy),
                                end = Offset(cx + 32.dp.toPx(), cy),
                                strokeWidth = if (isLevel) 2.2.dp.toPx() else 1.4.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                        }
                    }

                    // Translucent brand-tinted rounded polygon highlight (Google Files-style smooth overlay)
                    if (quadOverlayAlpha > 0.02f) {
                        val pts = listOf(
                            Offset(animTl.x * w, animTl.y * h),
                            Offset(animTr.x * w, animTr.y * h),
                            Offset(animBr.x * w, animBr.y * h),
                            Offset(animBl.x * w, animBl.y * h)
                        )
                        val roundedQuad = buildRoundedQuadPath(pts, cornerRadiusPx = 14.dp.toPx())
                        drawPath(
                            path = roundedQuad,
                            color = BurntOrange.copy(alpha = 0.27f * quadOverlayAlpha)
                        )
                        drawPath(
                            path = roundedQuad,
                            color = BurntOrange.copy(alpha = 0.95f * quadOverlayAlpha),
                            style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                        pts.forEach { corner ->
                            drawCircle(
                                color = Color.White.copy(alpha = quadOverlayAlpha),
                                radius = 5.5.dp.toPx(),
                                center = corner
                            )
                            drawCircle(
                                color = BurntOrange.copy(alpha = quadOverlayAlpha),
                                radius = 3.8.dp.toPx(),
                                center = corner
                            )
                        }
                    }

                    focusRingPos?.let { pos ->
                        drawCircle(
                            color = Color.White,
                            radius = 28.dp.toPx(),
                            center = pos,
                            style = Stroke(width = 2.dp.toPx())
                        )
                    }
                }
            }
        }

        // Soft white flash feedback when capturing
        if (shutterFlashAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.White.copy(alpha = shutterFlashAlpha))
            )
        }

        // Top Bar: Close (X), Mode & Status Pill, Exposure + Front/Back Switch
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                LiquidGlassCameraCircleButton(
                    onClick = onClose,
                    contentDescription = "Close scanner",
                    icon = Icons.Default.Close,
                    modifier = Modifier.testTag("camera_close_button")
                )

                val activeType = uiState.scanCategoryMode.forcedType ?: uiState.detectedObjectType
                val isDetectedLock = uiState.smartScanEnabled && uiState.liveQuad != null
                val pillIcon: ImageVector = when {
                    !uiState.smartScanEnabled -> Icons.Default.CenterFocusStrong
                    activeType == ScanObjectType.BOOK -> Icons.AutoMirrored.Filled.MenuBook
                    activeType == ScanObjectType.ID_CARD -> Icons.Default.Badge
                    activeType == ScanObjectType.RECEIPT -> Icons.AutoMirrored.Filled.ReceiptLong
                    activeType == ScanObjectType.WHITEBOARD -> Icons.Default.Dashboard
                    activeType == ScanObjectType.BUSINESS_CARD -> Icons.Default.ContactPage
                    isDetectedLock -> Icons.Default.Description
                    else -> Icons.Default.DocumentScanner
                }
                val pillLabel = when {
                    !uiState.smartScanEnabled -> "Pro Scan Off • Manual"
                    isDetectedLock && uiState.guidance == CameraGuidance.DOC_DETECTED -> activeType.detectedMessage
                    uiState.scanCategoryMode != ScanCategoryMode.AUTO && uiState.guidance == CameraGuidance.PLACE_DOC ->
                        "${uiState.scanCategoryMode.label} • Align page"
                    else -> uiState.guidance.message
                }

                LiquidGlassCameraSurface(
                    shape = RoundedCornerShape(99.dp),
                    accentHighlighted = isDetectedLock,
                    elevation = 10.dp,
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .padding(horizontal = 6.dp)
                        .clip(RoundedCornerShape(99.dp))
                        .clickable { showModePanel = !showModePanel }
                        .minimumInteractiveComponentSize()
                        .testTag("camera_type_mode_pill")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = pillIcon,
                            contentDescription = null,
                            tint = if (isDetectedLock) BurntOrange else Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = pillLabel,
                            color = Color.White,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Icon(
                            imageVector = if (showModePanel) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = "Scan modes & settings",
                            tint = Color.White.copy(alpha = 0.82f),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (uiState.exposureMaxIndex > uiState.exposureMinIndex) {
                        LiquidGlassCameraCircleButton(
                            onClick = { showExposureSlider = !showExposureSlider },
                            contentDescription = "Exposure compensation",
                            icon = Icons.Default.Exposure,
                            accent = showExposureSlider || uiState.exposureIndex != 0,
                            modifier = Modifier.testTag("camera_exposure_button")
                        )
                    }
                    if (uiState.hasFrontCamera) {
                        LiquidGlassCameraCircleButton(
                            onClick = { scannerVm.toggleFrontBackCamera() },
                            contentDescription = "Switch camera",
                            icon = Icons.Default.Cameraswitch
                        )
                    }
                }
            }

            // Optional Compact Exposure Compensation Slider
            AnimatedVisibility(
                visible = showExposureSlider && uiState.exposureMaxIndex > uiState.exposureMinIndex,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                LiquidGlassCameraSurface(
                    shape = RoundedCornerShape(16.dp),
                    accentHighlighted = false,
                    elevation = 10.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "EV ${if (uiState.exposureIndex > 0) "+${uiState.exposureIndex}" else "${uiState.exposureIndex}"}",
                            color = Color.White,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Slider(
                            value = uiState.exposureIndex.toFloat(),
                            onValueChange = { scannerVm.setExposureIndex(it.roundToInt()) },
                            valueRange = uiState.exposureMinIndex.toFloat()..uiState.exposureMaxIndex.toFloat(),
                            colors = SliderDefaults.colors(
                                thumbColor = BurntOrange,
                                activeTrackColor = BurntOrange,
                                inactiveTrackColor = Color.White.copy(alpha = 0.25f)
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { scannerVm.setExposureIndex(0) }) {
                            Text("Reset", color = BurntOrange, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }

            // Expandable Liquid Glass Pro Scan Settings Panel
            AnimatedVisibility(
                visible = showModePanel,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                LiquidGlassCameraSurface(
                    shape = RoundedCornerShape(22.dp),
                    accentHighlighted = false,
                    elevation = 16.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Pro Scan (Edge & Object ID)",
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (uiState.smartScanEnabled) {
                                        "Auto-frames Document, Book, ID Card, Receipt & Board"
                                    } else {
                                        "Off — capture full photo manually without edge lock"
                                    },
                                    color = Color.White.copy(alpha = 0.74f),
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                            Switch(
                                checked = uiState.smartScanEnabled,
                                onCheckedChange = { scannerVm.setSmartScanEnabled(it) },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = BurntOrange,
                                    uncheckedThumbColor = Color.White.copy(alpha = 0.85f),
                                    uncheckedTrackColor = Color.White.copy(alpha = 0.16f)
                                ),
                                modifier = Modifier.testTag("camera_smart_scan_switch")
                            )
                        }

                        if (uiState.smartScanEnabled) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                ScanCategoryMode.entries.forEach { mode ->
                                    FilterChip(
                                        selected = uiState.scanCategoryMode == mode,
                                        onClick = {
                                            scannerVm.setScanCategoryMode(mode)
                                            onPersistCategoryMode(mode)
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            containerColor = Color.White.copy(alpha = 0.10f),
                                            labelColor = Color.White,
                                            selectedContainerColor = BurntOrange,
                                            selectedLabelColor = Color.White
                                        ),
                                        border = FilterChipDefaults.filterChipBorder(
                                            enabled = true,
                                            selected = uiState.scanCategoryMode == mode,
                                            borderColor = Color.White.copy(alpha = 0.24f)
                                        ),
                                        label = { Text(mode.label, style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Camera Shutter Sound",
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Plays crisp shutter click when capturing a scan",
                                    color = Color.White.copy(alpha = 0.74f),
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                            Switch(
                                checked = shutterSoundEnabled,
                                onCheckedChange = { shutterSoundEnabled = it },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = BurntOrange,
                                    uncheckedThumbColor = Color.White.copy(alpha = 0.85f),
                                    uncheckedTrackColor = Color.White.copy(alpha = 0.16f)
                                ),
                                modifier = Modifier.testTag("camera_shutter_sound_switch")
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Made in Paperly Watermark",
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Bottom-right badge on exported scans",
                                    color = Color.White.copy(alpha = 0.74f),
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                            Switch(
                                checked = watermarkEnabled,
                                onCheckedChange = onToggleWatermark,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = BurntOrange,
                                    uncheckedThumbColor = Color.White.copy(alpha = 0.85f),
                                    uncheckedTrackColor = Color.White.copy(alpha = 0.16f)
                                ),
                                modifier = Modifier.testTag("camera_watermark_switch")
                            )
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Scanner engine",
                                color = Color.White,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterChip(
                                    selected = !useGoogleScanner,
                                    onClick = {
                                        showModePanel = false
                                        onSelectScannerEngine(false)
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        containerColor = Color.White.copy(alpha = 0.10f),
                                        labelColor = Color.White,
                                        selectedContainerColor = BurntOrange,
                                        selectedLabelColor = Color.White
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = !useGoogleScanner,
                                        borderColor = Color.White.copy(alpha = 0.24f)
                                    ),
                                    label = { Text("Paperly (offline)", style = MaterialTheme.typography.labelSmall) },
                                    modifier = Modifier.testTag("camera_engine_paperly")
                                )
                                FilterChip(
                                    selected = useGoogleScanner,
                                    onClick = {
                                        showModePanel = false
                                        onSelectScannerEngine(true)
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        containerColor = Color.White.copy(alpha = 0.10f),
                                        labelColor = Color.White,
                                        selectedContainerColor = BurntOrange,
                                        selectedLabelColor = Color.White
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = useGoogleScanner,
                                        borderColor = Color.White.copy(alpha = 0.24f)
                                    ),
                                    label = { Text("Google scanner", style = MaterialTheme.typography.labelSmall) },
                                    modifier = Modifier.testTag("camera_engine_google")
                                )
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = uiState.showFirstTimeTip,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                LiquidGlassCameraSurface(
                    shape = RoundedCornerShape(18.dp),
                    accentHighlighted = false,
                    elevation = 8.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Tip: Hold steady to auto-capture or tap the orange shutter. Tap the top pill for Book, ID Card, Receipt & Whiteboard modes.",
                            color = Color.White.copy(alpha = 0.94f),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { scannerVm.dismissFirstTimeTip() }) {
                            Text("Got it", color = BurntOrange, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Bottom Floating Liquid Glass Dock + Batch Strip + Auto-Capture Ring + Privacy Footer
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Brief Batch confirmation banner ("Page 2")
            AnimatedVisibility(
                visible = uiState.batchLastAddedBanner != null,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                LiquidGlassCameraSurface(
                    shape = RoundedCornerShape(99.dp),
                    accentHighlighted = true,
                    elevation = 8.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, tint = BurntOrange, modifier = Modifier.size(16.dp))
                        Text(
                            text = uiState.batchLastAddedBanner.orEmpty(),
                            color = Color.White,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = uiState.zoomRatio > 1.05f,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                LiquidGlassCameraSurface(
                    shape = RoundedCornerShape(99.dp),
                    accentHighlighted = false,
                    elevation = 6.dp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(99.dp))
                        .clickable { scannerVm.setZoomRatio(1f) }
                        .testTag("camera_zoom_pill")
                ) {
                    Text(
                        text = String.format(Locale.US, "%.1fx • Tap to reset", uiState.zoomRatio),
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            // Batch thumbnail strip with Done pill when pages have been captured
            AnimatedVisibility(
                visible = uiState.pages.isNotEmpty(),
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                LiquidGlassCameraSurface(
                    shape = RoundedCornerShape(20.dp),
                    accentHighlighted = false,
                    elevation = 10.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            uiState.pages.forEachIndexed { idx, p ->
                                val thumbFile = p.enhancedPreviewFile ?: p.croppedPreviewFile ?: p.rawFile
                                Box(
                                    modifier = Modifier
                                        .size(width = 36.dp, height = 46.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .border(1.5.dp, BurntOrange.copy(alpha = 0.85f), RoundedCornerShape(6.dp))
                                        .clickable {
                                            scannerVm.selectPage(idx)
                                            scannerVm.navigateToStep(ScannerStep.ENHANCE)
                                        }
                                ) {
                                    AsyncImage(
                                        model = thumbFile,
                                        contentDescription = "Scanned page ${idx + 1}",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    Surface(
                                        color = BurntOrange,
                                        shape = RoundedCornerShape(bottomEnd = 4.dp),
                                        modifier = Modifier.align(Alignment.TopStart)
                                    ) {
                                        Text(
                                            text = "${idx + 1}",
                                            color = Color.White,
                                            style = MaterialTheme.typography.labelSmall,
                                            modifier = Modifier.padding(horizontal = 3.dp)
                                        )
                                    }
                                }
                            }
                        }
                        Surface(
                            color = BurntOrange,
                            shape = RoundedCornerShape(99.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(99.dp))
                                .clickable { scannerVm.navigateToStep(ScannerStep.ENHANCE) }
                                .testTag("camera_review_pages_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                BadgedBox(
                                    badge = {
                                        Badge(containerColor = Color.White, contentColor = BurntOrange) {
                                            Text("${uiState.pages.size}")
                                        }
                                    }
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.ArrowForward,
                                        contentDescription = "Review scanned pages",
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Text("Done", color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            }

            LiquidGlassCameraSurface(
                shape = RoundedCornerShape(28.dp),
                accentHighlighted = false,
                elevation = 18.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Preserved 5 thumb controls: Pro On/Off, 4-mode Flash, Grid, Auto, Batch (silent toggles)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CameraToggleChip(
                            icon = Icons.Default.DocumentScanner,
                            label = if (uiState.smartScanEnabled) "Pro On" else "Pro Off",
                            active = uiState.smartScanEnabled,
                            enabled = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("camera_smart_toggle_chip"),
                            onClick = { scannerVm.toggleSmartScan() }
                        )
                        val flashIcon = when (uiState.flashMode) {
                            ScanFlashMode.OFF -> Icons.Default.FlashOff
                            ScanFlashMode.AUTO -> Icons.Default.FlashAuto
                            ScanFlashMode.ON -> Icons.Default.FlashOn
                            ScanFlashMode.TORCH -> Icons.Default.FlashlightOn
                        }
                        val flashLabel = when (uiState.flashMode) {
                            ScanFlashMode.OFF -> "Flash"
                            ScanFlashMode.AUTO -> "Auto"
                            ScanFlashMode.ON -> "Flash On"
                            ScanFlashMode.TORCH -> "Torch"
                        }
                        CameraToggleChip(
                            icon = flashIcon,
                            label = flashLabel,
                            active = uiState.flashMode != ScanFlashMode.OFF,
                            enabled = uiState.hasFlashUnit,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                val nextFlash = scannerVm.cycleFlashMode()
                                onPersistFlashMode(nextFlash)
                            }
                        )
                        CameraToggleChip(
                            icon = if (uiState.showGrid) Icons.Default.GridOn else Icons.Default.GridOff,
                            label = "Grid",
                            active = uiState.showGrid,
                            enabled = true,
                            modifier = Modifier.weight(1f),
                            onClick = { scannerVm.toggleGrid() }
                        )
                        CameraToggleChip(
                            icon = Icons.Default.AutoMode,
                            label = if (uiState.autoCaptureEnabled && uiState.smartScanEnabled) "Auto On" else "Auto",
                            active = uiState.autoCaptureEnabled && uiState.smartScanEnabled,
                            enabled = uiState.smartScanEnabled,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                val nextAuto = scannerVm.toggleAutoCapture()
                                onPersistAutoCapture(nextAuto)
                            }
                        )
                        CameraToggleChip(
                            icon = Icons.Default.Layers,
                            label = if (uiState.batchModeEnabled) "Batch On" else "Batch",
                            active = uiState.batchModeEnabled,
                            enabled = true,
                            modifier = Modifier.weight(1f),
                            onClick = { scannerVm.toggleBatchMode() }
                        )
                    }

                    // Google-Files-style Bottom Shutter Row: Gallery (bottom-left) | Big Shutter (center) | Auto-Capture Ring w/ Stop (bottom-right)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LiquidGlassCameraSurface(
                            shape = CircleShape,
                            accentHighlighted = false,
                            elevation = 8.dp,
                            modifier = Modifier
                                .size(54.dp)
                                .clip(CircleShape)
                                .clickable(onClick = onPickFromGallery)
                                .testTag("camera_gallery_button")
                        ) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Default.PhotoLibrary,
                                    contentDescription = "Import from gallery",
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }

                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(80.dp)
                                .scale(shutterScale)
                                .clip(CircleShape)
                                .background(
                                    Brush.radialGradient(
                                        colors = listOf(
                                            Color.White.copy(alpha = 0.24f),
                                            Color.White.copy(alpha = 0.09f)
                                        )
                                    ),
                                    CircleShape
                                )
                                .border(
                                    width = 1.25.dp,
                                    brush = Brush.verticalGradient(
                                        listOf(
                                            Color.White.copy(alpha = 0.58f),
                                            Color.White.copy(alpha = 0.16f)
                                        )
                                    ),
                                    shape = CircleShape
                                )
                                .clickable(enabled = !isCapturing && !uiState.isBusy) { triggerCapture() }
                                .testTag("camera_shutter_button")
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(62.dp)
                                    .shadow(8.dp, CircleShape, ambientColor = BurntOrange.copy(alpha = 0.35f))
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(
                                                Color.White,
                                                Color(0xFFF3EFEA)
                                            )
                                        ),
                                        CircleShape
                                    )
                                    .border(3.dp, BurntOrange, CircleShape)
                            )
                        }

                        // Bottom-right Auto-Capture clockwise progress ring (tap to cancel/pause or resume)
                        val smoothProgress by animateFloatAsState(
                            targetValue = if (uiState.autoCaptureEnabled && !uiState.autoCapturePausedByUser) {
                                uiState.autoCaptureProgress
                            } else 0f,
                            animationSpec = tween(durationMillis = 120),
                            label = "autoRingArc"
                        )
                        val autoActive = uiState.smartScanEnabled && uiState.autoCaptureEnabled && !uiState.autoCapturePausedByUser
                        LiquidGlassCameraSurface(
                            shape = CircleShape,
                            accentHighlighted = autoActive && smoothProgress > 0.04f,
                            elevation = 8.dp,
                            modifier = Modifier
                                .size(54.dp)
                                .clip(CircleShape)
                                .clickable(enabled = uiState.smartScanEnabled) {
                                    val wasOff = !uiState.autoCaptureEnabled
                                    scannerVm.toggleAutoCapturePause()
                                    if (wasOff) onPersistAutoCapture(true)
                                }
                                .testTag("camera_auto_ring_button")
                        ) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Canvas(modifier = Modifier.fillMaxSize().padding(4.dp)) {
                                    drawCircle(
                                        color = Color.White.copy(alpha = if (autoActive) 0.28f else 0.14f),
                                        style = Stroke(width = 3.dp.toPx())
                                    )
                                    if (smoothProgress > 0.01f) {
                                        drawArc(
                                            color = BurntOrange,
                                            startAngle = -90f,
                                            sweepAngle = smoothProgress * 360f,
                                            useCenter = false,
                                            style = Stroke(width = 3.6.dp.toPx(), cap = StrokeCap.Round)
                                        )
                                    }
                                }
                                Icon(
                                    imageVector = if (autoActive) Icons.Default.Stop else Icons.Default.PlayArrow,
                                    contentDescription = if (autoActive) "Pause auto capture" else "Enable auto capture",
                                    tint = if (autoActive) Color.White else Color.White.copy(alpha = 0.65f),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }

            Text(
                text = "Scans stay on your device.",
                color = Color.White.copy(alpha = 0.66f),
                style = MaterialTheme.typography.labelSmall,
                textAlign = TextAlign.Center
            )
        }
    }
}

private fun buildRoundedQuadPath(pts: List<Offset>, cornerRadiusPx: Float): Path {
    val path = Path()
    if (pts.size != 4) return path
    val n = 4
    for (i in 0 until n) {
        val prev = pts[(i - 1 + n) % n]
        val curr = pts[i]
        val next = pts[(i + 1) % n]
        val v1 = Offset(prev.x - curr.x, prev.y - curr.y)
        val v2 = Offset(next.x - curr.x, next.y - curr.y)
        val l1 = kotlin.math.hypot(v1.x, v1.y).coerceAtLeast(1f)
        val l2 = kotlin.math.hypot(v2.x, v2.y).coerceAtLeast(1f)
        val r = cornerRadiusPx.coerceAtMost(minOf(l1, l2) * 0.35f)
        val pStart = Offset(curr.x + v1.x / l1 * r, curr.y + v1.y / l1 * r)
        val pEnd = Offset(curr.x + v2.x / l2 * r, curr.y + v2.y / l2 * r)
        if (i == 0) {
            path.moveTo(pStart.x, pStart.y)
        } else {
            path.lineTo(pStart.x, pStart.y)
        }
        path.quadraticTo(curr.x, curr.y, pEnd.x, pEnd.y)
    }
    path.close()
    return path
}

@Composable
private fun LiquidGlassCameraSurface(
    shape: Shape,
    accentHighlighted: Boolean,
    elevation: Dp,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val fillBrush = remember(accentHighlighted) {
        if (accentHighlighted) {
            Brush.verticalGradient(
                colors = listOf(
                    Color(0xCC331B0E),
                    Color(0xDD1A0E08)
                )
            )
        } else {
            Brush.verticalGradient(
                colors = listOf(
                    Color(0xA61D2433),
                    Color(0xCC0D111A)
                )
            )
        }
    }
    val rimBrush = remember(accentHighlighted) {
        if (accentHighlighted) {
            Brush.verticalGradient(
                colors = listOf(
                    BurntOrange.copy(alpha = 0.92f),
                    BurntOrange.copy(alpha = 0.42f)
                )
            )
        } else {
            Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.36f),
                    Color.White.copy(alpha = 0.08f),
                    Color.White.copy(alpha = 0.16f)
                )
            )
        }
    }

    Box(
        modifier = modifier
            .shadow(
                elevation = elevation,
                shape = shape,
                ambientColor = if (accentHighlighted) BurntOrange.copy(alpha = 0.45f) else Color.Black.copy(alpha = 0.55f),
                spotColor = if (accentHighlighted) BurntOrange.copy(alpha = 0.45f) else Color.Black.copy(alpha = 0.55f)
            )
            .clip(shape)
            .background(fillBrush, shape)
            .drawBehind {
                drawRect(
                    brush = Brush.verticalGradient(
                        0f to Color.White.copy(alpha = if (accentHighlighted) 0.14f else 0.12f),
                        0.45f to Color.White.copy(alpha = 0.03f),
                        1f to Color.Transparent
                    )
                )
            }
            .border(
                width = if (accentHighlighted) 1.5.dp else 1.dp,
                brush = rimBrush,
                shape = shape
            )
    ) {
        content()
    }
}

@Composable
private fun LiquidGlassCameraCircleButton(
    onClick: () -> Unit,
    contentDescription: String,
    icon: ImageVector,
    accent: Boolean = false,
    modifier: Modifier = Modifier
) {
    LiquidGlassCameraSurface(
        shape = CircleShape,
        accentHighlighted = accent,
        elevation = 8.dp,
        modifier = modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = contentDescription, tint = if (accent) BurntOrange else Color.White)
        }
    }
}

@Composable
private fun CameraToggleChip(
    icon: ImageVector,
    label: String,
    active: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val bgBrush = when {
        !enabled -> Brush.verticalGradient(
            listOf(Color.White.copy(alpha = 0.05f), Color.White.copy(alpha = 0.03f))
        )
        active -> Brush.verticalGradient(
            listOf(BurntOrange.copy(alpha = 0.96f), BurntOrange.copy(alpha = 0.78f))
        )
        else -> Brush.verticalGradient(
            listOf(Color.White.copy(alpha = 0.18f), Color.White.copy(alpha = 0.08f))
        )
    }
    val borderBrush = when {
        !enabled -> Brush.verticalGradient(
            listOf(Color.White.copy(alpha = 0.10f), Color.White.copy(alpha = 0.04f))
        )
        active -> Brush.verticalGradient(
            listOf(Color.White.copy(alpha = 0.50f), BurntOrange.copy(alpha = 0.45f))
        )
        else -> Brush.verticalGradient(
            listOf(Color.White.copy(alpha = 0.30f), Color.White.copy(alpha = 0.08f))
        )
    }

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(16.dp))
            .background(bgBrush, RoundedCornerShape(16.dp))
            .border(1.dp, borderBrush, RoundedCornerShape(16.dp))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 7.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Icon(
                icon,
                contentDescription = label,
                tint = if (enabled) Color.White else Color.White.copy(alpha = 0.35f),
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                color = if (enabled) Color.White else Color.White.copy(alpha = 0.35f),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
