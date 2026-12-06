package com.example.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ClassModulesRepository
import com.example.data.EmailNotificationRepository
import com.example.data.IdentityRepository
import com.example.data.NotificationSettings
import com.example.data.RosterRepository
import com.example.data.UserPreferencesRepository
import com.example.data.unwrapFirestoreMessage
import com.example.domain.Announcement
import com.example.domain.AnnouncementCategory
import com.example.domain.Assignment
import com.example.domain.BlockedUser
import com.example.domain.ClaimConflict
import com.example.domain.ClassRole
import com.example.domain.DirectoryMember
import com.example.domain.DomainRules
import com.example.domain.DocumentationItem
import com.example.domain.EmailSubscription
import com.example.domain.EmailWebhookConfig
import com.example.domain.ForumComment
import com.example.domain.ForumPost
import com.example.domain.IuranLock
import com.example.domain.LearningMaterial
import com.example.domain.LedgerDeletionAudit
import com.example.domain.LedgerEntry
import com.example.domain.LedgerType
import com.example.domain.Permission
import com.example.domain.Poll
import com.example.domain.PollVote
import com.example.domain.RosterClaim
import com.example.domain.RosterEntry
import com.example.domain.ScheduleEntry
import com.example.domain.TaskProgressStatus
import com.example.domain.UiState
import com.example.notifications.AppNotificationItem
import com.example.notifications.CelciusBackgroundScheduler
import com.example.notifications.CelciusBackgroundSyncRunner
import com.example.notifications.CelciusNotificationCoordinator
import com.example.notifications.CelciusNotificationEvaluator
import com.example.notifications.CelciusNotificationHelper
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class CelciusMainViewModel(
    private val appContext: Context,
    private val identityRepository: IdentityRepository,
    private val rosterRepository: RosterRepository,
    private val modulesRepository: ClassModulesRepository,
    private val emailRepository: EmailNotificationRepository,
    private val prefsRepository: UserPreferencesRepository,
    val currentUserId: String,
    val currentUserEmail: String?,
    val className: String,
    val rosterEntry: RosterEntry
) : ViewModel() {

    val currentRole: ClassRole get() = rosterEntry.roleEnum()
    val currentName: String get() = rosterEntry.fullName

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private fun <T> Flow<T>.toUiStateFlow(tag: String, fallbackError: String): StateFlow<UiState<T>> {
        return map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val fe = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fe == null && error is CancellationException) throw error
                Log.w("CelciusVM:$tag", "Stream error", fe ?: error)
                emit(UiState.Error(unwrapFirestoreMessage(error, fallbackError)))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )
    }

    val directoryState: StateFlow<UiState<List<DirectoryMember>>> =
        modulesRepository.observeDirectory().toUiStateFlow("dir", "Gagal memuat direktori.")

    val schedulesState: StateFlow<UiState<List<ScheduleEntry>>> =
        modulesRepository.observeSchedules().toUiStateFlow("sch", "Gagal memuat jadwal.")

    val assignmentsState: StateFlow<UiState<List<Assignment>>> =
        modulesRepository.observeAssignments().toUiStateFlow("asg", "Gagal memuat tugas.")

    val taskProgressState: StateFlow<UiState<Map<String, TaskProgressStatus>>> =
        modulesRepository.observeMyTaskProgress(currentUserId).toUiStateFlow("prog", "Gagal memuat progres tugas.")

    val announcementsState: StateFlow<UiState<List<Announcement>>> =
        modulesRepository.observeAnnouncements().toUiStateFlow("ann", "Gagal memuat pengumuman.")

    val materialsState: StateFlow<UiState<List<LearningMaterial>>> =
        modulesRepository.observeMaterials().toUiStateFlow("mat", "Gagal memuat materi.")

    val documentationState: StateFlow<UiState<List<DocumentationItem>>> =
        modulesRepository.observeDocumentation().toUiStateFlow("doc", "Gagal memuat dokumentasi.")

    val ledgerState: StateFlow<UiState<List<LedgerEntry>>> =
        modulesRepository.observeLedger().toUiStateFlow("led", "Gagal memuat kas kelas.")

    val ledgerDeletionsState: StateFlow<UiState<List<LedgerDeletionAudit>>> =
        modulesRepository.observeLedgerDeletions().toUiStateFlow("del", "Gagal memuat riwayat penghapusan.")

    val iuranLocksState: StateFlow<UiState<List<IuranLock>>> =
        modulesRepository.observeIuranLocks().toUiStateFlow("iur", "Gagal memuat status iuran.")

    val pollsState: StateFlow<UiState<List<Poll>>> =
        modulesRepository.observePolls().toUiStateFlow("pol", "Gagal memuat polling.")

    val postsState: StateFlow<UiState<List<ForumPost>>> =
        modulesRepository.observePosts().toUiStateFlow("pst", "Gagal memuat forum.")

    val defaultIuranAmount: StateFlow<Long> = prefsRepository.defaultIuranAmount
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), 20000L)

    val notificationSettings: StateFlow<NotificationSettings> = prefsRepository.notificationSettings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), NotificationSettings())

    val notificationPermissionPrompted: StateFlow<Boolean> = prefsRepository.notificationPermissionPrompted
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), true)

    val lastBackgroundSync: StateFlow<Pair<Long, String>> = prefsRepository.lastBackgroundSync
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), 0L to "")

    val myEmailSubscriptionState: StateFlow<UiState<EmailSubscription?>> =
        emailRepository.observeMyEmailSubscription(currentUserId)
            .toUiStateFlow("email_sub", "Gagal memuat status notifikasi email.")

    val emailWebhookConfigState: StateFlow<UiState<EmailWebhookConfig?>> =
        if (currentRole.hasPermission(Permission.MANAGE_ROSTER_ROLES)) {
            emailRepository.observeEmailWebhookConfig()
                .toUiStateFlow("email_cfg", "Gagal memuat pengaturan email kelas.")
        } else {
            MutableStateFlow(UiState.Success(null))
        }

    private data class CoreUiStates(
        val ann: UiState<List<Announcement>>,
        val asg: UiState<List<Assignment>>,
        val prog: UiState<Map<String, TaskProgressStatus>>,
        val sch: UiState<List<ScheduleEntry>>,
        val pol: UiState<List<Poll>>
    )

    private data class SyncSnapshot(
        val announcements: List<Announcement>,
        val assignments: List<Assignment>,
        val progressMap: Map<String, TaskProgressStatus>,
        val schedules: List<ScheduleEntry>,
        val polls: List<Poll>,
        val posts: List<ForumPost>,
        val settings: NotificationSettings
    )

    private val combinedModulesFlow = combine(
        announcementsState,
        assignmentsState,
        taskProgressState,
        schedulesState,
        pollsState
    ) { ann, asg, prog, sch, pol ->
        CoreUiStates(ann, asg, prog, sch, pol)
    }

    val notificationInbox: StateFlow<List<AppNotificationItem>> = combine(
        combinedModulesFlow,
        postsState,
        prefsRepository.readAlertIds
    ) { core, pst, readIds ->
        val ann = (core.ann as? UiState.Success)?.data.orEmpty()
        val asg = (core.asg as? UiState.Success)?.data.orEmpty()
        val prog = (core.prog as? UiState.Success)?.data.orEmpty()
        val sch = (core.sch as? UiState.Success)?.data.orEmpty()
        val pol = (core.pol as? UiState.Success)?.data.orEmpty()
        val posts = (pst as? UiState.Success)?.data.orEmpty()

        CelciusNotificationEvaluator.buildInboxItems(
            announcements = ann,
            assignments = asg,
            progressMap = prog,
            schedules = sch,
            polls = pol,
            posts = posts,
            readAlertIds = readIds
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val unreadNotificationCount: StateFlow<Int> = notificationInbox
        .map { items -> items.count { it.isUnread } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), 0)

    init {
        CelciusNotificationHelper.ensureChannels(appContext)
        CelciusBackgroundScheduler.ensurePeriodicSyncScheduled(appContext)

        viewModelScope.launch {
            emailRepository.ensureDefaultEmailSubscription(
                uid = currentUserId,
                email = currentUserEmail,
                fullName = currentName
            )
        }

        viewModelScope.launch {
            combine(
                combinedModulesFlow,
                postsState,
                notificationSettings
            ) { core, pst, settings ->
                val ann = core.ann as? UiState.Success
                val asg = core.asg as? UiState.Success
                val prog = core.prog as? UiState.Success
                val sch = core.sch as? UiState.Success
                val pol = core.pol as? UiState.Success
                val postSuccess = pst as? UiState.Success
                if (ann != null && asg != null && prog != null && sch != null && pol != null && postSuccess != null) {
                    SyncSnapshot(
                        announcements = ann.data,
                        assignments = asg.data,
                        progressMap = prog.data,
                        schedules = sch.data,
                        polls = pol.data,
                        posts = postSuccess.data,
                        settings = settings
                    )
                } else {
                    null
                }
            }
                .debounce(350L)
                .collectLatest { snap ->
                    if (snap != null) {
                        CelciusNotificationCoordinator.processSnapshot(
                            context = appContext,
                            prefsRepository = prefsRepository,
                            currentUid = currentUserId,
                            announcements = snap.announcements,
                            assignments = snap.assignments,
                            progressMap = snap.progressMap,
                            schedules = snap.schedules,
                            polls = snap.polls,
                            posts = snap.posts
                        )
                    }
                }
        }
    }

    // Officer-only streams (gated by role so non-officers never attach forbidden listeners)
    val rosterState: StateFlow<UiState<List<RosterEntry>>> =
        if (currentRole.hasPermission(Permission.MANAGE_ROSTER_ROLES)) {
            rosterRepository.observeRoster().toUiStateFlow("ros", "Gagal memuat daftar kelas.")
        } else {
            MutableStateFlow(UiState.Success(emptyList()))
        }

    val rosterClaimsState: StateFlow<UiState<List<RosterClaim>>> =
        if (currentRole.hasPermission(Permission.MANAGE_ROSTER_ROLES)) {
            rosterRepository.observeRosterClaims().toUiStateFlow("rcl", "Gagal memuat status klaim.")
        } else {
            MutableStateFlow(UiState.Success(emptyList()))
        }

    val blockedUsersState: StateFlow<UiState<List<BlockedUser>>> =
        if (currentRole.hasPermission(Permission.MANAGE_ROSTER_ROLES)) {
            rosterRepository.observeBlockedUsers().toUiStateFlow("blk", "Gagal memuat daftar blokir.")
        } else {
            MutableStateFlow(UiState.Success(emptyList()))
        }

    val claimConflictsState: StateFlow<UiState<List<ClaimConflict>>> =
        if (currentRole.hasPermission(Permission.MANAGE_ROSTER_ROLES)) {
            rosterRepository.observeClaimConflicts().toUiStateFlow("cnf", "Gagal memuat peringatan nama kembar.")
        } else {
            MutableStateFlow(UiState.Success(emptyList()))
        }

    // Selected poll/post detail observation
    private val _selectedPollId = MutableStateFlow<String?>(null)
    val selectedPollVotes: StateFlow<List<PollVote>> = _selectedPollId
        .flatMapLatest { id ->
            if (id.isNullOrBlank()) flowOf(emptyList())
            else modulesRepository.observePollVotes(id).catch { emit(emptyList()) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _selectedPostId = MutableStateFlow<String?>(null)
    val selectedPostComments: StateFlow<List<ForumComment>> = _selectedPostId
        .flatMapLatest { id ->
            if (id.isNullOrBlank()) flowOf(emptyList())
            else modulesRepository.observeComments(id).catch { emit(emptyList()) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    fun selectPoll(pollId: String?) {
        _selectedPollId.value = pollId
    }

    fun selectPost(postId: String?) {
        _selectedPostId.value = postId
    }

    fun clearFeedback() {
        _toastMessage.value = null
        _errorMessage.value = null
    }

    // --- Notifications ---
    fun updateNotificationSettings(transform: (NotificationSettings) -> NotificationSettings) {
        viewModelScope.launch {
            prefsRepository.updateNotificationSettings(transform)
            val updated = prefsRepository.getNotificationSettings()
            if (updated.notificationsEnabled) {
                CelciusBackgroundScheduler.ensurePeriodicSyncScheduled(appContext)
            } else {
                CelciusBackgroundScheduler.cancelPeriodicSync(appContext)
                CelciusBackgroundScheduler.scheduleLocalReminders(appContext, emptyList())
            }
        }
    }

    fun markPermissionPrompted() {
        viewModelScope.launch {
            prefsRepository.setNotificationPermissionPrompted(true)
        }
    }

    fun markNotificationRead(alertId: String) {
        viewModelScope.launch {
            prefsRepository.markAlertsRead(listOf(alertId))
        }
    }

    fun markAllNotificationsRead() {
        val ids = notificationInbox.value.map { it.id }
        if (ids.isEmpty()) return
        viewModelScope.launch {
            prefsRepository.markAlertsRead(ids)
            _toastMessage.value = "Semua notifikasi ditandai sudah dibaca."
        }
    }

    fun sendTestNotification() {
        val sent = CelciusNotificationHelper.showTestNotification(appContext)
        if (sent) {
            _toastMessage.value = "Notifikasi uji coba dikirim. Cek bilah status HP Anda."
        } else {
            _errorMessage.value = "Izin notifikasi belum aktif di perangkat. Aktifkan izin terlebih dahulu."
        }
    }

    fun scheduleDelayedTestNotification() {
        if (!CelciusNotificationHelper.hasNotificationPermission(appContext)) {
            _errorMessage.value = "Izin notifikasi belum aktif di perangkat. Aktifkan izin terlebih dahulu."
            return
        }
        CelciusBackgroundScheduler.scheduleDelayedTestNotification(appContext, 10_000L)
        _toastMessage.value = if (CelciusBackgroundScheduler.canScheduleExactReminders(appContext)) {
            "Keluar atau kunci HP sekarang — notifikasi uji akan muncul dalam 10 detik."
        } else {
            "Uji dijadwalkan, tetapi Alarm & Pengingat belum aktif sehingga HP bisa menundanya beberapa menit."
        }
    }

    fun syncNowFromServer() {
        viewModelScope.launch {
            _isBusy.value = true
            val ok = withContext(Dispatchers.IO) {
                CelciusBackgroundSyncRunner.syncNow(appContext)
            }
            _isBusy.value = false
            if (ok) {
                _toastMessage.value = "Sinkronisasi server selesai."
            } else {
                _errorMessage.value = "Sinkronisasi gagal atau notifikasi nonaktif."
            }
        }
    }

    fun toggleEmailNotifications(enabled: Boolean) {
        runMutation(
            if (enabled) "Notifikasi email diaktifkan untuk $currentUserEmail."
            else "Notifikasi email dinonaktifkan."
        ) {
            emailRepository.setMyEmailSubscription(
                uid = currentUserId,
                email = currentUserEmail,
                fullName = currentName,
                enabled = enabled
            )
        }
    }

    fun saveEmailWebhookAndTest(
        webhookUrl: String,
        secret: String,
        enabled: Boolean,
        sendTest: Boolean
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            _errorMessage.value = null
            val saveRes = emailRepository.saveEmailWebhookConfig(webhookUrl, secret, enabled)
            if (saveRes.isFailure) {
                _isBusy.value = false
                _errorMessage.value = saveRes.exceptionOrNull()?.message ?: "Gagal menyimpan pengaturan email."
                return@launch
            }
            if (sendTest) {
                val testRes = emailRepository.sendTestEmailWebhook(
                    webhookUrl = webhookUrl,
                    secret = secret,
                    recipientEmail = currentUserEmail,
                    className = className,
                    senderName = currentName
                )
                _isBusy.value = false
                testRes.onSuccess {
                    _toastMessage.value = "Pengaturan disimpan & email uji coba dikirim ke ${currentUserEmail ?: "email Anda"}."
                }.onFailure { e ->
                    _errorMessage.value = "Pengaturan tersimpan, tetapi uji kirim gagal: ${e.message}"
                }
            } else {
                _isBusy.value = false
                _toastMessage.value = if (enabled) {
                    "Pengaturan notifikasi email otomatis disimpan dan diaktifkan."
                } else {
                    "Pengaturan notifikasi email disimpan (nonaktif)."
                }
            }
        }
    }

    private fun dispatchEmailInBackground(
        categoryLabel: String,
        title: String,
        summary: String
    ) {
        viewModelScope.launch {
            val res = emailRepository.dispatchEmailNotification(
                className = className,
                categoryLabel = categoryLabel,
                title = title,
                summary = summary,
                authorName = currentName
            )
            res.onSuccess { count ->
                if (count > 0) {
                    _toastMessage.value = "Notifikasi email dikirim ke $count anggota."
                }
            }.onFailure { e ->
                Log.w("CelciusVM:email", "Email dispatch failed", e)
                _errorMessage.value = "Info tersimpan di aplikasi, namun email gagal dikirim: ${e.message}"
            }
        }
    }

    private fun runMutation(successMessage: String, block: suspend () -> Result<Unit>) {
        viewModelScope.launch {
            _isBusy.value = true
            _errorMessage.value = null
            val res = block()
            _isBusy.value = false
            res.onSuccess {
                _toastMessage.value = successMessage
            }.onFailure { e ->
                _errorMessage.value = e.message ?: "Terjadi kesalahan."
            }
        }
    }

    // --- Identity & Profile ---
    fun releaseClaim() {
        viewModelScope.launch {
            prefsRepository.clearNotificationState()
            CelciusBackgroundScheduler.scheduleLocalReminders(appContext, emptyList())
        }
        runMutation("Klaim dilepas. Silakan masukkan identitas baru.") {
            identityRepository.releaseClaim(rosterEntry.id)
        }
    }

    fun deleteMyAccount() {
        viewModelScope.launch {
            prefsRepository.clearNotificationState()
            CelciusBackgroundScheduler.cancelPeriodicSync(appContext)
            CelciusBackgroundScheduler.scheduleLocalReminders(appContext, emptyList())
        }
        runMutation("Akun dihapus. Riwayat kas tetap terjaga.") {
            identityRepository.deleteMyAccount(rosterEntry.id)
        }
    }

    fun updateMyDirectoryProfile(optedIn: Boolean, email: String?, phone: String?, bio: String?) {
        runMutation("Profil direktori diperbarui.") {
            rosterRepository.updateMyDirectoryProfile(rosterEntry.id, optedIn, email, phone, bio)
        }
    }

    // --- Schedules ---
    fun saveSchedule(
        existingId: String?,
        courseName: String,
        lecturer: String,
        room: String,
        dayOfWeek: Int,
        startMinutes: Int,
        endMinutes: Int
    ) {
        val current = (schedulesState.value as? UiState.Success)?.data.orEmpty()
        runMutation(if (existingId == null) "Jadwal ditambahkan." else "Jadwal diperbarui.") {
            modulesRepository.saveSchedule(existingId, courseName, lecturer, room, dayOfWeek, startMinutes, endMinutes, current)
        }
    }

    fun deleteSchedule(id: String) {
        runMutation("Jadwal dihapus.") { modulesRepository.deleteSchedule(id) }
    }

    // --- Assignments & Private Task Progress ---
    fun saveAssignment(
        existingId: String?,
        course: String,
        title: String,
        description: String,
        deadline: Timestamp,
        link: String?
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            _errorMessage.value = null
            val res = modulesRepository.saveAssignment(existingId, course, title, description, deadline, link)
            _isBusy.value = false
            res.onSuccess {
                _toastMessage.value = if (existingId == null) "Tugas ditambahkan." else "Tugas diperbarui."
                if (existingId == null) {
                    val deadlineStr = DomainRules.formatWibDateTime(deadline)
                    val emailBody = buildString {
                        append("Mata Kuliah: ${course.trim()}\n")
                        append("Tenggat: $deadlineStr\n")
                        if (description.isNotBlank()) {
                            append("\n${description.trim()}")
                        }
                        if (!link.isNullOrBlank()) {
                            append("\n\nTautan: ${link.trim()}")
                        }
                    }
                    dispatchEmailInBackground(
                        categoryLabel = "Tugas Baru",
                        title = "${course.trim()} - ${title.trim()}",
                        summary = emailBody
                    )
                }
            }.onFailure { e ->
                _errorMessage.value = e.message ?: "Terjadi kesalahan."
            }
        }
    }

    fun deleteAssignment(id: String) {
        runMutation("Tugas dihapus.") { modulesRepository.deleteAssignment(id) }
    }

    fun setTaskStatus(assignmentId: String, status: TaskProgressStatus) {
        runMutation("Status tugas: ${status.label}") {
            modulesRepository.setTaskStatus(assignmentId, status)
        }
    }

    // --- Announcements ---
    fun saveAnnouncement(
        existingId: String?,
        title: String,
        body: String,
        category: AnnouncementCategory,
        pinned: Boolean
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            _errorMessage.value = null
            val res = modulesRepository.saveAnnouncement(existingId, title, body, category, pinned, currentName)
            _isBusy.value = false
            res.onSuccess {
                _toastMessage.value = if (existingId == null) "Pengumuman dipublikasikan." else "Pengumuman diperbarui."
                if (existingId == null) {
                    dispatchEmailInBackground(
                        categoryLabel = "Pengumuman (${category.label})",
                        title = title.trim(),
                        summary = body.trim()
                    )
                }
            }.onFailure { e ->
                _errorMessage.value = e.message ?: "Terjadi kesalahan."
            }
        }
    }

    fun deleteAnnouncement(id: String) {
        runMutation("Pengumuman dihapus.") { modulesRepository.deleteAnnouncement(id) }
    }

    // --- Materials ---
    fun saveMaterial(existingId: String?, course: String, title: String, description: String, link: String) {
        runMutation(if (existingId == null) "Materi ditambahkan." else "Materi diperbarui.") {
            modulesRepository.saveMaterial(existingId, course, title, description, link, currentName)
        }
    }

    fun deleteMaterial(id: String) {
        runMutation("Materi dihapus.") { modulesRepository.deleteMaterial(id) }
    }

    // --- Documentation ---
    fun saveDocumentation(
        existingId: String?,
        title: String,
        activityName: String,
        activityDate: String,
        link: String,
        note: String?
    ) {
        runMutation(if (existingId == null) "Dokumentasi ditambahkan." else "Dokumentasi diperbarui.") {
            modulesRepository.saveDocumentation(existingId, title, activityName, activityDate, link, note, currentName)
        }
    }

    fun deleteDocumentation(id: String) {
        runMutation("Dokumentasi dihapus.") { modulesRepository.deleteDocumentation(id) }
    }

    // --- Ledger & Iuran ---
    fun addLedgerEntry(
        type: LedgerType,
        amount: Long,
        category: String,
        description: String,
        entryDate: String,
        receiptUrl: String?
    ) {
        val current = (ledgerState.value as? UiState.Success)?.data.orEmpty()
        runMutation("Transaksi kas dicatat.") {
            modulesRepository.addLedgerEntry(type, amount, category, description, entryDate, receiptUrl, currentName, current)
        }
    }

    fun reverseLedgerEntry(target: LedgerEntry, reason: String) {
        val current = (ledgerState.value as? UiState.Success)?.data.orEmpty()
        runMutation("Transaksi kas berhasil dibalik.") {
            modulesRepository.reverseLedgerEntry(target, reason, currentName, current)
        }
    }

    fun deleteLedgerEntry(target: LedgerEntry, reason: String) {
        val current = (ledgerState.value as? UiState.Success)?.data.orEmpty()
        runMutation("Transaksi dihapus & dicatat di Riwayat Penghapusan.") {
            modulesRepository.deleteLedgerEntry(target, reason, currentName, current)
        }
    }

    fun markIuranPaid(member: DirectoryMember, iuranMonth: String, amount: Long) {
        viewModelScope.launch {
            prefsRepository.setDefaultIuranAmount(amount)
        }
        runMutation("Iuran ${member.fullName} ditandai Lunas.") {
            modulesRepository.markIuranPaid(member, iuranMonth, amount, currentName)
        }
    }

    // --- Community: Polls & Forum ---
    fun createPoll(question: String, options: List<String>, expiresAt: Timestamp?) {
        viewModelScope.launch {
            _isBusy.value = true
            _errorMessage.value = null
            val res = modulesRepository.createPoll(question, options, expiresAt, currentName)
            _isBusy.value = false
            res.onSuccess {
                _toastMessage.value = "Polling dibuat."
                val optsText = options.map { it.trim() }.filter { it.isNotEmpty() }.joinToString("\n• ", prefix = "• ")
                dispatchEmailInBackground(
                    categoryLabel = "Polling Kelas",
                    title = question.trim(),
                    summary = "Pilihan suara:\n$optsText"
                )
            }.onFailure { e ->
                _errorMessage.value = e.message ?: "Terjadi kesalahan."
            }
        }
    }

    fun castVote(pollId: String, optionIndex: Int) {
        runMutation("Suara Anda berhasil dikirim.") {
            modulesRepository.castVote(pollId, optionIndex)
        }
    }

    fun deletePoll(pollId: String) {
        runMutation("Polling dihapus.") { modulesRepository.deletePoll(pollId) }
    }

    fun savePost(existingId: String?, title: String, body: String) {
        runMutation(if (existingId == null) "Postingan dikirim." else "Postingan diperbarui.") {
            modulesRepository.savePost(existingId, title, body, currentName, currentRole)
        }
    }

    fun togglePostHidden(postId: String, hidden: Boolean) {
        runMutation(if (hidden) "Postingan disembunyikan." else "Postingan ditampilkan kembali.") {
            modulesRepository.togglePostHidden(postId, hidden)
        }
    }

    fun deletePost(postId: String) {
        runMutation("Postingan dihapus.") { modulesRepository.deletePost(postId) }
    }

    fun addComment(postId: String, body: String) {
        runMutation("Komentar ditambahkan.") {
            modulesRepository.addComment(postId, body, currentName, currentRole)
        }
    }

    fun deleteComment(postId: String, commentId: String) {
        runMutation("Komentar dihapus.") { modulesRepository.deleteComment(postId, commentId) }
    }

    // --- Officer Roster & Role Management ---
    fun upsertRosterEntry(existing: RosterEntry?, fullName: String, nimSuffix: String, role: ClassRole) {
        val current = (rosterState.value as? UiState.Success)?.data.orEmpty()
        runMutation(if (existing == null) "Anggota ditambahkan ke daftar kelas." else "Data anggota diperbarui.") {
            rosterRepository.upsertRosterEntry(existing, fullName, nimSuffix, role, current)
        }
    }

    fun deleteRosterEntry(entry: RosterEntry) {
        val current = (rosterState.value as? UiState.Success)?.data.orEmpty()
        runMutation("Anggota dihapus dari daftar kelas.") {
            rosterRepository.deleteRosterEntry(entry, current)
        }
    }

    fun setRosterRole(entry: RosterEntry, newRole: ClassRole) {
        val current = (rosterState.value as? UiState.Success)?.data.orEmpty()
        runMutation("Peran ${entry.fullName} diubah menjadi ${newRole.label}.") {
            rosterRepository.setRosterRole(entry, newRole, current)
        }
    }

    fun bulkImportRoster(rawText: String) {
        val current = (rosterState.value as? UiState.Success)?.data.orEmpty()
        viewModelScope.launch {
            _isBusy.value = true
            _errorMessage.value = null
            val res = rosterRepository.bulkImportRoster(rawText, current)
            _isBusy.value = false
            res.onSuccess { count ->
                _toastMessage.value = "$count anggota berhasil diimpor."
            }.onFailure { e ->
                _errorMessage.value = e.message ?: "Gagal mengimpor CSV."
            }
        }
    }

    fun blockAccount(targetUid: String, rosterId: String, reason: String) {
        runMutation("Akun diblokir dan slot nama dibuka kembali.") {
            rosterRepository.blockAccount(targetUid, rosterId, reason)
        }
    }

    fun unblockAccount(targetUid: String) {
        runMutation("Blokir akun dibuka.") {
            rosterRepository.unblockAccount(targetUid)
        }
    }

    fun dismissConflict(conflictId: String) {
        runMutation("Peringatan ditutup.") {
            rosterRepository.dismissConflict(conflictId)
        }
    }
}
