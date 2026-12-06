package com.example.domain

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

const val DEFAULT_CLASS_ID = "kelas_c"

enum class ClassRole(val id: String, val label: String) {
    KETUA("ketua", "Ketua Kelas"),
    WAKIL("wakil", "Wakil Ketua"),
    ADMIN("admin", "Admin Aplikasi"),
    SEKRETARIS("sekretaris", "Sekretaris"),
    BENDAHARA("bendahara", "Bendahara"),
    PDD("pdd", "PDD"),
    ANGGOTA("anggota", "Anggota");

    fun hasPermission(permission: Permission): Boolean = when (permission) {
        Permission.MANAGE_SCHEDULE -> this in setOf(KETUA, ADMIN, WAKIL, SEKRETARIS)
        Permission.MANAGE_ASSIGNMENTS -> this in setOf(KETUA, ADMIN, WAKIL, SEKRETARIS)
        Permission.MANAGE_ANNOUNCEMENTS -> this in setOf(KETUA, ADMIN, WAKIL, SEKRETARIS, PDD)
        Permission.MANAGE_MATERIALS -> this in setOf(KETUA, ADMIN, WAKIL, SEKRETARIS, PDD)
        Permission.MANAGE_DOCUMENTATION -> this in setOf(KETUA, ADMIN, WAKIL, PDD)
        Permission.CREATE_POLLS -> this in setOf(KETUA, ADMIN, WAKIL)
        Permission.MODERATE_FORUM -> this in setOf(KETUA, ADMIN, WAKIL)
        Permission.MANAGE_LEDGER -> this in setOf(KETUA, ADMIN, WAKIL, BENDAHARA)
        Permission.MANAGE_DUES -> this in setOf(KETUA, ADMIN, WAKIL, BENDAHARA)
        Permission.MANAGE_ROSTER_ROLES -> this in setOf(KETUA, ADMIN)
    }

    fun capabilityDescriptions(): List<String> = buildList {
        add("Membaca jadwal, tugas, pengumuman, materi, dokumentasi, kas, iuran, polling, forum, dan direktori")
        add("Mengatur progres tugas pribadi, memberi suara di polling, dan berdiskusi di forum")
        if (hasPermission(Permission.MANAGE_SCHEDULE)) add("Mengelola jadwal kuliah")
        if (hasPermission(Permission.MANAGE_ASSIGNMENTS)) add("Mengelola daftar tugas kelas")
        if (hasPermission(Permission.MANAGE_ANNOUNCEMENTS)) add("Membuat dan menyematkan pengumuman")
        if (hasPermission(Permission.MANAGE_MATERIALS)) add("Menambahkan tautan materi belajar")
        if (hasPermission(Permission.MANAGE_DOCUMENTATION)) add("Mengelola tautan dokumentasi Google Drive/Photos")
        if (hasPermission(Permission.CREATE_POLLS)) add("Membuat polling kelas")
        if (hasPermission(Permission.MODERATE_FORUM)) add("Memoderasi postingan & komentar forum")
        if (hasPermission(Permission.MANAGE_LEDGER)) add("Mencatat, membalik, dan menghapus entri kas (dengan audit)")
        if (hasPermission(Permission.MANAGE_DUES)) add("Menandai pembayaran iuran bulanan")
        if (hasPermission(Permission.MANAGE_ROSTER_ROLES)) add("Mengelola struktur daftar kelas, impor CSV, ubah peran, dan blokir akun")
    }

    companion object {
        fun fromRaw(raw: String?): ClassRole {
            val cleaned = raw?.trim()?.lowercase() ?: ""
            return entries.firstOrNull { it.id == cleaned } ?: ANGGOTA
        }

        fun parseStrict(raw: String?): ClassRole? {
            val cleaned = raw?.trim()?.lowercase() ?: ""
            return entries.firstOrNull { it.id == cleaned }
        }
    }
}

enum class Permission {
    MANAGE_SCHEDULE,
    MANAGE_ASSIGNMENTS,
    MANAGE_ANNOUNCEMENTS,
    MANAGE_MATERIALS,
    MANAGE_DOCUMENTATION,
    CREATE_POLLS,
    MODERATE_FORUM,
    MANAGE_LEDGER,
    MANAGE_DUES,
    MANAGE_ROSTER_ROLES
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

@Keep
@IgnoreExtraProperties
data class ClassConfig(
    @DocumentId val id: String = "",
    val classId: String = DEFAULT_CLASS_ID,
    val className: String = "Kelas C",
    val ownerUid: String = "",
    val firstAdminRosterId: String = "",
    val initialized: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class RosterEntry(
    @DocumentId val id: String = "",
    val classId: String = DEFAULT_CLASS_ID,
    val fullName: String = "",
    val normalisedName: String = "",
    val nimSuffix: String = "",
    val role: String = ClassRole.ANGGOTA.id,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun roleEnum(): ClassRole = ClassRole.fromRaw(role)
}

@Keep
@IgnoreExtraProperties
data class IdentityClaim(
    @DocumentId val id: String = "",
    val classId: String = DEFAULT_CLASS_ID,
    val userId: String = "",
    val rosterId: String = "",
    val claimedName: String = "",
    val claimedNimSuffix: String = "",
    @ServerTimestamp val claimedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class RosterClaim(
    @DocumentId val id: String = "",
    val classId: String = DEFAULT_CLASS_ID,
    val rosterId: String = "",
    val userId: String = "",
    @ServerTimestamp val claimedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BlockedUser(
    @DocumentId val id: String = "",
    val classId: String = DEFAULT_CLASS_ID,
    val userId: String = "",
    val rosterId: String = "",
    val reason: String = "",
    val blockedByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ClaimConflict(
    @DocumentId val id: String = "",
    val classId: String = DEFAULT_CLASS_ID,
    val rosterId: String = "",
    val rosterName: String = "",
    val attemptedByUid: String = "",
    val attemptedByEmail: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DirectoryMember(
    @DocumentId val id: String = "",
    val classId: String = DEFAULT_CLASS_ID,
    val rosterId: String = "",
    val fullName: String = "",
    val role: String = ClassRole.ANGGOTA.id,
    val claimedUid: String? = null,
    val optedIn: Boolean = false,
    val contactEmail: String? = null,
    val contactPhone: String? = null,
    val bio: String? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun roleEnum(): ClassRole = ClassRole.fromRaw(role)
}

@Keep
@IgnoreExtraProperties
data class ScheduleEntry(
    @DocumentId val id: String = "",
    val classId: String = DEFAULT_CLASS_ID,
    val courseName: String = "",
    val lecturer: String = "",
    val room: String = "",
    val dayOfWeek: Long = 1L,
    val startMinutes: Long = 480L,
    val endMinutes: Long = 600L,
    val createdByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Assignment(
    @DocumentId val id: String = "",
    val classId: String = DEFAULT_CLASS_ID,
    val course: String = "",
    val title: String = "",
    val description: String = "",
    val deadline: Timestamp? = null,
    val link: String? = null,
    val createdByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

enum class TaskProgressStatus(val code: String, val label: String) {
    BELUM_DIMULAI("BELUM_DIMULAI", "Belum dimulai"),
    SEDANG_DIKERJAKAN("SEDANG_DIKERJAKAN", "Sedang dikerjakan"),
    SELESAI("SELESAI", "Selesai");

    companion object {
        fun fromRaw(raw: String?): TaskProgressStatus {
            return entries.firstOrNull { it.code == raw } ?: BELUM_DIMULAI
        }
    }
}

@Keep
@IgnoreExtraProperties
data class TaskProgress(
    @DocumentId val id: String = "",
    val userId: String = "",
    val assignmentId: String = "",
    val status: String = TaskProgressStatus.BELUM_DIMULAI.code,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun statusEnum(): TaskProgressStatus = TaskProgressStatus.fromRaw(status)
}

enum class AnnouncementCategory(val code: String, val label: String) {
    UMUM("umum", "Umum"),
    AKADEMIK("akademik", "Akademik"),
    KEGIATAN("kegiatan", "Kegiatan"),
    KEUANGAN("keuangan", "Keuangan"),
    PENTING("penting", "Penting");

    companion object {
        fun fromRaw(raw: String?): AnnouncementCategory {
            val cleaned = raw?.trim()?.lowercase() ?: ""
            return entries.firstOrNull { it.code == cleaned } ?: UMUM
        }
    }
}

@Keep
@IgnoreExtraProperties
data class Announcement(
    @DocumentId val id: String = "",
    val classId: String = DEFAULT_CLASS_ID,
    val title: String = "",
    val body: String = "",
    val category: String = AnnouncementCategory.UMUM.code,
    val pinned: Boolean = false,
    val createdByUid: String = "",
    val createdByName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class LearningMaterial(
    @DocumentId val id: String = "",
    val classId: String = DEFAULT_CLASS_ID,
    val course: String = "",
    val title: String = "",
    val description: String = "",
    val link: String = "",
    val createdByUid: String = "",
    val createdByName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DocumentationItem(
    @DocumentId val id: String = "",
    val classId: String = DEFAULT_CLASS_ID,
    val title: String = "",
    val activityName: String = "",
    val activityDate: String = "",
    val link: String = "",
    val note: String? = null,
    val createdByUid: String = "",
    val createdByName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

enum class LedgerType(val code: String, val label: String) {
    INCOME("INCOME", "Pemasukan"),
    EXPENSE("EXPENSE", "Pengeluaran");

    companion object {
        fun fromRaw(raw: String?): LedgerType {
            return entries.firstOrNull { it.code == raw } ?: INCOME
        }
    }
}

@Keep
@IgnoreExtraProperties
data class LedgerEntry(
    @DocumentId val id: String = "",
    val classId: String = DEFAULT_CLASS_ID,
    val type: String = LedgerType.INCOME.code,
    val amount: Long = 0L,
    val category: String = "",
    val description: String = "",
    val entryDate: String = "",
    val entryMonth: String = "",
    val receiptUrl: String? = null,
    val createdByUid: String? = null,
    val createdByName: String = "",
    val reversalOf: String? = null,
    val reversedBy: String? = null,
    val reversalReason: String? = null,
    val iuranRosterId: String? = null,
    val iuranMonth: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun typeEnum(): LedgerType = LedgerType.fromRaw(type)
}

@Keep
@IgnoreExtraProperties
data class LedgerDeletionAudit(
    @DocumentId val id: String = "",
    val classId: String = DEFAULT_CLASS_ID,
    val deletedEntryId: String = "",
    val entryType: String = LedgerType.INCOME.code,
    val amount: Long = 0L,
    val category: String = "",
    val description: String = "",
    val entryDate: String = "",
    val reason: String = "",
    val deletedByUid: String = "",
    val deletedByName: String = "",
    @ServerTimestamp val deletedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class IuranLock(
    @DocumentId val id: String = "",
    val classId: String = DEFAULT_CLASS_ID,
    val rosterId: String = "",
    val iuranMonth: String = "",
    val ledgerEntryId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Poll(
    @DocumentId val id: String = "",
    val classId: String = DEFAULT_CLASS_ID,
    val question: String = "",
    val options: List<String> = emptyList(),
    val expiresAt: Timestamp? = null,
    val createdByUid: String = "",
    val createdByName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PollVote(
    @DocumentId val id: String = "",
    val classId: String = DEFAULT_CLASS_ID,
    val pollId: String = "",
    val optionId: String = "",
    val optionIndex: Long = 0L,
    val userId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ForumPost(
    @DocumentId val id: String = "",
    val classId: String = DEFAULT_CLASS_ID,
    val title: String = "",
    val body: String = "",
    val authorUid: String = "",
    val authorName: String = "",
    val authorRole: String = ClassRole.ANGGOTA.id,
    val hidden: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ForumComment(
    @DocumentId val id: String = "",
    val classId: String = DEFAULT_CLASS_ID,
    val postId: String = "",
    val body: String = "",
    val authorUid: String = "",
    val authorName: String = "",
    val authorRole: String = ClassRole.ANGGOTA.id,
    @ServerTimestamp val createdAt: Timestamp? = null
)

data class MonthlyCashSummary(
    val month: String,
    val label: String,
    val income: Long,
    val expense: Long
)

@Keep
@IgnoreExtraProperties
data class EmailWebhookConfig(
    @DocumentId val id: String = "",
    val classId: String = DEFAULT_CLASS_ID,
    val webhookUrl: String = "",
    val secret: String = "",
    val enabled: Boolean = false,
    val updatedByUid: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class EmailSubscription(
    @DocumentId val id: String = "",
    val classId: String = DEFAULT_CLASS_ID,
    val userId: String = "",
    val email: String = "",
    val fullName: String = "",
    val enabled: Boolean = true,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

