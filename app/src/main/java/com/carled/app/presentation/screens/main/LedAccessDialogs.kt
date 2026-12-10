package com.carled.app.presentation.screens.main

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.carled.app.domain.model.OwnedDevice
import com.carled.app.presentation.components.HardButton
import com.carled.app.presentation.components.MirageMuted
import com.carled.app.presentation.components.flatSurface
import com.carled.app.presentation.screens.control.OwnedDevicesUiState
import com.carled.app.presentation.screens.control.OwnedDevicesViewModel
import com.carled.app.presentation.theme.Cream
import com.carled.app.presentation.theme.GreenLight
import com.carled.app.presentation.theme.Ink

/** Modal của [LedAccessGate]: chọn thiết bị khi chưa kết nối, chờ kiểm tra firmware, báo firmware cũ. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LedAccessDialogs(gate: LedAccessGate, ownedDevices: OwnedDevicesViewModel, openScan: () -> Unit) {
    when (val state = gate.state.collectAsState().value) {
        LedGateState.Hidden -> Unit
        is LedGateState.Picking -> {
            val devicesState by ownedDevices.uiState.collectAsState()
            LaunchedEffect(Unit) { if (devicesState !is OwnedDevicesUiState.Loaded) ownedDevices.refresh() }
            ModalBottomSheet(
                onDismissRequest = gate::dismiss,
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                containerColor = Cream
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Kết nối LED", color = Ink, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                    Text("${state.feature.title} cần kết nối Bluetooth với LED. Chọn thiết bị để kết nối và dùng ngay.",
                        color = MirageMuted, fontSize = 13.sp)
                    when (val list = devicesState) {
                        OwnedDevicesUiState.Loading -> Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(Modifier.size(20.dp), color = Ink, strokeWidth = 2.dp)
                            Text("  Đang tải danh sách thiết bị…", color = Ink)
                        }
                        is OwnedDevicesUiState.Error -> Text(list.message, color = MaterialTheme.colorScheme.error)
                        is OwnedDevicesUiState.Loaded -> if (list.devices.isEmpty()) {
                            Text("Tài khoản chưa có thiết bị LED nào. Quét để tìm LED ở gần.", color = Ink)
                        } else {
                            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 320.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(list.devices, key = { it.id }) { device ->
                                    DeviceRow(device, state.connectingMac, onClick = { gate.connect(device.macAddress) })
                                }
                            }
                        }
                    }
                    state.error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 14.sp) }
                    HardButton(
                        text = "Quét thiết bị mới",
                        onClick = { gate.dismiss(); openScan() },
                        enabled = state.connectingMac == null,
                        filled = false,
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    )
                }
            }
        }
        is LedGateState.CheckingFirmware -> AlertDialog(
            onDismissRequest = gate::dismiss,
            title = { Text(state.feature.title) },
            text = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(20.dp), color = Ink, strokeWidth = 2.dp)
                    Text("  Đang kiểm tra phiên bản firmware của LED…")
                }
            },
            confirmButton = { TextButton(onClick = gate::dismiss) { Text("Hủy") } }
        )
        is LedGateState.FirmwareTooOld -> AlertDialog(
            onDismissRequest = gate::dismiss,
            modifier = Modifier.testTag("firmwareTooOld"),
            title = { Text("Không thể mở tính năng") },
            text = {
                Text("Phiên bản firmware của LED hiện không khả dụng" +
                    " (${state.version?.let { "đang là $it" } ?: "không xác định"}, cần từ ${state.feature.minFirmware} trở lên)." +
                    " Cập nhật firmware trong mục Thiết bị rồi thử lại.")
            },
            confirmButton = { TextButton(onClick = gate::dismiss) { Text("Đã hiểu") } }
        )
        is LedGateState.Failed -> AlertDialog(
            onDismissRequest = gate::dismiss,
            title = { Text(state.feature.title) },
            text = { Text(state.message) },
            confirmButton = { TextButton(onClick = gate::dismiss) { Text("Đóng") } }
        )
    }
}

@Composable
private fun DeviceRow(device: OwnedDevice, connectingMac: String?, onClick: () -> Unit) {
    val connecting = connectingMac.equals(device.macAddress, ignoreCase = true)
    Row(
        Modifier.fillMaxWidth()
            .flatSurface(color = if (connecting) GreenLight else Cream)
            .clickable(enabled = connectingMac == null && device.macAddress.isNotBlank(), onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(device.deviceName, color = Ink, fontWeight = FontWeight.Bold)
            Text(device.macAddress.ifBlank { "Chưa có địa chỉ Bluetooth" }, color = MirageMuted, fontSize = 12.sp)
        }
        if (connecting) {
            CircularProgressIndicator(Modifier.size(20.dp), color = Ink, strokeWidth = 2.dp)
            Text("  Đang kết nối…", color = Ink, fontSize = 13.sp)
        }
    }
}
