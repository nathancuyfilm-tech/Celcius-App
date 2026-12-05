package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.IdentityRepository
import com.example.data.unwrapFirestoreMessage
import com.example.domain.BlockedUser
import com.example.domain.ClassConfig
import com.example.domain.DomainRules
import com.example.domain.IdentityClaim
import com.example.domain.RosterEntry
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface ClaimGateState {
    data object Loading : ClaimGateState
    data class Blocked(val blockedUser: BlockedUser) : ClaimGateState
    data class NeedsClaim(
        val needsBootstrap: Boolean,
        val infoBanner: String? = null
    ) : ClaimGateState
    data class Claimed(
        val classConfig: ClassConfig?,
        val claim: IdentityClaim,
        val roster: RosterEntry
    ) : ClaimGateState
    data class Error(val message: String) : ClaimGateState
}

@OptIn(ExperimentalCoroutinesApi::class)
class ClaimViewModel(
    private val identityRepository: IdentityRepository,
    private val currentUserId: String
) : ViewModel() {

    private val _actionLoading = MutableStateFlow(false)
    val actionLoading: StateFlow<Boolean> = _actionLoading.asStateFlow()

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    private val _actionError = MutableStateFlow<String?>(null)
    val actionError: StateFlow<String?> = _actionError.asStateFlow()

    val gateState: StateFlow<ClaimGateState> = combine(
        identityRepository.observeClassConfig(),
        identityRepository.observeMyBlockedStatus(currentUserId),
        identityRepository.observeMyClaim(currentUserId)
    ) { config, blocked, claim ->
        Triple(config, blocked, claim)
    }.flatMapLatest { (config, blocked, claim) ->
        if (blocked != null) {
            flowOf(ClaimGateState.Blocked(blocked))
        } else if (claim == null) {
            flowOf(ClaimGateState.NeedsClaim(needsBootstrap = config == null))
        } else {
            identityRepository.observeMyRosterEntry(claim.rosterId).combine(flowOf(config)) { roster, cfg ->
                when {
                    roster == null -> ClaimGateState.NeedsClaim(
                        needsBootstrap = cfg == null,
                        infoBanner = "Data identitas Anda tidak lagi ditemukan di daftar kelas. Silakan klaim ulang."
                    )
                    roster.normalisedName != claim.claimedName ||
                        roster.nimSuffix != claim.claimedNimSuffix ||
                        !DomainRules.isValidRosterNimSuffix(roster.nimSuffix) ->
                        ClaimGateState.NeedsClaim(
                            needsBootstrap = false,
                            infoBanner = "Nama atau akhiran NIM Anda diubah oleh pengurus. Silakan klaim ulang."
                        )
                    else -> ClaimGateState.Claimed(cfg, claim, roster)
                }
            }
        }
    }.catch { error ->
        val fe = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
        if (fe == null && error is CancellationException) throw error
        Log.w("ClaimVM", "Error observing claim gate", fe ?: error)
        emit(ClaimGateState.Error(unwrapFirestoreMessage(error, "Gagal memuat status klaim identitas.")))
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = ClaimGateState.Loading
    )

    fun clearFeedback() {
        _actionMessage.value = null
        _actionError.value = null
    }

    fun submitClaim(name: String, nim: String) {
        viewModelScope.launch {
            _actionLoading.value = true
            _actionError.value = null
            _actionMessage.value = null
            val res = identityRepository.claimIdentity(name, nim)
            _actionLoading.value = false
            res.onFailure { e ->
                _actionError.value = e.message ?: "Nama atau akhiran NIM tidak sesuai daftar kelas."
            }
        }
    }

    fun bootstrapClass(className: String, adminName: String, adminNim: String) {
        viewModelScope.launch {
            _actionLoading.value = true
            _actionError.value = null
            _actionMessage.value = null
            val res = identityRepository.bootstrapFirstAdmin(className, adminName, adminNim)
            _actionLoading.value = false
            res.onSuccess {
                _actionMessage.value = "Kelas berhasil dibuat! Silakan masukkan Nama dan Akhiran NIM Anda untuk mengklaim akun Admin pertama."
            }.onFailure { e ->
                _actionError.value = e.message ?: "Gagal menginisialisasi kelas."
            }
        }
    }
}
