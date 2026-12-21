package com.example.ui.screens.resume

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.WorkOutline
import androidx.compose.material3.AssistChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.service.resume.ResumeData
import com.example.service.resume.ResumeEducation
import com.example.service.resume.ResumeExperience
import com.example.service.resume.ResumeProject

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ResumeEditorForm(
    fileName: String,
    onFileNameChange: (String) -> Unit,
    data: ResumeData,
    onDataChange: (ResumeData) -> Unit,
    accent: Color,
    isDark: Boolean,
    isForcedChrono: Boolean = false,
    modifier: Modifier = Modifier
) {
    val chronoHint = if (isForcedChrono || data.reverseChronological) " · Newest first" else ""
    var expandPersonal by remember { mutableStateOf(true) }
    var expandSummary by remember { mutableStateOf(true) }
    var expandExperience by remember { mutableStateOf(true) }
    var expandEducation by remember { mutableStateOf(false) }
    var expandSkills by remember { mutableStateOf(true) }
    var expandProjects by remember { mutableStateOf(false) }
    var expandExtras by remember { mutableStateOf(false) }

    var skillInput by remember { mutableStateOf("") }
    var certInput by remember { mutableStateOf("") }
    var langInput by remember { mutableStateOf("") }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        OutlinedTextField(
            value = fileName,
            onValueChange = onFileNameChange,
            label = { Text("DOCX File Name") },
            suffix = { Text(".docx", color = MaterialTheme.colorScheme.onSurfaceVariant) },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("resume_file_name_input")
        )

        CollapsibleResumeSection(
            icon = Icons.Outlined.Person,
            title = "Personal Details",
            subtitle = data.fullName.ifBlank { "Name, title & contact" },
            expanded = expandPersonal,
            onToggle = { expandPersonal = !expandPersonal },
            accent = accent,
            isDark = isDark
        ) {
            OutlinedTextField(
                value = data.fullName,
                onValueChange = { onDataChange(data.copy(fullName = it)) },
                label = { Text("Full Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("resume_full_name_input")
            )
            OutlinedTextField(
                value = data.jobTitle,
                onValueChange = { onDataChange(data.copy(jobTitle = it)) },
                label = { Text("Job Title / Headline") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("resume_job_title_input")
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = data.email,
                    onValueChange = { onDataChange(data.copy(email = it)) },
                    label = { Text("Email") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = data.phone,
                    onValueChange = { onDataChange(data.copy(phone = it)) },
                    label = { Text("Phone") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            OutlinedTextField(
                value = data.location,
                onValueChange = { onDataChange(data.copy(location = it)) },
                label = { Text("Location (City, Country)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = data.linkedin,
                    onValueChange = { onDataChange(data.copy(linkedin = it)) },
                    label = { Text("LinkedIn") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = data.website,
                    onValueChange = { onDataChange(data.copy(website = it)) },
                    label = { Text("Portfolio / GitHub") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        CollapsibleResumeSection(
            icon = Icons.Outlined.Description,
            title = "Professional Summary",
            subtitle = if (data.summary.isBlank()) "Short intro or objective" else "${data.summary.length} characters",
            expanded = expandSummary,
            onToggle = { expandSummary = !expandSummary },
            accent = accent,
            isDark = isDark
        ) {
            OutlinedTextField(
                value = data.summary,
                onValueChange = { onDataChange(data.copy(summary = it)) },
                label = { Text("Summary / Career Objective") },
                minLines = 3,
                maxLines = 6,
                modifier = Modifier.fillMaxWidth().testTag("resume_summary_input")
            )
        }

        CollapsibleResumeSection(
            icon = Icons.Outlined.WorkOutline,
            title = "Experience",
            subtitle = "${data.experience.size} item${if (data.experience.size == 1) "" else "s"}$chronoHint",
            expanded = expandExperience,
            onToggle = { expandExperience = !expandExperience },
            accent = accent,
            isDark = isDark
        ) {
            data.experience.forEachIndexed { idx, exp ->
                if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "Position ${idx + 1}",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = accent
                        )
                        if (data.experience.size > 1) {
                            IconButton(
                                onClick = {
                                    onDataChange(data.copy(experience = data.experience.filterIndexed { i, _ -> i != idx }))
                                },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Outlined.DeleteOutline, contentDescription = "Remove experience", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                    OutlinedTextField(
                        value = exp.role,
                        onValueChange = { v -> updateExp(data, idx, exp.copy(role = v), onDataChange) },
                        label = { Text("Job Role") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = exp.company,
                            onValueChange = { v -> updateExp(data, idx, exp.copy(company = v), onDataChange) },
                            label = { Text("Company") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = exp.period,
                            onValueChange = { v -> updateExp(data, idx, exp.copy(period = v), onDataChange) },
                            label = { Text("Dates") },
                            singleLine = true,
                            modifier = Modifier.weight(0.9f)
                        )
                    }
                    OutlinedTextField(
                        value = exp.location,
                        onValueChange = { v -> updateExp(data, idx, exp.copy(location = v), onDataChange) },
                        label = { Text("Location") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = exp.highlights,
                        onValueChange = { v -> updateExp(data, idx, exp.copy(highlights = v), onDataChange) },
                        label = { Text("Highlights (one bullet per line)") },
                        minLines = 2,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            OutlinedButton(
                onClick = { onDataChange(data.copy(experience = data.experience + ResumeExperience())) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("resume_add_experience")
            ) {
                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Add Experience")
            }
        }

        CollapsibleResumeSection(
            icon = Icons.Outlined.School,
            title = "Education",
            subtitle = "${data.education.size} item${if (data.education.size == 1) "" else "s"}$chronoHint",
            expanded = expandEducation,
            onToggle = { expandEducation = !expandEducation },
            accent = accent,
            isDark = isDark
        ) {
            data.education.forEachIndexed { idx, edu ->
                if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Education ${idx + 1}", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = accent)
                        if (data.education.size > 1) {
                            IconButton(
                                onClick = {
                                    onDataChange(data.copy(education = data.education.filterIndexed { i, _ -> i != idx }))
                                },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Outlined.DeleteOutline, contentDescription = "Remove education", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                    OutlinedTextField(
                        value = edu.degree,
                        onValueChange = { v -> updateEdu(data, idx, edu.copy(degree = v), onDataChange) },
                        label = { Text("Degree / Qualification") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = edu.institution,
                        onValueChange = { v -> updateEdu(data, idx, edu.copy(institution = v), onDataChange) },
                        label = { Text("School / University") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = edu.year,
                            onValueChange = { v -> updateEdu(data, idx, edu.copy(year = v), onDataChange) },
                            label = { Text("Years") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = edu.location,
                            onValueChange = { v -> updateEdu(data, idx, edu.copy(location = v), onDataChange) },
                            label = { Text("Location") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = edu.details,
                        onValueChange = { v -> updateEdu(data, idx, edu.copy(details = v), onDataChange) },
                        label = { Text("GPA, Honours or Notes") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            OutlinedButton(
                onClick = { onDataChange(data.copy(education = data.education + ResumeEducation())) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            ) {
                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Add Education")
            }
        }

        CollapsibleResumeSection(
            icon = Icons.Outlined.Psychology,
            title = "Skills",
            subtitle = "${data.skills.size} skill${if (data.skills.size == 1) "" else "s"}",
            expanded = expandSkills,
            onToggle = { expandSkills = !expandSkills },
            accent = accent,
            isDark = isDark
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = skillInput,
                    onValueChange = { skillInput = it },
                    label = { Text("Add skill (comma-separated ok)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("resume_skill_input")
                )
                AssistChip(
                    onClick = {
                        val added = skillInput.split(',').map { it.trim() }.filter { it.isNotEmpty() }
                        if (added.isNotEmpty()) {
                            onDataChange(data.copy(skills = (data.skills + added).distinct()))
                            skillInput = ""
                        }
                    },
                    label = { Text("Add") },
                    leadingIcon = { Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("resume_add_skill_button")
                )
            }
            if (data.skills.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    data.skills.forEach { skill ->
                        InputChip(
                            selected = false,
                            onClick = { onDataChange(data.copy(skills = data.skills - skill)) },
                            label = { Text(skill, maxLines = 1) },
                            trailingIcon = { Icon(Icons.Outlined.Close, contentDescription = "Remove $skill", modifier = Modifier.size(16.dp)) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
            }
        }

        CollapsibleResumeSection(
            icon = Icons.Outlined.StarOutline,
            title = "Projects",
            subtitle = "${data.projects.size} project${if (data.projects.size == 1) "" else "s"}$chronoHint",
            expanded = expandProjects,
            onToggle = { expandProjects = !expandProjects },
            accent = accent,
            isDark = isDark
        ) {
            data.projects.forEachIndexed { idx, proj ->
                if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Project ${idx + 1}", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = accent)
                        IconButton(
                            onClick = {
                                onDataChange(data.copy(projects = data.projects.filterIndexed { i, _ -> i != idx }))
                            },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Outlined.DeleteOutline, contentDescription = "Remove project", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                    OutlinedTextField(
                        value = proj.name,
                        onValueChange = { v -> updateProj(data, idx, proj.copy(name = v), onDataChange) },
                        label = { Text("Project Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = proj.roleOrTech,
                            onValueChange = { v -> updateProj(data, idx, proj.copy(roleOrTech = v), onDataChange) },
                            label = { Text("Role / Tech Stack") },
                            singleLine = true,
                            modifier = Modifier.weight(1.2f)
                        )
                        OutlinedTextField(
                            value = proj.linkOrYear,
                            onValueChange = { v -> updateProj(data, idx, proj.copy(linkOrYear = v), onDataChange) },
                            label = { Text("Year") },
                            singleLine = true,
                            modifier = Modifier.weight(0.6f)
                        )
                    }
                    OutlinedTextField(
                        value = proj.description,
                        onValueChange = { v -> updateProj(data, idx, proj.copy(description = v), onDataChange) },
                        label = { Text("Description") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            OutlinedButton(
                onClick = { onDataChange(data.copy(projects = data.projects + ResumeProject())) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            ) {
                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Add Project")
            }
        }

        CollapsibleResumeSection(
            icon = Icons.Outlined.Description,
            title = "Certifications & Languages",
            subtitle = "${data.certifications.size} certs · ${data.languages.size} languages",
            expanded = expandExtras,
            onToggle = { expandExtras = !expandExtras },
            accent = accent,
            isDark = isDark
        ) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = certInput,
                    onValueChange = { certInput = it },
                    label = { Text("Add certification or award") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                AssistChip(
                    onClick = {
                        val t = certInput.trim()
                        if (t.isNotEmpty()) {
                            onDataChange(data.copy(certifications = (data.certifications + t).distinct()))
                            certInput = ""
                        }
                    },
                    label = { Text("Add") },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
            }
            if (data.certifications.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    data.certifications.forEach { cert ->
                        InputChip(
                            selected = false,
                            onClick = { onDataChange(data.copy(certifications = data.certifications - cert)) },
                            label = { Text(cert, maxLines = 1) },
                            trailingIcon = { Icon(Icons.Outlined.Close, contentDescription = "Remove $cert", modifier = Modifier.size(16.dp)) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = langInput,
                    onValueChange = { langInput = it },
                    label = { Text("Add language (e.g. English - Fluent)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                AssistChip(
                    onClick = {
                        val t = langInput.trim()
                        if (t.isNotEmpty()) {
                            onDataChange(data.copy(languages = (data.languages + t).distinct()))
                            langInput = ""
                        }
                    },
                    label = { Text("Add") },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
            }
            if (data.languages.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    data.languages.forEach { lang ->
                        InputChip(
                            selected = false,
                            onClick = { onDataChange(data.copy(languages = data.languages - lang)) },
                            label = { Text(lang, maxLines = 1) },
                            trailingIcon = { Icon(Icons.Outlined.Close, contentDescription = "Remove $lang", modifier = Modifier.size(16.dp)) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CollapsibleResumeSection(
    icon: ImageVector,
    title: String,
    subtitle: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    accent: Color,
    isDark: Boolean,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (isDark) Color(0xFF1F1B18).copy(alpha = 0.85f) else Color.White.copy(alpha = 0.90f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.42f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .clickable(onClick = onToggle)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier
                        .size(34.dp)
                        .background(accent.copy(alpha = if (isDark) 0.22f else 0.12f), RoundedCornerShape(10.dp))
                        .padding(7.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                    contentDescription = if (expanded) "Collapse $title" else "Expand $title",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                    content()
                }
            }
        }
    }
}

private fun updateExp(data: ResumeData, idx: Int, updated: ResumeExperience, onChange: (ResumeData) -> Unit) {
    onChange(data.copy(experience = data.experience.mapIndexed { i, item -> if (i == idx) updated else item }))
}

private fun updateEdu(data: ResumeData, idx: Int, updated: ResumeEducation, onChange: (ResumeData) -> Unit) {
    onChange(data.copy(education = data.education.mapIndexed { i, item -> if (i == idx) updated else item }))
}

private fun updateProj(data: ResumeData, idx: Int, updated: ResumeProject, onChange: (ResumeData) -> Unit) {
    onChange(data.copy(projects = data.projects.mapIndexed { i, item -> if (i == idx) updated else item }))
}
