package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.model.AppSettings
import com.example.notifications.NotificationPolicy

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun NotificationsSettingsCard(
    settings: AppSettings,
    systemNotificationsAllowed: Boolean,
    showDeniedHelper: Boolean,
    isDark: Boolean,
    a11y: GlassAccessibilityPrefs,
    accent: Color,
    onMasterSwitchChanged: (Boolean) -> Unit,
    onNewVersionChanged: (Boolean) -> Unit,
    onWhatsNewChanged: (Boolean) -> Unit,
    onFeatureTipsChanged: (Boolean) -> Unit,
    onQuietHoursChanged: (startMinute: Int, endMinute: Int) -> Unit,
    onBackgroundCheckChanged: (Boolean) -> Unit,
    onBackgroundIntervalChanged: (Int) -> Unit,
    onBackgroundWifiOnlyChanged: (Boolean) -> Unit,
    onOpenSystemSettings: () -> Unit,
    onSendTestNotification: () -> Unit,
    onRunProtectSelfTest: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var editingQuietTime by remember { mutableStateOf<String?>(null) } // "start" or "end"
    val effectiveBlocked = showDeniedHelper || (settings.notificationsEnabled && !systemNotificationsAllowed)

    GlassCard(
        isDark = isDark,
        reduceTransparency = a11y.reduceTransparency,
        modifier = modifier.testTag("settings_notifications_card")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.Notifications,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = stringResource(R.string.notif_settings_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        // Master switch (never shows toggle toast)
        NotificationSwitchRow(
            title = stringResource(R.string.notif_settings_master),
            subtitle = stringResource(R.string.notif_settings_master_desc),
            checked = settings.notificationsEnabled,
            onCheckedChange = onMasterSwitchChanged,
            switchTestTag = "settings_notif_master_switch"
        )

        if (effectiveBlocked) {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = if (isDark) 0.45f else 0.72f),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_notif_blocked_banner")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.NotificationsOff,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.notif_settings_denied_helper),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = onOpenSystemSettings,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("settings_notif_open_system_button")
                    ) {
                        Text(
                            text = stringResource(R.string.notif_settings_open_system),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = settings.notificationsEnabled,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                NotificationSwitchRow(
                    title = stringResource(R.string.notif_settings_new_version),
                    subtitle = stringResource(R.string.notif_settings_new_version_desc),
                    checked = settings.notificationsNewVersionEnabled,
                    onCheckedChange = onNewVersionChanged,
                    switchTestTag = "settings_notif_new_version_switch"
                )

                NotificationSwitchRow(
                    title = stringResource(R.string.notif_settings_whats_new),
                    subtitle = stringResource(R.string.notif_settings_whats_new_desc),
                    checked = settings.notificationsWhatsNewEnabled,
                    onCheckedChange = onWhatsNewChanged,
                    switchTestTag = "settings_notif_whats_new_switch"
                )

                NotificationSwitchRow(
                    title = stringResource(R.string.notif_settings_feature_tips),
                    subtitle = stringResource(R.string.notif_settings_feature_tips_desc),
                    checked = settings.notificationsFeatureTipsEnabled,
                    onCheckedChange = onFeatureTipsChanged,
                    switchTestTag = "settings_notif_feature_tips_switch"
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                // Quiet hours
                val startLabel = NotificationPolicy.formatMinuteOfDay(settings.quietHoursStartMinute)
                val endLabel = NotificationPolicy.formatMinuteOfDay(settings.quietHoursEndMinute)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Schedule,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(18.dp)
                        )
                        Column {
                            Text(
                                text = stringResource(R.string.notif_settings_quiet_hours),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(R.string.notif_settings_quiet_hours_desc, startLabel, endLabel),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedButton(
                            onClick = { editingQuietTime = "start" },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("settings_notif_quiet_start_button")
                        ) {
                            Text("Start: $startLabel")
                        }
                        OutlinedButton(
                            onClick = { editingQuietTime = "end" },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("settings_notif_quiet_end_button")
                        ) {
                            Text("End: $endLabel")
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                // Background update check
                NotificationSwitchRow(
                    title = stringResource(R.string.notif_settings_bg_check),
                    subtitle = stringResource(R.string.notif_settings_bg_check_note),
                    checked = settings.backgroundUpdateCheckEnabled,
                    onCheckedChange = onBackgroundCheckChanged,
                    switchTestTag = "settings_notif_bg_check_switch"
                )

                AnimatedVisibility(
                    visible = settings.backgroundUpdateCheckEnabled,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val intervals = listOf(
                                12 to stringResource(R.string.notif_settings_interval_12h),
                                24 to stringResource(R.string.notif_settings_interval_daily),
                                168 to stringResource(R.string.notif_settings_interval_weekly)
                            )
                            intervals.forEach { (hours, label) ->
                                GlassChip(
                                    label = label,
                                    selected = settings.backgroundUpdateIntervalHours == hours,
                                    isDark = isDark,
                                    reduceMotion = a11y.reduceMotion,
                                    reduceTransparency = a11y.reduceTransparency,
                                    modifier = Modifier.testTag("settings_notif_interval_$hours"),
                                    onClick = { onBackgroundIntervalChanged(hours) }
                                )
                            }
                        }

                        NotificationSwitchRow(
                            title = stringResource(R.string.notif_settings_wifi_only),
                            subtitle = "Save mobile data during background checks.",
                            checked = settings.backgroundUpdateWifiOnly,
                            onCheckedChange = onBackgroundWifiOnlyChanged,
                            switchTestTag = "settings_notif_wifi_only_switch"
                        )
                    }
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

        // Open system channel settings
        GlassRow(
            title = stringResource(R.string.notif_settings_system_button),
            subtitle = "Manage sound, badges, and channels in Android",
            accessibilityLabel = "Open Android notification settings for Dakhale",
            isDark = isDark,
            reduceMotion = a11y.reduceMotion,
            reduceTransparency = a11y.reduceTransparency,
            onClick = onOpenSystemSettings,
            leadingContent = {
                Icon(
                    imageVector = Icons.Outlined.Settings,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(20.dp)
                )
            },
            trailingChevron = {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            modifier = Modifier.testTag("settings_notif_system_settings_row")
        )

        if (BuildConfig.DEBUG) {
            GlassRow(
                title = stringResource(R.string.notif_settings_send_test),
                subtitle = stringResource(R.string.notif_settings_send_test_desc),
                accessibilityLabel = "Send a test notification",
                isDark = isDark,
                reduceMotion = a11y.reduceMotion,
                reduceTransparency = a11y.reduceTransparency,
                onClick = onSendTestNotification,
                leadingContent = {
                    Icon(
                        imageVector = Icons.Outlined.BugReport,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(20.dp)
                    )
                },
                trailingChevron = {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                modifier = Modifier.testTag("settings_notif_send_test_row")
            )
            if (onRunProtectSelfTest != null) {
                GlassRow(
                    title = "Protect self-test",
                    subtitle = "Debug check: AES-256 protect & unlock (4–64 chars, Unicode, emoji)",
                    accessibilityLabel = "Run PDF Protect self-test",
                    isDark = isDark,
                    reduceMotion = a11y.reduceMotion,
                    reduceTransparency = a11y.reduceTransparency,
                    onClick = onRunProtectSelfTest,
                    leadingContent = {
                        Icon(
                            imageVector = Icons.Outlined.BugReport,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    trailingChevron = {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    modifier = Modifier.testTag("settings_debug_protect_self_test_row")
                )
            }
        }
    }

    val editingWhich = editingQuietTime
    if (editingWhich != null) {
        val initialMinutes = if (editingWhich == "start") {
            settings.quietHoursStartMinute
        } else {
            settings.quietHoursEndMinute
        }
        val pickerState = rememberTimePickerState(
            initialHour = initialMinutes / 60,
            initialMinute = initialMinutes % 60,
            is24Hour = true
        )
        AlertDialog(
            onDismissRequest = { editingQuietTime = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = {
                Text(if (editingWhich == "start") "Quiet hours start" else "Quiet hours end")
            },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    TimePicker(state = pickerState)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val picked = pickerState.hour * 60 + pickerState.minute
                        if (editingWhich == "start") {
                            onQuietHoursChanged(picked, settings.quietHoursEndMinute)
                        } else {
                            onQuietHoursChanged(settings.quietHoursStartMinute, picked)
                        }
                        editingQuietTime = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = accent)
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { editingQuietTime = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun NotificationSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    switchTestTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable { onCheckedChange(!checked) }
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
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.width(4.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(switchTestTag)
        )
    }
}
