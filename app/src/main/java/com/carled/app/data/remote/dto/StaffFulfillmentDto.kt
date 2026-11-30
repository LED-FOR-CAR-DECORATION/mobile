package com.carled.app.data.remote.dto

data class StaffOrderSummaryDto(
    val orderId: Long,
    val orderType: String,
    val status: String,
    val paymentStatus: String? = null,
    val deliveryStatus: String? = null,
    val customerId: Long? = null,
    val customerFullName: String? = null,
    val customerEmail: String? = null,
    val recipientName: String? = null,
    val recipientPhone: String? = null,
    val totalAmount: Double = 0.0,
    val totalItems: Int = 0,
    val primaryProductName: String = "",
    val primaryProductThumbnail: String? = null,
    val createdAt: String = "",
    val updatedAt: String? = null
)

data class PaginationMetaDto(
    val page: Int = 0,
    val size: Int = 20,
    val totalElements: Long = 0L,
    val totalPages: Int = 0
)

data class OrderFulfillmentOptionsDto(
    val orderId: Long,
    val status: String,
    val linkable: Boolean = false,
    val orderRequiredCount: Long = 0L,
    val orderLinkedCount: Long = 0L,
    val items: List<FulfillmentItemOptionsDto> = emptyList()
)

data class FulfillmentItemOptionsDto(
    val orderItemId: Long,
    val productId: Long,
    val productName: String = "",
    val productType: String = "LED",
    val requiredCount: Long = 0L,
    val linkedCount: Long = 0L,
    val modelIds: List<Long> = emptyList(),
    val linkedDevices: List<FulfillmentDeviceDto> = emptyList(),
    val inStockCandidates: List<FulfillmentDeviceDto> = emptyList(),
    val inStockCount: Long = 0L
)

data class FulfillmentDeviceDto(
    val instanceId: Long,
    val modelId: Long = 0L,
    val modelName: String = "",
    val serialNumber: String = "",
    val macAddress: String? = null,
    val status: String = "",
    val orderItemId: Long? = null
)

data class LinkOrderFulfillmentDeviceRequestDto(
    val orderItemId: Long,
    val serialNumber: String
)

data class LinkOrderFulfillmentDeviceResponseDto(
    val orderId: Long,
    val orderStatus: String = "",
    val fulfillmentId: Long = 0L,
    val orderItemId: Long,
    val instanceId: Long,
    val serialNumber: String = "",
    val macAddress: String? = null,
    val modelId: Long? = null,
    val modelName: String? = null,
    val instanceStatus: String? = null,
    val progress: FulfillmentProgressDto? = null,
    val linkedAt: String? = null
)

data class FulfillmentProgressDto(
    val itemFulfilledCount: Long = 0L,
    val itemRequiredCount: Long = 0L,
    val orderFulfilledCount: Long = 0L,
    val orderRequiredCount: Long = 0L,
    val isFullyFulfilled: Boolean = false
)

data class StaffOrderDetailDto(
    val orderId: Long,
    val orderType: String = "",
    val status: String = "",
    val totalAmount: Double = 0.0,
    val delivery: StaffDeliveryDetailDto? = null
)

data class StaffDeliveryDetailDto(
    val carrier: String? = null,
    val recipientName: String = "",
    val recipientPhone: String = "",
    val fullAddress: String = "",
    val deliveryStatus: String = "PENDING",
    val trackingNumber: String? = null,
    val trackingUrl: String? = null,
    val carrierFee: Double? = null
)

data class DispatchOrderRequestDto(
    val serviceId: String,
    val remarks: String? = null,
    val weight: Double? = null
)

data class DispatchOrderResponseDto(
    val orderId: Long,
    val orderStatus: String = "SHIPPING",
    val deliveryStatus: String = "ASSIGNED",
    val trackingNumber: String = "",
    val trackingUrl: String? = null,
    val carrierFee: Double? = null
)
