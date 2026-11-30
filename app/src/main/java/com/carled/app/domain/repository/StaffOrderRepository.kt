package com.carled.app.domain.repository

import com.carled.app.core.common.Resource
import com.carled.app.domain.model.staff.DispatchOrderResult
import com.carled.app.domain.model.staff.LinkedFulfillmentDevice
import com.carled.app.domain.model.staff.OrderFulfillmentOptions
import com.carled.app.domain.model.staff.StaffOrderDeliveryInfo
import com.carled.app.domain.model.staff.StaffOrderPage

interface StaffOrderRepository {
    suspend fun listPendingOrders(
        statusFilter: String? = null,
        page: Int = 0,
        size: Int = 20
    ): Resource<StaffOrderPage>

    suspend fun getOrderDeliveryInfo(orderId: Long): Resource<StaffOrderDeliveryInfo?>

    suspend fun getFulfillmentOptions(orderId: Long): Resource<OrderFulfillmentOptions>

    suspend fun linkDevice(
        orderId: Long,
        orderItemId: Long,
        serialNumber: String
    ): Resource<LinkedFulfillmentDevice>

    suspend fun unlinkDevice(
        orderId: Long,
        instanceId: Long
    ): Resource<Unit>

    suspend fun dispatchOrder(
        orderId: Long,
        serviceId: String,
        remarks: String?,
        weight: Double?
    ): Resource<DispatchOrderResult>
}
