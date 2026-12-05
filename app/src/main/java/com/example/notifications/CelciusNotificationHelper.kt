package com.example.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.ui.screens.ROUTE_NOTIFIKASI

object CelciusNotificationHelper {
    const val EXTRA_TARGET_ROUTE = "celcius_target_route"

    const val CHANNEL_ANNOUNCEMENTS = "celcius_announcements"
    const val CHANNEL_ASSIGNMENTS = "celcius_assignments"
    const val CHANNEL_SCHEDULE = "celcius_schedule"
    const val CHANNEL_COMMUNITY = "celcius_community"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return

        val channels = listOf(
            NotificationChannel(
                CHANNEL_ANNOUNCEMENTS,
                context.getString(R.string.notif_channel_announcements_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.notif_channel_announcements_desc)
            },
            NotificationChannel(
                CHANNEL_ASSIGNMENTS,
                context.getString(R.string.notif_channel_assignments_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.notif_channel_assignments_desc)
            },
            NotificationChannel(
                CHANNEL_SCHEDULE,
                context.getString(R.string.notif_channel_schedule_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = context.getString(R.string.notif_channel_schedule_desc)
            },
            NotificationChannel(
                CHANNEL_COMMUNITY,
                context.getString(R.string.notif_channel_community_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = context.getString(R.string.notif_channel_community_desc)
            }
        )
        manager.createNotificationChannels(channels)
    }

    fun hasNotificationPermission(context: Context): Boolean {
        val osPermitted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        return osPermitted && NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    fun channelForCategory(category: NotificationCategory): String = when (category) {
        NotificationCategory.ANNOUNCEMENT -> CHANNEL_ANNOUNCEMENTS
        NotificationCategory.ASSIGNMENT, NotificationCategory.DEADLINE -> CHANNEL_ASSIGNMENTS
        NotificationCategory.SCHEDULE -> CHANNEL_SCHEDULE
        NotificationCategory.POLL, NotificationCategory.FORUM -> CHANNEL_COMMUNITY
    }

    fun showNotification(
        context: Context,
        notificationId: Int,
        category: NotificationCategory,
        title: String,
        body: String,
        targetRoute: String
    ): Boolean {
        if (!hasNotificationPermission(context)) return false
        ensureChannels(context)

        val tapIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_TARGET_ROUTE, targetRoute)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val priority = when (category) {
            NotificationCategory.ANNOUNCEMENT,
            NotificationCategory.ASSIGNMENT,
            NotificationCategory.DEADLINE -> NotificationCompat.PRIORITY_HIGH
            else -> NotificationCompat.PRIORITY_DEFAULT
        }

        val notification = NotificationCompat.Builder(context, channelForCategory(category))
            .setSmallIcon(R.drawable.ic_stat_celcius)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setSubText(category.label)
            .setPriority(priority)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        return try {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
            true
        } catch (_: SecurityException) {
            false
        }
    }

    fun showTestNotification(context: Context): Boolean {
        return showNotification(
            context = context,
            notificationId = 999001,
            category = NotificationCategory.ANNOUNCEMENT,
            title = "Notifikasi Celcius Aktif",
            body = "Pengumuman baru, pengingat tenggat tugas, jadwal kuliah, dan polling kelas akan muncul di sini.",
            targetRoute = ROUTE_NOTIFIKASI
        )
    }
}
