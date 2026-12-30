package com.example.ui.screens.resume

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.AddAPhoto
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.service.resume.ResumeCategory
import com.example.service.resume.ResumeStyle
import com.example.service.resume.ResumeTemplate
import com.example.service.resume.ResumeTemplateCatalog
import com.example.ui.components.LiquidGlassBackground
import com.example.ui.components.glassBarContainerColor
import com.example.ui.components.FeatureTutorialId
import com.example.ui.components.glassBarHairlineColor
import com.example.ui.components.isPaperlyDarkTheme
import com.example.ui.components.rememberFeatureTutorialController
import com.example.ui.components.rememberGlassAccessibilityPrefs
import com.example.viewmodel.MainViewModel

@Composable
fun ResumeBuilderScreen(
    mainVm: MainViewModel,
    onNavigateBack: () -> Unit
) {
    val settings by mainVm.settings.collectAsStateWithLifecycle()
    val isDark = isPaperlyDarkTheme(settings.themeMode)
    val a11y = rememberGlassAccessibilityPrefs()
    rememberFeatureTutorialController(FeatureTutorialId.RESUME_BUILDER, mainVm)

    var selectedCategory by remember { mutableStateOf(ResumeCategory.ALL) }
    var selectedTemplate by remember { mutableStateOf(ResumeTemplateCatalog.templates.first()) }
    var selectedPalette by remember { mutableStateOf(ResumeTemplateCatalog.paletteById(selectedTemplate.defaultPaletteId)) }
    var resumeData by remember { mutableStateOf(selectedTemplate.sampleData) }
    var fileName by remember { mutableStateOf(defaultResumeFileName(resumeData.fullName, selectedTemplate.name)) }
    var userEditedData by remember { mutableStateOf(false) }
    var inEditorStep by remember { mutableStateOf(false) }
    var editorTabIndex by remember { mutableIntStateOf(0) } // 0 = Edit, 1 = Preview

    val accent = parseHexColor(selectedPalette.primaryHex, MaterialTheme.colorScheme.primary)
    val isForcedChrono = selectedTemplate.style == ResumeStyle.REVERSE_CHRONOLOGICAL ||
        selectedTemplate.style == ResumeStyle.TIMELINE_CHRONO ||
        selectedTemplate.style == ResumeStyle.CLASSIC_CHRONO
    val filteredTemplates = remember(selectedCategory) {
        if (selectedCategory == ResumeCategory.ALL) {
            ResumeTemplateCatalog.templates
        } else {
            ResumeTemplateCatalog.templates.filter { it.category == selectedCategory }
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            resumeData = resumeData.copy(profilePhotoUri = uri.toString())
        }
    }

    val openTemplateInEditor: (ResumeTemplate) -> Unit = { tpl ->
        val existingPhoto = resumeData.profilePhotoUri
        selectedTemplate = tpl
        selectedPalette = ResumeTemplateCatalog.paletteById(tpl.defaultPaletteId)
        if (!userEditedData) {
            resumeData = tpl.sampleData.copy(profilePhotoUri = existingPhoto)
            fileName = defaultResumeFileName(tpl.sampleData.fullName, tpl.name)
        }
        inEditorStep = true
        editorTabIndex = 0
    }

    val generateAndOpenDocx: () -> Unit = {
        val cleanBase = fileName.trim().ifBlank {
            defaultResumeFileName(resumeData.fullName, selectedTemplate.name)
        }
        mainVm.createResumeDocx(
            template = selectedTemplate,
            palette = selectedPalette,
            data = resumeData,
            fileBaseName = cleanBase
        )
    }

    BackHandler(enabled = inEditorStep) {
        inEditorStep = false
    }

    LiquidGlassBackground(
        isDark = isDark,
        reduceMotion = a11y.reduceMotion
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top bar
            Surface(
                color = glassBarContainerColor(isDark, a11y.reduceTransparency),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        IconButton(
                            onClick = { if (inEditorStep) inEditorStep = false else onNavigateBack() },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("resume_builder_back")
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = if (inEditorStep) "Back to templates" else "Back"
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (inEditorStep) "${selectedTemplate.name} Resume" else "Resume Builder",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (inEditorStep) {
                                    "Customize details, then edit freely in DOCX"
                                } else {
                                    "${ResumeTemplateCatalog.templates.size} editable DOCX templates"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (inEditorStep) {
                            TextButton(
                                onClick = {
                                    resumeData = selectedTemplate.sampleData
                                    fileName = defaultResumeFileName(selectedTemplate.sampleData.fullName, selectedTemplate.name)
                                    userEditedData = false
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("resume_use_sample_button")
                            ) {
                                Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp), tint = accent)
                                Spacer(Modifier.width(4.dp))
                                Text("Sample", color = accent, maxLines = 1)
                            }
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(0.75.dp)
                            .background(glassBarHairlineColor(isDark))
                    )
                }
            }

            AnimatedContent(
                targetState = inEditorStep,
                label = "resume_builder_step",
                modifier = Modifier.weight(1f)
            ) { editing ->
                if (!editing) {
                    // STEP 1: Template Gallery
                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val cols = when {
                            maxWidth >= 960.dp -> 4
                            maxWidth >= 640.dp -> 3
                            else -> 2
                        }
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(cols),
                            contentPadding = PaddingValues(
                                start = 16.dp,
                                end = 16.dp,
                                top = 12.dp,
                                bottom = 28.dp
                            ),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier
                                .fillMaxSize()
                                .navigationBarsPadding()
                                .testTag("resume_template_grid")
                        ) {
                            item(span = { GridItemSpan(cols) }) {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        ResumeCategory.entries.forEach { cat ->
                                            FilterChip(
                                                selected = selectedCategory == cat,
                                                onClick = { selectedCategory = cat },
                                                label = { Text(cat.label, maxLines = 1) },
                                                colors = FilterChipDefaults.filterChipColors(
                                                    selectedContainerColor = accent.copy(alpha = 0.16f),
                                                    selectedLabelColor = accent
                                                ),
                                                modifier = Modifier
                                                    .heightIn(min = 48.dp)
                                                    .testTag("resume_category_${cat.name.lowercase()}")
                                            )
                                        }
                                    }

                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = if (isDark) Color(0xFF1F1B18).copy(alpha = 0.80f) else Color.White.copy(alpha = 0.85f),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Icon(
                                                Icons.Outlined.AutoAwesome,
                                                contentDescription = null,
                                                tint = accent,
                                                modifier = Modifier.size(20.dp)
                                            )
                                            Text(
                                                text = "Tap any template to customize & export as editable DOCX.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    }
                                }
                            }

                            items(filteredTemplates, key = { it.id }) { tpl ->
                                val previewPalette = if (tpl.id == selectedTemplate.id) {
                                    selectedPalette
                                } else {
                                    ResumeTemplateCatalog.paletteById(tpl.defaultPaletteId)
                                }
                                ResumeTemplateGalleryCard(
                                    template = tpl,
                                    palette = previewPalette,
                                    isSelected = tpl.id == selectedTemplate.id,
                                    isDark = isDark,
                                    onClick = { openTemplateInEditor(tpl) }
                                )
                            }
                        }
                    }
                } else {
                    // STEP 2: Editor + Live Preview
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .imePadding()
                    ) {
                        BoxWithConstraints(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        ) {
                            val isWide = maxWidth >= 840.dp
                            if (isWide) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .weight(1.1f)
                                            .verticalScroll(rememberScrollState()),
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        TemplateAndColorControls(
                                            selectedTemplate = selectedTemplate,
                                            selectedPaletteId = selectedPalette.id,
                                            profilePhotoUri = resumeData.profilePhotoUri,
                                            reverseChronological = resumeData.reverseChronological,
                                            isForcedChrono = isForcedChrono,
                                            accent = accent,
                                            isDark = isDark,
                                            onSelectTemplate = { tpl ->
                                                selectedTemplate = tpl
                                            },
                                            onSelectPalette = { selectedPalette = it },
                                            onPickPhoto = {
                                                photoPickerLauncher.launch(
                                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                                )
                                            },
                                            onClearPhoto = {
                                                resumeData = resumeData.copy(profilePhotoUri = null)
                                            },
                                            onToggleReverseChronological = { enabled ->
                                                resumeData = resumeData.copy(reverseChronological = enabled)
                                                userEditedData = true
                                            },
                                            onClearFields = {
                                                resumeData = ResumeTemplateCatalog.emptyData()
                                                userEditedData = true
                                            }
                                        )
                                        ResumeEditorForm(
                                            fileName = fileName,
                                            onFileNameChange = { fileName = it },
                                            data = resumeData,
                                            onDataChange = {
                                                resumeData = it
                                                userEditedData = true
                                            },
                                            isForcedChrono = isForcedChrono,
                                            accent = accent,
                                            isDark = isDark
                                        )
                                        Spacer(Modifier.height(12.dp))
                                    }

                                    Column(
                                        modifier = Modifier
                                            .weight(0.9f)
                                            .verticalScroll(rememberScrollState()),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = "Live Preview (${selectedTemplate.name} · ${selectedPalette.name})",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        ResumePagePreview(
                                            style = selectedTemplate.style,
                                            palette = selectedPalette,
                                            data = resumeData,
                                            compact = false,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .widthIn(max = 460.dp)
                                                .aspectRatio(0.707f)
                                        )
                                        Spacer(Modifier.height(12.dp))
                                    }
                                }
                            } else {
                                Column(modifier = Modifier.fillMaxSize()) {
                                    // Compact tab switcher
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        FilterChip(
                                            selected = editorTabIndex == 0,
                                            onClick = { editorTabIndex = 0 },
                                            leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                            label = { Text("Edit Details", maxLines = 1) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = accent.copy(alpha = 0.16f),
                                                selectedLabelColor = accent,
                                                selectedLeadingIconColor = accent
                                            ),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .testTag("resume_tab_edit")
                                        )
                                        FilterChip(
                                            selected = editorTabIndex == 1,
                                            onClick = { editorTabIndex = 1 },
                                            leadingIcon = { Icon(Icons.Outlined.Visibility, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                            label = { Text("Live Preview", maxLines = 1) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = accent.copy(alpha = 0.16f),
                                                selectedLabelColor = accent,
                                                selectedLeadingIconColor = accent
                                            ),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .testTag("resume_tab_preview")
                                        )
                                    }

                                    if (editorTabIndex == 0) {
                                        Column(
                                            modifier = Modifier
                                                .weight(1f)
                                                .verticalScroll(rememberScrollState())
                                                .padding(horizontal = 16.dp, vertical = 4.dp),
                                            verticalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            TemplateAndColorControls(
                                                selectedTemplate = selectedTemplate,
                                                selectedPaletteId = selectedPalette.id,
                                                profilePhotoUri = resumeData.profilePhotoUri,
                                                reverseChronological = resumeData.reverseChronological,
                                                isForcedChrono = isForcedChrono,
                                                accent = accent,
                                                isDark = isDark,
                                                onSelectTemplate = { tpl ->
                                                    selectedTemplate = tpl
                                                },
                                                onSelectPalette = { selectedPalette = it },
                                                onPickPhoto = {
                                                    photoPickerLauncher.launch(
                                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                                    )
                                                },
                                                onClearPhoto = {
                                                    resumeData = resumeData.copy(profilePhotoUri = null)
                                                },
                                                onToggleReverseChronological = { enabled ->
                                                    resumeData = resumeData.copy(reverseChronological = enabled)
                                                    userEditedData = true
                                                },
                                                onClearFields = {
                                                    resumeData = ResumeTemplateCatalog.emptyData()
                                                    userEditedData = true
                                                }
                                            )
                                            ResumeEditorForm(
                                                fileName = fileName,
                                                onFileNameChange = { fileName = it },
                                                data = resumeData,
                                                onDataChange = {
                                                    resumeData = it
                                                    userEditedData = true
                                                },
                                                isForcedChrono = isForcedChrono,
                                                accent = accent,
                                                isDark = isDark
                                            )
                                            Spacer(Modifier.height(16.dp))
                                        }
                                    } else {
                                        Column(
                                            modifier = Modifier
                                                .weight(1f)
                                                .verticalScroll(rememberScrollState())
                                                .padding(horizontal = 16.dp, vertical = 8.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            TemplateAndColorControls(
                                                selectedTemplate = selectedTemplate,
                                                selectedPaletteId = selectedPalette.id,
                                                profilePhotoUri = resumeData.profilePhotoUri,
                                                reverseChronological = resumeData.reverseChronological,
                                                isForcedChrono = isForcedChrono,
                                                accent = accent,
                                                isDark = isDark,
                                                onSelectTemplate = { selectedTemplate = it },
                                                onSelectPalette = { selectedPalette = it },
                                                onPickPhoto = {
                                                    photoPickerLauncher.launch(
                                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                                    )
                                                },
                                                onClearPhoto = {
                                                    resumeData = resumeData.copy(profilePhotoUri = null)
                                                },
                                                onToggleReverseChronological = { enabled ->
                                                    resumeData = resumeData.copy(reverseChronological = enabled)
                                                    userEditedData = true
                                                },
                                                onClearFields = null
                                            )
                                            ResumePagePreview(
                                                style = selectedTemplate.style,
                                                palette = selectedPalette,
                                                data = resumeData,
                                                compact = false,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .widthIn(max = 460.dp)
                                                    .aspectRatio(0.707f)
                                            )
                                            Text(
                                                text = "Tap \"Create & Edit in DOCX\" below to tweak fonts, add a photo or signature, export PDF, or share.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Spacer(Modifier.height(12.dp))
                                        }
                                    }
                                }
                            }
                        }

                        // Sticky bottom CTA bar
                        Surface(
                            color = glassBarContainerColor(isDark, a11y.reduceTransparency),
                            shadowElevation = 6.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(0.75.dp)
                                        .background(glassBarHairlineColor(isDark))
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .navigationBarsPadding()
                                        .padding(horizontal = 16.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedButton(
                                        onClick = { inEditorStep = false },
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Text("Templates", maxLines = 1)
                                    }
                                    Button(
                                        onClick = generateAndOpenDocx,
                                        colors = ButtonDefaults.buttonColors(containerColor = accent),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("resume_create_docx_button")
                                    ) {
                                        Icon(Icons.Outlined.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text("Create & Edit in DOCX", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TemplateAndColorControls(
    selectedTemplate: ResumeTemplate,
    selectedPaletteId: String,
    profilePhotoUri: String?,
    reverseChronological: Boolean,
    isForcedChrono: Boolean,
    accent: Color,
    isDark: Boolean,
    onSelectTemplate: (ResumeTemplate) -> Unit,
    onSelectPalette: (com.example.service.resume.ResumeColorPalette) -> Unit,
    onPickPhoto: () -> Unit,
    onClearPhoto: () -> Unit,
    onToggleReverseChronological: (Boolean) -> Unit,
    onClearFields: (() -> Unit)?
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (isDark) Color(0xFF1F1B18).copy(alpha = 0.85f) else Color.White.copy(alpha = 0.90f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.42f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Template & Accent Color",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (onClearFields != null) {
                    TextButton(
                        onClick = onClearFields,
                        modifier = Modifier.heightIn(min = 48.dp).testTag("resume_clear_fields_button")
                    ) {
                        Icon(Icons.Outlined.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Clear", maxLines = 1)
                    }
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ResumeTemplateCatalog.templates.forEach { tpl ->
                    val selected = tpl.id == selectedTemplate.id
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) accent.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.55f),
                        border = BorderStroke(
                            if (selected) 1.5.dp else 1.dp,
                            if (selected) accent else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSelectTemplate(tpl) }
                            .testTag("resume_switch_tpl_${tpl.id}")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = tpl.name,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) accent else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ResumePaletteSwatchRow(
                    palettes = ResumeTemplateCatalog.palettes,
                    selectedPaletteId = selectedPaletteId,
                    onSelect = onSelectPalette
                )
            }
            if (selectedTemplate.supportsPhoto) {
                val avatarVariant = when (selectedTemplate.style) {
                    ResumeStyle.PHOTO_MINIMAL_SIDEBAR -> SamplePortraitVariant.MINIMAL_FEMALE
                    ResumeStyle.PHOTO_DUOTONE_SPLIT -> SamplePortraitVariant.DEVELOPER_FEMALE
                    else -> SamplePortraitVariant.EXECUTIVE_MALE
                }
                val avatarShape = if (selectedTemplate.style == ResumeStyle.PHOTO_BANNER_SIDEBAR) {
                    androidx.compose.foundation.shape.CircleShape
                } else {
                    RoundedCornerShape(10.dp)
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ProfilePhotoAvatar(
                        photoUri = profilePhotoUri,
                        variant = avatarVariant,
                        shape = avatarShape,
                        borderColor = accent.copy(alpha = 0.55f),
                        borderWidthDp = 1.5f,
                        modifier = Modifier.size(48.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Profile Photo",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (profilePhotoUri.isNullOrBlank()) {
                                "Optional portrait embedded in DOCX"
                            } else {
                                "Custom photo ready for export"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (!profilePhotoUri.isNullOrBlank()) {
                        IconButton(
                            onClick = onClearPhoto,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("resume_clear_photo_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "Remove profile photo",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = onPickPhoto,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("resume_pick_photo_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AddAPhoto,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = accent
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (profilePhotoUri.isNullOrBlank()) "Add" else "Change",
                            color = accent,
                            maxLines = 1
                        )
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(enabled = !isForcedChrono) {
                        onToggleReverseChronological(!reverseChronological)
                    }
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.SwapVert,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(20.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Reverse-Chronological Order",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = when {
                            isForcedChrono -> "Always newest first for ${selectedTemplate.name}"
                            reverseChronological -> "Auto-sorts experience, education & projects newest first"
                            else -> "Uses your custom manual order"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Switch(
                    checked = isForcedChrono || reverseChronological,
                    onCheckedChange = if (isForcedChrono) null else onToggleReverseChronological,
                    enabled = !isForcedChrono,
                    colors = SwitchDefaults.colors(
                        checkedTrackColor = accent,
                        checkedThumbColor = Color.White
                    ),
                    modifier = Modifier.testTag("resume_reverse_chrono_switch")
                )
            }
        }
    }
}

private fun defaultResumeFileName(fullName: String, templateName: String): String {
    val cleanName = fullName
        .trim()
        .replace(Regex("""[^A-Za-z0-9 _-]+"""), "")
        .replace(Regex("""\s+"""), "_")
        .take(36)
    return if (cleanName.isNotBlank()) "${cleanName}_Resume" else "Resume_${templateName}"
}
