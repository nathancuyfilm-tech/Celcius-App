package com.example.domain

import com.google.firebase.Timestamp
import java.net.URI
import java.security.MessageDigest
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object DomainRules {
    private val WIB_TIMEZONE: TimeZone = TimeZone.getTimeZone("Asia/Jakarta")
    private val ID_LOCALE: Locale = Locale.forLanguageTag("id-ID")
    private val ALLOWED_DOC_HOSTS = setOf(
        "drive.google.com",
        "docs.google.com",
        "photos.google.com",
        "photos.app.goo.gl",
        "drive.app.goo.gl"
    )
    private val NIM_REGEX = Regex("^[0-9]{2,6}$")

    fun normaliseName(raw: String): String {
        val cleaned = raw.lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        return cleaned
    }

    fun splitWords(normalised: String): List<String> {
        if (normalised.isBlank()) return emptyList()
        return normalised.split(" ").filter { it.isNotBlank() }
    }

    /**
     * Whole-word subset match in either direction (never substring inside a word: "reval" != "revaldi").
     */
    fun matchesWholeWordSubset(typedRaw: String, rosterNorm: String): Boolean {
        val typedNorm = normaliseName(typedRaw)
        if (typedNorm.isBlank() || rosterNorm.isBlank()) return false
        if (typedNorm == rosterNorm) return true
        val typedWords = splitWords(typedNorm).toSet()
        val rosterWords = splitWords(rosterNorm).toSet()
        if (typedWords.isEmpty() || rosterWords.isEmpty()) return false
        return rosterWords.containsAll(typedWords) || typedWords.containsAll(rosterWords)
    }

    fun normaliseNimDigits(raw: String): String {
        return raw.filter { it.isDigit() }
    }

    fun isValidRosterNimSuffix(suffix: String): Boolean {
        return suffix.matches(NIM_REGEX)
    }

    fun matchesNimSuffix(typedNimRaw: String, rosterSuffix: String): Boolean {
        if (!isValidRosterNimSuffix(rosterSuffix)) return false
        val digits = normaliseNimDigits(typedNimRaw)
        if (digits.length < rosterSuffix.length) return false
        return digits.endsWith(rosterSuffix)
    }

    fun extractCandidateNimSuffixes(typedNimRaw: String): List<String> {
        val digits = normaliseNimDigits(typedNimRaw)
        if (digits.length < 2) return emptyList()
        val maxLen = minOf(6, digits.length)
        return (2..maxLen).map { len -> digits.takeLast(len) }.distinct()
    }

    fun buildClaimLookupTokens(normalisedName: String): List<String> {
        val words = splitWords(normalisedName).filter { it.length >= 2 }
        return (listOf(normalisedName) + words).distinct().filter { it.isNotBlank() }
    }

    fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun claimIndexDocId(token: String, nimSuffix: String): String {
        return sha256Hex("$token|$nimSuffix")
    }

    data class ParsedRosterRow(
        val fullName: String,
        val nimSuffix: String,
        val role: ClassRole
    )

    data class RosterImportParseResult(
        val rows: List<ParsedRosterRow>,
        val errors: List<String>
    )

    fun parseRosterBulkImport(rawText: String): RosterImportParseResult {
        val rows = mutableListOf<ParsedRosterRow>()
        val errors = mutableListOf<String>()
        val lines = rawText.lines()
        lines.forEachIndexed { idx, line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty()) return@forEachIndexed
            val parts = trimmed.split(Regex("[|,;=\\t]")).map { it.trim() }
            if (idx == 0 && parts.firstOrNull()?.lowercase()?.contains("nama") == true &&
                parts.getOrNull(1)?.lowercase()?.contains("nim") == true
            ) {
                return@forEachIndexed
            }
            if (parts.size < 2) {
                errors.add("Baris ${idx + 1}: Format harus Nama | Akhiran NIM | Peran")
                return@forEachIndexed
            }
            val fullName = parts[0]
            val nimDigits = normaliseNimDigits(parts[1])
            val roleRaw = parts.getOrNull(2).orEmpty().ifBlank { ClassRole.ANGGOTA.id }
            val role = ClassRole.parseStrict(roleRaw)
            when {
                normaliseName(fullName).length < 2 ->
                    errors.add("Baris ${idx + 1}: Nama terlalu pendek ($fullName)")
                nimDigits.isNotEmpty() && !isValidRosterNimSuffix(nimDigits) ->
                    errors.add("Baris ${idx + 1}: Akhiran NIM harus 2–6 digit angka (${parts[1]})")
                role == null ->
                    errors.add("Baris ${idx + 1}: Peran tidak dikenal (${parts.getOrNull(2)})")
                else ->
                    rows.add(ParsedRosterRow(fullName = fullName, nimSuffix = nimDigits, role = role))
            }
        }
        return RosterImportParseResult(rows = rows, errors = errors)
    }

    fun validateScheduleOverlap(
        dayOfWeek: Int,
        startMinutes: Int,
        endMinutes: Int,
        room: String,
        existing: List<ScheduleEntry>,
        excludeId: String? = null
    ): String? {
        if (dayOfWeek !in 1..7) return "Hari harus antara Senin (1) hingga Minggu (7)."
        if (endMinutes <= startMinutes) return "Jam selesai harus lebih akhir dari jam mulai."
        val normRoom = room.trim().lowercase(Locale.ROOT)
        if (normRoom.isEmpty()) return "Ruangan wajib diisi."
        val conflict = existing.firstOrNull { entry ->
            entry.id != excludeId &&
                entry.dayOfWeek.toInt() == dayOfWeek &&
                entry.room.trim().lowercase(Locale.ROOT) == normRoom &&
                startMinutes < entry.endMinutes.toInt() &&
                endMinutes > entry.startMinutes.toInt()
        }
        return if (conflict != null) {
            "Bentrok jadwal di ruangan ${conflict.room} dengan ${conflict.courseName} (${formatMinutes(conflict.startMinutes.toInt())}–${formatMinutes(conflict.endMinutes.toInt())})."
        } else null
    }

    fun isValidHttpsUrl(url: String): Boolean {
        val trimmed = url.trim()
        if (!trimmed.startsWith("https://")) return false
        return try {
            val uri = URI(trimmed)
            uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank()
        } catch (_: Exception) {
            false
        }
    }

    fun isAllowedGoogleDocUrl(url: String): Boolean {
        val trimmed = url.trim()
        if (!trimmed.startsWith("https://")) return false
        return try {
            val uri = URI(trimmed)
            val host = uri.host?.lowercase(Locale.ROOT) ?: return false
            uri.scheme.equals("https", ignoreCase = true) && host in ALLOWED_DOC_HOSTS
        } catch (_: Exception) {
            false
        }
    }

    fun computeLedgerBalance(entries: List<LedgerEntry>): Long {
        return entries.sumOf { entry ->
            when (entry.typeEnum()) {
                LedgerType.INCOME -> entry.amount
                LedgerType.EXPENSE -> -entry.amount
            }
        }
    }

    fun computeMonthlySummary(entries: List<LedgerEntry>, months: List<String>): List<MonthlyCashSummary> {
        return months.map { m ->
            val monthRows = entries.filter { it.entryMonth == m }
            val income = monthRows.filter { it.typeEnum() == LedgerType.INCOME }.sumOf { it.amount }
            val expense = monthRows.filter { it.typeEnum() == LedgerType.EXPENSE }.sumOf { it.amount }
            MonthlyCashSummary(month = m, label = formatShortMonthLabel(m), income = income, expense = expense)
        }
    }

    fun exportLedgerToCsv(entries: List<LedgerEntry>): String {
        val sb = StringBuilder()
        sb.appendLine("Tanggal,Bulan,Jenis,Kategori,Deskripsi,Nominal,Pembuat,Status")
        entries.sortedByDescending { it.entryDate }.forEach { e ->
            val status = when {
                !e.reversalOf.isNullOrBlank() -> "Pembalikan (${e.reversalReason.orEmpty()})"
                !e.reversedBy.isNullOrBlank() -> "Sudah Dibalik"
                else -> "Aktif"
            }
            sb.appendLine(
                listOf(
                    csvEscape(e.entryDate),
                    csvEscape(e.entryMonth),
                    csvEscape(e.typeEnum().label),
                    csvEscape(e.category),
                    csvEscape(e.description),
                    e.amount.toString(),
                    csvEscape(e.createdByName),
                    csvEscape(status)
                ).joinToString(",")
            )
        }
        return sb.toString()
    }

    private fun csvEscape(value: String): String {
        val escaped = value.replace("\"", "\"\"")
        return "\"$escaped\""
    }

    fun formatRupiah(amount: Long): String {
        val formatter = NumberFormat.getIntegerInstance(ID_LOCALE)
        val sign = if (amount < 0) "-" else ""
        return "${sign}Rp${formatter.format(kotlin.math.abs(amount))}"
    }

    fun formatMinutes(minutes: Int): String {
        val h = (minutes / 60).coerceIn(0, 23)
        val m = (minutes % 60).coerceIn(0, 59)
        return "%02d:%02d".format(h, m)
    }

    fun dayNameIndonesian(dayOfWeek: Int): String = when (dayOfWeek) {
        1 -> "Sen"
        2 -> "Sel"
        3 -> "Rab"
        4 -> "Kam"
        5 -> "Jum"
        6 -> "Sab"
        7 -> "Min"
        else -> "?"
    }

    fun fullDayNameIndonesian(dayOfWeek: Int): String = when (dayOfWeek) {
        1 -> "Senin"
        2 -> "Selasa"
        3 -> "Rabu"
        4 -> "Kamis"
        5 -> "Jumat"
        6 -> "Sabtu"
        7 -> "Minggu"
        else -> "Hari"
    }

    fun formatWibDateTime(timestamp: Timestamp?): String {
        if (timestamp == null) return "-"
        val sdf = SimpleDateFormat("dd MMM yyyy, HH:mm 'WIB'", ID_LOCALE)
        sdf.timeZone = WIB_TIMEZONE
        return sdf.format(timestamp.toDate())
    }

    fun formatWibDate(timestamp: Timestamp?): String {
        if (timestamp == null) return "-"
        val sdf = SimpleDateFormat("dd MMM yyyy", ID_LOCALE)
        sdf.timeZone = WIB_TIMEZONE
        return sdf.format(timestamp.toDate())
    }

    fun todayDateWib(): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        sdf.timeZone = WIB_TIMEZONE
        return sdf.format(Date())
    }

    fun currentMonthWib(): String {
        val sdf = SimpleDateFormat("yyyy-MM", Locale.US)
        sdf.timeZone = WIB_TIMEZONE
        return sdf.format(Date())
    }

    fun recentMonthsWib(count: Int = 6): List<String> {
        val cal = Calendar.getInstance(WIB_TIMEZONE)
        val sdf = SimpleDateFormat("yyyy-MM", Locale.US)
        sdf.timeZone = WIB_TIMEZONE
        return (0 until count).map { offset ->
            val clone = cal.clone() as Calendar
            clone.add(Calendar.MONTH, -offset)
            sdf.format(clone.time)
        }
    }

    fun formatMonthLabel(yyyyMM: String): String {
        return try {
            val parser = SimpleDateFormat("yyyy-MM", Locale.US)
            parser.timeZone = WIB_TIMEZONE
            val date = parser.parse(yyyyMM) ?: return yyyyMM
            val out = SimpleDateFormat("MMMM yyyy", ID_LOCALE)
            out.timeZone = WIB_TIMEZONE
            out.format(date)
        } catch (_: Exception) {
            yyyyMM
        }
    }

    fun formatShortMonthLabel(yyyyMM: String): String {
        return try {
            val parser = SimpleDateFormat("yyyy-MM", Locale.US)
            parser.timeZone = WIB_TIMEZONE
            val date = parser.parse(yyyyMM) ?: return yyyyMM
            val out = SimpleDateFormat("MMM", ID_LOCALE)
            out.timeZone = WIB_TIMEZONE
            out.format(date)
        } catch (_: Exception) {
            yyyyMM
        }
    }
}
