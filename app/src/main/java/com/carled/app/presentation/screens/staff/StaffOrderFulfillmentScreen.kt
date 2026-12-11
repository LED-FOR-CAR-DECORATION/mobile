package com.carled.app.presentation.screens.staff

import android.Manifest
import android.content.pm.PackageManager
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.carled.app.domain.model.staff.AHAMOVE_SERVICES
import com.carled.app.domain.model.staff.DispatchOrderResult
import com.carled.app.domain.model.staff.FulfillmentDevice
import com.carled.app.domain.model.staff.FulfillmentItemOptions
import com.carled.app.domain.model.staff.OrderFulfillmentOptions
import com.carled.app.domain.model.staff.StaffOrderDeliveryInfo
import com.carled.app.presentation.components.MirageBackground
import com.carled.app.presentation.components.MirageBar
import com.carled.app.presentation.components.MirageButton
import com.carled.app.presentation.components.MirageCard
import com.carled.app.presentation.components.MirageInk
import com.carled.app.presentation.components.MirageMuted
import com.carled.app.presentation.components.MirageSage
import com.carled.app.presentation.theme.Cream
import com.carled.app.presentation.theme.ErrorRed
import com.carled.app.presentation.theme.Ink
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.Executors

@Composable
fun StaffOrderFulfillmentScreen(
    vm: StaffOrderFulfillmentViewModel,
    onBack: () -> Unit
) {
    val state by vm.uiState.collectAsState()
    val uriHandler = LocalUriHandler.current
    var manualEntryItem by remember { mutableStateOf<FulfillmentItemOptions?>(null) }
    var manualSerialInput by remember { mutableStateOf("") }
    var unlinkTarget by remember { mutableStateOf<FulfillmentDevice?>(null) }
    var showServicePicker by remember { mutableStateOf(false) }

    val activeScanItem = state.activeScanItem
    BackHandler(enabled = activeScanItem != null) {
        vm.closeScanner()
    }

    Box(modifier = Modifier.fillMaxSize().background(MirageBackground)) {
        Scaffold(
            containerColor = MirageBackground,
            topBar = {
                MirageBar(
                    title = "Xử lý đơn · #ORD-${state.orderId}",
                    back = onBack,
                    actions = {
                        IconButton(onClick = vm::refresh, enabled = !state.isLoading) {
                            Icon(Icons.Default.Refresh, contentDescription = "Làm mới", tint = Ink)
                        }
                    }
                )
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                state.dispatchResult?.let { dispatched ->
                    DispatchSuccessBanner(
                        result = dispatched,
                        onOpenTracking = { url -> runCatching { uriHandler.openUri(url) } },
                        onDismiss = vm::dismissDispatchResult
                    )
                }

                state.bannerMessage?.let { msg ->
                    val bg = if (state.bannerIsError) Color(0xFFFFF1F1) else Color(0xFFDFF5E5)
                    val fg = if (state.bannerIsError) ErrorRed else Ink
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(bg, RoundedCornerShape(10.dp))
                            .border(1.5.dp, if (state.bannerIsError) ErrorRed else MirageInk, RoundedCornerShape(10.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = msg,
                            color = fg,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = vm::dismissBanner, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Default.Close, contentDescription = "Đóng", tint = fg, modifier = Modifier.size(16.dp))
                        }
                    }
                }

                when {
                    state.isLoading && state.options == null -> {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = MirageInk)
                        }
                    }
                    state.loadError != null && state.options == null -> {
                        MirageCard(color = Color(0xFFFFF1F1)) {
                            Text(state.loadError ?: "Không tải được đơn hàng.", color = ErrorRed, fontWeight = FontWeight.Bold)
                            MirageButton(
                                text = "Thử lại",
                                onClick = vm::refresh,
                                secondary = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                    state.options != null -> {
                        val options = state.options!!
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = 28.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            item {
                                OrderFulfillmentSummaryCard(
                                    options = options
                                )
                            }

                            state.delivery?.let { delivery ->
                                item {
                                    OrderDeliveryInfoCard(
                                        delivery = delivery,
                                        onOpenTracking = { url -> runCatching { uriHandler.openUri(url) } }
                                    )
                                }
                            }

                            if (state.canShowDispatchAction) {
                                item {
                                    AhamoveDispatchCard(
                                        orderId = state.orderId,
                                        isFullyFulfilled = options.isFullyFulfilled,
                                        requiredCount = options.orderRequiredCount,
                                        canDispatchNow = state.canDispatchNow,
                                        serviceId = state.dispatchServiceId,
                                        weight = state.dispatchWeight,
                                        remarks = state.dispatchRemarks,
                                        errorMessage = state.dispatchError,
                                        isDispatching = state.isDispatching,
                                        onOpenServicePicker = { showServicePicker = true },
                                        onWeightChange = vm::updateDispatchWeight,
                                        onRemarksChange = vm::updateDispatchRemarks,
                                        onConfirm = vm::submitDispatchToAhamove
                                    )
                                }
                            }

                            if (options.items.isEmpty()) {
                                item {
                                    MirageCard(color = Cream) {
                                        Text(
                                            text = "Đơn hàng này không có sản phẩm LED cần gắn.",
                                            fontWeight = FontWeight.Bold,
                                            color = Ink
                                        )
                                    }
                                }
                            } else {
                                items(options.items, key = { it.orderItemId }) { item ->
                                    FulfillmentItemCard(
                                        item = item,
                                        linkable = options.linkable,
                                        isSubmitting = state.isSubmitting || state.isDispatching,
                                        unlinkingInstanceId = state.unlinkingInstanceId,
                                        onScanQr = { vm.openScannerFor(item.orderItemId) },
                                        onManualInput = {
                                            manualSerialInput = ""
                                            manualEntryItem = item
                                        },
                                        onRequestUnlink = { device -> unlinkTarget = device }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (activeScanItem != null) {
            StaffQrScannerOverlay(
                item = activeScanItem,
                isSubmitting = state.isSubmitting,
                scannerEnabled = !state.isScannerPaused,
                scanSuccess = state.scanSuccess,
                statusMessage = state.scanStatusMessage,
                statusIsError = state.scanStatusIsError,
                onBarcodeDetected = vm::onQrScanned,
                onRetryScan = vm::resumeScanning,
                onManualInput = {
                    val target = activeScanItem
                    vm.closeScanner()
                    manualSerialInput = ""
                    manualEntryItem = target
                },
                onClose = vm::closeScanner
            )
        }
    }

    if (showServicePicker) {
        AhamoveServicePickerDialog(
            selectedServiceId = state.dispatchServiceId,
            onSelect = { id ->
                vm.updateDispatchServiceId(id)
                showServicePicker = false
            },
            onDismiss = { showServicePicker = false }
        )
    }

    manualEntryItem?.let { item ->
        AlertDialog(
            onDismissRequest = { if (!state.isSubmitting) manualEntryItem = null },
            title = { Text("Nhập mã serial thiết bị LED", fontWeight = FontWeight.Bold, color = Ink) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "${item.productName} (${item.linkedCount}/${item.requiredCount})",
                        fontSize = 13.sp,
                        color = MirageMuted
                    )
                    OutlinedTextField(
                        value = manualSerialInput,
                        onValueChange = { manualSerialInput = it },
                        singleLine = true,
                        placeholder = { Text("VD: LMT-64X64-SEED-0001") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = manualSerialInput.isNotBlank() && !state.isSubmitting,
                    onClick = {
                        val serial = manualSerialInput
                        manualEntryItem = null
                        vm.linkManualSerial(item.orderItemId, serial)
                    }
                ) {
                    Text("Gắn vào đơn", fontWeight = FontWeight.Bold, color = Ink)
                }
            },
            dismissButton = {
                TextButton(onClick = { manualEntryItem = null }) {
                    Text("Hủy", color = MirageMuted)
                }
            }
        )
    }

    unlinkTarget?.let { device ->
        AlertDialog(
            onDismissRequest = { unlinkTarget = null },
            title = { Text("Gỡ thiết bị LED khỏi đơn?", fontWeight = FontWeight.Bold, color = Ink) },
            text = {
                Text("Thiết bị ${device.serialNumber} sẽ được gỡ khỏi đơn #ORD-${state.orderId} và trả về trạng thái trong kho.")
            },
            confirmButton = {
                TextButton(onClick = {
                    val target = device
                    unlinkTarget = null
                    vm.unlinkDevice(target.instanceId, target.serialNumber)
                }) {
                    Text("Gỡ thiết bị", color = ErrorRed, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { unlinkTarget = null }) {
                    Text("Giữ lại", color = Ink)
                }
            }
        )
    }
}

@Composable
private fun DispatchSuccessBanner(
    result: DispatchOrderResult,
    onOpenTracking: (String) -> Unit,
    onDismiss: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFFDFF5E5), RoundedCornerShape(10.dp))
            .border(1.5.dp, MirageInk, RoundedCornerShape(10.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF1B7A43), modifier = Modifier.size(18.dp))
                Text(
                    text = "Đã gửi hàng qua AhaMove!",
                    fontWeight = FontWeight.Black,
                    fontSize = 13.sp,
                    color = Ink
                )
            }
            IconButton(onClick = onDismiss, modifier = Modifier.size(24.dp)) {
                Icon(Icons.Default.Close, contentDescription = "Đóng", tint = Ink, modifier = Modifier.size(16.dp))
            }
        }
        Text(
            text = "Mã vận đơn: #${result.trackingNumber}" +
                (result.carrierFee?.let { " · Cước: ${formatVnd(it)}" } ?: ""),
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
            color = Ink
        )
        result.trackingUrl?.takeIf { it.isNotBlank() }?.let { url ->
            TextButton(
                onClick = { onOpenTracking(url) },
                contentPadding = PaddingValues(0.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(15.dp), tint = Color(0xFF0F5B38))
                Spacer(Modifier.width(4.dp))
                Text("Theo dõi lộ trình trên AhaMove", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color(0xFF0F5B38))
            }
        }
    }
}

@Composable
private fun OrderFulfillmentSummaryCard(
    options: OrderFulfillmentOptions
) {
    val progressFraction = if (options.orderRequiredCount > 0) {
        (options.orderLinkedCount.toFloat() / options.orderRequiredCount.toFloat()).coerceIn(0f, 1f)
    } else 0f

    MirageCard(color = Cream) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Tiến độ gắn LED & Giao hàng",
                fontWeight = FontWeight.Black,
                fontSize = 15.sp,
                color = Ink
            )
            Box(
                modifier = Modifier
                    .background(Color(0xFFDFF5E5), RoundedCornerShape(6.dp))
                    .border(1.dp, MirageInk, RoundedCornerShape(6.dp))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Text(
                    text = staffOrderStatusLabel(options.status),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = Ink
                )
            }
        }

        LinearProgressIndicator(
            progress = { progressFraction },
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(RoundedCornerShape(6.dp))
                .border(1.dp, MirageInk, RoundedCornerShape(6.dp)),
            color = MirageSage,
            trackColor = Color.White
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Đã gắn: ${options.orderLinkedCount} / ${options.orderRequiredCount} thiết bị LED",
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                color = Ink
            )
            if (options.isFullyFulfilled) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF1B7A43), modifier = Modifier.size(16.dp))
                    Text("Đủ thiết bị", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1B7A43))
                }
            }
        }

        if (!options.linkable) {
            Text(
                text = "Đơn hàng đã chuyển sang trạng thái ${staffOrderStatusLabel(options.status)}.",
                fontSize = 12.sp,
                color = MirageMuted,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun OrderDeliveryInfoCard(
    delivery: StaffOrderDeliveryInfo,
    onOpenTracking: (String) -> Unit
) {
    MirageCard(color = Color.White) {
        Text(
            text = "Thông tin giao hàng",
            fontWeight = FontWeight.Black,
            fontSize = 14.sp,
            color = Ink
        )
        Text(
            text = "${delivery.recipientName} · ${delivery.recipientPhone}",
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            color = Ink
        )
        Text(
            text = delivery.fullAddress,
            fontSize = 12.sp,
            color = MirageMuted
        )

        delivery.trackingNumber?.takeIf { it.isNotBlank() }?.let { tracking ->
            HorizontalDivider(color = Color(0xFFE5E5E5))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Mã vận đơn AhaMove", fontSize = 11.sp, color = MirageMuted)
                    Text(
                        text = "#$tracking",
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Black,
                        fontSize = 13.sp,
                        color = Ink
                    )
                    delivery.carrierFee?.let { fee ->
                        Text("Cước dự kiến: ${formatVnd(fee)}", fontSize = 11.sp, color = MirageMuted)
                    }
                }
                delivery.trackingUrl?.takeIf { it.isNotBlank() }?.let { url ->
                    OutlinedButton(
                        onClick = { onOpenTracking(url) },
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.5.dp, MirageInk),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(14.dp), tint = Ink)
                        Spacer(Modifier.width(4.dp))
                        Text("Lộ trình", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink)
                    }
                }
            }
        }
    }
}

@Composable
private fun AhamoveDispatchCard(
    orderId: Long,
    isFullyFulfilled: Boolean,
    requiredCount: Long,
    canDispatchNow: Boolean,
    serviceId: String,
    weight: String,
    remarks: String,
    errorMessage: String?,
    isDispatching: Boolean,
    onOpenServicePicker: () -> Unit,
    onWeightChange: (String) -> Unit,
    onRemarksChange: (String) -> Unit,
    onConfirm: () -> Unit
) {
    val selectedService = AHAMOVE_SERVICES.firstOrNull { it.id == serviceId } ?: AHAMOVE_SERVICES.first()

    MirageCard(color = Color.White) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(Icons.Default.LocalShipping, contentDescription = null, tint = Ink, modifier = Modifier.size(18.dp))
            Text(
                text = "Gửi hàng qua AhaMove",
                fontWeight = FontWeight.Black,
                fontSize = 15.sp,
                color = Ink
            )
        }

        Text(
            text = "Chọn gói dịch vụ, khối lượng và ghi chú để tạo vận đơn cho #ORD-$orderId.",
            fontSize = 12.sp,
            color = MirageMuted
        )

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Gói dịch vụ AhaMove *", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Cream, RoundedCornerShape(8.dp))
                    .border(1.5.dp, MirageInk, RoundedCornerShape(8.dp))
                    .clickable(enabled = !isDispatching, onClick = onOpenServicePicker)
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = selectedService.name,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Ink,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = Icons.Default.ArrowDropDown,
                    contentDescription = "Chọn gói dịch vụ",
                    tint = Ink
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Khối lượng kiện hàng (kg)", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink)
            OutlinedTextField(
                value = weight,
                onValueChange = onWeightChange,
                enabled = !isDispatching,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                placeholder = { Text("VD: 1.5", fontSize = 12.sp) },
                modifier = Modifier.fillMaxWidth()
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Ghi chú cho tài xế", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Ink)
            OutlinedTextField(
                value = remarks,
                onValueChange = onRemarksChange,
                enabled = !isDispatching,
                minLines = 2,
                maxLines = 4,
                placeholder = { Text("Ghi chú giao hàng dễ vỡ...", fontSize = 12.sp) },
                modifier = Modifier.fillMaxWidth()
            )
        }

        errorMessage?.let { err ->
            Text(
                text = err,
                color = ErrorRed,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
        }

        Button(
            onClick = onConfirm,
            enabled = canDispatchNow,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            shape = RoundedCornerShape(8.dp),
            border = BorderStroke(1.5.dp, MirageInk),
            colors = ButtonDefaults.buttonColors(
                containerColor = MirageSage,
                contentColor = MirageInk,
                disabledContainerColor = Color(0xFFE5E7EB),
                disabledContentColor = MirageMuted
            )
        ) {
            if (isDispatching) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MirageInk)
                Spacer(Modifier.width(8.dp))
                Text("Đang gửi đơn AhaMove...", fontWeight = FontWeight.Black, fontSize = 14.sp)
            } else {
                Icon(Icons.Default.LocalShipping, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Đóng gói & Gửi AhaMove", fontWeight = FontWeight.Black, fontSize = 14.sp)
            }
        }

        if (!isFullyFulfilled) {
            Text(
                text = "Quét QR gắn đủ $requiredCount thiết bị LED để mở khóa nút gửi hàng qua AhaMove.",
                fontSize = 12.sp,
                color = MirageMuted
            )
        }
    }
}

@Composable
private fun AhamoveServicePickerDialog(
    selectedServiceId: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
        title = {
            Text(
                text = "Chọn gói dịch vụ AhaMove",
                fontWeight = FontWeight.Black,
                fontSize = 16.sp,
                color = Ink
            )
        },
        text = {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(AHAMOVE_SERVICES, key = { it.id }) { option ->
                    val selected = option.id == selectedServiceId
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(if (selected) Color(0xFFDFF5E5) else Cream, RoundedCornerShape(8.dp))
                            .border(
                                width = if (selected) 2.dp else 1.dp,
                                color = MirageInk,
                                shape = RoundedCornerShape(8.dp)
                            )
                            .clickable { onSelect(option.id) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = option.name,
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = Ink,
                            modifier = Modifier.weight(1f)
                        )
                        if (selected) {
                            Spacer(Modifier.width(8.dp))
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = "Đã chọn",
                                tint = Color(0xFF1B7A43),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Đóng", color = Ink, fontWeight = FontWeight.Bold)
            }
        }
    )
}

@Composable
private fun FulfillmentItemCard(
    item: FulfillmentItemOptions,
    linkable: Boolean,
    isSubmitting: Boolean,
    unlinkingInstanceId: Long?,
    onScanQr: () -> Unit,
    onManualInput: () -> Unit,
    onRequestUnlink: (FulfillmentDevice) -> Unit
) {
    MirageCard(color = Color.White) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = item.productName,
                    fontWeight = FontWeight.Black,
                    fontSize = 14.sp,
                    color = Ink
                )
                Text(
                    text = "Loại: ${if (item.productType.equals("BUNDLE", ignoreCase = true)) "Combo có LED" else "Thiết bị LED"} · Tồn kho: ${item.inStockCount}",
                    fontSize = 12.sp,
                    color = MirageMuted
                )
            }

            Box(
                modifier = Modifier
                    .background(if (item.isFulfilled) Color(0xFFDFF5E5) else Cream, RoundedCornerShape(6.dp))
                    .border(1.5.dp, MirageInk, RoundedCornerShape(6.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "${item.linkedCount}/${item.requiredCount}",
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Black,
                    fontSize = 12.sp,
                    color = Ink
                )
            }
        }

        if (item.linkedDevices.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Thiết bị đã gắn:", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MirageMuted)
                item.linkedDevices.forEach { device ->
                    val isUnlinking = unlinkingInstanceId == device.instanceId
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Cream, RoundedCornerShape(8.dp))
                            .border(1.dp, MirageInk, RoundedCornerShape(8.dp))
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = device.serialNumber,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = Ink
                            )
                            val sub = listOfNotNull(
                                device.modelName.takeIf { it.isNotBlank() },
                                device.macAddress?.takeIf { it.isNotBlank() }
                            ).joinToString(" · ")
                            if (sub.isNotBlank()) {
                                Text(text = sub, fontSize = 11.sp, color = MirageMuted)
                            }
                        }

                        if (linkable) {
                            if (isUnlinking) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MirageInk)
                            } else {
                                IconButton(
                                    onClick = { onRequestUnlink(device) },
                                    enabled = !isSubmitting,
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.DeleteOutline,
                                        contentDescription = "Gỡ thiết bị",
                                        tint = ErrorRed,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (linkable && !item.isFulfilled) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onScanQr,
                    enabled = !isSubmitting,
                    modifier = Modifier.weight(1f).heightIn(min = 46.dp),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.5.dp, MirageInk),
                    colors = ButtonDefaults.buttonColors(containerColor = MirageSage, contentColor = MirageInk)
                ) {
                    Icon(Icons.Default.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Quét QR gắn LED", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }

                OutlinedButton(
                    onClick = onManualInput,
                    enabled = !isSubmitting,
                    modifier = Modifier.heightIn(min = 46.dp),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.5.dp, MirageInk),
                    colors = ButtonDefaults.outlinedButtonColors(containerColor = Color.White, contentColor = MirageInk)
                ) {
                    Icon(Icons.Default.Edit, contentDescription = "Nhập tay", modifier = Modifier.size(16.dp))
                }
            }
        } else if (item.isFulfilled) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF1B7A43), modifier = Modifier.size(16.dp))
                Text(
                    text = "Đã gắn đủ thiết bị LED cho mục này.",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF1B7A43)
                )
            }
        }
    }
}

@Composable
private fun StaffQrScannerOverlay(
    item: FulfillmentItemOptions,
    isSubmitting: Boolean,
    scannerEnabled: Boolean,
    scanSuccess: StaffScanSuccess?,
    statusMessage: String?,
    statusIsError: Boolean,
    onBarcodeDetected: (String) -> Unit,
    onRetryScan: () -> Unit,
    onManualInput: () -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> hasCameraPermission = granted }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MirageBackground)
            .systemBarsPadding()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (scanSuccess != null) "QUÉT THÀNH CÔNG" else "QUÉT QR THIẾT BỊ LED",
                    fontWeight = FontWeight.Black,
                    fontSize = 16.sp,
                    color = if (scanSuccess != null) Color(0xFF1B7A43) else Ink
                )
                Text(
                    text = "${item.productName} · Đã gắn ${item.linkedCount}/${item.requiredCount}",
                    fontSize = 12.sp,
                    color = MirageMuted
                )
            }
            IconButton(onClick = onClose, enabled = !isSubmitting) {
                Icon(Icons.Default.Close, contentDescription = "Đóng camera", tint = Ink)
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(16.dp))
                .background(if (scanSuccess != null) Color(0xFFDFF5E5) else Color.Black)
                .dashedScannerBorder(color = if (scanSuccess != null) Color(0xFF1B7A43) else MirageSage),
            contentAlignment = Alignment.Center
        ) {
            if (scanSuccess != null) {
                // Camera is paused & hidden behind the green confirmation view so staff sees
                // clear feedback and the same QR code can never be re-scanned accidentally.
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = Color(0xFF1B7A43),
                        modifier = Modifier.size(64.dp)
                    )
                    Text(
                        text = "Quét & gắn LED thành công!",
                        fontWeight = FontWeight.Black,
                        fontSize = 18.sp,
                        color = Ink,
                        textAlign = TextAlign.Center
                    )
                    Box(
                        modifier = Modifier
                            .background(Color.White, RoundedCornerShape(8.dp))
                            .border(1.5.dp, MirageInk, RoundedCornerShape(8.dp))
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = scanSuccess.serialNumber,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Black,
                            fontSize = 15.sp,
                            color = Ink
                        )
                    }
                    Text(
                        text = when {
                            scanSuccess.orderFullyFulfilled ->
                                "Đã gắn đủ ${scanSuccess.orderFulfilledCount}/${scanSuccess.orderRequiredCount} thiết bị LED cho đơn hàng. Bạn có thể quay lại để gửi hàng qua AhaMove!"
                            scanSuccess.itemDone ->
                                "Đã gắn đủ ${scanSuccess.itemFulfilledCount}/${scanSuccess.itemRequiredCount} thiết bị LED cho mục này."
                            else ->
                                "Tiến độ mục này: ${scanSuccess.itemFulfilledCount}/${scanSuccess.itemRequiredCount} thiết bị. Bấm \"Quét thiết bị tiếp theo\" khi đã đưa sang sản phẩm LED kế tiếp."
                        },
                        fontSize = 13.sp,
                        color = Ink,
                        textAlign = TextAlign.Center
                    )
                }
            } else if (hasCameraPermission) {
                StaffCameraPreview(
                    enabled = scannerEnabled,
                    onBarcodeDetected = onBarcodeDetected
                )
                Box(
                    modifier = Modifier
                        .size(230.dp)
                        .dashedScannerBorder(color = Color.White, strokeWidth = 2.5.dp)
                )
            } else {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Cần quyền Camera để quét mã QR in trên thiết bị LED.",
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        fontSize = 14.sp
                    )
                    MirageButton(
                        text = "Cấp quyền Camera",
                        onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) }
                    )
                }
            }

            if (isSubmitting) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.45f)),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = MirageSage)
                }
            }
        }

        if (scanSuccess == null) {
            if (statusMessage != null) {
                val bg = if (statusIsError) Color(0xFFFFF1F1) else Color(0xFFDFF5E5)
                val fg = if (statusIsError) ErrorRed else Ink
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(bg, RoundedCornerShape(10.dp))
                        .border(1.5.dp, if (statusIsError) ErrorRed else MirageInk, RoundedCornerShape(10.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(statusMessage, color = fg, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    if (statusIsError) {
                        TextButton(onClick = onRetryScan, contentPadding = PaddingValues(0.dp)) {
                            Text("Quét lại ngay", color = Ink, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            } else {
                Text(
                    text = "Đưa tem mã QR in trên hộp hoặc tấm LED vào khung để tự động gắn vào đơn hàng.",
                    fontSize = 12.sp,
                    color = MirageMuted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        if (scanSuccess != null) {
            if (!scanSuccess.itemDone) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MirageButton(
                        text = "Quay lại đơn",
                        onClick = onClose,
                        secondary = true,
                        modifier = Modifier.weight(1f)
                    )
                    MirageButton(
                        text = "Quét thiết bị tiếp theo",
                        onClick = onRetryScan,
                        modifier = Modifier.weight(1f)
                    )
                }
            } else {
                MirageButton(
                    text = "Hoàn tất · Quay lại đơn hàng",
                    onClick = onClose,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MirageButton(
                    text = "Nhập serial tay",
                    onClick = onManualInput,
                    secondary = true,
                    enabled = !isSubmitting,
                    modifier = Modifier.weight(1f)
                )
                MirageButton(
                    text = "Xong / Đóng",
                    onClick = onClose,
                    enabled = !isSubmitting,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@OptIn(ExperimentalGetImage::class)
@Composable
private fun StaffCameraPreview(
    enabled: Boolean,
    onBarcodeDetected: (String) -> Unit
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentEnabled by rememberUpdatedState(enabled)
    val currentOnDetected by rememberUpdatedState(onBarcodeDetected)
    val scanner = remember { BarcodeScanning.getClient() }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    var boundCameraProvider by remember { mutableStateOf<ProcessCameraProvider?>(null) }
    var disposed by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose {
            disposed = true
            runCatching { boundCameraProvider?.unbindAll() }
            analysisExecutor.shutdown()
            scanner.close()
        }
    }

    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { ctx ->
            val previewView = PreviewView(ctx)
            val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
            cameraProviderFuture.addListener({
                if (disposed) return@addListener
                val cameraProvider = cameraProviderFuture.get()
                boundCameraProvider = cameraProvider
                val preview = Preview.Builder().build().also {
                    it.setSurfaceProvider(previewView.surfaceProvider)
                }

                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                analysis.setAnalyzer(analysisExecutor) { imageProxy ->
                    val mediaImage = imageProxy.image
                    if (mediaImage == null || !currentEnabled) {
                        imageProxy.close()
                        return@setAnalyzer
                    }

                    val input = InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)
                    scanner.process(input)
                        .addOnSuccessListener { barcodes ->
                            if (!currentEnabled) return@addOnSuccessListener
                            barcodes.firstNotNullOfOrNull { it.rawValue }?.let { raw ->
                                currentOnDetected(raw)
                            }
                        }
                        .addOnFailureListener { e ->
                            Log.e("StaffQrScan", "Barcode scan failed: ${e.message}")
                        }
                        .addOnCompleteListener { imageProxy.close() }
                }

                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(
                    lifecycleOwner,
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    preview,
                    analysis
                )
            }, ContextCompat.getMainExecutor(ctx))
            previewView
        }
    )
}

private fun Modifier.dashedScannerBorder(
    color: Color,
    strokeWidth: Dp = 3.dp,
    dashLength: Dp = 12.dp,
    gapLength: Dp = 8.dp,
    cornerRadius: Dp = 16.dp
): Modifier = this.then(
    Modifier.drawWithContent {
        drawContent()
        drawRoundRect(
            color = color,
            style = Stroke(
                width = strokeWidth.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(dashLength.toPx(), gapLength.toPx()), 0f)
            ),
            cornerRadius = CornerRadius(cornerRadius.toPx())
        )
    }
)
