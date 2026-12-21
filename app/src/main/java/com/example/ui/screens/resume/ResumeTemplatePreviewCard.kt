package com.example.ui.screens.resume

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.service.resume.ResumeColorPalette
import com.example.service.resume.ResumeData
import com.example.service.resume.ResumeStyle
import com.example.service.resume.ResumeTemplate

internal fun parseHexColor(hex: String, fallback: Color = Color(0xFF1E3A5F)): Color {
    return runCatching {
        Color(android.graphics.Color.parseColor(if (hex.startsWith("#")) hex else "#$hex"))
    }.getOrDefault(fallback)
}

@Composable
fun ResumeTemplateGalleryCard(
    template: ResumeTemplate,
    palette: ResumeColorPalette,
    isSelected: Boolean,
    isDark: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = parseHexColor(palette.primaryHex)
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (isDark) Color(0xFF1E1B18).copy(alpha = 0.88f) else Color.White.copy(alpha = 0.92f),
        border = BorderStroke(
            width = if (isSelected) 2.dp else 1.dp,
            color = if (isSelected) accent else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
        ),
        shadowElevation = if (isSelected) 6.dp else 2.dp,
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag("resume_template_card_${template.id}")
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.72f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.White)
                    .border(0.75.dp, Color(0xFFDADDE2), RoundedCornerShape(10.dp))
            ) {
                ResumePagePreview(
                    style = template.style,
                    palette = palette,
                    data = template.sampleData,
                    compact = true,
                    modifier = Modifier.fillMaxSize()
                )
                Surface(
                    color = accent.copy(alpha = 0.92f),
                    shape = RoundedCornerShape(99.dp),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                ) {
                    Text(
                        text = template.badgeText,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = template.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = template.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun ResumePagePreview(
    style: ResumeStyle,
    palette: ResumeColorPalette,
    data: ResumeData,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val primary = parseHexColor(palette.primaryHex)
    val secondary = parseHexColor(palette.secondaryHex)
    val lightBg = parseHexColor(palette.lightBgHex)
    val border = parseHexColor(palette.borderHex)
    val fontFamily = when (style) {
        ResumeStyle.CLASSIC_SERIF,
        ResumeStyle.ACADEMIC_CV,
        ResumeStyle.BOARDROOM_EXECUTIVE,
        ResumeStyle.CLASSIC_CHRONO -> FontFamily.Serif
        else -> FontFamily.SansSerif
    }

    val forceChrono = style == ResumeStyle.REVERSE_CHRONOLOGICAL ||
        style == ResumeStyle.TIMELINE_CHRONO ||
        style == ResumeStyle.CLASSIC_CHRONO
    val orderedData = data.orderedForOutput(forceReverseChronological = forceChrono)

    val name = orderedData.fullName.ifBlank { "Your Name" }
    val title = orderedData.jobTitle.ifBlank { "Job Title" }

    Surface(
        color = Color.White,
        shape = RoundedCornerShape(if (compact) 8.dp else 12.dp),
        shadowElevation = if (compact) 0.dp else 4.dp,
        modifier = modifier
    ) {
        when (style) {
            ResumeStyle.MODERN_SIDEBAR -> ModernSidebarPreview(primary, name, title, orderedData, compact)
            ResumeStyle.EXECUTIVE_BANNER -> ExecutiveBannerPreview(primary, lightBg, border, name, title, orderedData, compact)
            ResumeStyle.CLASSIC_SERIF -> CenteredSerifPreview(primary, name, title, orderedData, fontFamily, compact, academic = false)
            ResumeStyle.ACADEMIC_CV -> CenteredSerifPreview(primary, name, title, orderedData, fontFamily, compact, academic = true)
            ResumeStyle.MINIMAL_CLEAN -> MinimalCleanPreview(primary, border, name, title, orderedData, compact)
            ResumeStyle.CREATIVE_ACCENT -> CreativeAccentPreview(primary, secondary, lightBg, border, name, title, orderedData, compact)
            ResumeStyle.TECH_DEVELOPER -> TechDeveloperPreview(primary, lightBg, border, name, title, orderedData, compact)
            ResumeStyle.FRESHER_COMPACT -> FresherCompactPreview(primary, lightBg, border, name, title, orderedData, compact)
            ResumeStyle.REVERSE_CHRONOLOGICAL -> ReverseChronologicalPreview(primary, lightBg, border, name, title, orderedData, compact)
            ResumeStyle.TIMELINE_CHRONO -> TimelineChronoPreview(primary, secondary, lightBg, border, name, title, orderedData, compact)
            ResumeStyle.BOARDROOM_EXECUTIVE -> BoardroomExecutivePreview(primary, lightBg, border, name, title, orderedData, compact)
            ResumeStyle.TWO_COLUMN_CLEAN -> TwoColumnCleanPreview(primary, lightBg, border, name, title, orderedData, compact)
            ResumeStyle.COMPACT_PRO -> CompactProPreview(primary, lightBg, border, name, title, orderedData, compact)
            ResumeStyle.CLASSIC_CHRONO -> ClassicChronoPreview(primary, border, name, title, orderedData, compact)
            ResumeStyle.PHOTO_BANNER_SIDEBAR -> PhotoBannerSidebarPreview(primary, border, name, title, orderedData, compact)
            ResumeStyle.PHOTO_MINIMAL_SIDEBAR -> PhotoMinimalSidebarPreview(primary, lightBg, name, title, orderedData, compact)
            ResumeStyle.PHOTO_DUOTONE_SPLIT -> PhotoDuotoneSplitPreview(primary, secondary, border, name, title, orderedData, compact)
        }
    }
}

@Composable
private fun ModernSidebarPreview(
    primary: Color,
    name: String,
    title: String,
    data: ResumeData,
    compact: Boolean
) {
    Row(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .weight(0.35f)
                .background(primary)
                .padding(if (compact) 6.dp else 12.dp),
            verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 8.dp)
        ) {
            Text(
                text = name,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = if (compact) 8.5.sp else 14.sp,
                lineHeight = if (compact) 10.sp else 17.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = title.uppercase(),
                color = Color.White.copy(alpha = 0.85f),
                fontSize = if (compact) 4.8.sp else 8.5.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Box(Modifier.fillMaxWidth().height(0.75.dp).background(Color.White.copy(alpha = 0.45f)))
            PreviewSectionTag("CONTACT", Color.White, compact)
            listOf(data.email, data.phone, data.location).filter { it.isNotBlank() }.take(3).forEach {
                Text(it, color = Color.White.copy(alpha = 0.84f), fontSize = if (compact) 4.2.sp else 7.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (data.skills.isNotEmpty()) {
                Spacer(Modifier.height(if (compact) 2.dp else 4.dp))
                PreviewSectionTag("SKILLS", Color.White, compact)
                data.skills.take(if (compact) 5 else 8).forEach {
                    Text("• $it", color = Color.White.copy(alpha = 0.88f), fontSize = if (compact) 4.2.sp else 7.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (!compact && data.languages.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                PreviewSectionTag("LANGUAGES", Color.White, compact = false)
                data.languages.take(3).forEach {
                    Text(it, color = Color.White.copy(alpha = 0.85f), fontSize = 7.5.sp, maxLines = 1)
                }
            }
        }
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .weight(0.65f)
                .padding(if (compact) 6.dp else 12.dp),
            verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 7.dp)
        ) {
            if (data.summary.isNotBlank()) {
                PreviewSectionHeader("PROFILE", primary, primary, compact)
                Text(data.summary, color = Color(0xFF333840), fontSize = if (compact) 4.3.sp else 8.sp, lineHeight = if (compact) 5.5.sp else 11.sp, maxLines = if (compact) 3 else 4, overflow = TextOverflow.Ellipsis)
            }
            PreviewExperienceList(data, primary, compact)
            PreviewEducationList(data, primary, compact)
        }
    }
}

@Composable
private fun ExecutiveBannerPreview(
    primary: Color,
    lightBg: Color,
    border: Color,
    name: String,
    title: String,
    data: ResumeData,
    compact: Boolean
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(primary)
                .padding(horizontal = if (compact) 8.dp else 16.dp, vertical = if (compact) 8.dp else 14.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(name, color = Color.White, fontWeight = FontWeight.Bold, fontSize = if (compact) 10.sp else 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(title, color = Color.White.copy(alpha = 0.88f), fontSize = if (compact) 5.5.sp else 9.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val contact = data.contactSummaryLine(" | ")
            if (contact.isNotBlank()) {
                Text(contact, color = Color.White.copy(alpha = 0.72f), fontSize = if (compact) 4.sp else 7.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(if (compact) 7.dp else 14.dp),
            verticalArrangement = Arrangement.spacedBy(if (compact) 3.5.dp else 7.dp)
        ) {
            if (data.summary.isNotBlank()) {
                PreviewSectionHeader("SUMMARY", primary, primary, compact)
                Text(data.summary, color = Color(0xFF333840), fontSize = if (compact) 4.2.sp else 8.sp, lineHeight = if (compact) 5.3.sp else 11.sp, maxLines = if (compact) 2 else 3, overflow = TextOverflow.Ellipsis)
            }
            PreviewExperienceList(data, primary, compact)
            PreviewSkillsChips(data.skills, primary, lightBg, border, "COMPETENCIES", compact)
            PreviewEducationList(data, primary, compact)
        }
    }
}

@Composable
private fun CenteredSerifPreview(
    primary: Color,
    name: String,
    title: String,
    data: ResumeData,
    fontFamily: FontFamily,
    compact: Boolean,
    academic: Boolean
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(if (compact) 8.dp else 15.dp),
        verticalArrangement = Arrangement.spacedBy(if (compact) 3.5.dp else 6.5.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(1.5.dp)
        ) {
            Text(name, color = primary, fontFamily = fontFamily, fontWeight = FontWeight.Bold, fontSize = if (compact) 9.5.sp else 16.sp, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(title, color = Color(0xFF4B5058), fontFamily = fontFamily, fontStyle = FontStyle.Italic, fontSize = if (compact) 5.sp else 9.sp, textAlign = TextAlign.Center, maxLines = 1)
            Text(data.contactSummaryLine(" • "), color = Color(0xFF606670), fontFamily = fontFamily, fontSize = if (compact) 3.8.sp else 7.sp, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(2.dp))
            Box(Modifier.fillMaxWidth().height(if (academic) 0.9.dp else 1.3.dp).background(primary))
        }
        if (academic) {
            PreviewEducationList(data, primary, compact, fontFamily)
            PreviewExperienceList(data, primary, compact, fontFamily)
        } else {
            if (data.summary.isNotBlank()) {
                PreviewSectionHeader("SUMMARY", primary, primary, compact, fontFamily)
                Text(data.summary, color = Color(0xFF2B2F36), fontFamily = fontFamily, fontSize = if (compact) 4.2.sp else 8.sp, maxLines = if (compact) 2 else 3, overflow = TextOverflow.Ellipsis)
            }
            PreviewExperienceList(data, primary, compact, fontFamily)
            PreviewEducationList(data, primary, compact, fontFamily)
        }
        if (data.skills.isNotEmpty()) {
            PreviewSectionHeader(if (academic) "METHODS & TOOLS" else "SKILLS", primary, primary, compact, fontFamily)
            Text(data.skills.take(if (compact) 6 else 10).joinToString(" • "), color = Color(0xFF333840), fontFamily = fontFamily, fontSize = if (compact) 4.1.sp else 7.6.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun MinimalCleanPreview(
    primary: Color,
    border: Color,
    name: String,
    title: String,
    data: ResumeData,
    compact: Boolean
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(if (compact) 9.dp else 16.dp),
        verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 7.dp)
    ) {
        Text(name, color = Color(0xFF181A1F), fontWeight = FontWeight.ExtraBold, fontSize = if (compact) 11.sp else 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(title, color = primary, fontWeight = FontWeight.SemiBold, fontSize = if (compact) 5.5.sp else 10.sp, maxLines = 1)
        Text(data.contactSummaryLine(" · "), color = Color(0xFF6B7280), fontSize = if (compact) 3.9.sp else 7.2.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (data.summary.isNotBlank()) {
            Text(data.summary, color = Color(0xFF374151), fontSize = if (compact) 4.2.sp else 8.sp, lineHeight = if (compact) 5.4.sp else 11.sp, maxLines = if (compact) 2 else 3, overflow = TextOverflow.Ellipsis)
        }
        PreviewExperienceList(data, primary, compact, ruleColor = border, uppercase = false)
        PreviewEducationList(data, primary, compact, ruleColor = border, uppercase = false)
        if (data.skills.isNotEmpty()) {
            PreviewSectionHeader("Skills", primary, border, compact)
            Text(data.skills.take(if (compact) 6 else 10).joinToString(" · "), color = Color(0xFF374151), fontSize = if (compact) 4.1.sp else 7.6.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun CreativeAccentPreview(
    primary: Color,
    secondary: Color,
    lightBg: Color,
    border: Color,
    name: String,
    title: String,
    data: ResumeData,
    compact: Boolean
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(if (compact) 7.dp else 14.dp),
        verticalArrangement = Arrangement.spacedBy(if (compact) 3.5.dp else 7.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(lightBg, RoundedCornerShape(4.dp))
        ) {
            Box(
                modifier = Modifier
                    .width(if (compact) 3.dp else 5.dp)
                    .height(if (compact) 30.dp else 52.dp)
                    .background(primary)
            )
            Column(
                modifier = Modifier.padding(horizontal = if (compact) 6.dp else 10.dp, vertical = if (compact) 4.dp else 8.dp),
                verticalArrangement = Arrangement.spacedBy(1.dp)
            ) {
                Text(name, color = primary, fontWeight = FontWeight.Bold, fontSize = if (compact) 9.sp else 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(title.uppercase(), color = secondary, fontWeight = FontWeight.SemiBold, fontSize = if (compact) 4.6.sp else 8.sp, maxLines = 1)
                Text(data.contactSummaryLine(" | "), color = Color(0xFF555B64), fontSize = if (compact) 3.6.sp else 6.8.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        PreviewExperienceList(data, primary, compact, ruleColor = secondary)
        PreviewSkillsChips(data.skills, primary, lightBg, border, "TOOLKIT", compact)
        PreviewEducationList(data, primary, compact, ruleColor = secondary)
    }
}

@Composable
private fun TechDeveloperPreview(
    primary: Color,
    lightBg: Color,
    border: Color,
    name: String,
    title: String,
    data: ResumeData,
    compact: Boolean
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(if (compact) 8.dp else 14.dp),
        verticalArrangement = Arrangement.spacedBy(if (compact) 3.5.dp else 6.5.dp)
    ) {
        Text(name, color = Color(0xFF14171D), fontWeight = FontWeight.Bold, fontSize = if (compact) 10.sp else 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text("// $title", color = primary, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold, fontSize = if (compact) 5.sp else 8.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(data.contactSummaryLine(" • "), color = Color(0xFF525864), fontSize = if (compact) 3.8.sp else 7.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Box(Modifier.fillMaxWidth().height(1.2.dp).background(primary))
        PreviewSkillsChips(data.skills, primary, lightBg, border, "TECH STACK", compact)
        val firstProj = data.projects.firstOrNull { it.name.isNotBlank() }
        if (firstProj != null) {
            PreviewSectionHeader("KEY PROJECTS", primary, border, compact)
            Text(firstProj.name, color = Color(0xFF14171D), fontWeight = FontWeight.Bold, fontSize = if (compact) 4.6.sp else 8.4.sp, maxLines = 1)
            if (firstProj.description.isNotBlank()) {
                Text(firstProj.description, color = Color(0xFF3A404A), fontSize = if (compact) 4.sp else 7.4.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        PreviewExperienceList(data, primary, compact, ruleColor = border)
    }
}

@Composable
private fun FresherCompactPreview(
    primary: Color,
    lightBg: Color,
    border: Color,
    name: String,
    title: String,
    data: ResumeData,
    compact: Boolean
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(if (compact) 8.dp else 14.dp),
        verticalArrangement = Arrangement.spacedBy(if (compact) 3.dp else 6.dp)
    ) {
        Text(name, color = primary, fontWeight = FontWeight.Bold, fontSize = if (compact) 9.5.sp else 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(title, color = Color(0xFF30353D), fontWeight = FontWeight.SemiBold, fontSize = if (compact) 5.sp else 8.8.sp, maxLines = 1)
        Text(data.contactSummaryLine(" • "), color = Color(0xFF5A606B), fontSize = if (compact) 3.7.sp else 7.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Box(Modifier.fillMaxWidth().height(1.2.dp).background(primary))
        PreviewEducationList(data, primary, compact, ruleColor = border)
        PreviewSkillsChips(data.skills, primary, lightBg, border, "SKILLS", compact)
        val firstProj = data.projects.firstOrNull { it.name.isNotBlank() }
        if (firstProj != null) {
            PreviewSectionHeader("PROJECTS", primary, border, compact)
            Text(firstProj.name, color = Color(0xFF1A1E24), fontWeight = FontWeight.Bold, fontSize = if (compact) 4.6.sp else 8.2.sp, maxLines = 1)
            if (firstProj.description.isNotBlank()) {
                Text(firstProj.description, color = Color(0xFF3D434E), fontSize = if (compact) 3.9.sp else 7.4.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun PreviewSectionTag(text: String, color: Color, compact: Boolean) {
    Text(
        text = text,
        color = color,
        fontWeight = FontWeight.Bold,
        fontSize = if (compact) 4.8.sp else 8.5.sp,
        letterSpacing = 0.5.sp,
        maxLines = 1
    )
}

@Composable
internal fun PreviewSectionHeader(
    title: String,
    accent: Color,
    ruleColor: Color,
    compact: Boolean,
    fontFamily: FontFamily = FontFamily.SansSerif
) {
    Column(verticalArrangement = Arrangement.spacedBy(1.5.dp)) {
        Text(
            text = title,
            color = accent,
            fontFamily = fontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = if (compact) 4.8.sp else 8.6.sp,
            letterSpacing = 0.4.sp,
            maxLines = 1
        )
        Box(Modifier.fillMaxWidth().height(if (compact) 0.6.dp else 1.dp).background(ruleColor.copy(alpha = 0.7f)))
    }
}

@Composable
internal fun PreviewExperienceList(
    data: ResumeData,
    accent: Color,
    compact: Boolean,
    fontFamily: FontFamily = FontFamily.SansSerif,
    ruleColor: Color = accent,
    uppercase: Boolean = true
) {
    val valid = data.experience.filter { it.role.isNotBlank() || it.company.isNotBlank() }
    if (valid.isEmpty()) return
    PreviewSectionHeader(if (uppercase) "EXPERIENCE" else "Experience", accent, ruleColor, compact, fontFamily)
    valid.take(if (compact) 2 else 3).forEach { exp ->
        Column(verticalArrangement = Arrangement.spacedBy(0.5.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    exp.role.ifBlank { "Role" },
                    color = Color(0xFF1A1D22),
                    fontFamily = fontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = if (compact) 4.6.sp else 8.4.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (exp.period.isNotBlank()) {
                    Text(
                        exp.period,
                        color = Color(0xFF6B7280),
                        fontFamily = fontFamily,
                        fontSize = if (compact) 3.7.sp else 6.8.sp,
                        maxLines = 1
                    )
                }
            }
            if (exp.company.isNotBlank()) {
                Text(exp.company, color = accent, fontFamily = fontFamily, fontSize = if (compact) 4.1.sp else 7.6.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            val firstBullet = exp.highlights.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() }
            if (!firstBullet.isNullOrBlank()) {
                Text("• $firstBullet", color = Color(0xFF3E444E), fontFamily = fontFamily, fontSize = if (compact) 3.9.sp else 7.3.sp, maxLines = if (compact) 1 else 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
internal fun PreviewEducationList(
    data: ResumeData,
    accent: Color,
    compact: Boolean,
    fontFamily: FontFamily = FontFamily.SansSerif,
    ruleColor: Color = accent,
    uppercase: Boolean = true
) {
    val valid = data.education.filter { it.degree.isNotBlank() || it.institution.isNotBlank() }
    if (valid.isEmpty()) return
    PreviewSectionHeader(if (uppercase) "EDUCATION" else "Education", accent, ruleColor, compact, fontFamily)
    valid.take(if (compact) 1 else 2).forEach { edu ->
        Column(verticalArrangement = Arrangement.spacedBy(0.5.dp)) {
            Text(edu.degree.ifBlank { "Degree" }, color = Color(0xFF1A1D22), fontFamily = fontFamily, fontWeight = FontWeight.Bold, fontSize = if (compact) 4.5.sp else 8.2.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                listOf(edu.institution, edu.year).filter { it.isNotBlank() }.joinToString(" · "),
                color = Color(0xFF525864),
                fontFamily = fontFamily,
                fontSize = if (compact) 3.9.sp else 7.2.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PreviewSkillsChips(
    skills: List<String>,
    primary: Color,
    lightBg: Color,
    border: Color,
    heading: String,
    compact: Boolean
) {
    val clean = skills.map { it.trim() }.filter { it.isNotEmpty() }
    if (clean.isEmpty()) return
    PreviewSectionHeader(heading, primary, border, compact)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(if (compact) 2.dp else 4.dp),
        verticalArrangement = Arrangement.spacedBy(if (compact) 2.dp else 4.dp)
    ) {
        clean.take(if (compact) 5 else 9).forEach { skill ->
            Box(
                modifier = Modifier
                    .background(lightBg, RoundedCornerShape(3.dp))
                    .border(0.5.dp, border, RoundedCornerShape(3.dp))
                    .padding(horizontal = if (compact) 3.dp else 5.dp, vertical = if (compact) 1.dp else 2.dp)
            ) {
                Text(
                    skill,
                    color = primary,
                    fontSize = if (compact) 3.8.sp else 6.8.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
fun ResumePaletteSwatchRow(
    palettes: List<ResumeColorPalette>,
    selectedPaletteId: String,
    onSelect: (ResumeColorPalette) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        palettes.forEach { pal ->
            val selected = pal.id == selectedPaletteId
            val color = parseHexColor(pal.primaryHex)
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable { onSelect(pal) }
                    .testTag("resume_palette_${pal.id}")
            ) {
                Box(
                    modifier = Modifier
                        .size(if (selected) 32.dp else 26.dp)
                        .clip(CircleShape)
                        .background(color)
                        .border(
                            width = if (selected) 2.5.dp else 1.dp,
                            color = if (selected) MaterialTheme.colorScheme.onSurface else Color.White.copy(alpha = 0.65f),
                            shape = CircleShape
                        )
                )
            }
        }
    }
}
