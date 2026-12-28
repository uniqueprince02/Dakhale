package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

enum class ToolSlideArtKind {
    MICRO_NOTES_NUP,
    WORD_DOC,
    RESUME_CV,
    EXCEL_SHEET,
    PDF_SECURITY,
    PPT_ALL_IN_ONE,
    PHOTO_COLLAGE_A4,
    SCREENSHOT_EDITOR,
    PDF_MERGE_COMPRESS,
    OCR_AND_SIGN,
    IMAGES_AND_CONVERT
}

/**
 * Crisp lightweight Compose Canvas illustrations for the 6 promotional slides
 * in Dakhale's Tools Information Slider.
 */
@Composable
fun ToolSlideIllustration(
    kind: ToolSlideArtKind,
    modifier: Modifier = Modifier,
    size: Dp = 84.dp
) {
    val textMeasurer = rememberTextMeasurer()
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height

        // Subtle luminous halo behind each illustration
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color.White.copy(alpha = 0.65f), Color.Transparent),
                center = Offset(w * 0.5f, h * 0.5f),
                radius = w * 0.54f
            ),
            radius = w * 0.54f,
            center = Offset(w * 0.5f, h * 0.5f)
        )

        when (kind) {
            ToolSlideArtKind.MICRO_NOTES_NUP -> drawMicroNotesIllustration(w, h)
            ToolSlideArtKind.WORD_DOC -> drawWordIllustration(w, h, textMeasurer)
            ToolSlideArtKind.RESUME_CV -> drawResumeIllustration(w, h)
            ToolSlideArtKind.EXCEL_SHEET -> drawExcelIllustration(w, h, textMeasurer)
            ToolSlideArtKind.PDF_SECURITY -> drawPdfSecurityIllustration(w, h, textMeasurer)
            ToolSlideArtKind.PPT_ALL_IN_ONE -> drawPptAllInOneIllustration(w, h, textMeasurer)
            ToolSlideArtKind.PHOTO_COLLAGE_A4 -> drawPhotoCollageIllustration(w, h)
            ToolSlideArtKind.SCREENSHOT_EDITOR -> drawScreenshotEditorIllustration(w, h)
            ToolSlideArtKind.PDF_MERGE_COMPRESS -> drawPdfMergeCompressIllustration(w, h)
            ToolSlideArtKind.OCR_AND_SIGN -> drawOcrAndSignIllustration(w, h)
            ToolSlideArtKind.IMAGES_AND_CONVERT -> drawImagesAndConvertIllustration(w, h)
        }
    }
}

private fun DrawScope.drawBadgeLetter(
    textMeasurer: androidx.compose.ui.text.TextMeasurer,
    letter: String,
    topLeft: Offset,
    badgeSize: Size,
    bgColor: Color,
    fontSizeSp: Float
) {
    drawRoundRect(
        color = bgColor.copy(alpha = 0.25f),
        topLeft = Offset(topLeft.x + 2f, topLeft.y + 4f),
        size = badgeSize,
        cornerRadius = CornerRadius(badgeSize.width * 0.22f, badgeSize.width * 0.22f)
    )
    drawRoundRect(
        color = bgColor,
        topLeft = topLeft,
        size = badgeSize,
        cornerRadius = CornerRadius(badgeSize.width * 0.22f, badgeSize.width * 0.22f)
    )
    val measured = textMeasurer.measure(
        text = letter,
        style = TextStyle(color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = fontSizeSp.sp)
    )
    drawText(
        textLayoutResult = measured,
        topLeft = Offset(
            topLeft.x + (badgeSize.width - measured.size.width) / 2f,
            topLeft.y + (badgeSize.height - measured.size.height) / 2f
        )
    )
}

private fun DrawScope.drawWordIllustration(
    w: Float,
    h: Float,
    textMeasurer: androidx.compose.ui.text.TextMeasurer
) {
    // Paper shadow + sheet
    drawRoundRect(
        color = Color(0xFF1B4D9C).copy(alpha = 0.16f),
        topLeft = Offset(w * 0.26f, h * 0.13f),
        size = Size(w * 0.56f, h * 0.74f),
        cornerRadius = CornerRadius(w * 0.08f, w * 0.08f)
    )
    drawRoundRect(
        color = Color.White,
        topLeft = Offset(w * 0.24f, h * 0.10f),
        size = Size(w * 0.56f, h * 0.74f),
        cornerRadius = CornerRadius(w * 0.08f, w * 0.08f)
    )
    // Header ribbon
    drawRoundRect(
        color = Color(0xFF2B6FD6),
        topLeft = Offset(w * 0.31f, h * 0.20f),
        size = Size(w * 0.42f, h * 0.09f),
        cornerRadius = CornerRadius(w * 0.03f, w * 0.03f)
    )
    // Document text lines
    val lineColor = Color(0xFFAEC7EA)
    listOf(0.36f, 0.46f, 0.56f, 0.66f).forEachIndexed { i, yRatio ->
        val widthRatio = if (i == 3) 0.28f else 0.40f
        drawRoundRect(
            color = if (i == 0) Color(0xFF6B9BE2) else lineColor,
            topLeft = Offset(w * 0.31f, h * yRatio),
            size = Size(w * widthRatio, h * 0.048f),
            cornerRadius = CornerRadius(4f, 4f)
        )
    }
    // Floating "W" badge
    drawBadgeLetter(
        textMeasurer = textMeasurer,
        letter = "W",
        topLeft = Offset(w * 0.09f, h * 0.42f),
        badgeSize = Size(w * 0.36f, w * 0.36f),
        bgColor = Color(0xFF1A56BD),
        fontSizeSp = 15f
    )
}

private fun DrawScope.drawResumeIllustration(w: Float, h: Float) {
    // Soft shadow + tilted back card
    rotate(degrees = -7f, pivot = Offset(w * 0.45f, h * 0.52f)) {
        drawRoundRect(
            color = Color(0xFFCBDDF5),
            topLeft = Offset(w * 0.16f, h * 0.15f),
            size = Size(w * 0.54f, h * 0.72f),
            cornerRadius = CornerRadius(w * 0.07f, w * 0.07f)
        )
    }
    // Main crisp CV sheet
    drawRoundRect(
        color = Color(0xFF1E3A5F).copy(alpha = 0.18f),
        topLeft = Offset(w * 0.24f, h * 0.14f),
        size = Size(w * 0.56f, h * 0.74f),
        cornerRadius = CornerRadius(w * 0.07f, w * 0.07f)
    )
    drawRoundRect(
        color = Color.White,
        topLeft = Offset(w * 0.22f, h * 0.10f),
        size = Size(w * 0.56f, h * 0.74f),
        cornerRadius = CornerRadius(w * 0.07f, w * 0.07f)
    )
    // Top navy accent strip
    drawRoundRect(
        color = Color(0xFF1E3A5F),
        topLeft = Offset(w * 0.22f, h * 0.10f),
        size = Size(w * 0.56f, h * 0.20f),
        cornerRadius = CornerRadius(w * 0.07f, w * 0.07f)
    )
    // Avatar circle in header
    drawCircle(
        color = Color.White,
        radius = w * 0.095f,
        center = Offset(w * 0.36f, h * 0.24f)
    )
    drawCircle(
        color = Color(0xFF4F82B8),
        radius = w * 0.075f,
        center = Offset(w * 0.36f, h * 0.24f)
    )
    drawCircle(
        color = Color(0xFFF3D1B8),
        radius = w * 0.032f,
        center = Offset(w * 0.36f, h * 0.22f)
    )
    drawArc(
        color = Color(0xFFF3D1B8),
        startAngle = 200f,
        sweepAngle = 140f,
        useCenter = true,
        topLeft = Offset(w * 0.30f, h * 0.25f),
        size = Size(w * 0.12f, h * 0.07f)
    )
    // Golden name line
    drawRoundRect(
        color = Color(0xFFF4B942),
        topLeft = Offset(w * 0.49f, h * 0.17f),
        size = Size(w * 0.23f, h * 0.045f),
        cornerRadius = CornerRadius(4f, 4f)
    )
    // Structured body lines
    listOf(0.40f, 0.49f, 0.58f, 0.68f).forEachIndexed { idx, yR ->
        drawCircle(
            color = if (idx % 2 == 0) Color(0xFF2B6FD6) else Color(0xFF40A798),
            radius = w * 0.022f,
            center = Offset(w * 0.31f, h * (yR + 0.022f))
        )
        drawRoundRect(
            color = if (idx == 0) Color(0xFF6B8BB3) else Color(0xFFB7CBE3),
            topLeft = Offset(w * 0.36f, h * yR),
            size = Size(w * (if (idx == 3) 0.26f else 0.35f), h * 0.044f),
            cornerRadius = CornerRadius(4f, 4f)
        )
    }
    // Checkmark seal bottom right
    drawCircle(color = Color(0xFFFF6B35), radius = w * 0.105f, center = Offset(w * 0.77f, h * 0.75f))
    val check = Path().apply {
        moveTo(w * 0.72f, h * 0.75f)
        lineTo(w * 0.76f, h * 0.79f)
        lineTo(w * 0.82f, h * 0.71f)
    }
    drawPath(check, color = Color.White, style = Stroke(width = w * 0.032f, cap = StrokeCap.Round))
}

private fun DrawScope.drawExcelIllustration(
    w: Float,
    h: Float,
    textMeasurer: androidx.compose.ui.text.TextMeasurer
) {
    // Spreadsheet sheet
    drawRoundRect(
        color = Color(0xFF1A7348).copy(alpha = 0.16f),
        topLeft = Offset(w * 0.25f, h * 0.16f),
        size = Size(w * 0.60f, h * 0.70f),
        cornerRadius = CornerRadius(w * 0.08f, w * 0.08f)
    )
    drawRoundRect(
        color = Color.White,
        topLeft = Offset(w * 0.23f, h * 0.13f),
        size = Size(w * 0.60f, h * 0.70f),
        cornerRadius = CornerRadius(w * 0.08f, w * 0.08f)
    )
    // Green header row
    drawRoundRect(
        color = Color(0xFF218C57),
        topLeft = Offset(w * 0.29f, h * 0.21f),
        size = Size(w * 0.48f, h * 0.10f),
        cornerRadius = CornerRadius(4f, 4f)
    )
    // Tidy grid cells
    val rows = listOf(0.36f, 0.48f, 0.60f, 0.71f)
    val cols = listOf(0.29f, 0.46f, 0.63f)
    rows.forEachIndexed { rIdx, yR ->
        cols.forEachIndexed { cIdx, xR ->
            val cellColor = when {
                rIdx == 2 && cIdx == 2 -> Color(0xFF3CB371)
                rIdx == 1 && cIdx == 1 -> Color(0xFF9ADCB6)
                else -> Color(0xFFD6EEE0)
            }
            drawRoundRect(
                color = cellColor,
                topLeft = Offset(w * xR, h * yR),
                size = Size(w * 0.145f, h * 0.085f),
                cornerRadius = CornerRadius(3f, 3f)
            )
        }
    }
    drawBadgeLetter(
        textMeasurer = textMeasurer,
        letter = "X",
        topLeft = Offset(w * 0.08f, h * 0.42f),
        badgeSize = Size(w * 0.36f, w * 0.36f),
        bgColor = Color(0xFF1A7348),
        fontSizeSp = 15f
    )
}

private fun DrawScope.drawPdfSecurityIllustration(
    w: Float,
    h: Float,
    textMeasurer: androidx.compose.ui.text.TextMeasurer
) {
    // PDF Document sheet
    drawRoundRect(
        color = Color(0xFFC93A2B).copy(alpha = 0.16f),
        topLeft = Offset(w * 0.16f, h * 0.14f),
        size = Size(w * 0.56f, h * 0.72f),
        cornerRadius = CornerRadius(w * 0.07f, w * 0.07f)
    )
    drawRoundRect(
        color = Color.White,
        topLeft = Offset(w * 0.14f, h * 0.11f),
        size = Size(w * 0.56f, h * 0.72f),
        cornerRadius = CornerRadius(w * 0.07f, w * 0.07f)
    )
    drawBadgeLetter(
        textMeasurer = textMeasurer,
        letter = "PDF",
        topLeft = Offset(w * 0.21f, h * 0.20f),
        badgeSize = Size(w * 0.42f, h * 0.19f),
        bgColor = Color(0xFFD93F31),
        fontSizeSp = 8.5f
    )
    listOf(0.46f, 0.56f, 0.66f).forEach { yR ->
        drawRoundRect(
            color = Color(0xFFD3DFEE),
            topLeft = Offset(w * 0.21f, h * yR),
            size = Size(w * 0.38f, h * 0.048f),
            cornerRadius = CornerRadius(4f, 4f)
        )
    }

    // Blue Security Shield overlapping right-bottom
    val sx = w * 0.67f
    val sy = h * 0.63f
    val shield = Path().apply {
        moveTo(sx, sy - h * 0.24f)
        lineTo(sx + w * 0.21f, sy - h * 0.15f)
        cubicTo(sx + w * 0.21f, sy + h * 0.08f, sx + w * 0.11f, sy + h * 0.20f, sx, sy + h * 0.26f)
        cubicTo(sx - w * 0.11f, sy + h * 0.20f, sx - w * 0.21f, sy + h * 0.08f, sx - w * 0.21f, sy - h * 0.15f)
        close()
    }
    drawPath(shield, color = Color(0xFF1565C0))
    drawPath(shield, color = Color.White, style = Stroke(width = w * 0.025f))

    // White padlock inside shield
    drawArc(
        color = Color.White,
        startAngle = 180f,
        sweepAngle = 180f,
        useCenter = false,
        topLeft = Offset(sx - w * 0.065f, sy - h * 0.105f),
        size = Size(w * 0.13f, h * 0.13f),
        style = Stroke(width = w * 0.028f, cap = StrokeCap.Round)
    )
    drawRoundRect(
        color = Color.White,
        topLeft = Offset(sx - w * 0.095f, sy - h * 0.03f),
        size = Size(w * 0.19f, h * 0.145f),
        cornerRadius = CornerRadius(w * 0.03f, w * 0.03f)
    )
    drawCircle(color = Color(0xFF1565C0), radius = w * 0.024f, center = Offset(sx, sy + h * 0.042f))
}

private fun DrawScope.drawPptAllInOneIllustration(
    w: Float,
    h: Float,
    textMeasurer: androidx.compose.ui.text.TextMeasurer
) {
    // Back tilted blue slide
    rotate(degrees = -9f, pivot = Offset(w * 0.42f, h * 0.46f)) {
        drawRoundRect(
            color = Color(0xFF3E7EDB),
            topLeft = Offset(w * 0.12f, h * 0.18f),
            size = Size(w * 0.60f, h * 0.40f),
            cornerRadius = CornerRadius(w * 0.06f, w * 0.06f)
        )
    }
    // Middle tilted teal/purple slide
    rotate(degrees = 7f, pivot = Offset(w * 0.56f, h * 0.54f)) {
        drawRoundRect(
            color = Color(0xFF5D5FEF),
            topLeft = Offset(w * 0.24f, h * 0.20f),
            size = Size(w * 0.60f, h * 0.40f),
            cornerRadius = CornerRadius(w * 0.06f, w * 0.06f)
        )
    }
    // Front main crisp slide
    drawRoundRect(
        color = Color(0xFFBF491F).copy(alpha = 0.20f),
        topLeft = Offset(w * 0.20f, h * 0.34f),
        size = Size(w * 0.68f, h * 0.46f),
        cornerRadius = CornerRadius(w * 0.07f, w * 0.07f)
    )
    drawRoundRect(
        color = Color.White,
        topLeft = Offset(w * 0.18f, h * 0.31f),
        size = Size(w * 0.68f, h * 0.46f),
        cornerRadius = CornerRadius(w * 0.07f, w * 0.07f)
    )
    // Mini bar chart inside front slide
    drawRoundRect(color = Color(0xFFFF8A65), topLeft = Offset(w * 0.50f, h * 0.56f), size = Size(w * 0.065f, h * 0.13f), cornerRadius = CornerRadius(3f, 3f))
    drawRoundRect(color = Color(0xFFFFB74D), topLeft = Offset(w * 0.59f, h * 0.49f), size = Size(w * 0.065f, h * 0.20f), cornerRadius = CornerRadius(3f, 3f))
    drawRoundRect(color = Color(0xFF42A5F5), topLeft = Offset(w * 0.68f, h * 0.43f), size = Size(w * 0.065f, h * 0.26f), cornerRadius = CornerRadius(3f, 3f))
    // Title lines inside front slide
    drawRoundRect(color = Color(0xFF2B3038), topLeft = Offset(w * 0.25f, h * 0.40f), size = Size(w * 0.21f, h * 0.055f), cornerRadius = CornerRadius(3f, 3f))
    drawRoundRect(color = Color(0xFFC5D2E3), topLeft = Offset(w * 0.25f, h * 0.50f), size = Size(w * 0.18f, h * 0.042f), cornerRadius = CornerRadius(3f, 3f))
    drawRoundRect(color = Color(0xFFC5D2E3), topLeft = Offset(w * 0.25f, h * 0.58f), size = Size(w * 0.15f, h * 0.042f), cornerRadius = CornerRadius(3f, 3f))

    // Floating "P" badge
    drawBadgeLetter(
        textMeasurer = textMeasurer,
        letter = "P",
        topLeft = Offset(w * 0.05f, h * 0.48f),
        badgeSize = Size(w * 0.32f, w * 0.32f),
        bgColor = Color(0xFFD24726),
        fontSizeSp = 13.5f
    )
}

private fun DrawScope.drawPhotoCollageIllustration(w: Float, h: Float) {
    // A4 framed white collage board
    drawRoundRect(
        color = Color(0xFF1F4E8C).copy(alpha = 0.16f),
        topLeft = Offset(w * 0.20f, h * 0.12f),
        size = Size(w * 0.64f, h * 0.80f),
        cornerRadius = CornerRadius(w * 0.07f, w * 0.07f)
    )
    drawRoundRect(
        color = Color.White,
        topLeft = Offset(w * 0.18f, h * 0.09f),
        size = Size(w * 0.64f, h * 0.80f),
        cornerRadius = CornerRadius(w * 0.07f, w * 0.07f)
    )

    // Tile 1 (top-left): Sky + sun + mountain
    val t1 = Offset(w * 0.24f, h * 0.15f)
    val t1Size = Size(w * 0.24f, h * 0.31f)
    drawRoundRect(color = Color(0xFF56B4E9), topLeft = t1, size = t1Size, cornerRadius = CornerRadius(6f, 6f))
    drawCircle(color = Color(0xFFFFD54F), radius = w * 0.04f, center = Offset(t1.x + t1Size.width * 0.7f, t1.y + t1Size.height * 0.28f))
    val m1 = Path().apply {
        moveTo(t1.x, t1.y + t1Size.height)
        lineTo(t1.x + t1Size.width * 0.45f, t1.y + t1Size.height * 0.52f)
        lineTo(t1.x + t1Size.width, t1.y + t1Size.height)
        close()
    }
    drawPath(m1, color = Color(0xFF2E7D32))

    // Tile 2 (top-right): Sunset gradient square
    val t2 = Offset(w * 0.52f, h * 0.15f)
    val t2Size = Size(w * 0.24f, h * 0.22f)
    drawRoundRect(
        brush = Brush.verticalGradient(listOf(Color(0xFFFF8A65), Color(0xFFFFD54F))),
        topLeft = t2,
        size = t2Size,
        cornerRadius = CornerRadius(6f, 6f)
    )
    drawCircle(color = Color.White.copy(alpha = 0.85f), radius = w * 0.036f, center = Offset(t2.x + t2Size.width * 0.5f, t2.y + t2Size.height * 0.58f))

    // Tile 3 (middle-right): Teal ocean frame
    val t3 = Offset(w * 0.52f, h * 0.41f)
    val t3Size = Size(w * 0.24f, h * 0.42f)
    drawRoundRect(
        brush = Brush.verticalGradient(listOf(Color(0xFF4DD0E1), Color(0xFF0288D1))),
        topLeft = t3,
        size = t3Size,
        cornerRadius = CornerRadius(6f, 6f)
    )
    drawCircle(color = Color.White.copy(alpha = 0.55f), radius = w * 0.055f, center = Offset(t3.x + t3Size.width * 0.35f, t3.y + t3Size.height * 0.28f))

    // Tile 4 (bottom-left): Berry/lavender card
    val t4 = Offset(w * 0.24f, h * 0.50f)
    val t4Size = Size(w * 0.24f, h * 0.33f)
    drawRoundRect(
        brush = Brush.linearGradient(listOf(Color(0xFFAB47BC), Color(0xFFEC407A))),
        topLeft = t4,
        size = t4Size,
        cornerRadius = CornerRadius(6f, 6f)
    )
    drawCircle(color = Color.White.copy(alpha = 0.45f), radius = w * 0.05f, center = Offset(t4.x + t4Size.width * 0.55f, t4.y + t4Size.height * 0.45f))

    // Tiny A4 label pill corner
    drawRoundRect(
        color = Color(0xFF1565C0),
        topLeft = Offset(w * 0.67f, h * 0.04f),
        size = Size(w * 0.26f, h * 0.14f),
        cornerRadius = CornerRadius(w * 0.06f, w * 0.06f)
    )
}

private fun DrawScope.drawScreenshotEditorIllustration(w: Float, h: Float) {
    // Phone frame mockup
    drawRoundRect(
        color = Color(0xFF1E3A5F).copy(alpha = 0.22f),
        topLeft = Offset(w * 0.26f, h * 0.11f),
        size = Size(w * 0.50f, h * 0.80f),
        cornerRadius = CornerRadius(w * 0.10f, w * 0.10f)
    )
    drawRoundRect(
        color = Color(0xFF1D2C42),
        topLeft = Offset(w * 0.24f, h * 0.08f),
        size = Size(w * 0.50f, h * 0.80f),
        cornerRadius = CornerRadius(w * 0.10f, w * 0.10f)
    )
    // Inner screen
    drawRoundRect(
        color = Color.White,
        topLeft = Offset(w * 0.28f, h * 0.14f),
        size = Size(w * 0.42f, h * 0.68f),
        cornerRadius = CornerRadius(w * 0.06f, w * 0.06f)
    )
    // Screenshot content bars + yellow highlight
    drawRoundRect(color = Color(0xFFCFE2FA), topLeft = Offset(w * 0.33f, h * 0.21f), size = Size(w * 0.32f, h * 0.07f), cornerRadius = CornerRadius(4f, 4f))
    drawRoundRect(color = Color(0xFFFFE082), topLeft = Offset(w * 0.32f, h * 0.34f), size = Size(w * 0.34f, h * 0.09f), cornerRadius = CornerRadius(4f, 4f))
    drawRoundRect(color = Color(0xFF6B9BE2), topLeft = Offset(w * 0.34f, h * 0.365f), size = Size(w * 0.26f, h * 0.038f), cornerRadius = CornerRadius(3f, 3f))
    drawRoundRect(color = Color(0xFFBBD2EE), topLeft = Offset(w * 0.33f, h * 0.49f), size = Size(w * 0.30f, h * 0.042f), cornerRadius = CornerRadius(3f, 3f))
    drawRoundRect(color = Color(0xFFBBD2EE), topLeft = Offset(w * 0.33f, h * 0.57f), size = Size(w * 0.22f, h * 0.042f), cornerRadius = CornerRadius(3f, 3f))
    // Crop corners overlay bottom-right
    drawRoundRect(color = Color(0xFFFF6B35), topLeft = Offset(w * 0.33f, h * 0.67f), size = Size(w * 0.16f, h * 0.09f), cornerRadius = CornerRadius(4f, 4f))
    // Floating stylus/marker badge
    rotate(degrees = -35f, pivot = Offset(w * 0.72f, h * 0.54f)) {
        drawRoundRect(color = Color(0xFF7C4DFF), topLeft = Offset(w * 0.67f, h * 0.32f), size = Size(w * 0.10f, h * 0.40f), cornerRadius = CornerRadius(6f, 6f))
        drawRoundRect(color = Color(0xFFFFD54F), topLeft = Offset(w * 0.67f, h * 0.68f), size = Size(w * 0.10f, h * 0.07f), cornerRadius = CornerRadius(3f, 3f))
    }
}

private fun DrawScope.drawPdfMergeCompressIllustration(w: Float, h: Float) {
    // Two side-by-side PDF pages merging into center bottom
    rotate(degrees = -12f, pivot = Offset(w * 0.30f, h * 0.36f)) {
        drawRoundRect(color = Color(0xFFE53935), topLeft = Offset(w * 0.14f, h * 0.16f), size = Size(w * 0.34f, h * 0.44f), cornerRadius = CornerRadius(6f, 6f))
        drawRoundRect(color = Color.White, topLeft = Offset(w * 0.18f, h * 0.23f), size = Size(w * 0.26f, h * 0.05f), cornerRadius = CornerRadius(3f, 3f))
        drawRoundRect(color = Color.White.copy(alpha = 0.75f), topLeft = Offset(w * 0.18f, h * 0.32f), size = Size(w * 0.20f, h * 0.04f), cornerRadius = CornerRadius(3f, 3f))
    }
    rotate(degrees = 12f, pivot = Offset(w * 0.70f, h * 0.36f)) {
        drawRoundRect(color = Color(0xFF1E88E5), topLeft = Offset(w * 0.52f, h * 0.16f), size = Size(w * 0.34f, h * 0.44f), cornerRadius = CornerRadius(6f, 6f))
        drawRoundRect(color = Color.White, topLeft = Offset(w * 0.56f, h * 0.23f), size = Size(w * 0.26f, h * 0.05f), cornerRadius = CornerRadius(3f, 3f))
        drawRoundRect(color = Color.White.copy(alpha = 0.75f), topLeft = Offset(w * 0.56f, h * 0.32f), size = Size(w * 0.20f, h * 0.04f), cornerRadius = CornerRadius(3f, 3f))
    }
    // Combined crisp output sheet at bottom
    drawRoundRect(color = Color(0xFF143C6E).copy(alpha = 0.18f), topLeft = Offset(w * 0.27f, h * 0.48f), size = Size(w * 0.48f, h * 0.40f), cornerRadius = CornerRadius(8f, 8f))
    drawRoundRect(color = Color.White, topLeft = Offset(w * 0.26f, h * 0.45f), size = Size(w * 0.48f, h * 0.40f), cornerRadius = CornerRadius(8f, 8f))
    // Merge / compress badge circle
    drawCircle(color = Color(0xFF00897B), radius = w * 0.135f, center = Offset(w * 0.50f, h * 0.65f))
    val chevron = Path().apply {
        moveTo(w * 0.44f, h * 0.62f)
        lineTo(w * 0.50f, h * 0.69f)
        lineTo(w * 0.56f, h * 0.62f)
    }
    drawPath(chevron, color = Color.White, style = Stroke(width = w * 0.036f, cap = StrokeCap.Round))
}

private fun DrawScope.drawOcrAndSignIllustration(w: Float, h: Float) {
    // Scanned document sheet
    drawRoundRect(color = Color(0xFF1E3A5F).copy(alpha = 0.16f), topLeft = Offset(w * 0.20f, h * 0.14f), size = Size(w * 0.60f, h * 0.74f), cornerRadius = CornerRadius(8f, 8f))
    drawRoundRect(color = Color.White, topLeft = Offset(w * 0.18f, h * 0.11f), size = Size(w * 0.60f, h * 0.74f), cornerRadius = CornerRadius(8f, 8f))
    // Text lines being scanned
    listOf(0.24f, 0.34f, 0.44f).forEachIndexed { idx, yR ->
        drawRoundRect(
            color = if (idx == 1) Color(0xFF1565C0) else Color(0xFFB7CDE8),
            topLeft = Offset(w * 0.26f, h * yR),
            size = Size(w * (if (idx == 2) 0.28f else 0.44f), h * 0.048f),
            cornerRadius = CornerRadius(4f, 4f)
        )
    }
    // Glowing scan beam
    drawRoundRect(
        color = Color(0xFF00ACC1).copy(alpha = 0.35f),
        topLeft = Offset(w * 0.12f, h * 0.32f),
        size = Size(w * 0.72f, h * 0.09f),
        cornerRadius = CornerRadius(6f, 6f)
    )
    drawLine(
        color = Color(0xFF00ACC1),
        start = Offset(w * 0.12f, h * 0.365f),
        end = Offset(w * 0.84f, h * 0.365f),
        strokeWidth = w * 0.03f,
        cap = StrokeCap.Round
    )
    // Cursive signature flourish at bottom of doc
    val sig = Path().apply {
        moveTo(w * 0.26f, h * 0.70f)
        cubicTo(w * 0.32f, h * 0.56f, w * 0.38f, h * 0.78f, w * 0.46f, h * 0.64f)
        cubicTo(w * 0.50f, h * 0.58f, w * 0.55f, h * 0.74f, w * 0.68f, h * 0.66f)
    }
    drawPath(sig, color = Color(0xFF1A237E), style = Stroke(width = w * 0.034f, cap = StrokeCap.Round))
}

private fun DrawScope.drawImagesAndConvertIllustration(w: Float, h: Float) {
    // Photo card (top-left)
    drawRoundRect(color = Color(0xFF1565C0).copy(alpha = 0.16f), topLeft = Offset(w * 0.10f, h * 0.17f), size = Size(w * 0.42f, h * 0.40f), cornerRadius = CornerRadius(8f, 8f))
    drawRoundRect(color = Color(0xFF42A5F5), topLeft = Offset(w * 0.08f, h * 0.14f), size = Size(w * 0.42f, h * 0.40f), cornerRadius = CornerRadius(8f, 8f))
    drawCircle(color = Color(0xFFFFD54F), radius = w * 0.055f, center = Offset(w * 0.37f, h * 0.27f))
    val mountain = Path().apply {
        moveTo(w * 0.10f, h * 0.52f)
        lineTo(w * 0.27f, h * 0.31f)
        lineTo(w * 0.48f, h * 0.52f)
        close()
    }
    drawPath(mountain, color = Color(0xFF2E7D32))

    // Output document card (bottom-right)
    drawRoundRect(color = Color(0xFFC62828).copy(alpha = 0.16f), topLeft = Offset(w * 0.50f, h * 0.44f), size = Size(w * 0.42f, h * 0.44f), cornerRadius = CornerRadius(8f, 8f))
    drawRoundRect(color = Color.White, topLeft = Offset(w * 0.48f, h * 0.41f), size = Size(w * 0.42f, h * 0.44f), cornerRadius = CornerRadius(8f, 8f))
    drawRoundRect(color = Color(0xFFD93F31), topLeft = Offset(w * 0.54f, h * 0.48f), size = Size(w * 0.30f, h * 0.11f), cornerRadius = CornerRadius(4f, 4f))
    drawRoundRect(color = Color(0xFFB7CBE3), topLeft = Offset(w * 0.54f, h * 0.64f), size = Size(w * 0.28f, h * 0.045f), cornerRadius = CornerRadius(3f, 3f))
    drawRoundRect(color = Color(0xFFB7CBE3), topLeft = Offset(w * 0.54f, h * 0.72f), size = Size(w * 0.22f, h * 0.045f), cornerRadius = CornerRadius(3f, 3f))

    // Circular swap/convert badge in center
    drawCircle(color = Color(0xFF1565C0), radius = w * 0.135f, center = Offset(w * 0.50f, h * 0.48f))
    val arr = Path().apply {
        moveTo(w * 0.43f, h * 0.45f)
        lineTo(w * 0.57f, h * 0.45f)
        lineTo(w * 0.53f, h * 0.40f)
        moveTo(w * 0.57f, h * 0.52f)
        lineTo(w * 0.43f, h * 0.52f)
        lineTo(w * 0.47f, h * 0.57f)
    }
    drawPath(arr, color = Color.White, style = Stroke(width = w * 0.028f, cap = StrokeCap.Round))
}

private fun DrawScope.drawMicroNotesIllustration(w: Float, h: Float) {
    // Back sheet peeking out behind to suggest double-sided duplex printing
    rotate(degrees = 6f, pivot = Offset(w * 0.54f, h * 0.50f)) {
        drawRoundRect(
            color = Color(0xFF0E2A4D).copy(alpha = 0.18f),
            topLeft = Offset(w * 0.16f, h * 0.24f),
            size = Size(w * 0.72f, h * 0.52f),
            cornerRadius = CornerRadius(10f, 10f)
        )
        drawRoundRect(
            color = Color(0xFFEAF3FF),
            topLeft = Offset(w * 0.14f, h * 0.21f),
            size = Size(w * 0.72f, h * 0.52f),
            cornerRadius = CornerRadius(10f, 10f)
        )
    }

    // Main landscape A4 sheet
    drawRoundRect(
        color = Color(0xFF1565C0).copy(alpha = 0.18f),
        topLeft = Offset(w * 0.12f, h * 0.27f),
        size = Size(w * 0.76f, h * 0.50f),
        cornerRadius = CornerRadius(10f, 10f)
    )
    drawRoundRect(
        color = Color.White,
        topLeft = Offset(w * 0.10f, h * 0.24f),
        size = Size(w * 0.76f, h * 0.50f),
        cornerRadius = CornerRadius(10f, 10f)
    )
    drawRoundRect(
        color = Color(0xFF90CAF9),
        topLeft = Offset(w * 0.10f, h * 0.24f),
        size = Size(w * 0.76f, h * 0.50f),
        cornerRadius = CornerRadius(10f, 10f),
        style = Stroke(width = 1.6f)
    )

    // 2x4 grid of tiny micro note pages inside the sheet
    val rows = 2
    val cols = 4
    val padX = w * 0.14f
    val padY = h * 0.29f
    val gridW = w * 0.68f
    val gridH = h * 0.40f
    val gapX = w * 0.025f
    val gapY = h * 0.032f
    val cellW = (gridW - gapX * (cols - 1)) / cols
    val cellH = (gridH - gapY * (rows - 1)) / rows

    for (r in 0 until rows) {
        for (c in 0 until cols) {
            val x = padX + c * (cellW + gapX)
            val y = padY + r * (cellH + gapY)
            drawRoundRect(
                color = if ((r + c) % 2 == 0) Color(0xFFF3F8FF) else Color(0xFFFFF4EE),
                topLeft = Offset(x, y),
                size = Size(cellW, cellH),
                cornerRadius = CornerRadius(3f, 3f)
            )
            drawRoundRect(
                color = Color(0xFFB7CBE3),
                topLeft = Offset(x, y),
                size = Size(cellW, cellH),
                cornerRadius = CornerRadius(3f, 3f),
                style = Stroke(width = 1f)
            )
            // Tiny text lines inside each micro page
            val headerColor = if (r == 0 && c == 0) Color(0xFFFF5A36) else Color(0xFF1565C0)
            drawRoundRect(
                color = headerColor.copy(alpha = 0.85f),
                topLeft = Offset(x + cellW * 0.16f, y + cellH * 0.18f),
                size = Size(cellW * 0.68f, cellH * 0.14f),
                cornerRadius = CornerRadius(1.5f, 1.5f)
            )
            drawRoundRect(
                color = Color(0xFF90A4AE).copy(alpha = 0.65f),
                topLeft = Offset(x + cellW * 0.16f, y + cellH * 0.42f),
                size = Size(cellW * 0.68f, cellH * 0.09f),
                cornerRadius = CornerRadius(1f, 1f)
            )
            drawRoundRect(
                color = Color(0xFF90A4AE).copy(alpha = 0.50f),
                topLeft = Offset(x + cellW * 0.16f, y + cellH * 0.58f),
                size = Size(cellW * 0.52f, cellH * 0.09f),
                cornerRadius = CornerRadius(1f, 1f)
            )
            drawRoundRect(
                color = Color(0xFF90A4AE).copy(alpha = 0.40f),
                topLeft = Offset(x + cellW * 0.16f, y + cellH * 0.74f),
                size = Size(cellW * 0.60f, cellH * 0.09f),
                cornerRadius = CornerRadius(1f, 1f)
            )
        }
    }

    // Small burnt-orange duplex flip badge on bottom-right corner
    val badgeCenter = Offset(w * 0.80f, h * 0.72f)
    drawCircle(color = Color(0xFFFF5A36), radius = w * 0.115f, center = badgeCenter)
    val flipArrow = Path().apply {
        moveTo(badgeCenter.x - w * 0.055f, badgeCenter.y - h * 0.015f)
        lineTo(badgeCenter.x + w * 0.055f, badgeCenter.y - h * 0.015f)
        lineTo(badgeCenter.x + w * 0.025f, badgeCenter.y - h * 0.050f)
        moveTo(badgeCenter.x + w * 0.055f, badgeCenter.y + h * 0.020f)
        lineTo(badgeCenter.x - w * 0.055f, badgeCenter.y + h * 0.020f)
        lineTo(badgeCenter.x - w * 0.025f, badgeCenter.y + h * 0.055f)
    }
    drawPath(flipArrow, color = Color.White, style = Stroke(width = w * 0.024f, cap = StrokeCap.Round))
}
