package com.carled.app.domain.usecase.auth

import com.carled.app.core.common.userError
import com.carled.app.core.common.Resource
import com.carled.app.domain.model.User
import com.carled.app.domain.repository.AuthRepository

/**
 * PUT /api/users/me/cover cập nhật hoặc xóa (null) ảnh bìa hồ sơ.
 * Đồng nhất quy tắc URL với Web (HTTP/HTTPS tuyệt đối, tối đa 255 ký tự).
 */
class UpdateProfileCoverUseCase(private val repository: AuthRepository) {
    suspend operator fun invoke(cover: String?): Resource<User> {
        val normalizedCover = cover?.trim()?.ifBlank { null }
        if (normalizedCover != null && !isValidImageUrl(normalizedCover)) {
            return Resource.Error(
                userError("Không dùng được ảnh bìa này. Hãy chọn ảnh khác.", "Đường dẫn ảnh bìa không hợp lệ (HTTP/HTTPS, tối đa 255 ký tự).")
            )
        }
        return repository.updateProfileCover(normalizedCover)
    }

    private companion object {
        val HTTP_URL_PATTERN = Regex("^https?://\\S+$")

        fun isValidImageUrl(url: String): Boolean =
            url.length <= 255 && HTTP_URL_PATTERN.matches(url)
    }
}

