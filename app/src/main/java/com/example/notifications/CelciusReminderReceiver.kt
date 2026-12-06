package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.UserPreferencesRepository
import com.example.ui.screens.ROUTE_BERANDA
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

class CelciusReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent == null) return
        val appContext = context.applicationContext

        if (intent.action == ACTION_BACKGROUND_SYNC) {
            val pendingResult = goAsync()
            val prefsRepository = UserPreferencesRepository(appContext)
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    withTimeoutOrNull(8_500L) {
                        CelciusBackgroundSyncRunner.syncNow(appContext)
                    }
                    val settings = prefsRepository.getNotificationSettings()
                    val hasUser = runCatching { Firebase.auth.currentUser != null }.getOrDefault(false)
                    if (hasUser && settings.notificationsEnabled) {
                        CelciusBackgroundScheduler.scheduleNextBackgroundSyncAlarm(appContext)
                    }
                } finally {
                    pendingResult.finish()
                }
            }
            return
        }

        val key = intent.getStringExtra(EXTRA_REMINDER_KEY).orEmpty()
        val notificationId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, 5001)
        val categoryName = intent.getStringExtra(EXTRA_CATEGORY_NAME).orEmpty()
        val title = intent.getStringExtra(EXTRA_TITLE).orEmpty()
        val body = intent.getStringExtra(EXTRA_BODY).orEmpty()
        val targetRoute = intent.getStringExtra(EXTRA_TARGET_ROUTE) ?: ROUTE_BERANDA
        if (title.isBlank() || body.isBlank()) return

        val category = runCatching { NotificationCategory.valueOf(categoryName) }
            .getOrDefault(NotificationCategory.DEADLINE)

        // Explicit delayed test notification runs synchronously so cold wake-ups never race async I/O
        if (key.isBlank()) {
            CelciusNotificationHelper.showNotification(
                context = appContext,
                notificationId = notificationId,
                category = category,
                title = title,
                body = body,
                targetRoute = targetRoute
            )
            return
        }

        val pendingResult = goAsync()
        val prefsRepository = UserPreferencesRepository(appContext)
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val watermark = prefsRepository.getWatermark()
                val hasActiveSession = runCatching { Firebase.auth.currentUser != null }.getOrDefault(false) ||
                    watermark.baselineUid.isNotBlank()
                if (!hasActiveSession) return@launch

                val settings = prefsRepository.getNotificationSettings()
                val allowed = settings.notificationsEnabled && when (category) {
                    NotificationCategory.DEADLINE -> settings.deadlineRemindersEnabled
                    NotificationCategory.SCHEDULE -> settings.scheduleRemindersEnabled
                    NotificationCategory.ANNOUNCEMENT -> settings.announcementsEnabled
                    NotificationCategory.ASSIGNMENT -> settings.assignmentsEnabled
                    NotificationCategory.POLL -> settings.pollsEnabled
                    NotificationCategory.FORUM -> settings.forumEnabled
                }
                if (!allowed) return@launch
                if (key in watermark.firedKeys) return@launch

                val shown = CelciusNotificationHelper.showNotification(
                    context = appContext,
                    notificationId = notificationId,
                    category = category,
                    title = title,
                    body = body,
                    targetRoute = targetRoute
                )
                if (shown) {
                    prefsRepository.recordFiredKeys(setOf(key))
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_BACKGROUND_SYNC = "com.example.notifications.ACTION_BACKGROUND_SYNC"
        const val EXTRA_REMINDER_KEY = "extra_reminder_key"
        const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
        const val EXTRA_CATEGORY_NAME = "extra_category_name"
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_BODY = "extra_body"
        const val EXTRA_TARGET_ROUTE = "extra_target_route"
    }
}
