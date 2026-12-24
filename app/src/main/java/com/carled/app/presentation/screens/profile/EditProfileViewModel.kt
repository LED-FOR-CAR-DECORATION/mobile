package com.carled.app.presentation.screens.profile

import com.carled.app.core.common.userError
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.carled.app.core.common.Resource
import com.carled.app.data.local.UserPreferences
import com.carled.app.domain.model.User
import com.carled.app.domain.repository.MediaRepository
import com.carled.app.domain.usecase.auth.UpdateProfileCoverUseCase
import com.carled.app.domain.usecase.auth.UpdateProfileUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import java.util.regex.Pattern

/**
 * Backs "Chỉnh sửa thông tin cá nhân":
 * - Avatar & Cover upload via POST /api/media/upload-url (PROFILE_AVATAR / PROFILE_COVER)
 *   followed by PUT /api/users/me (avatar) or PUT /api/users/me/cover (cover).
 * - Editable name, phone (API) and birthDate (local prefs).
 */
class EditProfileViewModel(
    private val user: User,
    private val updateProfileUseCase: UpdateProfileUseCase,
    private val userPreferences: UserPreferences,
    private val updateProfileCoverUseCase: UpdateProfileCoverUseCase? = null,
    private val mediaRepository: MediaRepository? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        EditProfileUiState(
            email = user.email,
            fullName = user.fullName.orEmpty(),
            phone = user.phone.orEmpty(),
            birthDate = userPreferences.getBirthDate(user.id).orEmpty(),
            avatarUrl = user.avatarUrl,
            coverUrl = user.coverUrl
        )
    )
    val uiState: StateFlow<EditProfileUiState> = _uiState.asStateFlow()

    private var isDirty = false

    fun onFullNameChange(value: String) {
        isDirty = true
        _uiState.update { it.copy(fullName = value, errorMessage = null, successMessage = null) }
    }

    fun onPhoneChange(value: String) {
        isDirty = true
        _uiState.update { it.copy(phone = value, errorMessage = null, successMessage = null) }
    }

    fun onBirthDateChange(value: String) {
        isDirty = true
        _uiState.update { it.copy(birthDate = value, errorMessage = null, successMessage = null) }
    }

    fun syncFromUpstream(user: User) {
        _uiState.update { current ->
            if (isDirty) {
                current.copy(
                    avatarUrl = user.avatarUrl,
                    coverUrl = user.coverUrl
                )
            } else {
                current.copy(
                    email = user.email,
                    fullName = user.fullName.orEmpty(),
                    phone = user.phone.orEmpty(),
                    avatarUrl = user.avatarUrl,
                    coverUrl = user.coverUrl
                )
            }
        }
    }

    fun onAvatarPicked(uri: Uri) {
        val repo = mediaRepository ?: run {
            _uiState.update { it.copy(errorMessage = "Không thể tải ảnh đại diện lúc này.") }
            return
        }
        val state = _uiState.value
        val resolvedName = state.fullName.trim()
            .ifBlank { user.fullName?.trim().orEmpty() }
            .ifBlank { user.email.substringBefore("@").trim() }
            .ifBlank { "Khách hàng" }

        viewModelScope.launch {
            _uiState.update { it.copy(uploadingTarget = "avatar", errorMessage = null, successMessage = null) }
            when (val uploadResult = repo.uploadImage(uri, "PROFILE_AVATAR")) {
                is Resource.Error -> _uiState.update {
                    it.copy(uploadingTarget = null, errorMessage = uploadResult.message)
                }
                is Resource.Loading -> Unit
                is Resource.Success -> {
                    val publicUrl = uploadResult.data.trim()
                    if (!isValidProfileImageUrl(publicUrl)) {
                        _uiState.update {
                            it.copy(
                                uploadingTarget = null,
                                errorMessage = userError("Chưa cập nhật được ảnh đại diện. Hãy thử lại.", "Máy chủ trả về đường dẫn ảnh đại diện không hợp lệ.")
                            )
                        }
                        return@launch
                    }
                    val savedPhone = state.phone.trim().ifBlank { null }
                    when (val saveResult = updateProfileUseCase(
                        name = resolvedName,
                        phone = savedPhone,
                        avatar = publicUrl
                    )) {
                        is Resource.Success -> _uiState.update {
                            it.copy(
                                uploadingTarget = null,
                                avatarUrl = saveResult.data.avatarUrl ?: publicUrl,
                                coverUrl = saveResult.data.coverUrl ?: it.coverUrl,
                                successMessage = "Đã cập nhật ảnh đại diện."
                            )
                        }
                        is Resource.Error -> _uiState.update {
                            it.copy(uploadingTarget = null, errorMessage = saveResult.message)
                        }
                        is Resource.Loading -> Unit
                    }
                }
            }
        }
    }

    fun onRemoveAvatar() {
        val state = _uiState.value
        val resolvedName = state.fullName.trim()
            .ifBlank { user.fullName?.trim().orEmpty() }
            .ifBlank { user.email.substringBefore("@").trim() }
            .ifBlank { "Khách hàng" }
        viewModelScope.launch {
            _uiState.update { it.copy(uploadingTarget = "avatar", errorMessage = null, successMessage = null) }
            when (val saveResult = updateProfileUseCase(
                name = resolvedName,
                phone = state.phone.trim().ifBlank { null },
                avatar = null
            )) {
                is Resource.Success -> _uiState.update {
                    it.copy(
                        uploadingTarget = null,
                        avatarUrl = saveResult.data.avatarUrl,
                        successMessage = "Đã xóa ảnh đại diện."
                    )
                }
                is Resource.Error -> _uiState.update {
                    it.copy(uploadingTarget = null, errorMessage = saveResult.message)
                }
                is Resource.Loading -> Unit
            }
        }
    }

    fun onCoverPicked(uri: Uri) {
        val repo = mediaRepository
        val coverUseCase = updateProfileCoverUseCase
        if (repo == null || coverUseCase == null) {
            _uiState.update { it.copy(errorMessage = "Không thể tải ảnh bìa lúc này.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(uploadingTarget = "cover", errorMessage = null, successMessage = null) }
            when (val uploadResult = repo.uploadImage(uri, "PROFILE_COVER")) {
                is Resource.Error -> _uiState.update {
                    it.copy(uploadingTarget = null, errorMessage = uploadResult.message)
                }
                is Resource.Loading -> Unit
                is Resource.Success -> {
                    val publicUrl = uploadResult.data.trim()
                    if (!isValidProfileImageUrl(publicUrl)) {
                        _uiState.update {
                            it.copy(
                                uploadingTarget = null,
                                errorMessage = userError("Chưa cập nhật được ảnh bìa. Hãy thử lại.", "Máy chủ trả về đường dẫn ảnh bìa không hợp lệ.")
                            )
                        }
                        return@launch
                    }
                    when (val saveResult = coverUseCase(publicUrl)) {
                        is Resource.Success -> _uiState.update {
                            it.copy(
                                uploadingTarget = null,
                                coverUrl = saveResult.data.coverUrl ?: publicUrl,
                                avatarUrl = saveResult.data.avatarUrl ?: it.avatarUrl,
                                successMessage = "Đã cập nhật ảnh bìa."
                            )
                        }
                        is Resource.Error -> _uiState.update {
                            it.copy(uploadingTarget = null, errorMessage = saveResult.message)
                        }
                        is Resource.Loading -> Unit
                    }
                }
            }
        }
    }

    fun onRemoveCover() {
        val coverUseCase = updateProfileCoverUseCase ?: run {
            _uiState.update { it.copy(errorMessage = "Không thể xóa ảnh bìa lúc này.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(uploadingTarget = "cover", errorMessage = null, successMessage = null) }
            when (val saveResult = coverUseCase(null)) {
                is Resource.Success -> _uiState.update {
                    it.copy(
                        uploadingTarget = null,
                        coverUrl = saveResult.data.coverUrl,
                        successMessage = "Đã xóa ảnh bìa."
                    )
                }
                is Resource.Error -> _uiState.update {
                    it.copy(uploadingTarget = null, errorMessage = saveResult.message)
                }
                is Resource.Loading -> Unit
            }
        }
    }

    fun submit() {
        val state = _uiState.value

        if (state.fullName.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Vui lòng nhập họ và tên") }
            return
        }

        if (state.birthDate.isNotBlank()) {
            val birthDateError = validateBirthDate(state.birthDate)
            if (birthDateError != null) {
                _uiState.update { it.copy(errorMessage = birthDateError) }
                return
            }
        }

        if (state.phone.isNotBlank() && !PHONE_PATTERN.matcher(state.phone).matches()) {
            _uiState.update { it.copy(errorMessage = "Số điện thoại không hợp lệ (VD: 0901234567)") }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, errorMessage = null, successMessage = null) }

            when (val result = updateProfileUseCase(
                name = state.fullName.trim(),
                phone = state.phone.ifBlank { null },
                avatar = state.avatarUrl
            )) {
                is Resource.Success -> {
                    userPreferences.saveBirthDate(user.id, state.birthDate)
                    isDirty = false
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            fullName = result.data.fullName.orEmpty(),
                            phone = result.data.phone.orEmpty(),
                            avatarUrl = result.data.avatarUrl,
                            coverUrl = result.data.coverUrl,
                            successMessage = "Đã cập nhật thông tin cá nhân!"
                        )
                    }
                }
                is Resource.Error -> _uiState.update { it.copy(isSaving = false, errorMessage = result.message) }
                is Resource.Loading -> _uiState.update { it.copy(isSaving = true) }
            }
        }
    }

    private fun validateBirthDate(birthDate: String): String? {
        if (!DATE_PATTERN.matcher(birthDate).matches()) {
            return "Ngày sinh không hợp lệ, định dạng dd/MM/yyyy"
        }

        val birthMillis = runCatching { dateFormat().parse(birthDate)?.time }.getOrNull()
            ?: return "Ngày sinh không hợp lệ, định dạng dd/MM/yyyy"

        val nowMillis = System.currentTimeMillis()
        if (birthMillis > nowMillis) {
            return "Ngày sinh không được ở trong tương lai"
        }
        if (!isAtLeast13YearsOld(birthMillis, nowMillis)) {
            return "Bạn phải từ 13 tuổi trở lên"
        }
        return null
    }

    private fun isAtLeast13YearsOld(birthMillis: Long, nowMillis: Long): Boolean {
        val utc = TimeZone.getTimeZone("UTC")
        val birth = Calendar.getInstance(utc).apply { timeInMillis = birthMillis }
        val now = Calendar.getInstance(utc).apply { timeInMillis = nowMillis }

        var age = now.get(Calendar.YEAR) - birth.get(Calendar.YEAR)
        val hadBirthdayThisYear =
            now.get(Calendar.MONTH) > birth.get(Calendar.MONTH) ||
                    (now.get(Calendar.MONTH) == birth.get(Calendar.MONTH) &&
                            now.get(Calendar.DAY_OF_MONTH) >= birth.get(Calendar.DAY_OF_MONTH))
        if (!hadBirthdayThisYear) age--

        return age >= MIN_AGE_YEARS
    }

    private fun dateFormat(): SimpleDateFormat =
        SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).apply {
            isLenient = false
            timeZone = TimeZone.getTimeZone("UTC")
        }

    private companion object {
        val DATE_PATTERN: Pattern = Pattern.compile("^\\d{2}/\\d{2}/\\d{4}$")
        val PHONE_PATTERN: Pattern = Pattern.compile("^(0|\\+84)(3|5|7|8|9)\\d{8}$")
        val HTTP_URL_REGEX = Regex("^https?://\\S+$")
        const val MAX_PROFILE_IMAGE_URL_LENGTH = 255
        const val MIN_AGE_YEARS = 13

        fun isValidProfileImageUrl(url: String): Boolean =
            url.length <= MAX_PROFILE_IMAGE_URL_LENGTH && HTTP_URL_REGEX.matches(url)
    }
}
