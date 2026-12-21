package com.example.ui.screens.resume

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.service.resume.ResumeData

@Composable
internal fun ReverseChronologicalPreview(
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
            .padding(if (compact) 7.dp else 14.dp),
        verticalArrangement = Arrangement.spacedBy(if (compact) 3.5.dp else 6.5.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = name,
                    color = primary,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = if (compact) 9.8.sp else 16.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Box(
                    modifier = Modifier
                        .background(lightBg, RoundedCornerShape(3.dp))
                        .border(0.5.dp, border, RoundedCornerShape(3.dp))
                        .padding(horizontal = if (compact) 3.dp else 6.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = "LATEST FIRST",
                        color = primary,
                        fontWeight = FontWeight.Bold,
                        fontSize = if (compact) 3.1.sp else 5.8.sp,
                        letterSpacing = 0.3.sp,
                        maxLines = 1
                    )
                }
            }
            Text(
                text = title,
                color = Color(0xFF2B3038),
                fontWeight = FontWeight.SemiBold,
                fontSize = if (compact) 5.sp else 9.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val contact = data.contactSummaryLine(" • ")
            if (contact.isNotBlank()) {
                Text(
                    text = contact,
                    color = Color(0xFF5D6470),
                    fontSize = if (compact) 3.6.sp else 6.8.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.height(if (compact) 1.dp else 2.dp))
            Box(Modifier.fillMaxWidth().height(if (compact) 1.4.dp else 2.dp).background(primary))
        }

        if (data.summary.isNotBlank()) {
            Text(
                text = data.summary,
                color = Color(0xFF333840),
                fontSize = if (compact) 4.sp else 7.6.sp,
                lineHeight = if (compact) 5.2.sp else 10.5.sp,
                maxLines = if (compact) 2 else 3,
                overflow = TextOverflow.Ellipsis
            )
        }

        PreviewExperienceList(data, primary, compact, ruleColor = primary)
        PreviewEducationList(data, primary, compact, ruleColor = border)
        PreviewSkillsChips(data.skills, primary, lightBg, border, "CORE SKILLS", compact)
    }
}

@Composable
internal fun TimelineChronoPreview(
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
        verticalArrangement = Arrangement.spacedBy(if (compact) 3.5.dp else 6.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(lightBg, RoundedCornerShape(if (compact) 4.dp else 6.dp))
                .padding(horizontal = if (compact) 6.dp else 10.dp, vertical = if (compact) 4.5.dp else 8.dp),
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Text(
                text = name,
                color = primary,
                fontWeight = FontWeight.Bold,
                fontSize = if (compact) 9.4.sp else 15.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = title,
                color = secondary,
                fontWeight = FontWeight.SemiBold,
                fontSize = if (compact) 4.8.sp else 8.6.sp,
                maxLines = 1
            )
            val contact = data.contactSummaryLine(" | ")
            if (contact.isNotBlank()) {
                Text(
                    text = contact,
                    color = Color(0xFF555E6B),
                    fontSize = if (compact) 3.5.sp else 6.6.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        val validExp = data.experience.filter { it.role.isNotBlank() || it.company.isNotBlank() }
        if (validExp.isNotEmpty()) {
            PreviewSectionHeader("CAREER TIMELINE", primary, secondary, compact)
            Column(verticalArrangement = Arrangement.spacedBy(if (compact) 2.dp else 4.dp)) {
                validExp.take(if (compact) 3 else 4).forEachIndexed { idx, exp ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 7.dp)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxHeight().width(if (compact) 6.dp else 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Spacer(Modifier.height(if (compact) 2.dp else 3.dp))
                            Box(
                                modifier = Modifier
                                    .size(if (compact) 4.2.dp else 7.dp)
                                    .clip(CircleShape)
                                    .background(if (idx == 0) primary else secondary)
                            )
                            if (idx < (if (compact) 2 else 3) && idx < validExp.lastIndex) {
                                Box(
                                    modifier = Modifier
                                        .width(if (compact) 0.9.dp else 1.4.dp)
                                        .weight(1f)
                                        .background(border)
                                )
                            }
                        }
                        Column(
                            modifier = Modifier.weight(1f).padding(bottom = if (compact) 1.5.dp else 3.dp),
                            verticalArrangement = Arrangement.spacedBy(0.5.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = exp.role.ifBlank { "Role" },
                                    color = Color(0xFF1A1D22),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = if (compact) 4.5.sp else 8.2.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (exp.period.isNotBlank()) {
                                    Text(
                                        text = exp.period,
                                        color = primary,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = if (compact) 3.5.sp else 6.6.sp,
                                        maxLines = 1
                                    )
                                }
                            }
                            if (exp.company.isNotBlank()) {
                                Text(
                                    text = listOf(exp.company, exp.location).filter { it.isNotBlank() }.joinToString(" · "),
                                    color = Color(0xFF4F5763),
                                    fontSize = if (compact) 3.8.sp else 7.2.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            val bullet = exp.highlights.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() }
                            if (!bullet.isNullOrBlank()) {
                                Text(
                                    text = bullet,
                                    color = Color(0xFF3E444E),
                                    fontSize = if (compact) 3.6.sp else 6.9.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        PreviewEducationList(data, primary, compact, ruleColor = border)
        PreviewSkillsChips(data.skills, primary, lightBg, border, "SKILLS", compact)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BoardroomExecutivePreview(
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
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(1.5.dp)
        ) {
            Box(Modifier.fillMaxWidth().height(if (compact) 1.5.dp else 2.5.dp).background(primary))
            Spacer(Modifier.height(if (compact) 1.dp else 2.dp))
            Text(
                text = name.uppercase(),
                color = primary,
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Bold,
                fontSize = if (compact) 9.sp else 15.5.sp,
                letterSpacing = 0.8.sp,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = title,
                color = Color(0xFF3B3F46),
                fontFamily = FontFamily.Serif,
                fontStyle = FontStyle.Italic,
                fontSize = if (compact) 5.sp else 9.sp,
                textAlign = TextAlign.Center,
                maxLines = 1
            )
            val contact = data.contactSummaryLine("  •  ")
            if (contact.isNotBlank()) {
                Text(
                    text = contact,
                    color = Color(0xFF606670),
                    fontFamily = FontFamily.Serif,
                    fontSize = if (compact) 3.5.sp else 6.6.sp,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.height(if (compact) 1.dp else 2.dp))
            Box(Modifier.fillMaxWidth().height(0.75.dp).background(primary.copy(alpha = 0.7f)))
            Box(Modifier.fillMaxWidth().height(if (compact) 1.2.dp else 2.dp).background(primary))
        }

        if (data.summary.isNotBlank()) {
            PreviewSectionHeader("EXECUTIVE SUMMARY", primary, primary, compact, FontFamily.Serif)
            Text(
                text = data.summary,
                color = Color(0xFF2B2F36),
                fontFamily = FontFamily.Serif,
                fontSize = if (compact) 4.sp else 7.7.sp,
                lineHeight = if (compact) 5.2.sp else 10.6.sp,
                maxLines = if (compact) 2 else 3,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (data.skills.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(lightBg, RoundedCornerShape(3.dp))
                    .border(0.5.dp, border, RoundedCornerShape(3.dp))
                    .padding(horizontal = if (compact) 4.dp else 7.dp, vertical = if (compact) 3.dp else 5.dp)
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 9.dp),
                    verticalArrangement = Arrangement.spacedBy(if (compact) 1.dp else 2.dp)
                ) {
                    data.skills.take(if (compact) 6 else 9).forEach { skill ->
                        Text(
                            text = "▪ $skill",
                            color = primary,
                            fontFamily = FontFamily.Serif,
                            fontWeight = FontWeight.Medium,
                            fontSize = if (compact) 3.6.sp else 6.8.sp,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        PreviewExperienceList(data, primary, compact, fontFamily = FontFamily.Serif, ruleColor = primary)
        PreviewEducationList(data, primary, compact, fontFamily = FontFamily.Serif, ruleColor = border)
    }
}

@Composable
internal fun TwoColumnCleanPreview(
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
                .padding(horizontal = if (compact) 7.dp else 13.dp, vertical = if (compact) 6.dp else 10.dp),
            verticalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Text(
                text = name,
                color = Color(0xFF1A1D22),
                fontWeight = FontWeight.ExtraBold,
                fontSize = if (compact) 10.sp else 16.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = title.uppercase(),
                color = primary,
                fontWeight = FontWeight.SemiBold,
                fontSize = if (compact) 4.6.sp else 8.2.sp,
                letterSpacing = 0.5.sp,
                maxLines = 1
            )
            Spacer(Modifier.height(if (compact) 2.dp else 4.dp))
            Box(Modifier.fillMaxWidth().height(if (compact) 1.2.dp else 1.8.dp).background(primary))
        }

        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = if (compact) 7.dp else 13.dp, end = if (compact) 7.dp else 13.dp, bottom = if (compact) 6.dp else 10.dp),
            horizontalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 10.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxHeight().weight(0.64f),
                verticalArrangement = Arrangement.spacedBy(if (compact) 3.5.dp else 6.5.dp)
            ) {
                if (data.summary.isNotBlank()) {
                    PreviewSectionHeader("PROFILE", primary, border, compact)
                    Text(
                        text = data.summary,
                        color = Color(0xFF333840),
                        fontSize = if (compact) 4.sp else 7.5.sp,
                        maxLines = if (compact) 3 else 4,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                PreviewExperienceList(data, primary, compact, ruleColor = border)
            }

            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .weight(0.36f)
                    .background(lightBg, RoundedCornerShape(4.dp))
                    .border(0.5.dp, border, RoundedCornerShape(4.dp))
                    .padding(if (compact) 4.5.dp else 8.dp),
                verticalArrangement = Arrangement.spacedBy(if (compact) 3.dp else 6.dp)
            ) {
                PreviewSectionHeader("CONTACT", primary, border, compact)
                listOf(data.email, data.phone, data.location).filter { it.isNotBlank() }.take(3).forEach {
                    Text(it, color = Color(0xFF3C424D), fontSize = if (compact) 3.5.sp else 6.6.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (data.skills.isNotEmpty()) {
                    PreviewSectionHeader("SKILLS", primary, border, compact)
                    data.skills.take(if (compact) 5 else 8).forEach {
                        Text("• $it", color = Color(0xFF2B3038), fontSize = if (compact) 3.6.sp else 6.8.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                PreviewEducationList(data, primary, compact, ruleColor = border)
            }
        }
    }
}

@Composable
internal fun CompactProPreview(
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
            .padding(if (compact) 6.dp else 11.dp),
        verticalArrangement = Arrangement.spacedBy(if (compact) 2.5.dp else 5.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(primary, RoundedCornerShape(3.dp))
                .padding(horizontal = if (compact) 5.dp else 9.dp, vertical = if (compact) 3.5.dp else 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(name, color = Color.White, fontWeight = FontWeight.Bold, fontSize = if (compact) 8.5.sp else 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(title, color = Color.White.copy(alpha = 0.86f), fontSize = if (compact) 4.4.sp else 8.sp, maxLines = 1)
            }
            Text(
                text = listOf(data.email, data.phone).filter { it.isNotBlank() }.joinToString("\n"),
                color = Color.White.copy(alpha = 0.8f),
                fontSize = if (compact) 3.1.sp else 5.9.sp,
                lineHeight = if (compact) 4.sp else 7.6.sp,
                textAlign = TextAlign.End,
                maxLines = 2
            )
        }
        PreviewSkillsChips(data.skills, primary, lightBg, border, "TECHNICAL SKILLS", compact)
        PreviewExperienceList(data, primary, compact, ruleColor = border)
        val firstProj = data.projects.firstOrNull { it.name.isNotBlank() }
        if (firstProj != null) {
            PreviewSectionHeader("KEY PROJECT", primary, border, compact)
            Text(firstProj.name, color = Color(0xFF181B20), fontWeight = FontWeight.Bold, fontSize = if (compact) 4.3.sp else 7.8.sp, maxLines = 1)
            if (firstProj.description.isNotBlank()) {
                Text(firstProj.description, color = Color(0xFF3E444E), fontSize = if (compact) 3.6.sp else 6.8.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        PreviewEducationList(data, primary, compact, ruleColor = border)
    }
}

@Composable
internal fun ClassicChronoPreview(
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
            .padding(if (compact) 8.dp else 14.dp),
        verticalArrangement = Arrangement.spacedBy(if (compact) 3.5.dp else 6.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = name,
                color = Color(0xFF1B1E24),
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Bold,
                fontSize = if (compact) 10.sp else 16.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = title,
                color = primary,
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.SemiBold,
                fontSize = if (compact) 5.sp else 9.sp,
                maxLines = 1
            )
            val contact = data.contactSummaryLine("  |  ")
            if (contact.isNotBlank()) {
                Text(
                    text = contact,
                    color = Color(0xFF555B66),
                    fontFamily = FontFamily.Serif,
                    fontSize = if (compact) 3.6.sp else 6.7.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.height(if (compact) 1.5.dp else 2.5.dp))
            Box(Modifier.fillMaxWidth().height(if (compact) 1.4.dp else 2.2.dp).background(primary))
            Spacer(Modifier.height(1.dp))
            Box(Modifier.fillMaxWidth().height(0.6.dp).background(border))
        }

        if (data.summary.isNotBlank()) {
            PreviewSectionHeader("SUMMARY", primary, primary, compact, FontFamily.Serif)
            Text(
                text = data.summary,
                color = Color(0xFF2D323A),
                fontFamily = FontFamily.Serif,
                fontSize = if (compact) 4.sp else 7.6.sp,
                maxLines = if (compact) 2 else 3,
                overflow = TextOverflow.Ellipsis
            )
        }

        PreviewExperienceList(data, primary, compact, fontFamily = FontFamily.Serif, ruleColor = primary)
        PreviewEducationList(data, primary, compact, fontFamily = FontFamily.Serif, ruleColor = primary)
        if (data.skills.isNotEmpty()) {
            PreviewSectionHeader("SKILLS", primary, primary, compact, FontFamily.Serif)
            Text(
                text = data.skills.take(if (compact) 6 else 10).joinToString("  •  "),
                color = Color(0xFF333840),
                fontFamily = FontFamily.Serif,
                fontSize = if (compact) 3.9.sp else 7.3.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
