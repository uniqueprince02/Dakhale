package com.example.notifications

import com.example.data.PreferencesRepository
import com.example.model.AppSettings
import java.util.Calendar
import java.util.Locale

enum class NotificationDeepLink(val id: String) {
    HOME("home"),
    SETTINGS_UPDATES("settings_updates"),
    SETTINGS_NOTIFICATIONS("settings_notifications"),
    SCANNER("scanner"),
    SCREENSHOT_EDITOR("screenshot_editor"),
    UNLOCK_PDF("unlock_pdf"),
    MERGE_PDF("merge_pdf"),
    PAGE_COMPOSER("page_composer"),
    WHATS_NEW("whats_new"),
    RESUME_BUILDER("resume_builder"),
    PPT_CREATOR("ppt_creator"),
    MICRO_NOTES("micro_notes"),
    SHARE_APP("share_app"),
    RATE_GITHUB("rate_github"),
    FEEDBACK("feedback");

    companion object {
        fun fromSafeId(raw: String?): NotificationDeepLink? {
            if (raw.isNullOrBlank()) return null
            return entries.firstOrNull { it.id == raw }
        }
    }
}

sealed interface UpdateNotificationDecision {
    data object DoNotNotify : UpdateNotificationDecision
    data class Notify(
        val reminderCount: Int,
        val isFreshVersion: Boolean,
        val isMandatory: Boolean
    ) : UpdateNotificationDecision
}

data class FeatureTipRecord(
    val id: String,
    val textEn: String,
    val textKn: String,
    val textHi: String,
    val deepLink: NotificationDeepLink,
    val featureKey: String
) {
    fun localizedText(languageCode: String): String = when (languageCode.lowercase(Locale.ROOT)) {
        "kn" -> textKn.ifBlank { textEn }
        "hi" -> textHi.ifBlank { textEn }
        else -> textEn
    }
}

object NotificationPolicy {

    const val ONE_DAY_MS: Long = 24L * 60L * 60L * 1000L
    const val THREE_DAYS_MS: Long = 3L * ONE_DAY_MS
    const val SEVEN_DAYS_MS: Long = 7L * ONE_DAY_MS
    const val FOURTEEN_DAYS_MS: Long = 14L * ONE_DAY_MS
    const val MAX_NON_MANDATORY_REMINDERS: Int = 2
    const val TIP_WINDOW_START_MINUTE: Int = 11 * 60 // 11:00
    const val TIP_WINDOW_END_MINUTE: Int = 20 * 60   // 20:00

    fun currentMinuteOfDay(nowMs: Long = System.currentTimeMillis()): Int {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMs }
        return cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
    }

    fun isInQuietHours(
        minuteOfDay: Int,
        startMinute: Int,
        endMinute: Int
    ): Boolean {
        val m = minuteOfDay.mod(24 * 60)
        val s = startMinute.mod(24 * 60)
        val e = endMinute.mod(24 * 60)
        if (s == e) return false
        return if (s < e) {
            m in s until e
        } else {
            m >= s || m < e
        }
    }

    fun formatMinuteOfDay(minuteOfDay: Int): String {
        val safe = minuteOfDay.mod(24 * 60)
        val h = safe / 60
        val m = safe % 60
        return String.format(Locale.US, "%02d:%02d", h, m)
    }

    fun evaluateUpdateNotification(
        settings: AppSettings,
        tracking: PreferencesRepository.NotificationTrackingState,
        installedVersionCode: Int,
        remoteVersionCode: Int,
        mandatory: Boolean,
        isAppInForeground: Boolean,
        nowMs: Long = System.currentTimeMillis(),
        minuteOfDay: Int = currentMinuteOfDay(nowMs)
    ): UpdateNotificationDecision {
        if (!settings.notificationsEnabled || !settings.notificationsNewVersionEnabled) {
            return UpdateNotificationDecision.DoNotNotify
        }
        if (remoteVersionCode <= 0 || remoteVersionCode <= installedVersionCode) {
            return UpdateNotificationDecision.DoNotNotify
        }
        if (isAppInForeground) {
            return UpdateNotificationDecision.DoNotNotify
        }
        val inQuietHours = isInQuietHours(minuteOfDay, settings.quietHoursStartMinute, settings.quietHoursEndMinute)
        if (inQuietHours) {
            return UpdateNotificationDecision.DoNotNotify
        }

        // Fresh version always gets its first notification immediately (outside quiet hours)
        if (tracking.lastNotifiedVersionCode != remoteVersionCode) {
            return UpdateNotificationDecision.Notify(
                reminderCount = 0,
                isFreshVersion = true,
                isMandatory = mandatory
            )
        }

        if (tracking.updateSnoozedUntilMs > nowMs) {
            return UpdateNotificationDecision.DoNotNotify
        }

        if (mandatory) {
            val elapsedSinceLast = nowMs - tracking.lastUpdateNotifiedMs
            return if (tracking.lastUpdateNotifiedMs <= 0L || elapsedSinceLast >= ONE_DAY_MS) {
                UpdateNotificationDecision.Notify(
                    reminderCount = tracking.updateReminderCount + 1,
                    isFreshVersion = false,
                    isMandatory = true
                )
            } else {
                UpdateNotificationDecision.DoNotNotify
            }
        }

        val firstMs = if (tracking.firstUpdateNotifiedMs > 0L) {
            tracking.firstUpdateNotifiedMs
        } else {
            tracking.lastUpdateNotifiedMs
        }
        if (firstMs <= 0L) {
            return UpdateNotificationDecision.Notify(
                reminderCount = 0,
                isFreshVersion = true,
                isMandatory = false
            )
        }

        val elapsedSinceFirst = nowMs - firstMs
        return when {
            tracking.updateReminderCount == 0 && elapsedSinceFirst >= THREE_DAYS_MS -> {
                UpdateNotificationDecision.Notify(
                    reminderCount = 1,
                    isFreshVersion = false,
                    isMandatory = false
                )
            }
            tracking.updateReminderCount == 1 && elapsedSinceFirst >= SEVEN_DAYS_MS -> {
                UpdateNotificationDecision.Notify(
                    reminderCount = 2,
                    isFreshVersion = false,
                    isMandatory = false
                )
            }
            else -> UpdateNotificationDecision.DoNotNotify
        }
    }

    fun nextSnoozeTargetMs(
        tracking: PreferencesRepository.NotificationTrackingState,
        versionCode: Int,
        mandatory: Boolean,
        nowMs: Long = System.currentTimeMillis()
    ): Long {
        if (mandatory) return nowMs + ONE_DAY_MS
        val firstMs = if (tracking.lastNotifiedVersionCode == versionCode && tracking.firstUpdateNotifiedMs > 0L) {
            tracking.firstUpdateNotifiedMs
        } else {
            nowMs
        }
        return when (tracking.updateReminderCount) {
            0 -> maxOf(nowMs + ONE_DAY_MS, firstMs + THREE_DAYS_MS)
            1 -> maxOf(nowMs + ONE_DAY_MS, firstMs + SEVEN_DAYS_MS)
            else -> Long.MAX_VALUE
        }
    }

    fun selectEligibleTip(
        settings: AppSettings,
        tracking: PreferencesRepository.NotificationTrackingState,
        availableTips: List<FeatureTipRecord>,
        isAppInForeground: Boolean,
        nowMs: Long = System.currentTimeMillis(),
        minuteOfDay: Int = currentMinuteOfDay(nowMs)
    ): FeatureTipRecord? {
        if (!settings.notificationsEnabled || !settings.notificationsFeatureTipsEnabled) return null
        if (isAppInForeground) return null
        if (isInQuietHours(minuteOfDay, settings.quietHoursStartMinute, settings.quietHoursEndMinute)) return null
        if (minuteOfDay < TIP_WINDOW_START_MINUTE || minuteOfDay > TIP_WINDOW_END_MINUTE) return null

        if (tracking.lastTipShownMs > 0L && (nowMs - tracking.lastTipShownMs) < FOURTEEN_DAYS_MS) {
            return null
        }
        if (tracking.lastUpdateNotifiedMs > 0L && (nowMs - tracking.lastUpdateNotifiedMs) < THREE_DAYS_MS) {
            return null
        }

        return availableTips.firstOrNull { tip ->
            tip.id !in tracking.shownTipIds && tip.featureKey !in tracking.usedFeatureKeys
        }
    }

    const val FESTIVAL_WINDOW_START_MINUTE: Int = 7 * 60 // 07:00
    const val FESTIVAL_WINDOW_END_MINUTE: Int = 21 * 60  // 21:00

    fun festivalKey(entry: com.example.effects.FestivalCalendarEntry): String =
        "${entry.id}_${entry.festivalDate}"

    fun localizeFestivalName(
        entry: com.example.effects.FestivalCalendarEntry,
        languageCode: String
    ): String = when (languageCode.lowercase(Locale.ROOT)) {
        "kn" -> entry.name_kn.ifBlank { entry.name }
        "hi" -> entry.name_hi.ifBlank { entry.name }
        else -> entry.name
    }

    /**
     * Selects a festival to wish today. Only fires on the exact festivalDate, skips quiet hours
     * and already-wished entries, and respects master notification toggle.
     */
    fun selectFestivalWishForToday(
        settings: AppSettings,
        entries: List<com.example.effects.FestivalCalendarEntry>,
        todayIso: String,
        sentFestivalKeys: Set<String>,
        isAppInForeground: Boolean,
        minuteOfDay: Int = currentMinuteOfDay()
    ): com.example.effects.FestivalCalendarEntry? {
        if (!settings.notificationsEnabled) return null
        if (isAppInForeground) return null
        if (isInQuietHours(minuteOfDay, settings.quietHoursStartMinute, settings.quietHoursEndMinute)) return null
        if (minuteOfDay < FESTIVAL_WINDOW_START_MINUTE || minuteOfDay > FESTIVAL_WINDOW_END_MINUTE) return null
        return entries
            .filter { it.festivalDate == todayIso && festivalKey(it) !in sentFestivalKeys }
            .maxByOrNull { it.priority }
    }

    fun shouldPostIncompleteTaskReminder(
        settings: AppSettings,
        documentName: String?,
        isAppInForeground: Boolean,
        minuteOfDay: Int = currentMinuteOfDay()
    ): Boolean {
        if (!settings.notificationsEnabled) return false
        if (documentName.isNullOrBlank()) return false
        if (isAppInForeground) return false
        if (isInQuietHours(minuteOfDay, settings.quietHoursStartMinute, settings.quietHoursEndMinute)) return false
        return true
    }

    fun parseReleaseBullets(rawNotes: String, maxBullets: Int = 4): List<String> {
        return com.example.service.ReleaseChangelogCatalog
            .parseReleaseNotesToBullets(rawNotes)
            .take(maxBullets.coerceAtLeast(0))
    }
}
