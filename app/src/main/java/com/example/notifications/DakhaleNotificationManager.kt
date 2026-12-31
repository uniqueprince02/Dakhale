package com.example.notifications

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

object DakhaleNotificationManager {

    const val CHANNEL_APP_UPDATES = "app_updates"
    const val CHANNEL_WHATS_NEW = "whats_new"
    const val CHANNEL_FEATURE_TIPS = "feature_tips"

    const val NOTIF_ID_UPDATE = 1001
    const val NOTIF_ID_WHATS_NEW = 1002
    const val NOTIF_ID_FEATURE_TIP = 1003
    const val NOTIF_ID_FESTIVAL = 1004
    const val NOTIF_ID_INCOMPLETE_TASK = 1005
    const val NOTIF_ID_RATE_GITHUB = 1006
    const val NOTIF_ID_TEST = 1099

    const val EXTRA_DEEP_LINK = "com.example.notifications.EXTRA_DEEP_LINK"
    const val EXTRA_VERSION_CODE = "com.example.notifications.EXTRA_VERSION_CODE"
    const val EXTRA_IS_MANDATORY = "com.example.notifications.EXTRA_IS_MANDATORY"

    const val ACTION_SNOOZE_UPDATE = "com.example.notifications.ACTION_SNOOZE_UPDATE"
    const val ACTION_DISMISS_UPDATE = "com.example.notifications.ACTION_DISMISS_UPDATE"

    private const val BURNT_ORANGE_ARGB = 0xFFC4501B.toInt()

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val channels = listOf(
            NotificationChannel(
                CHANNEL_APP_UPDATES,
                context.getString(R.string.notif_channel_app_updates_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = context.getString(R.string.notif_channel_app_updates_desc)
            },
            NotificationChannel(
                CHANNEL_WHATS_NEW,
                context.getString(R.string.notif_channel_whats_new_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = context.getString(R.string.notif_channel_whats_new_desc)
            },
            NotificationChannel(
                CHANNEL_FEATURE_TIPS,
                context.getString(R.string.notif_channel_feature_tips_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = context.getString(R.string.notif_channel_feature_tips_desc)
            }
        )
        nm.createNotificationChannels(channels)
    }

    fun hasPostPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun areNotificationsEnabled(context: Context): Boolean {
        return hasPostPermission(context) &&
            NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    fun resolveAccentColor(context: Context): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                ContextCompat.getColor(context, android.R.color.system_accent1_600)
            }.getOrDefault(BURNT_ORANGE_ARGB)
        } else {
            BURNT_ORANGE_ARGB
        }
    }

    fun createSystemNotificationSettingsIntent(context: Context): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            }
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = android.net.Uri.fromParts("package", context.packageName, null)
            }
        }
    }

    private fun buildMainActivityPendingIntent(
        context: Context,
        requestCode: Int,
        deepLink: NotificationDeepLink
    ): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_DEEP_LINK, deepLink.id)
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun buildReceiverPendingIntent(
        context: Context,
        requestCode: Int,
        action: String,
        versionCode: Int,
        mandatory: Boolean
    ): PendingIntent {
        val intent = Intent(context, NotificationActionReceiver::class.java).apply {
            this.action = action
            putExtra(EXTRA_VERSION_CODE, versionCode)
            putExtra(EXTRA_IS_MANDATORY, mandatory)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun optionalLargeIcon(context: Context) = runCatching {
        BitmapFactory.decodeResource(context.resources, R.mipmap.ic_launcher)
    }.getOrNull()

    @SuppressLint("MissingPermission")
    fun postUpdateNotification(
        context: Context,
        versionName: String,
        versionCode: Int,
        releaseNotes: String,
        apkSizeBytes: Long?,
        mandatory: Boolean
    ): Boolean {
        if (!areNotificationsEnabled(context)) return false
        ensureChannels(context)

        val cleanVersion = versionName.trim().removePrefix("v").removePrefix("V")
        val bullets = NotificationPolicy.parseReleaseBullets(releaseNotes, maxBullets = 4)
        val firstLine = bullets.firstOrNull() ?: context.getString(R.string.notif_update_fallback_text)
        val sizeLine = apkSizeBytes?.takeIf { it > 0L }?.let { bytes ->
            val mb = String.format(java.util.Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
            context.getString(R.string.notif_update_size_line, mb)
        }
        val expandedText = buildString {
            bullets.forEachIndexed { idx, line ->
                if (idx > 0) append('\n')
                append("• ").append(line)
            }
            if (sizeLine != null) {
                if (isNotEmpty()) append("\n\n")
                append(sizeLine)
            }
            if (isEmpty()) append(firstLine)
        }

        val openUpdatesPi = buildMainActivityPendingIntent(
            context = context,
            requestCode = 2001,
            deepLink = NotificationDeepLink.SETTINGS_UPDATES
        )
        val dismissPi = buildReceiverPendingIntent(
            context = context,
            requestCode = 2002,
            action = ACTION_DISMISS_UPDATE,
            versionCode = versionCode,
            mandatory = mandatory
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_APP_UPDATES)
            .setSmallIcon(R.drawable.ic_stat_dakhale)
            .setColor(resolveAccentColor(context))
            .setContentTitle(context.getString(R.string.notif_update_title, cleanVersion))
            .setContentText(firstLine)
            .setStyle(NotificationCompat.BigTextStyle().bigText(expandedText))
            .setContentIntent(openUpdatesPi)
            .setDeleteIntent(dismissPi)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
            .addAction(
                NotificationCompat.Action.Builder(
                    0,
                    context.getString(R.string.notif_update_action_update),
                    openUpdatesPi
                ).build()
            )

        optionalLargeIcon(context)?.let { builder.setLargeIcon(it) }

        if (!mandatory) {
            val laterPi = buildReceiverPendingIntent(
                context = context,
                requestCode = 2003,
                action = ACTION_SNOOZE_UPDATE,
                versionCode = versionCode,
                mandatory = false
            )
            builder.addAction(
                NotificationCompat.Action.Builder(
                    0,
                    context.getString(R.string.notif_update_action_later),
                    laterPi
                ).build()
            )
        }

        NotificationManagerCompat.from(context).notify(NOTIF_ID_UPDATE, builder.build())
        return true
    }

    @SuppressLint("MissingPermission")
    fun postWhatsNewNotification(
        context: Context,
        versionName: String
    ): Boolean {
        if (!areNotificationsEnabled(context)) return false
        ensureChannels(context)
        val cleanVersion = versionName.trim().removePrefix("v").removePrefix("V")
        val openWhatsNewPi = buildMainActivityPendingIntent(
            context = context,
            requestCode = 2010,
            deepLink = NotificationDeepLink.WHATS_NEW
        )
        val builder = NotificationCompat.Builder(context, CHANNEL_WHATS_NEW)
            .setSmallIcon(R.drawable.ic_stat_dakhale)
            .setColor(resolveAccentColor(context))
            .setContentTitle(context.getString(R.string.notif_whats_new_title, cleanVersion))
            .setContentText(context.getString(R.string.notif_whats_new_text))
            .setContentIntent(openWhatsNewPi)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
        optionalLargeIcon(context)?.let { builder.setLargeIcon(it) }
        NotificationManagerCompat.from(context).notify(NOTIF_ID_WHATS_NEW, builder.build())
        return true
    }

    @SuppressLint("MissingPermission")
    fun postFeatureTipNotification(
        context: Context,
        tip: FeatureTipRecord
    ): Boolean {
        if (!areNotificationsEnabled(context)) return false
        ensureChannels(context)
        val lang = NotificationContentCatalog.resolveDeviceLanguageCode(context)
        val text = tip.localizedText(lang)
        val openPi = buildMainActivityPendingIntent(
            context = context,
            requestCode = 2020,
            deepLink = tip.deepLink
        )
        val builder = NotificationCompat.Builder(context, CHANNEL_FEATURE_TIPS)
            .setSmallIcon(R.drawable.ic_stat_dakhale)
            .setColor(resolveAccentColor(context))
            .setContentTitle(context.getString(R.string.notif_tip_title))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(openPi)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
        NotificationManagerCompat.from(context).notify(NOTIF_ID_FEATURE_TIP, builder.build())
        return true
    }

    @SuppressLint("MissingPermission")
    fun postTestNotification(context: Context): Boolean {
        if (!areNotificationsEnabled(context)) return false
        ensureChannels(context)
        val openPi = buildMainActivityPendingIntent(
            context = context,
            requestCode = 2099,
            deepLink = NotificationDeepLink.SETTINGS_NOTIFICATIONS
        )
        val builder = NotificationCompat.Builder(context, CHANNEL_APP_UPDATES)
            .setSmallIcon(R.drawable.ic_stat_dakhale)
            .setColor(resolveAccentColor(context))
            .setContentTitle(context.getString(R.string.notif_test_title))
            .setContentText(context.getString(R.string.notif_test_text))
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText(context.getString(R.string.notif_test_text))
            )
            .setContentIntent(openPi)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
        NotificationManagerCompat.from(context).notify(NOTIF_ID_TEST, builder.build())
        return true
    }

    @SuppressLint("MissingPermission")
    fun postFestivalWishNotification(
        context: Context,
        festivalName: String
    ): Boolean {
        if (!areNotificationsEnabled(context) || festivalName.isBlank()) return false
        ensureChannels(context)
        val openPi = buildMainActivityPendingIntent(
            context = context,
            requestCode = 2030,
            deepLink = NotificationDeepLink.HOME
        )
        val title = context.getString(R.string.notif_festival_title, festivalName)
        val text = context.getString(R.string.notif_festival_text, festivalName)
        val builder = NotificationCompat.Builder(context, CHANNEL_FEATURE_TIPS)
            .setSmallIcon(R.drawable.ic_stat_dakhale)
            .setColor(resolveAccentColor(context))
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(openPi)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_EVENT)
        optionalLargeIcon(context)?.let { builder.setLargeIcon(it) }
        NotificationManagerCompat.from(context).notify(NOTIF_ID_FESTIVAL, builder.build())
        return true
    }

    @SuppressLint("MissingPermission")
    fun postIncompleteTaskNotification(
        context: Context,
        documentName: String
    ): Boolean {
        if (!areNotificationsEnabled(context) || documentName.isBlank()) return false
        ensureChannels(context)
        val openPi = buildMainActivityPendingIntent(
            context = context,
            requestCode = 2040,
            deepLink = NotificationDeepLink.HOME
        )
        val title = context.getString(R.string.notif_incomplete_title)
        val text = context.getString(R.string.notif_incomplete_text, documentName)
        val builder = NotificationCompat.Builder(context, CHANNEL_APP_UPDATES)
            .setSmallIcon(R.drawable.ic_stat_dakhale)
            .setColor(resolveAccentColor(context))
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(openPi)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
        optionalLargeIcon(context)?.let { builder.setLargeIcon(it) }
        NotificationManagerCompat.from(context).notify(NOTIF_ID_INCOMPLETE_TASK, builder.build())
        return true
    }

    @SuppressLint("MissingPermission")
    fun postScanRateGitHubNotification(context: Context): Boolean {
        if (!areNotificationsEnabled(context)) return false
        ensureChannels(context)
        val openPi = buildMainActivityPendingIntent(
            context = context,
            requestCode = 2050,
            deepLink = NotificationDeepLink.RATE_GITHUB
        )
        val title = context.getString(R.string.notif_rate_github_title)
        val text = context.getString(R.string.notif_rate_github_text)
        val builder = NotificationCompat.Builder(context, CHANNEL_FEATURE_TIPS)
            .setSmallIcon(R.drawable.ic_stat_dakhale)
            .setColor(resolveAccentColor(context))
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(openPi)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
            .addAction(
                NotificationCompat.Action.Builder(
                    0,
                    context.getString(R.string.notif_rate_github_action),
                    openPi
                ).build()
            )
        optionalLargeIcon(context)?.let { builder.setLargeIcon(it) }
        NotificationManagerCompat.from(context).notify(NOTIF_ID_RATE_GITHUB, builder.build())
        return true
    }

    fun cancelUpdateNotification(context: Context) {
        NotificationManagerCompat.from(context).cancel(NOTIF_ID_UPDATE)
    }

    fun cancelFeatureTipNotification(context: Context) {
        NotificationManagerCompat.from(context).cancel(NOTIF_ID_FEATURE_TIP)
    }

    fun cancelIncompleteTaskNotification(context: Context) {
        NotificationManagerCompat.from(context).cancel(NOTIF_ID_INCOMPLETE_TASK)
    }

    fun cancelAllNotifications(context: Context) {
        NotificationManagerCompat.from(context).cancel(NOTIF_ID_UPDATE)
        NotificationManagerCompat.from(context).cancel(NOTIF_ID_WHATS_NEW)
        NotificationManagerCompat.from(context).cancel(NOTIF_ID_FEATURE_TIP)
        NotificationManagerCompat.from(context).cancel(NOTIF_ID_FESTIVAL)
        NotificationManagerCompat.from(context).cancel(NOTIF_ID_INCOMPLETE_TASK)
        NotificationManagerCompat.from(context).cancel(NOTIF_ID_RATE_GITHUB)
    }
}
