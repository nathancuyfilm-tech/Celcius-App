package com.example.notifications

import android.content.Context
import com.example.data.UserPreferencesRepository
import com.example.domain.Announcement
import com.example.domain.Assignment
import com.example.domain.ForumPost
import com.example.domain.Poll
import com.example.domain.ScheduleEntry
import com.example.domain.TaskProgressStatus
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

object CelciusNotificationCoordinator {
    private val syncMutex = Mutex()

    suspend fun processSnapshot(
        context: Context,
        prefsRepository: UserPreferencesRepository,
        currentUid: String,
        announcements: List<Announcement>,
        assignments: List<Assignment>,
        progressMap: Map<String, TaskProgressStatus>,
        schedules: List<ScheduleEntry>,
        polls: List<Poll>,
        posts: List<ForumPost>,
        nowMillis: Long = System.currentTimeMillis()
    ) = syncMutex.withLock {
        val settings = prefsRepository.getNotificationSettings()
        val watermark = prefsRepository.getWatermark()

        val annIds = announcements.mapNotNull { it.id.takeIf(String::isNotBlank) }.toSet()
        val asgIds = assignments.mapNotNull { it.id.takeIf(String::isNotBlank) }.toSet()
        val pollIds = polls.mapNotNull { it.id.takeIf(String::isNotBlank) }.toSet()
        val postIds = posts.mapNotNull { it.id.takeIf(String::isNotBlank) }.toSet()

        if (watermark.baselineUid != currentUid) {
            // Establish silent initial baseline so existing history does not flood the user
            prefsRepository.updateWatermark(
                uid = currentUid,
                announcementIds = annIds,
                assignmentIds = asgIds,
                pollIds = pollIds,
                postIds = postIds
            )
            val alarmSpecs = CelciusNotificationEvaluator.computeUpcomingAlarmSpecs(
                settings = settings,
                firedKeys = emptySet(),
                assignments = assignments,
                progressMap = progressMap,
                schedules = schedules,
                nowMillis = nowMillis
            )
            CelciusBackgroundScheduler.scheduleLocalReminders(context, alarmSpecs)
            return@withLock
        }

        val newContentAlerts = CelciusNotificationEvaluator.evaluateNewContentNotifications(
            currentUid = currentUid,
            settings = settings,
            watermark = watermark,
            announcements = announcements,
            assignments = assignments,
            polls = polls,
            posts = posts,
            nowMillis = nowMillis
        )

        val dueReminderAlerts = CelciusNotificationEvaluator.evaluateDueReminders(
            settings = settings,
            firedKeys = watermark.firedKeys,
            assignments = assignments,
            progressMap = progressMap,
            schedules = schedules,
            nowMillis = nowMillis
        )

        val allToDispatch = (newContentAlerts + dueReminderAlerts).distinctBy { it.key }
        val firedNow = mutableSetOf<String>()
        allToDispatch.forEach { alert ->
            val displayed = CelciusNotificationHelper.showNotification(
                context = context,
                notificationId = alert.notificationId,
                category = alert.category,
                title = alert.title,
                body = alert.body,
                targetRoute = alert.targetRoute
            )
            if (displayed) {
                firedNow += alert.key
            }
        }

        prefsRepository.updateWatermark(
            uid = currentUid,
            announcementIds = watermark.seenAnnouncementIds + annIds,
            assignmentIds = watermark.seenAssignmentIds + asgIds,
            pollIds = watermark.seenPollIds + pollIds,
            postIds = watermark.seenPostIds + postIds,
            newlyFiredKeys = firedNow
        )

        val updatedFired = watermark.firedKeys + firedNow
        val alarmSpecs = CelciusNotificationEvaluator.computeUpcomingAlarmSpecs(
            settings = settings,
            firedKeys = updatedFired,
            assignments = assignments,
            progressMap = progressMap,
            schedules = schedules,
            nowMillis = nowMillis
        )
        CelciusBackgroundScheduler.scheduleLocalReminders(context, alarmSpecs)
    }
}
