package com.carled.app.core.common

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * One switch between plain wording for customers (default) and the original technical wording
 * (error codes, raw exceptions, hardware addresses) for the team. Changed from the profile screen and
 * saved by TechnicalTextStore. Compose-backed, so labels change as soon as it is flipped.
 */
object TechnicalText {
    var enabled: Boolean by mutableStateOf(false)

    /** Receives the technical detail whenever it is hidden from the user. Set to Logcat at startup. */
    @Volatile
    var log: (String) -> Unit = {}
}

/** A label with a plain and a technical version. */
fun userText(friendly: String, technical: String): String =
    if (TechnicalText.enabled) technical else friendly

/** Same as [userText] for errors: the hidden technical version goes to the log. */
fun userError(friendly: String, technical: String): String {
    if (TechnicalText.enabled) return technical
    if (technical != friendly) TechnicalText.log(technical)
    return friendly
}

/**
 * Text to show for a caught exception. Our own checks are written in Vietnamese for the user and pass
 * through; anything else (Android, network, library text) is replaced by [friendly].
 */
fun Throwable.userMessage(friendly: String): String {
    val raw = localizedMessage?.takeIf { it.isNotBlank() }
    if (raw != null && raw.isVietnamese()) return raw
    return userError(friendly, raw ?: friendly)
}

/** [userMessage] for API calls; network failures are worded by [ErrorMessageLocalizer]. */
fun Throwable.networkMessage(): String =
    userMessage(ErrorMessageLocalizer.localizeException(this, "Đã xảy ra lỗi. Vui lòng thử lại sau."))

fun httpError(friendly: String, code: Int): String {
    val base = friendly.trim().trimEnd('.')
    return userError("$base. Vui lòng thử lại sau.", "$base (lỗi $code).")
}

fun emptyResponse(): String = userError("Chưa tải được dữ liệu. Hãy thử lại.", "Phản hồi từ máy chủ trống")

/** Text for an error code reported by the LED itself. */
fun ledError(code: String, technical: String = "LED báo lỗi: $code"): String = userError(
    when {
        code == "flash_write_fail" -> "LED không lưu được ảnh. Hãy thử ảnh ngắn hơn."
        code == "max_4_frames" -> "Ảnh động có quá nhiều khung hình (tối đa 4)."
        code == "clear_failed" || code == "invalid_slot_or_clear_failed" -> "LED chưa xóa được ảnh. Hãy thử lại."
        "UTF-8" in code -> INVALID_DEVICE_NAME
        code.isVietnamese() -> code
        else -> "LED chưa thực hiện được yêu cầu. Hãy thử lại."
    },
    technical
)

/** Text for an error code the LED reports while updating itself. */
fun ledUpdateError(code: String): String = userError(
    when (code) {
        "https_failed", "clock_sync_failed", "manifest_rejected", "manifest_mismatch", "checksum_mismatch" ->
            "Cập nhật chưa thành công. Kiểm tra Wi-Fi rồi thử lại."
        else -> "Cập nhật chưa thành công. Tắt rồi bật lại LED và thử lại."
    },
    "Thiết bị dừng cập nhật ($code). Hãy kiểm tra lại trước khi thử."
)

const val INVALID_DEVICE_NAME = "Tên quá dài hoặc có ký tự không hỗ trợ."

private const val VIETNAMESE_LETTERS =
    "àáảãạăằắẳẵặâầấẩẫậđèéẻẽẹêềếểễệìíỉĩịòóỏõọôồốổỗộơờớởỡợùúủũụưừứửữựỳýỷỹỵ"

internal fun String.isVietnamese(): Boolean = any { it.lowercaseChar() in VIETNAMESE_LETTERS }
