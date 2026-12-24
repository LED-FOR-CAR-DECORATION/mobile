package com.carled.app.core.common

import com.carled.app.data.remote.dto.ApiErrorResponse
import com.google.gson.Gson
import retrofit2.Response
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException
import kotlin.coroutines.cancellation.CancellationException

/**
 * Chuẩn hóa toàn bộ lỗi từ backend / OkHttp / Java sang thông báo tiếng Việt thân thiện cho khách hàng.
 * Không để lọt các chuỗi lỗi tiếng Anh thô (như "Invalid email or password", "Unable to resolve host", ...) ra UI.
 */
object ErrorMessageLocalizer {

    private val vietnameseCharRegex = Regex("[À-ỹĐđ]")

    fun hasVietnameseText(text: String): Boolean = vietnameseCharRegex.containsMatchIn(text)

    private val httpStatusMessages: Map<Int, String> = mapOf(
        400 to "Dữ liệu gửi lên không hợp lệ. Vui lòng kiểm tra lại.",
        401 to "Email hoặc mật khẩu không đúng, hoặc phiên đăng nhập đã hết hạn.",
        403 to "Bạn không có quyền thực hiện thao tác này.",
        404 to "Không tìm thấy dữ liệu yêu cầu.",
        408 to "Kết nối tới máy chủ quá lâu. Vui lòng thử lại.",
        409 to "Yêu cầu bị xung đột với trạng thái dữ liệu hiện tại.",
        413 to "Tệp tải lên vượt quá dung lượng cho phép.",
        422 to "Dữ liệu không hợp lệ. Vui lòng kiểm tra lại.",
        423 to "Tài khoản tạm khoá 15 phút do đăng nhập sai quá nhiều lần.",
        429 to "Bạn thao tác quá nhanh hoặc đã vượt giới hạn cho phép. Vui lòng thử lại sau.",
        500 to "Máy chủ gặp sự cố. Vui lòng thử lại sau.",
        502 to "Máy chủ tạm thời không phản hồi. Vui lòng thử lại sau.",
        503 to "Hệ thống tạm thời gián đoạn. Vui lòng thử lại sau.",
        504 to "Máy chủ phản hồi quá lâu. Vui lòng thử lại sau."
    )

    private val errorCodeMessages: Map<String, String> = mapOf(
        // IAM / Auth
        "ACCOUNT_LOCKED" to "Tài khoản tạm khoá 15 phút do đăng nhập sai quá nhiều lần.",
        "ACCOUNT_NOT_VERIFIED" to "Tài khoản chưa xác thực email. Vui lòng kiểm tra mã OTP trong hộp thư.",
        "EMAIL_ALREADY_REGISTERED" to "Email này đã được đăng ký. Vui lòng đăng nhập hoặc dùng Quên mật khẩu.",
        "ACCOUNT_ALREADY_VERIFIED" to "Email này đã được xác thực. Bạn có thể đăng nhập ngay.",
        "INVALID_OTP" to "Mã OTP không đúng hoặc đã hết hạn.",
        "MAX_OTP_ATTEMPTS_REACHED" to "Bạn đã nhập sai mã OTP quá số lần cho phép. Vui lòng yêu cầu gửi mã mới.",
        "RESEND_COOLDOWN_ACTIVE" to "Vui lòng chờ một lát trước khi yêu cầu gửi lại mã OTP.",
        "MAX_RESEND_ATTEMPTS_REACHED" to "Bạn đã vượt quá số lần gửi lại mã OTP cho phép. Vui lòng thử lại sau.",
        "PASSWORD_RESET_LOCKED" to "Bạn đã yêu cầu đặt lại mật khẩu quá số lần cho phép. Vui lòng thử lại sau 24 giờ.",
        "PASSWORD_RESET_UNAVAILABLE" to "Hệ thống gửi mã tạm thời không khả dụng. Vui lòng thử lại sau.",
        "USER_NOT_FOUND" to "Không tìm thấy tài khoản tương ứng.",
        "GOOGLE_LOGIN_DISABLED" to "Tài khoản này đã tắt đăng nhập Google. Vui lòng đăng nhập bằng mật khẩu.",
        "GOOGLE_ACCOUNT_MISMATCH" to "Tài khoản này đã liên kết với một tài khoản Google khác.",
        "GOOGLE_EMAIL_MISMATCH" to "Gmail bạn chọn không trùng email của tài khoản.",
        "GOOGLE_ALREADY_LINKED" to "Tài khoản Google này đã liên kết với tài khoản khác.",
        "GOOGLE_EMAIL_NOT_VERIFIED" to "Google chưa xác minh email này.",
        "GOOGLE_INVALID_TOKEN" to "Không xác minh được tài khoản Google. Vui lòng thử lại.",
        "GOOGLE_UNAVAILABLE" to "Google đang không phản hồi. Vui lòng thử lại sau.",
        "GOOGLE_CUSTOMERS_ONLY" to "Tài khoản nhân viên không dùng đăng nhập Google.",
        "PASSWORD_REQUIRED" to "Hãy đặt mật khẩu trước khi huỷ liên kết Google.",

        // Commerce / Orders / Payments / Store
        "DIGITAL_ITEM_QUANTITY_LIMIT" to "Sản phẩm kỹ thuật số này đã có trong giỏ hàng (tối đa 1 sản phẩm).",
        "PRODUCT_ALREADY_OWNED" to "Bạn đã sở hữu sản phẩm kỹ thuật số này trong tài khoản.",
        "INSUFFICIENT_STOCK" to "Số lượng yêu cầu vượt quá tồn kho khả dụng.",
        "PRODUCT_NOT_AVAILABLE" to "Sản phẩm hiện không khả dụng để đặt mua.",
        "PRODUCT_NOT_FOUND" to "Không tìm thấy sản phẩm.",
        "CHARACTER_NOT_FOUND" to "Không tìm thấy nhân vật.",
        "VERSION_NOT_FOUND" to "Không tìm thấy phiên bản nhân vật.",
        "SUBSCRIPTION_NOT_FOUND" to "Không tìm thấy gói hội viên.",
        "ORDER_NOT_FOUND" to "Không tìm thấy đơn hàng.",
        "ORDER_NOT_DELIVERED_YET" to "Đơn hàng chưa được giao hoàn tất.",
        "INVALID_ORDER_STATUS_TRANSITION" to "Trạng thái đơn hàng đã thay đổi nên thao tác không còn hợp lệ.",
        "PAYMENT_SESSION_NOT_FOUND" to "Không tìm thấy phiên thanh toán.",
        "PAYMENT_SESSION_NOT_CANCELLABLE" to "Phiên thanh toán không thể hủy (có thể đã thanh toán hoặc đã hết hạn).",

        // Device / Firmware / Warranty
        "LED_INSTANCE_NOT_FOUND" to "Không tìm thấy thiết bị LED.",
        "LED_MODEL_NOT_FOUND" to "Không tìm thấy mẫu thiết bị LED.",
        "INVALID_DEVICE_QR" to "Mã QR thiết bị không hợp lệ hoặc bị sai chữ ký.",
        "DEVICE_ALREADY_BOUND" to "Thiết bị này đã được liên kết với một tài khoản khác.",
        "DEVICE_NOT_BOUND" to "Thiết bị chưa được liên kết với tài khoản.",
        "DEVICE_OWNERSHIP_MISMATCH" to "Thiết bị này không thuộc tài khoản của bạn.",
        "FIRMWARE_NOT_FOUND" to "Không tìm thấy phiên bản firmware phù hợp.",
        "FIRMWARE_MODEL_MISMATCH" to "Firmware không tương thích với mẫu thiết bị LED này.",
        "FIRMWARE_NOT_ACTIVE" to "Phiên bản firmware này hiện chưa được kích hoạt.",
        "FIRMWARE_ALREADY_DEPRECATED" to "Phiên bản firmware này đã ngừng hỗ trợ.",
        "OTA_SESSION_NOT_FOUND" to "Không tìm thấy phiên cập nhật firmware.",
        "WARRANTY_NOT_ACTIVE" to "Bảo hành cho thiết bị này chưa được kích hoạt.",
        "WARRANTY_EXPIRED" to "Thời hạn bảo hành của thiết bị này đã hết.",
        "WARRANTY_CLAIM_ALREADY_EXISTS" to "Thiết bị này đang có phiếu bảo hành chờ xử lý.",
        "WARRANTY_CLAIM_NOT_FOUND" to "Không tìm thấy phiếu bảo hành.",

        // Commission
        "COMMISSION_NOT_FOUND" to "Không tìm thấy yêu cầu thiết kế riêng.",
        "COMMISSION_SUBMISSION_NOT_FOUND" to "Không tìm thấy bản xem trước của yêu cầu thiết kế.",
        "COMMISSION_OWNERSHIP_MISMATCH" to "Bạn không có quyền truy cập yêu cầu thiết kế này.",
        "INVALID_COMMISSION_RULE_SELECTION" to "Tùy chọn cấu hình thiết kế không hợp lệ. Vui lòng chọn lại.",
        "PRESET_SELECTION_MISMATCH" to "Tùy chọn gói thiết kế không khớp với cấu hình hệ thống.",
        "COMMISSION_STAFF_LOCKED" to "Chỉ nhân viên phụ trách yêu cầu thiết kế này mới thực hiện được thao tác này.",
        "INVALID_COMMISSION_STATUS_TRANSITION" to "Trạng thái yêu cầu thiết kế đã thay đổi nên thao tác không còn hợp lệ.",

        // Media / Common
        "PAYLOAD_TOO_LARGE" to "Tệp tải lên vượt quá dung lượng tối đa cho phép.",
        "STORAGE_SERVICE_ERROR" to "Không thể tải tệp lên kho lưu trữ. Vui lòng thử lại sau.",
        "VALIDATION_FAILED" to "Dữ liệu gửi lên không hợp lệ. Vui lòng kiểm tra lại.",
        "UNAUTHORIZED" to "Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.",
        "FORBIDDEN" to "Bạn không có quyền thực hiện thao tác này.",
        "RESOURCE_NOT_FOUND" to "Không tìm thấy dữ liệu yêu cầu.",
        "INTERNAL_SERVER_ERROR" to "Máy chủ gặp sự cố. Vui lòng thử lại sau."
    )

    private val englishPatterns: List<Pair<Regex, String>> = listOf(
        Regex("not supported for staff", RegexOption.IGNORE_CASE) to
            "Tài khoản nhân viên không đăng nhập bằng Google. Vui lòng dùng email và mật khẩu.",
        Regex("suspended or deleted", RegexOption.IGNORE_CASE) to
            "Tài khoản đã bị khoá hoặc không còn hoạt động.",
        Regex("invalid email or password|bad credentials|wrong password|incorrect password", RegexOption.IGNORE_CASE) to
            "Email hoặc mật khẩu không đúng.",
        Regex("account is locked", RegexOption.IGNORE_CASE) to
            "Tài khoản tạm khoá 15 phút do đăng nhập sai quá nhiều lần.",
        Regex("not verified", RegexOption.IGNORE_CASE) to
            "Tài khoản chưa xác thực email. Vui lòng kiểm tra mã OTP trong hộp thư.",
        Regex("already verified", RegexOption.IGNORE_CASE) to
            "Email này đã được xác thực. Bạn có thể đăng nhập ngay.",
        Regex("already registered|email already exists", RegexOption.IGNORE_CASE) to
            "Email này đã được đăng ký.",
        Regex("invalid or expired otp|otp.*(invalid|expired)", RegexOption.IGNORE_CASE) to
            "Mã OTP không đúng hoặc đã hết hạn.",
        Regex("too many.*otp|max.*otp", RegexOption.IGNORE_CASE) to
            "Bạn đã nhập sai mã OTP quá số lần cho phép. Vui lòng yêu cầu gửi mã mới.",
        Regex("cooldown|wait before resending", RegexOption.IGNORE_CASE) to
            "Vui lòng chờ một lát trước khi gửi lại mã OTP.",
        Regex("google", RegexOption.IGNORE_CASE) to
            "Không xác minh được tài khoản Google. Vui lòng thử lại.",
        Regex("file size exceeds|exceeds the server upload limit|payload too large", RegexOption.IGNORE_CASE) to
            "Tệp tải lên vượt quá dung lượng cho phép.",
        Regex("unsupported content type|invalid media|invalid file type", RegexOption.IGNORE_CASE) to
            "Định dạng tệp không được hỗ trợ.",
        Regex("must be a well-formed email|invalid email", RegexOption.IGNORE_CASE) to
            "Địa chỉ email không đúng định dạng.",
        Regex("must not be blank|must not be empty|is required", RegexOption.IGNORE_CASE) to
            "Vui lòng điền đầy đủ các thông tin bắt buộc.",
        Regex("unable to resolve host|failed to connect|network is unreachable|connection refused|no address associated", RegexOption.IGNORE_CASE) to
            "Không kết nối được tới máy chủ. Vui lòng kiểm tra kết nối mạng và thử lại.",
        Regex("timeout|timed out", RegexOption.IGNORE_CASE) to
            "Kết nối tới máy chủ quá lâu. Vui lòng thử lại.",
        Regex("authentication is required|unauthorized", RegexOption.IGNORE_CASE) to
            "Phiên đăng nhập không hợp lệ hoặc đã hết hạn. Vui lòng đăng nhập lại.",
        Regex("access is denied|forbidden", RegexOption.IGNORE_CASE) to
            "Bạn không có quyền thực hiện thao tác này.",
        Regex("unexpected error occurred|internal server error", RegexOption.IGNORE_CASE) to
            "Máy chủ gặp sự cố. Vui lòng thử lại sau."
    )

    fun translateEnglishMessage(raw: String?): String? {
        val trimmed = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        if (hasVietnameseText(trimmed)) return trimmed
        for ((pattern, vi) in englishPatterns) {
            if (pattern.containsMatchIn(trimmed)) return vi
        }
        return null
    }

    fun localizeApiError(
        response: Response<*>,
        gson: Gson,
        fallback: String
    ): String {
        val parsed = try {
            response.errorBody()
                ?.string()
                ?.takeIf { it.isNotBlank() }
                ?.let { gson.fromJson(it, ApiErrorResponse::class.java) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        return localizeApiError(parsed, response.code(), fallback)
    }

    fun localizeApiError(
        error: ApiErrorResponse?,
        httpStatus: Int? = null,
        fallback: String
    ): String {
        val code = error?.code?.trim()?.uppercase()
        val rawDetail = error?.details?.firstOrNull()?.message?.takeIf { it.isNotBlank() }
        val rawMessage = error?.message?.takeIf { it.isNotBlank() }

        if (code == "INVALID_CREDENTIALS") {
            translateEnglishMessage(rawMessage)?.let { return it }
            return "Email hoặc mật khẩu không đúng."
        }

        if (code != null) {
            errorCodeMessages[code]?.let { mapped ->
                if (code == "VALIDATION_FAILED") {
                    translateEnglishMessage(rawDetail)?.let { return it }
                    translateEnglishMessage(rawMessage)?.let { return it }
                }
                return mapped
            }
        }

        translateEnglishMessage(rawDetail)?.let { return it }
        translateEnglishMessage(rawMessage)?.let { return it }

        if (httpStatus != null) {
            httpStatusMessages[httpStatus]?.let { return it }
        }

        return fallback
    }

    fun localizeException(e: Throwable, fallback: String): String {
        if (e is CancellationException) throw e
        return when (e) {
            is SocketTimeoutException -> "Kết nối tới máy chủ quá lâu. Vui lòng thử lại."
            is UnknownHostException, is ConnectException, is NoRouteToHostException ->
                "Không kết nối được tới máy chủ. Vui lòng kiểm tra kết nối mạng và thử lại."
            is SSLException -> "Lỗi kết nối bảo mật tới máy chủ. Vui lòng kiểm tra mạng và thử lại."
            is IOException -> "Lỗi kết nối mạng. Vui lòng kiểm tra Internet và thử lại."
            else -> translateEnglishMessage(e.message) ?: fallback
        }
    }
}

