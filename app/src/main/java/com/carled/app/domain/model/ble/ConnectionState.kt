package com.carled.app.domain.model.ble

/**
 * Trạng thái kết nối BLE của ứng dụng đối với ESP32 LED.
 */
sealed class ConnectionState {
    object Disconnected : ConnectionState()
    object Scanning : ConnectionState()
    object Connecting : ConnectionState()
    data class Connected(val deviceName: String, val deviceAddress: String) : ConnectionState()
    /** [phoneBlocked]: Bluetooth is off or not permitted on the phone, so trying another LED cannot help. */
    data class Error(val message: String, val phoneBlocked: Boolean = false) : ConnectionState()
}