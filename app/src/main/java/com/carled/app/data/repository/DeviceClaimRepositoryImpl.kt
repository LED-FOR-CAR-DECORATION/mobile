package com.carled.app.data.repository

import com.carled.app.core.common.emptyResponse
import com.carled.app.core.common.httpError
import com.carled.app.core.common.userMessage
import com.carled.app.core.common.userError
import android.util.Log
import com.carled.app.core.common.Resource
import com.carled.app.data.remote.ApiService
import com.carled.app.data.remote.dto.ClaimDeviceRequest
import com.carled.app.domain.model.device.ClaimedDevice
import com.carled.app.domain.model.device.DeviceClaimPayload
import com.carled.app.domain.repository.DeviceClaimRepository
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException

class DeviceClaimRepositoryImpl(
    private val api: ApiService,
    private val authHeaderProvider: suspend () -> String?
) : DeviceClaimRepository {

    override suspend fun claimDevice(payload: DeviceClaimPayload): Resource<ClaimedDevice> {
        val authHeader = authHeaderProvider()
            ?: return Resource.Error("Bạn cần đăng nhập trước khi thêm thiết bị.")

        // Added log to inspect outgoing QR payload string and authorization token
        Log.d("DeviceClaimRepo", "Sending claim request -> qrPayload: ${payload.qrPayload}")
        Log.d("DeviceClaimRepo", "Using auth header: $authHeader")

        return try {
            val response = api.claimDevice(
                authorization = authHeader,
                request = ClaimDeviceRequest(qrPayload = payload.qrPayload)
            )

            if (response.isSuccessful) {
                val body = response.body()
                    ?: return Resource.Error(emptyResponse())
                Resource.Success(
                    ClaimedDevice(
                        id = body.deviceId.toString(),
                        deviceName = body.deviceName,
                        macAddress = body.macAddress,
                        serialNumber = body.serialNumber
                    )
                )
            } else {
                val message = when (response.code()) {
                    400 -> userError("Mã QR không hợp lệ. Hãy quét mã trên hộp LED.", "Mã QR thiết bị không hợp lệ hoặc bị sai chữ ký.")
                    401 -> "Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại."
                    403 -> "Thiết bị này không thuộc đơn hàng của tài khoản hiện tại."
                    404 -> "Không tìm thấy thiết bị với mã này."
                    409 -> "Thiết bị đã được kích hoạt hoặc đơn hàng chưa hoàn tất giao hàng."
                    else -> httpError("Không thể xác nhận thiết bị.", response.code())
                }
                Resource.Error(message)
            }
        } catch (e: IOException) {
            Resource.Error("Không có kết nối mạng. Kiểm tra Internet và thử lại.", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Resource.Error(e.userMessage("Đã xảy ra lỗi khi xác nhận thiết bị."), e)
        }
    }
}