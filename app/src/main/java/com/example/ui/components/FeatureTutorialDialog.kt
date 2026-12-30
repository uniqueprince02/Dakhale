package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CallMerge
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Slideshow
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.theme.BurntOrange
import com.example.viewmodel.MainViewModel

object FeatureTutorialId {
    const val IMAGE_COMPRESSOR = "image_compressor"
    const val PDF_LOCK_UNLOCK = "pdf_lock_unlock"
    const val PPT_EDITOR = "ppt_editor"
    const val RESUME_BUILDER = "resume_builder"
    const val IMAGES_TO_PDF = "images_to_pdf"
    const val PAGE_COMPOSER = "page_composer"
    const val PDF_EDITOR = "pdf_editor"
    const val PDF_PAGES = "pdf_pages"
    const val MERGE_PDF = "merge_pdf"
    const val CONVERT_TOOLS = "convert_tools"
    const val SCREENSHOT_EDITOR = "screenshot_editor"
    const val MICRO_NOTES = "micro_notes"
}

data class FeatureTutorialStep(
    val icon: ImageVector,
    val title: String,
    val description: String,
    val tip: String? = null
)

data class FeatureTutorialSpec(
    val id: String,
    val title: String,
    val subtitle: String,
    val steps: List<FeatureTutorialStep>
)

object FeatureTutorialCatalog {
    fun forId(id: String): FeatureTutorialSpec = when (id) {
        FeatureTutorialId.IMAGE_COMPRESSOR -> FeatureTutorialSpec(
            id = id,
            title = "Image Compressor Guide",
            subtitle = "Shrink photo file sizes without losing clarity.",
            steps = listOf(
                FeatureTutorialStep(
                    icon = Icons.Default.Image,
                    title = "1. Pick or open your image",
                    description = "Choose any JPG, PNG, or WebP photo from your phone. Original files stay untouched.",
                    tip = "Tap the image preview to zoom in and compare clarity."
                ),
                FeatureTutorialStep(
                    icon = Icons.Default.Compress,
                    title = "2. Choose compression level",
                    description = "Move the quality slider or pick a target size to shrink your photo in seconds.",
                    tip = "70–85% quality gives the best balance for sharing and uploads."
                ),
                FeatureTutorialStep(
                    icon = Icons.Default.Save,
                    title = "3. Save or share",
                    description = "Save a fresh compressed copy to Downloads or share directly to WhatsApp, email, or forms."
                )
            )
        )

        FeatureTutorialId.PDF_LOCK_UNLOCK -> FeatureTutorialSpec(
            id = id,
            title = "PDF Lock & Unlock Guide",
            subtitle = "Protect sensitive PDFs or remove passwords you know.",
            steps = listOf(
                FeatureTutorialStep(
                    icon = Icons.Default.PictureAsPdf,
                    title = "1. Select your PDF",
                    description = "Pick the PDF file you want to protect with a password or unlock."
                ),
                FeatureTutorialStep(
                    icon = Icons.Default.Lock,
                    title = "2. Lock with strong security",
                    description = "Set a password to block opening, or restrict printing, copying, and editing.",
                    tip = "Save your password somewhere safe—encrypted PDFs cannot be opened without it."
                ),
                FeatureTutorialStep(
                    icon = Icons.Default.LockOpen,
                    title = "3. Unlock anytime",
                    description = "Enter the current password once to save an unlocked copy directly to your device."
                )
            )
        )

        FeatureTutorialId.PPT_EDITOR -> FeatureTutorialSpec(
            id = id,
            title = "PPT Editor Guide",
            subtitle = "Create and polish slide decks right on your phone.",
            steps = listOf(
                FeatureTutorialStep(
                    icon = Icons.Default.Slideshow,
                    title = "1. Start from a template or deck",
                    description = "Open an existing PowerPoint (.pptx) file or choose a ready-made template to start fast."
                ),
                FeatureTutorialStep(
                    icon = Icons.Default.Edit,
                    title = "2. Edit text, images & layouts",
                    description = "Tap any slide element to edit text, restyle colors, insert pictures, or switch slide layouts.",
                    tip = "Use Undo/Redo at the top anytime you want to step back."
                ),
                FeatureTutorialStep(
                    icon = Icons.Default.Download,
                    title = "3. Present or export",
                    description = "Switch to Slide Show mode, cast to a TV, or export as PPTX or PDF."
                )
            )
        )

        FeatureTutorialId.RESUME_BUILDER -> FeatureTutorialSpec(
            id = id,
            title = "Resume Builder Guide",
            subtitle = "Build a clean, job-ready resume in minutes.",
            steps = listOf(
                FeatureTutorialStep(
                    icon = Icons.Default.Description,
                    title = "1. Pick a clean template",
                    description = "Browse modern, ATS-friendly layouts and switch templates anytime without losing your text."
                ),
                FeatureTutorialStep(
                    icon = Icons.Default.TextFields,
                    title = "2. Fill each section step by step",
                    description = "Add your contact details, summary, experience, education, skills, and projects.",
                    tip = "Reorder or hide sections you don't need yet."
                ),
                FeatureTutorialStep(
                    icon = Icons.Default.PictureAsPdf,
                    title = "3. Preview & export PDF",
                    description = "Preview your live formatted page and export a crisp PDF or Word (.docx) copy."
                )
            )
        )

        FeatureTutorialId.IMAGES_TO_PDF -> FeatureTutorialSpec(
            id = id,
            title = "Images to PDF Guide",
            subtitle = "Combine photos and scans into one neat PDF.",
            steps = listOf(
                FeatureTutorialStep(
                    icon = Icons.Default.Image,
                    title = "1. Select your images",
                    description = "Pick one or multiple photos from your gallery or files. Add more anytime."
                ),
                FeatureTutorialStep(
                    icon = Icons.Default.SwapHoriz,
                    title = "2. Reorder & set page size",
                    description = "Use the up/down arrows to arrange pages, then pick A4, Letter, or Fit to Image.",
                    tip = "Choose Balanced compression to keep the PDF easy to email."
                ),
                FeatureTutorialStep(
                    icon = Icons.Default.Save,
                    title = "3. Create & save your PDF",
                    description = "Tap Create PDF, give it a clear name, and save or share immediately."
                )
            )
        )

        FeatureTutorialId.PAGE_COMPOSER -> FeatureTutorialSpec(
            id = id,
            title = "Page Composer Guide",
            subtitle = "Arrange photos, IDs, and cutouts on one printable sheet.",
            steps = listOf(
                FeatureTutorialStep(
                    icon = Icons.Default.GridView,
                    title = "1. Add photos or ID scans",
                    description = "Import front/back ID cards, receipts, or photos onto your canvas sheet."
                ),
                FeatureTutorialStep(
                    icon = Icons.Default.TouchApp,
                    title = "2. Drag, resize & align",
                    description = "Move items with your finger, pinch to resize, or use the snap/align controls for crisp spacing.",
                    tip = "Use the Fine step controls for exact print positioning."
                ),
                FeatureTutorialStep(
                    icon = Icons.Default.Print,
                    title = "3. Export print-ready sheet",
                    description = "Save a crisp PDF or image sized for A4 or Letter printing."
                )
            )
        )

        FeatureTutorialId.PDF_PAGES -> FeatureTutorialSpec(
            id = id,
            title = "Manage PDF Pages Guide",
            subtitle = "Delete, reorder, rotate, merge, or duplicate pages.",
            steps = listOf(
                FeatureTutorialStep(
                    icon = Icons.Default.TouchApp,
                    title = "1. Tap to select, hold to drag",
                    description = "Tap any page card to select it for Delete, Rotate, or Extract. Hold & drag or use arrow buttons to reorder."
                ),
                FeatureTutorialStep(
                    icon = Icons.Default.Edit,
                    title = "2. Merge or add blank pages",
                    description = "Use Merge PDF to append another document, or + Blank to insert a clean page."
                ),
                FeatureTutorialStep(
                    icon = Icons.Default.Save,
                    title = "3. Save your changes",
                    description = "Tap Save in the unsaved bar—or Export → Save As—to save your updated PDF copy.",
                    tip = "Use Overwrite if you want to replace the original file directly."
                )
            )
        )

        FeatureTutorialId.PDF_EDITOR -> FeatureTutorialSpec(
            id = id,
            title = "PDF Editor Guide",
            subtitle = "Add text, signatures, highlights, and page setup easily.",
            steps = listOf(
                FeatureTutorialStep(
                    icon = Icons.Default.Edit,
                    title = "1. Switch between Edit & Markup",
                    description = "Use Edit for text, signatures, images, whiteout, and page setup. Use Markup for highlight, draw, and notes."
                ),
                FeatureTutorialStep(
                    icon = Icons.Default.Tune,
                    title = "2. Style & position items",
                    description = "Tap the color dot at top right to adjust color, thickness, and opacity. Tap any placed item to move, resize, or delete."
                ),
                FeatureTutorialStep(
                    icon = Icons.Default.Save,
                    title = "3. Save your PDF copy",
                    description = "Tap Save when ready to keep a clean new PDF copy, or Done to return to the viewer."
                )
            )
        )

        FeatureTutorialId.MERGE_PDF -> FeatureTutorialSpec(
            id = id,
            title = "Merge PDF Guide",
            subtitle = "Join multiple PDFs into a single organized file.",
            steps = listOf(
                FeatureTutorialStep(
                    icon = Icons.Default.CallMerge,
                    title = "1. Add two or more PDFs",
                    description = "Pick the PDFs you want to combine from your device storage."
                ),
                FeatureTutorialStep(
                    icon = Icons.Default.SwapHoriz,
                    title = "2. Arrange the order",
                    description = "Move files up or down so the chapters appear in the exact order you want."
                ),
                FeatureTutorialStep(
                    icon = Icons.Default.Save,
                    title = "3. Merge & export",
                    description = "Tap Merge PDFs to generate and save one combined document."
                )
            )
        )

        FeatureTutorialId.CONVERT_TOOLS -> FeatureTutorialSpec(
            id = id,
            title = "File Converter Guide",
            subtitle = "Convert documents between PDF, Word, Excel, and images.",
            steps = listOf(
                FeatureTutorialStep(
                    icon = Icons.Default.SwapHoriz,
                    title = "1. Pick a file to convert",
                    description = "Select any supported PDF, DOCX, TXT, CSV, or image file."
                ),
                FeatureTutorialStep(
                    icon = Icons.Default.AutoAwesome,
                    title = "2. Choose output format",
                    description = "Tap the target format you need—everything runs privately on your device."
                ),
                FeatureTutorialStep(
                    icon = Icons.Default.Download,
                    title = "3. Save or open the result",
                    description = "Open the converted file immediately, save it to Downloads, or share it."
                )
            )
        )

        FeatureTutorialId.SCREENSHOT_EDITOR -> FeatureTutorialSpec(
            id = id,
            title = "Screenshot Editor Guide",
            subtitle = "Annotate, crop, blur, and polish screenshots fast.",
            steps = listOf(
                FeatureTutorialStep(
                    icon = Icons.Default.Crop,
                    title = "1. Crop & clean up",
                    description = "Trim edges, frame your screenshot on a clean background, or blur sensitive details."
                ),
                FeatureTutorialStep(
                    icon = Icons.Default.Draw,
                    title = "2. Draw arrows, text & highlights",
                    description = "Highlight key areas so anyone understands your screenshot at a glance."
                ),
                FeatureTutorialStep(
                    icon = Icons.Default.Save,
                    title = "3. Export crisp image or PDF",
                    description = "Save in full sharpness or share straight to chat and docs."
                )
            )
        )

        else -> FeatureTutorialSpec(
            id = FeatureTutorialId.MICRO_NOTES,
            title = "Micro Notes Print Guide",
            subtitle = "Fit many study pages neatly onto fewer printable sheets.",
            steps = listOf(
                FeatureTutorialStep(
                    icon = Icons.Default.GridView,
                    title = "1. Choose grid layout",
                    description = "Pick how many mini-pages fit per sheet, and toggle front/back split for double-sided printing."
                ),
                FeatureTutorialStep(
                    icon = Icons.Default.Tune,
                    title = "2. Tune quick options",
                    description = "Toggle page numbers, smart margin cropping, and cut guides to make trimming easy."
                ),
                FeatureTutorialStep(
                    icon = Icons.Default.Print,
                    title = "3. Export print-ready PDF",
                    description = "Preview zoomable sheets first, then export your printable PDF."
                )
            )
        )
    }
}

/**
 * Automatically shows a one-time, skippable step-by-step tutorial dialog the first time
 * a user opens a feature. Returns a lambda to reopen it on demand (e.g. from a '?' icon).
 */
@Composable
fun rememberFeatureTutorialController(
    tutorialId: String,
    mainVm: MainViewModel
): () -> Unit {
    val settings by mainVm.settings.collectAsStateWithLifecycle()
    val a11y = rememberGlassAccessibilityPrefs()
    val isDark = isPaperlyDarkTheme(settings.themeMode)
    val alreadySeen = tutorialId in settings.seenFeatureTutorials
    var manualOpen by remember(tutorialId) { mutableStateOf(false) }

    val shouldShow = manualOpen || !alreadySeen
    if (shouldShow) {
        val spec = remember(tutorialId) { FeatureTutorialCatalog.forId(tutorialId) }
        FeatureTutorialDialog(
            spec = spec,
            isDark = isDark,
            reduceMotion = a11y.reduceMotion,
            onDismiss = {
                manualOpen = false
                if (!alreadySeen) {
                    mainVm.markFeatureTutorialSeen(tutorialId)
                }
            }
        )
    }

    return remember(tutorialId) {
        { manualOpen = true }
    }
}

@Composable
fun FeatureTutorialHelpButton(
    onClick: () -> Unit,
    contentDescription: String = "How to use this feature",
    modifier: Modifier = Modifier
) {
    IconButton(
        onClick = onClick,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .testTag("feature_tutorial_help_button")
    ) {
        Icon(
            imageVector = Icons.Outlined.HelpOutline,
            contentDescription = contentDescription,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun FeatureTutorialDialog(
    spec: FeatureTutorialSpec,
    isDark: Boolean,
    reduceMotion: Boolean,
    onDismiss: () -> Unit
) {
    var stepIndex by remember(spec.id) { mutableIntStateOf(0) }
    val steps = spec.steps
    val safeIndex = stepIndex.coerceIn(0, (steps.size - 1).coerceAtLeast(0))
    val isLast = safeIndex >= steps.lastIndex
    val bgColor = if (isDark) Color(0xFF171C22) else Color(0xFFFDFBFA)
    val borderColor = if (isDark) Color.White.copy(alpha = 0.12f) else BurntOrange.copy(alpha = 0.22f)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = bgColor,
            border = BorderStroke(1.dp, borderColor),
            tonalElevation = 8.dp,
            shadowElevation = 12.dp,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 420.dp)
                .padding(horizontal = 20.dp)
                .testTag("feature_tutorial_dialog_${spec.id}")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Surface(
                        color = BurntOrange.copy(alpha = if (isDark) 0.22f else 0.12f),
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Text(
                            text = "Quick Guide • ${safeIndex + 1}/${steps.size}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = BurntOrange,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("feature_tutorial_skip_top")
                    ) {
                        Text("Skip", fontWeight = FontWeight.Medium)
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = spec.title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = spec.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (steps.isNotEmpty()) {
                    AnimatedContent(
                        targetState = safeIndex,
                        transitionSpec = {
                            if (reduceMotion) {
                                fadeIn() togetherWith fadeOut()
                            } else {
                                fadeIn() togetherWith fadeOut()
                            }
                        },
                        label = "tutorial_step"
                    ) { idx ->
                        val step = steps[idx]
                        Surface(
                            color = if (isDark) Color.White.copy(alpha = 0.05f) else Color.Black.copy(alpha = 0.03f),
                            shape = RoundedCornerShape(18.dp),
                            border = BorderStroke(
                                1.dp,
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(56.dp)
                                        .clip(CircleShape)
                                        .background(BurntOrange.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = step.icon,
                                        contentDescription = null,
                                        tint = BurntOrange,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                                Text(
                                    text = step.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = step.description,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                                if (!step.tip.isNullOrBlank()) {
                                    Surface(
                                        color = BurntOrange.copy(alpha = if (isDark) 0.16f else 0.09f),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Text(
                                            text = "Tip: ${step.tip}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (isDark) Color(0xFFFFCBA4) else BurntOrange,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Step progress dots
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    repeat(steps.size) { i ->
                        val active = i == safeIndex
                        Box(
                            modifier = Modifier
                                .padding(horizontal = 4.dp)
                                .height(7.dp)
                                .width(if (active) 22.dp else 7.dp)
                                .clip(CircleShape)
                                .background(
                                    if (active) BurntOrange else MaterialTheme.colorScheme.outlineVariant
                                )
                        )
                    }
                }

                Spacer(Modifier.height(2.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (safeIndex > 0) {
                        TextButton(
                            onClick = { stepIndex = (safeIndex - 1).coerceAtLeast(0) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Back")
                        }
                    } else {
                        TextButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("feature_tutorial_skip_bottom")
                        ) {
                            Text("Skip tour")
                        }
                    }

                    Button(
                        onClick = {
                            if (isLast) onDismiss() else stepIndex = safeIndex + 1
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = BurntOrange, contentColor = Color.White),
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("feature_tutorial_next")
                    ) {
                        Text(if (isLast) "Got it" else "Next", fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.width(5.dp))
                        Icon(
                            imageVector = if (isLast) Icons.Default.Check else Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}
