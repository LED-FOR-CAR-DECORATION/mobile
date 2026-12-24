package com.carled.app.presentation.screens.main

import com.carled.app.core.common.userMessage
import com.carled.app.domain.model.ble.ConnectionState
import com.carled.app.domain.usecase.ble.BleUseCases
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

/** Tính năng cần LED: chiếu nội dung chỉ cần Bluetooth, CAN cần thêm firmware đủ mới. */
enum class LedFeature(val title: String, val minFirmware: String?) {
    PROJECT("Chiếu lên LED", null),
    CAN("Ảnh tín hiệu xe", "1.1.0")
}

object FirmwareVersion {
    /** "v1.10.2-beta" → [1, 10, 2]; null khi không đọc được. */
    fun parse(version: String?): List<Int>? {
        val core = version?.trim()?.removePrefix("v")?.removePrefix("V")
            ?.takeWhile { it.isDigit() || it == '.' }?.trim('.')
        if (core.isNullOrEmpty()) return null
        return core.split('.').map { it.toIntOrNull() ?: return null }
    }

    fun atLeast(version: String?, minimum: String): Boolean {
        val have = parse(version) ?: return false
        val need = parse(minimum) ?: return true
        for (i in 0 until maxOf(have.size, need.size)) {
            val a = have.getOrElse(i) { 0 }
            val b = need.getOrElse(i) { 0 }
            if (a != b) return a > b
        }
        return true
    }
}

sealed interface LedGateState {
    data object Hidden : LedGateState
    /** Chưa kết nối: hiện danh sách thiết bị để chọn. */
    data class Picking(val feature: LedFeature, val connectingMac: String? = null, val error: String? = null) : LedGateState
    data class CheckingFirmware(val feature: LedFeature) : LedGateState
    /** Firmware quá cũ (hoặc không trả lời được câu hỏi phiên bản). */
    data class FirmwareTooOld(val feature: LedFeature, val version: String?) : LedGateState
    data class Failed(val feature: LedFeature, val message: String) : LedGateState
}

/**
 * Cổng trước các tính năng dùng LED: đảm bảo đã kết nối Bluetooth (nếu chưa thì cho chọn thiết bị,
 * kết nối xong là vào tính năng luôn) và, với CAN, firmware LED từ 1.1.0 trở lên.
 */
class LedAccessGate(
    private val scope: CoroutineScope,
    private val ble: BleUseCases,
    private val readFirmware: suspend (mac: String) -> String,
    private val connectTimeoutMs: Long = 20_000
) {
    private val _state = MutableStateFlow<LedGateState>(LedGateState.Hidden)
    val state: StateFlow<LedGateState> = _state.asStateFlow()

    private var pending: (() -> Unit)? = null
    private var job: Job? = null
    /** Phiên bản đã đọc theo MAC, để không hỏi lại LED mỗi lần mở tính năng. */
    private val firmwareByMac = mutableMapOf<String, String>()

    fun request(feature: LedFeature, onReady: () -> Unit) {
        job?.cancel()
        pending = onReady
        val connected = ble.getConnectionState().value as? ConnectionState.Connected
        if (connected == null) _state.value = LedGateState.Picking(feature)
        else proceed(feature, connected.deviceAddress)
    }

    fun connect(mac: String) {
        val picking = _state.value as? LedGateState.Picking ?: return
        if (picking.connectingMac != null) return
        _state.value = picking.copy(connectingMac = mac, error = null)
        job = scope.launch {
            try {
                val current = ble.getConnectionState().value
                if (current is ConnectionState.Connected && !current.deviceAddress.equals(mac, true)) {
                    ble.disconnectDevice()
                }
                if (current !is ConnectionState.Connected || !current.deviceAddress.equals(mac, true)) {
                    ble.connectDevice(mac)
                }
                val result = withTimeout(connectTimeoutMs) {
                    ble.getConnectionState().first { it is ConnectionState.Connected || it is ConnectionState.Error }
                }
                if (result is ConnectionState.Connected) {
                    proceed(picking.feature, result.deviceAddress)
                } else {
                    _state.value = picking.copy(error = "Không kết nối được: ${(result as ConnectionState.Error).message}")
                }
            } catch (e: TimeoutCancellationException) {
                ble.disconnectDevice()
                _state.value = picking.copy(error = "Không tìm thấy LED. Bật nguồn LED, để gần điện thoại rồi thử lại.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = picking.copy(error = e.userMessage("Không kết nối được LED."))
            }
        }
    }

    fun dismiss() {
        job?.cancel()
        pending = null
        _state.value = LedGateState.Hidden
    }

    private fun proceed(feature: LedFeature, mac: String) {
        val minimum = feature.minFirmware ?: return open()
        val known = firmwareByMac[mac.uppercase()]
        if (known != null) return if (FirmwareVersion.atLeast(known, minimum)) open()
        else { _state.value = LedGateState.FirmwareTooOld(feature, known) }

        _state.value = LedGateState.CheckingFirmware(feature)
        job = scope.launch {
            try {
                val version = readFirmware(mac)
                firmwareByMac[mac.uppercase()] = version
                if (FirmwareVersion.atLeast(version, minimum)) open()
                else _state.value = LedGateState.FirmwareTooOld(feature, version)
            } catch (e: TimeoutCancellationException) {
                // Firmware cũ không trả lời câu hỏi phiên bản.
                _state.value = LedGateState.FirmwareTooOld(feature, null)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = LedGateState.Failed(feature, e.userMessage("Không đọc được phiên bản firmware của LED."))
            }
        }
    }

    private fun open() {
        _state.value = LedGateState.Hidden
        val action = pending
        pending = null
        action?.invoke()
    }
}
