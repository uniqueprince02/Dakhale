package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.OpenWith
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.TextDecrease
import androidx.compose.material.icons.filled.TextIncrease
import androidx.compose.material.icons.outlined.CenterFocusStrong
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.components.glassBarContainerColor
import com.example.ui.components.glassBarHairlineColor
import com.example.ui.theme.BurntOrange
import kotlin.math.roundToInt

internal val PdfEditorSwatches = listOf(
    0xFFC4501B.toInt(), // Terracotta / Burnt Orange
    0xFF1F1A17.toInt(), // Ink Black
    0xFF2B5B84.toInt(), // Classic Blue
    0xFF2E7D52.toInt(), // Forest Green
    0xFFF5D033.toInt()  // Highlighter Yellow
)

/**
 * Clean single-row editor header shared by Edit and Markup modes:
 * unified [Edit | Markup] mode toggle on the left, plus friendly [Done] and [Save] actions on the right.
 */
@Composable
internal fun PdfEditorTopActionBar(
    isMarkupMode: Boolean,
    isDark: Boolean,
    reduceTransparency: Boolean,
    saveButtonTag: String,
    activeColorArgb: Int,
    onSwitchMode: ((toMarkup: Boolean) -> Unit)?,
    onColorDotClick: (() -> Unit)? = null,
    onDone: () -> Unit,
    onSave: () -> Unit
) {
    Surface(color = glassBarContainerColor(isDark, reduceTransparency)) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                // Unified Edit | Markup mode switcher pill
                if (onSwitchMode != null) {
                    Surface(
                        color = if (isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.05f),
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    ) {
                        Row(
                            modifier = Modifier.padding(2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ModeSegmentChip(
                                label = "Edit",
                                icon = Icons.Default.Edit,
                                selected = !isMarkupMode,
                                testTag = "pdf_editor_mode_edit",
                                onClick = { if (isMarkupMode) onSwitchMode(false) }
                            )
                            ModeSegmentChip(
                                label = "Markup",
                                icon = Icons.Default.Draw,
                                selected = isMarkupMode,
                                testTag = "pdf_editor_mode_markup",
                                onClick = { if (!isMarkupMode) onSwitchMode(true) }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.weight(1f))

                if (onColorDotClick != null) {
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(36.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onColorDotClick)
                            .semantics { contentDescription = "Style, color, and size" }
                            .testTag("pdf_editor_style_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(Color(activeColorArgb))
                                .border(2.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f), CircleShape)
                        )
                    }
                }

                TextButton(
                    onClick = onDone,
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("pdf_editor_done_button")
                ) {
                    Text(
                        text = "Done",
                        maxLines = 1,
                        softWrap = false,
                        fontWeight = FontWeight.Medium
                    )
                }

                Button(
                    onClick = onSave,
                    colors = ButtonDefaults.buttonColors(containerColor = BurntOrange, contentColor = Color.White),
                    shape = RoundedCornerShape(999.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag(saveButtonTag)
                ) {
                    Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Save", maxLines = 1, softWrap = false)
                }
            }
            HorizontalDivider(color = glassBarHairlineColor(isDark))
        }
    }
}

@Composable
private fun ModeSegmentChip(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    val bg = if (selected) BurntOrange else Color.Transparent
    val fg = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(999.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 7.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(15.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = fg,
            maxLines = 1,
            softWrap = false
        )
    }
}

/**
 * Collapsible style popover (color swatches + friendly size presets + opacity slider)
 * so the PDF canvas keeps maximum breathing room.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PdfEditorStylePopover(
    visible: Boolean,
    isDark: Boolean,
    reduceTransparency: Boolean,
    reduceMotion: Boolean,
    activeColorArgb: Int,
    strokeWidthPt: Float?,
    opacity: Float?,
    onSelectColor: (Int) -> Unit,
    onStrokeWidthChange: ((Float) -> Unit)? = null,
    onOpacityChange: ((Float) -> Unit)? = null,
    onClose: () -> Unit
) {
    AnimatedVisibility(
        visible = visible,
        enter = if (reduceMotion) fadeIn() else expandVertically(tween(180)) + fadeIn(tween(150)),
        exit = if (reduceMotion) fadeOut() else shrinkVertically(tween(160)) + fadeOut(tween(120))
    ) {
        Surface(color = glassBarContainerColor(isDark, reduceTransparency)) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Color & Style",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    TextButton(onClick = onClose, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text("Close")
                    }
                }

                // Accessible color swatches
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PdfEditorSwatches.forEach { argb ->
                        val isSelected = activeColorArgb == argb
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(44.dp)
                                .clip(CircleShape)
                                .clickable { onSelectColor(argb) }
                                .semantics {
                                    contentDescription = if (isSelected) "Selected color" else "Choose color"
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(if (isSelected) 30.dp else 26.dp)
                                    .clip(CircleShape)
                                    .background(Color(argb))
                                    .border(
                                        width = if (isSelected) 2.5.dp else 1.dp,
                                        color = if (isSelected) BurntOrange else MaterialTheme.colorScheme.outline,
                                        shape = CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isSelected) {
                                    Icon(
                                        Icons.Default.Check,
                                        contentDescription = null,
                                        tint = if (argb == 0xFFF5D033.toInt()) Color.Black else Color.White,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                if (strokeWidthPt != null && onStrokeWidthChange != null) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Thickness", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium)
                            Text("${strokeWidthPt.roundToInt()} pt", style = MaterialTheme.typography.labelSmall, color = BurntOrange)
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("Thin" to 2f, "Medium" to 4f, "Thick" to 8f).forEach { (label, pt) ->
                                FilterChip(
                                    selected = kotlin.math.abs(strokeWidthPt - pt) < 1f,
                                    onClick = { onStrokeWidthChange(pt) },
                                    label = { Text(label) }
                                )
                            }
                        }
                        Slider(
                            value = strokeWidthPt,
                            onValueChange = onStrokeWidthChange,
                            valueRange = 1f..12f,
                            colors = SliderDefaults.colors(thumbColor = BurntOrange, activeTrackColor = BurntOrange)
                        )
                    }
                }

                if (opacity != null && onOpacityChange != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            "Strength",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.width(62.dp)
                        )
                        Slider(
                            value = opacity,
                            onValueChange = onOpacityChange,
                            valueRange = 0.25f..1f,
                            colors = SliderDefaults.colors(thumbColor = BurntOrange, activeTrackColor = BurntOrange),
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            "${(opacity * 100).roundToInt()}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = BurntOrange,
                            modifier = Modifier.width(38.dp)
                        )
                    }
                }
                HorizontalDivider(color = glassBarHairlineColor(isDark))
            }
        }
    }
}

/**
 * Tactile icon-over-label tool button with generous 56dp height and clear selected highlight.
 */
@Composable
internal fun PdfEditorToolButton(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val bgColor = if (selected) {
        BurntOrange.copy(alpha = 0.16f)
    } else {
        Color.Transparent
    }
    val borderColor = if (selected) {
        BurntOrange.copy(alpha = 0.55f)
    } else {
        Color.Transparent
    }
    val tint = if (selected) BurntOrange else MaterialTheme.colorScheme.onSurfaceVariant

    Column(
        modifier = modifier
            .widthIn(min = 60.dp)
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(bgColor)
            .border(1.dp, borderColor, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 7.dp)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(21.dp)
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = tint,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Compact contextual bar shown directly above the bottom dock when an item (text, signature, image)
 * is selected — no guessing about double-tapping or scrolling to find Position / Delete!
 */
@Composable
internal fun PdfSelectionActionBar(
    isTextBox: Boolean,
    activeColorArgb: Int,
    positionActive: Boolean,
    alignActive: Boolean,
    isDark: Boolean,
    reduceTransparency: Boolean,
    onEditText: () -> Unit,
    onScaleDown: () -> Unit,
    onScaleUp: () -> Unit,
    onTogglePosition: () -> Unit,
    onToggleAlign: () -> Unit,
    onOpenColor: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        color = glassBarContainerColor(isDark, reduceTransparency),
        shadowElevation = 4.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(color = glassBarHairlineColor(isDark))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (isTextBox) {
                    TextButton(
                        onClick = onEditText,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("pdf_selection_edit_text")
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp), tint = BurntOrange)
                        Spacer(Modifier.width(4.dp))
                        Text("Edit", color = BurntOrange, fontWeight = FontWeight.SemiBold)
                    }
                    IconButton(onClick = onScaleDown, modifier = Modifier.minimumInteractiveComponentSize()) {
                        Icon(Icons.Default.TextDecrease, contentDescription = "Smaller text")
                    }
                    IconButton(onClick = onScaleUp, modifier = Modifier.minimumInteractiveComponentSize()) {
                        Icon(Icons.Default.TextIncrease, contentDescription = "Larger text")
                    }
                }
                FilterChip(
                    selected = positionActive,
                    onClick = onTogglePosition,
                    label = { Text("Move") },
                    leadingIcon = { Icon(Icons.Default.OpenWith, contentDescription = null, modifier = Modifier.size(16.dp)) }
                )
                FilterChip(
                    selected = alignActive,
                    onClick = onToggleAlign,
                    label = { Text("Align") },
                    leadingIcon = { Icon(Icons.Outlined.CenterFocusStrong, contentDescription = null, modifier = Modifier.size(16.dp)) }
                )
                if (isTextBox) {
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(44.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onOpenColor)
                            .semantics { contentDescription = "Change text color" },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(Color(activeColorArgb))
                                .border(2.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f), CircleShape)
                        )
                    }
                }
                Spacer(Modifier.width(4.dp))
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("pdf_selection_delete")
                ) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete selected item", tint = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

/**
 * Plain-English contextual tip + compact accessible page switcher row.
 */
@Composable
internal fun PdfEditorFooterStrip(
    hintText: String,
    currentPage: Int,
    pageCount: Int,
    onPrevPage: () -> Unit,
    onNextPage: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 14.dp, end = 6.dp, top = 0.dp, bottom = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = hintText,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = onPrevPage,
                enabled = currentPage > 0,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Previous page", modifier = Modifier.size(18.dp))
            }
            Text(
                text = "${currentPage + 1} / $pageCount",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                softWrap = false
            )
            IconButton(
                onClick = onNextPage,
                enabled = currentPage < pageCount - 1,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Next page", modifier = Modifier.size(18.dp))
            }
        }
    }
}
