package com.example.notifications

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.data.PreferencesRepository
import kotlinx.coroutines.flow.first

class FeatureTipWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val prefsRepo = PreferencesRepository(applicationContext)
        val settings = prefsRepo.settingsFlow.first()
        if (!settings.notificationsEnabled || !settings.notificationsFeatureTipsEnabled) {
            return Result.success()
        }

        val tracking = prefsRepo.getNotificationTrackingState()
        val tips = NotificationContentCatalog.loadFeatureTips(applicationContext)
        val nowMs = System.currentTimeMillis()
        val selected = NotificationPolicy.selectEligibleTip(
            settings = settings,
            tracking = tracking,
            availableTips = tips,
            isAppInForeground = NotificationScheduler.isAppInForeground,
            nowMs = nowMs
        ) ?: return Result.success()

        val posted = DakhaleNotificationManager.postFeatureTipNotification(applicationContext, selected)
        if (posted) {
            prefsRepo.recordTipShown(selected.id, nowMs)
        }
        return Result.success()
    }
}
