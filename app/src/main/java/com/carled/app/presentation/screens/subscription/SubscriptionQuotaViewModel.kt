package com.carled.app.presentation.screens.subscription

import com.carled.app.core.common.userMessage
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.carled.app.domain.model.ServerDiyDesignPlanProvider
import com.carled.app.domain.model.ServerTextProfilePlanProvider
import com.carled.app.domain.model.SubscriptionQuotaCoordinator
import com.carled.app.domain.model.SubscriptionQuotaUiState
import com.carled.app.domain.model.TextProfileRepository
import com.carled.app.domain.repository.SubscriptionRepository
import com.carled.app.presentation.screens.main.DiyDraftRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class SubscriptionQuotaViewModel(
    subscriptionRepository: SubscriptionRepository,
    textProfilePlanProvider: ServerTextProfilePlanProvider,
    diyDesignPlanProvider: ServerDiyDesignPlanProvider,
    textProfileRepository: TextProfileRepository,
    diyDraftRepository: DiyDraftRepository
) : ViewModel() {

    private val coordinator = SubscriptionQuotaCoordinator(
        subscriptionRepository = subscriptionRepository,
        textProfilePlanProvider = textProfilePlanProvider,
        diyDesignPlanProvider = diyDesignPlanProvider,
        textProfileRepository = textProfileRepository,
        diyDraftRepository = diyDraftRepository
    )

    private val _uiState = MutableStateFlow(SubscriptionQuotaUiState())
    val uiState: StateFlow<SubscriptionQuotaUiState> = _uiState.asStateFlow()

    fun checkQuota(onVerified: (() -> Unit)? = null) {
        val current = _uiState.value
        if (current.isChecking || current.isDeleting) return
        _uiState.update { it.copy(isChecking = true, error = if (it.requiresTrim) null else it.error) }
        viewModelScope.launch {
            try {
                val updated = withContext(Dispatchers.IO) {
                    coordinator.checkQuota(_uiState.value)
                }
                _uiState.value = updated
                if (updated.verifiedFromServer) {
                    onVerified?.invoke()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isChecking = false,
                        error = if (it.requiresTrim) (e.userMessage("Không thể kiểm tra gói hiện tại.")) else null
                    )
                }
            }
        }
    }

    fun toggleTextProfile(id: String) {
        if (_uiState.value.isDeleting || _uiState.value.isChecking) return
        _uiState.update { coordinator.toggleTextProfileSelection(it, id) }
    }

    fun toggleDiyDraft(id: String) {
        if (_uiState.value.isDeleting || _uiState.value.isChecking) return
        _uiState.update { coordinator.toggleDiyDraftSelection(it, id) }
    }

    fun confirmTrim(onCompleted: () -> Unit) {
        val snapshot = _uiState.value
        if (!snapshot.canConfirmTrim) return
        _uiState.update { it.copy(isDeleting = true, error = null) }
        viewModelScope.launch {
            try {
                val updated = withContext(Dispatchers.IO) {
                    coordinator.confirmDeleteSelected(snapshot.copy(isDeleting = false))
                }
                _uiState.value = updated
                if (!updated.requiresTrim) {
                    onCompleted()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isDeleting = false,
                        error = e.userMessage("Không thể xóa các mục đã chọn.")
                    )
                }
            }
        }
    }
}

