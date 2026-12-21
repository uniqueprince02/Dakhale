package com.example.ui.screens.resume

import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.service.resume.ResumeData

internal enum class SamplePortraitVariant {
    EXECUTIVE_MALE,
    MINIMAL_FEMALE,
    DEVELOPER_FEMALE
}

@Composable
internal fun ProfilePhotoAvatar(
    photoUri: String?,
    variant: SamplePortraitVariant,
    shape: Shape,
    modifier: Modifier = Modifier,
    borderColor: Color? = null,
    borderWidthDp: Float = 0f
) {
    val baseModifier = modifier
        .clip(shape)
        .then(
            if (borderColor != null && borderWidthDp > 0f) {
                Modifier.border(borderWidthDp.dp, borderColor, shape)
            } else Modifier
        )

    if (!photoUri.isNullOrBlank()) {
        AsyncImage(
            model = Uri.parse(photoUri),
            contentDescription = "Profile photo",
            contentScale = ContentScale.Crop,
            modifier = baseModifier
        )
    } else {
        SamplePortraitIllustration(variant = variant, modifier = baseModifier)
    }
}

@Composable
private fun SamplePortraitIllustration(
    variant: SamplePortraitVariant,
    modifier: Modifier = Modifier
) {
    val bgColor = when (variant) {
        SamplePortraitVariant.EXECUTIVE_MALE -> Color(0xFFD5DCE4)
        SamplePortraitVariant.MINIMAL_FEMALE -> Color(0xFFD9C7C2)
        SamplePortraitVariant.DEVELOPER_FEMALE -> Color(0xFFDCE3E4)
    }
    val skin = when (variant) {
        SamplePortraitVariant.EXECUTIVE_MALE -> Color(0xFFE7BEA2)
        SamplePortraitVariant.MINIMAL_FEMALE -> Color(0xFFEDD0BE)
        SamplePortraitVariant.DEVELOPER_FEMALE -> Color(0xFFD7A384)
    }
    val hair = when (variant) {
        SamplePortraitVariant.EXECUTIVE_MALE -> Color(0xFF2B2420)
        SamplePortraitVariant.MINIMAL_FEMALE -> Color(0xFF8C6B4E)
        SamplePortraitVariant.DEVELOPER_FEMALE -> Color(0xFF1D1B1C)
    }
    val outfit = when (variant) {
        SamplePortraitVariant.EXECUTIVE_MALE -> Color(0xFF273445)
        SamplePortraitVariant.MINIMAL_FEMALE -> Color(0xFFF3ECE8)
        SamplePortraitVariant.DEVELOPER_FEMALE -> Color(0xFFE8ECEE)
    }
    Canvas(modifier = modifier.background(bgColor)) {
        val w = size.width
        val h = size.height
        val cx = w / 2f

        // Subtle studio backdrop glow
        drawCircle(
            color = Color.White.copy(alpha = 0.25f),
            radius = w * 0.6f,
            center = Offset(cx, h * 0.38f)
        )

        // Back hair for female portraits
        if (variant != SamplePortraitVariant.EXECUTIVE_MALE) {
            drawRoundRect(
                color = hair,
                topLeft = Offset(cx - w * 0.28f, h * 0.14f),
                size = Size(w * 0.56f, h * 0.48f),
                cornerRadius = CornerRadius(w * 0.24f, w * 0.24f)
            )
        }

        // Shoulders / torso
        drawRoundRect(
            color = outfit,
            topLeft = Offset(cx - w * 0.42f, h * 0.62f),
            size = Size(w * 0.84f, h * 0.48f),
            cornerRadius = CornerRadius(w * 0.3f, w * 0.3f)
        )

        // Shirt collar V for suit/blazer
        if (variant == SamplePortraitVariant.EXECUTIVE_MALE) {
            val shirt = Path().apply {
                moveTo(cx - w * 0.14f, h * 0.62f)
                lineTo(cx + w * 0.14f, h * 0.62f)
                lineTo(cx, h * 0.85f)
                close()
            }
            drawPath(shirt, color = Color.White)
            // Subtle tie
            val tie = Path().apply {
                moveTo(cx - w * 0.035f, h * 0.66f)
                lineTo(cx + w * 0.035f, h * 0.66f)
                lineTo(cx + w * 0.04f, h * 0.82f)
                lineTo(cx, h * 0.88f)
                lineTo(cx - w * 0.04f, h * 0.82f)
                close()
            }
            drawPath(tie, color = Color(0xFF495B73))
        } else if (variant == SamplePortraitVariant.DEVELOPER_FEMALE) {
            val vNeck = Path().apply {
                moveTo(cx - w * 0.12f, h * 0.62f)
                lineTo(cx + w * 0.12f, h * 0.62f)
                lineTo(cx, h * 0.77f)
                close()
            }
            drawPath(vNeck, color = Color(0xFFCBD4D8))
        }

        // Neck
        drawRect(
            color = skin,
            topLeft = Offset(cx - w * 0.09f, h * 0.52f),
            size = Size(w * 0.18f, h * 0.14f)
        )

        // Head
        drawOval(
            color = skin,
            topLeft = Offset(cx - w * 0.19f, h * 0.20f),
            size = Size(w * 0.38f, h * 0.37f)
        )

        // Top hair cap
        if (variant == SamplePortraitVariant.EXECUTIVE_MALE) {
            drawArc(
                color = hair,
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = true,
                topLeft = Offset(cx - w * 0.195f, h * 0.18f),
                size = Size(w * 0.39f, h * 0.22f)
            )
            // Glasses
            val glassStroke = Stroke(width = (w * 0.022f).coerceAtLeast(1f))
            drawRoundRect(
                color = Color(0xFF2B2E34),
                topLeft = Offset(cx - w * 0.14f, h * 0.35f),
                size = Size(w * 0.11f, h * 0.065f),
                cornerRadius = CornerRadius(4f, 4f),
                style = glassStroke
            )
            drawRoundRect(
                color = Color(0xFF2B2E34),
                topLeft = Offset(cx + w * 0.03f, h * 0.35f),
                size = Size(w * 0.11f, h * 0.065f),
                cornerRadius = CornerRadius(4f, 4f),
                style = glassStroke
            )
            drawLine(
                color = Color(0xFF2B2E34),
                start = Offset(cx - w * 0.03f, h * 0.38f),
                end = Offset(cx + w * 0.03f, h * 0.38f),
                strokeWidth = (w * 0.02f).coerceAtLeast(1f)
            )
        } else {
            // Soft parted hair
            drawArc(
                color = hair,
                startAngle = 185f,
                sweepAngle = 170f,
                useCenter = true,
                topLeft = Offset(cx - w * 0.20f, h * 0.16f),
                size = Size(w * 0.40f, h * 0.24f)
            )
        }

        // Minimal warm smile
        drawArc(
            color = Color(0xFF8C5343),
            startAngle = 15f,
            sweepAngle = 150f,
            useCenter = false,
            topLeft = Offset(cx - w * 0.075f, h * 0.44f),
            size = Size(w * 0.15f, h * 0.06f),
            style = Stroke(width = (w * 0.018f).coerceAtLeast(1f), cap = StrokeCap.Round)
        )
    }
}

// =========================================================================
// 15. SOVEREIGN — Dark banner header + circular photo + tinted sidebar
// =========================================================================
@Composable
internal fun PhotoBannerSidebarPreview(
    primary: Color,
    border: Color,
    name: String,
    title: String,
    data: ResumeData,
    compact: Boolean
) {
    val sidebarBg = Color(0xFFECEFF3)
    Box(modifier = Modifier.fillMaxSize().background(Color.White)) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Dark top banner
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (compact) 46.dp else 84.dp)
                    .background(primary),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Spacer(Modifier.weight(0.35f))
                Column(
                    modifier = Modifier
                        .weight(0.65f)
                        .padding(horizontal = if (compact) 6.dp else 12.dp),
                    verticalArrangement = Arrangement.spacedBy(1.dp)
                ) {
                    Text(
                        text = name.uppercase(),
                        color = Color.White,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = if (compact) 7.6.sp else 14.sp,
                        letterSpacing = 0.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = title.uppercase(),
                        color = Color.White.copy(alpha = 0.82f),
                        fontSize = if (compact) 4.2.sp else 7.8.sp,
                        letterSpacing = 0.6.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Two-column body
            Row(modifier = Modifier.fillMaxSize()) {
                // Tinted left sidebar
                Column(
                    modifier = Modifier
                        .fillMaxHeight()
                        .weight(0.35f)
                        .background(sidebarBg)
                        .padding(
                            start = if (compact) 5.dp else 10.dp,
                            end = if (compact) 4.dp else 9.dp,
                            top = if (compact) 20.dp else 36.dp,
                            bottom = if (compact) 5.dp else 10.dp
                        ),
                    verticalArrangement = Arrangement.spacedBy(if (compact) 3.dp else 6.dp)
                ) {
                    PreviewSectionHeader("CONTACT", primary, primary, compact)
                    listOf(data.phone, data.email, data.location).filter { it.isNotBlank() }.take(3).forEach {
                        Text(it, color = Color(0xFF2B3038), fontSize = if (compact) 3.3.sp else 6.4.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (data.skills.isNotEmpty()) {
                        PreviewSectionHeader("SKILLS", primary, primary, compact)
                        data.skills.take(if (compact) 5 else 8).forEach {
                            Text("• $it", color = Color(0xFF2B3038), fontSize = if (compact) 3.3.sp else 6.4.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    if (data.languages.isNotEmpty()) {
                        PreviewSectionHeader("LANGUAGES", primary, primary, compact)
                        data.languages.take(if (compact) 2 else 4).forEach {
                            Text("• $it", color = Color(0xFF2B3038), fontSize = if (compact) 3.2.sp else 6.2.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }

                // Right white main column
                Column(
                    modifier = Modifier
                        .fillMaxHeight()
                        .weight(0.65f)
                        .padding(if (compact) 5.5.dp else 11.dp),
                    verticalArrangement = Arrangement.spacedBy(if (compact) 3.dp else 6.dp)
                ) {
                    if (data.summary.isNotBlank()) {
                        PreviewSectionHeader("PROFILE", primary, primary, compact)
                        Text(
                            text = data.summary,
                            color = Color(0xFF363C45),
                            fontSize = if (compact) 3.5.sp else 6.8.sp,
                            lineHeight = if (compact) 4.5.sp else 9.2.sp,
                            maxLines = if (compact) 3 else 4,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    PreviewTimelineDotsExperience(data, primary, border, compact)
                    PreviewEducationList(data, primary, compact, ruleColor = primary)
                }
            }
        }

        // Overlapping circular profile portrait in top-left
        ProfilePhotoAvatar(
            photoUri = data.profilePhotoUri,
            variant = SamplePortraitVariant.EXECUTIVE_MALE,
            shape = CircleShape,
            borderColor = Color.White,
            borderWidthDp = if (compact) 2f else 3.5f,
            modifier = Modifier
                .size(if (compact) 38.dp else 72.dp)
                .offset(x = if (compact) 11.dp else 22.dp, y = if (compact) 16.dp else 30.dp)
        )
    }
}

@Composable
private fun PreviewTimelineDotsExperience(
    data: ResumeData,
    accent: Color,
    border: Color,
    compact: Boolean
) {
    val valid = data.experience.filter { it.role.isNotBlank() || it.company.isNotBlank() }
    if (valid.isEmpty()) return
    PreviewSectionHeader("WORK EXPERIENCE", accent, accent, compact)
    valid.take(if (compact) 2 else 3).forEachIndexed { idx, exp ->
        Row(
            modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(if (compact) 3.dp else 5.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxHeight().width(if (compact) 5.dp else 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    Modifier
                        .padding(top = 2.dp)
                        .size(if (compact) 3.5.dp else 5.5.dp)
                        .clip(CircleShape)
                        .background(accent)
                )
                if (idx < (if (compact) 1 else 2) && idx < valid.lastIndex) {
                    Box(Modifier.width(1.dp).weight(1f).background(border))
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(0.5.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        exp.company.ifBlank { exp.role },
                        color = Color(0xFF1A1D22),
                        fontWeight = FontWeight.Bold,
                        fontSize = if (compact) 3.9.sp else 7.4.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (exp.period.isNotBlank()) {
                        Text(
                            exp.period,
                            color = Color(0xFF5E6570),
                            fontSize = if (compact) 3.1.sp else 5.9.sp,
                            maxLines = 1
                        )
                    }
                }
                if (exp.company.isNotBlank() && exp.role.isNotBlank()) {
                    Text(exp.role, color = accent, fontSize = if (compact) 3.4.sp else 6.6.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                val bullet = exp.highlights.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() }
                if (!bullet.isNullOrBlank()) {
                    Text("• $bullet", color = Color(0xFF3E444E), fontSize = if (compact) 3.1.sp else 6.1.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

// =========================================================================
// 16. VELVET — Soft blush vertical sidebar + rectangular portrait
// =========================================================================
@Composable
internal fun PhotoMinimalSidebarPreview(
    primary: Color,
    lightBg: Color,
    name: String,
    title: String,
    data: ResumeData,
    compact: Boolean
) {
    val mainBg = Color(0xFFF6F5F3)
    Row(modifier = Modifier.fillMaxSize().background(mainBg)) {
        // Full-height blush/tinted sidebar
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .weight(0.36f)
                .background(lightBg)
                .padding(horizontal = if (compact) 5.5.dp else 11.dp, vertical = if (compact) 7.dp else 14.dp),
            verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 8.dp)
        ) {
            ProfilePhotoAvatar(
                photoUri = data.profilePhotoUri,
                variant = SamplePortraitVariant.MINIMAL_FEMALE,
                shape = RoundedCornerShape(if (compact) 2.dp else 4.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.82f)
            )
            if (data.summary.isNotBlank()) {
                Text("PROFILE", color = Color(0xFF22252A), fontWeight = FontWeight.Bold, fontSize = if (compact) 4.2.sp else 7.8.sp, letterSpacing = 0.5.sp)
                Text(
                    text = data.summary,
                    color = Color(0xFF3A3E44),
                    fontSize = if (compact) 3.3.sp else 6.5.sp,
                    lineHeight = if (compact) 4.3.sp else 8.8.sp,
                    maxLines = if (compact) 4 else 5,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.height(if (compact) 2.dp else 5.dp))
            Text("CONTACT ME", color = Color(0xFF22252A), fontWeight = FontWeight.Bold, fontSize = if (compact) 4.2.sp else 7.8.sp, letterSpacing = 0.5.sp)
            listOf(data.phone, data.email, data.location).filter { it.isNotBlank() }.take(3).forEach {
                Text(it, color = Color(0xFF3A3E44), fontSize = if (compact) 3.1.sp else 6.2.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }

        // Right off-white content column
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .weight(0.64f)
                .padding(horizontal = if (compact) 7.dp else 14.dp, vertical = if (compact) 11.dp else 20.dp),
            verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 8.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = name.uppercase(),
                    color = Color(0xFF181A1F),
                    fontWeight = FontWeight.Bold,
                    fontSize = if (compact) 8.6.sp else 15.5.sp,
                    letterSpacing = 1.sp,
                    maxLines = 2,
                    lineHeight = if (compact) 10.sp else 18.sp,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = title,
                    color = primary,
                    fontStyle = FontStyle.Italic,
                    fontSize = if (compact) 4.8.sp else 9.sp,
                    maxLines = 1
                )
            }

            val validEdu = data.education.filter { it.degree.isNotBlank() || it.institution.isNotBlank() }
            if (validEdu.isNotEmpty()) {
                Text("EDUCATION", color = Color(0xFF1D2024), fontWeight = FontWeight.Bold, fontSize = if (compact) 4.4.sp else 8.sp, letterSpacing = 0.5.sp)
                validEdu.take(2).forEach { edu ->
                    Column(verticalArrangement = Arrangement.spacedBy(0.5.dp)) {
                        if (edu.institution.isNotBlank()) {
                            Text(edu.institution.uppercase(), color = Color(0xFF2B2F36), fontStyle = FontStyle.Italic, fontSize = if (compact) 3.6.sp else 7.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        if (edu.year.isNotBlank()) {
                            Text(edu.year, color = primary, fontSize = if (compact) 3.2.sp else 6.2.sp, maxLines = 1)
                        }
                        Text(edu.degree, color = Color(0xFF3E434B), fontSize = if (compact) 3.4.sp else 6.6.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }

            if (data.languages.isNotEmpty()) {
                Text("LANGUAGE", color = Color(0xFF1D2024), fontWeight = FontWeight.Bold, fontSize = if (compact) 4.4.sp else 8.sp, letterSpacing = 0.5.sp)
                data.languages.take(3).forEach {
                    Text(it, color = Color(0xFF3A3E44), fontSize = if (compact) 3.3.sp else 6.5.sp, maxLines = 1)
                }
            }

            if (data.skills.isNotEmpty()) {
                Text("COMPUTER SKILLS", color = Color(0xFF1D2024), fontWeight = FontWeight.Bold, fontSize = if (compact) 4.4.sp else 8.sp, letterSpacing = 0.5.sp)
                data.skills.take(if (compact) 3 else 5).forEach {
                    Text(it, color = Color(0xFF3A3E44), fontSize = if (compact) 3.3.sp else 6.5.sp, maxLines = 1)
                }
            }

            val firstExp = data.experience.firstOrNull { it.role.isNotBlank() || it.company.isNotBlank() }
            if (firstExp != null) {
                Text("EXPERIENCE", color = Color(0xFF1D2024), fontWeight = FontWeight.Bold, fontSize = if (compact) 4.4.sp else 8.sp, letterSpacing = 0.5.sp)
                Text(firstExp.company.ifBlank { firstExp.role }.uppercase(), color = Color(0xFF2B2F36), fontStyle = FontStyle.Italic, fontSize = if (compact) 3.5.sp else 6.8.sp, maxLines = 1)
                Text(firstExp.period, color = primary, fontSize = if (compact) 3.1.sp else 6.2.sp, maxLines = 1)
            }
        }
    }
}

// =========================================================================
// 17. MOSAIC — Duotone teal sidebar + warm amber accent header card
// =========================================================================
@Composable
internal fun PhotoDuotoneSplitPreview(
    primary: Color,
    secondary: Color,
    border: Color,
    name: String,
    title: String,
    data: ResumeData,
    compact: Boolean
) {
    val onSecondary = if (secondary.luminance() < 0.42f) Color.White else Color(0xFF1D2126)
    Row(modifier = Modifier.fillMaxSize().background(Color(0xFFF3F4F4))) {
        // Left full-height teal/primary sidebar
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .weight(0.34f)
                .background(primary)
                .padding(horizontal = if (compact) 4.5.dp else 9.dp, vertical = if (compact) 5.5.dp else 10.dp),
            verticalArrangement = Arrangement.spacedBy(if (compact) 3.dp else 6.dp)
        ) {
            ProfilePhotoAvatar(
                photoUri = data.profilePhotoUri,
                variant = SamplePortraitVariant.DEVELOPER_FEMALE,
                shape = RoundedCornerShape(if (compact) 2.dp else 3.dp),
                borderColor = Color.White,
                borderWidthDp = if (compact) 1f else 2f,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.9f)
            )
            listOf(data.email, data.phone, data.linkedin).filter { it.isNotBlank() }.take(3).forEach {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    Box(Modifier.size(if (compact) 3.5.dp else 6.dp).clip(CircleShape).background(secondary))
                    Text(it, color = Color.White, fontSize = if (compact) 2.9.sp else 5.8.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (data.skills.isNotEmpty()) {
                PreviewSectionHeader("SKILLS", Color.White, Color.White.copy(alpha = 0.45f), compact)
                data.skills.take(if (compact) 4 else 6).forEach {
                    Text("• $it", color = Color.White.copy(alpha = 0.92f), fontSize = if (compact) 3.sp else 5.9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (data.certifications.isNotEmpty()) {
                PreviewSectionHeader("CERTIFICATIONS", Color.White, Color.White.copy(alpha = 0.45f), compact)
                data.certifications.take(if (compact) 2 else 3).forEach {
                    Text("• $it", color = Color.White.copy(alpha = 0.9f), fontSize = if (compact) 2.8.sp else 5.7.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }

        // Right column with warm accent top card & 2-column content tables
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .weight(0.66f)
                .padding(horizontal = if (compact) 5.5.dp else 10.dp, vertical = if (compact) 5.5.dp else 10.dp),
            verticalArrangement = Arrangement.spacedBy(if (compact) 3.dp else 6.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(secondary, RoundedCornerShape(topEnd = if (compact) 8.dp else 14.dp, bottomStart = if (compact) 4.dp else 6.dp, bottomEnd = if (compact) 4.dp else 6.dp))
                    .padding(horizontal = if (compact) 6.dp else 11.dp, vertical = if (compact) 6.dp else 12.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(name, color = onSecondary, fontWeight = FontWeight.Bold, fontSize = if (compact) 8.4.sp else 14.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(title, color = onSecondary.copy(alpha = 0.85f), fontSize = if (compact) 4.4.sp else 8.2.sp, maxLines = 1)
                }
            }

            if (data.summary.isNotBlank()) {
                PreviewSectionHeader("CAREER OBJECTIVE", primary, border, compact)
                Text(
                    text = data.summary,
                    color = Color(0xFF333840),
                    fontSize = if (compact) 3.3.sp else 6.4.sp,
                    lineHeight = if (compact) 4.3.sp else 8.5.sp,
                    maxLines = if (compact) 2 else 3,
                    overflow = TextOverflow.Ellipsis
                )
            }

            val edu = data.education.firstOrNull { it.degree.isNotBlank() || it.institution.isNotBlank() }
            if (edu != null) {
                PreviewSectionHeader("EDUCATION", primary, border, compact)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        "${edu.institution}\n${edu.year}",
                        color = Color(0xFF2B3038),
                        fontWeight = FontWeight.SemiBold,
                        fontSize = if (compact) 3.1.sp else 6.1.sp,
                        modifier = Modifier.weight(0.36f),
                        maxLines = 2
                    )
                    Text(
                        edu.degree + if (edu.details.isNotBlank()) "\n${edu.details}" else "",
                        color = Color(0xFF3D434C),
                        fontSize = if (compact) 3.1.sp else 6.1.sp,
                        modifier = Modifier.weight(0.64f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            val validProj = data.projects.filter { it.name.isNotBlank() }
            if (validProj.isNotEmpty()) {
                PreviewSectionHeader("PROJECT EXPERIENCE", primary, border, compact)
                validProj.take(if (compact) 2 else 3).forEach { proj ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            proj.name,
                            color = Color(0xFF1F2328),
                            fontWeight = FontWeight.Bold,
                            fontSize = if (compact) 3.sp else 5.9.sp,
                            modifier = Modifier.weight(0.36f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            "• ${proj.description}",
                            color = Color(0xFF3E444E),
                            fontSize = if (compact) 3.sp else 5.8.sp,
                            modifier = Modifier.weight(0.64f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            val exp = data.experience.firstOrNull { it.role.isNotBlank() || it.company.isNotBlank() }
            if (exp != null) {
                PreviewSectionHeader("INTERNSHIP", primary, border, compact)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(exp.period, color = Color(0xFF2B3038), fontWeight = FontWeight.SemiBold, fontSize = if (compact) 3.sp else 5.9.sp, modifier = Modifier.weight(0.36f), maxLines = 1)
                    Text(
                        "${exp.role} · ${exp.company}",
                        color = Color(0xFF3E444E),
                        fontSize = if (compact) 3.sp else 5.9.sp,
                        modifier = Modifier.weight(0.64f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
