package com.carled.app.presentation.screens.marquee

import com.carled.app.domain.model.LedMode

/**
 * Quy tắc cho "chiếu nhanh" mẫu chữ từ màn hình chính.
 *
 * Firmware không có lệnh hẹn giờ cho chạy chữ, nên app tự đếm giờ và khi hết giờ
 * thì đưa LED về hiệu ứng đang chạy trước khi chiếu.
 */
object QuickProjection {
    const val DEFAULT_SECONDS = 10
    const val MIN_SECONDS = 1
    const val MAX_SECONDS = 60
    val SECONDS_RANGE = MIN_SECONDS..MAX_SECONDS

    /** Hiệu ứng có thể bật lại nguyên trạng bằng một lệnh đổi chế độ. */
    private val restorableEffects = setOf(
        LedMode.OFF,
        LedMode.STATIC_COLOR,
        LedMode.BREATHING,
        LedMode.RAINBOW_WAVE,
        LedMode.CHASE_FLOW,
        LedMode.MUSIC_REACTIVE
    )

    /**
     * Chế độ cần bật lại khi hết giờ.
     * - Hiệu ứng thường (tắt, màu tĩnh, nhịp thở…) → bật lại đúng hiệu ứng đó.
     * - Ảnh/hoạt ảnh đã lưu → chỉ bật lại được khi mẫu là "chữ chạy"; mẫu đứng yên / nhấp nháy
     *   được nạp đè vào bộ nhớ ảnh của LED nên ảnh cũ không còn → về Màu tĩnh.
     * - Còn lại (đang chạy chữ khác…) → Màu tĩnh.
     */
    fun restoreModeFor(previousMode: LedMode, profileMode: String): LedMode = when {
        previousMode in restorableEffects -> previousMode
        previousMode == LedMode.CUSTOM_PRESET && profileMode == "scroll_left" -> LedMode.CUSTOM_PRESET
        else -> LedMode.STATIC_COLOR
    }

    /**
     * Có nên tự trả về khi hết giờ không. Nếu trong lúc đếm giờ người dùng đã chọn hiệu ứng
     * khác (màu tĩnh, nhịp thở…) thì không ghi đè lựa chọn đó.
     *
     * [modeAtShow] là chế độ app ghi nhận ngay khi LED xác nhận đã hiện chữ. Với chữ đứng yên /
     * nhấp nháy (nạp dạng ảnh), chế độ chỉ đổi sang "ảnh" ở nhịp telemetry kế tiếp, nên một chế độ
     * hiện chữ (chạy chữ / ảnh) hoặc chưa đổi gì đều được coi là LED vẫn đang hiện chữ.
     */
    fun shouldRestore(modeAtShow: LedMode, currentMode: LedMode): Boolean =
        currentMode == modeAtShow ||
            currentMode == LedMode.MARQUEE_TEXT ||
            currentMode == LedMode.CUSTOM_PRESET

    fun clampSeconds(seconds: Int): Int = seconds.coerceIn(SECONDS_RANGE)
}
