package com.example.notifications

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.data.PreferencesRepository
import com.example.effects.FestivalCalendarRepository
import kotlinx.coroutines.flow.first
import java.time.LocalDate

/**
 * Checks the bundled 2026-2035 festival calendar locally and sends a localized
 * wish notification once on each festival's exact date.
 */
class FestivalWishWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val prefsRepo = PreferencesRepository(applicationContext)
        val settings = prefsRepo.settingsFlow.first()
        if (!settings.notificationsEnabled) return Result.success()

        val today = LocalDate.now()
        val todayIso = today.toString()
        val repo = FestivalCalendarRepository.fromAssets(applicationContext)
        val activeToday = repo.activeEntriesOn(today)
        if (activeToday.isEmpty()) return Result.success()

        val tracking = prefsRepo.getNotificationTrackingState()
        val festival = NotificationPolicy.selectFestivalWishForToday(
            settings = settings,
            entries = activeToday,
            todayIso = todayIso,
            sentFestivalKeys = tracking.sentFestivalIds,
            isAppInForeground = NotificationScheduler.isAppInForeground
        ) ?: return Result.success()

        val lang = NotificationContentCatalog.resolveDeviceLanguageCode(applicationContext)
        val localizedName = NotificationPolicy.localizeFestivalName(festival, lang)
        val posted = DakhaleNotificationManager.postFestivalWishNotification(
            context = applicationContext,
            festivalName = localizedName
        )
        if (posted) {
            prefsRepo.recordFestivalWishSent(NotificationPolicy.festivalKey(festival))
        }
        return Result.success()
    }
}
