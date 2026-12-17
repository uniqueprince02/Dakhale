package com.example.ui.components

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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatAlignLeft
import androidx.compose.material.icons.automirrored.filled.FormatAlignRight
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.RotateLeft
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FormatAlignCenter
import androidx.compose.material.icons.filled.FormatBold
import androidx.compose.material.icons.filled.FormatItalic
import androidx.compose.material.icons.filled.FormatUnderlined
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.service.FloatingBoxDesignPreset
import com.example.service.FloatingTextBoxSpec
import com.example.ui.theme.FrauncesFontFamily
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.PlusJakartaFontFamily
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DocxFloatingTextBoxSheet(
    spec: FloatingTextBoxSpec,
    onPreviewSpec: (FloatingTextBoxSpec) -> Unit,
    onCommitSpec: (FloatingTextBoxSpec) -> Unit,
    onDuplicate: (FloatingTextBoxSpec) -> Unit,
    onDelete: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var textDraft by remember(spec.boxId) { mutableStateOf(spec.text) }
    var rotationDraft by remember(spec.boxId, spec.rotationDeg) { mutableFloatStateOf(spec.rotationDeg) }

    LaunchedEffect(spec.text) {
        if (spec.text != textDraft) {
            textDraft = spec.text
        }
    }

    LaunchedEffect(textDraft, spec.boxId) {
        if (textDraft != spec.text) {
            delay(320)
            onCommitSpec(spec.copy(text = textDraft))
        }
    }

    val fonts = listOf("Sans", "Clean", "Serif", "Classic", "Mono", "Script")
    val textColors = listOf(
        "#1F1A17" to "Ink",
        "#FFFFFF" to "White",
        "#C4501B" to "Dakhale",
        "#1D4ED8" to "Navy",
        "#0F766E" to "Teal",
        "#15803D" to "Forest",
        "#DC2626" to "Crimson",
        "#7C3AED" to "Violet",
        "#B45309" to "Amber",
        "#374151" to "Slate"
    )
    val fillColors = listOf<Pair<String?, String>>(
        null to "Clear",
        "#FFF3E0" to "Peach",
        "#F1F5F9" to "Mist",
        "#EFF6FF" to "Sky",
        "#ECFDF5" to "Mint",
        "#FEF2F2" to "Blush",
        "#FEFCE8" to "Cream",
        "#C4501B" to "Orange",
        "#1D4ED8" to "Blue",
        "#1F1A17" to "Dark"
    )
    val borderColors = listOf<Pair<String?, String>>(
        null to "None",
        "#C4501B" to "Dakhale",
        "#1F1A17" to "Ink",
        "#1D4ED8" to "Navy",
        "#15803D" to "Forest",
        "#64748B" to "Slate",
        "#DC2626" to "Crimson",
        "#7C3AED" to "Violet"
    )

    val currentSpec = spec.copy(text = textDraft, rotationDeg = rotationDraft)

    ModalBottomSheet(
        onDismissRequest = {
            if (textDraft != spec.text) {
                onCommitSpec(currentSpec)
            }
            onDismiss()
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 6.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Floating Text Box",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Drag box on the page to move • Pull corner dot to resize",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = { onDuplicate(currentSpec) },
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("docx_textbox_duplicate")
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = "Duplicate text box")
                }
                IconButton(
                    onClick = { onDelete(spec.boxId) },
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("docx_textbox_delete")
                ) {
                    Icon(
                        Icons.Default.DeleteOutline,
                        contentDescription = "Delete text box",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
                TextButton(
                    onClick = {
                        if (textDraft != spec.text) {
                            onCommitSpec(currentSpec)
                        }
                        onDismiss()
                    },
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("docx_textbox_done")
                ) {
                    Text("Done", fontWeight = FontWeight.SemiBold)
                }
            }

            OutlinedTextField(
                value = textDraft,
                onValueChange = { textDraft = it },
                label = { Text("Text content") },
                minLines = 2,
                maxLines = 5,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("docx_textbox_input")
            )

            // Design Presets
            Text(
                text = "Design Style",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FloatingBoxDesignPreset.entries.forEach { preset ->
                    val fillCol = parseHexColorOr(preset.fillColorHex, Color.Transparent)
                    val borderCol = parseHexColorOr(preset.borderColorHex, MaterialTheme.colorScheme.outlineVariant)
                    val txtCol = parseHexColorOr(preset.textColorHex, Color(0xFF1F1A17))
                    val shape = when (preset.cornerStyle) {
                        "ellipse" -> CircleShape
                        "roundRect" -> RoundedCornerShape(10.dp)
                        else -> RoundedCornerShape(3.dp)
                    }
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(shape)
                            .background(fillCol)
                            .border(
                                width = if (preset.borderColorHex != null) 1.5.dp else 1.dp,
                                color = borderCol,
                                shape = shape
                            )
                            .clickable {
                                onCommitSpec(
                                    currentSpec.copy(
                                        fillColorHex = preset.fillColorHex,
                                        borderColorHex = preset.borderColorHex,
                                        textColorHex = preset.textColorHex,
                                        cornerStyle = preset.cornerStyle,
                                        bold = preset.bold
                                    )
                                )
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = preset.label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (preset.bold) FontWeight.Bold else FontWeight.Medium,
                            color = if (preset.fillColorHex == null) MaterialTheme.colorScheme.onSurface else txtCol
                        )
                    }
                }
            }

            // Font Family & Quick Text Style
            Text(
                text = "Font & Style",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                fonts.forEach { f ->
                    val selected = currentSpec.fontFamily == f
                    FilterChip(
                        selected = selected,
                        onClick = { onCommitSpec(currentSpec.copy(fontFamily = f)) },
                        label = {
                            Text(
                                text = f,
                                fontFamily = sheetFontFamily(f),
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { onCommitSpec(currentSpec.copy(bold = !currentSpec.bold)) },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        Icons.Default.FormatBold,
                        contentDescription = "Bold",
                        tint = if (currentSpec.bold) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                    )
                }
                IconButton(
                    onClick = { onCommitSpec(currentSpec.copy(italic = !currentSpec.italic)) },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        Icons.Default.FormatItalic,
                        contentDescription = "Italic",
                        tint = if (currentSpec.italic) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                    )
                }
                IconButton(
                    onClick = { onCommitSpec(currentSpec.copy(underline = !currentSpec.underline)) },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        Icons.Default.FormatUnderlined,
                        contentDescription = "Underline",
                        tint = if (currentSpec.underline) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                    )
                }
                Spacer(Modifier.width(8.dp))
                IconButton(
                    onClick = { onCommitSpec(currentSpec.copy(align = "left")) },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.FormatAlignLeft,
                        contentDescription = "Align Left",
                        tint = if (currentSpec.align == "left") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                    )
                }
                IconButton(
                    onClick = { onCommitSpec(currentSpec.copy(align = "center")) },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        Icons.Default.FormatAlignCenter,
                        contentDescription = "Align Center",
                        tint = if (currentSpec.align == "center") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                    )
                }
                IconButton(
                    onClick = { onCommitSpec(currentSpec.copy(align = "right")) },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.FormatAlignRight,
                        contentDescription = "Align Right",
                        tint = if (currentSpec.align == "right") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            HorizontalDivider()

            // Size Increase & Decrease (Text Size + Box Width / Height)
            StepperControlRow(
                label = "Text Size",
                valueLabel = "${currentSpec.fontSizePt.roundToInt()} pt",
                onDecrease = {
                    val next = (currentSpec.fontSizePt - 2f).coerceIn(8f, 64f)
                    onCommitSpec(currentSpec.copy(fontSizePt = next))
                },
                onIncrease = {
                    val next = (currentSpec.fontSizePt + 2f).coerceIn(8f, 64f)
                    onCommitSpec(currentSpec.copy(fontSizePt = next))
                },
                decreaseTag = "docx_textbox_font_dec",
                increaseTag = "docx_textbox_font_inc"
            )
            StepperControlRow(
                label = "Box Width",
                valueLabel = "${currentSpec.widthPt.roundToInt()} pt",
                onDecrease = {
                    val next = (currentSpec.widthPt - 18f).coerceIn(48f, 540f)
                    onCommitSpec(currentSpec.copy(widthPt = next))
                },
                onIncrease = {
                    val next = (currentSpec.widthPt + 18f).coerceIn(48f, 540f)
                    onCommitSpec(currentSpec.copy(widthPt = next))
                },
                decreaseTag = "docx_textbox_width_dec",
                increaseTag = "docx_textbox_width_inc"
            )
            StepperControlRow(
                label = "Box Height",
                valueLabel = "${currentSpec.heightPt.roundToInt()} pt",
                onDecrease = {
                    val next = (currentSpec.heightPt - 10f).coerceIn(24f, 620f)
                    onCommitSpec(currentSpec.copy(heightPt = next))
                },
                onIncrease = {
                    val next = (currentSpec.heightPt + 10f).coerceIn(24f, 620f)
                    onCommitSpec(currentSpec.copy(heightPt = next))
                },
                decreaseTag = "docx_textbox_height_dec",
                increaseTag = "docx_textbox_height_inc"
            )

            // Rotate Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Rotate: ${rotationDraft.roundToInt()}°",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconButton(
                        onClick = {
                            val next = (rotationDraft - 15f).coerceIn(-180f, 180f)
                            rotationDraft = next
                            onCommitSpec(currentSpec.copy(rotationDeg = next))
                        },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.AutoMirrored.Filled.RotateLeft, contentDescription = "Rotate -15 degrees")
                    }
                    OutlinedButton(
                        onClick = {
                            rotationDraft = 0f
                            onCommitSpec(currentSpec.copy(rotationDeg = 0f))
                        },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Text("0°")
                    }
                    IconButton(
                        onClick = {
                            val next = (rotationDraft + 15f).coerceIn(-180f, 180f)
                            rotationDraft = next
                            onCommitSpec(currentSpec.copy(rotationDeg = next))
                        },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.AutoMirrored.Filled.RotateRight, contentDescription = "Rotate +15 degrees")
                    }
                }
            }
            Slider(
                value = rotationDraft,
                onValueChange = { angle ->
                    rotationDraft = angle
                    onPreviewSpec(currentSpec.copy(rotationDeg = angle))
                },
                onValueChangeFinished = {
                    onCommitSpec(currentSpec.copy(rotationDeg = rotationDraft))
                },
                valueRange = -180f..180f,
                modifier = Modifier.fillMaxWidth().testTag("docx_textbox_rotate_slider")
            )

            // Position Nudge Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Position (X: ${currentSpec.xPt.roundToInt()}pt, Y: ${currentSpec.yPt.roundToInt()}pt)",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { onCommitSpec(currentSpec.copy(xPt = (currentSpec.xPt - 14f).coerceIn(-56f, 620f))) },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Move Left")
                    }
                    IconButton(
                        onClick = { onCommitSpec(currentSpec.copy(yPt = (currentSpec.yPt - 14f).coerceIn(-340f, 840f))) },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Move Up")
                    }
                    IconButton(
                        onClick = { onCommitSpec(currentSpec.copy(yPt = (currentSpec.yPt + 14f).coerceIn(-340f, 840f))) },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Move Down")
                    }
                    IconButton(
                        onClick = { onCommitSpec(currentSpec.copy(xPt = (currentSpec.xPt + 14f).coerceIn(-56f, 620f))) },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Move Right")
                    }
                }
            }

            // Shape Corner Style
            Text(
                text = "Shape Corners",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("rect" to "Sharp", "roundRect" to "Rounded", "ellipse" to "Pill").forEach { (key, label) ->
                    FilterChip(
                        selected = currentSpec.cornerStyle == key,
                        onClick = { onCommitSpec(currentSpec.copy(cornerStyle = key)) },
                        label = { Text(label) }
                    )
                }
            }

            // Text Color
            Text("Text Color", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            ColorSwatchRow(
                colors = textColors,
                selectedHex = currentSpec.textColorHex,
                allowNone = false,
                onSelect = { hex ->
                    if (hex != null) onCommitSpec(currentSpec.copy(textColorHex = hex))
                }
            )

            // Fill Color
            Text("Box Fill", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            ColorSwatchRow(
                colors = fillColors,
                selectedHex = currentSpec.fillColorHex,
                allowNone = true,
                onSelect = { hex ->
                    onCommitSpec(currentSpec.copy(fillColorHex = hex))
                }
            )

            // Border Color
            Text("Box Border", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            ColorSwatchRow(
                colors = borderColors,
                selectedHex = currentSpec.borderColorHex,
                allowNone = true,
                onSelect = { hex ->
                    onCommitSpec(currentSpec.copy(borderColorHex = hex))
                }
            )

            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun StepperControlRow(
    label: String,
    valueLabel: String,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit,
    decreaseTag: String,
    increaseTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "$label: $valueLabel",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = onDecrease,
                modifier = Modifier.minimumInteractiveComponentSize().testTag(decreaseTag)
            ) {
                Icon(Icons.Default.Remove, contentDescription = "Decrease $label", modifier = Modifier.size(18.dp))
            }
            OutlinedButton(
                onClick = onIncrease,
                modifier = Modifier.minimumInteractiveComponentSize().testTag(increaseTag)
            ) {
                Icon(Icons.Default.Add, contentDescription = "Increase $label", modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun ColorSwatchRow(
    colors: List<Pair<String?, String>>,
    selectedHex: String?,
    allowNone: Boolean,
    onSelect: (String?) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        colors.forEach { (hex, label) ->
            val swatchColor = if (hex == null) Color.White else parseHexColorOr(hex, Color.Gray)
            val selected = if (hex == null) selectedHex == null else selectedHex?.equals(hex, ignoreCase = true) == true
            val isLightBg = hex == null || hex.equals("#FFFFFF", true) || hex.equals("#FFF3E0", true) ||
                hex.equals("#F1F5F9", true) || hex.equals("#EFF6FF", true) || hex.equals("#ECFDF5", true) ||
                hex.equals("#FEF2F2", true) || hex.equals("#FEFCE8", true)
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(swatchColor)
                    .border(
                        width = if (selected) 3.dp else 1.dp,
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                        shape = CircleShape
                    )
                    .clickable { onSelect(hex) },
                contentAlignment = Alignment.Center
            ) {
                if (hex == null && allowNone) {
                    Icon(Icons.Default.Close, contentDescription = "$label (no color)", tint = Color(0xFF6B6560), modifier = Modifier.size(18.dp))
                } else if (selected) {
                    Icon(
                        Icons.Default.Check,
                        contentDescription = "$label selected",
                        tint = if (isLightBg) Color(0xFF1F1A17) else Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

private fun sheetFontFamily(fontFamilyName: String): FontFamily = when (fontFamilyName) {
    "Serif" -> FrauncesFontFamily
    "Classic" -> FontFamily.Serif
    "Mono" -> JetBrainsMonoFontFamily
    "Clean" -> FontFamily.SansSerif
    "Script" -> FontFamily.Cursive
    else -> PlusJakartaFontFamily
}

private fun parseHexColorOr(hex: String?, fallback: Color): Color {
    if (hex.isNullOrBlank()) return fallback
    return runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(fallback)
}
