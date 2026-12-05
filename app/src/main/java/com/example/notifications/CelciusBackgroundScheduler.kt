package com.example.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build

object CelciusBackgroundScheduler {
    private const val SYNC_JOB_ID = 4201
    private const val SYNC_INTERVAL_MS = 15L * 60_000L
    private const val ALARM_PREFS_NAME = "celcius_alarm_registry"
    private const val ALARM_CODES_KEY = "active_request_codes"

    fun ensurePeriodicSyncScheduled(context: Context) {
        val scheduler = context.getSystemService(JobScheduler::class.java) ?: return
        val existing = scheduler.allPendingJobs.any { it.id == SYNC_JOB_ID }
        if (existing) return

        val component = ComponentName(context, CelciusSyncJobService::class.java)
        val jobInfo = JobInfo.Builder(SYNC_JOB_ID, component)
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            .setPeriodic(SYNC_INTERVAL_MS)
            .setPersisted(true)
            .build()

        runCatching { scheduler.schedule(jobInfo) }
    }

    fun cancelPeriodicSync(context: Context) {
        val scheduler = context.getSystemService(JobScheduler::class.java) ?: return
        runCatching { scheduler.cancel(SYNC_JOB_ID) }
    }

    fun scheduleLocalReminders(
        context: Context,
        specs: List<ScheduledReminderSpec>
    ) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val prefs = context.getSharedPreferences(ALARM_PREFS_NAME, Context.MODE_PRIVATE)
        val oldCodes = prefs.getStringSet(ALARM_CODES_KEY, emptySet()).orEmpty()
        val newCodes = specs.map { it.requestCode.toString() }.toSet()

        // Cancel stale alarms no longer in the schedule
        (oldCodes - newCodes).forEach { codeStr ->
            val code = codeStr.toIntOrNull() ?: return@forEach
            val cancelIntent = Intent(context, CelciusReminderReceiver::class.java)
            val pi = PendingIntent.getBroadcast(
                context,
                code,
                cancelIntent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (pi != null) {
                alarmManager.cancel(pi)
                pi.cancel()
            }
        }

        specs.forEach { spec ->
            val intent = Intent(context, CelciusReminderReceiver::class.java).apply {
                putExtra(CelciusReminderReceiver.EXTRA_REMINDER_KEY, spec.key)
                putExtra(CelciusReminderReceiver.EXTRA_NOTIFICATION_ID, spec.requestCode)
                putExtra(CelciusReminderReceiver.EXTRA_CATEGORY_NAME, spec.category.name)
                putExtra(CelciusReminderReceiver.EXTRA_TITLE, spec.title)
                putExtra(CelciusReminderReceiver.EXTRA_BODY, spec.body)
                putExtra(CelciusReminderReceiver.EXTRA_TARGET_ROUTE, spec.targetRoute)
            }
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                spec.requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            scheduleWakeupAlarm(alarmManager, spec.triggerAtMillis, pendingIntent)
        }

        prefs.edit().putStringSet(ALARM_CODES_KEY, newCodes).apply()
    }

    fun scheduleDelayedTestNotification(context: Context, delayMs: Long = 10_000L) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val triggerAt = System.currentTimeMillis() + delayMs
        val intent = Intent(context, CelciusReminderReceiver::class.java).apply {
            putExtra(CelciusReminderReceiver.EXTRA_REMINDER_KEY, "")
            putExtra(CelciusReminderReceiver.EXTRA_NOTIFICATION_ID, 999002)
            putExtra(CelciusReminderReceiver.EXTRA_CATEGORY_NAME, NotificationCategory.ANNOUNCEMENT.name)
            putExtra(CelciusReminderReceiver.EXTRA_TITLE, "Uji Notifikasi Latar Belakang")
            putExtra(
                CelciusReminderReceiver.EXTRA_BODY,
                "Notifikasi pengingat lokal tetap masuk walaupun aplikasi ditutup."
            )
            putExtra(CelciusReminderReceiver.EXTRA_TARGET_ROUTE, com.example.ui.screens.ROUTE_NOTIFIKASI)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            999002,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        scheduleWakeupAlarm(alarmManager, triggerAt, pendingIntent)
    }

    fun canScheduleExactReminders(context: Context): Boolean {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { alarmManager.canScheduleExactAlarms() }.getOrDefault(false)
        } else {
            true
        }
    }

    private fun scheduleWakeupAlarm(
        alarmManager: AlarmManager,
        triggerAtMillis: Long,
        pendingIntent: PendingIntent
    ) {
        val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { alarmManager.canScheduleExactAlarms() }.getOrDefault(false)
        } else {
            true
        }
        if (canExact) {
            val scheduledExact = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    alarmManager.setExactAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        triggerAtMillis,
                        pendingIntent
                    )
                } else {
                    alarmManager.setExact(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
                }
            }.isSuccess
            if (scheduledExact) return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
        } else {
            alarmManager.set(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
        }
    }
}
