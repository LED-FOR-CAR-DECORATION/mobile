package com.carled.app.presentation.screens.staff

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.carled.app.core.common.Resource
import com.carled.app.domain.model.staff.AHAMOVE_SERVICES
import com.carled.app.domain.model.staff.DEFAULT_DISPATCH_REMARKS
import com.carled.app.domain.model.staff.DispatchOrderResult
import com.carled.app.domain.model.staff.FulfillmentItemOptions
import com.carled.app.domain.model.staff.OrderFulfillmentOptions
import com.carled.app.domain.model.staff.StaffOrderDeliveryInfo
import com.carled.app.domain.model.staff.extractSerialNumberFromQr
import com.carled.app.domain.repository.StaffOrderRepository
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.roundToInt

data class StaffOrderFulfillmentUiState(
    val orderId: Long,
    val options: OrderFulfillmentOptions? = null,
    val delivery: StaffOrderDeliveryInfo? = null,
    val isLoading: Boolean = false,
    val loadError: String? = null,
    val activeScanOrderItemId: Long? = null,
    val isSubmitting: Boolean = false,
    val unlinkingInstanceId: Long? = null,
    val bannerMessage: String? = null,
    val bannerIsError: Boolean = false,
    val scanStatusMessage: String? = null,
    val scanStatusIsError: Boolean = false,
    val isDispatchDialogOpen: Boolean = false,
    val isDispatching: Boolean = false,
    val dispatchServiceId: String = AHAMOVE_SERVICES.first().id,
    val dispatchWeight: String = "1.5",
    val dispatchRemarks: String = DEFAULT_DISPATCH_REMARKS,
    val dispatchError: String? = null,
    val dispatchResult: DispatchOrderResult? = null
) {
    val activeScanItem: FulfillmentItemOptions?
        get() = activeScanOrderItemId?.let { id -> options?.items?.firstOrNull { it.orderItemId == id } }

    val canShowDispatchAction: Boolean
        get() = options != null &&
            options.linkable &&
            options.orderRequiredCount > 0 &&
            (delivery == null || !delivery.isDispatched)

    val canDispatchNow: Boolean
        get() = canShowDispatchAction &&
            options?.isFullyFulfilled == true &&
            !isSubmitting &&
            !isDispatching &&
            unlinkingInstanceId == null
}

class StaffOrderFulfillmentViewModel(
    private val orderId: Long,
    private val repository: StaffOrderRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(StaffOrderFulfillmentUiState(orderId = orderId))
    val uiState: StateFlow<StaffOrderFulfillmentUiState> = _uiState.asStateFlow()

    private var lastProcessedRaw: String? = null
    private var lastProcessedAtMs: Long = 0L

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, loadError = null) }
            val (optionsRes, deliveryRes) = coroutineScope {
                val optionsDeferred = async { repository.getFulfillmentOptions(orderId) }
                val deliveryDeferred = async { repository.getOrderDeliveryInfo(orderId) }
                optionsDeferred.await() to deliveryDeferred.await()
            }

            when (optionsRes) {
                is Resource.Success -> {
                    val delivery = (deliveryRes as? Resource.Success)?.data ?: _uiState.value.delivery
                    _uiState.update {
                        it.copy(
                            options = optionsRes.data,
                            delivery = delivery,
                            isLoading = false,
                            loadError = null
                        )
                    }
                }
                is Resource.Error -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            loadError = optionsRes.message
                        )
                    }
                }
                Resource.Loading -> Unit
            }
        }
    }

    fun openScannerFor(orderItemId: Long) {
        lastProcessedRaw = null
        lastProcessedAtMs = 0L
        _uiState.update {
            it.copy(
                activeScanOrderItemId = orderItemId,
                scanStatusMessage = null,
                scanStatusIsError = false
            )
        }
    }

    fun closeScanner() {
        lastProcessedRaw = null
        lastProcessedAtMs = 0L
        _uiState.update {
            it.copy(
                activeScanOrderItemId = null,
                scanStatusMessage = null,
                scanStatusIsError = false
            )
        }
    }

    fun resumeScanning() {
        lastProcessedRaw = null
        lastProcessedAtMs = 0L
        _uiState.update { it.copy(scanStatusMessage = null, scanStatusIsError = false) }
    }

    fun dismissBanner() {
        _uiState.update { it.copy(bannerMessage = null, bannerIsError = false) }
    }

    fun dismissDispatchResult() {
        _uiState.update { it.copy(dispatchResult = null) }
    }

    fun openDispatchDialog() {
        val requiredUnits = _uiState.value.options?.orderRequiredCount ?: 1L
        val estimatedWeight = max(0.5, (requiredUnits * 0.8 * 10.0).roundToInt() / 10.0)
        _uiState.update {
            it.copy(
                isDispatchDialogOpen = true,
                dispatchServiceId = AHAMOVE_SERVICES.first().id,
                dispatchWeight = estimatedWeight.toString(),
                dispatchRemarks = DEFAULT_DISPATCH_REMARKS,
                dispatchError = null
            )
        }
    }

    fun closeDispatchDialog() {
        if (_uiState.value.isDispatching) return
        _uiState.update { it.copy(isDispatchDialogOpen = false, dispatchError = null) }
    }

    fun updateDispatchServiceId(serviceId: String) {
        _uiState.update { it.copy(dispatchServiceId = serviceId, dispatchError = null) }
    }

    fun updateDispatchWeight(weight: String) {
        _uiState.update { it.copy(dispatchWeight = weight, dispatchError = null) }
    }

    fun updateDispatchRemarks(remarks: String) {
        _uiState.update { it.copy(dispatchRemarks = remarks.take(500), dispatchError = null) }
    }

    fun submitDispatchToAhamove() {
        val state = _uiState.value
        if (state.isDispatching) return

        val serviceId = state.dispatchServiceId.trim()
        if (serviceId.isEmpty()) {
            _uiState.update { it.copy(dispatchError = "Vui lòng chọn gói dịch vụ vận chuyển AhaMove.") }
            return
        }

        val weightText = state.dispatchWeight.trim().replace(',', '.')
        val parsedWeight: Double? = if (weightText.isEmpty()) {
            null
        } else {
            val numeric = weightText.toDoubleOrNull()
            if (numeric == null || !numeric.isFinite() || numeric <= 0.0 || numeric > 10000.0) {
                _uiState.update { it.copy(dispatchError = "Khối lượng kiện hàng phải lớn hơn 0 và không quá 10.000 kg.") }
                return
            }
            numeric
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isDispatching = true, dispatchError = null) }
            when (val res = repository.dispatchOrder(
                orderId = orderId,
                serviceId = serviceId,
                remarks = state.dispatchRemarks.trim().takeIf { it.isNotEmpty() },
                weight = parsedWeight
            )) {
                is Resource.Success -> {
                    val result = res.data
                    val (optionsRes, deliveryRes) = coroutineScope {
                        val optionsDeferred = async { repository.getFulfillmentOptions(orderId) }
                        val deliveryDeferred = async { repository.getOrderDeliveryInfo(orderId) }
                        optionsDeferred.await() to deliveryDeferred.await()
                    }
                    _uiState.update { current ->
                        current.copy(
                            options = (optionsRes as? Resource.Success)?.data ?: current.options,
                            delivery = (deliveryRes as? Resource.Success)?.data ?: current.delivery,
                            isDispatching = false,
                            isDispatchDialogOpen = false,
                            dispatchError = null,
                            dispatchResult = result,
                            bannerMessage = null
                        )
                    }
                }
                is Resource.Error -> {
                    _uiState.update {
                        it.copy(
                            isDispatching = false,
                            dispatchError = res.message
                        )
                    }
                }
                Resource.Loading -> Unit
            }
        }
    }

    fun onQrScanned(raw: String) {
        val state = _uiState.value
        val orderItemId = state.activeScanOrderItemId ?: return
        if (state.isSubmitting) return

        val now = System.currentTimeMillis()
        if (raw == lastProcessedRaw && now - lastProcessedAtMs < SCAN_COOLDOWN_MS) {
            return
        }
        lastProcessedRaw = raw
        lastProcessedAtMs = now

        val serialNumber = extractSerialNumberFromQr(raw)
        if (serialNumber == null) {
            _uiState.update {
                it.copy(
                    scanStatusMessage = "Mã QR không phải tem thiết bị LED hợp lệ. Vui lòng quét mã QR in trên sản phẩm.",
                    scanStatusIsError = true
                )
            }
            return
        }

        linkSerial(orderItemId = orderItemId, serialNumber = serialNumber, fromScanner = true)
    }

    fun linkManualSerial(orderItemId: Long, serialInput: String) {
        val serial = extractSerialNumberFromQr(serialInput) ?: serialInput.trim()
        if (serial.isEmpty()) {
            _uiState.update {
                it.copy(
                    bannerMessage = "Vui lòng nhập mã serial thiết bị LED.",
                    bannerIsError = true
                )
            }
            return
        }
        linkSerial(orderItemId = orderItemId, serialNumber = serial, fromScanner = false)
    }

    private fun linkSerial(orderItemId: Long, serialNumber: String, fromScanner: Boolean) {
        if (_uiState.value.isSubmitting) return

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isSubmitting = true,
                    scanStatusMessage = if (fromScanner) "Đang gắn thiết bị $serialNumber..." else it.scanStatusMessage,
                    scanStatusIsError = false
                )
            }

            when (val res = repository.linkDevice(orderId, orderItemId, serialNumber)) {
                is Resource.Success -> {
                    val linked = res.data
                    val refreshed = repository.getFulfillmentOptions(orderId)
                    val refreshedOptions = (refreshed as? Resource.Success)?.data ?: _uiState.value.options
                    val updatedItem = refreshedOptions?.items?.firstOrNull { it.orderItemId == orderItemId }
                    val itemDone = updatedItem?.isFulfilled
                        ?: (linked.itemFulfilledCount >= linked.itemRequiredCount && linked.itemRequiredCount > 0)

                    val successText = if (linked.isFullyFulfilled) {
                        "Đã gắn ${linked.serialNumber}. Đủ ${linked.orderFulfilledCount}/${linked.orderRequiredCount} thiết bị LED — bạn có thể gửi hàng qua AhaMove ngay!"
                    } else {
                        "Đã gắn ${linked.serialNumber} (${linked.itemFulfilledCount}/${linked.itemRequiredCount} cho dòng này)."
                    }

                    lastProcessedRaw = null
                    lastProcessedAtMs = 0L

                    _uiState.update {
                        it.copy(
                            options = refreshedOptions,
                            isSubmitting = false,
                            activeScanOrderItemId = if (fromScanner && !itemDone) orderItemId else null,
                            bannerMessage = successText,
                            bannerIsError = false,
                            scanStatusMessage = if (fromScanner && !itemDone) {
                                "Đã gắn ${linked.serialNumber}! Quét tiếp thiết bị kế tiếp (${linked.itemFulfilledCount}/${linked.itemRequiredCount})."
                            } else {
                                null
                            },
                            scanStatusIsError = false
                        )
                    }
                }
                is Resource.Error -> {
                    _uiState.update {
                        it.copy(
                            isSubmitting = false,
                            bannerMessage = if (!fromScanner) res.message else it.bannerMessage,
                            bannerIsError = if (!fromScanner) true else it.bannerIsError,
                            scanStatusMessage = if (fromScanner) res.message else it.scanStatusMessage,
                            scanStatusIsError = if (fromScanner) true else it.scanStatusIsError
                        )
                    }
                }
                Resource.Loading -> Unit
            }
        }
    }

    fun unlinkDevice(instanceId: Long, serialNumber: String) {
        if (_uiState.value.unlinkingInstanceId != null || _uiState.value.isSubmitting) return

        viewModelScope.launch {
            _uiState.update { it.copy(unlinkingInstanceId = instanceId) }
            when (val res = repository.unlinkDevice(orderId, instanceId)) {
                is Resource.Success -> {
                    val refreshed = repository.getFulfillmentOptions(orderId)
                    val refreshedOptions = (refreshed as? Resource.Success)?.data ?: _uiState.value.options
                    _uiState.update {
                        it.copy(
                            options = refreshedOptions,
                            unlinkingInstanceId = null,
                            bannerMessage = "Đã gỡ thiết bị $serialNumber và trả về kho (IN_STOCK).",
                            bannerIsError = false
                        )
                    }
                }
                is Resource.Error -> {
                    _uiState.update {
                        it.copy(
                            unlinkingInstanceId = null,
                            bannerMessage = res.message,
                            bannerIsError = true
                        )
                    }
                }
                Resource.Loading -> Unit
            }
        }
    }

    companion object {
        private const val SCAN_COOLDOWN_MS = 2500L
    }
}
