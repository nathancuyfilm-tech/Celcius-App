package com.example.notifications

import android.app.job.JobParameters
import android.app.job.JobService
import com.example.R
import com.example.data.UserPreferencesRepository
import com.example.domain.Announcement
import com.example.domain.Assignment
import com.example.domain.DEFAULT_CLASS_ID
import com.example.domain.ForumPost
import com.example.domain.Poll
import com.example.domain.ScheduleEntry
import com.example.domain.TaskProgress
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

class CelciusSyncJobService : JobService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onStartJob(params: JobParameters?): Boolean {
        val currentUser = Firebase.auth.currentUser
        if (currentUser == null) {
            jobFinished(params, false)
            return false
        }

        val uid = currentUser.uid
        val appContext = applicationContext
        val prefsRepository = UserPreferencesRepository(appContext)

        serviceScope.launch {
            try {
                val settings = prefsRepository.getNotificationSettings()
                if (!settings.notificationsEnabled) {
                    prefsRepository.recordBackgroundSyncStatus(System.currentTimeMillis(), "Notifikasi dimatikan")
                    return@launch
                }

                val databaseId = appContext.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)

                // Skip gracefully if the signed-in user hasn't claimed a class roster entry yet
                val claimDoc = db.collection("identity_claims").document(uid).get(Source.SERVER).await()
                if (!claimDoc.exists()) {
                    prefsRepository.recordBackgroundSyncStatus(System.currentTimeMillis(), "Belum klaim identitas")
                    return@launch
                }

                val announcements = db.collection("announcements")
                    .whereEqualTo("classId", DEFAULT_CLASS_ID)
                    .get(Source.SERVER)
                    .await()
                    .toObjects(Announcement::class.java)

                val assignments = db.collection("assignments")
                    .whereEqualTo("classId", DEFAULT_CLASS_ID)
                    .get(Source.SERVER)
                    .await()
                    .toObjects(Assignment::class.java)

                val progressMap = db.collection("users")
                    .document(uid)
                    .collection("task_progress")
                    .get(Source.SERVER)
                    .await()
                    .toObjects(TaskProgress::class.java)
                    .associate { it.assignmentId to it.statusEnum() }

                val schedules = db.collection("schedules")
                    .whereEqualTo("classId", DEFAULT_CLASS_ID)
                    .get(Source.SERVER)
                    .await()
                    .toObjects(ScheduleEntry::class.java)

                val polls = db.collection("polls")
                    .whereEqualTo("classId", DEFAULT_CLASS_ID)
                    .get(Source.SERVER)
                    .await()
                    .toObjects(Poll::class.java)

                val posts = if (settings.forumEnabled) {
                    db.collection("posts")
                        .whereEqualTo("classId", DEFAULT_CLASS_ID)
                        .get(Source.SERVER)
                        .await()
                        .toObjects(ForumPost::class.java)
                } else {
                    emptyList()
                }

                CelciusNotificationCoordinator.processSnapshot(
                    context = appContext,
                    prefsRepository = prefsRepository,
                    currentUid = uid,
                    announcements = announcements,
                    assignments = assignments,
                    progressMap = progressMap,
                    schedules = schedules,
                    polls = polls,
                    posts = posts
                )
                prefsRepository.recordBackgroundSyncStatus(System.currentTimeMillis(), "Sinkronisasi latar belakang berhasil")
            } catch (e: Exception) {
                runCatching {
                    prefsRepository.recordBackgroundSyncStatus(
                        System.currentTimeMillis(),
                        "Gagal sinkronisasi: ${e.localizedMessage ?: "jaringan tidak tersedia"}"
                    )
                }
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
