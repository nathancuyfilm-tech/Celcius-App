package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

class CelciusBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_BOOT_COMPLETED) return
        if (Firebase.auth.currentUser != null) {
            val appContext = context.applicationContext
            CelciusBackgroundScheduler.ensurePeriodicSyncScheduled(appContext)
            CelciusBackgroundScheduler.scheduleNextBackgroundSyncAlarm(appContext, 30_000L)
        }
    }
}
