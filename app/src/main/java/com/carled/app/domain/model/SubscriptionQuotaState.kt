package com.carled.app.domain.model

import com.carled.app.core.common.Resource
import com.carled.app.domain.repository.SubscriptionRepository
import com.carled.app.presentation.screens.main.DiyDraftRepository
import com.carled.app.presentation.screens.main.PixelDraft

data class SubscriptionQuotaUiState(
    val textProfilePlan: TextProfilePlan = TextProfilePlan.BASIC,
    val diyDesignPlan: DiyDesignPlan = DiyDesignPlan.BASIC,
    val textProfiles: List<TextProfile> = emptyList(),
    val diyDrafts: List<PixelDraft> = emptyList(),
    val selectedTextProfileIds: Set<String> = emptySet(),
    val selectedDiyDraftIds: Set<String> = emptySet(),
    val verifiedFromServer: Boolean = false,
    val isChecking: Boolean = false,
    val isDeleting: Boolean = false,
    val error: String? = null
) {
    val requiredTextProfileDeletions: Int
        get() = (textProfiles.size - textProfilePlan.limit).coerceAtLeast(0)

    val requiredDiyDraftDeletions: Int
        get() = (diyDrafts.size - diyDesignPlan.limit).coerceAtLeast(0)

    val requiresTrim: Boolean
        get() = verifiedFromServer && (requiredTextProfileDeletions > 0 || requiredDiyDraftDeletions > 0)

    val remainingTextProfilesAfterDelete: Int
        get() = (textProfiles.size - selectedTextProfileIds.size).coerceAtLeast(0)

    val remainingDiyDraftsAfterDelete: Int
        get() = (diyDrafts.size - selectedDiyDraftIds.size).coerceAtLeast(0)

    val isTextProfileSelectionSufficient: Boolean
        get() = selectedTextProfileIds.size >= requiredTextProfileDeletions

    val isDiyDraftSelectionSufficient: Boolean
        get() = selectedDiyDraftIds.size >= requiredDiyDraftDeletions

    val canConfirmTrim: Boolean
        get() = requiresTrim &&
            !isDeleting &&
            !isChecking &&
            isTextProfileSelectionSufficient &&
            isDiyDraftSelectionSufficient
}

class SubscriptionQuotaCoordinator(
    private val subscriptionRepository: SubscriptionRepository,
    private val textProfilePlanProvider: ServerTextProfilePlanProvider,
    private val diyDesignPlanProvider: ServerDiyDesignPlanProvider,
    private val textProfileRepository: TextProfileRepository,
    private val diyDraftRepository: DiyDraftRepository
) {
    suspend fun checkQuota(currentState: SubscriptionQuotaUiState): SubscriptionQuotaUiState {
        return when (val result = subscriptionRepository.getActiveSubscriptions()) {
            is Resource.Success -> {
                val resolvedTextPlan = textProfilePlanProvider.applySubscriptions(result.data)
                val resolvedDiyPlan = diyDesignPlanProvider.applySubscriptions(result.data)
                val profiles = textProfileRepository.list()
                val drafts = diyDraftRepository.drafts()

                val needTrimProfiles = (profiles.size - resolvedTextPlan.limit).coerceAtLeast(0) > 0
                val needTrimDrafts = (drafts.size - resolvedDiyPlan.limit).coerceAtLeast(0) > 0

                val validProfileIds = profiles.mapTo(mutableSetOf()) { it.id }
                val validDraftIds = drafts.mapTo(mutableSetOf()) { it.id }

                currentState.copy(
                    textProfilePlan = resolvedTextPlan,
                    diyDesignPlan = resolvedDiyPlan,
                    textProfiles = profiles,
                    diyDrafts = drafts,
                    selectedTextProfileIds = if (needTrimProfiles) {
                        currentState.selectedTextProfileIds.intersect(validProfileIds)
                    } else {
                        emptySet()
                    },
                    selectedDiyDraftIds = if (needTrimDrafts) {
                        currentState.selectedDiyDraftIds.intersect(validDraftIds)
                    } else {
                        emptySet()
                    },
                    verifiedFromServer = true,
                    isChecking = false,
                    error = null
                )
            }
            is Resource.Error -> {
                currentState.copy(
                    isChecking = false,
                    error = if (currentState.requiresTrim) result.message else null
                )
            }
            else -> currentState.copy(isChecking = false)
        }
    }

    fun toggleTextProfileSelection(
        state: SubscriptionQuotaUiState,
        id: String
    ): SubscriptionQuotaUiState {
        if (state.requiredTextProfileDeletions <= 0 || state.textProfiles.none { it.id == id }) {
            return state
        }
        val next = state.selectedTextProfileIds.toMutableSet().apply {
            if (!add(id)) remove(id)
        }
        return state.copy(selectedTextProfileIds = next, error = null)
    }

    fun toggleDiyDraftSelection(
        state: SubscriptionQuotaUiState,
        id: String
    ): SubscriptionQuotaUiState {
        if (state.requiredDiyDraftDeletions <= 0 || state.diyDrafts.none { it.id == id }) {
            return state
        }
        val next = state.selectedDiyDraftIds.toMutableSet().apply {
            if (!add(id)) remove(id)
        }
        return state.copy(selectedDiyDraftIds = next, error = null)
    }

    fun confirmDeleteSelected(state: SubscriptionQuotaUiState): SubscriptionQuotaUiState {
        require(state.canConfirmTrim) { "Vui lòng chọn đủ số lượng mục cần xóa." }

        state.selectedTextProfileIds.forEach { textProfileRepository.delete(it) }
        state.selectedDiyDraftIds.forEach { diyDraftRepository.delete(it) }

        val remainingProfiles = textProfileRepository.list()
        val remainingDrafts = diyDraftRepository.drafts()

        return state.copy(
            textProfiles = remainingProfiles,
            diyDrafts = remainingDrafts,
            selectedTextProfileIds = emptySet(),
            selectedDiyDraftIds = emptySet(),
            isDeleting = false,
            error = null
        )
    }
}

