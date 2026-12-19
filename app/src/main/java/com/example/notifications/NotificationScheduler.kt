package com.example.notifications

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.example.model.AppSettings
import java.util.concurrent.TimeUnit
import kotlin.random.Random

object NotificationScheduler {

    const val WORK_NAME_UPDATE_CHECK = "dakhale_bg_update_check"
    const val WORK_NAME_FEATURE_TIP = "dakhale_local_feature_tip"

    @Volatile
    var isAppInForeground: Boolean = false

    fun syncSchedules(context: Context, settings: AppSettings) {
        val wm = runCatching { WorkManager.getInstance(context) }.getOrNull() ?: return

        val shouldScheduleUpdates = settings.notificationsEnabled &&
            settings.notificationsNewVersionEnabled &&
            settings.backgroundUpdateCheckEnabled

        if (shouldScheduleUpdates) {
            val intervalHours = maxOf(6L, settings.backgroundUpdateIntervalHours.toLong())
            val networkType = if (settings.backgroundUpdateWifiOnly) {
                NetworkType.UNMETERED
            } else {
                NetworkType.CONNECTED
            }
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(networkType)
                .setRequiresBatteryNotLow(true)
                .build()
            val jitterMinutes = Random.nextLong(5L, 35L)
            val req = PeriodicWorkRequestBuilder<UpdateCheckWorker>(
                repeatInterval = intervalHours,
                repeatIntervalTimeUnit = TimeUnit.HOURS
            )
                .setConstraints(constraints)
                .setInitialDelay(jitterMinutes, TimeUnit.MINUTES)
                .build()
            wm.enqueueUniquePeriodicWork(
                WORK_NAME_UPDATE_CHECK,
                ExistingPeriodicWorkPolicy.UPDATE,
                req
            )
        } else {
            wm.cancelUniqueWork(WORK_NAME_UPDATE_CHECK)
        }

        val shouldScheduleTips = settings.notificationsEnabled && settings.notificationsFeatureTipsEnabled
        if (shouldScheduleTips) {
            val constraints = Constraints.Builder()
                .setRequiresBatteryNotLow(true)
                .build()
            val initialDelayMinutes = Random.nextLong(30L, 180L)
            val req = PeriodicWorkRequestBuilder<FeatureTipWorker>(
                repeatInterval = 12L,
                repeatIntervalTimeUnit = TimeUnit.HOURS
            )
                .setConstraints(constraints)
                .setInitialDelay(initialDelayMinutes, TimeUnit.MINUTES)
                .build()
            wm.enqueueUniquePeriodicWork(
                WORK_NAME_FEATURE_TIP,
                ExistingPeriodicWorkPolicy.UPDATE,
                req
            )
        } else {
            wm.cancelUniqueWork(WORK_NAME_FEATURE_TIP)
        }
    }

    fun cancelAll(context: Context) {
        val wm = runCatching { WorkManager.getInstance(context) }.getOrNull() ?: return
        wm.cancelUniqueWork(WORK_NAME_UPDATE_CHECK)
        wm.cancelUniqueWork(WORK_NAME_FEATURE_TIP)
    }
}
