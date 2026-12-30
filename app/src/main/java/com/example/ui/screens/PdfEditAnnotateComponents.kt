package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.automirrored.filled.AlignHorizontalLeft
import androidx.compose.material.icons.automirrored.filled.AlignHorizontalRight
import androidx.compose.material.icons.filled.AlignHorizontalCenter
import androidx.compose.material.icons.filled.AlignVerticalBottom
import androidx.compose.material.icons.filled.AlignVerticalCenter
import androidx.compose.material.icons.filled.AlignVerticalTop
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.BorderColor
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.FormatStrikethrough
import androidx.compose.material.icons.filled.FormatUnderlined
import androidx.compose.material.icons.filled.Highlight
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.outlined.CenterFocusStrong
import androidx.compose.material.icons.outlined.FitScreen
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.MarkupKind
import com.example.model.PdfAnnotation
import com.example.model.PdfEditTool
import com.example.model.PdfWorkspaceTab
import com.example.model.ShapeKind
import com.example.ui.components.SignaturePadDialog
import com.example.ui.components.glassBarContainerColor
import com.example.ui.components.glassBarHairlineColor
import com.example.ui.components.liquidGlassSurface
import com.example.ui.theme.BurntOrange
import com.example.viewmodel.MainViewModel
import com.example.viewmodel.PdfAnnotAlign
import com.example.viewmodel.PdfUiState
import com.example.viewmodel.PdfWorkspaceViewModel
import com.example.viewmodel.PdfZoomMath
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

private enum class PdfEditSubPanel { NONE, POSITION, RELATIVE_POSITION }
private enum class ActiveHandleMode { NONE, MOVE, RESIZE, ROTATE }

@Composable
fun PdfAnnotationOverlayCanvas(
    annotations: List<PdfAnnotation>,
    selectedAnnotationId: String? = null
) {
    val textPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.LEFT
        }
    }
    val bmpPaint = remember { Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG) }

    Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        for (ann in annotations) {
            val isSelected = ann.id == selectedAnnotationId
            when (ann) {
                is PdfAnnotation.MarkupRect -> {
                    val left = ann.normLeft * w
                    val top = ann.normTop * h
                    val rectW = ((ann.normRight - ann.normLeft) * w).coerceAtLeast(2f)
                    val rectH = ((ann.normBottom - ann.normTop) * h).coerceAtLeast(2f)
                    val col = Color(ann.colorArgb)
                    val strokePx = (ann.strokeWidthPt * 2f).coerceIn(2f, 16f)
                    when (ann.kind) {
                        MarkupKind.HIGHLIGHT -> drawRect(
                            col.copy(alpha = (0.35f * ann.opacity).coerceIn(0.08f, 0.75f)),
                            Offset(left, top),
                            Size(rectW, rectH)
                        )
                        MarkupKind.WHITEOUT -> drawRect(Color.White, Offset(left, top), Size(rectW, rectH))
                        MarkupKind.UNDERLINE -> drawLine(
                            col.copy(alpha = ann.opacity),
                            Offset(left, top + rectH),
                            Offset(left + rectW, top + rectH),
                            strokeWidth = strokePx
                        )
                        MarkupKind.STRIKE -> drawLine(
                            col.copy(alpha = ann.opacity),
                            Offset(left, top + rectH / 2f),
                            Offset(left + rectW, top + rectH / 2f),
                            strokeWidth = strokePx
                        )
                    }
                }

                is PdfAnnotation.FreehandPath -> {
                    if (ann.points.size >= 2) {
                        val path = Path().apply {
                            moveTo(ann.points.first().first * w, ann.points.first().second * h)
                            ann.points.drop(1).forEach { lineTo(it.first * w, it.second * h) }
                        }
                        drawPath(
                            path = path,
                            color = Color(ann.colorArgb).copy(alpha = ann.opacity),
                            style = Stroke(width = (ann.strokeWidthPt * 2f).coerceIn(2f, 24f), cap = StrokeCap.Round)
                        )
                    }
                }

                is PdfAnnotation.Shape -> {
                    val x1 = ann.normStartX * w
                    val y1 = ann.normStartY * h
                    val x2 = ann.normEndX * w
                    val y2 = ann.normEndY * h
                    val col = Color(ann.colorArgb).copy(alpha = ann.opacity)
                    val strokePx = (ann.strokeWidthPt * 2f).coerceIn(2f, 20f)
                    when (ann.kind) {
                        ShapeKind.RECTANGLE -> drawRect(
                            color = col,
                            topLeft = Offset(minOf(x1, x2), minOf(y1, y2)),
                            size = Size(kotlin.math.abs(x2 - x1), kotlin.math.abs(y2 - y1)),
                            style = Stroke(strokePx)
                        )
                        ShapeKind.ELLIPSE -> drawOval(
                            color = col,
                            topLeft = Offset(minOf(x1, x2), minOf(y1, y2)),
                            size = Size(kotlin.math.abs(x2 - x1), kotlin.math.abs(y2 - y1)),
                            style = Stroke(strokePx)
                        )
                        ShapeKind.LINE -> drawLine(col, Offset(x1, y1), Offset(x2, y2), strokeWidth = strokePx, cap = StrokeCap.Round)
                        ShapeKind.ARROW -> {
                            drawLine(col, Offset(x1, y1), Offset(x2, y2), strokeWidth = strokePx, cap = StrokeCap.Round)
                            val angle = atan2((y2 - y1).toDouble(), (x2 - x1).toDouble())
                            val headLen = (strokePx * 4.5f).coerceIn(14f, 34f)
                            val a1 = angle - Math.PI / 6.0
                            val a2 = angle + Math.PI / 6.0
                            drawLine(
                                col,
                                Offset(x2, y2),
                                Offset((x2 - headLen * cos(a1)).toFloat(), (y2 - headLen * sin(a1)).toFloat()),
                                strokeWidth = strokePx,
                                cap = StrokeCap.Round
                            )
                            drawLine(
                                col,
                                Offset(x2, y2),
                                Offset((x2 - headLen * cos(a2)).toFloat(), (y2 - headLen * sin(a2)).toFloat()),
                                strokeWidth = strokePx,
                                cap = StrokeCap.Round
                            )
                        }
                    }
                }

                is PdfAnnotation.TextBox -> {
                    val ax = ann.normX * w
                    val ay = ann.normY * h
                    val scaledTextPx = (ann.fontSizePt * (w / 460f)).coerceIn(14f, 96f)
                    textPaint.color = ann.colorArgb
                    textPaint.alpha = (ann.opacity * 255).roundToInt().coerceIn(20, 255)
                    textPaint.textSize = scaledTextPx
                    val style = when {
                        ann.isBold && ann.isItalic -> Typeface.BOLD_ITALIC
                        ann.isBold -> Typeface.BOLD
                        ann.isItalic -> Typeface.ITALIC
                        else -> Typeface.NORMAL
                    }
                    textPaint.typeface = Typeface.create(Typeface.SANS_SERIF, style)
                    val measuredW = textPaint.measureText(ann.text).coerceAtLeast(scaledTextPx * 1.5f)
                    val cx = ax + measuredW / 2f
                    val cy = ay - scaledTextPx / 2f

                    rotate(degrees = ann.rotationDeg, pivot = Offset(cx, cy)) {
                        drawContext.canvas.nativeCanvas.drawText(ann.text, ax, ay, textPaint)
                        if (isSelected) {
                            val pad = 8f
                            val boxLeft = ax - pad
                            val boxTop = ay - scaledTextPx - pad
                            val boxW = measuredW + pad * 2f
                            val boxH = scaledTextPx + pad * 2f
                            drawRect(
                                color = BurntOrange,
                                topLeft = Offset(boxLeft, boxTop),
                                size = Size(boxW, boxH),
                                style = Stroke(width = 3f)
                            )
                            // Bottom-right resize handle
                            drawCircle(BurntOrange, radius = 11f, center = Offset(boxLeft + boxW, boxTop + boxH))
                            drawCircle(Color.White, radius = 6f, center = Offset(boxLeft + boxW, boxTop + boxH))
                            // Top center rotation handle
                            val rotCenter = Offset(boxLeft + boxW / 2f, boxTop - 26f)
                            drawLine(BurntOrange, Offset(boxLeft + boxW / 2f, boxTop), rotCenter, strokeWidth = 2.5f)
                            drawCircle(BurntOrange, radius = 10f, center = rotCenter)
                        }
                    }
                }

                is PdfAnnotation.BitmapStamp -> {
                    val bx = ann.normX * w
                    val by = ann.normY * h
                    val bw = (ann.normWidth * w).coerceAtLeast(24f)
                    val bh = (ann.normHeight * h).coerceAtLeast(24f)
                    val cx = bx + bw / 2f
                    val cy = by + bh / 2f

                    rotate(degrees = ann.rotationDeg, pivot = Offset(cx, cy)) {
                        if (!ann.bitmap.isRecycled) {
                            bmpPaint.alpha = (ann.opacity * 255).roundToInt().coerceIn(20, 255)
                            drawContext.canvas.nativeCanvas.drawBitmap(
                                ann.bitmap,
                                null,
                                RectF(bx, by, bx + bw, by + bh),
                                bmpPaint
                            )
                        }
                        if (isSelected) {
                            drawRect(
                                color = BurntOrange,
                                topLeft = Offset(bx, by),
                                size = Size(bw, bh),
                                style = Stroke(width = 3.5f)
                            )
                            // Bottom-right resize handle
                            drawCircle(BurntOrange, radius = 12f, center = Offset(bx + bw, by + bh))
                            drawCircle(Color.White, radius = 6f, center = Offset(bx + bw, by + bh))
                            // Top center rotation handle
                            val rotCenter = Offset(bx + bw / 2f, by - 28f)
                            drawLine(BurntOrange, Offset(bx + bw / 2f, by), rotCenter, strokeWidth = 2.5f)
                            drawCircle(BurntOrange, radius = 11f, center = rotCenter)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PdfEditModeView(
    state: PdfUiState,
    pdfVm: PdfWorkspaceViewModel,
    mainVm: MainViewModel,
    hasSeenCoachMark: Boolean,
    isDark: Boolean,
    reduceTransparency: Boolean,
    reduceMotion: Boolean,
    onDoneToViewer: () -> Unit,
    onSwitchToAnnotate: (() -> Unit)? = null
) {
    val context = LocalContext.current
    var showTextPrompt by remember { mutableStateOf<Pair<Float, Float>?>(null) }
    var editingTextId by remember { mutableStateOf<String?>(null) }
    var textDraft by remember { mutableStateOf("") }
    var textBold by remember { mutableStateOf(false) }
    var textItalic by remember { mutableStateOf(false) }
    var textSizePt by remember { mutableFloatStateOf(16f) }

    var showSignatureDialog by remember { mutableStateOf(false) }
    var showWatermarkSheet by remember { mutableStateOf(false) }
    var showStylePopover by remember { mutableStateOf(false) }
    var activeSubPanel by remember { mutableStateOf(PdfEditSubPanel.NONE) }
    var nudgeStepPx by remember { mutableIntStateOf(6) }
    var snapshotAnnotationsBeforePanel by remember { mutableStateOf<List<PdfAnnotation>?>(null) }

    var activeHandleMode by remember { mutableStateOf(ActiveHandleMode.NONE) }
    var whiteoutDragStart by remember { mutableStateOf<Offset?>(null) }
    var whiteoutDragEnd by remember { mutableStateOf<Offset?>(null) }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            runCatching {
                val f = mainVm.fileHelper.workspaceDir().resolve("stamp_${System.currentTimeMillis()}.png")
                context.contentResolver.openInputStream(uri)?.use { inp -> f.outputStream().use { inp.copyTo(it) } }
                BitmapFactory.decodeFile(f.absolutePath)
            }.getOrNull()?.let { bmp ->
                val ratio = bmp.height.toFloat() / bmp.width.toFloat().coerceAtLeast(1f)
                val nw = 0.34f
                val nh = (nw * ratio * 0.72f).coerceIn(0.08f, 0.45f)
                pdfVm.addAnnotation(
                    PdfAnnotation.BitmapStamp(
                        pageIndex = state.currentPage,
                        normX = 0.28f,
                        normY = 0.25f,
                        normWidth = nw,
                        normHeight = nh,
                        bitmap = bmp,
                        opacity = state.activeOpacity
                    ),
                    selectAfter = true
                )
                pdfVm.setEditTool(PdfEditTool.NONE)
            }
        }
    }

    if (showSignatureDialog) {
        SignaturePadDialog(
            onDismiss = { showSignatureDialog = false },
            onConfirmBitmap = { bmp ->
                showSignatureDialog = false
                pdfVm.addAnnotation(
                    PdfAnnotation.BitmapStamp(
                        pageIndex = state.currentPage,
                        normX = 0.25f,
                        normY = 0.65f,
                        normWidth = 0.38f,
                        normHeight = 0.14f,
                        bitmap = bmp,
                        isSignature = true,
                        opacity = 1f
                    ),
                    selectAfter = true
                )
                pdfVm.setEditTool(PdfEditTool.NONE)
            }
        )
    }

    if (showTextPrompt != null) {
        AlertDialog(
            onDismissRequest = {
                showTextPrompt = null
                editingTextId = null
            },
            title = { Text(if (editingTextId != null) "Edit Text" else "Add Text", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = textDraft,
                        onValueChange = { textDraft = it },
                        label = { Text("Your text") },
                        placeholder = { Text("Type something to place on this page") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Size", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                            Text("${textSizePt.roundToInt()} pt", style = MaterialTheme.typography.labelSmall, color = BurntOrange)
                        }
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf("Small" to 12f, "Normal" to 16f, "Large" to 22f, "Title" to 30f).forEach { (label, pt) ->
                                FilterChip(
                                    selected = kotlin.math.abs(textSizePt - pt) < 1.5f,
                                    onClick = { textSizePt = pt },
                                    label = { Text(label) }
                                )
                            }
                        }
                        Slider(
                            value = textSizePt,
                            onValueChange = { textSizePt = it },
                            valueRange = 10f..40f,
                            colors = SliderDefaults.colors(thumbColor = BurntOrange, activeTrackColor = BurntOrange)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = textBold, onClick = { textBold = !textBold }, label = { Text("Bold", fontWeight = FontWeight.Bold) })
                        FilterChip(selected = textItalic, onClick = { textItalic = !textItalic }, label = { Text("Italic") })
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PdfEditorSwatches.forEach { argb ->
                            val selectedColor = state.activeColorArgb == argb
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .clickable { pdfVm.setEditColor(argb) },
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(if (selectedColor) 28.dp else 24.dp)
                                        .clip(CircleShape)
                                        .background(Color(argb))
                                        .border(
                                            width = if (selectedColor) 2.5.dp else 1.dp,
                                            color = if (selectedColor) BurntOrange else MaterialTheme.colorScheme.outline,
                                            shape = CircleShape
                                        )
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val (nx, ny) = showTextPrompt!!
                        val existingId = editingTextId
                        if (existingId != null && textDraft.isNotBlank()) {
                            pdfVm.updateAnnotationCommitted(existingId) { ann ->
                                if (ann is PdfAnnotation.TextBox) {
                                    ann.copy(
                                        text = textDraft,
                                        isBold = textBold,
                                        isItalic = textItalic,
                                        fontSizePt = textSizePt,
                                        colorArgb = state.activeColorArgb
                                    )
                                } else ann
                            }
                        } else if (textDraft.isNotBlank()) {
                            pdfVm.addAnnotation(
                                PdfAnnotation.TextBox(
                                    pageIndex = state.currentPage,
                                    normX = nx,
                                    normY = ny,
                                    text = textDraft,
                                    fontSizePt = textSizePt,
                                    isBold = textBold,
                                    isItalic = textItalic,
                                    opacity = state.activeOpacity,
                                    colorArgb = state.activeColorArgb
                                ),
                                selectAfter = true
                            )
                            pdfVm.setEditTool(PdfEditTool.NONE)
                        }
                        textDraft = ""
                        editingTextId = null
                        showTextPrompt = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BurntOrange, contentColor = Color.White)
                ) { Text(if (editingTextId != null) "Save Changes" else "Add to Page") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showTextPrompt = null
                    editingTextId = null
                }) { Text("Cancel") }
            }
        )
    }

    if (showWatermarkSheet) {
        var wmText by remember { mutableStateOf(state.watermark.text) }
        var hfHeader by remember { mutableStateOf(state.headerFooter.headerText) }
        var hfFooter by remember { mutableStateOf(state.headerFooter.footerText) }
        var includePageNums by remember { mutableStateOf(state.headerFooter.includePageNumbers) }
        var cropSlider by remember { mutableFloatStateOf(state.cropConfig.leftPercent.coerceIn(0f, 25f)) }

        AlertDialog(
            onDismissRequest = { showWatermarkSheet = false },
            title = { Text("Page Setup", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Watermark", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        OutlinedTextField(
                            value = wmText,
                            onValueChange = { wmText = it },
                            placeholder = { Text("e.g. CONFIDENTIAL") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf("CONFIDENTIAL", "DRAFT", "COPY").forEach { preset ->
                                FilterChip(
                                    selected = wmText.equals(preset, ignoreCase = true),
                                    onClick = { wmText = preset },
                                    label = { Text(preset) }
                                )
                            }
                            if (wmText.isNotBlank()) {
                                FilterChip(
                                    selected = false,
                                    onClick = { wmText = "" },
                                    label = { Text("Clear") }
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Header & Footer", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        OutlinedTextField(
                            value = hfHeader,
                            onValueChange = { hfHeader = it },
                            label = { Text("Top header (optional)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = hfFooter,
                            onValueChange = { hfFooter = it },
                            label = { Text("Bottom footer (optional)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { includePageNums = !includePageNums }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Add page numbers", style = MaterialTheme.typography.bodyMedium)
                            Switch(checked = includePageNums, onCheckedChange = { includePageNums = it })
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Trim margins", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                            Text("${cropSlider.roundToInt()}%", style = MaterialTheme.typography.labelMedium, color = BurntOrange, fontWeight = FontWeight.Bold)
                        }
                        Slider(
                            value = cropSlider,
                            onValueChange = { cropSlider = it },
                            valueRange = 0f..25f,
                            colors = SliderDefaults.colors(thumbColor = BurntOrange, activeTrackColor = BurntOrange)
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        pdfVm.updateWatermark(state.watermark.copy(text = wmText.trim()))
                        pdfVm.updateHeaderFooter(state.headerFooter.copy(headerText = hfHeader.trim(), footerText = hfFooter.trim(), includePageNumbers = includePageNums))
                        val c = cropSlider.coerceIn(0f, 25f)
                        pdfVm.updateCrop(state.cropConfig.copy(leftPercent = c, topPercent = c, rightPercent = c, bottomPercent = c))
                        showWatermarkSheet = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BurntOrange, contentColor = Color.White)
                ) { Text("Apply") }
            },
            dismissButton = {
                TextButton(onClick = { showWatermarkSheet = false }) { Text("Cancel") }
            }
        )
    }

    val selectedAnn = state.annotations.firstOrNull {
        it.id == state.selectedAnnotationId && it.pageIndex == state.currentPage
    }
    val hasMovableSelection = selectedAnn is PdfAnnotation.TextBox || selectedAnn is PdfAnnotation.BitmapStamp

    Column(modifier = Modifier.fillMaxSize()) {
        // Unified slim top action bar
        PdfEditorTopActionBar(
            isMarkupMode = false,
            isDark = isDark,
            reduceTransparency = reduceTransparency,
            saveButtonTag = "pdf_edit_save_button",
            activeColorArgb = state.activeColorArgb,
            onSwitchMode = if (onSwitchToAnnotate != null) {
                { toMarkup -> if (toMarkup) onSwitchToAnnotate() }
            } else null,
            onColorDotClick = { showStylePopover = !showStylePopover },
            onDone = onDoneToViewer,
            onSave = {
                pdfVm.bakeAnnotationsToPdf(
                    onSaved = { newFile ->
                        mainVm.updateActiveSessionFile(newFile)
                        mainVm.requestSaveAs(
                            newFile,
                            mainVm.reservePaperlyName("pdf").fullFileName,
                            "application/pdf"
                        )
                    },
                    onError = { mainVm.showToast(it, com.example.ui.components.MessageType.ERROR) }
                )
            }
        )

        PdfEditorStylePopover(
            visible = showStylePopover,
            isDark = isDark,
            reduceTransparency = reduceTransparency,
            reduceMotion = reduceMotion,
            activeColorArgb = state.activeColorArgb,
            strokeWidthPt = null,
            opacity = state.activeOpacity,
            onSelectColor = { argb ->
                pdfVm.setEditColor(argb)
                val sel = selectedAnn as? PdfAnnotation.TextBox
                if (sel != null) {
                    pdfVm.updateAnnotationCommitted(sel.id) { item ->
                        if (item is PdfAnnotation.TextBox) item.copy(colorArgb = argb) else item
                    }
                }
            },
            onOpacityChange = { pdfVm.setAnnotationOpacity(it) },
            onClose = { showStylePopover = false }
        )

        // Interactive Page Canvas + Coach Mark
        val editScope = rememberCoroutineScope()
        val editScale = remember(state.currentPage, state.currentFile) { Animatable(1f) }
        val editPanX = remember(state.currentPage, state.currentFile) { Animatable(0f) }
        val editPanY = remember(state.currentPage, state.currentFile) { Animatable(0f) }
        var canvasWidthPx by remember { mutableFloatStateOf(1f) }
        var canvasHeightPx by remember { mutableFloatStateOf(1f) }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clipToBounds()
                .onSizeChanged {
                    canvasWidthPx = it.width.toFloat().coerceAtLeast(1f)
                    canvasHeightPx = it.height.toFloat().coerceAtLeast(1f)
                }
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(14.dp),
            contentAlignment = Alignment.Center
        ) {
            val bmp by produceState<Bitmap?>(initialValue = null, state.currentPage, state.currentFile) {
                value = pdfVm.getOrRenderPage(state.currentPage, 1080, false)
            }
            val currentPageAnnotations = remember(state.annotations, state.currentPage) {
                state.annotations.filter { it.pageIndex == state.currentPage }
            }

            if (bmp != null && !bmp!!.isRecycled) {
                val ratio = bmp!!.width.toFloat() / bmp!!.height.toFloat().coerceAtLeast(1f)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(ratio)
                        .graphicsLayer {
                            scaleX = editScale.value
                            scaleY = editScale.value
                            translationX = editPanX.value
                            translationY = editPanY.value
                        }
                        .clip(RoundedCornerShape(6.dp))
                        .pointerInput(state.activeEditTool, state.currentPage, currentPageAnnotations, state.selectedAnnotationId) {
                            detectTapGestures(
                                onDoubleTap = { offset ->
                                    val nx = (offset.x / size.width).coerceIn(0f, 1f)
                                    val ny = (offset.y / size.height).coerceIn(0f, 1f)
                                    val hitBox = hitTestTextOrStamp(currentPageAnnotations, nx, ny) as? PdfAnnotation.TextBox
                                    if (hitBox != null) {
                                        editingTextId = hitBox.id
                                        textDraft = hitBox.text
                                        textBold = hitBox.isBold
                                        textItalic = hitBox.isItalic
                                        textSizePt = hitBox.fontSizePt
                                        showTextPrompt = hitBox.normX to hitBox.normY
                                    } else {
                                        val pw = size.width.toFloat().coerceAtLeast(1f)
                                        val ph = size.height.toFloat().coerceAtLeast(1f)
                                        val curS = editScale.value
                                        val curTx = editPanX.value
                                        val curTy = editPanY.value
                                        editScope.launch {
                                            val blocks = pdfVm.getCachedTextBlocks(state.currentPage)
                                                ?: pdfVm.getOrExtractPageTextBlocks(state.currentPage)
                                            val targetS = if (curS > 1.08f) {
                                                1f
                                            } else {
                                                PdfZoomMath.computeSmartZoomInScale(
                                                    blocks = blocks,
                                                    tapNormX = nx,
                                                    tapNormY = ny,
                                                    currentRelativeScale = curS
                                                ).first
                                            }
                                            val dxCenter = (nx - 0.5f) * pw * curS + curTx
                                            val dyCenter = (ny - 0.5f) * ph * curS + curTy
                                            val maxTx = ((pw * targetS - canvasWidthPx) * 0.5f).coerceAtLeast(0f)
                                            val maxTy = ((ph * targetS - canvasHeightPx) * 0.5f).coerceAtLeast(0f)
                                            val targetTx = (dxCenter - (nx - 0.5f) * pw * targetS).coerceIn(-maxTx, maxTx)
                                            val targetTy = (dyCenter - (ny - 0.5f) * ph * targetS).coerceIn(-maxTy, maxTy)
                                            val spec = tween<Float>(durationMillis = PdfZoomMath.DOUBLE_TAP_ANIM_MS, easing = EaseOut)
                                            coroutineScope {
                                                launch { editScale.animateTo(targetS, spec) }
                                                launch { editPanX.animateTo(targetTx, spec) }
                                                launch { editPanY.animateTo(targetTy, spec) }
                                            }
                                        }
                                    }
                                },
                                onTap = { offset ->
                                    val nx = (offset.x / size.width).coerceIn(0.03f, 0.94f)
                                    val ny = (offset.y / size.height).coerceIn(0.04f, 0.96f)
                                    val hit = hitTestTextOrStamp(currentPageAnnotations, nx, ny)
                                    if (hit != null) {
                                        pdfVm.selectAnnotation(hit.id)
                                    } else if (state.activeEditTool == PdfEditTool.TEXT) {
                                        editingTextId = null
                                        textDraft = ""
                                        showTextPrompt = nx to ny
                                    } else {
                                        pdfVm.selectAnnotation(null)
                                    }
                                }
                            )
                        }
                        .pointerInput(state.activeEditTool, state.currentPage, currentPageAnnotations, state.selectedAnnotationId) {
                            detectDragGestures(
                                onDragStart = { pos ->
                                    val nx = (pos.x / size.width).coerceIn(0f, 1f)
                                    val ny = (pos.y / size.height).coerceIn(0f, 1f)
                                    if (state.activeEditTool == PdfEditTool.WHITEOUT) {
                                        whiteoutDragStart = Offset(nx, ny)
                                        whiteoutDragEnd = Offset(nx, ny)
                                        activeHandleMode = ActiveHandleMode.NONE
                                        return@detectDragGestures
                                    }
                                    val sel = currentPageAnnotations.firstOrNull { it.id == state.selectedAnnotationId }
                                    val mode = detectHandleHit(sel, nx, ny)
                                    if (mode != ActiveHandleMode.NONE && sel != null) {
                                        pdfVm.commitAnnotationSnapshot()
                                        activeHandleMode = mode
                                    } else {
                                        val hit = hitTestTextOrStamp(currentPageAnnotations, nx, ny)
                                        if (hit != null) {
                                            pdfVm.selectAnnotation(hit.id)
                                            pdfVm.commitAnnotationSnapshot()
                                            activeHandleMode = ActiveHandleMode.MOVE
                                        } else {
                                            activeHandleMode = ActiveHandleMode.NONE
                                        }
                                    }
                                },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    val nx = (change.position.x / size.width).coerceIn(0f, 1f)
                                    val ny = (change.position.y / size.height).coerceIn(0f, 1f)
                                    if (state.activeEditTool == PdfEditTool.WHITEOUT && whiteoutDragStart != null) {
                                        whiteoutDragEnd = Offset(nx, ny)
                                        return@detectDragGestures
                                    }
                                    val selId = state.selectedAnnotationId
                                    if (activeHandleMode != ActiveHandleMode.NONE && selId != null) {
                                        val dx = dragAmount.x / size.width
                                        val dy = dragAmount.y / size.height
                                        pdfVm.updateAnnotationLive(selId) { ann ->
                                            when (activeHandleMode) {
                                                ActiveHandleMode.MOVE -> when (ann) {
                                                    is PdfAnnotation.TextBox -> ann.copy(
                                                        normX = (ann.normX + dx).coerceIn(0.02f, 0.94f),
                                                        normY = (ann.normY + dy).coerceIn(0.04f, 0.97f)
                                                    )
                                                    is PdfAnnotation.BitmapStamp -> ann.copy(
                                                        normX = (ann.normX + dx).coerceIn(0f, (1f - ann.normWidth).coerceAtLeast(0f)),
                                                        normY = (ann.normY + dy).coerceIn(0f, (1f - ann.normHeight).coerceAtLeast(0f))
                                                    )
                                                    else -> ann
                                                }
                                                ActiveHandleMode.RESIZE -> when (ann) {
                                                    is PdfAnnotation.BitmapStamp -> ann.copy(
                                                        normWidth = (ann.normWidth + dx).coerceIn(0.08f, 0.92f),
                                                        normHeight = (ann.normHeight + dy).coerceIn(0.05f, 0.92f)
                                                    )
                                                    is PdfAnnotation.TextBox -> ann.copy(
                                                        fontSizePt = (ann.fontSizePt + (dx + dy) * 32f).coerceIn(8f, 52f)
                                                    )
                                                    else -> ann
                                                }
                                                ActiveHandleMode.ROTATE -> when (ann) {
                                                    is PdfAnnotation.BitmapStamp -> {
                                                        val cx = ann.normX + ann.normWidth / 2f
                                                        val cy = ann.normY + ann.normHeight / 2f
                                                        val angle = Math.toDegrees(atan2((ny - cy).toDouble(), (nx - cx).toDouble())).toFloat() + 90f
                                                        ann.copy(rotationDeg = angle)
                                                    }
                                                    is PdfAnnotation.TextBox -> {
                                                        val cx = ann.normX + 0.08f
                                                        val cy = ann.normY - 0.02f
                                                        val angle = Math.toDegrees(atan2((ny - cy).toDouble(), (nx - cx).toDouble())).toFloat() + 90f
                                                        ann.copy(rotationDeg = angle)
                                                    }
                                                    else -> ann
                                                }
                                                ActiveHandleMode.NONE -> ann
                                            }
                                        }
                                    } else if (editScale.value > 1.05f) {
                                        val pw = size.width.toFloat().coerceAtLeast(1f)
                                        val ph = size.height.toFloat().coerceAtLeast(1f)
                                        val maxTx = ((pw * editScale.value - canvasWidthPx) * 0.5f).coerceAtLeast(0f)
                                        val maxTy = ((ph * editScale.value - canvasHeightPx) * 0.5f).coerceAtLeast(0f)
                                        val nextTx = (editPanX.value + dragAmount.x * editScale.value).coerceIn(-maxTx, maxTx)
                                        val nextTy = (editPanY.value + dragAmount.y * editScale.value).coerceIn(-maxTy, maxTy)
                                        editScope.launch {
                                            editPanX.snapTo(nextTx)
                                            editPanY.snapTo(nextTy)
                                        }
                                    }
                                },
                                onDragEnd = {
                                    val wStart = whiteoutDragStart
                                    val wEnd = whiteoutDragEnd
                                    if (state.activeEditTool == PdfEditTool.WHITEOUT && wStart != null && wEnd != null) {
                                        val left = minOf(wStart.x, wEnd.x)
                                        val top = minOf(wStart.y, wEnd.y)
                                        val right = maxOf(wStart.x, wEnd.x)
                                        val bottom = maxOf(wStart.y, wEnd.y)
                                        if ((right - left) > 0.01f && (bottom - top) > 0.01f) {
                                            pdfVm.addAnnotation(
                                                PdfAnnotation.MarkupRect(
                                                    pageIndex = state.currentPage,
                                                    normLeft = left,
                                                    normTop = top,
                                                    normRight = right,
                                                    normBottom = bottom,
                                                    kind = MarkupKind.WHITEOUT,
                                                    colorArgb = android.graphics.Color.WHITE
                                                )
                                            )
                                        }
                                    }
                                    whiteoutDragStart = null
                                    whiteoutDragEnd = null
                                    activeHandleMode = ActiveHandleMode.NONE
                                },
                                onDragCancel = {
                                    whiteoutDragStart = null
                                    whiteoutDragEnd = null
                                    activeHandleMode = ActiveHandleMode.NONE
                                }
                            )
                        }
                ) {
                    Image(
                        bitmap = bmp!!.asImageBitmap(),
                        contentDescription = "Editable PDF Page",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.FillBounds
                    )
                    PdfAnnotationOverlayCanvas(
                        annotations = currentPageAnnotations,
                        selectedAnnotationId = state.selectedAnnotationId
                    )
                    val ws = whiteoutDragStart
                    val we = whiteoutDragEnd
                    if (ws != null && we != null) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val left = minOf(ws.x, we.x) * size.width
                            val top = minOf(ws.y, we.y) * size.height
                            val rw = kotlin.math.abs(we.x - ws.x) * size.width
                            val rh = kotlin.math.abs(we.y - ws.y) * size.height
                            drawRect(Color.White.copy(alpha = 0.85f), Offset(left, top), Size(rw, rh))
                            drawRect(BurntOrange, Offset(left, top), Size(rw, rh), style = Stroke(width = 3f))
                        }
                    }
                }
            }

            // Floating Zoom Reset chip when zoomed in
            if (editScale.value > 1.08f) {
                Surface(
                    color = glassBarContainerColor(isDark, reduceTransparency).copy(alpha = 0.94f),
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, BurntOrange.copy(alpha = 0.45f)),
                    shadowElevation = 4.dp,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 4.dp, end = 4.dp)
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(999.dp))
                        .clickable {
                            editScope.launch {
                                val spec = tween<Float>(durationMillis = 180, easing = EaseOut)
                                coroutineScope {
                                    launch { editScale.animateTo(1f, spec) }
                                    launch { editPanX.animateTo(0f, spec) }
                                    launch { editPanY.animateTo(0f, spec) }
                                }
                            }
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Outlined.FitScreen, contentDescription = null, tint = BurntOrange, modifier = Modifier.size(16.dp))
                        Text("100% Fit", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = BurntOrange)
                    }
                }
            }

            // One-time Coach Mark
            if (!hasSeenCoachMark) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 8.dp)
                        .liquidGlassSurface(
                            isDark = isDark,
                            reduceTransparency = reduceTransparency,
                            cornerRadius = 18.dp,
                            tintColor = BurntOrange.copy(alpha = 0.14f),
                            elevation = 8.dp
                        )
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                        .testTag("pdf_edit_coach_mark")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Default.AutoFixHigh, contentDescription = null, tint = BurntOrange)
                        Text(
                            text = "Pick a tool below, then tap the page",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Button(
                            onClick = { mainVm.markPdfEditCoachMarkSeen() },
                            colors = ButtonDefaults.buttonColors(containerColor = BurntOrange),
                            modifier = Modifier.testTag("pdf_edit_coach_mark_ok")
                        ) {
                            Text("Got it")
                        }
                    }
                }
            }
        }

        // Contextual Selection Action Bar (appears right above the dock when an item is tapped)
        AnimatedVisibility(
            visible = hasMovableSelection && activeSubPanel == PdfEditSubPanel.NONE,
            enter = if (reduceMotion) fadeIn() else slideInVertically(tween(180)) { it } + fadeIn(tween(140)),
            exit = if (reduceMotion) fadeOut() else slideOutVertically(tween(160)) { it } + fadeOut(tween(120))
        ) {
            val selectedTextBox = selectedAnn as? PdfAnnotation.TextBox
            PdfSelectionActionBar(
                isTextBox = selectedTextBox != null,
                activeColorArgb = selectedTextBox?.colorArgb ?: state.activeColorArgb,
                positionActive = activeSubPanel == PdfEditSubPanel.POSITION,
                alignActive = activeSubPanel == PdfEditSubPanel.RELATIVE_POSITION,
                isDark = isDark,
                reduceTransparency = reduceTransparency,
                onEditText = {
                    if (selectedTextBox != null) {
                        editingTextId = selectedTextBox.id
                        textDraft = selectedTextBox.text
                        textBold = selectedTextBox.isBold
                        textItalic = selectedTextBox.isItalic
                        textSizePt = selectedTextBox.fontSizePt
                        showTextPrompt = selectedTextBox.normX to selectedTextBox.normY
                    }
                },
                onScaleDown = {
                    if (selectedTextBox != null) {
                        pdfVm.updateAnnotationCommitted(selectedTextBox.id) { item ->
                            if (item is PdfAnnotation.TextBox) item.copy(fontSizePt = (item.fontSizePt - 2f).coerceIn(8f, 52f)) else item
                        }
                    }
                },
                onScaleUp = {
                    if (selectedTextBox != null) {
                        pdfVm.updateAnnotationCommitted(selectedTextBox.id) { item ->
                            if (item is PdfAnnotation.TextBox) item.copy(fontSizePt = (item.fontSizePt + 2f).coerceIn(8f, 52f)) else item
                        }
                    }
                },
                onTogglePosition = {
                    snapshotAnnotationsBeforePanel = state.annotations
                    activeSubPanel = PdfEditSubPanel.POSITION
                },
                onToggleAlign = {
                    snapshotAnnotationsBeforePanel = state.annotations
                    activeSubPanel = PdfEditSubPanel.RELATIVE_POSITION
                },
                onOpenColor = { showStylePopover = true },
                onDelete = {
                    selectedAnn?.let { pdfVm.deleteAnnotationById(it.id) }
                    activeSubPanel = PdfEditSubPanel.NONE
                }
            )
        }

        // Precision Move / Align Panel
        AnimatedVisibility(
            visible = hasMovableSelection && activeSubPanel != PdfEditSubPanel.NONE,
            enter = if (reduceMotion) fadeIn() else slideInVertically(tween(200)) { it } + fadeIn(tween(150)),
            exit = if (reduceMotion) fadeOut() else slideOutVertically(tween(200)) { it } + fadeOut(tween(150))
        ) {
            PdfEditPositionSubPanel(
                mode = activeSubPanel,
                stepPx = nudgeStepPx,
                onStepChange = { nudgeStepPx = it.coerceIn(1, 30) },
                onNudge = { dxSteps, dySteps ->
                    val normDelta = nudgeStepPx * 0.0028f
                    pdfVm.nudgeSelectedAnnotation(dxSteps * normDelta, dySteps * normDelta)
                },
                onAlign = { align -> pdfVm.alignSelectedAnnotation(align) },
                onApply = {
                    snapshotAnnotationsBeforePanel = null
                    activeSubPanel = PdfEditSubPanel.NONE
                },
                onCancel = {
                    snapshotAnnotationsBeforePanel?.let { backup ->
                        pdfVm.clearAnnotationsForSave(backup)
                    }
                    snapshotAnnotationsBeforePanel = null
                    activeSubPanel = PdfEditSubPanel.NONE
                },
                isDark = isDark,
                reduceTransparency = reduceTransparency
            )
        }

        // Easy Icon-Over-Label Bottom Tool Dock
        Surface(color = glassBarContainerColor(isDark, reduceTransparency)) {
            Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding()) {
                HorizontalDivider(color = glassBarHairlineColor(isDark))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PdfEditorToolButton(
                        icon = Icons.Default.TextFields,
                        label = "Text",
                        selected = state.activeEditTool == PdfEditTool.TEXT,
                        testTag = "pdf_edit_tool_text",
                        onClick = { pdfVm.setEditTool(PdfEditTool.TEXT) }
                    )
                    PdfEditorToolButton(
                        icon = Icons.Default.EditNote,
                        label = "Sign",
                        selected = false,
                        testTag = "pdf_edit_tool_sign",
                        onClick = { showSignatureDialog = true }
                    )
                    PdfEditorToolButton(
                        icon = Icons.Default.Image,
                        label = "Image",
                        selected = false,
                        testTag = "pdf_edit_tool_image",
                        onClick = { imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                    )
                    PdfEditorToolButton(
                        icon = Icons.Default.AutoFixHigh,
                        label = "Whiteout",
                        selected = state.activeEditTool == PdfEditTool.WHITEOUT,
                        testTag = "pdf_edit_tool_whiteout",
                        onClick = { pdfVm.setEditTool(PdfEditTool.WHITEOUT) }
                    )
                    PdfEditorToolButton(
                        icon = Icons.Default.WaterDrop,
                        label = "Page",
                        selected = false,
                        testTag = "pdf_edit_tool_page_setup",
                        onClick = { showWatermarkSheet = true }
                    )
                }

                val hint = when {
                    hasMovableSelection -> "Drag to move, or use the bar above"
                    state.activeEditTool == PdfEditTool.TEXT -> "Tap anywhere on the page to add text"
                    state.activeEditTool == PdfEditTool.WHITEOUT -> "Drag a box over text to hide it"
                    else -> "Pick a tool above, or tap an item to edit it"
                }
                PdfEditorFooterStrip(
                    hintText = hint,
                    currentPage = state.currentPage,
                    pageCount = state.pageCount,
                    onPrevPage = { pdfVm.setCurrentPage(state.currentPage - 1) },
                    onNextPage = { pdfVm.setCurrentPage(state.currentPage + 1) }
                )
            }
        }
    }
}

@Composable
private fun PdfEditPositionSubPanel(
    mode: PdfEditSubPanel,
    stepPx: Int,
    onStepChange: (Int) -> Unit,
    onNudge: (Int, Int) -> Unit,
    onAlign: (PdfAnnotAlign) -> Unit,
    onApply: () -> Unit,
    onCancel: () -> Unit,
    isDark: Boolean,
    reduceTransparency: Boolean
) {
    Surface(color = glassBarContainerColor(isDark, reduceTransparency)) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(color = glassBarHairlineColor(isDark))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (mode == PdfEditSubPanel.POSITION) {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Step:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = BurntOrange)
                            listOf("Fine" to 2, "Normal" to 8, "Large" to 20).forEach { (label, px) ->
                                FilterChip(
                                    selected = kotlin.math.abs(stepPx - px) <= 2,
                                    onClick = { onStepChange(px) },
                                    label = { Text(label) }
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = { onNudge(-1, 0) }, modifier = Modifier.minimumInteractiveComponentSize()) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Move left", tint = BurntOrange)
                            }
                            IconButton(onClick = { onNudge(0, -1) }, modifier = Modifier.minimumInteractiveComponentSize()) {
                                Icon(Icons.Default.ArrowUpward, contentDescription = "Move up", tint = BurntOrange)
                            }
                            IconButton(onClick = { onNudge(0, 1) }, modifier = Modifier.minimumInteractiveComponentSize()) {
                                Icon(Icons.Default.ArrowDownward, contentDescription = "Move down", tint = BurntOrange)
                            }
                            IconButton(onClick = { onNudge(1, 0) }, modifier = Modifier.minimumInteractiveComponentSize()) {
                                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Move right", tint = BurntOrange)
                            }
                        }
                    } else {
                        Text("Align on Page", style = MaterialTheme.typography.labelLarge, color = BurntOrange, fontWeight = FontWeight.Bold)
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            IconButton(onClick = { onAlign(PdfAnnotAlign.LEFT) }, modifier = Modifier.minimumInteractiveComponentSize()) {
                                Icon(Icons.AutoMirrored.Filled.AlignHorizontalLeft, contentDescription = "Align left", tint = BurntOrange)
                            }
                            IconButton(onClick = { onAlign(PdfAnnotAlign.CENTER_H) }, modifier = Modifier.minimumInteractiveComponentSize()) {
                                Icon(Icons.Default.AlignHorizontalCenter, contentDescription = "Center horizontally", tint = BurntOrange)
                            }
                            IconButton(onClick = { onAlign(PdfAnnotAlign.RIGHT) }, modifier = Modifier.minimumInteractiveComponentSize()) {
                                Icon(Icons.AutoMirrored.Filled.AlignHorizontalRight, contentDescription = "Align right", tint = BurntOrange)
                            }
                            IconButton(onClick = { onAlign(PdfAnnotAlign.TOP) }, modifier = Modifier.minimumInteractiveComponentSize()) {
                                Icon(Icons.Default.AlignVerticalTop, contentDescription = "Align top", tint = BurntOrange)
                            }
                            IconButton(onClick = { onAlign(PdfAnnotAlign.CENTER_V) }, modifier = Modifier.minimumInteractiveComponentSize()) {
                                Icon(Icons.Default.AlignVerticalCenter, contentDescription = "Center vertically", tint = BurntOrange)
                            }
                            IconButton(onClick = { onAlign(PdfAnnotAlign.BOTTOM) }, modifier = Modifier.minimumInteractiveComponentSize()) {
                                Icon(Icons.Default.AlignVerticalBottom, contentDescription = "Align bottom", tint = BurntOrange)
                            }
                        }
                    }
                }

                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Surface(
                        shape = CircleShape,
                        color = BurntOrange.copy(alpha = 0.16f),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(44.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onApply)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.Check, contentDescription = "Done moving", tint = BurntOrange, modifier = Modifier.size(20.dp))
                        }
                    }
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(44.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onCancel)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.Close, contentDescription = "Reset position", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PdfAnnotateModeView(
    state: PdfUiState,
    pdfVm: PdfWorkspaceViewModel,
    mainVm: MainViewModel,
    isDark: Boolean,
    reduceTransparency: Boolean,
    onDoneToViewer: () -> Unit,
    onSwitchToEdit: (() -> Unit)? = null,
    reduceMotion: Boolean = false
) {
    var showNoteDialogAt by remember { mutableStateOf<Pair<Float, Float>?>(null) }
    var noteDraft by remember { mutableStateOf("") }
    var showSaveChoiceDialog by remember { mutableStateOf(false) }
    var showStylePopover by remember { mutableStateOf(false) }
    var activeShapeSubMenu by remember { mutableStateOf(false) }
    var selectedShapeKind by remember { mutableStateOf(ShapeKind.RECTANGLE) }

    var dragStart by remember { mutableStateOf<Offset?>(null) }
    var dragPoints by remember { mutableStateOf<List<Pair<Float, Float>>>(emptyList()) }

    if (showNoteDialogAt != null) {
        AlertDialog(
            onDismissRequest = { showNoteDialogAt = null },
            title = { Text("Add Note", fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = noteDraft,
                    onValueChange = { noteDraft = it },
                    label = { Text("Your note") },
                    placeholder = { Text("Write a short reminder or comment") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val (nx, ny) = showNoteDialogAt!!
                        if (noteDraft.isNotBlank()) {
                            pdfVm.addAnnotation(
                                PdfAnnotation.TextBox(
                                    pageIndex = state.currentPage,
                                    normX = nx,
                                    normY = ny,
                                    text = "Note: ${noteDraft.trim()}",
                                    fontSizePt = 12f,
                                    opacity = state.activeOpacity,
                                    colorArgb = state.activeColorArgb
                                )
                            )
                        }
                        noteDraft = ""
                        showNoteDialogAt = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BurntOrange, contentColor = Color.White)
                ) { Text("Add Note") }
            },
            dismissButton = {
                TextButton(onClick = { showNoteDialogAt = null }) { Text("Cancel") }
            }
        )
    }

    if (showSaveChoiceDialog) {
        AlertDialog(
            onDismissRequest = { showSaveChoiceDialog = false },
            title = { Text("Save Your Changes", fontWeight = FontWeight.Bold) },
            text = {
                Text("Save a finished PDF copy with all your marks built in, or keep them editable inside Dakhale for later.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showSaveChoiceDialog = false
                        pdfVm.bakeAnnotationsToPdf(
                            onSaved = { flatFile ->
                                mainVm.updateActiveSessionFile(flatFile)
                                mainVm.requestSaveAs(
                                    flatFile,
                                    mainVm.reservePaperlyName("pdf").fullFileName,
                                    "application/pdf"
                                )
                            },
                            onError = { mainVm.showToast(it, com.example.ui.components.MessageType.ERROR) }
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BurntOrange, contentColor = Color.White)
                ) {
                    Text("Save PDF Copy")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showSaveChoiceDialog = false
                        val curFile = state.currentFile
                        if (curFile != null) {
                            onDoneToViewer()
                        }
                    }
                ) {
                    Text("Keep Editing Later")
                }
            }
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Slim unified top bar + collapsible color/thickness/strength popover
        PdfEditorTopActionBar(
            isMarkupMode = true,
            isDark = isDark,
            reduceTransparency = reduceTransparency,
            saveButtonTag = "pdf_annotate_save_button",
            activeColorArgb = state.activeColorArgb,
            onSwitchMode = if (onSwitchToEdit != null) {
                { toMarkup -> if (!toMarkup) onSwitchToEdit() }
            } else null,
            onColorDotClick = { showStylePopover = !showStylePopover },
            onDone = onDoneToViewer,
            onSave = { showSaveChoiceDialog = true }
        )

        PdfEditorStylePopover(
            visible = showStylePopover,
            isDark = isDark,
            reduceTransparency = reduceTransparency,
            reduceMotion = reduceMotion,
            activeColorArgb = state.activeColorArgb,
            strokeWidthPt = state.activeStrokeWidthPt,
            opacity = state.activeOpacity,
            onSelectColor = { pdfVm.setEditColor(it) },
            onStrokeWidthChange = { pdfVm.setStrokeWidthPt(it) },
            onOpacityChange = { pdfVm.setAnnotationOpacity(it) },
            onClose = { showStylePopover = false }
        )

        // Interactive Annotation Canvas
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(14.dp),
            contentAlignment = Alignment.Center
        ) {
            val bmp by produceState<Bitmap?>(initialValue = null, state.currentPage, state.currentFile) {
                value = pdfVm.getOrRenderPage(state.currentPage, 1080, false)
            }
            if (bmp != null && !bmp!!.isRecycled) {
                val ratio = bmp!!.width.toFloat() / bmp!!.height.toFloat().coerceAtLeast(1f)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(ratio)
                        .clip(RoundedCornerShape(6.dp))
                        .pointerInput(state.eraserActive, state.activeAnnotateTool, state.currentPage) {
                            detectTapGestures { offset ->
                                val nx = (offset.x / size.width).coerceIn(0f, 1f)
                                val ny = (offset.y / size.height).coerceIn(0f, 1f)
                                when {
                                    state.eraserActive -> {
                                        pdfVm.eraseAnnotationAt(state.currentPage, nx, ny)
                                    }
                                    state.activeAnnotateTool == PdfEditTool.TEXT -> {
                                        showNoteDialogAt = nx to ny
                                    }
                                }
                            }
                        }
                        .pointerInput(
                            state.eraserActive,
                            state.activeAnnotateTool,
                            state.currentPage,
                            state.activeColorArgb,
                            state.activeStrokeWidthPt,
                            state.activeOpacity
                        ) {
                            detectDragGestures(
                                onDragStart = { pos ->
                                    if (state.eraserActive) {
                                        pdfVm.eraseAnnotationAt(state.currentPage, pos.x / size.width, pos.y / size.height)
                                        return@detectDragGestures
                                    }
                                    dragStart = pos
                                    dragPoints = listOf((pos.x / size.width) to (pos.y / size.height))
                                },
                                onDrag = { change, _ ->
                                    change.consume()
                                    val nx = (change.position.x / size.width).coerceIn(0f, 1f)
                                    val ny = (change.position.y / size.height).coerceIn(0f, 1f)
                                    if (state.eraserActive) {
                                        pdfVm.eraseAnnotationAt(state.currentPage, nx, ny)
                                    } else {
                                        dragPoints = dragPoints + (nx to ny)
                                    }
                                },
                                onDragEnd = {
                                    if (state.eraserActive) {
                                        dragStart = null
                                        dragPoints = emptyList()
                                        return@detectDragGestures
                                    }
                                    val start = dragStart ?: return@detectDragGestures
                                    val last = dragPoints.lastOrNull() ?: return@detectDragGestures
                                    val sx = (start.x / size.width).coerceIn(0f, 1f)
                                    val sy = (start.y / size.height).coerceIn(0f, 1f)
                                    val ex = last.first
                                    val ey = last.second
                                    when (state.activeAnnotateTool) {
                                        PdfEditTool.DRAW -> pdfVm.addAnnotation(
                                            PdfAnnotation.FreehandPath(
                                                pageIndex = state.currentPage,
                                                points = dragPoints,
                                                strokeWidthPt = state.activeStrokeWidthPt,
                                                opacity = state.activeOpacity,
                                                colorArgb = state.activeColorArgb
                                            )
                                        )
                                        PdfEditTool.HIGHLIGHT -> pdfVm.addAnnotation(
                                            PdfAnnotation.MarkupRect(
                                                pageIndex = state.currentPage,
                                                normLeft = minOf(sx, ex),
                                                normTop = minOf(sy, ey),
                                                normRight = maxOf(sx, ex),
                                                normBottom = maxOf(sy, ey),
                                                kind = MarkupKind.HIGHLIGHT,
                                                strokeWidthPt = state.activeStrokeWidthPt,
                                                opacity = state.activeOpacity,
                                                colorArgb = state.activeColorArgb
                                            )
                                        )
                                        PdfEditTool.UNDERLINE -> pdfVm.addAnnotation(
                                            PdfAnnotation.MarkupRect(
                                                pageIndex = state.currentPage,
                                                normLeft = minOf(sx, ex),
                                                normTop = minOf(sy, ey),
                                                normRight = maxOf(sx, ex),
                                                normBottom = maxOf(sy, ey),
                                                kind = MarkupKind.UNDERLINE,
                                                strokeWidthPt = state.activeStrokeWidthPt,
                                                opacity = state.activeOpacity,
                                                colorArgb = state.activeColorArgb
                                            )
                                        )
                                        PdfEditTool.STRIKE -> pdfVm.addAnnotation(
                                            PdfAnnotation.MarkupRect(
                                                pageIndex = state.currentPage,
                                                normLeft = minOf(sx, ex),
                                                normTop = minOf(sy, ey),
                                                normRight = maxOf(sx, ex),
                                                normBottom = maxOf(sy, ey),
                                                kind = MarkupKind.STRIKE,
                                                strokeWidthPt = state.activeStrokeWidthPt,
                                                opacity = state.activeOpacity,
                                                colorArgb = state.activeColorArgb
                                            )
                                        )
                                        PdfEditTool.RECT, PdfEditTool.ELLIPSE, PdfEditTool.LINE, PdfEditTool.ARROW -> {
                                            val kind = when (state.activeAnnotateTool) {
                                                PdfEditTool.RECT -> ShapeKind.RECTANGLE
                                                PdfEditTool.ELLIPSE -> ShapeKind.ELLIPSE
                                                PdfEditTool.ARROW -> ShapeKind.ARROW
                                                else -> ShapeKind.LINE
                                            }
                                            pdfVm.addAnnotation(
                                                PdfAnnotation.Shape(
                                                    pageIndex = state.currentPage,
                                                    kind = kind,
                                                    normStartX = sx,
                                                    normStartY = sy,
                                                    normEndX = ex,
                                                    normEndY = ey,
                                                    strokeWidthPt = state.activeStrokeWidthPt,
                                                    opacity = state.activeOpacity,
                                                    colorArgb = state.activeColorArgb
                                                )
                                            )
                                        }
                                        else -> Unit
                                    }
                                    dragStart = null
                                    dragPoints = emptyList()
                                }
                            )
                        }
                ) {
                    Image(
                        bitmap = bmp!!.asImageBitmap(),
                        contentDescription = "Annotatable PDF Page",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.FillBounds
                    )
                    PdfAnnotationOverlayCanvas(
                        annotations = state.annotations.filter { it.pageIndex == state.currentPage },
                        selectedAnnotationId = null
                    )
                }
            }
        }

        // Easy Shapes sub-bar directly above the bottom dock when Shapes is active
        AnimatedVisibility(
            visible = activeShapeSubMenu && !state.eraserActive,
            enter = if (reduceMotion) fadeIn() else fadeIn() + slideInVertically { it },
            exit = if (reduceMotion) fadeOut() else fadeOut() + slideOutVertically { it }
        ) {
            Surface(color = glassBarContainerColor(isDark, reduceTransparency)) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider(color = glassBarHairlineColor(isDark))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val shapes = listOf(
                            ShapeKind.RECTANGLE to PdfEditTool.RECT,
                            ShapeKind.ELLIPSE to PdfEditTool.ELLIPSE,
                            ShapeKind.ARROW to PdfEditTool.ARROW,
                            ShapeKind.LINE to PdfEditTool.LINE
                        )
                        shapes.forEach { (kind, tool) ->
                            FilterChip(
                                selected = state.activeAnnotateTool == tool,
                                onClick = {
                                    selectedShapeKind = kind
                                    pdfVm.setAnnotateTool(tool, eraser = false)
                                },
                                label = { Text(tool.label) }
                            )
                        }
                    }
                }
            }
        }

        // Easy Icon-Over-Label Bottom Markup Dock
        Surface(color = glassBarContainerColor(isDark, reduceTransparency)) {
            Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding()) {
                HorizontalDivider(color = glassBarHairlineColor(isDark))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PdfEditorToolButton(
                        icon = Icons.Default.Highlight,
                        label = "Highlight",
                        selected = !state.eraserActive && state.activeAnnotateTool == PdfEditTool.HIGHLIGHT,
                        testTag = "pdf_markup_tool_highlight",
                        onClick = { activeShapeSubMenu = false; pdfVm.setAnnotateTool(PdfEditTool.HIGHLIGHT, eraser = false) }
                    )
                    PdfEditorToolButton(
                        icon = Icons.Default.FormatUnderlined,
                        label = "Underline",
                        selected = !state.eraserActive && state.activeAnnotateTool == PdfEditTool.UNDERLINE,
                        testTag = "pdf_markup_tool_underline",
                        onClick = { activeShapeSubMenu = false; pdfVm.setAnnotateTool(PdfEditTool.UNDERLINE, eraser = false) }
                    )
                    PdfEditorToolButton(
                        icon = Icons.Default.FormatStrikethrough,
                        label = "Strike",
                        selected = !state.eraserActive && state.activeAnnotateTool == PdfEditTool.STRIKE,
                        testTag = "pdf_markup_tool_strike",
                        onClick = { activeShapeSubMenu = false; pdfVm.setAnnotateTool(PdfEditTool.STRIKE, eraser = false) }
                    )
                    PdfEditorToolButton(
                        icon = Icons.Default.Draw,
                        label = "Draw",
                        selected = !state.eraserActive && state.activeAnnotateTool == PdfEditTool.DRAW,
                        testTag = "pdf_markup_tool_draw",
                        onClick = { activeShapeSubMenu = false; pdfVm.setAnnotateTool(PdfEditTool.DRAW, eraser = false) }
                    )
                    PdfEditorToolButton(
                        icon = Icons.Default.Category,
                        label = "Shapes",
                        selected = !state.eraserActive && state.activeAnnotateTool in listOf(PdfEditTool.RECT, PdfEditTool.ELLIPSE, PdfEditTool.ARROW, PdfEditTool.LINE),
                        testTag = "pdf_markup_tool_shapes",
                        onClick = {
                            activeShapeSubMenu = !activeShapeSubMenu
                            val shapeTool = when (selectedShapeKind) {
                                ShapeKind.RECTANGLE -> PdfEditTool.RECT
                                ShapeKind.ELLIPSE -> PdfEditTool.ELLIPSE
                                ShapeKind.ARROW -> PdfEditTool.ARROW
                                ShapeKind.LINE -> PdfEditTool.LINE
                            }
                            pdfVm.setAnnotateTool(shapeTool, eraser = false)
                        }
                    )
                    PdfEditorToolButton(
                        icon = Icons.Default.EditNote,
                        label = "Note",
                        selected = !state.eraserActive && state.activeAnnotateTool == PdfEditTool.TEXT,
                        testTag = "pdf_markup_tool_note",
                        onClick = { activeShapeSubMenu = false; pdfVm.setAnnotateTool(PdfEditTool.TEXT, eraser = false) }
                    )
                    PdfEditorToolButton(
                        icon = Icons.Default.BorderColor,
                        label = "Erase",
                        selected = state.eraserActive,
                        testTag = "pdf_markup_tool_erase",
                        onClick = { activeShapeSubMenu = false; pdfVm.setAnnotateTool(state.activeAnnotateTool, eraser = !state.eraserActive) }
                    )
                }

                val hint = when {
                    state.eraserActive -> "Tap or swipe any mark to erase it"
                    state.activeAnnotateTool == PdfEditTool.TEXT -> "Tap anywhere on the page to leave a note"
                    state.activeAnnotateTool == PdfEditTool.HIGHLIGHT -> "Drag across text to highlight it"
                    state.activeAnnotateTool == PdfEditTool.UNDERLINE -> "Drag along text to underline it"
                    state.activeAnnotateTool == PdfEditTool.STRIKE -> "Drag across text to strike it out"
                    state.activeAnnotateTool == PdfEditTool.DRAW -> "Draw freely with your finger"
                    state.activeAnnotateTool in listOf(PdfEditTool.RECT, PdfEditTool.ELLIPSE, PdfEditTool.ARROW, PdfEditTool.LINE) -> "Drag on the page to draw the shape"
                    else -> "Drag on the page to mark it up"
                }
                PdfEditorFooterStrip(
                    hintText = hint,
                    currentPage = state.currentPage,
                    pageCount = state.pageCount,
                    onPrevPage = { pdfVm.setCurrentPage(state.currentPage - 1) },
                    onNextPage = { pdfVm.setCurrentPage(state.currentPage + 1) }
                )
            }
        }
    }
}

private fun hitTestTextOrStamp(
    annotations: List<PdfAnnotation>,
    nx: Float,
    ny: Float
): PdfAnnotation? {
    val tol = 0.04f
    return annotations.asReversed().firstOrNull { ann ->
        when (ann) {
            is PdfAnnotation.BitmapStamp -> {
                nx in (ann.normX - tol)..(ann.normX + ann.normWidth + tol) &&
                    ny in (ann.normY - tol)..(ann.normY + ann.normHeight + tol)
            }
            is PdfAnnotation.TextBox -> {
                nx in (ann.normX - tol)..(ann.normX + 0.28f) &&
                    ny in (ann.normY - 0.055f)..(ann.normY + 0.03f)
            }
            else -> false
        }
    }
}

private fun detectHandleHit(
    ann: PdfAnnotation?,
    nx: Float,
    ny: Float
): ActiveHandleMode {
    val tol = 0.05f
    return when (ann) {
        is PdfAnnotation.BitmapStamp -> {
            val rx = ann.normX + ann.normWidth
            val ry = ann.normY + ann.normHeight
            val rotX = ann.normX + ann.normWidth / 2f
            val rotY = ann.normY - 0.035f
            when {
                hypot((nx - rx).toDouble(), (ny - ry).toDouble()) <= tol -> ActiveHandleMode.RESIZE
                hypot((nx - rotX).toDouble(), (ny - rotY).toDouble()) <= tol -> ActiveHandleMode.ROTATE
                nx in (ann.normX - 0.02f)..(ann.normX + ann.normWidth + 0.02f) &&
                    ny in (ann.normY - 0.02f)..(ann.normY + ann.normHeight + 0.02f) -> ActiveHandleMode.MOVE
                else -> ActiveHandleMode.NONE
            }
        }
        is PdfAnnotation.TextBox -> {
            val approxW = (ann.text.length * 0.015f).coerceIn(0.12f, 0.45f)
            val rx = ann.normX + approxW
            val ry = ann.normY + 0.01f
            val rotX = ann.normX + approxW / 2f
            val rotY = ann.normY - 0.065f
            when {
                hypot((nx - rx).toDouble(), (ny - ry).toDouble()) <= tol -> ActiveHandleMode.RESIZE
                hypot((nx - rotX).toDouble(), (ny - rotY).toDouble()) <= tol -> ActiveHandleMode.ROTATE
                nx in (ann.normX - 0.03f)..(ann.normX + approxW + 0.03f) &&
                    ny in (ann.normY - 0.055f)..(ann.normY + 0.03f) -> ActiveHandleMode.MOVE
                else -> ActiveHandleMode.NONE
            }
        }
        else -> ActiveHandleMode.NONE
    }
}
