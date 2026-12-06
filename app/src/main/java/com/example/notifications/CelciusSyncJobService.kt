package com.example.notifications

import android.app.job.JobParameters
import android.app.job.JobService
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class CelciusSyncJobService : JobService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onStartJob(params: JobParameters?): Boolean {
        if (Firebase.auth.currentUser == null) {
            jobFinished(params, false)
            return false
        }

        val appContext = applicationContext
        serviceScope.launch {
            try {
                CelciusBackgroundSyncRunner.syncNow(appContext)
            } finally {
                jobFinished(params, false)
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters?): Boolean {
        return false
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }
}
