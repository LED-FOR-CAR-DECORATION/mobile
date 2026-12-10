package com.carled.app.presentation.screens.marquee

/** Trạng thái form mẫu chữ cần để quyết định có lưu được hay không. */
internal data class ProfileDraftCheck(
    val profilesLoaded: Boolean,
    val name: String,
    val text: String,
    val staticMode: Boolean,
    val fitsDefaultCanvas: Boolean,
    val editing: Boolean,
    val hasChanges: Boolean,
    val savedCount: Int,
    val planLimit: Int
)

/**
 * Lý do mẫu chữ chưa lưu được, hiển thị ngay trên nút Lưu; null khi lưu được.
 * Kiểm tra theo đúng thứ tự các bước trên form để người dùng biết cần sửa gì trước.
 */
internal fun profileSaveBlocker(check: ProfileDraftCheck): String? = with(check) {
    when {
        !profilesLoaded -> "Đang tải danh sách mẫu chữ…"
        name.isBlank() -> "Đặt tên cho mẫu chữ ở bước 1 để lưu."
        text.isBlank() -> "Nhập nội dung hiển thị ở bước 2."
        staticMode && !fitsDefaultCanvas ->
            "Nội dung quá dài để đứng yên trên màn LED. Rút ngắn, chọn cỡ Nhỏ hoặc chọn kiểu Chữ chạy."
        !editing && savedCount >= planLimit ->
            "Đã đủ $planLimit mẫu chữ của gói hiện tại. Xoá bớt mẫu cũ ở màn hình chính để tạo mẫu mới."
        editing && !hasChanges -> "Chưa có thay đổi nào để lưu."
        else -> null
    }
}
