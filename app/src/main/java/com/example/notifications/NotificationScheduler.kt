package com.example.notifications

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.example.model.AppSettings
import java.util.concurrent.TimeUnit
import kotlin.random.Random

object NotificationScheduler {

    const val WORK_NAME_UPDATE_CHECK = "dakhale_bg_update_check"
    const val WORK_NAME_FEATURE_TIP = "dakhale_local_feature_tip"
    const val WORK_NAME_FESTIVAL_WISH = "dakhale_festival_wish"
    const val WORK_NAME_INCOMPLETE_TASK = "dakhale_incomplete_task"

    @Volatile
    var isAppInForeground: Boolean = false

    fun syncSchedules(
        context: Context,
        settings: AppSettings,
        replaceExisting: Boolean = true
    ) {
        val wm = runCatching { WorkManager.getInstance(context) }.getOrNull() ?: return
        val policy = if (replaceExisting) {
            ExistingPeriodicWorkPolicy.UPDATE
        } else {
            ExistingPeriodicWorkPolicy.KEEP
        }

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
                policy,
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
                policy,
                req
            )
        } else {
            wm.cancelUniqueWork(WORK_NAME_FEATURE_TIP)
        }

        if (settings.notificationsEnabled) {
            val constraints = Constraints.Builder()
                .setRequiresBatteryNotLow(true)
                .build()
            val req = PeriodicWorkRequestBuilder<FestivalWishWorker>(
                repeatInterval = 12L,
                repeatIntervalTimeUnit = TimeUnit.HOURS
            )
                .setConstraints(constraints)
                .setInitialDelay(15L, TimeUnit.MINUTES)
                .build()
            wm.enqueueUniquePeriodicWork(
                WORK_NAME_FESTIVAL_WISH,
                policy,
                req
            )
        } else {
            wm.cancelUniqueWork(WORK_NAME_FESTIVAL_WISH)
        }
    }

    fun scheduleIncompleteTaskReminder(
        context: Context,
        documentName: String,
        settings: AppSettings,
        delayMinutes: Long = 30L
    ) {
        if (!settings.notificationsEnabled || documentName.isBlank()) return
        val wm = runCatching { WorkManager.getInstance(context) }.getOrNull() ?: return
        val req = OneTimeWorkRequestBuilder<IncompleteTaskReminderWorker>()
            .setInitialDelay(delayMinutes.coerceAtLeast(1L), TimeUnit.MINUTES)
            .setInputData(workDataOf(IncompleteTaskReminderWorker.KEY_DOCUMENT_NAME to documentName))
            .build()
        wm.enqueueUniqueWork(
            WORK_NAME_INCOMPLETE_TASK,
            ExistingWorkPolicy.REPLACE,
            req
        )
    }

    fun cancelIncompleteTaskReminder(context: Context) {
        val wm = runCatching { WorkManager.getInstance(context) }.getOrNull() ?: return
        wm.cancelUniqueWork(WORK_NAME_INCOMPLETE_TASK)
        DakhaleNotificationManager.cancelIncompleteTaskNotification(context)
    }

    fun cancelAll(context: Context) {
        val wm = runCatching { WorkManager.getInstance(context) }.getOrNull() ?: return
        wm.cancelUniqueWork(WORK_NAME_UPDATE_CHECK)
        wm.cancelUniqueWork(WORK_NAME_FEATURE_TIP)
        wm.cancelUniqueWork(WORK_NAME_FESTIVAL_WISH)
        wm.cancelUniqueWork(WORK_NAME_INCOMPLETE_TASK)
    }
}
