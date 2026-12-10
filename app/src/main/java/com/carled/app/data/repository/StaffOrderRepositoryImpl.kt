package com.carled.app.data.repository

import com.carled.app.core.common.Resource
import com.carled.app.data.remote.ApiService
import com.carled.app.data.remote.dto.ApiErrorResponse
import com.carled.app.data.remote.dto.DispatchOrderRequestDto
import com.carled.app.data.remote.dto.FulfillmentDeviceDto
import com.carled.app.data.remote.dto.FulfillmentItemOptionsDto
import com.carled.app.data.remote.dto.LinkOrderFulfillmentDeviceRequestDto
import com.carled.app.data.remote.dto.OrderFulfillmentOptionsDto
import com.carled.app.data.remote.dto.PaginationMetaDto
import com.carled.app.data.remote.dto.StaffOrderSummaryDto
import com.carled.app.domain.model.staff.DispatchOrderResult
import com.carled.app.domain.model.staff.FulfillmentDevice
import com.carled.app.domain.model.staff.FulfillmentItemOptions
import com.carled.app.domain.model.staff.LinkedFulfillmentDevice
import com.carled.app.domain.model.staff.OrderFulfillmentOptions
import com.carled.app.domain.model.staff.StaffOrderDeliveryInfo
import com.carled.app.domain.model.staff.StaffOrderPage
import com.carled.app.domain.model.staff.StaffOrderSummary
import com.carled.app.domain.repository.StaffOrderRepository
import com.google.gson.Gson
import retrofit2.Response
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException

class StaffOrderRepositoryImpl(
    private val api: ApiService,
    private val authHeaderProvider: suspend () -> String?,
    private val gson: Gson = Gson()
) : StaffOrderRepository {

    override suspend fun listPendingOrders(
        statusFilter: String?,
        page: Int,
        size: Int
    ): Resource<StaffOrderPage> {
        val auth = authHeaderProvider()
            ?: return Resource.Error("Phiên đăng nhập không hợp lệ. Vui lòng đăng nhập lại.")

        return try {
            val response = api.getStaffOrders(
                authorization = auth,
                status = statusFilter,
                page = page,
                size = size
            )
            if (response.isSuccessful) {
                val body = response.body()
                    ?: return Resource.Error("Phản hồi danh sách đơn hàng trống.")
                val meta = body.meta?.let {
                    runCatching { gson.fromJson(it, PaginationMetaDto::class.java) }.getOrNull()
                }
                val items = body.data.map { it.toDomain() }
                Resource.Success(
                    StaffOrderPage(
                        items = items,
                        page = meta?.page ?: page,
                        size = meta?.size ?: size,
                        totalElements = meta?.totalElements ?: items.size.toLong(),
                        totalPages = meta?.totalPages ?: 1
                    )
                )
            } else {
                Resource.Error(parseError(response, "Không thể tải danh sách đơn cần xử lý."))
            }
        } catch (e: IOException) {
            Resource.Error("Không có kết nối mạng. Kiểm tra Internet và thử lại.", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Resource.Error("Đã xảy ra lỗi khi tải danh sách đơn hàng.", e)
        }
    }

    override suspend fun getOrderDeliveryInfo(orderId: Long): Resource<StaffOrderDeliveryInfo?> {
        val auth = authHeaderProvider()
            ?: return Resource.Error("Phiên đăng nhập không hợp lệ. Vui lòng đăng nhập lại.")

        return try {
            val response = api.getStaffOrderDetail(auth, orderId)
            if (response.isSuccessful) {
                val delivery = response.body()?.data?.delivery
                Resource.Success(
                    delivery?.let {
                        StaffOrderDeliveryInfo(
                            carrier = it.carrier,
                            recipientName = it.recipientName,
                            recipientPhone = it.recipientPhone,
                            fullAddress = it.fullAddress,
                            deliveryStatus = it.deliveryStatus,
                            trackingNumber = it.trackingNumber,
                            trackingUrl = it.trackingUrl,
                            carrierFee = it.carrierFee
                        )
                    }
                )
            } else {
                Resource.Error(parseError(response, "Không thể tải thông tin giao hàng của đơn #$orderId."))
            }
        } catch (e: IOException) {
            Resource.Error("Không có kết nối mạng. Kiểm tra Internet và thử lại.", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Resource.Error("Đã xảy ra lỗi khi tải thông tin giao hàng.", e)
        }
    }

    override suspend fun getFulfillmentOptions(orderId: Long): Resource<OrderFulfillmentOptions> {
        val auth = authHeaderProvider()
            ?: return Resource.Error("Phiên đăng nhập không hợp lệ. Vui lòng đăng nhập lại.")

        return try {
            val response = api.getOrderFulfillmentOptions(auth, orderId)
            if (response.isSuccessful) {
                val data = response.body()?.data
                    ?: return Resource.Error("Không đọc được thông tin thiết bị LED của đơn hàng.")
                Resource.Success(data.toDomain())
            } else {
                Resource.Error(parseError(response, "Không thể tải chi tiết gắn thiết bị của đơn #$orderId."))
            }
        } catch (e: IOException) {
            Resource.Error("Không có kết nối mạng. Kiểm tra Internet và thử lại.", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Resource.Error("Đã xảy ra lỗi khi tải chi tiết đơn hàng.", e)
        }
    }

    override suspend fun linkDevice(
        orderId: Long,
        orderItemId: Long,
        serialNumber: String
    ): Resource<LinkedFulfillmentDevice> {
        val auth = authHeaderProvider()
            ?: return Resource.Error("Phiên đăng nhập không hợp lệ. Vui lòng đăng nhập lại.")

        return try {
            val response = api.linkOrderFulfillmentDevice(
                authorization = auth,
                orderId = orderId,
                request = LinkOrderFulfillmentDeviceRequestDto(
                    orderItemId = orderItemId,
                    serialNumber = serialNumber.trim()
                )
            )
            if (response.isSuccessful) {
                val data = response.body()?.data
                    ?: return Resource.Error("Phản hồi gắn thiết bị trống từ máy chủ.")
                Resource.Success(
                    LinkedFulfillmentDevice(
                        orderId = data.orderId,
                        orderStatus = data.orderStatus,
                        fulfillmentId = data.fulfillmentId,
                        orderItemId = data.orderItemId,
                        instanceId = data.instanceId,
                        serialNumber = data.serialNumber,
                        macAddress = data.macAddress,
                        modelId = data.modelId,
                        modelName = data.modelName,
                        instanceStatus = data.instanceStatus,
                        itemFulfilledCount = data.progress?.itemFulfilledCount ?: 0L,
                        itemRequiredCount = data.progress?.itemRequiredCount ?: 0L,
                        orderFulfilledCount = data.progress?.orderFulfilledCount ?: 0L,
                        orderRequiredCount = data.progress?.orderRequiredCount ?: 0L,
                        isFullyFulfilled = data.progress?.isFullyFulfilled ?: false
                    )
                )
            } else {
                Resource.Error(parseError(response, "Không thể gắn thiết bị $serialNumber vào đơn #$orderId."))
            }
        } catch (e: IOException) {
            Resource.Error("Không có kết nối mạng. Kiểm tra Internet và thử lại.", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Resource.Error("Đã xảy ra lỗi khi gắn thiết bị LED.", e)
        }
    }

    override suspend fun unlinkDevice(orderId: Long, instanceId: Long): Resource<Unit> {
        val auth = authHeaderProvider()
            ?: return Resource.Error("Phiên đăng nhập không hợp lệ. Vui lòng đăng nhập lại.")

        return try {
            val response = api.unlinkOrderFulfillmentDevice(auth, orderId, instanceId)
            if (response.isSuccessful) {
                Resource.Success(Unit)
            } else {
                Resource.Error(parseError(response, "Không thể gỡ thiết bị khỏi đơn #$orderId."))
            }
        } catch (e: IOException) {
            Resource.Error("Không có kết nối mạng. Kiểm tra Internet và thử lại.", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Resource.Error("Đã xảy ra lỗi khi gỡ thiết bị LED.", e)
        }
    }

    override suspend fun dispatchOrder(
        orderId: Long,
        serviceId: String,
        remarks: String?,
        weight: Double?
    ): Resource<DispatchOrderResult> {
        val auth = authHeaderProvider()
            ?: return Resource.Error("Phiên đăng nhập không hợp lệ. Vui lòng đăng nhập lại.")

        return try {
            val response = api.dispatchOrderToAhamove(
                authorization = auth,
                orderId = orderId,
                request = DispatchOrderRequestDto(
                    serviceId = serviceId.trim().uppercase(),
                    remarks = remarks?.trim()?.takeIf { it.isNotEmpty() },
                    weight = weight
                )
            )
            if (response.isSuccessful) {
                val data = response.body()?.data
                    ?: return Resource.Error("Phản hồi bàn giao AhaMove trống từ máy chủ.")
                Resource.Success(
                    DispatchOrderResult(
                        orderId = data.orderId,
                        orderStatus = data.orderStatus,
                        deliveryStatus = data.deliveryStatus,
                        trackingNumber = data.trackingNumber,
                        trackingUrl = data.trackingUrl,
                        carrierFee = data.carrierFee
                    )
                )
            } else {
                Resource.Error(parseError(response, "Không thể bàn giao đơn hàng sang AhaMove."))
            }
        } catch (e: IOException) {
            Resource.Error("Không có kết nối mạng. Kiểm tra Internet và thử lại.", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Resource.Error("Không thể bàn giao đơn hàng sang AhaMove.", e)
        }
    }

    private fun parseError(response: Response<*>, fallback: String): String {
        val raw = runCatching { response.errorBody()?.string() }.getOrNull()
        val parsed = raw?.let {
            runCatching { gson.fromJson(it, ApiErrorResponse::class.java) }.getOrNull()
        }
        val serverMsg = parsed?.resolvedMessage()
        val embeddedCode = serverMsg?.let {
            EMBEDDED_AHAMOVE_CODE_REGEX.find(it)?.groupValues?.getOrNull(1)?.uppercase()
        }
        val code = parsed?.code?.uppercase() ?: embeddedCode

        if (code == "INVALID_MAX_DISTANCE" || embeddedCode == "INVALID_MAX_DISTANCE") {
            val distance = serverMsg?.let { DISTANCE_KM_REGEX.find(it)?.groupValues?.getOrNull(1) }
            return if (distance != null) {
                "Địa điểm giao hàng nằm ngoài phạm vi phục vụ của AhaMove (khoảng cách $distance km vượt quá giới hạn cho phép). Vui lòng kiểm tra lại địa chỉ hoặc chọn gói dịch vụ khác."
            } else {
                "Địa điểm giao hàng nằm ngoài phạm vi phục vụ của AhaMove (vượt quá khoảng cách tối đa cho phép)."
            }
        }

        val resolvedCode = code ?: embeddedCode
        return when (resolvedCode) {
            "DEVICE_NOT_FOUND", "LED_INSTANCE_NOT_FOUND" ->
                "Không tìm thấy thiết bị LED với mã serial này trong kho."
            "DEVICE_NOT_IN_STOCK", "LED_INSTANCE_NOT_IN_STOCK", "INSTANCE_NOT_IN_STOCK" ->
                "Thiết bị này không ở trạng thái trong kho nên không thể gắn."
            "DEVICE_ALREADY_ASSIGNED" ->
                "Thiết bị LED này đã được gắn cho một đơn hàng khác."
            "MODEL_MISMATCH", "LED_MODEL_MISMATCH", "HARDWARE_MODEL_MISMATCH" ->
                "Thiết bị quét được không đúng mẫu LED của sản phẩm trong đơn."
            "INVALID_DEVICE_QR", "INVALID_QR_PAYLOAD", "QR_SIGNATURE_INVALID" ->
                "Mã QR thiết bị LED không hợp lệ hoặc chữ ký không khớp."
            "INVALID_ORDER_ITEM" ->
                "Sản phẩm không hợp lệ hoặc không thuộc đơn hàng này."
            "ORDER_NOT_FOUND" ->
                "Không tìm thấy đơn hàng tương ứng."
            "ORDER_ITEM_ALREADY_FULFILLED" ->
                "Dòng sản phẩm này đã gắn đủ số lượng thiết bị LED."
            "ORDER_FULFILLMENT_INCOMPLETE" ->
                "Chưa gắn đủ thiết bị LED cho đơn hàng. Vui lòng quét QR gắn đủ trước khi gửi AhaMove."
            "PHYSICAL_HARDWARE_NOT_REQUIRED" ->
                "Đơn hàng này không yêu cầu thiết bị LED vật lý."
            "VALIDATION_FAILED" ->
                "Dữ liệu không hợp lệ. Vui lòng kiểm tra lại thông tin đã nhập."
            "CARRIER_BAD_REQUEST" ->
                "Thông tin địa chỉ hoặc người nhận chưa đúng chuẩn AhaMove."
            "CARRIER_RESOURCE_NOT_FOUND" ->
                "Gói dịch vụ AhaMove đã chọn không khả dụng tại khu vực này."
            "NOT_ENOUGH_CREDIT" ->
                "Tài khoản AhaMove của shop không đủ số dư. Vui lòng nạp thêm tiền trước khi bàn giao."
            "INVALID_DELIVERY_AREA", "OUT_OF_SERVICE_AREA" ->
                "Địa chỉ người nhận nằm ngoài phạm vi phục vụ của AhaMove."
            "INVALID_MIN_DISTANCE" ->
                "Khoảng cách giao hàng quá ngắn so với quy định tối thiểu của gói dịch vụ AhaMove."
            "INVALID_LOCATION" ->
                "Tọa độ hoặc địa chỉ giao hàng không hợp lệ trên bản đồ AhaMove."
            "INVALID_PATH" ->
                "Tuyến đường giao hàng không hợp lệ hoặc nằm ngoài phạm vi phục vụ của AhaMove."
            "INVALID_SERVICE" ->
                "Gói dịch vụ AhaMove đã chọn không hỗ trợ cho tuyến đường này."
            "INVALID_SERVICE_HOUR" ->
                "Gói dịch vụ đã chọn hiện đã ngoài khung giờ nhận đơn trong ngày."
            "CARRIER_REJECTED" ->
                "AhaMove từ chối tiếp nhận đơn giao hàng này. Vui lòng kiểm tra lại địa chỉ hoặc gói dịch vụ."
            "CARRIER_AUTH_FAILED" ->
                "Xác thực kết nối với đối tác AhaMove thất bại. Vui lòng liên hệ kỹ thuật."
            "CARRIER_INVALID_RESPONSE" ->
                "Phản hồi từ AhaMove không đầy đủ. Vui lòng thử lại sau ít phút."
            "INVALID_ORDER_STATUS_TRANSITION" ->
                "Đơn hàng không ở trạng thái chờ xử lý hoặc đã có chuyến giao hàng đang hoạt động."
            "CARRIER_CONFLICT" ->
                "Chuyến giao hàng cho đơn này đã được tạo trước đó trên AhaMove."
            "CARRIER_NOT_CONFIGURED" ->
                "Chưa cấu hình tích hợp AhaMove, vui lòng liên hệ kỹ thuật."
            "CARRIER_UNAVAILABLE" ->
                "Dịch vụ giao vận AhaMove tạm thời không phản hồi. Vui lòng thử lại sau ít phút."
            else -> translateServerMessageOrFallback(serverMsg, response.code(), fallback)
        }
    }

    private fun translateServerMessageOrFallback(
        serverMsg: String?,
        httpCode: Int,
        fallback: String
    ): String {
        val lower = serverMsg?.lowercase().orEmpty()
        if (lower.isNotBlank()) {
            when {
                "not in in_stock" in lower || "not in stock" in lower || "no longer in in_stock" in lower ->
                    return "Thiết bị này không ở trạng thái trong kho nên không thể gắn."
                "does not match expected model" in lower || "model mismatch" in lower ->
                    return "Thiết bị quét được không đúng mẫu LED của sản phẩm trong đơn."
                "already assigned" in lower ->
                    return "Thiết bị LED này đã được gắn cho một đơn hàng khác."
                "already been fully fulfilled" in lower || "already fulfilled" in lower ->
                    return "Dòng sản phẩm này đã gắn đủ số lượng thiết bị LED."
                "led instance not found" in lower || "device not found" in lower ->
                    return "Không tìm thấy thiết bị LED với mã serial này trong kho."
                "order not found" in lower ->
                    return "Không tìm thấy đơn hàng tương ứng."
                "qr" in lower && ("invalid" in lower || "signature" in lower || "expired" in lower) ->
                    return "Mã QR thiết bị LED không hợp lệ."
                "ahamove" in lower && "distance" in lower ->
                    return "Địa điểm giao hàng nằm ngoài khoảng cách phục vụ của AhaMove."
                hasVietnameseDiacritics(serverMsg) ->
                    return serverMsg!!
            }
        }
        return when (httpCode) {
            401 -> "Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại."
            403 -> "Tài khoản không có quyền thao tác xử lý đơn hàng."
            404 -> "Không tìm thấy đơn hàng hoặc thiết bị tương ứng."
            409 -> "Thiết bị hoặc đơn hàng hiện không thể xử lý. Vui lòng kiểm tra lại."
            else -> fallback
        }
    }

    private fun hasVietnameseDiacritics(text: String?): Boolean {
        if (text.isNullOrBlank()) return false
        return text.any { ch -> ch.code > 127 }
    }

    companion object {
        private val EMBEDDED_AHAMOVE_CODE_REGEX = Regex("""AhaMove rejected[^()]*\(([A-Z0-9_]+)\)""", RegexOption.IGNORE_CASE)
        private val DISTANCE_KM_REGEX = Regex("""([\d.,]+)\s*km""", RegexOption.IGNORE_CASE)
    }

    private fun StaffOrderSummaryDto.toDomain() = StaffOrderSummary(
        orderId = orderId,
        orderType = orderType,
        status = status,
        paymentStatus = paymentStatus,
        deliveryStatus = deliveryStatus,
        customerFullName = customerFullName,
        customerEmail = customerEmail,
        recipientName = recipientName,
        recipientPhone = recipientPhone,
        totalAmount = totalAmount,
        totalItems = totalItems,
        primaryProductName = primaryProductName,
        primaryProductThumbnail = primaryProductThumbnail,
        createdAt = createdAt,
        updatedAt = updatedAt
    )

    private fun OrderFulfillmentOptionsDto.toDomain() = OrderFulfillmentOptions(
        orderId = orderId,
        status = status,
        linkable = linkable,
        orderRequiredCount = orderRequiredCount,
        orderLinkedCount = orderLinkedCount,
        items = items.map { it.toDomain() }
    )

    private fun FulfillmentItemOptionsDto.toDomain() = FulfillmentItemOptions(
        orderItemId = orderItemId,
        productId = productId,
        productName = productName,
        productType = productType,
        requiredCount = requiredCount,
        linkedCount = linkedCount,
        modelIds = modelIds,
        linkedDevices = linkedDevices.map { it.toDomain() },
        inStockCount = inStockCount
    )

    private fun FulfillmentDeviceDto.toDomain() = FulfillmentDevice(
        instanceId = instanceId,
        modelId = modelId,
        modelName = modelName,
        serialNumber = serialNumber,
        macAddress = macAddress,
        status = status,
        orderItemId = orderItemId
    )
}
