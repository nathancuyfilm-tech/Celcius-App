package com.example.data

import com.example.domain.BlockedUser
import com.example.domain.ClassConfig
import com.example.domain.ClassRole
import com.example.domain.DEFAULT_CLASS_ID
import com.example.domain.DomainRules
import com.example.domain.IdentityClaim
import com.example.domain.RosterEntry
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class IdentityRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("Pengguna harus masuk dengan Google terlebih dahulu.")
    }

    fun observeClassConfig(): Flow<ClassConfig?> = flow {
        requireUserId()
        val ref = db.collection("class_config").document("main")
        emitAll(
            ref.snapshots()
                .map { snap ->
                    if (snap.exists()) snap.toObject(ClassConfig::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    else null
                }
                .catch { error ->
                    val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fe == null && error is CancellationException) throw error
                    if (auth.currentUser != null) handleFirestoreError(fe ?: error, OperationType.GET, ref.path)
                    throw error
                }
        )
    }

    fun observeMyBlockedStatus(uid: String): Flow<BlockedUser?> = flow {
        val ref = db.collection("blocked_users").document(uid)
        emitAll(
            ref.snapshots()
                .map { snap ->
                    if (snap.exists()) snap.toObject(BlockedUser::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    else null
                }
                .catch { error ->
                    val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fe == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) handleFirestoreError(fe ?: error, OperationType.GET, ref.path)
                    throw error
                }
        )
    }

    fun observeMyClaim(uid: String): Flow<IdentityClaim?> = flow {
        val ref = db.collection("identity_claims").document(uid)
        emitAll(
            ref.snapshots()
                .map { snap ->
                    if (snap.exists()) snap.toObject(IdentityClaim::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    else null
                }
                .catch { error ->
                    val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fe == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) handleFirestoreError(fe ?: error, OperationType.GET, ref.path)
                    throw error
                }
        )
    }

    fun observeMyRosterEntry(rosterId: String): Flow<RosterEntry?> = flow {
        if (rosterId.isBlank()) {
            emit(null)
            return@flow
        }
        val uid = requireUserId()
        val ref = db.collection("roster").document(rosterId)
        emitAll(
            ref.snapshots()
                .map { snap ->
                    if (snap.exists()) snap.toObject(RosterEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    else null
                }
                .catch { error ->
                    val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fe == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) handleFirestoreError(fe ?: error, OperationType.GET, ref.path)
                    throw error
                }
        )
    }

    suspend fun bootstrapFirstAdmin(
        className: String,
        adminFullName: String,
        adminNimSuffix: String
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            val cleanClass = className.trim().ifBlank { "Kelas C" }
            val cleanName = adminFullName.trim()
            val normName = DomainRules.normaliseName(cleanName)
            val cleanNim = DomainRules.normaliseNimDigits(adminNimSuffix)
            require(normName.length >= 2) { "Nama admin minimal 2 huruf." }
            require(DomainRules.isValidRosterNimSuffix(cleanNim)) { "Akhiran NIM admin harus 2–6 digit angka." }

            val rosterId = "r_${UUID.randomUUID().toString().replace("-", "").take(12)}"
            val batch = db.batch()
            batch.set(
                db.collection("class_config").document("main"),
                mapOf(
                    "classId" to DEFAULT_CLASS_ID,
                    "className" to cleanClass,
                    "ownerUid" to uid,
                    "firstAdminRosterId" to rosterId,
                    "initialized" to true,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("class_meta").document("officers"),
                mapOf(
                    "classId" to DEFAULT_CLASS_ID,
                    "primaryOfficerId" to rosterId,
                    "count" to 1,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("roster").document(rosterId),
                mapOf(
                    "classId" to DEFAULT_CLASS_ID,
                    "fullName" to cleanName,
                    "normalisedName" to normName,
                    "nimSuffix" to cleanNim,
                    "role" to ClassRole.ADMIN.id,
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
                    "role" to ClassRole.ADMIN.id,
                    "optedIn" to false,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val tokens = DomainRules.buildClaimLookupTokens(normName)
            tokens.forEach { token ->
                val lookupId = DomainRules.claimIndexDocId(token, cleanNim)
                batch.set(
                    db.collection("claim_index").document(lookupId),
                    mapOf(
                        "classId" to DEFAULT_CLASS_ID,
                        "nimSuffix" to cleanNim,
                        "entries" to listOf("$rosterId|$normName"),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "class_config/main")
            Result.failure(Exception(unwrapFirestoreMessage(e, "Gagal menginisialisasi kelas.")))
        }
    }

    suspend fun claimIdentity(typedName: String, typedNim: String): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }

        val rateLimitRef = db.collection("users").document(uid)
            .collection("claim_rate_limit").document("state")

        return try {
            val nowMs = System.currentTimeMillis()
            val windowMs = 15L * 60L * 1000L
            val rateSnap = try {
                rateLimitRef.get().await()
            } catch (_: Exception) {
                null
            }
            val currentWindowStart = (rateSnap?.getLong("windowStartMs") ?: 0L)
            val currentFailedCount = if (nowMs - currentWindowStart <= windowMs) {
                (rateSnap?.getLong("failedCount") ?: 0L).toInt()
            } else {
                0
            }
            if (currentFailedCount >= 5) {
                return Result.failure(
                    IllegalStateException("Terlalu banyak percobaan gagal (maksimal 5 kali per 15 menit). Silakan tunggu sebentar.")
                )
            }

            val normTypedName = DomainRules.normaliseName(typedName)
            val candidateSuffixes = DomainRules.extractCandidateNimSuffixes(typedNim)
            if (normTypedName.length < 2 || candidateSuffixes.isEmpty()) {
                recordFailedAttempt(rateLimitRef, currentFailedCount, currentWindowStart, nowMs, windowMs)
                return Result.failure(IllegalArgumentException("Nama atau akhiran NIM tidak sesuai daftar kelas."))
            }

            val tokens = DomainRules.buildClaimLookupTokens(normTypedName)
            data class Candidate(val rosterId: String, val normalisedName: String, val nimSuffix: String)

            val matchedMap = linkedMapOf<String, Candidate>()
            for (suffix in candidateSuffixes) {
                for (token in tokens) {
                    val docId = DomainRules.claimIndexDocId(token, suffix)
                    val snap = try {
                        db.collection("claim_index").document(docId).get().await()
                    } catch (_: Exception) {
                        null
                    }
                    if (snap != null && snap.exists()) {
                        val rawEntries = snap.get("entries") as? List<*> ?: emptyList<Any>()
                        rawEntries.filterIsInstance<String>().forEach { encoded ->
                            val parts = encoded.split("|", limit = 2)
                            if (parts.size == 2) {
                                val rId = parts[0]
                                val rNorm = parts[1]
                                if (DomainRules.matchesWholeWordSubset(normTypedName, rNorm) &&
                                    DomainRules.matchesNimSuffix(typedNim, suffix)
                                ) {
                                    matchedMap[rId] = Candidate(rId, rNorm, suffix)
                                }
                            }
                        }
                    }
                }
            }

            if (matchedMap.size != 1) {
                recordFailedAttempt(rateLimitRef, currentFailedCount, currentWindowStart, nowMs, windowMs)
                return Result.failure(IllegalArgumentException("Nama atau akhiran NIM tidak sesuai daftar kelas."))
            }

            val target = matchedMap.values.first()
            try {
                val batch = db.batch()
                batch.set(
                    db.collection("roster_claims").document(target.rosterId),
                    mapOf(
                        "classId" to DEFAULT_CLASS_ID,
                        "rosterId" to target.rosterId,
                        "userId" to uid,
                        "claimedAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.set(
                    db.collection("identity_claims").document(uid),
                    mapOf(
                        "classId" to DEFAULT_CLASS_ID,
                        "userId" to uid,
                        "rosterId" to target.rosterId,
                        "claimedName" to target.normalisedName,
                        "claimedNimSuffix" to target.nimSuffix,
                        "claimedAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.update(
                    db.collection("directory").document(target.rosterId),
                    mapOf(
                        "claimedUid" to uid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.commit().await()
            } catch (e: Exception) {
                // Likely already claimed by another account or blocked
                val conflictId = "c_${UUID.randomUUID().toString().replace("-", "").take(12)}"
                val email = auth.currentUser?.email ?: "tidak diketahui"
                try {
                    db.collection("claim_conflicts").document(conflictId).set(
                        mapOf(
                            "classId" to DEFAULT_CLASS_ID,
                            "rosterId" to target.rosterId,
                            "rosterName" to target.normalisedName,
                            "attemptedByUid" to uid,
                            "attemptedByEmail" to email,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                } catch (_: Exception) {
                }
                recordFailedAttempt(rateLimitRef, currentFailedCount, currentWindowStart, nowMs, windowMs)
                handleFirestoreError(e, OperationType.WRITE, "roster_claims/${target.rosterId}")
                return Result.failure(IllegalStateException("Data ini sudah dipakai akun lain. Hubungi ketua."))
            }

            // Reset rate limit on success
            try {
                rateLimitRef.set(
                    mapOf(
                        "failedCount" to 0,
                        "windowStartMs" to nowMs,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } catch (_: Exception) {
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "identity_claims/$uid")
            Result.failure(Exception(unwrapFirestoreMessage(e, "Gagal memverifikasi identitas.")))
        }
    }

    private suspend fun recordFailedAttempt(
        ref: com.google.firebase.firestore.DocumentReference,
        prevCount: Int,
        prevStart: Long,
        nowMs: Long,
        windowMs: Long
    ) {
        val nextStart = if (nowMs - prevStart <= windowMs && prevStart > 0L) prevStart else nowMs
        val nextCount = if (nowMs - prevStart <= windowMs) prevCount + 1 else 1
        try {
            ref.set(
                mapOf(
                    "failedCount" to nextCount,
                    "windowStartMs" to nextStart,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (_: Exception) {
        }
    }

    suspend fun releaseClaim(rosterId: String?): Result<Unit> {
        return try {
            val uid = requireUserId()
            val batch = db.batch()
            batch.delete(db.collection("identity_claims").document(uid))
            batch.delete(db.collection("email_subscriptions").document(uid))
            if (!rosterId.isNullOrBlank()) {
                batch.delete(db.collection("roster_claims").document(rosterId))
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "identity_claims")
            Result.failure(Exception(unwrapFirestoreMessage(e, "Gagal melepas klaim identitas.")))
        }
    }

    suspend fun deleteMyAccount(rosterId: String?): Result<Unit> {
        return try {
            val user = auth.currentUser ?: throw IllegalStateException("Pengguna belum masuk.")
            val uid = user.uid

            // Anonymize ledger entries created by this user so financial history remains intact
            val ledgerSnap = db.collection("ledger")
                .whereEqualTo("classId", DEFAULT_CLASS_ID)
                .get()
                .await()

            val taskProgressSnap = db.collection("users").document(uid)
                .collection("task_progress").get().await()

            val batch = db.batch()
            ledgerSnap.documents.filter { it.getString("createdByUid") == uid }.forEach { doc ->
                batch.update(
                    doc.reference,
                    mapOf(
                        "createdByUid" to null,
                        "createdByName" to "Akun Dihapus"
                    )
                )
            }
            taskProgressSnap.documents.forEach { doc ->
                batch.delete(doc.reference)
            }
            batch.delete(db.collection("users").document(uid).collection("claim_rate_limit").document("state"))
            batch.delete(db.collection("identity_claims").document(uid))
            batch.delete(db.collection("email_subscriptions").document(uid))
            if (!rosterId.isNullOrBlank()) {
                batch.delete(db.collection("roster_claims").document(rosterId))
            }
            batch.commit().await()

            try {
                user.delete().await()
            } catch (_: Exception) {
                // If re-authentication is required by Firebase Auth, sign out cleanly after wiping identity link
                auth.signOut()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "users/delete_account")
            Result.failure(Exception(unwrapFirestoreMessage(e, "Gagal menghapus akun.")))
        }
    }
}
