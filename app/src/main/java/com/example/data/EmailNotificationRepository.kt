package com.example.data

import com.example.domain.DEFAULT_CLASS_ID
import com.example.domain.EmailSubscription
import com.example.domain.EmailWebhookConfig
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class EmailNotificationRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("Pengguna harus masuk dengan Google terlebih dahulu.")
    }

    fun observeMyEmailSubscription(uid: String): Flow<EmailSubscription?> = flow {
        val currentUid = requireUserId()
        check(currentUid == uid) { "Akses preferensi email pengguna lain tidak diizinkan." }
        val ref = db.collection("email_subscriptions").document(uid)
        emitAll(
            ref.snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(
                            EmailSubscription::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else {
                        null
                    }
                }
                .catch { error ->
                    val fe = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fe == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fe ?: error, OperationType.GET, ref.path)
                    }
                    throw error
                }
        )
    }

    fun observeEmailWebhookConfig(): Flow<EmailWebhookConfig?> = flow {
        requireUserId()
        val ref = db.collection("class_meta").document("email_webhook")
        emitAll(
            ref.snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(
                            EmailWebhookConfig::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else {
                        null
                    }
                }
                .catch { error ->
                    val fe = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fe == null && error is CancellationException) throw error
                    if (auth.currentUser != null) {
                        handleFirestoreError(fe ?: error, OperationType.GET, ref.path)
                    }
                    throw error
                }
        )
    }

    suspend fun ensureDefaultEmailSubscription(
        uid: String,
        email: String?,
        fullName: String
    ) {
        val cleanEmail = email?.trim().orEmpty()
        val cleanName = fullName.trim().take(80)
        if (!isValidEmailAddress(cleanEmail) || cleanName.length < 2) return
        val currentUid = auth.currentUser?.uid ?: return
        if (currentUid != uid) return

        val ref = db.collection("email_subscriptions").document(uid)
        try {
            val snap = try {
                ref.get(Source.SERVER).await()
            } catch (_: Exception) {
                ref.get().await()
            }
            if (!snap.exists()) {
                ref.set(
                    mapOf(
                        "classId" to DEFAULT_CLASS_ID,
                        "userId" to uid,
                        "email" to cleanEmail,
                        "fullName" to cleanName,
                        "enabled" to true,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val existing = snap.toObject(
                    EmailSubscription::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
                if (existing != null &&
                    (existing.email != cleanEmail || existing.fullName != cleanName)
                ) {
                    ref.set(
                        mapOf(
                            "classId" to DEFAULT_CLASS_ID,
                            "userId" to uid,
                            "email" to cleanEmail,
                            "fullName" to cleanName,
                            "enabled" to existing.enabled,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, ref.path)
        }
    }

    suspend fun setMyEmailSubscription(
        uid: String,
        email: String?,
        fullName: String,
        enabled: Boolean
    ): Result<Unit> {
        return try {
            val currentUid = requireUserId()
            require(currentUid == uid) { "Tidak dapat mengubah preferensi email pengguna lain." }
            val cleanEmail = email?.trim().orEmpty()
            val cleanName = fullName.trim().take(80)
            require(isValidEmailAddress(cleanEmail)) {
                "Email Google akun ini tidak ditemukan atau tidak valid."
            }
            require(cleanName.length >= 2) { "Nama anggota tidak valid." }

            db.collection("email_subscriptions").document(uid).set(
                mapOf(
                    "classId" to DEFAULT_CLASS_ID,
                    "userId" to uid,
                    "email" to cleanEmail,
                    "fullName" to cleanName,
                    "enabled" to enabled,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "email_subscriptions/$uid")
            Result.failure(Exception(unwrapFirestoreMessage(e, "Gagal menyimpan preferensi notifikasi email.")))
        }
    }

    suspend fun saveEmailWebhookConfig(
        webhookUrl: String,
        secret: String,
        enabled: Boolean
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            val cleanUrl = webhookUrl.trim()
            val cleanSecret = secret.trim()
            require(cleanUrl.startsWith("https://") && cleanUrl.length in 10..500) {
                "URL Web App harus diawali https:// (minimal 10 karakter)."
            }
            require(cleanSecret.length in 4..120) {
                "Kunci rahasia minimal 4 karakter."
            }

            db.collection("class_meta").document("email_webhook").set(
                mapOf(
                    "classId" to DEFAULT_CLASS_ID,
                    "webhookUrl" to cleanUrl,
                    "secret" to cleanSecret,
                    "enabled" to enabled,
                    "updatedByUid" to uid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "class_meta/email_webhook")
            Result.failure(Exception(unwrapFirestoreMessage(e, "Gagal menyimpan pengaturan email otomatis.")))
        }
    }

    suspend fun sendTestEmailWebhook(
        webhookUrl: String,
        secret: String,
        recipientEmail: String?,
        className: String,
        senderName: String
    ): Result<Unit> {
        return try {
            val cleanEmail = recipientEmail?.trim().orEmpty()
            require(isValidEmailAddress(cleanEmail)) {
                "Email Google Anda belum tersedia untuk uji pengiriman."
            }
            val cleanUrl = webhookUrl.trim()
            val cleanSecret = secret.trim()
            require(cleanUrl.startsWith("https://") && cleanUrl.length in 10..500) {
                "URL Web App harus diawali https://."
            }
            require(cleanSecret.length in 4..120) {
                "Kunci rahasia minimal 4 karakter."
            }

            val payload = JSONObject().apply {
                put("secret", cleanSecret)
                put("className", className.ifBlank { "Kelas C" })
                put("category", "Uji Coba Notifikasi Email")
                put("title", "Koneksi Email Celcius Berhasil")
                put(
                    "summary",
                    "Pengaturan notifikasi email otomatis untuk kelas ${className.ifBlank { "Kelas C" }} sudah aktif. " +
                        "Setiap ada pengumuman, tugas, atau polling baru di aplikasi Celcius, pemberitahuan akan otomatis masuk ke email anggota."
                )
                put("authorName", senderName)
                put("recipients", JSONArray().apply { put(cleanEmail) })
            }
            postToAppsScript(cleanUrl, payload)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(e.message ?: "Gagal mengirim email uji coba."))
        }
    }

    suspend fun dispatchEmailNotification(
        className: String,
        categoryLabel: String,
        title: String,
        summary: String,
        authorName: String
    ): Result<Int> {
        return try {
            requireUserId()
            val configRef = db.collection("class_meta").document("email_webhook")
            val configSnap = try {
                configRef.get(Source.SERVER).await()
            } catch (_: Exception) {
                configRef.get().await()
            }
            val config = configSnap.toObject(
                EmailWebhookConfig::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )
            if (config == null || !config.enabled || config.webhookUrl.isBlank() || config.secret.isBlank()) {
                return Result.success(0)
            }

            val subsQuery = db.collection("email_subscriptions")
                .whereEqualTo("classId", DEFAULT_CLASS_ID)
            val subsSnap = try {
                subsQuery.get(Source.SERVER).await()
            } catch (_: Exception) {
                subsQuery.get().await()
            }
            val recipients = subsSnap.toObjects(
                EmailSubscription::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )
                .filter { it.enabled && isValidEmailAddress(it.email) }
                .map { it.email.trim() }
                .distinct()

            if (recipients.isEmpty()) {
                return Result.success(0)
            }

            val payload = JSONObject().apply {
                put("secret", config.secret)
                put("className", className.ifBlank { "Kelas C" })
                put("category", categoryLabel)
                put("title", title.trim())
                put("summary", summary.trim().take(1500))
                put("authorName", authorName.trim())
                put(
                    "recipients",
                    JSONArray().apply {
                        recipients.forEach { put(it) }
                    }
                )
            }
            postToAppsScript(config.webhookUrl, payload)
            Result.success(recipients.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(Exception(e.message ?: "Gagal mengirim notifikasi email."))
        }
    }

    private suspend fun postToAppsScript(webhookUrl: String, payload: JSONObject) = withContext(Dispatchers.IO) {
        val url = URL(webhookUrl)
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            instanceFollowRedirects = false
            connectTimeout = 10_000
            readTimeout = 15_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("Accept", "application/json")
        }
        try {
            conn.outputStream.use { out ->
                out.write(payload.toString().toByteArray(Charsets.UTF_8))
                out.flush()
            }
            val code = conn.responseCode
            val body = when (code) {
                in 200..299 -> conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                in 300..399 -> {
                    val redirectLocation = conn.getHeaderField("Location")
                    if (!redirectLocation.isNullOrBlank() && redirectLocation.startsWith("https://")) {
                        fetchRedirectResponse(redirectLocation)
                    } else {
                        ""
                    }
                }
                else -> {
                    val errText = runCatching {
                        conn.errorStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                    }.getOrDefault("")
                    throw IllegalStateException("Server email mengembalikan HTTP $code. $errText".trim())
                }
            }

            val trimmed = body.trim()
            if (trimmed.startsWith("<")) {
                throw IllegalStateException(
                    "Web App Apps Script meminta login Google. Pastikan 'Who has access / Yang memiliki akses' diatur ke 'Anyone / Siapa saja'."
                )
            }
            if (trimmed.startsWith("{")) {
                val json = runCatching { JSONObject(trimmed) }.getOrNull()
                if (json != null && json.has("ok") && !json.optBoolean("ok", true)) {
                    val err = json.optString("error", "Permintaan ditolak oleh Apps Script.")
                    val friendly = if (err.contains("Unauthorized", ignoreCase = true)) {
                        "Kunci Rahasia tidak cocok dengan skrip Google Apps Script."
                    } else {
                        err
                    }
                    throw IllegalStateException(friendly)
                }
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun fetchRedirectResponse(startUrl: String): String {
        var currentUrl = startUrl
        repeat(2) {
            val redirectConn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = false
                connectTimeout = 10_000
                readTimeout = 15_000
                setRequestProperty("Accept", "application/json")
            }
            try {
                val status = redirectConn.responseCode
                if (status in 200..299) {
                    return redirectConn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                }
                if (status in 300..399) {
                    val next = redirectConn.getHeaderField("Location")
                    if (!next.isNullOrBlank() && next.startsWith("https://")) {
                        currentUrl = next
                    } else {
                        return ""
                    }
                } else {
                    return ""
                }
            } finally {
                redirectConn.disconnect()
            }
        }
        return ""
    }

    companion object {
        private val EMAIL_REGEX = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")

        fun isValidEmailAddress(email: String?): Boolean {
            val clean = email?.trim().orEmpty()
            return clean.length in 5..160 && EMAIL_REGEX.matches(clean)
        }

        fun buildAppsScriptTemplate(secretInput: String): String {
            val cleanSecret = secretInput.trim()
                .replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .ifBlank { "CELCIUS_RAHASIA_2026" }
            return """
function doPost(e) {
  try {
    var EXPECTED_SECRET = "$cleanSecret";
    var data = JSON.parse(e.postData.contents);
    if (!data || data.secret !== EXPECTED_SECRET) {
      return ContentService.createTextOutput(JSON.stringify({ ok: false, error: "Unauthorized" }))
        .setMimeType(ContentService.MimeType.JSON);
    }
    var recipients = (data.recipients || []).filter(function(r) {
      return typeof r === "string" && r.indexOf("@") > 0;
    });
    if (recipients.length === 0) {
      return ContentService.createTextOutput(JSON.stringify({ ok: true, sent: 0 }))
        .setMimeType(ContentService.MimeType.JSON);
    }
    var className = data.className || "Kelas Celcius";
    var category = data.category || "Info Terbaru";
    var title = data.title || "Pembaruan Kelas";
    var summary = data.summary || "";
    var author = data.authorName || "Pengurus Kelas";
    var subject = "[Celcius - " + className + "] " + category + ": " + title;
    var body = "Halo rekan kelas " + className + ",\n\n" +
      "Ada " + category.toLowerCase() + " terbaru di aplikasi Celcius:\n\n" +
      "Judul: " + title + "\n" +
      "Oleh: " + author + "\n\n" +
      summary + "\n\n" +
      "Buka aplikasi Celcius di HP Anda untuk melihat detail lengkapnya.";
    var senderEmail = Session.getEffectiveUser().getEmail() || recipients[0];
    var chunkSize = 45;
    for (var i = 0; i < recipients.length; i += chunkSize) {
      var chunk = recipients.slice(i, i + chunkSize);
      MailApp.sendEmail({
        to: senderEmail,
        bcc: chunk.join(","),
        subject: subject,
        body: body
      });
    }
    return ContentService.createTextOutput(JSON.stringify({ ok: true, sent: recipients.length }))
      .setMimeType(ContentService.MimeType.JSON);
  } catch (err) {
    return ContentService.createTextOutput(JSON.stringify({ ok: false, error: String(err) }))
      .setMimeType(ContentService.MimeType.JSON);
  }
}
            """.trimIndent()
        }
    }
}
