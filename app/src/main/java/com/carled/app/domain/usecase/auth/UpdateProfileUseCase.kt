package com.carled.app.domain.usecase.auth

import com.carled.app.core.common.userError
import com.carled.app.core.common.Resource
import com.carled.app.domain.model.User
import com.carled.app.domain.repository.AuthRepository

/**
 * PUT /api/users/me accepts name, phone and avatar — email, credentials
 * and roles can't change here. [name] is required by the endpoint on every
 * call even when the caller only means to change [phone] or [avatar].
 */
class UpdateProfileUseCase(private val repository: AuthRepository) {
    suspend operator fun invoke(name: String, phone: String?): Resource<User> {
        validateNameAndPhone(name, phone)?.let { return it }
        return repository.updateProfile(name.trim(), phone?.trim()?.ifBlank { null })
    }

    suspend operator fun invoke(name: String, phone: String?, avatar: String?): Resource<User> {
        validateNameAndPhone(name, phone)?.let { return it }
        val normalizedAvatar = avatar?.trim()?.ifBlank { null }
        if (normalizedAvatar != null && !isValidImageUrl(normalizedAvatar)) {
            return Resource.Error(
                userError("Không dùng được ảnh đại diện này. Hãy chọn ảnh khác.", "Đường dẫn ảnh đại diện không hợp lệ (HTTP/HTTPS, tối đa 255 ký tự).")
            )
        }
        return repository.updateProfile(
            name = name.trim(),
            phone = phone?.trim()?.ifBlank { null },
            avatar = normalizedAvatar
        )
    }

    private fun validateNameAndPhone(name: String, phone: String?): Resource.Error? {
        if (name.isBlank()) {
            return Resource.Error("Thiếu tên tài khoản")
        }
        if (!phone.isNullOrBlank() && !PHONE_PATTERN.matches(phone)) {
            return Resource.Error("Số điện thoại không hợp lệ (8–15 số, có thể có dấu + ở đầu)")
        }
        return null
    }

    private companion object {
        val PHONE_PATTERN = Regex("^\\+?[0-9]{8,15}$")
        val HTTP_URL_PATTERN = Regex("^https?://\\S+$")

        fun isValidImageUrl(url: String): Boolean =
            url.length <= 255 && HTTP_URL_PATTERN.matches(url)
    }
}
