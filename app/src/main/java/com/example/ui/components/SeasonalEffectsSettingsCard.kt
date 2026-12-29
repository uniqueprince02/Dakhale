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
import com.example.effects.EffectPowerProfile
import com.example.effects.SeasonId
import com.example.model.AppSettings
import com.example.model.HomeEffectMode
import com.example.model.HomeEffectQuality
import com.example.model.SeasonActivityPace
import com.example.model.SeasonScheduleMode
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
    onSetDebugDateOverride: (String?) -> Unit,
    onSelectSeason: (String?) -> Unit = { themeId ->
        if (themeId.isNullOrBlank()) onSetMode(HomeEffectMode.AUTO) else onPinTheme(themeId)
    },
    onSetSeasonScheduleMode: (SeasonScheduleMode) -> Unit = {},
    onSetSeasonActivityPace: (SeasonActivityPace) -> Unit = {}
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
            text = "Four-season worlds and festival themes for the Home card.",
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
                        HomeEffectMode.PINNED -> "Pinned"
                    },
                    selected = settings.homeEffectMode == mode,
                    isDark = isDark,
                    reduceMotion = a11y.reduceMotion,
                    reduceTransparency = a11y.reduceTransparency,
                    modifier = Modifier.testTag(modeTags.getValue(mode)),
                    onClick = {
                        if (mode == HomeEffectMode.PINNED && settings.homePinnedThemeId.isBlank()) {
                            onPinTheme(SeasonId.WINTER.themeId)
                        } else {
                            onSetMode(mode)
                        }
                    }
                )
            }
        }

        val isPinnedSeason = settings.homeEffectMode == HomeEffectMode.PINNED &&
            SeasonId.fromThemeId(settings.homePinnedThemeId) != null

        if (settings.homeEffectMode == HomeEffectMode.PINNED && !isPinnedSeason) {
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
                            text = "Pinned theme",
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

        if (settings.homeEffectMode != HomeEffectMode.OFF) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Season",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SeasonId.entries.forEach { season ->
                        val isSelected = settings.homeEffectMode == HomeEffectMode.PINNED &&
                            settings.homePinnedThemeId == season.themeId
                        GlassChip(
                            label = season.displayName,
                            selected = isSelected,
                            isDark = isDark,
                            reduceMotion = a11y.reduceMotion,
                            reduceTransparency = a11y.reduceTransparency,
                            modifier = Modifier.testTag("settings_season_select_${season.name.lowercase(Locale.ROOT)}"),
                            onClick = { onSelectSeason(season.themeId) }
                        )
                    }
                }

                if (settings.homeEffectMode == HomeEffectMode.AUTO) {
                    Text(
                        text = "Auto schedule",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SeasonScheduleMode.entries.forEach { schedule ->
                            GlassChip(
                                label = schedule.label,
                                selected = settings.homeSeasonScheduleMode == schedule,
                                isDark = isDark,
                                reduceMotion = a11y.reduceMotion,
                                reduceTransparency = a11y.reduceTransparency,
                                modifier = Modifier.testTag("settings_season_schedule_${schedule.name.lowercase(Locale.ROOT)}"),
                                onClick = { onSetSeasonScheduleMode(schedule) }
                            )
                        }
                    }
                }

                Text(
                    text = "Activity duration",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SeasonActivityPace.entries.forEach { pace ->
                        GlassChip(
                            label = pace.label,
                            selected = settings.homeSeasonActivityPace == pace,
                            isDark = isDark,
                            reduceMotion = a11y.reduceMotion,
                            reduceTransparency = a11y.reduceTransparency,
                            modifier = Modifier.testTag("settings_season_pace_${pace.name.lowercase(Locale.ROOT)}"),
                            onClick = { onSetSeasonActivityPace(pace) }
                        )
                    }
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

        if (settings.homeEffectMode == HomeEffectMode.AUTO) {
            EffectToggleRow(
                title = "Seasons",
                subtitle = "Winter, Summer, Monsoon, and Autumn full-card worlds",
                checked = settings.homeEffectSeasonsEnabled,
                enabled = true,
                testTag = "settings_effects_seasons_switch",
                onCheckedChange = onSetSeasonsEnabled
            )
            EffectToggleRow(
                title = "National days",
                subtitle = "Republic Day, Independence Day & more",
                checked = settings.homeEffectNationalDaysEnabled,
                enabled = true,
                testTag = "settings_effects_national_switch",
                onCheckedChange = onSetNationalDaysEnabled
            )
            EffectToggleRow(
                title = "Festivals",
                subtitle = "Sankranti, Holi, Ugadi, Eid, Onam, Dasara, Diwali, Christmas",
                checked = settings.homeEffectFestivalsEnabled,
                enabled = true,
                testTag = "settings_effects_festivals_switch",
                onCheckedChange = onSetFestivalsEnabled
            )
            EffectToggleRow(
                title = "More festivals",
                subtitle = "Shivaratri, Ram Navami, Raksha Bandhan, Janmashtami, Ganesh",
                checked = settings.homeEffectMoreFestivalsEnabled,
                enabled = settings.homeEffectFestivalsEnabled,
                testTag = "settings_effects_more_festivals_switch",
                onCheckedChange = onSetMoreFestivalsEnabled
            )
        }
        if (settings.homeEffectMode != HomeEffectMode.OFF) {
            EffectToggleRow(
                title = "Greeting text",
                subtitle = "Show greeting chip during festivals and national days",
                checked = settings.homeEffectGreetingEnabled,
                enabled = true,
                testTag = "settings_effects_greeting_switch",
                onCheckedChange = onSetGreetingEnabled
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        }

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
            var showDebugDates by remember { mutableStateOf(debugOverrideDateIso != null) }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { showDebugDates = !showDebugDates }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Debug date override",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = accent
                )
                Text(
                    text = if (showDebugDates) "Hide" else "Show",
                    style = MaterialTheme.typography.labelLarge,
                    color = accent
                )
            }
            if (showDebugDates) {
                DebugDateOverrideBlock(
                    overrideIso = debugOverrideDateIso,
                    isDark = isDark,
                    a11y = a11y,
                    accent = accent,
                    onSetDate = onSetDebugDateOverride
                )
            }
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
    val powerProfile = remember {
        EffectPowerProfile(
            isThermallyThrottled = false,
            isPowerSave = false,
            effectiveLightMode = true
        )
    }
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
    val isDarkLuxeTheme = theme.id == "new_year"
    val effectiveRowDark = isDark || isDarkLuxeTheme
    val rowBgColor = if (isDarkLuxeTheme) Color(0xFF0A0912) else MaterialTheme.colorScheme.surface
    val titleColor = if (isDarkLuxeTheme) Color(0xFFFFE082) else MaterialTheme.colorScheme.onSurface
    val subtitleColor = if (isDarkLuxeTheme) Color(0xFFD6CFF2) else MaterialTheme.colorScheme.onSurfaceVariant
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
            .background(rowBgColor)
    ) {
        SeasonalEffectBackdropLayer(
            theme = theme,
            isDark = effectiveRowDark,
            reduceTransparency = true,
            isLightMode = true,
            modifier = Modifier.matchParentSize()
        )
        SeasonalEffectForegroundCanvas(
            theme = theme,
            isDark = effectiveRowDark,
            isVisible = true,
            reduceMotion = true,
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
                        color = titleColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val subtitle = if (greeting.isNotBlank()) "$categoryLabel · $greeting" else categoryLabel
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = subtitleColor,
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
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = if (isDarkLuxeTheme) {
                            Color(0xFF171324).copy(alpha = 0.88f)
                        } else {
                            MaterialTheme.colorScheme.surface.copy(alpha = if (isDark) 0.78f else 0.90f)
                        },
                        contentColor = if (isDarkLuxeTheme) Color(0xFFFFE082) else MaterialTheme.colorScheme.primary
                    ),
                    border = BorderStroke(
                        1.dp,
                        if (isDarkLuxeTheme) Color(0xFFFFD54F).copy(alpha = 0.55f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)
                    ),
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
                        containerColor = when {
                            isPinned -> MaterialTheme.colorScheme.secondary
                            isDarkLuxeTheme -> Color(0xFFFFC947)
                            else -> accent
                        },
                        contentColor = when {
                            isPinned -> MaterialTheme.colorScheme.onSecondary
                            isDarkLuxeTheme -> Color(0xFF120F06)
                            else -> MaterialTheme.colorScheme.onPrimary
                        }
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
                "Summer" to "2026-05-10",
                "Monsoon" to "2026-07-20",
                "Autumn" to "2026-10-10",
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
