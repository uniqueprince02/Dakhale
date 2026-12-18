package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.BuildConfig
import com.example.effects.SeasonalEffectBackdropLayer
import com.example.effects.SeasonalEffectForegroundCanvas
import com.example.effects.SeasonalTheme
import com.example.effects.SeasonalThemeCatalog
import com.example.effects.ThemeCategory
import com.example.effects.rememberEffectPowerProfile
import com.example.model.AppSettings
import com.example.model.HomeEffectMode
import com.example.model.HomeEffectQuality
import java.time.LocalDate
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun HomeCardEffectsSettingsCard(
    settings: AppSettings,
    isDark: Boolean,
    a11y: GlassAccessibilityPrefs,
    accent: Color,
    debugOverrideDateIso: String?,
    onSetMode: (HomeEffectMode) -> Unit,
    onSetSeasonsEnabled: (Boolean) -> Unit,
    onSetNationalDaysEnabled: (Boolean) -> Unit,
    onSetFestivalsEnabled: (Boolean) -> Unit,
    onSetMoreFestivalsEnabled: (Boolean) -> Unit,
    onSetGreetingEnabled: (Boolean) -> Unit,
    onSetQuality: (HomeEffectQuality) -> Unit,
    onPinTheme: (String) -> Unit,
    onPreviewThemeOnHome: (String) -> Unit,
    onSetDebugDateOverride: (String?) -> Unit
) {
    var showPreviewGallery by remember { mutableStateOf(false) }

    GlassCard(
        isDark = isDark,
        reduceTransparency = a11y.reduceTransparency,
        modifier = Modifier.testTag("settings_home_effects_card")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.AutoAwesome,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = "Home card effects",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        Text(
            text = "Ambient seasonal weather and Indian festival visuals inside the Home \"Open any document\" card. 100% on-device.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val modeTags = mapOf(
                HomeEffectMode.AUTO to "settings_effects_mode_auto",
                HomeEffectMode.OFF to "settings_effects_mode_off",
                HomeEffectMode.PINNED to "settings_effects_mode_pinned"
            )
            HomeEffectMode.entries.forEach { mode ->
                GlassChip(
                    label = when (mode) {
                        HomeEffectMode.AUTO -> "Auto"
                        HomeEffectMode.OFF -> "Off"
                        HomeEffectMode.PINNED -> "Always show theme"
                    },
                    selected = settings.homeEffectMode == mode,
                    isDark = isDark,
                    reduceMotion = a11y.reduceMotion,
                    reduceTransparency = a11y.reduceTransparency,
                    modifier = Modifier.testTag(modeTags.getValue(mode)),
                    onClick = {
                        if (mode == HomeEffectMode.PINNED && settings.homePinnedThemeId.isBlank()) {
                            onPinTheme(SeasonalThemeCatalog.allThemes.first().id)
                            showPreviewGallery = true
                        } else {
                            onSetMode(mode)
                        }
                    }
                )
            }
        }

        if (settings.homeEffectMode == HomeEffectMode.PINNED) {
            val chosen = SeasonalThemeCatalog.findById(settings.homePinnedThemeId)
            Surface(
                color = accent.copy(alpha = if (isDark) 0.14f else 0.08f),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, accent.copy(alpha = 0.25f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { showPreviewGallery = true }
                    .testTag("settings_effects_chosen_theme_row")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Chosen theme",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = chosen?.displayName ?: "Select a theme",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Text(
                        text = "Change",
                        style = MaterialTheme.typography.labelLarge,
                        color = accent,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

        EffectToggleRow(
            title = "Seasons",
            subtitle = "Spring blossoms, Summer sun, Monsoon rain, Autumn leaves, Winter frost",
            checked = settings.homeEffectSeasonsEnabled,
            enabled = settings.homeEffectMode == HomeEffectMode.AUTO,
            testTag = "settings_effects_seasons_switch",
            onCheckedChange = onSetSeasonsEnabled
        )
        EffectToggleRow(
            title = "National days",
            subtitle = "Republic Day, Independence Day, Gandhi Jayanti, Teachers' Day, Children's Day, Kannada Rajyotsava",
            checked = settings.homeEffectNationalDaysEnabled,
            enabled = settings.homeEffectMode == HomeEffectMode.AUTO,
            testTag = "settings_effects_national_switch",
            onCheckedChange = onSetNationalDaysEnabled
        )
        EffectToggleRow(
            title = "Festivals",
            subtitle = "Sankranti, Holi, Ugadi, Eid, Onam, Dasara, Diwali, Christmas & New Year",
            checked = settings.homeEffectFestivalsEnabled,
            enabled = settings.homeEffectMode == HomeEffectMode.AUTO,
            testTag = "settings_effects_festivals_switch",
            onCheckedChange = onSetFestivalsEnabled
        )
        EffectToggleRow(
            title = "More festivals",
            subtitle = "Maha Shivaratri, Ram Navami, Raksha Bandhan, Janmashtami & Ganesh Chaturthi (decorative symbols only)",
            checked = settings.homeEffectMoreFestivalsEnabled,
            enabled = settings.homeEffectMode == HomeEffectMode.AUTO && settings.homeEffectFestivalsEnabled,
            testTag = "settings_effects_more_festivals_switch",
            onCheckedChange = onSetMoreFestivalsEnabled
        )
        EffectToggleRow(
            title = "Greeting text",
            subtitle = "Show a compact greeting chip during active festivals and national days",
            checked = settings.homeEffectGreetingEnabled,
            enabled = settings.homeEffectMode != HomeEffectMode.OFF,
            testTag = "settings_effects_greeting_switch",
            onCheckedChange = onSetGreetingEnabled
        )

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Effects quality",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Auto reduces particles in Battery Saver or when the device gets warm.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val qTags = mapOf(
                    HomeEffectQuality.AUTO to "settings_effects_quality_auto",
                    HomeEffectQuality.LIGHT to "settings_effects_quality_light",
                    HomeEffectQuality.FULL to "settings_effects_quality_full"
                )
                HomeEffectQuality.entries.forEach { q ->
                    GlassChip(
                        label = q.label,
                        selected = settings.homeEffectQuality == q,
                        isDark = isDark,
                        reduceMotion = a11y.reduceMotion,
                        reduceTransparency = a11y.reduceTransparency,
                        modifier = Modifier.testTag(qTags.getValue(q)),
                        onClick = { onSetQuality(q) }
                    )
                }
            }
        }

        val btnShape = RoundedCornerShape(16.dp)
        Surface(
            color = if (isDark) Color.White.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.65f),
            shape = btnShape,
            border = BorderStroke(1.dp, accent.copy(alpha = 0.42f)),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(btnShape)
                .clickable { showPreviewGallery = true }
                .testTag("settings_effects_preview_themes_button")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Outlined.Visibility,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Preview themes",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = accent
                )
            }
        }

        if (BuildConfig.DEBUG) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            DebugDateOverrideBlock(
                overrideIso = debugOverrideDateIso,
                isDark = isDark,
                a11y = a11y,
                accent = accent,
                onSetDate = onSetDebugDateOverride
            )
        }
    }

    if (showPreviewGallery) {
        HomeThemePreviewGalleryDialog(
            pinnedThemeId = settings.homePinnedThemeId.takeIf { settings.homeEffectMode == HomeEffectMode.PINNED },
            isDark = isDark,
            a11y = a11y,
            accent = accent,
            onDismiss = { showPreviewGallery = false },
            onPreviewOnHome = { themeId ->
                showPreviewGallery = false
                onPreviewThemeOnHome(themeId)
            },
            onPinTheme = { themeId ->
                onPinTheme(themeId)
                showPreviewGallery = false
            }
        )
    }
}

@Composable
private fun EffectToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.48f)
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = if (enabled) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.50f)
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun HomeThemePreviewGalleryDialog(
    pinnedThemeId: String?,
    isDark: Boolean,
    a11y: GlassAccessibilityPrefs,
    accent: Color,
    onDismiss: () -> Unit,
    onPreviewOnHome: (String) -> Unit,
    onPinTheme: (String) -> Unit
) {
    val powerProfile = rememberEffectPowerProfile(HomeEffectQuality.FULL, a11y)
    val lang = remember { Locale.getDefault().language }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = RoundedCornerShape(26.dp),
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .heightIn(max = 680.dp)
                .testTag("theme_preview_gallery_dialog")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Home card themes",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Tap Preview (15s) to try on Home, or Choose theme to pin.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("theme_gallery_close_button")
                    ) {
                        Icon(Icons.Outlined.Close, contentDescription = "Close theme gallery")
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .testTag("theme_gallery_list"),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(SeasonalThemeCatalog.allThemes, key = { it.id }) { theme ->
                        ThemeGalleryPreviewRow(
                            theme = theme,
                            isPinned = pinnedThemeId == theme.id,
                            isDark = isDark,
                            a11y = a11y,
                            powerProfile = powerProfile,
                            accent = accent,
                            lang = lang,
                            onPreviewOnHome = { onPreviewOnHome(theme.id) },
                            onPinTheme = { onPinTheme(theme.id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ThemeGalleryPreviewRow(
    theme: SeasonalTheme,
    isPinned: Boolean,
    isDark: Boolean,
    a11y: GlassAccessibilityPrefs,
    powerProfile: com.example.effects.EffectPowerProfile,
    accent: Color,
    lang: String,
    onPreviewOnHome: () -> Unit,
    onPinTheme: () -> Unit
) {
    val shape = RoundedCornerShape(22.dp)
    val greeting = theme.greetingForLanguage(lang)
    val categoryLabel = when {
        theme.category == ThemeCategory.SEASON -> "Season"
        theme.category == ThemeCategory.NATIONAL -> "National Day"
        theme.moreFestivalsOnly -> "Festival (More)"
        else -> "Festival"
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface)
    ) {
        SeasonalEffectBackdropLayer(
            theme = theme,
            isDark = isDark,
            reduceTransparency = a11y.reduceTransparency,
            isLightMode = powerProfile.effectiveLightMode,
            modifier = Modifier.matchParentSize()
        )
        SeasonalEffectForegroundCanvas(
            theme = theme,
            isDark = isDark,
            isVisible = true,
            reduceMotion = a11y.reduceMotion,
            reduceTransparency = a11y.reduceTransparency,
            powerProfile = powerProfile,
            modifier = Modifier.matchParentSize()
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = theme.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val subtitle = if (greeting.isNotBlank()) "$categoryLabel · $greeting" else categoryLabel
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onPreviewOnHome,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("preview_theme_${theme.id}"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("Preview 15s", maxLines = 1)
                }
                Button(
                    onClick = onPinTheme,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isPinned) MaterialTheme.colorScheme.secondary else accent
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("choose_theme_${theme.id}"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(if (isPinned) "Chosen" else "Choose theme", maxLines = 1)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DebugDateOverrideBlock(
    overrideIso: String?,
    isDark: Boolean,
    a11y: GlassAccessibilityPrefs,
    accent: Color,
    onSetDate: (String?) -> Unit
) {
    var dateInput by remember(overrideIso) { mutableStateOf(overrideIso.orEmpty()) }
    var invalidError by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "Debug date override",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = accent
        )
        Text(
            text = "Active date: ${overrideIso ?: "System today (${LocalDate.now()})"}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        val presets = remember {
            listOf(
                "System" to null,
                "Winter" to "2026-12-10",
                "Sankranti" to "2026-01-14",
                "Republic" to "2026-01-26",
                "Spring" to "2026-02-20",
                "Holi" to "2026-03-04",
                "Ugadi" to "2026-03-19",
                "Summer" to "2026-05-10",
                "Monsoon" to "2026-07-20",
                "Independence" to "2026-08-15",
                "Onam" to "2026-09-01",
                "Dasara" to "2026-10-18",
                "Rajyotsava" to "2026-11-01",
                "Diwali" to "2026-11-08",
                "Christmas" to "2026-12-25"
            )
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            presets.forEach { (label, iso) ->
                GlassChip(
                    label = label,
                    selected = overrideIso == iso,
                    isDark = isDark,
                    reduceMotion = a11y.reduceMotion,
                    reduceTransparency = a11y.reduceTransparency,
                    onClick = {
                        invalidError = false
                        onSetDate(iso)
                    }
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = dateInput,
                onValueChange = {
                    dateInput = it
                    invalidError = false
                },
                label = { Text("YYYY-MM-DD") },
                isError = invalidError,
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("settings_debug_date_input")
            )
            TextButton(
                onClick = {
                    val trimmed = dateInput.trim()
                    if (trimmed.isEmpty()) {
                        invalidError = false
                        onSetDate(null)
                    } else {
                        val parsed = runCatching { LocalDate.parse(trimmed) }.getOrNull()
                        if (parsed != null) {
                            invalidError = false
                            onSetDate(parsed.toString())
                        } else {
                            invalidError = true
                        }
                    }
                },
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Text("Apply")
            }
        }
    }
}
