package com.carled.app.presentation.screens.control

import com.carled.app.core.common.TechnicalText
import com.carled.app.core.common.userMessage
import com.carled.app.core.common.userText
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.carled.app.core.di.ServiceLocator
import com.carled.app.data.ble.bleScanPermissions
import com.carled.app.domain.model.ble.ConnectionState
import com.carled.app.domain.model.device.isValidDeviceName
import com.carled.app.presentation.components.*
import com.carled.app.presentation.theme.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
fun DeviceInfoScreen(
    vm: ControlViewModel,
    ownedDevices: OwnedDevicesViewModel,
    panelId: String?,
    back: () -> Unit,
    openPanelControl: (String) -> Unit,
    connectDevice: (macAddress: String) -> Unit,
    disconnectDevice: () -> Unit
) {
    val connectionState by vm.connectionState.collectAsState()
    val devicesState by ownedDevices.uiState.collectAsState()
    val listDevice = remember(devicesState, panelId) { ownedDevices.deviceById(panelId) }

    val deviceIdLong = remember(panelId) { panelId?.toLongOrNull() }
    LaunchedEffect(deviceIdLong) {
        if (deviceIdLong != null) ownedDevices.loadDeviceDetail(deviceIdLong)
    }
    val detailStates by ownedDevices.detailState.collectAsState()
    val detailState = deviceIdLong?.let { detailStates[it] }
    val detail = (detailState as? DeviceDetailUiState.Loaded)?.detail

    var confirmedName by remember(panelId, detail?.deviceName, listDevice?.deviceName) {
        mutableStateOf<String?>(null)
    }
    val deviceName = confirmedName ?: detail?.deviceName ?: listDevice?.deviceName
    val macAddress = detail?.macAddress ?: listDevice?.macAddress
    val serialNumber = detail?.serialNumber ?: listDevice?.serialNumber
    val boundAt = detail?.boundAt ?: listDevice?.lastUpdated
    val modelName = detail?.model?.modelName
    val firmwareId = detail?.currentFirmwareId ?: listDevice?.firmwareVersion?.toLongOrNull()
    val warrantyStatus = detail?.warrantyStatus
    val warrantyExpiresAt = detail?.warrantyExpiresAt

    val connectedDevice = connectionState as? ConnectionState.Connected
    val connectedToThis = macAddress != null && connectedDevice?.deviceAddress == macAddress

    val firmwareVm = if (deviceIdLong != null && macAddress != null) {
        viewModel<FirmwareUpdateViewModel>(
            key = "firmware-$deviceIdLong-$macAddress",
            factory = viewModelFactory {
                initializer {
                    FirmwareUpdateViewModel(deviceIdLong, macAddress, ServiceLocator.firmwareRepository, ServiceLocator.firmwareBleClient)
                }
            }
        )
    } else null
    val firmwareState = firmwareVm?.state?.collectAsState()?.value
    val firmwareActive = firmwareState?.working == true
    LaunchedEffect(firmwareState?.completed) {
        if (firmwareState?.completed == true && deviceIdLong != null) {
            ownedDevices.loadDeviceDetail(deviceIdLong)
            ownedDevices.refresh()
        }
    }

    var attemptedMac by remember { mutableStateOf<String?>(null) }
    val connectingToThis = connectionState is ConnectionState.Connecting && attemptedMac == macAddress
    LaunchedEffect(connectionState) {
        if (connectionState !is ConnectionState.Connecting) attemptedMac = null
    }

    // Android 12+ needs BLUETOOTH_CONNECT/SCAN granted at runtime; without them
    // connect() bails out with an Error state, so ask before dialing the MAC.
    val context = LocalContext.current
    val blePermissions = remember { bleScanPermissions() }
    var connectError by remember { mutableStateOf<String?>(null) }
    fun startConnect() {
        connectError = null
        attemptedMac = macAddress
        macAddress?.let(connectDevice)
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result.values.all { it }) startConnect()
        else connectError = "Cần cấp quyền Thiết bị ở gần (Bluetooth) để kết nối với LED."
    }
    LaunchedEffect(connectionState) {
        (connectionState as? ConnectionState.Error)?.let { connectError = it.message }
    }

    var rename by remember { mutableStateOf(false) }
    var draftName by remember(deviceName) { mutableStateOf(deviceName.orEmpty()) }
    var renaming by remember { mutableStateOf(false) }
    var renameError by remember { mutableStateOf<String?>(null) }
    val renameScope = rememberCoroutineScope()

    Box(
        Modifier
            .fillMaxSize()
            .background(MirageBackground)
            .systemBarsPadding()
    ) {
        WindowFrame(title = "Thông tin thiết bị", onClose = back, modifier = Modifier.fillMaxSize()) {
            if (deviceName == null) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .flatSurface(color = Cream, borderWidth = HardStyle.Border)
                        .padding(14.dp)
                ) {
                    Text(
                        if (detailState is DeviceDetailUiState.Error) detailState.message else "Đang tải thông tin thiết bị…",
                        color = if (detailState is DeviceDetailUiState.Error) MaterialTheme.colorScheme.error else MirageMuted,
                        fontSize = 14.sp
                    )
                }
            } else {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Kết nối với thiết bị:", color = Ink, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            Modifier
                                .flatSurface(color = Cream, borderWidth = HardStyle.Border)
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text("Trạng thái kết nối:", color = Ink, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        }
                        Box(
                            Modifier
                                .flatSurface(
                                    color = if (connectedToThis) GreenLight else Cream,
                                    borderWidth = HardStyle.Border
                                )
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text(
                                when {
                                    connectedToThis -> "Đã kết nối"
                                    connectingToThis -> "Đang kết nối…"
                                    else -> "Chưa kết nối"
                                },
                                color = if (connectedToThis) GreenDark else Ink,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 14.sp
                            )
                        }
                    }

                    Spacer(Modifier.height(2.dp))

                    when {
                        connectedToThis -> StyledDeviceActionButton(
                            text = "Ngắt kết nối",
                            enabled = !firmwareActive,
                            filled = false,
                            onClick = disconnectDevice,
                            modifier = Modifier.fillMaxWidth().height(52.dp)
                        )
                        connectingToThis -> StyledDeviceActionButton(
                            text = "Đang kết nối…",
                            enabled = false,
                            filled = true,
                            onClick = {},
                            modifier = Modifier.fillMaxWidth().height(52.dp)
                        )
                        else -> StyledDeviceActionButton(
                            text = "Kết nối với thiết bị",
                            enabled = macAddress != null,
                            filled = true,
                            onClick = {
                                if (com.carled.app.data.repository.BleDeviceRepositoryImpl.isDemoMac(macAddress)) {
                                    startConnect()
                                    return@StyledDeviceActionButton
                                }
                                val granted = blePermissions.all {
                                    ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
                                }
                                if (granted) startConnect() else permissionLauncher.launch(blePermissions)
                            },
                            modifier = Modifier.fillMaxWidth().height(52.dp)
                        )
                    }

                    if (!connectedToThis && !connectingToThis) {
                        connectError?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }
                    }

                    if (connectedToThis) {
                        StyledDeviceActionButton(
                            text = "Mở bảng điều khiển",
                            enabled = true,
                            filled = false,
                            onClick = { openPanelControl(panelId.orEmpty()) },
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        )
                    }
                }

                DeviceSection(title = "Firmware thiết bị") {
                    firmwareVm?.let { FirmwareUpdateSection(it, connectedToThis) }
                }

                DeviceSection(title = "Thông tin chi tiết thiết bị") {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .flatSurface(color = Cream, borderWidth = HardStyle.Border)
                            .clickable { draftName = deviceName; rename = true }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(deviceName, color = Ink, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                            modelName?.let { Text("Model: $it", color = MirageMuted, fontSize = 12.sp) }
                            Text("${userText("Địa chỉ Bluetooth", "Mac Address")}: ${macAddress ?: "—"}", color = MirageMuted, fontSize = 12.sp)
                            Text("${userText("Số sê-ri", "Serial number")}: ${serialNumber ?: "—"}", color = MirageMuted, fontSize = 12.sp)
                            if (TechnicalText.enabled) Text("Firmware ID: ${firmwareId ?: "—"}", color = MirageMuted, fontSize = 12.sp)
                            Text("${userText("Ngày thêm", "Bound at")}: ${boundAt?.let(::dateLabel) ?: "—"}", color = MirageMuted, fontSize = 12.sp)
                            if (warrantyStatus != null) {
                                Text(
                                    "Bảo hành: ${warrantyStatusLabel(warrantyStatus)}" + (warrantyExpiresAt?.let { " · hết hạn ${dateLabel(it)}" } ?: ""),
                                    color = MirageMuted, fontSize = 12.sp
                                )
                            }
                            if (detailState is DeviceDetailUiState.Error) {
                                Text(detailState.message, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        ChevronGlyph()
                    }
                }
            }
        }
    }

    if (rename && deviceName != null) AlertDialog(
        onDismissRequest = { if (!renaming) rename = false },
        title = { Text("Tên Bluetooth của LED") },
        text = {
            Column {
                OutlinedTextField(
                    draftName, { draftName = it; renameError = null }, enabled = !renaming, singleLine = true,
                    label = { Text("Tên thiết bị") },
                    supportingText = { Text(userText("Tối đa 29 ký tự (ít hơn nếu có dấu)", "Tối đa 29 byte UTF-8 · Lưu trực tiếp trên LED")) }
                )
                renameError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !renaming && connectedToThis && isValidDeviceName(draftName),
                onClick = {
                    renaming = true
                    renameScope.launch {
                        try {
                            vm.renameDevice(draftName)
                            confirmedName = draftName
                            rename = false
                            if (deviceIdLong != null) {
                                ownedDevices.loadDeviceDetail(deviceIdLong)
                            }
                            ownedDevices.refresh()
                        } catch (e: CancellationException) {
                            if (e is kotlinx.coroutines.TimeoutCancellationException) {
                                renameError = "LED chưa xác nhận. Kiểm tra kết nối và cập nhật firmware LED."
                            } else throw e
                        } catch (e: Exception) {
                            renameError = e.userMessage("Không đổi được tên. Hãy thử lại.")
                        } finally {
                            renaming = false
                        }
                    }
                }
            ) { Text(if (renaming) "Đang lưu…" else "Lưu trên LED") }
        },
        dismissButton = { TextButton(enabled = !renaming, onClick = { rename = false }) { Text("Hủy") } }
    )
}

@Composable
private fun StyledDeviceActionButton(
    text: String,
    enabled: Boolean,
    filled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shadowOffset: Dp = HardStyle.CardOffset
) {
    val containerColor: Color = if (filled) GreenLight else Cream
    Box(
        modifier = modifier
            .alpha(if (enabled) 1f else 0.45f)
            .hardSurface(
                color = containerColor,
                offset = shadowOffset,
                borderWidth = HardStyle.Border,
                shadowColor = GreenDark
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = Ink,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold
        )
    }
}