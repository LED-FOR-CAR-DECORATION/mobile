package com.carled.app.domain.model.staff

import com.google.gson.JsonObject
import com.google.gson.JsonParser

data class StaffOrderSummary(
    val orderId: Long,
    val orderType: String,
    val status: String,
    val paymentStatus: String?,
    val deliveryStatus: String?,
    val customerFullName: String?,
    val customerEmail: String?,
    val recipientName: String?,
    val recipientPhone: String?,
    val totalAmount: Double,
    val totalItems: Int,
    val primaryProductName: String,
    val primaryProductThumbnail: String?,
    val createdAt: String,
    val updatedAt: String?
)

data class StaffOrderPage(
    val items: List<StaffOrderSummary>,
    val page: Int,
    val size: Int,
    val totalElements: Long,
    val totalPages: Int
)

data class OrderFulfillmentOptions(
    val orderId: Long,
    val status: String,
    val linkable: Boolean,
    val orderRequiredCount: Long,
    val orderLinkedCount: Long,
    val items: List<FulfillmentItemOptions>
) {
    val isFullyFulfilled: Boolean
        get() = orderRequiredCount > 0 && orderLinkedCount >= orderRequiredCount
}

data class FulfillmentItemOptions(
    val orderItemId: Long,
    val productId: Long,
    val productName: String,
    val productType: String,
    val requiredCount: Long,
    val linkedCount: Long,
    val modelIds: List<Long>,
    val linkedDevices: List<FulfillmentDevice>,
    val inStockCount: Long
) {
    val isFulfilled: Boolean
        get() = requiredCount > 0 && linkedCount >= requiredCount
}

data class FulfillmentDevice(
    val instanceId: Long,
    val modelId: Long,
    val modelName: String,
    val serialNumber: String,
    val macAddress: String?,
    val status: String,
    val orderItemId: Long?
)

data class LinkedFulfillmentDevice(
    val orderId: Long,
    val orderStatus: String,
    val fulfillmentId: Long,
    val orderItemId: Long,
    val instanceId: Long,
    val serialNumber: String,
    val macAddress: String?,
    val modelId: Long?,
    val modelName: String?,
    val instanceStatus: String?,
    val itemFulfilledCount: Long,
    val itemRequiredCount: Long,
    val orderFulfilledCount: Long,
    val orderRequiredCount: Long,
    val isFullyFulfilled: Boolean
)

data class StaffOrderDeliveryInfo(
    val carrier: String?,
    val recipientName: String,
    val recipientPhone: String,
    val fullAddress: String,
    val deliveryStatus: String,
    val trackingNumber: String?,
    val trackingUrl: String?,
    val carrierFee: Double?
) {
    val isDispatched: Boolean
        get() = deliveryStatus.uppercase() in setOf("ASSIGNED", "SHIPPING", "DELIVERED")
}

data class DispatchOrderResult(
    val orderId: Long,
    val orderStatus: String,
    val deliveryStatus: String,
    val trackingNumber: String,
    val trackingUrl: String?,
    val carrierFee: Double?
)

data class AhamoveServiceOption(
    val id: String,
    val name: String
)

val AHAMOVE_SERVICES: List<AhamoveServiceOption> = listOf(
    AhamoveServiceOption("SGN-BIKE", "SGN-BIKE — Xe máy nội thành TP.HCM (Khuyên dùng cho đơn LED lẻ)"),
    AhamoveServiceOption("SGN-EXPRESS", "SGN-EXPRESS — Giao hỏa tốc nội thành TP.HCM (Lấy & giao ngay)"),
    AhamoveServiceOption("SGN-SAMEDAY", "SGN-SAMEDAY — Giao trong ngày nội thành TP.HCM (Tiết kiệm)"),
    AhamoveServiceOption("SGN-SUPER", "SGN-SUPER — Siêu tốc TP.HCM (Ưu tiên tài xế gần nhất)"),
    AhamoveServiceOption("SGN-BULKY", "SGN-BULKY — Xe máy chở hàng cồng kềnh TP.HCM (Nhiều bảng LED)"),
    AhamoveServiceOption("SGN-VAN-500", "SGN-VAN-500 — Xe Van 500kg (Nội thành không cấm tải)"),
    AhamoveServiceOption("SGN-TRUCK-500", "SGN-TRUCK-500 — Xe tải 500kg (Đơn sỉ số lượng lớn)"),
    AhamoveServiceOption("SGN-TRUCK-1000", "SGN-TRUCK-1000 — Xe tải 1 tấn (Đơn đại lý / sự kiện)"),
    AhamoveServiceOption("BIKE", "BIKE — Xe máy tiêu chuẩn ngoại thành / tỉnh lân cận"),
    AhamoveServiceOption("2H", "2H — Giao hàng siêu tốc trong 2 giờ"),
    AhamoveServiceOption("HAN-BIKE", "HAN-BIKE — Xe máy nội thành Hà Nội"),
    AhamoveServiceOption("HAN-EXPRESS", "HAN-EXPRESS — Giao hỏa tốc nội thành Hà Nội")
)

const val DEFAULT_DISPATCH_REMARKS = "Linh kiện LED dán kính xe dễ vỡ, vui lòng liên hệ trước khi giao."

private val PLAIN_SERIAL_REGEX = Regex("^[A-Za-z0-9][A-Za-z0-9._-]{2,63}$")

/**
 * Extracts the LED hardware serial number (`sn`) from either:
 * 1. The signed factory QR JSON payload (`{"v":1,"sn":"LMT-...","mac":"...","sig":"..."}`), or
 * 2. A plain serial number label/QR string (e.g. `LMT-64X64-SEED-0001`).
 */
fun extractSerialNumberFromQr(raw: String): String? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return null

    if (trimmed.startsWith("{")) {
        return try {
            val root = JsonParser.parseString(trimmed).asJsonObject
            val payloadObj: JsonObject = when {
                root.has("qrPayload") && root.get("qrPayload").isJsonPrimitive ->
                    JsonParser.parseString(root.get("qrPayload").asString).asJsonObject
                root.has("qrPayload") && root.get("qrPayload").isJsonObject ->
                    root.getAsJsonObject("qrPayload")
                else -> root
            }
            val sn = payloadObj.get("sn")?.takeIf { it.isJsonPrimitive }?.asString?.trim()
            sn?.takeIf { it.isNotEmpty() && PLAIN_SERIAL_REGEX.matches(it) }
        } catch (_: Exception) {
            null
        }
    }

    if (trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)) {
        return null
    }
    return trimmed.takeIf { PLAIN_SERIAL_REGEX.matches(it) }
}
