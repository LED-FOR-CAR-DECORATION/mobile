package com.carled.app.presentation.screens.control

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.carled.app.data.firmware.hasNotificationPermission
import com.carled.app.data.firmware.notificationPermissions
import com.carled.app.domain.model.ble.ConnectionState
import com.carled.app.presentation.components.*
import com.carled.app.presentation.theme.*

private const val DevicesPageSize = 4

@Composable
fun MirageControlScreen(
    vm: ControlViewModel,
    ownedDevices: OwnedDevicesViewModel,
    back: () -> Unit,
    scanner: () -> Unit,
    openClaimDevice: () -> Unit = {},
    openDeviceInfo: (String) -> Unit = {},
    firmwareUpdatesByDeviceId: Map<String, FirmwareUpdateNotice> = emptyMap()
) {
    val feedbackMessage by vm.feedbackMessage.collectAsState()
    val devicesState by ownedDevices.uiState.collectAsState()
    val connectionState by vm.connectionState.collectAsState()
    // BLE only holds one connection at a time, so once it's Connected, every
    // other owned device is unreachable until this one disconnects — grey
    // those rows out rather than let the user tap into a dead end.
    val connectedMac = (connectionState as? ConnectionState.Connected)?.deviceAddress
    var help by remember { mutableStateOf(false) }

    // Background firmware-update notifications are scheduled once in
    // ServiceLocator.initialize(); this screen just asks for the notification
    // permission on API 33+ if it hasn't been granted yet.
    val context = LocalContext.current
    var notificationPermissionRequested by rememberSaveable { mutableStateOf(false) }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { /* no explicit handling needed: notify() checks areNotificationsEnabled() before posting */ }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 && !hasNotificationPermission(context) && !notificationPermissionRequested) {
            notificationPermissionRequested = true
            notificationPermissionLauncher.launch(notificationPermissions())
        }
    }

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
                DeviceSection(
                    title = "Quản lý thiết bị",
                    onAdd = openClaimDevice,
                    showRedDot = firmwareUpdatesByDeviceId.isNotEmpty()
                ) {
                    when (val state = devicesState) {
                        is OwnedDevicesUiState.Loading -> EmptyRow("Đang tải danh sách thiết bị…")
                        is OwnedDevicesUiState.Error -> EmptyRow(state.message)
                        is OwnedDevicesUiState.Loaded -> {
                            if (state.devices.isEmpty()) {
                                EmptyRow("Chưa có thiết bị nào. Nhấn + để quét mã QR và thêm thiết bị.")
                            } else {
                                // The device currently in use is pinned to the front so it always
                                // lands on page 1, pushing the greyed-out ones back.
                                val orderedDevices = remember(state.devices, connectedMac) {
                                    if (connectedMac == null) {
                                        state.devices
                                    } else {
                                        val inUse = state.devices.filter { it.macAddress == connectedMac }
                                        val rest = state.devices.filterNot { it.macAddress == connectedMac }
                                        inUse + rest
                                    }
                                }

                                var devicePage by rememberSaveable(connectedMac) { mutableIntStateOf(0) }
                                val totalDevicePages = ((orderedDevices.size + DevicesPageSize - 1) / DevicesPageSize)
                                    .coerceAtLeast(1)
                                LaunchedEffect(orderedDevices.size) {
                                    if (devicePage >= totalDevicePages) {
                                        devicePage = (totalDevicePages - 1).coerceAtLeast(0)
                                    }
                                }
                                val pagedDevices = remember(orderedDevices, devicePage) {
                                    val fromIndex = (devicePage * DevicesPageSize).coerceAtMost(orderedDevices.size)
                                    val toIndex = (fromIndex + DevicesPageSize).coerceAtMost(orderedDevices.size)
                                    orderedDevices.subList(fromIndex, toIndex)
                                }

                                pagedDevices.forEach { device ->
                                    val isConnectedDevice = connectedMac != null && device.macAddress == connectedMac
                                    OwnedDeviceRow(
                                        label = device.deviceName,
                                        enabled = connectedMac == null || isConnectedDevice,
                                        connected = isConnectedDevice,
                                        firmwareUpdate = firmwareUpdatesByDeviceId[device.id],
                                        onOpenInfo = { openDeviceInfo(device.id) }
                                    )
                                }

                                if (totalDevicePages > 1) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        DevicePagerButton(
                                            label = "< Trước",
                                            enabled = devicePage > 0,
                                            onClick = { devicePage = (devicePage - 1).coerceAtLeast(0) },
                                            modifier = Modifier.weight(1f).height(40.dp)
                                        )
                                        Box(
                                            modifier = Modifier
                                                .flatSurface(color = GreenLight)
                                                .padding(horizontal = 10.dp, vertical = 8.dp)
                                        ) {
                                            Text(
                                                text = "Trang ${devicePage + 1}/$totalDevicePages",
                                                color = Ink,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                        DevicePagerButton(
                                            label = "Sau >",
                                            enabled = devicePage < totalDevicePages - 1,
                                            onClick = { devicePage = (devicePage + 1).coerceAtMost(totalDevicePages - 1) },
                                            modifier = Modifier.weight(1f).height(40.dp)
                                        )
                                    }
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
private fun DevicePagerButton(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .alpha(if (enabled) 1f else 0.45f)
            .hardSurface(
                color = Cream,
                offset = HardStyle.CardOffset,
                borderWidth = 2.dp
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = Ink,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun OwnedDeviceRow(
    label: String,
    enabled: Boolean,
    connected: Boolean,
    firmwareUpdate: FirmwareUpdateNotice? = null,
    onOpenInfo: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.45f)
            .flatSurface(color = Cream)
            .clickable(enabled = enabled, onClick = onOpenInfo)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(label, color = Ink, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                if (firmwareUpdate != null) {
                    Box(
                        Modifier
                            .size(9.dp)
                            .background(ErrorRed, CircleShape)
                            .border(1.dp, Ink, CircleShape)
                    )
                }
            }
            Text(
                if (connected) "● Đã kết nối Bluetooth" else "Nhấn để xem thông tin thiết bị",
                color = if (connected) GreenDark else MirageMuted,
                fontSize = 12.sp,
                fontWeight = if (connected) FontWeight.Bold else FontWeight.Normal
            )
            if (firmwareUpdate != null) {
                Text(
                    text = "Có firmware mới v${firmwareUpdate.targetVersion}",
                    color = ErrorRed,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}