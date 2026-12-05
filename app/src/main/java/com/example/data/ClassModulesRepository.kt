package com.example.data

import com.example.domain.Announcement
import com.example.domain.AnnouncementCategory
import com.example.domain.Assignment
import com.example.domain.ClassRole
import com.example.domain.DEFAULT_CLASS_ID
import com.example.domain.DirectoryMember
import com.example.domain.DocumentationItem
import com.example.domain.DomainRules
import com.example.domain.ForumComment
import com.example.domain.ForumPost
import com.example.domain.IuranLock
import com.example.domain.LearningMaterial
import com.example.domain.LedgerDeletionAudit
import com.example.domain.LedgerEntry
import com.example.domain.LedgerType
import com.example.domain.Poll
import com.example.domain.PollVote
import com.example.domain.ScheduleEntry
import com.example.domain.TaskProgress
import com.example.domain.TaskProgressStatus
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class ClassModulesRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("Pengguna harus masuk dengan Google terlebih dahulu.")
    }

    private inline fun <reified T> observeClassCollection(
        collection: String,
        crossinline sort: (List<T>) -> List<T>
    ): Flow<List<T>> = flow {
        val uid = requireUserId()
        val query = db.collection(collection).whereEqualTo("classId", DEFAULT_CLASS_ID)
        emitAll(
            query.snapshots()
                .map { snap ->
                    sort(snap.toObjects(T::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE))
                }
                .catch { error ->
                    val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fe == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) handleFirestoreError(fe ?: error, OperationType.LIST, collection)
                    throw error
                }
        )
    }

    fun observeDirectory(): Flow<List<DirectoryMember>> =
        observeClassCollection("directory") { list -> list.sortedBy { it.fullName.lowercase() } }

    fun observeSchedules(): Flow<List<ScheduleEntry>> =
        observeClassCollection("schedules") { list ->
            list.sortedWith(compareBy<ScheduleEntry> { it.dayOfWeek }.thenBy { it.startMinutes })
        }

    fun observeAssignments(): Flow<List<Assignment>> =
        observeClassCollection("assignments") { list ->
            list.sortedBy { it.deadline ?: Timestamp(Long.MAX_VALUE / 1000, 0) }
        }

    fun observeMyTaskProgress(userId: String): Flow<Map<String, TaskProgressStatus>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Akses progres tugas pengguna lain tidak diizinkan." }
        val col = db.collection("users").document(userId).collection("task_progress")
        emitAll(
            col.snapshots()
                .map { snap ->
                    snap.toObjects(TaskProgress::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .associate { it.assignmentId to it.statusEnum() }
                }
                .catch { error ->
                    val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fe == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) handleFirestoreError(fe ?: error, OperationType.LIST, col.path)
                    throw error
                }
        )
    }

    fun observeAnnouncements(): Flow<List<Announcement>> =
        observeClassCollection("announcements") { list ->
            list.sortedWith(
                compareByDescending<Announcement> { it.pinned }
                    .thenByDescending { it.createdAt ?: Timestamp(0, 0) }
            )
        }

    fun observeMaterials(): Flow<List<LearningMaterial>> =
        observeClassCollection("materials") { list ->
            list.sortedWith(compareBy<LearningMaterial> { it.course.lowercase() }.thenBy { it.title.lowercase() })
        }

    fun observeDocumentation(): Flow<List<DocumentationItem>> =
        observeClassCollection("documentation") { list ->
            list.sortedByDescending { it.activityDate }
        }

    fun observeLedger(): Flow<List<LedgerEntry>> =
        observeClassCollection("ledger") { list ->
            list.sortedWith(
                compareByDescending<LedgerEntry> { it.entryDate }
                    .thenByDescending { it.createdAt ?: Timestamp(0, 0) }
            )
        }

    fun observeLedgerDeletions(): Flow<List<LedgerDeletionAudit>> =
        observeClassCollection("ledger_deletions") { list ->
            list.sortedByDescending { it.deletedAt ?: Timestamp(0, 0) }
        }

    fun observeIuranLocks(): Flow<List<IuranLock>> =
        observeClassCollection("iuran_locks") { it }

    fun observePolls(): Flow<List<Poll>> =
        observeClassCollection("polls") { list ->
            list.sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
        }

    fun observePollVotes(pollId: String): Flow<List<PollVote>> = flow {
        val uid = requireUserId()
        val query = db.collection("polls").document(pollId).collection("votes")
            .whereEqualTo("classId", DEFAULT_CLASS_ID)
        emitAll(
            query.snapshots()
                .map { snap -> snap.toObjects(PollVote::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fe == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) handleFirestoreError(fe ?: error, OperationType.LIST, "polls/$pollId/votes")
                    throw error
                }
        )
    }

    fun observePosts(): Flow<List<ForumPost>> =
        observeClassCollection("posts") { list ->
            list.sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
        }

    fun observeComments(postId: String): Flow<List<ForumComment>> = flow {
        val uid = requireUserId()
        val query = db.collection("posts").document(postId).collection("comments")
            .whereEqualTo("classId", DEFAULT_CLASS_ID)
        emitAll(
            query.snapshots()
                .map { snap ->
                    snap.toObjects(ForumComment::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fe == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) handleFirestoreError(fe ?: error, OperationType.LIST, "posts/$postId/comments")
                    throw error
                }
        )
    }

    // --- Mutations ---

    suspend fun saveSchedule(
        existingId: String?,
        courseName: String,
        lecturer: String,
        room: String,
        dayOfWeek: Int,
        startMinutes: Int,
        endMinutes: Int,
        currentSchedules: List<ScheduleEntry>
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            require(courseName.trim().length >= 2) { "Nama mata kuliah minimal 2 karakter." }
            require(lecturer.trim().length >= 2) { "Nama dosen minimal 2 karakter." }
            val overlap = DomainRules.validateScheduleOverlap(
                dayOfWeek = dayOfWeek,
                startMinutes = startMinutes,
                endMinutes = endMinutes,
                room = room,
                existing = currentSchedules,
                excludeId = existingId
            )
            require(overlap == null) { overlap ?: "Jadwal bentrok." }

            if (existingId.isNullOrBlank()) {
                val id = "sch_${UUID.randomUUID().toString().replace("-", "").take(12)}"
                db.collection("schedules").document(id).set(
                    mapOf(
                        "classId" to DEFAULT_CLASS_ID,
                        "courseName" to courseName.trim(),
                        "lecturer" to lecturer.trim(),
                        "room" to room.trim(),
                        "dayOfWeek" to dayOfWeek,
                        "startMinutes" to startMinutes,
                        "endMinutes" to endMinutes,
                        "createdByUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                db.collection("schedules").document(existingId).update(
                    mapOf(
                        "courseName" to courseName.trim(),
                        "lecturer" to lecturer.trim(),
                        "room" to room.trim(),
                        "dayOfWeek" to dayOfWeek,
                        "startMinutes" to startMinutes,
                        "endMinutes" to endMinutes,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "schedules")
            Result.failure(Exception(unwrapFirestoreMessage(e, "Gagal menyimpan jadwal.")))
        }
    }

    suspend fun deleteSchedule(scheduleId: String): Result<Unit> {
        return try {
            requireUserId()
            db.collection("schedules").document(scheduleId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "schedules/$scheduleId")
            Result.failure(Exception(unwrapFirestoreMessage(e, "Gagal menghapus jadwal.")))
        }
    }

    suspend fun saveAssignment(
        existingId: String?,
        course: String,
        title: String,
        description: String,
        deadline: Timestamp,
        link: String?
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            require(course.trim().length >= 2) { "Mata kuliah minimal 2 karakter." }
            require(title.trim().length >= 2) { "Judul tugas minimal 2 karakter." }
            val cleanLink = link?.trim()?.takeIf { it.isNotEmpty() }
            if (cleanLink != null) {
                require(DomainRules.isValidHttpsUrl(cleanLink)) { "Tautan tugas harus diawali https://." }
            }

            if (existingId.isNullOrBlank()) {
                val id = "asg_${UUID.randomUUID().toString().replace("-", "").take(12)}"
                val payload = mutableMapOf<String, Any>(
                    "classId" to DEFAULT_CLASS_ID,
                    "course" to course.trim(),
                    "title" to title.trim(),
                    "description" to description.trim(),
                    "deadline" to deadline,
                    "createdByUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (cleanLink != null) payload["link"] = cleanLink
                db.collection("assignments").document(id).set(payload).await()
            } else {
                val payload = mutableMapOf<String, Any>(
                    "course" to course.trim(),
                    "title" to title.trim(),
                    "description" to description.trim(),
                    "deadline" to deadline,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (cleanLink != null) {
                    payload["link"] = cleanLink
                } else {
                    payload["link"] = FieldValue.delete()
                }
                db.collection("assignments").document(existingId).update(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "assignments")
            Result.failure(Exception(unwrapFirestoreMessage(e, "Gagal menyimpan tugas.")))
        }
    }

    suspend fun deleteAssignment(assignmentId: String): Result<Unit> {
        return try {
            requireUserId()
            db.collection("assignments").document(assignmentId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "assignments/$assignmentId")
            Result.failure(Exception(unwrapFirestoreMessage(e, "Gagal menghapus tugas.")))
        }
    }

    suspend fun setTaskStatus(assignmentId: String, status: TaskProgressStatus): Result<Unit> {
        return try {
            val uid = requireUserId()
            db.collection("users").document(uid)
                .collection("task_progress").document(assignmentId)
                .set(
                    mapOf(
                        "userId" to uid,
                        "assignmentId" to assignmentId,
                        "status" to status.code,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "task_progress/$assignmentId")
            Result.failure(Exception(unwrapFirestoreMessage(e, "Gagal memperbarui progres tugas.")))
        }
    }

    suspend fun saveAnnouncement(
        existingId: String?,
        title: String,
        body: String,
        category: AnnouncementCategory,
        pinned: Boolean,
        creatorName: String
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            require(title.trim().length >= 2) { "Judul pengumuman minimal 2 karakter." }
            require(body.trim().length >= 2) { "Isi pengumuman minimal 2 karakter." }

            if (existingId.isNullOrBlank()) {
                val id = "ann_${UUID.randomUUID().toString().replace("-", "").take(12)}"
                db.collection("announcements").document(id).set(
                    mapOf(
                        "classId" to DEFAULT_CLASS_ID,
                        "title" to title.trim(),
                        "body" to body.trim(),
                        "category" to category.code,
                        "pinned" to pinned,
                        "createdByUid" to uid,
                        "createdByName" to creatorName,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                db.collection("announcements").document(existingId).update(
                    mapOf(
                        "title" to title.trim(),
                        "body" to body.trim(),
                        "category" to category.code,
                        "pinned" to pinned,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "announcements")
            Result.failure(Exception(unwrapFirestoreMessage(e, "Gagal menyimpan pengumuman.")))
        }
    }

    suspend fun deleteAnnouncement(announcementId: String): Result<Unit> {
        return try {
            requireUserId()
            db.collection("announcements").document(announcementId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "announcements/$announcementId")
            Result.failure(Exception(unwrapFirestoreMessage(e, "Gagal menghapus pengumuman.")))
        }
    }

    suspend fun saveMaterial(
        existingId: String?,
        course: String,
        title: String,
        description: String,
        link: String,
        creatorName: String
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            require(course.trim().length >= 2) { "Mata kuliah minimal 2 karakter." }
            require(title.trim().length >= 2) { "Judul materi minimal 2 karakter." }
            require(DomainRules.isValidHttpsUrl(link)) { "Tautan materi wajib menggunakan https://." }

            if (existingId.isNullOrBlank()) {
                val id = "mat_${UUID.randomUUID().toString().replace("-", "").take(12)}"
                db.collection("materials").document(id).set(
                    mapOf(
                        "classId" to DEFAULT_CLASS_ID,
                        "course" to course.trim(),
                        "title" to title.trim(),
                        "description" to description.trim(),
                        "link" to link.trim(),
                        "createdByUid" to uid,
                        "createdByName" to creatorName,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                db.collection("materials").document(existingId).update(
                    mapOf(
                        "course" to course.trim(),
                        "title" to title.trim(),
                        "description" to description.trim(),
                        "link" to link.trim(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "materials")
            Result.failure(Exception(unwrapFirestoreMessage(e, "Gagal menyimpan materi.")))
        }
    }

    suspend fun deleteMaterial(materialId: String): Result<Unit> {
        return try {
            requireUserId()
            db.collection("materials").document(materialId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "materials/$materialId")
            Result.failure(Exception(unwrapFirestoreMessage(e, "Gagal menghapus materi.")))
        }
    }

    suspend fun saveDocumentation(
        existingId: String?,
        title: String,
        activityName: String,
        activityDate: String,
        link: String,
        note: String?,
        creatorName: String
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            require(title.trim().length >= 2) { "Judul dokumentasi minimal 2 karakter." }
            require(activityName.trim().length >= 2) { "Nama kegiatan minimal 2 karakter." }
            require(activityDate.matches(Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$"))) { "Tanggal harus format YYYY-MM-DD." }
            require(DomainRules.isAllowedGoogleDocUrl(link)) {
                "Tautan harus berupa HTTPS resmi Google Drive, Docs, atau Google Photos."
            }

            val cleanNote = note?.trim()?.takeIf { it.isNotEmpty() }
            if (existingId.isNullOrBlank()) {
                val id = "doc_${UUID.randomUUID().toString().replace("-", "").take(12)}"
                val payload = mutableMapOf<String, Any>(
                    "classId" to DEFAULT_CLASS_ID,
                    "title" to title.trim(),
                    "activityName" to activityName.trim(),
                    "activityDate" to activityDate.trim(),
                    "link" to link.trim(),
                    "createdByUid" to uid,
                    "createdByName" to creatorName,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (cleanNote != null) payload["note"] = cleanNote
                db.collection("documentation").document(id).set(payload).await()
            } else {
                val payload = mutableMapOf<String, Any>(
                    "title" to title.trim(),
                    "activityName" to activityName.trim(),
                    "activityDate" to activityDate.trim(),
                    "link" to link.trim(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (cleanNote != null) {
                    payload["note"] = cleanNote
                } else {
                    payload["note"] = FieldValue.delete()
                }
                db.collection("documentation").document(existingId).update(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "documentation")
            Result.failure(Exception(unwrapFirestoreMessage(e, "Gagal menyimpan dokumentasi.")))
        }
    }

    suspend fun deleteDocumentation(docId: String): Result<Unit> {
        return try {
            requireUserId()
            db.collection("documentation").document(docId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "documentation/$docId")
            Result.failure(Exception(unwrapFirestoreMessage(e, "Gagal menghapus dokumentasi.")))
        }
    }

    suspend fun addLedgerEntry(
        type: LedgerType,
        amount: Long,
        category: String,
        description: String,
        entryDate: String,
        receiptUrl: String?,
        creatorName: String,
        currentEntries: List<LedgerEntry>
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            require(amount > 0L) { "Nominal harus lebih besar dari Rp0." }
            require(category.trim().length >= 2) { "Kategori minimal 2 karakter." }
            require(description.trim().length >= 2) { "Deskripsi minimal 2 karakter." }
            require(entryDate.matches(Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$"))) { "Format tanggal harus YYYY-MM-DD." }

            if (type == LedgerType.EXPENSE) {
                val balance = DomainRules.computeLedgerBalance(currentEntries)
                require(amount <= balance) {
                    "Pengeluaran melebihi saldo kas saat ini (${DomainRules.formatRupiah(balance)})."
                }
            }
            val cleanReceipt = receiptUrl?.trim()?.takeIf { it.isNotEmpty() }
            if (cleanReceipt != null) {
                require(DomainRules.isValidHttpsUrl(cleanReceipt)) { "Tautan bukti transaksi harus diawali https://." }
            }

            val id = "led_${UUID.randomUUID().toString().replace("-", "").take(12)}"
            val payload = mutableMapOf<String, Any>(
                "classId" to DEFAULT_CLASS_ID,
                "type" to type.code,
                "amount" to amount,
                "category" to category.trim(),
                "description" to description.trim(),
                "entryDate" to entryDate,
                "entryMonth" to entryDate.take(7),
                "createdByUid" to uid,
                "createdByName" to creatorName,
                "createdAt" to FieldValue.serverTimestamp()
            )
            if (cleanReceipt != null) payload["receiptUrl"] = cleanReceipt
            db.collection("ledger").document(id).set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "ledger")
            Result.failure(Exception(unwrapFirestoreMessage(e, "Gagal mencatat transaksi kas.")))
        }
    }

    suspend fun reverseLedgerEntry(
        target: LedgerEntry,
        reason: String,
        creatorName: String,
        currentEntries: List<LedgerEntry>
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            require(target.reversalOf.isNullOrBlank()) { "Entri pembalikan tidak dapat dibalik lagi." }
            require(target.reversedBy.isNullOrBlank()) { "Entri ini sudah pernah dibalik." }
            require(reason.trim().length >= 5) { "Alasan pembalikan minimal 5 karakter." }

            val oppositeType = if (target.typeEnum() == LedgerType.INCOME) LedgerType.EXPENSE else LedgerType.INCOME
            if (oppositeType == LedgerType.EXPENSE) {
                val balance = DomainRules.computeLedgerBalance(currentEntries)
                require(target.amount <= balance) { "Saldo tidak mencukupi untuk membalik pemasukan ini." }
            }

            val reversalId = "rev_${UUID.randomUUID().toString().replace("-", "").take(12)}"
            val batch = db.batch()
            batch.set(
                db.collection("ledger").document(reversalId),
                mapOf(
                    "classId" to DEFAULT_CLASS_ID,
                    "type" to oppositeType.code,
                    "amount" to target.amount,
                    "category" to target.category,
                    "description" to "Balik: ${target.description}",
                    "entryDate" to DomainRules.todayDateWib(),
                    "entryMonth" to DomainRules.currentMonthWib(),
                    "createdByUid" to uid,
                    "createdByName" to creatorName,
                    "reversalOf" to target.id,
                    "reversalReason" to reason.trim(),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                db.collection("ledger").document(target.id),
                mapOf("reversedBy" to reversalId)
            )
            if (!target.iuranRosterId.isNullOrBlank() && !target.iuranMonth.isNullOrBlank()) {
                batch.delete(db.collection("iuran_locks").document("${target.iuranRosterId}_${target.iuranMonth}"))
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "ledger/reverse/${target.id}")
            Result.failure(Exception(unwrapFirestoreMessage(e, "Gagal membalik transaksi kas.")))
        }
    }

    suspend fun deleteLedgerEntry(
        target: LedgerEntry,
        reason: String,
        deleterName: String,
        currentEntries: List<LedgerEntry>
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            require(reason.trim().length >= 5) { "Alasan penghapusan minimal 5 karakter." }

            val partnerId = target.reversedBy ?: target.reversalOf
            val partner = if (!partnerId.isNullOrBlank()) {
                currentEntries.firstOrNull { it.id == partnerId }
            } else null

            val toDelete = listOfNotNull(target, partner)
            val remaining = currentEntries.filter { e -> toDelete.none { it.id == e.id } }
            val resultingBalance = DomainRules.computeLedgerBalance(remaining)
            require(resultingBalance >= 0L) {
                "Penghapusan ditolak karena saldo kas akan menjadi negatif (${DomainRules.formatRupiah(resultingBalance)})."
            }

            val batch = db.batch()
            toDelete.forEach { entry ->
                batch.delete(db.collection("ledger").document(entry.id))
                batch.set(
                    db.collection("ledger_deletions").document(entry.id),
                    mapOf(
                        "classId" to DEFAULT_CLASS_ID,
                        "deletedEntryId" to entry.id,
                        "entryType" to entry.type,
                        "amount" to entry.amount,
                        "category" to entry.category,
                        "description" to entry.description,
                        "entryDate" to entry.entryDate,
                        "reason" to reason.trim(),
                        "deletedByUid" to uid,
                        "deletedByName" to deleterName,
                        "deletedAt" to FieldValue.serverTimestamp()
                    )
                )
                if (!entry.iuranRosterId.isNullOrBlank() && !entry.iuranMonth.isNullOrBlank()) {
                    batch.delete(db.collection("iuran_locks").document("${entry.iuranRosterId}_${entry.iuranMonth}"))
                }
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "ledger/${target.id}")
            Result.failure(Exception(unwrapFirestoreMessage(e, "Gagal menghapus transaksi kas.")))
        }
    }

    suspend fun markIuranPaid(
        member: DirectoryMember,
        iuranMonth: String,
        amount: Long,
        creatorName: String
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            require(amount > 0L) { "Nominal iuran harus lebih dari Rp0." }
            require(iuranMonth.matches(Regex("^[0-9]{4}-[0-9]{2}$"))) { "Bulan iuran tidak valid." }

            val entryId = "iur_${UUID.randomUUID().toString().replace("-", "").take(12)}"
            val lockId = "${member.rosterId}_$iuranMonth"
            val today = DomainRules.todayDateWib()

            val batch = db.batch()
            batch.set(
                db.collection("iuran_locks").document(lockId),
                mapOf(
                    "classId" to DEFAULT_CLASS_ID,
                    "rosterId" to member.rosterId,
                    "iuranMonth" to iuranMonth,
                    "ledgerEntryId" to entryId,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("ledger").document(entryId),
                mapOf(
                    "classId" to DEFAULT_CLASS_ID,
                    "type" to LedgerType.INCOME.code,
                    "amount" to amount,
                    "category" to "Iuran",
                    "description" to "Iuran ${DomainRules.formatMonthLabel(iuranMonth)} - ${member.fullName}",
                    "entryDate" to today,
                    "entryMonth" to today.take(7),
                    "createdByUid" to uid,
                    "createdByName" to creatorName,
                    "iuranRosterId" to member.rosterId,
                    "iuranMonth" to iuranMonth,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "iuran_locks/${member.rosterId}_$iuranMonth")
            Result.failure(Exception(unwrapFirestoreMessage(e, "Iuran bulan ini sudah dibayar atau gagal disimpan.")))
        }
    }

    suspend fun createPoll(
        question: String,
        options: List<String>,
        expiresAt: Timestamp?,
        creatorName: String
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            require(question.trim().length >= 3) { "Pertanyaan polling minimal 3 karakter." }
            val cleanOptions = options.map { it.trim() }.filter { it.isNotEmpty() }
            require(cleanOptions.size in 2..10) { "Polling harus memiliki 2 hingga 10 pilihan." }

            val id = "pol_${UUID.randomUUID().toString().replace("-", "").take(12)}"
            val payload = mutableMapOf<String, Any>(
                "classId" to DEFAULT_CLASS_ID,
                "question" to question.trim(),
                "options" to cleanOptions,
                "createdByUid" to uid,
                "createdByName" to creatorName,
                "createdAt" to FieldValue.serverTimestamp()
            )
            if (expiresAt != null) payload["expiresAt"] = expiresAt
            db.collection("polls").document(id).set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "polls")
            Result.failure(Exception(unwrapFirestoreMessage(e, "Gagal membuat polling.")))
        }
    }

    suspend fun castVote(pollId: String, optionIndex: Int): Result<Unit> {
        return try {
            val uid = requireUserId()
            db.collection("polls").document(pollId)
                .collection("votes").document(uid)
                .set(
                    mapOf(
                        "classId" to DEFAULT_CLASS_ID,
                        "pollId" to pollId,
                        "optionId" to "${pollId}_$optionIndex",
                        "optionIndex" to optionIndex,
                        "userId" to uid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "polls/$pollId/votes")
            Result.failure(Exception(unwrapFirestoreMessage(e, "Suara tidak dapat dikirim (sudah memilih atau polling berakhir).")))
        }
    }

    suspend fun deletePoll(pollId: String): Result<Unit> {
        return try {
            requireUserId()
            db.collection("polls").document(pollId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "polls/$pollId")
            Result.failure(Exception(unwrapFirestoreMessage(e, "Gagal menghapus polling.")))
        }
    }

    suspend fun savePost(
        existingId: String?,
        title: String,
        body: String,
        authorName: String,
        authorRole: ClassRole
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            require(title.trim().length >= 2) { "Judul postingan minimal 2 karakter." }
            require(body.trim().length >= 2) { "Isi postingan minimal 2 karakter." }

            if (existingId.isNullOrBlank()) {
                val id = "pst_${UUID.randomUUID().toString().replace("-", "").take(12)}"
                db.collection("posts").document(id).set(
                    mapOf(
                        "classId" to DEFAULT_CLASS_ID,
                        "title" to title.trim(),
                        "body" to body.trim(),
                        "authorUid" to uid,
                        "authorName" to authorName,
                        "authorRole" to authorRole.id,
                        "hidden" to false,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                db.collection("posts").document(existingId).update(
                    mapOf(
                        "title" to title.trim(),
                        "body" to body.trim(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "posts")
            Result.failure(Exception(unwrapFirestoreMessage(e, "Gagal menyimpan postingan.")))
        }
    }

    suspend fun togglePostHidden(postId: String, hidden: Boolean): Result<Unit> {
        return try {
            requireUserId()
            db.collection("posts").document(postId).update(
                mapOf(
                    "hidden" to hidden,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "posts/$postId")
            Result.failure(Exception(unwrapFirestoreMessage(e, "Gagal memoderasi postingan.")))
        }
    }

    suspend fun deletePost(postId: String): Result<Unit> {
        return try {
            requireUserId()
            db.collection("posts").document(postId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "posts/$postId")
            Result.failure(Exception(unwrapFirestoreMessage(e, "Gagal menghapus postingan.")))
        }
    }

    suspend fun addComment(
        postId: String,
        body: String,
        authorName: String,
        authorRole: ClassRole
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            require(body.trim().isNotEmpty()) { "Komentar tidak boleh kosong." }
            val commentId = "cmt_${UUID.randomUUID().toString().replace("-", "").take(12)}"
            db.collection("posts").document(postId)
                .collection("comments").document(commentId)
                .set(
                    mapOf(
                        "classId" to DEFAULT_CLASS_ID,
                        "postId" to postId,
                        "body" to body.trim(),
                        "authorUid" to uid,
                        "authorName" to authorName,
                        "authorRole" to authorRole.id,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "posts/$postId/comments")
            Result.failure(Exception(unwrapFirestoreMessage(e, "Gagal mengirim komentar.")))
        }
    }

    suspend fun deleteComment(postId: String, commentId: String): Result<Unit> {
        return try {
            requireUserId()
            db.collection("posts").document(postId)
                .collection("comments").document(commentId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "posts/$postId/comments/$commentId")
            Result.failure(Exception(unwrapFirestoreMessage(e, "Gagal menghapus komentar.")))
        }
    }
}
