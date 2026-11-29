package com.carled.app.presentation.screens.control

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.carled.app.domain.model.ble.ConnectionState
import com.carled.app.presentation.components.*
import com.carled.app.presentation.theme.*

@Composable
fun MirageControlScreen(
    vm: ControlViewModel,
    ownedDevices: OwnedDevicesViewModel,
    back: () -> Unit,
    scanner: () -> Unit,
    openClaimDevice: () -> Unit = {},
    openDeviceInfo: (String) -> Unit = {}
) {
    val feedbackMessage by vm.feedbackMessage.collectAsState()
    val devicesState by ownedDevices.uiState.collectAsState()
    val connectionState by vm.connectionState.collectAsState()
    // BLE only holds one connection at a time, so once it's Connected, every
    // other owned device is unreachable until this one disconnects — grey
    // those rows out rather than let the user tap into a dead end.
    val connectedMac = (connectionState as? ConnectionState.Connected)?.deviceAddress
    var help by remember { mutableStateOf(false) }

    Box(
        Modifier
            .fillMaxSize()
            .background(MirageBackground)
            .systemBarsPadding()
    ) {
        WindowFrame(
            title = "Thiết bị của tôi",
            onClose = back,
            modifier = Modifier.fillMaxSize()
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                DeviceSection(title = "Quản lý thiết bị", onAdd = openClaimDevice) {
                    when (val state = devicesState) {
                        is OwnedDevicesUiState.Loading -> EmptyRow("Đang tải danh sách thiết bị…")
                        is OwnedDevicesUiState.Error -> EmptyRow(state.message)
                        is OwnedDevicesUiState.Loaded -> {
                            if (state.devices.isEmpty()) {
                                EmptyRow("Chưa có thiết bị nào. Nhấn + để quét mã QR và thêm thiết bị.")
                            } else {
                                state.devices.forEach { device ->
                                    val isConnectedDevice = connectedMac != null && device.macAddress == connectedMac
                                    OwnedDeviceRow(
                                        label = device.deviceName,
                                        serialNumber = device.serialNumber ?: "—",
                                        enabled = connectedMac == null || isConnectedDevice,
                                        connected = isConnectedDevice,
                                        onOpenInfo = { openDeviceInfo(device.id) }
                                    )
                                }
                            }
                        }
                    }
                }

                GuideRow(text = "Hướng dẫn Bluetooth", onClick = { help = true })

                feedbackMessage?.let { Text(it, color = MirageMuted, fontSize = 13.sp) }
            }
        }

        if (help) AlertDialog(
            onDismissRequest = { help = false },
            title = { Text("Kết nối Bluetooth") },
            text = { Text("Bật nguồn LED và Bluetooth trên điện thoại. Android 12 trở lên cần quyền Thiết bị ở gần; Android cũ hơn cần quyền Vị trí để quét BLE. Đặt điện thoại gần LED rồi chọn Thêm thiết bị. Điều khiển BLE không cần Internet.") },
            confirmButton = { TextButton(onClick = { help = false }) { Text("Đã hiểu") } }
        )
    }
}


@Composable
private fun OwnedDeviceRow(
    label: String,
    serialNumber: String,
    enabled: Boolean,
    connected: Boolean,
    onOpenInfo: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.45f)
            .flatSurface(color = Cream)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, color = Ink, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Text(
                if (connected) "Serial: $serialNumber · Đã kết nối" else "Serial: $serialNumber",
                color = MirageMuted,
                fontSize = 12.sp
            )
        }
        Spacer(Modifier.width(8.dp))

        // Slimmer height using reduced vertical padding (4.dp)
        Box(
            Modifier
                .hardSurface(
                    color = if (enabled) GreenLight else MirageMuted.copy(alpha = 0.25f),
                    offset = 4.dp,
                    borderWidth = 2.dp
                )
                .clickable(enabled = enabled, onClick = onOpenInfo)
                .padding(horizontal = 10.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Điều khiển",
                color = Ink,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp
            )
        }
    }
}