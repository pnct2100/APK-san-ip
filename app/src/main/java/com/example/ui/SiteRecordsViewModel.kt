package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.SiteRecordsRepository
import com.example.model.SiteRecord
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface SiteRecordsUiState {
    data object Loading : SiteRecordsUiState
    data class Success(val records: List<SiteRecord>) : SiteRecordsUiState
    data class Error(val message: String) : SiteRecordsUiState
}

class SiteRecordsViewModel(
    private val repository: SiteRecordsRepository,
    private val currentUserId: String
) : ViewModel() {

    val recordsState: StateFlow<SiteRecordsUiState> = repository.observeSiteRecords(currentUserId)
        .map<List<SiteRecord>, SiteRecordsUiState> { SiteRecordsUiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing siteRecords", rootError)
            emit(SiteRecordsUiState.Error(rootError.localizedMessage ?: "Không thể tải hồ sơ từ Cloud"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = SiteRecordsUiState.Loading
        )

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    fun saveSiteRecord(
        customerName: String,
        customerPhone: String?,
        address: String?,
        wifiSsid: String?,
        gatewayIp: String?,
        wanIp: String?,
        deviceSummary: String?,
        handoverNote: String?,
        completedChecklistCount: Int,
        totalChecklistCount: Int,
        onSuccess: () -> Unit
    ) {
        viewModelScope.launch {
            _isSaving.value = true
            val result = repository.addSiteRecord(
                customerName = customerName,
                customerPhone = customerPhone,
                address = address,
                wifiSsid = wifiSsid,
                gatewayIp = gatewayIp,
                wanIp = wanIp,
                deviceSummary = deviceSummary,
                handoverNote = handoverNote,
                completedChecklistCount = completedChecklistCount,
                totalChecklistCount = totalChecklistCount
            )
            _isSaving.value = false
            result.onSuccess {
                _actionMessage.value = "Đã lưu hồ sơ công trình lên đám mây!"
                onSuccess()
            }.onFailure { err ->
                _actionMessage.value = err.localizedMessage ?: "Không thể lưu hồ sơ"
            }
        }
    }

    fun deleteRecord(recordId: String) {
        viewModelScope.launch {
            val res = repository.deleteSiteRecord(recordId)
            res.onSuccess {
                _actionMessage.value = "Đã xóa hồ sơ"
            }.onFailure { err ->
                _actionMessage.value = err.localizedMessage ?: "Không thể xóa hồ sơ"
            }
        }
    }

    fun clearMessage() {
        _actionMessage.value = null
    }

    private companion object {
        const val TAG = "SiteRecordsVM"
    }
}
