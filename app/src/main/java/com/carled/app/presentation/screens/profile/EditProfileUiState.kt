package com.carled.app.presentation.screens.profile

data class EditProfileUiState(
    val email: String = "",
    val fullName: String = "",
    val phone: String = "",
    val birthDate: String = "",
    val avatarUrl: String? = null,
    val coverUrl: String? = null,
    val uploadingTarget: String? = null, // "avatar" | "cover" | null
    val isSaving: Boolean = false,
    val errorMessage: String? = null,
    val successMessage: String? = null
) {
    val isBusy: Boolean
        get() = isSaving || uploadingTarget != null
}
