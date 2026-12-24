package com.carled.app.presentation.screens.control

import com.carled.app.core.common.userText
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.carled.app.data.firmware.hasNotificationPermission
import com.carled.app.data.firmware.notificationPermissions
import com.carled.app.domain.model.ble.ConnectionState
import com.carled.app.presentation.components.*
import com.carled.app.presentation.theme.*

private const val DevicesPageSize = 4

private fun Modifier.hardOffsetShadow(
    offset: Dp = HardStyle.CardOffset,
    shadowColor: Color = GreenDark
): Modifier = this
    .drawBehind {
        val ox = offset.toPx()
        val oy = offset.toPx()
        drawRect(
            color = shadowColor,
            topLeft = Offset(ox, oy),
            size = Size(
                (size.width - ox).coerceAtLeast(0f),
                (size.height - oy).coerceAtLeast(0f)
            )
        )
    }
    .padding(end = offset, bottom = offset)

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
    val connectedMac = (connectionState as? ConnectionState.Connected)?.deviceAddress
    var help by remember { mutableStateOf(false) }

    val context = LocalContext.current
    var notificationPermissionRequested by rememberSaveable { mutableStateOf(false) }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { }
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
            compact = true,
            modifier = Modifier.fillMaxSize()
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(4.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .hardOffsetShadow()
                ) {
                    DeviceSection(
                        title = "Quản lý thiết bị",
                        onAdd = openClaimDevice,
                        showRedDot = firmwareUpdatesByDeviceId.isNotEmpty(),
                        badgeLabel = if (firmwareUpdatesByDeviceId.isNotEmpty()) "Firmware mới" else null
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            when (val state = devicesState) {
                                is OwnedDevicesUiState.Loading -> EmptyRow("Đang tải danh sách thiết bị…")
                                is OwnedDevicesUiState.Error -> EmptyRow(state.message)
                                is OwnedDevicesUiState.Loaded -> {
                                    if (state.devices.isEmpty()) {
                                        EmptyRow("Chưa có thiết bị nào. Nhấn + để quét mã QR và thêm thiết bị.")
                                    } else {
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
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(top = 4.dp),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                DevicePagerButton(
                                                    label = "< Trước",
                                                    enabled = devicePage > 0,
                                                    onClick = { devicePage = (devicePage - 1).coerceAtLeast(0) },
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .height(42.dp)
                                                )
                                                Box(
                                                    modifier = Modifier
                                                        .flatSurface(
                                                            color = GreenLight,
                                                            borderWidth = 1.5.dp,
                                                            cornerRadius = 0.dp
                                                        )
                                                        .padding(horizontal = 10.dp, vertical = 9.dp)
                                                ) {
                                                    Text(
                                                        text = "Trang ${devicePage + 1}/$totalDevicePages",
                                                        color = Ink,
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.ExtraBold,
                                                        maxLines = 1,
                                                        softWrap = false
                                                    )
                                                }
                                                DevicePagerButton(
                                                    label = "Sau >",
                                                    enabled = devicePage < totalDevicePages - 1,
                                                    onClick = { devicePage = (devicePage + 1).coerceAtMost(totalDevicePages - 1) },
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .height(42.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .hardOffsetShadow(offset = HardStyle.SmallOffset)
                ) {
                    GuideRow(text = "Hướng dẫn Bluetooth", onClick = { help = true })
                }

                feedbackMessage?.let { Text(it, color = MirageMuted, fontSize = 13.sp) }
            }
        }

        if (help) AlertDialog(
            onDismissRequest = { help = false },
            shape = RectangleShape,
            title = { Text("Kết nối Bluetooth") },
            text = { Text(
                userText(
                    "Bật nguồn LED và Bluetooth trên điện thoại. Khi được hỏi, hãy cho phép ứng dụng tìm Thiết bị ở gần (máy cũ hơn sẽ hỏi quyền Vị trí). Đặt điện thoại gần LED rồi chọn Thêm thiết bị. Điều khiển LED không cần Internet.",
                    "Bật nguồn LED và Bluetooth trên điện thoại. Android 12 trở lên cần quyền Thiết bị ở gần; Android cũ hơn cần quyền Vị trí để quét BLE. Đặt điện thoại gần LED rồi chọn Thêm thiết bị. Điều khiển BLE không cần Internet."
                )
            ) },
            confirmButton = {
                TextButton(onClick = { help = false }, shape = RectangleShape) {
                    Text("Đã hiểu")
                }
            }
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
                offset = HardStyle.SmallOffset,
                borderWidth = HardStyle.Border,
                shadowColor = GreenDark,
                cornerRadius = 0.dp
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
            .flatSurface(
                color = Cream,
                borderWidth = if (connected) 1.5.dp else 2.dp,
                cornerRadius = 0.dp
            )
            .clickable(enabled = enabled, onClick = onOpenInfo)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .flatSurface(
                    color = GreenLight,
                    borderWidth = 1.5.dp,
                    cornerRadius = 0.dp
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Devices,
                contentDescription = null,
                tint = Ink,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = label,
                    color = Ink,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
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
                text = if (connected) "● Đã kết nối Bluetooth" else "Nhấn để xem thông tin thiết bị",
                color = if (connected) GreenDark else MirageMuted,
                fontSize = 11.sp,
                fontWeight = if (connected) FontWeight.Bold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (firmwareUpdate != null) {
                Text(
                    text = "Có firmware mới v${firmwareUpdate.targetVersion}",
                    color = ErrorRed,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}