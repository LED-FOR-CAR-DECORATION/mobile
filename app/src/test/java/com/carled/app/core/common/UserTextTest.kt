package com.carled.app.core.common

import com.carled.app.data.remote.serverErrorMessage
import com.carled.app.data.remote.toResourceError
import com.carled.app.data.remote.dto.ApiErrorResponse
import com.google.gson.Gson
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Response
import java.net.UnknownHostException

class UserTextTest {
    private val logged = mutableListOf<String>()

    @Before fun setUp() { TechnicalText.enabled = false; TechnicalText.log = { logged += it } }
    @After fun tearDown() { TechnicalText.enabled = false; TechnicalText.log = {} }

    @Test fun plainTextIsTheDefaultAndTheCodeGoesToTheLog() {
        assertEquals("Không kết nối được.", userError("Không kết nối được.", "Lỗi kết nối GATT: 147"))
        assertEquals(listOf("Lỗi kết nối GATT: 147"), logged)
    }

    @Test fun switchBringsTheTechnicalTextBack() {
        TechnicalText.enabled = true
        assertEquals("Lỗi kết nối GATT: 147", userError("Không kết nối được.", "Lỗi kết nối GATT: 147"))
        assertEquals("LED báo lỗi: flash_write_fail", ledError("flash_write_fail"))
        assertEquals("Không tải được ảnh (lỗi 500).", httpError("Không tải được ảnh.", 500))
        assertEquals("BLE write failed", IllegalStateException("BLE write failed").userMessage("Thử lại."))
        assertTrue(ledUpdateError("https_failed").contains("https_failed"))
    }

    @Test fun rawSystemTextIsHiddenButOurOwnMessagesPassThrough() {
        val offline = UnknownHostException("Unable to resolve host \"dev-api\"")
        assertEquals("Không kết nối được tới máy chủ. Vui lòng kiểm tra kết nối mạng và thử lại.", offline.networkMessage())
        assertEquals("Thử lại.", IllegalStateException("64×32 bitmap…").userMessage("Thử lại."))
        assertEquals("Thử lại.", IllegalStateException().userMessage("Thử lại."))
        assertEquals("Tệp ảnh tối đa 8 MB.", IllegalArgumentException("Tệp ảnh tối đa 8 MB.").userMessage("Thử lại."))
    }

    @Test fun ledCodesNeverReachTheUser() {
        listOf("flash_write_fail", "clear_failed", "SPIFFS full", "Tên phải có 1–29 byte UTF-8").forEach {
            assertFalse(ledError(it).contains(it))
        }
        assertEquals("Không lưu được tên trên LED", ledError("Không lưu được tên trên LED"))
    }

    @Test fun englishServerErrorsAreTranslatedByCode() {
        val error = ApiErrorResponse(code = "EMAIL_ALREADY_REGISTERED", message = "Email is already registered")
        assertEquals("Email này đã được đăng ký. Vui lòng đăng nhập hoặc dùng Quên mật khẩu.", serverErrorMessage(error, 409, "Đăng ký không thành công"))
        val unknown = ApiErrorResponse(code = "SOMETHING_NEW", message = "Something new")
        assertEquals("Đăng ký không thành công. Vui lòng thử lại sau.", serverErrorMessage(unknown, 418, "Đăng ký không thành công"))
        TechnicalText.enabled = true
        assertEquals("Email is already registered", serverErrorMessage(error, 409, "Đăng ký không thành công"))
    }

    /** Login opens the verification dialog from this code, whatever wording is on screen. */
    @Test fun serverCodeSurvivesTranslation() {
        val body = """{"code":"ACCOUNT_NOT_VERIFIED","message":"Account email is not verified."}"""
        val result = Response.error<Any>(403, body.toResponseBody()).toResourceError(Gson(), "Đăng nhập không thành công")
        assertEquals("ACCOUNT_NOT_VERIFIED", result.code)
        assertEquals("Tài khoản chưa xác thực email. Vui lòng kiểm tra mã OTP trong hộp thư.", result.message)
        val html = Response.error<Any>(502, "<html>".toResponseBody()).toResourceError(Gson(), "Đăng nhập không thành công")
        assertEquals("Máy chủ tạm thời không phản hồi. Vui lòng thử lại sau.", html.message)
    }
}
