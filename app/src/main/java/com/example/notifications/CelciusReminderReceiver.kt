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

class CelciusReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent == null) return
        if (Firebase.auth.currentUser == null) return

        val key = intent.getStringExtra(EXTRA_REMINDER_KEY).orEmpty()
        val notificationId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, 5001)
        val categoryName = intent.getStringExtra(EXTRA_CATEGORY_NAME).orEmpty()
        val title = intent.getStringExtra(EXTRA_TITLE).orEmpty()
        val body = intent.getStringExtra(EXTRA_BODY).orEmpty()
        val targetRoute = intent.getStringExtra(EXTRA_TARGET_ROUTE) ?: ROUTE_BERANDA
        if (title.isBlank() || body.isBlank()) return

        val category = runCatching { NotificationCategory.valueOf(categoryName) }
            .getOrDefault(NotificationCategory.DEADLINE)

        val pendingResult = goAsync()
        val prefsRepository = UserPreferencesRepository(context.applicationContext)
        CoroutineScope(Dispatchers.IO).launch {
            try {
                if (key.isNotBlank()) {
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
                }

                val watermark = prefsRepository.getWatermark()
                if (key.isNotBlank() && key in watermark.firedKeys) return@launch

                val shown = CelciusNotificationHelper.showNotification(
                    context = context.applicationContext,
                    notificationId = notificationId,
                    category = category,
                    title = title,
                    body = body,
                    targetRoute = targetRoute
                )
                if (shown && key.isNotBlank()) {
                    prefsRepository.recordFiredKeys(setOf(key))
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val EXTRA_REMINDER_KEY = "extra_reminder_key"
        const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
        const val EXTRA_CATEGORY_NAME = "extra_category_name"
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_BODY = "extra_body"
        const val EXTRA_TARGET_ROUTE = "extra_target_route"
    }
}
