package com.example.notifications

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.WorkManagerTestInitHelper
import com.example.data.PreferencesRepository
import com.example.data.SettingsMigrationEngine
import com.example.model.AppSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NotificationSystemTest {

    private lateinit var context: Context
    private lateinit var notificationManager: NotificationManager

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        WorkManagerTestInitHelper.initializeTestWorkManager(context)
        val app = context as Application
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    }

    @Test
    fun createsExactlyThreeNotificationChannels() {
        DakhaleNotificationManager.ensureChannels(context)
        val ids = notificationManager.notificationChannels.map { it.id }.toSet()
        assertEquals(
            setOf(
                DakhaleNotificationManager.CHANNEL_APP_UPDATES,
                DakhaleNotificationManager.CHANNEL_WHATS_NEW,
                DakhaleNotificationManager.CHANNEL_FEATURE_TIPS
            ),
            ids
        )
        val updates = notificationManager.getNotificationChannel(DakhaleNotificationManager.CHANNEL_APP_UPDATES)
        val whatsNew = notificationManager.getNotificationChannel(DakhaleNotificationManager.CHANNEL_WHATS_NEW)
        val tips = notificationManager.getNotificationChannel(DakhaleNotificationManager.CHANNEL_FEATURE_TIPS)
        assertEquals(NotificationManager.IMPORTANCE_DEFAULT, updates.importance)
        assertEquals(NotificationManager.IMPORTANCE_LOW, whatsNew.importance)
        assertEquals(NotificationManager.IMPORTANCE_LOW, tips.importance)
    }

    @Test
    fun manifestAddsOnlyPostNotificationsAndBootCompleted() {
        val pkgInfo = context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.GET_PERMISSIONS
        )
        val mergedPermissions = pkgInfo.requestedPermissions?.toSet().orEmpty()
        assertTrue(Manifest.permission.POST_NOTIFICATIONS in mergedPermissions)
        assertTrue(Manifest.permission.RECEIVE_BOOT_COMPLETED in mergedPermissions)
        assertFalse("android.permission.SCHEDULE_EXACT_ALARM" in mergedPermissions)
        assertFalse("android.permission.USE_EXACT_ALARM" in mergedPermissions)

        // Verify the app's own source AndroidManifest.xml does not declare exact-alarm,
        // foreground-service, or wake-lock permissions (WorkManager's AAR merges its own internals).
        val manifestFile = File("src/main/AndroidManifest.xml").takeIf { it.exists() }
            ?: File("app/src/main/AndroidManifest.xml")
        assertTrue("Source AndroidManifest.xml should exist", manifestFile.exists())
        val manifestText = manifestFile.readText()
        assertTrue(manifestText.contains("android.permission.POST_NOTIFICATIONS"))
        assertTrue(manifestText.contains("android.permission.RECEIVE_BOOT_COMPLETED"))
        assertFalse(manifestText.contains("android.permission.SCHEDULE_EXACT_ALARM"))
        assertFalse(manifestText.contains("android.permission.USE_EXACT_ALARM"))
        assertFalse(manifestText.contains("android.permission.FOREGROUND_SERVICE"))
        assertFalse(manifestText.contains("android.permission.WAKE_LOCK"))
    }

    @Test
    fun quietHoursOvernightAndDaytimeWindows() {
        // Default 22:00 - 08:00
        assertTrue(NotificationPolicy.isInQuietHours(23 * 60, 22 * 60, 8 * 60))
        assertTrue(NotificationPolicy.isInQuietHours(0, 22 * 60, 8 * 60))
        assertTrue(NotificationPolicy.isInQuietHours(7 * 60 + 59, 22 * 60, 8 * 60))
        assertFalse(NotificationPolicy.isInQuietHours(8 * 60, 22 * 60, 8 * 60))
        assertFalse(NotificationPolicy.isInQuietHours(14 * 60, 22 * 60, 8 * 60))
        assertFalse(NotificationPolicy.isInQuietHours(21 * 60 + 59, 22 * 60, 8 * 60))
        // Daytime window 12:00 - 14:00
        assertTrue(NotificationPolicy.isInQuietHours(13 * 60, 12 * 60, 14 * 60))
        assertFalse(NotificationPolicy.isInQuietHours(14 * 60, 12 * 60, 14 * 60))
    }

    @Test
    fun updateNotificationFirstThenRemindersAt3And7DaysThenSilent() {
        val settings = AppSettings(
            notificationsEnabled = true,
            notificationsNewVersionEnabled = true
        )
        val t0 = 1_700_000_000_000L
        val noon = 12 * 60

        // Fresh version posts first notification
        val first = NotificationPolicy.evaluateUpdateNotification(
            settings = settings,
            tracking = PreferencesRepository.NotificationTrackingState(),
            installedVersionCode = 20,
            remoteVersionCode = 21,
            mandatory = false,
            isAppInForeground = false,
            nowMs = t0,
            minuteOfDay = noon
        )
        assertTrue(first is UpdateNotificationDecision.Notify)
        assertEquals(0, (first as UpdateNotificationDecision.Notify).reminderCount)
        assertTrue(first.isFreshVersion)

        // Foreground suppresses notification
        val inFg = NotificationPolicy.evaluateUpdateNotification(
            settings = settings,
            tracking = PreferencesRepository.NotificationTrackingState(),
            installedVersionCode = 20,
            remoteVersionCode = 21,
            mandatory = false,
            isAppInForeground = true,
            nowMs = t0,
            minuteOfDay = noon
        )
        assertEquals(UpdateNotificationDecision.DoNotNotify, inFg)

        // Quiet hours suppress notification
        val quiet = NotificationPolicy.evaluateUpdateNotification(
            settings = settings,
            tracking = PreferencesRepository.NotificationTrackingState(),
            installedVersionCode = 20,
            remoteVersionCode = 21,
            mandatory = false,
            isAppInForeground = false,
            nowMs = t0,
            minuteOfDay = 23 * 60
        )
        assertEquals(UpdateNotificationDecision.DoNotNotify, quiet)

        val afterFirst = PreferencesRepository.NotificationTrackingState(
            lastNotifiedVersionCode = 21,
            updateReminderCount = 0,
            firstUpdateNotifiedMs = t0,
            lastUpdateNotifiedMs = t0
        )
        // Day 2: silent
        assertEquals(
            UpdateNotificationDecision.DoNotNotify,
            NotificationPolicy.evaluateUpdateNotification(
                settings, afterFirst, 20, 21, false, false,
                nowMs = t0 + 2 * NotificationPolicy.ONE_DAY_MS, minuteOfDay = noon
            )
        )
        // Day 3: reminder 1
        val rem1 = NotificationPolicy.evaluateUpdateNotification(
            settings, afterFirst, 20, 21, false, false,
            nowMs = t0 + NotificationPolicy.THREE_DAYS_MS, minuteOfDay = noon
        )
        assertEquals(UpdateNotificationDecision.Notify(1, false, false), rem1)

        val afterRem1 = afterFirst.copy(
            updateReminderCount = 1,
            lastUpdateNotifiedMs = t0 + NotificationPolicy.THREE_DAYS_MS
        )
        // Day 7: reminder 2
        val rem2 = NotificationPolicy.evaluateUpdateNotification(
            settings, afterRem1, 20, 21, false, false,
            nowMs = t0 + NotificationPolicy.SEVEN_DAYS_MS, minuteOfDay = noon
        )
        assertEquals(UpdateNotificationDecision.Notify(2, false, false), rem2)

        val afterRem2 = afterRem1.copy(
            updateReminderCount = 2,
            lastUpdateNotifiedMs = t0 + NotificationPolicy.SEVEN_DAYS_MS
        )
        // Day 14: stays silent after 2 reminders
        assertEquals(
            UpdateNotificationDecision.DoNotNotify,
            NotificationPolicy.evaluateUpdateNotification(
                settings, afterRem2, 20, 21, false, false,
                nowMs = t0 + 14 * NotificationPolicy.ONE_DAY_MS, minuteOfDay = noon
            )
        )

        // Newer version (22) always gets fresh notification
        val freshNew = NotificationPolicy.evaluateUpdateNotification(
            settings, afterRem2, 20, 22, false, false,
            nowMs = t0 + 14 * NotificationPolicy.ONE_DAY_MS, minuteOfDay = noon
        )
        assertEquals(UpdateNotificationDecision.Notify(0, true, false), freshNew)

        // Equal or lower remote version posts nothing
        assertEquals(
            UpdateNotificationDecision.DoNotNotify,
            NotificationPolicy.evaluateUpdateNotification(
                settings, PreferencesRepository.NotificationTrackingState(), 21, 21, false, false,
                nowMs = t0, minuteOfDay = noon
            )
        )
    }

    @Test
    fun mandatoryUpdateNotifiesAtMostOncePerDayAndOmitsLaterAction() {
        val settings = AppSettings(
            notificationsEnabled = true,
            notificationsNewVersionEnabled = true
        )
        val t0 = 1_700_000_000_000L
        val state = PreferencesRepository.NotificationTrackingState(
            lastNotifiedVersionCode = 21,
            updateReminderCount = 0,
            firstUpdateNotifiedMs = t0,
            lastUpdateNotifiedMs = t0
        )
        assertEquals(
            UpdateNotificationDecision.DoNotNotify,
            NotificationPolicy.evaluateUpdateNotification(
                settings, state, 20, 21, true, false,
                nowMs = t0 + 12 * 60 * 60 * 1000L, minuteOfDay = 12 * 60
            )
        )
        val nextDay = NotificationPolicy.evaluateUpdateNotification(
            settings, state, 20, 21, true, false,
            nowMs = t0 + NotificationPolicy.ONE_DAY_MS, minuteOfDay = 12 * 60
        )
        assertTrue(nextDay is UpdateNotificationDecision.Notify && nextDay.isMandatory)

        // Verify posted mandatory notification has only "Update" action (no "Later")
        DakhaleNotificationManager.postUpdateNotification(
            context = context,
            versionName = "1.20.0",
            versionCode = 21,
            releaseNotes = "- Faster scanning\n- Improved PDF export",
            apkSizeBytes = 12L * 1024L * 1024L,
            mandatory = true
        )
        val posted = shadowOf(notificationManager).getNotification(DakhaleNotificationManager.NOTIF_ID_UPDATE)
        assertNotNull(posted)
        assertEquals(1, posted.actions?.size ?: 0)
        assertEquals("Update", posted.actions[0].title.toString())

        // Optional update includes "Update" and "Later"
        DakhaleNotificationManager.postUpdateNotification(
            context = context,
            versionName = "1.20.0",
            versionCode = 21,
            releaseNotes = "- Faster scanning",
            apkSizeBytes = null,
            mandatory = false
        )
        val postedOptional = shadowOf(notificationManager).getNotification(DakhaleNotificationManager.NOTIF_ID_UPDATE)
        assertEquals(2, postedOptional.actions?.size ?: 0)
    }

    @Test
    fun featureTipsRespectCadenceWindowUpdateGapAndUsedFeatures() {
        val tips = NotificationContentCatalog.loadFeatureTips(context)
        assertTrue(tips.isNotEmpty())
        val settings = AppSettings(
            notificationsEnabled = true,
            notificationsFeatureTipsEnabled = true
        )
        val t0 = 1_700_000_000_000L

        // Blocked outside 11:00 - 20:00
        assertNull(
            NotificationPolicy.selectEligibleTip(
                settings, PreferencesRepository.NotificationTrackingState(), tips, false, t0, 9 * 60
            )
        )
        // Blocked in quiet hours
        assertNull(
            NotificationPolicy.selectEligibleTip(
                settings, PreferencesRepository.NotificationTrackingState(), tips, false, t0, 22 * 60 + 30
            )
        )
        // Blocked within 3 days of update notification
        val recentUpdate = PreferencesRepository.NotificationTrackingState(
            lastUpdateNotifiedMs = t0 - NotificationPolicy.ONE_DAY_MS
        )
        assertNull(NotificationPolicy.selectEligibleTip(settings, recentUpdate, tips, false, t0, 13 * 60))

        // Blocked within 14 days of last tip
        val recentTip = PreferencesRepository.NotificationTrackingState(
            lastTipShownMs = t0 - 10 * NotificationPolicy.ONE_DAY_MS
        )
        assertNull(NotificationPolicy.selectEligibleTip(settings, recentTip, tips, false, t0, 13 * 60))

        // Skips already-used feature & already-shown tip
        val firstTip = tips.first()
        val picked = NotificationPolicy.selectEligibleTip(
            settings = settings,
            tracking = PreferencesRepository.NotificationTrackingState(
                lastTipShownMs = t0 - NotificationPolicy.FOURTEEN_DAYS_MS,
                usedFeatureKeys = setOf(firstTip.featureKey)
            ),
            availableTips = tips,
            isAppInForeground = false,
            nowMs = t0,
            minuteOfDay = 15 * 60
        )
        assertNotNull(picked)
        assertFalse(picked!!.id == firstTip.id)
    }

    @Test
    fun masterSwitchOffCancelsScheduledWork() {
        val wm = WorkManager.getInstance(context)
        val enabled = AppSettings(
            notificationsEnabled = true,
            notificationsNewVersionEnabled = true,
            backgroundUpdateCheckEnabled = true,
            notificationsFeatureTipsEnabled = true,
            backgroundUpdateIntervalHours = 12,
            backgroundUpdateWifiOnly = true
        )
        NotificationScheduler.syncSchedules(context, enabled)
        val scheduled = wm.getWorkInfosForUniqueWork(NotificationScheduler.WORK_NAME_UPDATE_CHECK).get()
        assertTrue(scheduled.any { it.state == WorkInfo.State.ENQUEUED })

        NotificationScheduler.syncSchedules(context, enabled.copy(notificationsEnabled = false))
        val cancelled = wm.getWorkInfosForUniqueWork(NotificationScheduler.WORK_NAME_UPDATE_CHECK).get()
        assertTrue(cancelled.all { it.state == WorkInfo.State.CANCELLED })
        val tipsCancelled = wm.getWorkInfosForUniqueWork(NotificationScheduler.WORK_NAME_FEATURE_TIP).get()
        assertTrue(tipsCancelled.all { it.state == WorkInfo.State.CANCELLED })
    }

    @Test
    fun settingsMigrationV9ToV10KeepsNotificationsOffByDefault() {
        val v9Json = """{"schemaVersion":9,"themeMode":"DARK","defaultCompression":"STRONG"}"""
        val migrated = SettingsMigrationEngine.migrateRawSettings(v9Json)
        assertTrue(migrated.didMigrate)
        assertEquals(11, migrated.settings.schemaVersion)
        assertEquals("DARK", migrated.settings.themeMode.name)
        assertFalse(migrated.settings.notificationsEnabled)
        assertTrue(migrated.settings.notificationsNewVersionEnabled)
        assertTrue(migrated.settings.notificationsWhatsNewEnabled)
        assertFalse(migrated.settings.notificationsFeatureTipsEnabled)
        assertTrue(migrated.settings.backgroundUpdateCheckEnabled)
        assertTrue(migrated.settings.backgroundUpdateWifiOnly)
    }

    @Test
    fun whatsNewAssetLoadsAndFallsBackToReleaseNotes() {
        val bundled = NotificationContentCatalog.loadWhatsNewForVersion(
            context = context,
            versionCode = 20,
            versionName = "1.19.0",
            fallbackReleaseNotes = ""
        )
        assertTrue(bundled.items.isNotEmpty())
        assertEquals("1.19.0", bundled.versionName)

        val fallback = NotificationContentCatalog.loadWhatsNewForVersion(
            context = context,
            versionCode = 999,
            versionName = "9.9.0",
            fallbackReleaseNotes = "- First fix\n- Second improvement"
        )
        assertEquals(2, fallback.items.size)
        assertEquals("First fix", fallback.items[0].text)
    }

    @Test
    fun deniedPermissionReportsNotificationsDisabled() {
        val app = context as Application
        shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        assertFalse(DakhaleNotificationManager.hasPostPermission(context))
        assertFalse(DakhaleNotificationManager.areNotificationsEnabled(context))
        val posted = DakhaleNotificationManager.postUpdateNotification(
            context = context,
            versionName = "1.20.0",
            versionCode = 21,
            releaseNotes = "- Test",
            apkSizeBytes = null,
            mandatory = false
        )
        assertFalse(posted)
    }

    @Test
    fun allowListedDeepLinkRejectsUnknownValues() {
        assertEquals(
            NotificationDeepLink.SETTINGS_UPDATES,
            NotificationDeepLink.fromSafeId("settings_updates")
        )
        assertNull(NotificationDeepLink.fromSafeId("https://evil.example"))
        assertNull(NotificationDeepLink.fromSafeId("../settings"))
        assertNull(NotificationDeepLink.fromSafeId(""))
    }

    @Test
    fun festivalWishMatchesExactDateDeduplicatesAndRespectsQuietHours() {
        val settings = AppSettings(notificationsEnabled = true)
        val diwali = com.example.effects.FestivalCalendarEntry(
            id = "diwali",
            name = "Diwali",
            name_kn = "ದೀಪಾವಳಿ",
            name_hi = "दीपावली",
            festivalDate = "2026-11-08",
            startDate = "2026-11-03",
            endDate = "2026-11-10",
            priority = 20,
            category = "festival",
            themeId = "diwali"
        )
        val noon = 12 * 60

        // Non-exact day inside theme window does not trigger a wish
        assertNull(
            NotificationPolicy.selectFestivalWishForToday(
                settings = settings,
                entries = listOf(diwali),
                todayIso = "2026-11-05",
                sentFestivalKeys = emptySet(),
                isAppInForeground = false,
                minuteOfDay = noon
            )
        )

        // Exact festival date fires once
        val chosen = NotificationPolicy.selectFestivalWishForToday(
            settings = settings,
            entries = listOf(diwali),
            todayIso = "2026-11-08",
            sentFestivalKeys = emptySet(),
            isAppInForeground = false,
            minuteOfDay = noon
        )
        assertEquals("diwali", chosen?.id)
        assertEquals("ದೀಪಾವಳಿ", NotificationPolicy.localizeFestivalName(diwali, "kn"))
        assertEquals("दीपावली", NotificationPolicy.localizeFestivalName(diwali, "hi"))

        // Already wished key does not repeat
        assertNull(
            NotificationPolicy.selectFestivalWishForToday(
                settings = settings,
                entries = listOf(diwali),
                todayIso = "2026-11-08",
                sentFestivalKeys = setOf(NotificationPolicy.festivalKey(diwali)),
                isAppInForeground = false,
                minuteOfDay = noon
            )
        )

        // Quiet hours suppress wish
        assertNull(
            NotificationPolicy.selectFestivalWishForToday(
                settings = settings,
                entries = listOf(diwali),
                todayIso = "2026-11-08",
                sentFestivalKeys = emptySet(),
                isAppInForeground = false,
                minuteOfDay = 23 * 60
            )
        )
    }

    @Test
    fun incompleteTaskReminderRespectsSettingsForegroundAndQuietHours() {
        val enabled = AppSettings(notificationsEnabled = true)
        val disabled = AppSettings(notificationsEnabled = false)
        val noon = 12 * 60

        assertTrue(
            NotificationPolicy.shouldPostIncompleteTaskReminder(
                settings = enabled,
                documentName = "Report.pdf",
                isAppInForeground = false,
                minuteOfDay = noon
            )
        )
        assertFalse(
            NotificationPolicy.shouldPostIncompleteTaskReminder(
                settings = disabled,
                documentName = "Report.pdf",
                isAppInForeground = false,
                minuteOfDay = noon
            )
        )
        assertFalse(
            NotificationPolicy.shouldPostIncompleteTaskReminder(
                settings = enabled,
                documentName = "Report.pdf",
                isAppInForeground = true,
                minuteOfDay = noon
            )
        )
        assertFalse(
            NotificationPolicy.shouldPostIncompleteTaskReminder(
                settings = enabled,
                documentName = "",
                isAppInForeground = false,
                minuteOfDay = noon
            )
        )
        assertFalse(
            NotificationPolicy.shouldPostIncompleteTaskReminder(
                settings = enabled,
                documentName = "Report.pdf",
                isAppInForeground = false,
                minuteOfDay = 23 * 60
            )
        )
    }

    @Test
    fun scanRateGithubPromptPostsNotificationAndClaimsStrictlyOnce() = kotlinx.coroutines.runBlocking {
        val repo = PreferencesRepository(context)
        val firstClaim = repo.markScanRateGithubSentIfUnset()
        val secondClaim = repo.markScanRateGithubSentIfUnset()
        assertTrue(firstClaim)
        assertFalse(secondClaim)

        assertTrue(DakhaleNotificationManager.postScanRateGitHubNotification(context))
        val posted = shadowOf(notificationManager).allNotifications
            .firstOrNull { it.extras.getString("android.title")?.contains("Dakhale") == true }
        assertNotNull(posted)
    }

    @Test
    fun schedulerEnqueuesFestivalWishAndIncompleteTaskWork() {
        val settings = AppSettings(
            notificationsEnabled = true,
            notificationsNewVersionEnabled = true,
            backgroundUpdateCheckEnabled = true
        )
        val wm = WorkManager.getInstance(context)
        NotificationScheduler.syncSchedules(context, settings, replaceExisting = true)
        NotificationScheduler.scheduleIncompleteTaskReminder(context, "Draft.pdf", settings)

        val festivalWork = wm.getWorkInfosForUniqueWork(NotificationScheduler.WORK_NAME_FESTIVAL_WISH).get()
        val incompleteWork = wm.getWorkInfosForUniqueWork(NotificationScheduler.WORK_NAME_INCOMPLETE_TASK).get()
        assertTrue(festivalWork.any { it.state == WorkInfo.State.ENQUEUED })
        assertTrue(incompleteWork.any { it.state == WorkInfo.State.ENQUEUED })

        NotificationScheduler.cancelIncompleteTaskReminder(context)
        val afterCancel = wm.getWorkInfosForUniqueWork(NotificationScheduler.WORK_NAME_INCOMPLETE_TASK).get()
        assertTrue(afterCancel.all { it.state == WorkInfo.State.CANCELLED })
    }
}
