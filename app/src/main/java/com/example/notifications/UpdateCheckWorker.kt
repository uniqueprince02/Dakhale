package com.example.notifications

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.data.PreferencesRepository
import com.example.service.AppUpdaterInstaller
import com.example.service.UpdateCheckResult
import com.example.service.UpdateCheckerService
import com.example.service.UpdateStateReducer
import com.example.util.SupportConstants
import kotlinx.coroutines.flow.first

class UpdateCheckWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val prefsRepo = PreferencesRepository(applicationContext)
        val settings = prefsRepo.settingsFlow.first()

        if (!settings.notificationsEnabled ||
            !settings.notificationsNewVersionEnabled ||
            !settings.backgroundUpdateCheckEnabled
        ) {
            DakhaleNotificationManager.cancelUpdateNotification(applicationContext)
            return Result.success()
        }

        if (settings.backgroundUpdateWifiOnly && UpdateCheckerService.isMeteredConnection(applicationContext)) {
            return Result.success()
        }

        if (!UpdateCheckerService.isOnline(applicationContext)) {
            return Result.success()
        }

        val installed = AppUpdaterInstaller.getInstalledVersion(applicationContext)
        val (cachedEtag, cachedJson) = prefsRepo.getCachedUpdateHttpMeta()
        val checkResult = UpdateCheckerService.checkForUpdateWithCaching(
            context = applicationContext,
            repoInput = SupportConstants.UPDATE_REPO,
            currentVersionName = installed.versionName,
            currentVersionCode = installed.versionCode,
            cachedEtag = cachedEtag,
            cachedReleaseJson = cachedJson
        )

        val nowMs = System.currentTimeMillis()
        when (checkResult) {
            is UpdateCheckResult.Available -> {
                val remoteCode = checkResult.versionCode ?: return Result.success()
                if (!UpdateCheckerService.isRemoteVersionHigher(remoteCode, installed.versionCode)) {
                    prefsRepo.saveCachedAvailableUpdate(null)
                    prefsRepo.clearUpdateNotificationTracking()
                    DakhaleNotificationManager.cancelUpdateNotification(applicationContext)
                    return Result.success()
                }
                prefsRepo.saveCachedUpdateHttpMeta(checkResult.etag, checkResult.rawReleaseJson)
                prefsRepo.saveCachedAvailableUpdate(
                    UpdateStateReducer.fromCheckAvailable(checkResult, nowMs)
                )
                prefsRepo.updateSettings { it.copy(lastUpdateCheckMs = nowMs) }

                val tracking = prefsRepo.getNotificationTrackingState()
                val decision = NotificationPolicy.evaluateUpdateNotification(
                    settings = settings,
                    tracking = tracking,
                    installedVersionCode = installed.versionCode,
                    remoteVersionCode = remoteCode,
                    mandatory = checkResult.mandatory,
                    isAppInForeground = NotificationScheduler.isAppInForeground,
                    nowMs = nowMs
                )
                if (decision is UpdateNotificationDecision.Notify) {
                    val posted = DakhaleNotificationManager.postUpdateNotification(
                        context = applicationContext,
                        versionName = checkResult.latestVersion,
                        versionCode = remoteCode,
                        releaseNotes = checkResult.releaseNotes,
                        apkSizeBytes = checkResult.apkSizeBytes,
                        mandatory = decision.isMandatory
                    )
                    if (posted) {
                        prefsRepo.recordUpdateNotificationPosted(
                            versionCode = remoteCode,
                            reminderCount = decision.reminderCount,
                            isFreshVersion = decision.isFreshVersion,
                            nowMs = nowMs
                        )
                    }
                }
            }
            is UpdateCheckResult.NotAvailable -> {
                prefsRepo.saveCachedUpdateHttpMeta(checkResult.etag, checkResult.rawReleaseJson)
                prefsRepo.saveCachedAvailableUpdate(null)
                prefsRepo.savePendingUpdateDownload(null)
                prefsRepo.clearUpdateNotificationTracking()
                prefsRepo.updateSettings { it.copy(lastUpdateCheckMs = nowMs) }
                UpdateCheckerService.cleanupOldUpdates(
                    context = applicationContext,
                    keepFilePath = null,
                    maxAgeDays = 0L
                )
                DakhaleNotificationManager.cancelUpdateNotification(applicationContext)
            }
            is UpdateCheckResult.Error -> {
                // Offline, rate-limited, or temporary server errors remain silent.
                return Result.success()
            }
        }
        return Result.success()
    }
}
