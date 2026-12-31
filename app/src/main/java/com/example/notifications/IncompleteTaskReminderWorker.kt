package com.example.notifications

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.data.PreferencesRepository
import kotlinx.coroutines.flow.first

/**
 * Fires after the user leaves the app with unsaved document edits to gently remind them
 * to return and save their work.
 */
class IncompleteTaskReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val prefsRepo = PreferencesRepository(applicationContext)
        val settings = prefsRepo.settingsFlow.first()
        val documentName = inputData.getString(KEY_DOCUMENT_NAME)
            ?.takeIf { it.isNotBlank() }
            ?: IncompleteTaskTracker.activeDocumentName

        if (!NotificationPolicy.shouldPostIncompleteTaskReminder(
                settings = settings,
                documentName = documentName,
                isAppInForeground = NotificationScheduler.isAppInForeground
            )
        ) {
            return Result.success()
        }

        DakhaleNotificationManager.postIncompleteTaskNotification(
            context = applicationContext,
            documentName = requireNotNull(documentName)
        )
        return Result.success()
    }

    companion object {
        const val KEY_DOCUMENT_NAME = "document_name"
    }
}
