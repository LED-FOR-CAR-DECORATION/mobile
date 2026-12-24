package com.carled.app.presentation.screens.control

import com.carled.app.core.common.userText
import com.carled.app.presentation.components.releaseStatusLabel
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.core.app.ActivityCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.carled.app.data.ble.currentWifiSsid
import com.carled.app.data.ble.hasWifiSsidPermission
import com.carled.app.data.ble.isLocationEnabled
import com.carled.app.data.ble.SsidBand
import com.carled.app.data.ble.ssidBand
import com.carled.app.data.ble.wifiSsidPermissions
import com.carled.app.presentation.components.HardButton
import com.carled.app.presentation.components.MirageMuted
import com.carled.app.presentation.theme.Ink

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
fun FirmwareUpdateSection(vm: FirmwareUpdateViewModel, connected: Boolean) {
    val state by vm.state.collectAsState()
    var confirm by remember { mutableStateOf(false) }
    var password by remember { mutableStateOf("") }
    var permissionRequested by remember { mutableStateOf(false) }
    var changeWifi by remember { mutableStateOf(false) }
    var bandError by remember { mutableStateOf<String?>(null) }
    val target = state.check?.targetFirmware
    val context = LocalContext.current

    var detectedSsid by remember { mutableStateOf(currentWifiSsid(context)) }
    var fromButton by remember { mutableStateOf(false) }
    val wifiPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        detectedSsid = currentWifiSsid(context)
        val activity = context.findActivity()
        if (fromButton && !hasWifiSsidPermission(context) && activity != null &&
            !ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.ACCESS_FINE_LOCATION)
        ) {
            // Permanently denied: Android returns instantly without a dialog.
            context.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
            )
        }
        fromButton = false
    }
    // Re-read when returning from system settings.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) detectedSsid = currentWifiSsid(context)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    var manualSsid by remember { mutableStateOf(detectedSsid.orEmpty()) }

    LaunchedEffect(detectedSsid) {
        if (!detectedSsid.isNullOrBlank()) {
            manualSsid = detectedSsid.orEmpty()
        }
    }

    LaunchedEffect(connected, state.pending, state.info?.wifi, detectedSsid) {
        if (connected && !state.pending && state.info?.wifi == false && detectedSsid == null && !permissionRequested) {
            permissionRequested = true
            wifiPermissionLauncher.launch(wifiSsidPermissions())
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Phiên bản hiện tại · ${state.info?.version ?: state.check?.currentVersion ?: "Chưa xác định"}", color = Ink)
        state.check?.currentVersionStatus?.let { Text("Trạng thái bản phát hành · ${releaseStatusLabel(it)}", color = Ink) }
        if (target != null) {
            Text(
                if (state.check?.isRollback == true) "Khôi phục về ${target.version}" else "Có bản cập nhật ${target.version}",
                color = Ink
            )
            target.changelog?.takeIf { it.isNotBlank() }?.let { Text(it, color = Ink) }
            Text("Dung lượng · ${target.fileSizeBytes / 1024} KB", color = Ink)
        } else if (state.check != null && !state.check!!.updateAvailable) {
            Text("Thiết bị đang dùng bản firmware được phát hành.", color = Ink)
        }
        state.message?.let { Text(it, color = Ink) }
        if (state.working) {
            val progress = state.progress
            if (progress == null) LinearProgressIndicator(Modifier.fillMaxWidth())
            else {
                LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth())
                Text("$progress%", color = Ink)
            }
        }
        state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        if (state.pending) {
            Text("Giữ thiết bị có nguồn. Điện thoại sẽ kết nối lại để xác minh kết quả cập nhật.", color = Ink)
        }
        if (!connected && !state.pending) {
            Text("Kết nối Bluetooth để đọc phiên bản và bắt đầu cập nhật.", color = Ink)
        }
        val ledOnline = state.info?.wifi == true
        if (connected && !state.pending && ledOnline) {
            HardButton(
                text = if (changeWifi) "Giữ Wi-Fi hiện tại" else "Đổi Wi-Fi cho LED",
                enabled = !state.working, onClick = { changeWifi = !changeWifi }, filled = false,
                modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp)
            )
        }
        if (connected && !state.pending && (state.info?.wifi == false || (ledOnline && changeWifi))) {
            if (ledOnline) {
                Text("LED nhớ Wi-Fi riêng, không tự đổi theo điện thoại. Nhập mạng 2.4 GHz mới cho LED.", color = Ink)
                OutlinedTextField(
                    value = manualSsid,
                    onValueChange = { manualSsid = it },
                    label = { Text(userText("Tên Wi-Fi", "Tên Wi-Fi / SSID")) },
                    enabled = !state.working,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            } else Text("Thiết bị cần Wi-Fi có Internet để tải firmware.", color = Ink)
            if (ledOnline) {
                // Name entered above.
            } else if (detectedSsid != null) {
                Text("Mạng Wi-Fi của điện thoại: $detectedSsid", color = Ink, style = MaterialTheme.typography.labelLarge)
                Text(
                    "LED sẽ dùng chung mạng này — chỉ cần nhập mật khẩu. Android không cho phép ứng dụng đọc lại mật khẩu Wi-Fi đã lưu, nên bạn vẫn cần tự nhập.",
                    color = MirageMuted
                )
            } else {
                Text(
                    "Không tự đọc được tên Wi-Fi hiện tại. Hãy cấp quyền hoặc nhập tên Wi-Fi thủ công.",
                    color = Ink
                )
                val needsLocationOn = hasWifiSsidPermission(context) && !isLocationEnabled(context)
                HardButton(
                    text = if (needsLocationOn) "Bật Vị trí để đọc tên Wi-Fi" else "Cấp quyền đọc tên Wi-Fi",
                    onClick = {
                        if (needsLocationOn) {
                            context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
                        } else {
                            fromButton = true
                            wifiPermissionLauncher.launch(wifiSsidPermissions())
                        }
                    },
                    filled = false,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp)
                )
                OutlinedTextField(
                    value = manualSsid,
                    onValueChange = { manualSsid = it },
                    label = { Text(userText("Tên Wi-Fi", "Tên Wi-Fi / SSID")) },
                    enabled = !state.working,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("Mật khẩu Wi-Fi") },
                enabled = !state.working,
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth()
            )
            bandError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            HardButton(
                text = "Kết nối Wi-Fi",
                enabled = !state.working && manualSsid.isNotBlank(),
                onClick = {
                    val ssid = manualSsid.trim()
                    if (ssidBand(context, ssid) == SsidBand.ONLY_5_GHZ) {
                        bandError = userText(
                            "LED chỉ dùng được Wi-Fi 2.4 GHz, còn mạng \"$ssid\" là 5 GHz. Hãy chọn mạng khác.",
                            "Mạng \"$ssid\" chỉ phát 5 GHz. ESP32 chỉ hỗ trợ 2.4 GHz — hãy chọn mạng khác hoặc bật băng tần 2.4 GHz."
                        )
                    } else {
                        bandError = null
                        vm.configureWifi(ssid, password, replace = ledOnline)
                        password = ""
                        changeWifi = false
                    }
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            )
        }
        HardButton(
            text = if (state.pending) "Xác minh kết quả cập nhật" else "Kiểm tra bản cập nhật",
            enabled = !state.working, onClick = vm::checkForUpdate, filled = false,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
        )
        if (target != null && !state.pending) {
            HardButton(
                text = if (state.check?.isRollback == true) "Khôi phục firmware" else "Cập nhật firmware",
                enabled = connected && !state.working && state.info?.wifi == true && state.info?.configured == true,
                onClick = { confirm = true },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            )
            if (state.info?.configured == false) {
                Text(
                    userText(
                        "LED này chưa hỗ trợ cập nhật qua ứng dụng. Vui lòng liên hệ hỗ trợ.",
                        "Firmware trên thiết bị chưa được cấu hình máy chủ OTA và chứng chỉ HTTPS."
                    ),
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
    if (confirm && target != null) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text(if (state.check?.isRollback == true) "Khôi phục về ${target.version}?" else "Cập nhật lên ${target.version}?") },
            text = { Text("Giữ nguồn điện và Wi-Fi cho thiết bị trong lúc cập nhật. Thiết bị sẽ tự khởi động lại.") },
            confirmButton = { TextButton(onClick = { confirm = false; vm.update() }) { Text("Bắt đầu") } },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Hủy") } }
        )
    }
}