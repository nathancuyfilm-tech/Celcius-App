package com.example

import com.example.data.EmailNotificationRepository
import com.example.data.NotificationSettings
import com.example.data.NotificationWatermark
import com.example.domain.Announcement
import com.example.domain.Assignment
import com.example.domain.ClassRole
import com.example.domain.DomainRules
import com.example.domain.LedgerEntry
import com.example.domain.LedgerType
import com.example.domain.Permission
import com.example.domain.ScheduleEntry
import com.example.domain.TaskProgressStatus
import com.example.notifications.CelciusNotificationEvaluator
import com.example.notifications.NotificationCategory
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Date

class CelciusDomainTest {

    @Test
    fun `name normalisation strips punctuation and collapses whitespace`() {
        assertEquals("revaldi pratama putra", DomainRules.normaliseName("  Revaldi,   Pratama-Putra!! "))
    }

    @Test
    fun `whole word subset matching rejects partial word prefix like Reval vs Revaldi`() {
        val rosterNorm = DomainRules.normaliseName("Revaldi Pratama")
        assertFalse(DomainRules.matchesWholeWordSubset("Reval", rosterNorm))
        assertTrue(DomainRules.matchesWholeWordSubset("Revaldi", rosterNorm))
        assertTrue(DomainRules.matchesWholeWordSubset("Pratama Revaldi", rosterNorm))
        assertTrue(DomainRules.matchesWholeWordSubset("Ahmad Revaldi Pratama", rosterNorm))
    }

    @Test
    fun `nim suffix matching preserves leading zeros and accepts full nim`() {
        assertTrue(DomainRules.matchesNimSuffix("041", "041"))
        assertTrue(DomainRules.matchesNimSuffix("23081010041", "041"))
        assertFalse(DomainRules.matchesNimSuffix("41", "041"))
        assertFalse(DomainRules.matchesNimSuffix("042", "041"))
        assertFalse(DomainRules.matchesNimSuffix("041", ""))
    }

    @Test
    fun `bulk import parses multiple separators and skips header`() {
        val csv = """
            Nama | Akhiran NIM | Peran
            Siti Aminah | 041 | ketua
            Budi Santoso, 042, bendahara
            Rina Putri; 043; sekretaris
            Dian Kusuma	044	pdd
            Agus Wijaya =  = anggota
        """.trimIndent()

        val result = DomainRules.parseRosterBulkImport(csv)
        assertTrue(result.errors.isEmpty())
        assertEquals(5, result.rows.size)
        assertEquals("041", result.rows[0].nimSuffix)
        assertEquals(ClassRole.KETUA, result.rows[0].role)
        assertEquals(ClassRole.BENDAHARA, result.rows[1].role)
        assertEquals(ClassRole.SEKRETARIS, result.rows[2].role)
        assertEquals(ClassRole.PDD, result.rows[3].role)
        assertEquals("", result.rows[4].nimSuffix)
        assertEquals(ClassRole.ANGGOTA, result.rows[4].role)
    }

    @Test
    fun `bulk import flags unknown role and short nim`() {
        val csv = """
            Budi Santoso | 1 | ketua
            Siti Aminah | 041 | superuser
        """.trimIndent()
        val result = DomainRules.parseRosterBulkImport(csv)
        assertEquals(2, result.errors.size)
        assertEquals(0, result.rows.size)
    }

    @Test
    fun `schedule validation enforces end time after start and blocks room overlap`() {
        val existing = listOf(
            ScheduleEntry(
                id = "sch_1",
                courseName = "Algoritma",
                lecturer = "Dr. Andi",
                room = "Lab 301",
                dayOfWeek = 1L,
                startMinutes = 480L, // 08:00
                endMinutes = 600L    // 10:00
            )
        )

        // End <= Start rejected
        assertNotNull(DomainRules.validateScheduleOverlap(1, 600, 600, "Lab 301", existing))
        // Overlapping same room same day rejected
        assertNotNull(DomainRules.validateScheduleOverlap(1, 540, 660, "lab 301", existing))
        // Adjacent slot (10:00-12:00) same room allowed
        assertNull(DomainRules.validateScheduleOverlap(1, 600, 720, "Lab 301", existing))
        // Same time different room allowed
        assertNull(DomainRules.validateScheduleOverlap(1, 480, 600, "R. 202", existing))
        // Same room different day allowed
        assertNull(DomainRules.validateScheduleOverlap(2, 480, 600, "Lab 301", existing))
    }

    @Test
    fun `documentation url validation allows only official google hosts and rejects lookalikes`() {
        assertTrue(DomainRules.isAllowedGoogleDocUrl("https://drive.google.com/drive/folders/123"))
        assertTrue(DomainRules.isAllowedGoogleDocUrl("https://docs.google.com/document/d/abc"))
        assertTrue(DomainRules.isAllowedGoogleDocUrl("https://photos.google.com/share/xyz"))
        assertTrue(DomainRules.isAllowedGoogleDocUrl("https://photos.app.goo.gl/abc123"))
        assertTrue(DomainRules.isAllowedGoogleDocUrl("https://drive.app.goo.gl/xyz789"))

        assertFalse(DomainRules.isAllowedGoogleDocUrl("https://drive.google.com.evil.com/folder"))
        assertFalse(DomainRules.isAllowedGoogleDocUrl("http://drive.google.com/drive/folders/123"))
        assertFalse(DomainRules.isAllowedGoogleDocUrl("https://example.com/photos"))
    }

    @Test
    fun `ledger balance and csv export compute accurately`() {
        val entries = listOf(
            LedgerEntry(
                id = "1",
                type = LedgerType.INCOME.code,
                amount = 500_000L,
                category = "Iuran",
                description = "Iuran September",
                entryDate = "2026-09-10",
                entryMonth = "2026-09",
                createdByName = "Bendahara"
            ),
            LedgerEntry(
                id = "2",
                type = LedgerType.EXPENSE.code,
                amount = 150_000L,
                category = "Print",
                description = "Cetak \"Modul\"",
                entryDate = "2026-09-12",
                entryMonth = "2026-09",
                createdByName = "Bendahara"
            )
        )
        assertEquals(350_000L, DomainRules.computeLedgerBalance(entries))
        val csv = DomainRules.exportLedgerToCsv(entries)
        assertTrue(csv.contains("Tanggal,Bulan,Jenis,Kategori,Deskripsi,Nominal,Pembuat,Status"))
        assertTrue(csv.contains("\"Cetak \"\"Modul\"\"\""))
    }

    @Test
    fun `role permission matrix enforces strict boundaries across all 7 roles`() {
        assertTrue(ClassRole.KETUA.hasPermission(Permission.MANAGE_ROSTER_ROLES))
        assertTrue(ClassRole.ADMIN.hasPermission(Permission.MANAGE_ROSTER_ROLES))
        assertFalse(ClassRole.WAKIL.hasPermission(Permission.MANAGE_ROSTER_ROLES))

        assertTrue(ClassRole.BENDAHARA.hasPermission(Permission.MANAGE_LEDGER))
        assertTrue(ClassRole.BENDAHARA.hasPermission(Permission.MANAGE_DUES))
        assertFalse(ClassRole.BENDAHARA.hasPermission(Permission.MANAGE_SCHEDULE))
        assertFalse(ClassRole.BENDAHARA.hasPermission(Permission.MANAGE_ROSTER_ROLES))

        assertTrue(ClassRole.PDD.hasPermission(Permission.MANAGE_ANNOUNCEMENTS))
        assertTrue(ClassRole.PDD.hasPermission(Permission.MANAGE_MATERIALS))
        assertTrue(ClassRole.PDD.hasPermission(Permission.MANAGE_DOCUMENTATION))
        assertFalse(ClassRole.PDD.hasPermission(Permission.MANAGE_LEDGER))
        assertFalse(ClassRole.PDD.hasPermission(Permission.CREATE_POLLS))

        assertTrue(ClassRole.SEKRETARIS.hasPermission(Permission.MANAGE_SCHEDULE))
        assertTrue(ClassRole.SEKRETARIS.hasPermission(Permission.MANAGE_ASSIGNMENTS))
        assertFalse(ClassRole.SEKRETARIS.hasPermission(Permission.MANAGE_DOCUMENTATION))

        Permission.entries.forEach { perm ->
            assertFalse(ClassRole.ANGGOTA.hasPermission(perm))
        }
    }

    @Test
    fun `notification evaluator notifies only unseen content from other users`() {
        val watermark = NotificationWatermark(
            baselineUid = "uid_me",
            seenAnnouncementIds = setOf("ann_old")
        )
        val announcements = listOf(
            Announcement(id = "ann_old", title = "Lama", body = "Info lama", createdByUid = "uid_other"),
            Announcement(id = "ann_mine", title = "Punyamu", body = "Sendiri", createdByUid = "uid_me"),
            Announcement(id = "ann_new", title = "Jadwal UAS", body = "Cek ruang ujian", category = "penting", pinned = true, createdByUid = "uid_other")
        )
        val alerts = CelciusNotificationEvaluator.evaluateNewContentNotifications(
            currentUid = "uid_me",
            settings = NotificationSettings(),
            watermark = watermark,
            announcements = announcements,
            assignments = emptyList(),
            polls = emptyList(),
            posts = emptyList(),
            nowMillis = 1_700_000_000_000L
        )
        assertEquals(1, alerts.size)
        assertEquals("ann_ann_new", alerts.first().key)
        assertEquals(NotificationCategory.ANNOUNCEMENT, alerts.first().category)
    }

    @Test
    fun `deadline reminders skip finished tasks and trigger H-3d H-2d H-1d and 3h windows`() {
        val now = 1_700_000_000_000L
        val assignments = listOf(
            Assignment(id = "asg_done", course = "PBO", title = "Selesai", deadline = Timestamp(Date(now + 2 * 3600_000L))),
            Assignment(id = "asg_urgent", course = "Basdat", title = "ERD", deadline = Timestamp(Date(now + 2 * 3600_000L))),
            Assignment(id = "asg_h1", course = "Jarkom", title = "Subnetting", deadline = Timestamp(Date(now + 12 * 3600_000L))),
            Assignment(id = "asg_h2", course = "AI", title = "BFS", deadline = Timestamp(Date(now + 36 * 3600_000L))),
            Assignment(id = "asg_h3", course = "SO", title = "Scheduling", deadline = Timestamp(Date(now + 60 * 3600_000L)))
        )
        val progress = mapOf("asg_done" to TaskProgressStatus.SELESAI)

        val due = CelciusNotificationEvaluator.evaluateDueReminders(
            settings = NotificationSettings(),
            firedKeys = emptySet(),
            assignments = assignments,
            progressMap = progress,
            schedules = emptyList(),
            nowMillis = now
        )
        assertEquals(4, due.size)
        assertTrue(due.any { it.key.startsWith("asg_3h_asg_urgent_") })
        assertTrue(due.any { it.key.startsWith("asg_24h_asg_h1_") })
        assertTrue(due.any { it.key.startsWith("asg_2d_asg_h2_") })
        assertTrue(due.any { it.key.startsWith("asg_3d_asg_h3_") })

        val upcomingAlarms = CelciusNotificationEvaluator.computeUpcomingAlarmSpecs(
            settings = NotificationSettings(),
            firedKeys = emptySet(),
            assignments = listOf(assignments.last()),
            progressMap = emptyMap(),
            schedules = emptyList(),
            nowMillis = now
        )
        assertEquals(3, upcomingAlarms.size)
        assertTrue(upcomingAlarms.any { it.key.startsWith("asg_2d_asg_h3_") })
        assertTrue(upcomingAlarms.any { it.key.startsWith("asg_24h_asg_h3_") })
        assertTrue(upcomingAlarms.any { it.key.startsWith("asg_3h_asg_h3_") })
    }

    @Test
    fun `email notification helpers validate addresses and embed escaped secret in apps script`() {
        assertTrue(EmailNotificationRepository.isValidEmailAddress("mahasiswa.kelas@gmail.com"))
        assertFalse(EmailNotificationRepository.isValidEmailAddress("bukan-email"))
        assertFalse(EmailNotificationRepository.isValidEmailAddress("  "))
        assertFalse(EmailNotificationRepository.isValidEmailAddress(null))

        val script = EmailNotificationRepository.buildAppsScriptTemplate("kunci\"rahasia")
        assertTrue(script.contains("function doPost(e)"))
        assertTrue(script.contains("MailApp.sendEmail"))
        assertTrue(script.contains("bcc: chunk.join(\",\")"))
        assertTrue(script.contains("EXPECTED_SECRET = \"kunci\\\"rahasia\""))
    }
}

