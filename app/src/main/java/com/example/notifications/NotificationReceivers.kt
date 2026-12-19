package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.PreferencesRepository
import com.example.service.AppUpdaterInstaller
import com.example.service.UpdateCheckerService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class NotificationActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != DakhaleNotificationManager.ACTION_SNOOZE_UPDATE &&
            action != DakhaleNotificationManager.ACTION_DISMISS_UPDATE
        ) {
            return
        }
        val versionCode = intent.getIntExtra(DakhaleNotificationManager.EXTRA_VERSION_CODE, 0)
        val mandatory = intent.getBooleanExtra(DakhaleNotificationManager.EXTRA_IS_MANDATORY, false)
        if (versionCode <= 0) return

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val prefsRepo = PreferencesRepository(context.applicationContext)
                val tracking = prefsRepo.getNotificationTrackingState()
                when (action) {
                    DakhaleNotificationManager.ACTION_SNOOZE_UPDATE -> {
                        val snoozeUntil = NotificationPolicy.nextSnoozeTargetMs(
                            tracking = tracking,
                            versionCode = versionCode,
                            mandatory = mandatory
                        )
                        prefsRepo.snoozeUpdateNotification(
                            versionCode = versionCode,
                            snoozedUntilMs = snoozeUntil,
                            markSeen = true
                        )
                        DakhaleNotificationManager.cancelUpdateNotification(context.applicationContext)
                    }
                    DakhaleNotificationManager.ACTION_DISMISS_UPDATE -> {
                        prefsRepo.snoozeUpdateNotification(
                            versionCode = versionCode,
                            snoozedUntilMs = 0L,
                            markSeen = true
                        )
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}

class AppUpdatedReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_MY_PACKAGE_REPLACED && action != Intent.ACTION_BOOT_COMPLETED) {
            return
        }
        val appContext = context.applicationContext
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                DakhaleNotificationManager.ensureChannels(appContext)
                val prefsRepo = PreferencesRepository(appContext)
                val settings = prefsRepo.settingsFlow.first()

                if (action == Intent.ACTION_MY_PACKAGE_REPLACED) {
                    val installed = AppUpdaterInstaller.getInstalledVersion(appContext)
                    DakhaleNotificationManager.cancelUpdateNotification(appContext)
                    prefsRepo.clearUpdateCacheAndPending()
                    prefsRepo.clearUpdateNotificationTracking()
                    UpdateCheckerService.cleanupOldUpdates(
                        context = appContext,
                        keepFilePath = null,
                        maxAgeDays = 0L
                    )
                    val tracking = prefsRepo.getNotificationTrackingState()
                    if (settings.notificationsEnabled &&
                        settings.notificationsWhatsNewEnabled &&
                        tracking.lastWhatsNewNotifiedVersionCode != installed.versionCode
                    ) {
                        val posted = DakhaleNotificationManager.postWhatsNewNotification(
                            context = appContext,
                            versionName = installed.versionName
                        )
                        if (posted) {
                            prefsRepo.recordWhatsNewNotifiedVersionCode(installed.versionCode)
                        }
                    }
                }

                NotificationScheduler.syncSchedules(appContext, settings)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
