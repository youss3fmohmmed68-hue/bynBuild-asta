package com.example.engine

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

/**
 * Manages real Android OS notification channels, runtime permission checks (API 33+),
 * and posting real notifications for downloads, engine updates, news, and new features.
 */
class AstaNotificationManager(private val context: Context) {

    fun ensureChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val channels = listOf(
            NotificationChannel(
                CHANNEL_DOWNLOADS,
                "Downloads & Samples",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "Alerts when sample downloads and direct asset transfers complete."
            },
            NotificationChannel(
                CHANNEL_UPDATES,
                "Engine Updates",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "Alerts for ASTA ENGINE version checks and release notes."
            },
            NotificationChannel(
                CHANNEL_NEWS,
                "Engine News & Announcements",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Updates from Engine News & Updates."
            },
            NotificationChannel(
                CHANNEL_FEATURES,
                "New Features & Highlights",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "Highlights showcasing new editor tools and workflows."
            },
        )
        nm.createNotificationChannels(channels)
    }

    fun hasNotificationPermission(): Boolean {
        val runtimeGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        return runtimeGranted && NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    @SuppressLint("MissingPermission")
    fun showNotification(notification: LauncherNotificationUi): Boolean {
        ensureChannels()
        if (!hasNotificationPermission()) return false

        val channelId = channelIdForType(notification.type)
        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingFlags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val contentIntent = PendingIntent.getActivity(context, 0, launchIntent, pendingFlags)

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notification_asta)
            .setContentTitle(notification.title)
            .setContentText(notification.message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(notification.message))
            .setPriority(priorityForType(notification.type))
            .setContentIntent(contentIntent)
            .setAutoCancel(true)

        val notifyId = (notification.timestampMillis % Int.MAX_VALUE).toInt()
        return runCatching {
            NotificationManagerCompat.from(context).notify(notifyId, builder.build())
            true
        }.getOrDefault(false)
    }

    companion object {
        const val CHANNEL_DOWNLOADS = "asta_downloads"
        const val CHANNEL_UPDATES = "asta_updates"
        const val CHANNEL_NEWS = "asta_news"
        const val CHANNEL_FEATURES = "asta_features"

        fun channelIdForType(type: LauncherNotificationType): String = when (type) {
            LauncherNotificationType.DOWNLOAD_COMPLETED -> CHANNEL_DOWNLOADS
            LauncherNotificationType.ENGINE_UPDATE -> CHANNEL_UPDATES
            LauncherNotificationType.NEWS -> CHANNEL_NEWS
            LauncherNotificationType.NEW_FEATURE -> CHANNEL_FEATURES
            LauncherNotificationType.SYSTEM -> CHANNEL_FEATURES
        }

        private fun priorityForType(type: LauncherNotificationType): Int = when (type) {
            LauncherNotificationType.NEWS -> NotificationCompat.PRIORITY_LOW
            else -> NotificationCompat.PRIORITY_DEFAULT
        }

        fun openAppNotificationSettings(context: Context): Boolean {
            return runCatching {
                val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    }
                } else {
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = android.net.Uri.parse("package:${context.packageName}")
                    }
                }.apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                true
            }.getOrDefault(false)
        }
    }
}
