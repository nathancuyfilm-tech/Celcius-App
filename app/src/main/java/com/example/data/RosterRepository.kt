package com.example.data

import com.example.domain.BlockedUser
import com.example.domain.ClaimConflict
import com.example.domain.ClassRole
import com.example.domain.DEFAULT_CLASS_ID
import com.example.domain.DomainRules
import com.example.domain.RosterClaim
import com.example.domain.RosterEntry
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.WriteBatch
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class RosterRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("Pengguna harus masuk dengan Google terlebih dahulu.")
    }

    fun observeRoster(): Flow<List<RosterEntry>> = flow {
        val uid = requireUserId()
        val query = db.collection("roster").whereEqualTo("classId", DEFAULT_CLASS_ID)
        emitAll(
            query.snapshots()
                .map { snap ->
                    snap.toObjects(RosterEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.fullName.lowercase() }
                }
                .catch { error ->
                    val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fe == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) handleFirestoreError(fe ?: error, OperationType.LIST, "roster")
                    throw error
                }
        )
    }

    fun observeRosterClaims(): Flow<List<RosterClaim>> = flow {
        val uid = requireUserId()
        val query = db.collection("roster_claims").whereEqualTo("classId", DEFAULT_CLASS_ID)
        emitAll(
            query.snapshots()
                .map { snap -> snap.toObjects(RosterClaim::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fe == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) handleFirestoreError(fe ?: error, OperationType.LIST, "roster_claims")
                    throw error
                }
        )
    }

    fun observeBlockedUsers(): Flow<List<BlockedUser>> = flow {
        val uid = requireUserId()
        val query = db.collection("blocked_users").whereEqualTo("classId", DEFAULT_CLASS_ID)
        emitAll(
            query.snapshots()
                .map { snap -> snap.toObjects(BlockedUser::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fe == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) handleFirestoreError(fe ?: error, OperationType.LIST, "blocked_users")
                    throw error
                }
        )
    }

    fun observeClaimConflicts(): Flow<List<ClaimConflict>> = flow {
        val uid = requireUserId()
        val query = db.collection("claim_conflicts").whereEqualTo("classId", DEFAULT_CLASS_ID)
        emitAll(
            query.snapshots()
                .map { snap -> snap.toObjects(ClaimConflict::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fe == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) handleFirestoreError(fe ?: error, OperationType.LIST, "claim_conflicts")
                    throw error
                }
        )
    }

    private fun validateAndComputeOfficerMeta(
        projectedRoster: List<RosterEntry>
    ): Pair<String, Int> {
        val validOfficers = projectedRoster.filter { entry ->
            (entry.role == ClassRole.KETUA.id || entry.role == ClassRole.ADMIN.id) &&
                DomainRules.isValidRosterNimSuffix(entry.nimSuffix)
        }
        require(validOfficers.isNotEmpty()) {
            "Harus ada minimal satu Ketua atau Admin yang memiliki akhiran NIM."
        }
        return validOfficers.first().id to validOfficers.size
    }

    private fun writeClaimIndexUpdates(
        batch: WriteBatch,
        projectedRoster: List<RosterEntry>,
        affectedNimSuffixes: Set<String>
    ) {
        val grouped = mutableMapOf<Pair<String, String>, MutableList<String>>()
        projectedRoster.forEach { entry ->
            if (DomainRules.isValidRosterNimSuffix(entry.nimSuffix) && entry.nimSuffix in affectedNimSuffixes) {
                val tokens = DomainRules.buildClaimLookupTokens(entry.normalisedName)
                tokens.forEach { token ->
                    val key = token to entry.nimSuffix
                    grouped.getOrPut(key) { mutableListOf() }.add("${entry.id}|${entry.normalisedName}")
                }
            }
        }
        grouped.forEach { (key, entries) ->
            val lookupId = DomainRules.claimIndexDocId(key.first, key.second)
            batch.set(
                db.collection("claim_index").document(lookupId),
                mapOf(
                    "classId" to DEFAULT_CLASS_ID,
                    "nimSuffix" to key.second,
                    "entries" to entries.distinct().take(15),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }
    }

    suspend fun upsertRosterEntry(
        existingEntry: RosterEntry?,
        fullName: String,
        nimSuffix: String,
        role: ClassRole,
        currentRoster: List<RosterEntry>
    ): Result<Unit> {
        return try {
            requireUserId()
            val cleanName = fullName.trim()
            val normName = DomainRules.normaliseName(cleanName)
            val cleanNim = DomainRules.normaliseNimDigits(nimSuffix)
            require(normName.length >= 2) { "Nama lengkap minimal 2 karakter." }
            if (cleanNim.isNotEmpty()) {
                require(DomainRules.isValidRosterNimSuffix(cleanNim)) { "Akhiran NIM harus 2–6 digit angka." }
            }

            val rosterId = existingEntry?.id?.takeIf { it.isNotBlank() }
                ?: "r_${UUID.randomUUID().toString().replace("-", "").take(12)}"

            val duplicate = currentRoster.firstOrNull {
                it.id != rosterId && it.normalisedName == normName && it.nimSuffix == cleanNim
            }
            require(duplicate == null) { "Anggota dengan nama dan akhiran NIM tersebut sudah ada." }

            val newEntry = RosterEntry(
                id = rosterId,
                classId = DEFAULT_CLASS_ID,
                fullName = cleanName,
                normalisedName = normName,
                nimSuffix = cleanNim,
                role = role.id
            )
            val projected = currentRoster.filter { it.id != rosterId } + newEntry
            val (primaryOfficerId, officerCount) = validateAndComputeOfficerMeta(projected)

            val batch = db.batch()
            if (existingEntry == null) {
                batch.set(
                    db.collection("roster").document(rosterId),
                    mapOf(
                        "classId" to DEFAULT_CLASS_ID,
                        "fullName" to cleanName,
                        "normalisedName" to normName,
                        "nimSuffix" to cleanNim,
                        "role" to role.id,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.set(
                    db.collection("directory").document(rosterId),
                    mapOf(
                        "classId" to DEFAULT_CLASS_ID,
                        "rosterId" to rosterId,
                        "fullName" to cleanName,
                        "role" to role.id,
                        "optedIn" to false,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                batch.update(
                    db.collection("roster").document(rosterId),
                    mapOf(
                        "fullName" to cleanName,
                        "normalisedName" to normName,
                        "nimSuffix" to cleanNim,
                        "role" to role.id,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.update(
                    db.collection("directory").document(rosterId),
                    mapOf(
                        "fullName" to cleanName,
                        "role" to role.id,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.set(
                db.collection("class_meta").document("officers"),
                mapOf(
                    "classId" to DEFAULT_CLASS_ID,
                    "primaryOfficerId" to primaryOfficerId,
                    "count" to officerCount,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val affectedNims = setOfNotNull(
                cleanNim.takeIf { it.isNotEmpty() },
                existingEntry?.nimSuffix?.takeIf { it.isNotEmpty() }
            )
            writeClaimIndexUpdates(batch, projected, affectedNims)
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "roster")
            Result.failure(Exception(unwrapFirestoreMessage(e, "Gagal menyimpan anggota kelas.")))
        }
    }

    suspend fun deleteRosterEntry(
        entry: RosterEntry,
        currentRoster: List<RosterEntry>
    ): Result<Unit> {
        return try {
            requireUserId()
            val projected = currentRoster.filter { it.id != entry.id }
            val (primaryOfficerId, officerCount) = validateAndComputeOfficerMeta(projected)

            val batch = db.batch()
            batch.delete(db.collection("roster").document(entry.id))
            batch.delete(db.collection("directory").document(entry.id))
            batch.delete(db.collection("roster_claims").document(entry.id))
            batch.set(
                db.collection("class_meta").document("officers"),
                mapOf(
                    "classId" to DEFAULT_CLASS_ID,
                    "primaryOfficerId" to primaryOfficerId,
                    "count" to officerCount,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "roster/${entry.id}")
            Result.failure(Exception(unwrapFirestoreMessage(e, "Gagal menghapus anggota.")))
        }
    }

    suspend fun setRosterRole(
        entry: RosterEntry,
        newRole: ClassRole,
        currentRoster: List<RosterEntry>
    ): Result<Unit> {
        return try {
            requireUserId()
            val projected = currentRoster.map {
                if (it.id == entry.id) it.copy(role = newRole.id) else it
            }
            val (primaryOfficerId, officerCount) = validateAndComputeOfficerMeta(projected)

            val batch = db.batch()
            batch.update(
                db.collection("roster").document(entry.id),
                mapOf(
                    "role" to newRole.id,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                db.collection("directory").document(entry.id),
                mapOf(
                    "role" to newRole.id,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("class_meta").document("officers"),
                mapOf(
                    "classId" to DEFAULT_CLASS_ID,
                    "primaryOfficerId" to primaryOfficerId,
                    "count" to officerCount,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "roster/${entry.id}")
            Result.failure(Exception(unwrapFirestoreMessage(e, "Gagal mengubah peran anggota.")))
        }
    }

    suspend fun bulkImportRoster(
        rawText: String,
        currentRoster: List<RosterEntry>
    ): Result<Int> {
        return try {
            requireUserId()
            val parsed = DomainRules.parseRosterBulkImport(rawText)
            require(parsed.errors.isEmpty()) { parsed.errors.first() }
            require(parsed.rows.isNotEmpty()) { "Tidak ada baris data yang valid untuk diimpor." }

            val projected = currentRoster.toMutableList()
            val newEntries = mutableListOf<RosterEntry>()

            parsed.rows.forEach { row ->
                val norm = DomainRules.normaliseName(row.fullName)
                val existing = projected.firstOrNull { it.normalisedName == norm && it.nimSuffix == row.nimSuffix }
                if (existing == null) {
                    val rosterId = "r_${UUID.randomUUID().toString().replace("-", "").take(12)}"
                    val created = RosterEntry(
                        id = rosterId,
                        classId = DEFAULT_CLASS_ID,
                        fullName = row.fullName,
                        normalisedName = norm,
                        nimSuffix = row.nimSuffix,
                        role = row.role.id
                    )
                    projected.add(created)
                    newEntries.add(created)
                }
            }

            require(newEntries.isNotEmpty()) { "Semua data pada impor sudah terdaftar." }
            val (primaryOfficerId, officerCount) = validateAndComputeOfficerMeta(projected)

            val batch = db.batch()
            newEntries.forEach { entry ->
                batch.set(
                    db.collection("roster").document(entry.id),
                    mapOf(
                        "classId" to DEFAULT_CLASS_ID,
                        "fullName" to entry.fullName,
                        "normalisedName" to entry.normalisedName,
                        "nimSuffix" to entry.nimSuffix,
                        "role" to entry.role,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.set(
                    db.collection("directory").document(entry.id),
                    mapOf(
                        "classId" to DEFAULT_CLASS_ID,
                        "rosterId" to entry.id,
                        "fullName" to entry.fullName,
                        "role" to entry.role,
                        "optedIn" to false,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.set(
                db.collection("class_meta").document("officers"),
                mapOf(
                    "classId" to DEFAULT_CLASS_ID,
                    "primaryOfficerId" to primaryOfficerId,
                    "count" to officerCount,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val affectedNims = newEntries.mapNotNull { it.nimSuffix.takeIf { s -> s.isNotEmpty() } }.toSet()
            writeClaimIndexUpdates(batch, projected, affectedNims)
            batch.commit().await()
            Result.success(newEntries.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "roster/bulk_import")
            Result.failure(Exception(unwrapFirestoreMessage(e, "Gagal mengimpor daftar kelas.")))
        }
    }

    suspend fun blockAccount(targetUid: String, rosterId: String, reason: String): Result<Unit> {
        return try {
            val officerUid = requireUserId()
            require(targetUid != officerUid) { "Tidak dapat memblokir akun Anda sendiri." }
            require(reason.trim().length >= 3) { "Alasan pemblokiran minimal 3 karakter." }

            val batch = db.batch()
            batch.set(
                db.collection("blocked_users").document(targetUid),
                mapOf(
                    "classId" to DEFAULT_CLASS_ID,
                    "userId" to targetUid,
                    "rosterId" to rosterId,
                    "reason" to reason.trim(),
                    "blockedByUid" to officerUid,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.delete(db.collection("roster_claims").document(rosterId))
            batch.delete(db.collection("identity_claims").document(targetUid))
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "blocked_users/$targetUid")
            Result.failure(Exception(unwrapFirestoreMessage(e, "Gagal memblokir akun.")))
        }
    }

    suspend fun unblockAccount(targetUid: String): Result<Unit> {
        return try {
            requireUserId()
            db.collection("blocked_users").document(targetUid).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "blocked_users/$targetUid")
            Result.failure(Exception(unwrapFirestoreMessage(e, "Gagal membuka blokir akun.")))
        }
    }

    suspend fun dismissConflict(conflictId: String): Result<Unit> {
        return try {
            requireUserId()
            db.collection("claim_conflicts").document(conflictId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "claim_conflicts/$conflictId")
            Result.failure(Exception(unwrapFirestoreMessage(e, "Gagal menutup peringatan.")))
        }
    }

    suspend fun updateMyDirectoryProfile(
        rosterId: String,
        optedIn: Boolean,
        contactEmail: String?,
        contactPhone: String?,
        bio: String?
    ): Result<Unit> {
        return try {
            requireUserId()
            val payload = mutableMapOf<String, Any>(
                "optedIn" to optedIn,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val cleanEmail = contactEmail?.trim()?.takeIf { it.isNotEmpty() }
            val cleanPhone = contactPhone?.trim()?.takeIf { it.isNotEmpty() }
            val cleanBio = bio?.trim()?.takeIf { it.isNotEmpty() }
            payload["contactEmail"] = if (optedIn && cleanEmail != null) cleanEmail else FieldValue.delete()
            payload["contactPhone"] = if (optedIn && cleanPhone != null) cleanPhone else FieldValue.delete()
            payload["bio"] = cleanBio ?: FieldValue.delete()
            db.collection("directory").document(rosterId).update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "directory/$rosterId")
            Result.failure(Exception(unwrapFirestoreMessage(e, "Gagal memperbarui profil direktori.")))
        }
    }
}
