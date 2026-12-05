package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.celciusDataStore by preferencesDataStore(name = "celcius_prefs")

data class NotificationSettings(
    val notificationsEnabled: Boolean = true,
    val announcementsEnabled: Boolean = true,
    val assignmentsEnabled: Boolean = true,
    val deadlineRemindersEnabled: Boolean = true,
    val scheduleRemindersEnabled: Boolean = true,
    val pollsEnabled: Boolean = true,
    val forumEnabled: Boolean = false
)

data class NotificationWatermark(
    val baselineUid: String = "",
    val seenAnnouncementIds: Set<String> = emptySet(),
    val seenAssignmentIds: Set<String> = emptySet(),
    val seenPollIds: Set<String> = emptySet(),
    val seenPostIds: Set<String> = emptySet(),
    val firedKeys: Set<String> = emptySet(),
    val readAlertIds: Set<String> = emptySet()
)

class UserPreferencesRepository(private val context: Context) {
    private val defaultIuranKey = longPreferencesKey("default_iuran_amount")

    private val notifEnabledKey = booleanPreferencesKey("notif_enabled")
    private val notifAnnouncementsKey = booleanPreferencesKey("notif_announcements")
    private val notifAssignmentsKey = booleanPreferencesKey("notif_assignments")
    private val notifDeadlineRemindersKey = booleanPreferencesKey("notif_deadline_reminders")
    private val notifScheduleRemindersKey = booleanPreferencesKey("notif_schedule_reminders")
    private val notifPollsKey = booleanPreferencesKey("notif_polls")
    private val notifForumKey = booleanPreferencesKey("notif_forum")
    private val notifPermissionPromptedKey = booleanPreferencesKey("notif_permission_prompted")

    private val baselineUidKey = stringPreferencesKey("notif_baseline_uid")
    private val seenAnnouncementsKey = stringSetPreferencesKey("notif_seen_announcements")
    private val seenAssignmentsKey = stringSetPreferencesKey("notif_seen_assignments")
    private val seenPollsKey = stringSetPreferencesKey("notif_seen_polls")
    private val seenPostsKey = stringSetPreferencesKey("notif_seen_posts")
    private val firedKeysKey = stringSetPreferencesKey("notif_fired_keys")
    private val readAlertsKey = stringSetPreferencesKey("notif_read_alerts")
    private val lastSyncMillisKey = longPreferencesKey("notif_last_sync_millis")
    private val lastSyncStatusKey = stringPreferencesKey("notif_last_sync_status")

    val defaultIuranAmount: Flow<Long> = context.celciusDataStore.data.map { prefs ->
        prefs[defaultIuranKey] ?: 20000L
    }

    val lastBackgroundSync: Flow<Pair<Long, String>> = context.celciusDataStore.data.map { prefs ->
        (prefs[lastSyncMillisKey] ?: 0L) to prefs[lastSyncStatusKey].orEmpty()
    }

    suspend fun recordBackgroundSyncStatus(timestampMillis: Long, status: String) {
        context.celciusDataStore.edit { prefs ->
            prefs[lastSyncMillisKey] = timestampMillis
            prefs[lastSyncStatusKey] = status
        }
    }

    val notificationSettings: Flow<NotificationSettings> = context.celciusDataStore.data.map { prefs ->
        NotificationSettings(
            notificationsEnabled = prefs[notifEnabledKey] ?: true,
            announcementsEnabled = prefs[notifAnnouncementsKey] ?: true,
            assignmentsEnabled = prefs[notifAssignmentsKey] ?: true,
            deadlineRemindersEnabled = prefs[notifDeadlineRemindersKey] ?: true,
            scheduleRemindersEnabled = prefs[notifScheduleRemindersKey] ?: true,
            pollsEnabled = prefs[notifPollsKey] ?: true,
            forumEnabled = prefs[notifForumKey] ?: false
        )
    }

    val readAlertIds: Flow<Set<String>> = context.celciusDataStore.data.map { prefs ->
        prefs[readAlertsKey] ?: emptySet()
    }

    val notificationPermissionPrompted: Flow<Boolean> = context.celciusDataStore.data.map { prefs ->
        prefs[notifPermissionPromptedKey] ?: false
    }

    suspend fun getNotificationSettings(): NotificationSettings = notificationSettings.first()

    suspend fun getWatermark(): NotificationWatermark {
        val prefs = context.celciusDataStore.data.first()
        return NotificationWatermark(
            baselineUid = prefs[baselineUidKey].orEmpty(),
            seenAnnouncementIds = prefs[seenAnnouncementsKey] ?: emptySet(),
            seenAssignmentIds = prefs[seenAssignmentsKey] ?: emptySet(),
            seenPollIds = prefs[seenPollsKey] ?: emptySet(),
            seenPostIds = prefs[seenPostsKey] ?: emptySet(),
            firedKeys = prefs[firedKeysKey] ?: emptySet(),
            readAlertIds = prefs[readAlertsKey] ?: emptySet()
        )
    }

    suspend fun setDefaultIuranAmount(amount: Long) {
        if (amount <= 0L) return
        context.celciusDataStore.edit { prefs ->
            prefs[defaultIuranKey] = amount
        }
    }

    suspend fun updateNotificationSettings(transform: (NotificationSettings) -> NotificationSettings) {
        context.celciusDataStore.edit { prefs ->
            val current = NotificationSettings(
                notificationsEnabled = prefs[notifEnabledKey] ?: true,
                announcementsEnabled = prefs[notifAnnouncementsKey] ?: true,
                assignmentsEnabled = prefs[notifAssignmentsKey] ?: true,
                deadlineRemindersEnabled = prefs[notifDeadlineRemindersKey] ?: true,
                scheduleRemindersEnabled = prefs[notifScheduleRemindersKey] ?: true,
                pollsEnabled = prefs[notifPollsKey] ?: true,
                forumEnabled = prefs[notifForumKey] ?: false
            )
            val updated = transform(current)
            prefs[notifEnabledKey] = updated.notificationsEnabled
            prefs[notifAnnouncementsKey] = updated.announcementsEnabled
            prefs[notifAssignmentsKey] = updated.assignmentsEnabled
            prefs[notifDeadlineRemindersKey] = updated.deadlineRemindersEnabled
            prefs[notifScheduleRemindersKey] = updated.scheduleRemindersEnabled
            prefs[notifPollsKey] = updated.pollsEnabled
            prefs[notifForumKey] = updated.forumEnabled
        }
    }

    suspend fun setNotificationPermissionPrompted(prompted: Boolean = true) {
        context.celciusDataStore.edit { prefs ->
            prefs[notifPermissionPromptedKey] = prompted
        }
    }

    suspend fun updateWatermark(
        uid: String,
        announcementIds: Set<String>,
        assignmentIds: Set<String>,
        pollIds: Set<String>,
        postIds: Set<String>,
        newlyFiredKeys: Set<String> = emptySet()
    ) {
        context.celciusDataStore.edit { prefs ->
            val isSameUser = prefs[baselineUidKey] == uid
            prefs[baselineUidKey] = uid
            prefs[seenAnnouncementsKey] = announcementIds.takeLastSet(200)
            prefs[seenAssignmentsKey] = assignmentIds.takeLastSet(200)
            prefs[seenPollsKey] = pollIds.takeLastSet(200)
            prefs[seenPostsKey] = postIds.takeLastSet(200)
            val existingFired = if (isSameUser) (prefs[firedKeysKey] ?: emptySet()) else emptySet()
            prefs[firedKeysKey] = (existingFired + newlyFiredKeys).takeLastSet(250)
        }
    }

    suspend fun recordFiredKeys(keys: Set<String>) {
        if (keys.isEmpty()) return
        context.celciusDataStore.edit { prefs ->
            val existing = prefs[firedKeysKey] ?: emptySet()
            prefs[firedKeysKey] = (existing + keys).takeLastSet(250)
        }
    }

    suspend fun markAlertsRead(ids: Collection<String>) {
        if (ids.isEmpty()) return
        context.celciusDataStore.edit { prefs ->
            val existing = prefs[readAlertsKey] ?: emptySet()
            prefs[readAlertsKey] = (existing + ids).takeLastSet(300)
        }
    }

    suspend fun clearNotificationState() {
        context.celciusDataStore.edit { prefs ->
            prefs.remove(baselineUidKey)
            prefs.remove(seenAnnouncementsKey)
            prefs.remove(seenAssignmentsKey)
            prefs.remove(seenPollsKey)
            prefs.remove(seenPostsKey)
            prefs.remove(firedKeysKey)
            prefs.remove(readAlertsKey)
        }
    }

    private fun Set<String>.takeLastSet(limit: Int): Set<String> {
        return if (size <= limit) this else toList().takeLast(limit).toSet()
    }
}
