package com.example.notifications

import com.example.data.NotificationSettings
import com.example.data.NotificationWatermark
import com.example.domain.Announcement
import com.example.domain.Assignment
import com.example.domain.DomainRules
import com.example.domain.ForumPost
import com.example.domain.Poll
import com.example.domain.ScheduleEntry
import com.example.domain.TaskProgressStatus
import com.example.ui.screens.ROUTE_JADWAL
import com.example.ui.screens.ROUTE_KOMUNITAS
import com.example.ui.screens.ROUTE_PENGUMUMAN
import com.example.ui.screens.ROUTE_POLLING
import com.example.ui.screens.ROUTE_TUGAS
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

enum class NotificationCategory(val label: String) {
    ANNOUNCEMENT("Pengumuman"),
    ASSIGNMENT("Tugas Baru"),
    DEADLINE("Tenggat Tugas"),
    SCHEDULE("Jadwal Kuliah"),
    POLL("Polling Kelas"),
    FORUM("Forum Diskusi")
}

data class PendingPushNotification(
    val key: String,
    val notificationId: Int,
    val category: NotificationCategory,
    val title: String,
    val body: String,
    val targetRoute: String
)

data class ScheduledReminderSpec(
    val key: String,
    val requestCode: Int,
    val triggerAtMillis: Long,
    val category: NotificationCategory,
    val title: String,
    val body: String,
    val targetRoute: String
)

data class AppNotificationItem(
    val id: String,
    val category: NotificationCategory,
    val title: String,
    val subtitle: String,
    val timestampLabel: String,
    val targetRoute: String,
    val isUnread: Boolean,
    val sortEpochMillis: Long
)

object CelciusNotificationEvaluator {
    private val WIB_TIMEZONE: TimeZone = TimeZone.getTimeZone("Asia/Jakarta")
    private const val HOUR_MS = 3_600_000L
    private const val MINUTE_MS = 60_000L

    fun stableId(key: String): Int {
        val raw = key.hashCode()
        return if (raw == Int.MIN_VALUE) 1001 else abs(raw).coerceAtLeast(1001)
    }

    fun evaluateNewContentNotifications(
        currentUid: String,
        settings: NotificationSettings,
        watermark: NotificationWatermark,
        announcements: List<Announcement>,
        assignments: List<Assignment>,
        polls: List<Poll>,
        posts: List<ForumPost>,
        nowMillis: Long = System.currentTimeMillis()
    ): List<PendingPushNotification> {
        if (!settings.notificationsEnabled) return emptyList()
        if (watermark.baselineUid != currentUid) return emptyList()

        val result = mutableListOf<PendingPushNotification>()

        if (settings.announcementsEnabled) {
            announcements.filter {
                it.id.isNotBlank() &&
                    it.id !in watermark.seenAnnouncementIds &&
                    it.createdByUid != currentUid
            }.take(3).forEach { ann ->
                val key = "ann_${ann.id}"
                if (key !in watermark.firedKeys) {
                    val prefix = if (ann.pinned || ann.category == "penting") "Pengumuman Penting: " else "Pengumuman: "
                    result += PendingPushNotification(
                        key = key,
                        notificationId = stableId(key),
                        category = NotificationCategory.ANNOUNCEMENT,
                        title = "$prefix${ann.title}",
                        body = ann.body.take(140),
                        targetRoute = ROUTE_PENGUMUMAN
                    )
                }
            }
        }

        if (settings.assignmentsEnabled) {
            assignments.filter {
                it.id.isNotBlank() &&
                    it.id !in watermark.seenAssignmentIds &&
                    it.createdByUid != currentUid
            }.take(3).forEach { asg ->
                val key = "asg_new_${asg.id}"
                if (key !in watermark.firedKeys) {
                    result += PendingPushNotification(
                        key = key,
                        notificationId = stableId(key),
                        category = NotificationCategory.ASSIGNMENT,
                        title = "Tugas Baru: ${asg.course}",
                        body = "${asg.title} • Tenggat ${DomainRules.formatWibDateTime(asg.deadline)}",
                        targetRoute = ROUTE_TUGAS
                    )
                }
            }
        }

        if (settings.pollsEnabled) {
            polls.filter { poll ->
                val expired = poll.expiresAt?.toDate()?.time?.let { it <= nowMillis } == true
                poll.id.isNotBlank() &&
                    poll.id !in watermark.seenPollIds &&
                    poll.createdByUid != currentUid &&
                    !expired
            }.take(2).forEach { poll ->
                val key = "poll_${poll.id}"
                if (key !in watermark.firedKeys) {
                    result += PendingPushNotification(
                        key = key,
                        notificationId = stableId(key),
                        category = NotificationCategory.POLL,
                        title = "Polling Kelas Baru",
                        body = poll.question,
                        targetRoute = ROUTE_POLLING
                    )
                }
            }
        }

        if (settings.forumEnabled) {
            posts.filter { post ->
                post.id.isNotBlank() &&
                    !post.hidden &&
                    post.id !in watermark.seenPostIds &&
                    post.authorUid != currentUid
            }.take(2).forEach { post ->
                val key = "post_${post.id}"
                if (key !in watermark.firedKeys) {
                    result += PendingPushNotification(
                        key = key,
                        notificationId = stableId(key),
                        category = NotificationCategory.FORUM,
                        title = "Diskusi Forum: ${post.title}",
                        body = "${post.authorName}: ${post.body.take(120)}",
                        targetRoute = ROUTE_KOMUNITAS
                    )
                }
            }
        }

        return result
    }

    fun evaluateDueReminders(
        settings: NotificationSettings,
        firedKeys: Set<String>,
        assignments: List<Assignment>,
        progressMap: Map<String, TaskProgressStatus>,
        schedules: List<ScheduleEntry>,
        nowMillis: Long = System.currentTimeMillis()
    ): List<PendingPushNotification> {
        if (!settings.notificationsEnabled) return emptyList()
        val result = mutableListOf<PendingPushNotification>()

        if (settings.deadlineRemindersEnabled) {
            assignments.forEach { asg ->
                val deadlineMs = asg.deadline?.toDate()?.time ?: return@forEach
                if (progressMap[asg.id] == TaskProgressStatus.SELESAI) return@forEach
                val remaining = deadlineMs - nowMillis
                val reminder = when {
                    remaining in 1L..(3L * HOUR_MS) -> Triple(
                        "asg_3h_${asg.id}_$deadlineMs",
                        "Tenggat Tugas < 3 Jam!",
                        "${asg.course}: ${asg.title} (${DomainRules.formatWibDateTime(asg.deadline)})"
                    )
                    remaining in (3L * HOUR_MS + 1L)..(24L * HOUR_MS) -> Triple(
                        "asg_24h_${asg.id}_$deadlineMs",
                        "Pengingat Tugas (H-1 Hari)",
                        "${asg.course}: ${asg.title} jatuh tempo ${DomainRules.formatWibDateTime(asg.deadline)}"
                    )
                    remaining in (24L * HOUR_MS + 1L)..(48L * HOUR_MS) -> Triple(
                        "asg_2d_${asg.id}_$deadlineMs",
                        "Pengingat Tugas (H-2 Hari)",
                        "${asg.course}: ${asg.title} • Tenggat ${DomainRules.formatWibDateTime(asg.deadline)}"
                    )
                    remaining in (48L * HOUR_MS + 1L)..(72L * HOUR_MS) -> Triple(
                        "asg_3d_${asg.id}_$deadlineMs",
                        "Pengingat Tugas (H-3 Hari)",
                        "${asg.course}: ${asg.title} • Tenggat ${DomainRules.formatWibDateTime(asg.deadline)}"
                    )
                    else -> null
                }
                if (reminder != null && reminder.first !in firedKeys) {
                    result += PendingPushNotification(
                        key = reminder.first,
                        notificationId = stableId(reminder.first),
                        category = NotificationCategory.DEADLINE,
                        title = reminder.second,
                        body = reminder.third,
                        targetRoute = ROUTE_TUGAS
                    )
                }
            }
        }

        if (settings.scheduleRemindersEnabled) {
            val todayKey = wibDateKey(nowMillis)
            val todayIsoDow = wibIsoDayOfWeek(nowMillis)
            schedules.filter { it.dayOfWeek.toInt() == todayIsoDow }.forEach { entry ->
                val startMs = wibOccurrenceMillis(nowMillis, 0, entry.startMinutes.toInt())
                val remaining = startMs - nowMillis
                if (remaining in 1L..(30L * MINUTE_MS)) {
                    val key = "sch_${entry.id}_$todayKey"
                    if (key !in firedKeys) {
                        result += PendingPushNotification(
                            key = key,
                            notificationId = stableId(key),
                            category = NotificationCategory.SCHEDULE,
                            title = "Kuliah Sebentar Lagi (${entry.courseName})",
                            body = "Mulai ${DomainRules.formatMinutes(entry.startMinutes.toInt())} WIB di ${entry.room} (${entry.lecturer})",
                            targetRoute = ROUTE_JADWAL
                        )
                    }
                }
            }
        }

        return result
    }

    fun computeUpcomingAlarmSpecs(
        settings: NotificationSettings,
        firedKeys: Set<String>,
        assignments: List<Assignment>,
        progressMap: Map<String, TaskProgressStatus>,
        schedules: List<ScheduleEntry>,
        nowMillis: Long = System.currentTimeMillis()
    ): List<ScheduledReminderSpec> {
        if (!settings.notificationsEnabled) return emptyList()
        val deadlineHorizonMs = nowMillis + 96L * HOUR_MS
        val scheduleHorizonMs = nowMillis + 48L * HOUR_MS
        val specs = mutableListOf<ScheduledReminderSpec>()

        if (settings.deadlineRemindersEnabled) {
            assignments.forEach { asg ->
                val deadlineMs = asg.deadline?.toDate()?.time ?: return@forEach
                if (progressMap[asg.id] == TaskProgressStatus.SELESAI) return@forEach

                val milestones = listOf(
                    Triple(72L * HOUR_MS, "asg_3d", "Pengingat Tugas (H-3 Hari)"),
                    Triple(48L * HOUR_MS, "asg_2d", "Pengingat Tugas (H-2 Hari)"),
                    Triple(24L * HOUR_MS, "asg_24h", "Pengingat Tugas (H-1 Hari)"),
                    Triple(3L * HOUR_MS, "asg_3h", "Tenggat Tugas < 3 Jam!")
                )

                milestones.forEach { (offsetMs, prefix, title) ->
                    val triggerAt = deadlineMs - offsetMs
                    val key = "${prefix}_${asg.id}_$deadlineMs"
                    if (triggerAt in (nowMillis + 60_000L)..deadlineHorizonMs && key !in firedKeys) {
                        val body = if (prefix == "asg_3h") {
                            "${asg.course}: ${asg.title} (${DomainRules.formatWibDateTime(asg.deadline)})"
                        } else {
                            "${asg.course}: ${asg.title} • Tenggat ${DomainRules.formatWibDateTime(asg.deadline)}"
                        }
                        specs += ScheduledReminderSpec(
                            key = key,
                            requestCode = stableId(key),
                            triggerAtMillis = triggerAt,
                            category = NotificationCategory.DEADLINE,
                            title = title,
                            body = body,
                            targetRoute = ROUTE_TUGAS
                        )
                    }
                }
            }
        }

        if (settings.scheduleRemindersEnabled) {
            for (dayOffset in 0..2) {
                val targetDayMillis = nowMillis + dayOffset * 24L * HOUR_MS
                val isoDow = wibIsoDayOfWeek(targetDayMillis)
                val dateKey = wibDateKey(targetDayMillis)
                schedules.filter { it.dayOfWeek.toInt() == isoDow }.forEach { entry ->
                    val classStartMs = wibOccurrenceMillis(nowMillis, dayOffset, entry.startMinutes.toInt())
                    val triggerMs = classStartMs - 30L * MINUTE_MS
                    val key = "sch_${entry.id}_$dateKey"
                    if (triggerMs in (nowMillis + 60_000L)..scheduleHorizonMs && key !in firedKeys) {
                        specs += ScheduledReminderSpec(
                            key = key,
                            requestCode = stableId(key),
                            triggerAtMillis = triggerMs,
                            category = NotificationCategory.SCHEDULE,
                            title = "Kuliah 30 Menit Lagi (${entry.courseName})",
                            body = "Mulai ${DomainRules.formatMinutes(entry.startMinutes.toInt())} WIB di ${entry.room} (${entry.lecturer})",
                            targetRoute = ROUTE_JADWAL
                        )
                    }
                }
            }
        }

        return specs.sortedBy { it.triggerAtMillis }.take(40)
    }

    fun buildInboxItems(
        announcements: List<Announcement>,
        assignments: List<Assignment>,
        progressMap: Map<String, TaskProgressStatus>,
        schedules: List<ScheduleEntry>,
        polls: List<Poll>,
        posts: List<ForumPost>,
        readAlertIds: Set<String>,
        nowMillis: Long = System.currentTimeMillis()
    ): List<AppNotificationItem> {
        val items = mutableListOf<AppNotificationItem>()

        // 1. Upcoming deadlines (<= 72h / H-3 hari, not finished)
        assignments.forEach { asg ->
            val deadlineMs = asg.deadline?.toDate()?.time ?: return@forEach
            if (progressMap[asg.id] == TaskProgressStatus.SELESAI) return@forEach
            val delta = deadlineMs - nowMillis
            if (delta in 1L..(72L * HOUR_MS)) {
                val alertId = "inbox_asg_${asg.id}_$deadlineMs"
                val hoursLeft = (delta / HOUR_MS).coerceAtLeast(1L)
                val remainingText = if (hoursLeft < 24L) {
                    "$hoursLeft jam lagi"
                } else {
                    val days = hoursLeft / 24L
                    val remHours = hoursLeft % 24L
                    if (remHours == 0L) "$days hari lagi" else "$days hari $remHours jam lagi"
                }
                items += AppNotificationItem(
                    id = alertId,
                    category = NotificationCategory.DEADLINE,
                    title = "Tenggat Tugas ($remainingText): ${asg.title}",
                    subtitle = "${asg.course} • ${DomainRules.formatWibDateTime(asg.deadline)}",
                    timestampLabel = DomainRules.formatWibDateTime(asg.deadline),
                    targetRoute = ROUTE_TUGAS,
                    isUnread = alertId !in readAlertIds,
                    sortEpochMillis = nowMillis + (72L * HOUR_MS - delta)
                )
            }
        }

        // 2. Today's upcoming classes
        val todayIsoDow = wibIsoDayOfWeek(nowMillis)
        val todayKey = wibDateKey(nowMillis)
        schedules.filter { it.dayOfWeek.toInt() == todayIsoDow }.forEach { entry ->
            val endMs = wibOccurrenceMillis(nowMillis, 0, entry.endMinutes.toInt())
            if (endMs > nowMillis) {
                val alertId = "inbox_sch_${entry.id}_$todayKey"
                val startMs = wibOccurrenceMillis(nowMillis, 0, entry.startMinutes.toInt())
                val statusPrefix = if (startMs <= nowMillis) "Sedang berlangsung" else "Jadwal hari ini"
                items += AppNotificationItem(
                    id = alertId,
                    category = NotificationCategory.SCHEDULE,
                    title = "$statusPrefix: ${entry.courseName}",
                    subtitle = "${DomainRules.formatMinutes(entry.startMinutes.toInt())}–${DomainRules.formatMinutes(entry.endMinutes.toInt())} WIB • ${entry.room}",
                    timestampLabel = "Hari ini, ${DomainRules.formatMinutes(entry.startMinutes.toInt())} WIB",
                    targetRoute = ROUTE_JADWAL,
                    isUnread = alertId !in readAlertIds,
                    sortEpochMillis = startMs
                )
            }
        }

        // 3. Recent announcements (top 8)
        announcements.take(8).forEach { ann ->
            val alertId = "inbox_ann_${ann.id}"
            val tsMs = ann.createdAt?.toDate()?.time ?: nowMillis
            items += AppNotificationItem(
                id = alertId,
                category = NotificationCategory.ANNOUNCEMENT,
                title = if (ann.pinned) "📌 ${ann.title}" else ann.title,
                subtitle = ann.body,
                timestampLabel = DomainRules.formatWibDateTime(ann.createdAt),
                targetRoute = ROUTE_PENGUMUMAN,
                isUnread = alertId !in readAlertIds,
                sortEpochMillis = tsMs
            )
        }

        // 4. Active polls (top 5)
        polls.filter { it.expiresAt?.toDate()?.time?.let { t -> t > nowMillis } ?: true }
            .take(5)
            .forEach { poll ->
                val alertId = "inbox_poll_${poll.id}"
                val tsMs = poll.createdAt?.toDate()?.time ?: nowMillis
                items += AppNotificationItem(
                    id = alertId,
                    category = NotificationCategory.POLL,
                    title = "Polling: ${poll.question}",
                    subtitle = "${poll.options.size} pilihan • Dibuat oleh ${poll.createdByName}",
                    timestampLabel = DomainRules.formatWibDateTime(poll.createdAt),
                    targetRoute = ROUTE_POLLING,
                    isUnread = alertId !in readAlertIds,
                    sortEpochMillis = tsMs
                )
            }

        // 5. Recent forum posts (top 4)
        posts.filter { !it.hidden }.take(4).forEach { post ->
            val alertId = "inbox_post_${post.id}"
            val tsMs = post.createdAt?.toDate()?.time ?: nowMillis
            items += AppNotificationItem(
                id = alertId,
                category = NotificationCategory.FORUM,
                title = "Forum: ${post.title}",
                subtitle = "${post.authorName}: ${post.body}",
                timestampLabel = DomainRules.formatWibDateTime(post.createdAt),
                targetRoute = ROUTE_KOMUNITAS,
                isUnread = alertId !in readAlertIds,
                sortEpochMillis = tsMs
            )
        }

        return items.sortedByDescending { it.sortEpochMillis }
    }

    fun wibIsoDayOfWeek(epochMillis: Long): Int {
        val cal = Calendar.getInstance(WIB_TIMEZONE).apply { timeInMillis = epochMillis }
        return when (cal.get(Calendar.DAY_OF_WEEK)) {
            Calendar.MONDAY -> 1
            Calendar.TUESDAY -> 2
            Calendar.WEDNESDAY -> 3
            Calendar.THURSDAY -> 4
            Calendar.FRIDAY -> 5
            Calendar.SATURDAY -> 6
            Calendar.SUNDAY -> 7
            else -> 1
        }
    }

    fun wibDateKey(epochMillis: Long): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = WIB_TIMEZONE }
        return sdf.format(Date(epochMillis))
    }

    fun wibOccurrenceMillis(baseMillis: Long, dayOffset: Int, minutesOfDay: Int): Long {
        val cal = Calendar.getInstance(WIB_TIMEZONE).apply {
            timeInMillis = baseMillis
            add(Calendar.DAY_OF_YEAR, dayOffset)
            set(Calendar.HOUR_OF_DAY, minutesOfDay / 60)
            set(Calendar.MINUTE, minutesOfDay % 60)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }
}
