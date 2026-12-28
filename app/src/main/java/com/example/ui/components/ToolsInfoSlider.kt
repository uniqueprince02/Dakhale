package com.example.ui.components

import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicLong

@Immutable
data class ToolsPromoAction(
    val label: String,
    val toolId: String,
    val isPrimary: Boolean = true
)

@Immutable
data class ToolsPromoSlide(
    val id: String,
    val title: String,
    val description: String,
    val artKind: ToolSlideArtKind,
    val actions: List<ToolsPromoAction>,
    val badgeText: String? = null
)

object ToolsInfoSliderCatalog {
    /**
     * Single source of truth for the newest featured tool slide shown first (position 1)
     * with the "NEW" badge. When another new feature is added in a future release, replace
     * [latestNewSlide] and move the previous slide into [regularSlides] without a "NEW"
     * badge so the previous feature automatically becomes an older regular slide.
     */
    private val latestNewSlide: ToolsPromoSlide = ToolsPromoSlide(
        id = "micro_notes_print",
        title = "Micro Notes Print",
        description = "1–36 pages per sheet, smart margin crop, duplex flip & pocket booklets offline.",
        artKind = ToolSlideArtKind.MICRO_NOTES_NUP,
        badgeText = "NEW",
        actions = listOf(
            ToolsPromoAction(label = "TRY NOW", toolId = "MICRO_NOTES_PRINT", isPrimary = true)
        )
    )

    private val regularSlides: List<ToolsPromoSlide> = listOf(
        ToolsPromoSlide(
            id = "page_composer",
            title = "Page Composer",
            description = "Arrange photos and PDF pages on A4 sheets with borders, snapping, backgrounds and crisp export.",
            artKind = ToolSlideArtKind.PHOTO_COLLAGE_A4,
            actions = listOf(
                ToolsPromoAction(label = "OPEN COMPOSER", toolId = "PAGE_COMPOSER", isPrimary = true)
            )
        ),
        ToolsPromoSlide(
            id = "resume_builder",
            title = "Resume Builder",
            description = "17 editable templates & reverse-chronological order with photo support and PDF export.",
            artKind = ToolSlideArtKind.RESUME_CV,
            actions = listOf(
                ToolsPromoAction(label = "CREATE RESUME", toolId = "RESUME_BUILDER", isPrimary = true)
            )
        ),
        ToolsPromoSlide(
            id = "word_viewer",
            title = "Word Viewer & Editor",
            description = "Read, create and edit DOCX documents cleanly right inside Dakhale.",
            artKind = ToolSlideArtKind.WORD_DOC,
            actions = listOf(
                ToolsPromoAction(label = "TRY NOW", toolId = "OPEN_WORD", isPrimary = true)
            )
        ),
        ToolsPromoSlide(
            id = "excel_editor",
            title = "Excel & New Sheet",
            description = "View, edit and create XLSX & CSV spreadsheets to organize your data effortlessly.",
            artKind = ToolSlideArtKind.EXCEL_SHEET,
            actions = listOf(
                ToolsPromoAction(label = "TRY NOW", toolId = "OPEN_EXCEL", isPrimary = true),
                ToolsPromoAction(label = "New Sheet", toolId = "NEW_SHEET", isPrimary = false)
            )
        ),
        ToolsPromoSlide(
            id = "pdf_security",
            title = "PDF Protect & Unlock",
            description = "Encrypt PDFs with AES-256 passwords or unlock authorized files cleanly.",
            artKind = ToolSlideArtKind.PDF_SECURITY,
            actions = listOf(
                ToolsPromoAction(label = "Protect PDF", toolId = "PROTECT_PDF", isPrimary = true),
                ToolsPromoAction(label = "Unlock PDF", toolId = "UNLOCK_PDF", isPrimary = false)
            )
        ),
        ToolsPromoSlide(
            id = "ppt_all_in_one",
            title = "PPT All-in-One",
            description = "Edit PPT/PPTX decks, create new slides, or pick ready-made templates in one place.",
            artKind = ToolSlideArtKind.PPT_ALL_IN_ONE,
            badgeText = "3 IN 1",
            actions = listOf(
                ToolsPromoAction(label = "Editor", toolId = "OPEN_PPT", isPrimary = true),
                ToolsPromoAction(label = "Creator", toolId = "NEW_PPT", isPrimary = false),
                ToolsPromoAction(label = "Templates", toolId = "PPT_TEMPLATES", isPrimary = false)
            )
        ),
        ToolsPromoSlide(
            id = "screenshot_editor",
            title = "Screenshot Editor",
            description = "Edit text, add markups, blur sensitive details and annotate screenshots fast.",
            artKind = ToolSlideArtKind.SCREENSHOT_EDITOR,
            actions = listOf(
                ToolsPromoAction(label = "OPEN EDITOR", toolId = "SCREENSHOT_EDITOR", isPrimary = true)
            )
        ),
        ToolsPromoSlide(
            id = "pdf_merge_compress",
            title = "Merge, Split & Compress",
            description = "Combine PDFs, extract specific pages, or shrink file sizes right on-device.",
            artKind = ToolSlideArtKind.PDF_MERGE_COMPRESS,
            badgeText = "3 IN 1",
            actions = listOf(
                ToolsPromoAction(label = "Merge", toolId = "MERGE", isPrimary = true),
                ToolsPromoAction(label = "Split", toolId = "SPLIT", isPrimary = false),
                ToolsPromoAction(label = "Compress", toolId = "COMPRESS", isPrimary = false)
            )
        ),
        ToolsPromoSlide(
            id = "ocr_and_sign",
            title = "OCR & Digital Sign",
            description = "Scan printed text from documents or draw and stamp signatures onto PDFs.",
            artKind = ToolSlideArtKind.OCR_AND_SIGN,
            actions = listOf(
                ToolsPromoAction(label = "Scan OCR", toolId = "OCR", isPrimary = true),
                ToolsPromoAction(label = "Sign PDF", toolId = "SIGN", isPrimary = false)
            )
        ),
        ToolsPromoSlide(
            id = "images_and_converters",
            title = "Images to PDF & Convert",
            description = "Convert photos into clean PDFs or switch between PDF, Word and Excel formats.",
            artKind = ToolSlideArtKind.IMAGES_AND_CONVERT,
            actions = listOf(
                ToolsPromoAction(label = "Images to PDF", toolId = "IMAGES_TO_PDF", isPrimary = true),
                ToolsPromoAction(label = "All Converters", toolId = "CONVERT", isPrimary = false)
            )
        )
    )

    val slides: List<ToolsPromoSlide> = listOf(latestNewSlide) + regularSlides
}

private val SLIDER_CARD_HEIGHT = 158.dp
private const val AUTO_SLIDE_INTERVAL_MS = 4000L
private const val AUTO_SLIDE_ANIMATION_MS = 520
private const val VIRTUAL_LOOP_MULTIPLIER = 1000

/**
 * Interactive, auto-sliding 10-card promotional banner displayed on Dakhale's Tools page
 * directly above Viewers & Editors. Uses a single lifecycle-scoped loop with forward
 * wrap-around so autoplay slides continuously every 4 seconds without self-cancelling
 * animations or stopping after manual interaction.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ToolsInfoSlider(
    isDark: Boolean,
    reduceMotion: Boolean,
    onSelectTool: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val slides = ToolsInfoSliderCatalog.slides
    val realCount = slides.size
    val virtualCount = remember(realCount) { realCount * VIRTUAL_LOOP_MULTIPLIER }
    val initialVirtualPage = remember(realCount) {
        val mid = virtualCount / 2
        mid - (mid % realCount) // Always lands on slide 1 (index 0: latest NEW feature)
    }

    val pagerState = rememberPagerState(initialPage = initialVirtualPage, pageCount = { virtualCount })
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    val isDragged by pagerState.interactionSource.collectIsDraggedAsState()
    val latestIsDragged by rememberUpdatedState(isDragged)
    val latestReduceMotion by rememberUpdatedState(reduceMotion)
    val lastManualInteractionMs = remember { AtomicLong(0L) }
    var manualNavJob by remember { mutableStateOf<Job?>(null) }

    val displayIndex = ((pagerState.currentPage % realCount) + realCount) % realCount

    // Single lifecycle-bound autoplay loop: never keyed on isScrollInProgress so
    // its own animateScrollToPage call cannot cancel itself mid-transition.
    LaunchedEffect(pagerState, lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var nextTickAt = System.currentTimeMillis() + AUTO_SLIDE_INTERVAL_MS
            var observedManualMs = lastManualInteractionMs.get()
            var wasDragged = false

            while (isActive) {
                delay(200L)

                if (latestIsDragged) {
                    wasDragged = true
                    nextTickAt = System.currentTimeMillis() + AUTO_SLIDE_INTERVAL_MS
                    continue
                }
                if (wasDragged) {
                    wasDragged = false
                    nextTickAt = System.currentTimeMillis() + AUTO_SLIDE_INTERVAL_MS
                    continue
                }

                val currentManualMs = lastManualInteractionMs.get()
                if (currentManualMs != observedManualMs) {
                    observedManualMs = currentManualMs
                    nextTickAt = System.currentTimeMillis() + AUTO_SLIDE_INTERVAL_MS
                    continue
                }

                if (pagerState.isScrollInProgress) {
                    continue
                }

                if (System.currentTimeMillis() >= nextTickAt) {
                    val target = if (pagerState.currentPage + 1 < virtualCount) {
                        pagerState.currentPage + 1
                    } else {
                        initialVirtualPage
                    }
                    runCatching {
                        if (latestReduceMotion) {
                            pagerState.scrollToPage(target)
                        } else {
                            pagerState.animateScrollToPage(
                                page = target,
                                animationSpec = tween(durationMillis = AUTO_SLIDE_ANIMATION_MS)
                            )
                        }
                    }
                    observedManualMs = lastManualInteractionMs.get()
                    nextTickAt = System.currentTimeMillis() + AUTO_SLIDE_INTERVAL_MS
                }
            }
        }
    }

    fun navigateBy(delta: Int) {
        lastManualInteractionMs.set(System.currentTimeMillis())
        manualNavJob?.cancel()
        manualNavJob = scope.launch {
            val rawTarget = pagerState.currentPage + delta
            val target = when {
                rawTarget < 0 -> initialVirtualPage + (realCount - 1)
                rawTarget >= virtualCount -> initialVirtualPage
                else -> rawTarget
            }
            if (latestReduceMotion) {
                pagerState.scrollToPage(target)
            } else {
                pagerState.animateScrollToPage(
                    page = target,
                    animationSpec = tween(durationMillis = 420)
                )
            }
        }
    }

    val bannerBrush = if (isDark) {
        Brush.linearGradient(
            colors = listOf(Color(0xFF13263E), Color(0xFF1D3859), Color(0xFF112238))
        )
    } else {
        Brush.linearGradient(
            colors = listOf(Color(0xFFE9F4FF), Color(0xFFCDE4FF), Color(0xFFE0F0FF))
        )
    }
    val glowBorder = if (isDark) Color(0xFF5FA8FF).copy(alpha = 0.40f) else Color(0xFF7CB7FF).copy(alpha = 0.65f)
    val accentBlue = if (isDark) Color(0xFF5AA9FF) else Color(0xFF1565C0)
    val titleColor = if (isDark) Color(0xFFF3F8FF) else Color(0xFF0E2A4D)
    val descColor = if (isDark) Color(0xFFBDD3EE) else Color(0xFF2D4B6E)
    val chipBg = if (isDark) Color(0xFF234266).copy(alpha = 0.85f) else Color.White.copy(alpha = 0.88f)
    val chipBorder = if (isDark) Color(0xFF6BAEFF).copy(alpha = 0.45f) else Color(0xFF7CB7FF).copy(alpha = 0.60f)

    Surface(
        shape = RoundedCornerShape(22.dp),
        shadowElevation = if (isDark) 4.dp else 6.dp,
        border = BorderStroke(1.dp, glowBorder),
        color = Color.Transparent,
        modifier = modifier
            .fillMaxWidth()
            .height(SLIDER_CARD_HEIGHT)
            .testTag("tools_info_slider")
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(bannerBrush)
        ) {
            HorizontalPager(
                state = pagerState,
                contentPadding = PaddingValues(horizontal = 0.dp),
                modifier = Modifier.fillMaxSize()
            ) { pageIdx ->
                val slide = slides[((pageIdx % realCount) + realCount) % realCount]
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = 18.dp, end = 22.dp, top = 14.dp, bottom = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.size(84.dp)
                    ) {
                        ToolSlideIllustration(
                            kind = slide.artKind,
                            size = 84.dp
                        )
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (!slide.badgeText.isNullOrBlank()) {
                                Surface(
                                    color = if (slide.badgeText == "NEW") Color(0xFFFF5A36) else accentBlue,
                                    shape = RoundedCornerShape(99.dp)
                                ) {
                                    Text(
                                        text = slide.badgeText,
                                        color = Color.White,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        letterSpacing = 0.4.sp,
                                        maxLines = 1,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                text = slide.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = titleColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                        }

                        Text(
                            text = slide.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = descColor,
                            lineHeight = 15.5.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            slide.actions.forEach { action ->
                                if (action.isPrimary) {
                                    Button(
                                        onClick = { onSelectTool(action.toolId) },
                                        shape = RoundedCornerShape(10.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = accentBlue,
                                            contentColor = Color.White
                                        ),
                                        contentPadding = PaddingValues(horizontal = 11.dp, vertical = 5.dp),
                                        modifier = Modifier
                                            .heightIn(min = 34.dp)
                                            .minimumInteractiveComponentSize()
                                            .testTag("tools_slider_cta_${action.toolId.lowercase()}")
                                    ) {
                                        Text(
                                            text = action.label,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1
                                        )
                                    }
                                } else {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = chipBg,
                                        border = BorderStroke(1.dp, chipBorder),
                                        modifier = Modifier
                                            .heightIn(min = 34.dp)
                                            .minimumInteractiveComponentSize()
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable { onSelectTool(action.toolId) }
                                            .testTag("tools_slider_cta_${action.toolId.lowercase()}")
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                                        ) {
                                            Text(
                                                text = action.label,
                                                color = titleColor,
                                                fontSize = 10.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Top-end slide counter pill (e.g. 1/10)
            Surface(
                shape = RoundedCornerShape(99.dp),
                color = if (isDark) Color(0xFF0A1624).copy(alpha = 0.72f) else Color.White.copy(alpha = 0.85f),
                border = BorderStroke(0.75.dp, glowBorder.copy(alpha = 0.5f)),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 10.dp, end = 12.dp)
                    .testTag("tools_slider_counter")
            ) {
                Text(
                    text = "${displayIndex + 1}/$realCount",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = titleColor,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }

            // Left navigation arrow (48dp touch target, subtle 26dp pill visual)
            IconButton(
                onClick = { navigateBy(-1) },
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .minimumInteractiveComponentSize()
                    .testTag("tools_slider_prev")
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(if (isDark) Color(0xFF0B192C).copy(alpha = 0.65f) else Color.White.copy(alpha = 0.78f))
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                        contentDescription = "Previous slide",
                        tint = titleColor,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // Right navigation arrow (48dp touch target, subtle 26dp pill visual)
            IconButton(
                onClick = { navigateBy(1) },
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .minimumInteractiveComponentSize()
                    .testTag("tools_slider_next")
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(if (isDark) Color(0xFF0B192C).copy(alpha = 0.65f) else Color.White.copy(alpha = 0.78f))
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = "Next slide",
                        tint = titleColor,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
